package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning

/**
 * 最近のファイルの 1 件（20261104-D03）: ファイル（URI の文字）、名前、最後に開いた時刻 [epoch ms]。
 * 20261209-D06 から（軌跡と WP を選ぶ画面）: entry は zip の中のセッション（track.csv の名前。zip でない・選んでいなければ null。
 * 同じ zip でもセッションが違えば別の行）、startMs は軌跡の最初の点の時刻、comment はセッションのコメント（GpsLogger の meta.json）、
 * count は WP の数。分からなければ null（前の版で入れた行）
 */
data class RecentFile(
    val uri: String,
    val name: String,
    val openedAtMs: Long,
    val entry: String? = null,
    val startMs: Long? = null,
    val comment: String? = null,
    val count: Int? = null,
) {
    /** 同じ行か（ファイルとセッション） */
    fun sameAs(uri: String, entry: String?): Boolean = this.uri == uri && this.entry == entry
}

/**
 * 最近のファイル（20261104-D03。ファイルの画面の「最近のファイル」）。WP リストと軌跡で別々に持つ（保存の名前 key を分ける）。
 * 新しい順に max 件まで。同じファイルを開き直したら、いちばん上に移して時刻を新しくする。Android に依存しない。
 * 入れるのは、読み込めた（種類の合った）ファイルだけ（呼び出し側。違う種類のファイルは入れない）。
 * 読み取りの権限は呼び出し側が扱う: 履歴から外れたファイルは、shouldRelease で返してよいか確かめてから返す。
 */
class RecentFiles(private val kv: KeyValueStore, private val key: String, private val max: Int = Tuning.RECENT_FILES_MAX) {

    /** 新しい順 */
    fun list(): List<RecentFile> = decode(kv.get(key))

    /**
     * 開いたファイルを入れる（いちばん上。前からあれば移す）。
     * @return 入りきらずに外れたファイル（古い順の後ろから。権限を返すか確かめるため）
     */
    fun add(file: RecentFile): List<RecentFile> {
        // 同じ行（ファイルとセッション）は移す。セッションを選んだ zip なら、セッションの分からない前の行（entry が null）も外す
        val all = listOf(file) + list().filter { !it.sameAs(file.uri, file.entry) && !(file.entry != null && it.sameAs(file.uri, null)) }
        save(all.take(max))
        return all.drop(max)
    }

    /**
     * ファイルを開いた結果を反映する: 読み込めた（error が null）なら入れる。違う種類のファイル（FileKindException。20261103-D01）なら
     * 入れない（前から入っていれば消す）。ほかの理由で読めなかったときは変えない（次に画面を開いたとき「開けません」になる）。
     * @return この履歴から外れたファイル（URI の文字。入りきらなかった・消した）
     */
    fun recordOpen(file: RecentFile, error: Throwable?): List<String> = when {
        error == null -> add(file).map { it.uri }
        error is FileKindException -> removeAll(file.uri).map { it.uri }.distinct()
        else -> emptyList()
    }

    /** ✕ で消す（ファイルとセッション。entry が null なら zip でない・セッションの分からない行）。消したものを返す（なければ null） */
    fun remove(uri: String, entry: String? = null): RecentFile? {
        val now = list()
        val hit = now.firstOrNull { it.sameAs(uri, entry) } ?: return null
        save(now.filter { !it.sameAs(uri, entry) })
        return hit
    }

    /** そのファイルの行を全部消す（違う種類のファイルだったとき）。消したものを返す */
    fun removeAll(uri: String): List<RecentFile> {
        val now = list()
        val hit = now.filter { it.uri == uri }
        if (hit.isNotEmpty()) save(now.filter { it.uri != uri })
        return hit
    }

    /** 行の中身を足す・直す（20261209-D06。開ける数・WP の数を確かめたあと）。順は変えない。なければ何もしない */
    fun update(file: RecentFile) {
        val now = list()
        if (now.none { it.sameAs(file.uri, file.entry) }) return
        save(now.map { if (it.sameAs(file.uri, file.entry)) file else it })
    }

    private fun save(files: List<RecentFile>) {
        if (files.isEmpty()) kv.remove(key) else kv.put(key, encode(files))
    }

    companion object {
        private val CONTROL = Regex("[\\t\\r\\n]+")

        /**
         * 保存の文字: 1 行に 1 件（新しい順）。「時刻 TAB URI TAB 名前」。20261209-D06 から、その後ろに
         * 「TAB セッション TAB 最初の点の時刻 TAB コメント TAB WP の数」（分からない所は空）。名前・コメントの中のタブ・改行は空白にする
         * （URI・セッションはタブ・改行を含まない）。読めない行は飛ばす。前の版の 3 つの欄だけの行も読む（足した欄は null）
         */
        fun encode(files: List<RecentFile>): String = files.joinToString("\n") {
            listOf(
                it.openedAtMs.toString(), it.uri, it.name.replace(CONTROL, " "),
                it.entry.orEmpty(), it.startMs?.toString().orEmpty(), it.comment?.replace(CONTROL, " ").orEmpty(), it.count?.toString().orEmpty(),
            ).joinToString("\t").trimEnd('\t')
        }

        fun decode(s: String?): List<RecentFile> {
            if (s.isNullOrEmpty()) return emptyList()
            return s.split('\n').mapNotNull { line ->
                val p = line.split('\t', limit = 7)
                val t = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val uri = p.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                RecentFile(
                    uri, p.getOrNull(2).orEmpty(), t,
                    entry = p.getOrNull(3)?.takeIf { it.isNotEmpty() },
                    startMs = p.getOrNull(4)?.toLongOrNull(),
                    comment = p.getOrNull(5)?.takeIf { it.isNotEmpty() },
                    count = p.getOrNull(6)?.toIntOrNull(),
                )
            }.distinctBy { it.uri to it.entry }
        }

        /**
         * ファイルの読み取りの権限を返してよいか（20261104-D03。前回のファイルの決まり LastFileMemory.shouldRelease の、見るファイルを増やした）:
         * まだ使っているファイル inUse（WP リストと軌跡の、最近のファイル・前回のファイル（読み込み中のファイル））のどれでもなければ返す
         */
        fun shouldRelease(uri: String, inUse: Collection<String?>): Boolean = uri !in inUse
    }
}
