package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileSource

/** 端末の中に置いた設定ファイル 1 つ（id はファイルの名前に使う。作った順に並ぶ） */
data class StoredSettingsFile(val id: String, val doc: SettingsFileDoc)

/**
 * 設定ファイルの置き場所（アプリでは SharedPreferences とアプリの領域のファイル。テストでは覚えるだけ）。
 * 「自分の設定」の値は saveMine でだけ書く（SettingsLibrary は、自分の設定を使っているときの設定画面の変更でだけ呼ぶ）
 */
interface SettingsLibraryBackend {
    /** 自分の設定（今までの保存の設定）を読む。移動のプリセットの選択（travelMode）もここ */
    fun loadMine(): NavSettings

    /** 自分の設定に書く（設定画面で変えたとき。自分の設定を使っているときだけ） */
    fun saveMine(s: NavSettings)

    /** 移動のプリセットの選択だけを書く（ほかの設定ファイルを使っているとき。選択は設定ファイルで切り替えない） */
    fun saveTravelMode(m: TravelMode)

    /** 自分の設定のコメント（値ではない。名前は変えられない） */
    var mineComment: String

    /** 自分の設定の識別名（20261209-D05。値ではない。null は初期値（画面の言語の「自端末」。20261209-D05 は「自分」）） */
    var mineShortName: String?

    /** 自端末の設定の、設定を変えた回数（20261212-D07。値ではない） */
    var mineCounts: Map<String, Int>

    /** 使っている設定ファイルの id（null は自分の設定） */
    var activeId: String?

    /** ほかの設定ファイル（作った順） */
    fun files(): List<StoredSettingsFile>
    fun writeFile(f: StoredSettingsFile)
    fun deleteFile(id: String)

    /** 新しい id（今までのどれとも違い、作った順に並ぶ） */
    fun newId(): String
}

/**
 * 設定ファイルの一覧と切り替え（20261209-D04。SPEC §5.7）。
 * - 「自端末の設定」（20261209-D06 から。前の「自分の設定」）はどの操作（読み込み・切り替え・複製・削除・設定ファイル名・識別名・コメントの変更）でも値を書き換えない。
 *   消せない・設定ファイル名を変えられない（識別名とコメントは変えられる。値ではない。20261209-D05）
 * - どの設定ファイルにも識別名（4 文字まで・空は不可。20261209-D05）がある。自分の設定の初期値は画面の言語の「自端末」（20261209-D06。前は「自分」）
 * - ほかの設定ファイルを使っている間、設定画面で変えた所はその設定ファイルに書く
 * - 切り替えても移動のプリセットの選択（自動車・歩行・カスタム）は変えない
 * - ほかの設定ファイルは 10 個まで（いっぱいのときの読み込み・複製は止める）
 */
class SettingsLibrary(private val b: SettingsLibraryBackend) {

    /**
     * 一覧の 1 行（自分の設定が先頭）。自分の設定の name は空（画面の言語の「自分の設定」で出す）、
     * shortName は覚えていなければ空（画面の言語の「自分」で出す）
     */
    data class Row(val id: String, val name: String, val shortName: String, val comment: String, val active: Boolean, val isMine: Boolean)

    sealed interface AddResult {
        data class Added(val id: String, val name: String) : AddResult

        /** いっぱい（ほかの設定ファイルが MAX_FILES 個）。どれかを消すように知らせて止める */
        data object Full : AddResult
    }

    val activeId: String? get() = b.activeId?.takeIf { id -> b.files().any { it.id == id } }
    val isMineActive: Boolean get() = activeId == null
    val isFull: Boolean get() = b.files().size >= SettingsFileNames.MAX_FILES

    fun rows(mineName: String): List<Row> {
        val active = activeId
        return listOf(Row(MINE, mineName, b.mineShortName.orEmpty(), b.mineComment, active == null, true)) +
            b.files().map { Row(it.id, it.doc.name, it.doc.shortName, it.doc.comment, it.id == active, false) }
    }

    /** 自分の設定の識別名（覚えていなければ mineDefault） */
    fun mineShortName(mineDefault: String): String = b.mineShortName?.takeIf { it.isNotEmpty() } ?: mineDefault

    fun file(id: String): StoredSettingsFile? = b.files().firstOrNull { it.id == id }

    /** 使っている設定（起動のとき）。ほかの設定ファイルなら、移動のプリセットの選択は自分の設定の保存のもの */
    fun loadActive(): NavSettings {
        val mine = b.loadMine()
        val f = activeId?.let(::file) ?: return mine
        return settingsOf(f.doc.values, mine.travelMode)
    }

    /** id の設定（移動のプリセットは mode にする）。自分の設定は保存のまま読む */
    fun settingsOf(id: String, mode: TravelMode): NavSettings =
        if (id == MINE) b.loadMine().selectTravelMode(mode) else settingsOf(file(id)?.doc?.values.orEmpty(), mode)

    /** 設定画面で変えたとき: 使っている設定ファイルに書く */
    fun save(s: NavSettings) {
        val f = activeId?.let(::file)
        if (f == null) {
            b.saveMine(s)
        } else {
            b.writeFile(f.copy(doc = f.doc.copy(values = valuesOf(s))))
            b.saveTravelMode(s.travelMode)
        }
    }

    /** 切り替える（すぐその設定で動かす）。返す設定は移動のプリセットを mode のままにしたもの。何も書かない（選んでいる id だけ） */
    fun switchTo(id: String, mode: TravelMode): NavSettings {
        b.activeId = if (id == MINE || file(id) == null) null else id
        return settingsOf(activeId ?: MINE, mode)
    }

    /**
     * 複製: 「○○のコピー」（同じ名前があれば番号）で一覧に足す。識別名とコメントは元のものを写す（20261209-D05）。
     * 自分の設定も複製できる（識別名は今の自分の設定の識別名。mineShort は覚えていないときの「自分」）
     */
    fun duplicate(id: String, copyName: (String) -> String, mineName: String, mineShort: String): AddResult {
        val src = if (id == MINE) SettingsFileDoc(mineName, mineShortName(mineShort), b.mineComment, valuesOf(b.loadMine()), counts = b.mineCounts)
        else file(id)?.doc?.copy(source = SettingsFileSource()) ?: return AddResult.Full
        return add(src.copy(name = copyName(src.name)), mineName)
    }

    /**
     * 読み込んだ設定ファイルを足す（同じ名前があれば番号を付ける）。値は今の版で読める形にそろえる（読めない項目は落とす）。
     * 識別名は読み込みで確かめてあるもの（ここでも空・長すぎるときは設定ファイル名から作る）
     */
    fun add(doc: SettingsFileDoc, mineName: String): AddResult {
        if (isFull) return AddResult.Full
        val names = rows(mineName).map { it.name }
        val name = SettingsFileNames.unique(SettingsFileNames.cleanName(doc.name).ifEmpty { mineName }, names)
        val short = SettingsFileNames.cleanShortName(doc.shortName).takeIf { SettingsFileNames.checkShortName(it) == SettingsFileNames.ShortNameCheck.OK }
            ?: SettingsFileNames.shortNameFromName(name)
        val id = b.newId()
        b.writeFile(
            StoredSettingsFile(
                id,
                doc.copy(
                    name = name, shortName = short, comment = SettingsFileNames.cleanComment(doc.comment), values = valuesOf(settingsOf(doc.values, TravelMode.CAR)),
                    counts = ChangeCounts.clean(doc.counts),
                ),
            ),
        )
        return AddResult.Added(id, name)
    }

    /** 消す（自分の設定は消せない）。使っている設定ファイルを消したら自分の設定に戻し、その設定を返す（ほかは null） */
    fun delete(id: String, mode: TravelMode): NavSettings? {
        if (id == MINE || file(id) == null) return null
        val wasActive = activeId == id
        b.deleteFile(id)
        if (!wasActive) return null
        b.activeId = null
        return b.loadMine().selectTravelMode(mode)
    }

    /** 設定ファイル名を変える（自分の設定は変えられない。空なら変えない） */
    fun rename(id: String, name: String) {
        val f = file(id) ?: return
        val n = SettingsFileNames.cleanName(name)
        if (n.isNotEmpty()) b.writeFile(f.copy(doc = f.doc.copy(name = n)))
    }

    /**
     * 識別名を変える（20261209-D05。自分の設定も変えられる。値は書き換えない）。空・SHORT_MAX 文字を超えるときは変えずに false
     */
    fun setShortName(id: String, shortName: String): Boolean {
        if (SettingsFileNames.checkShortName(shortName) != SettingsFileNames.ShortNameCheck.OK) return false
        val v = SettingsFileNames.cleanShortName(shortName)
        if (id == MINE) { b.mineShortName = v; return true }
        val f = file(id) ?: return false
        b.writeFile(f.copy(doc = f.doc.copy(shortName = v)))
        return true
    }

    /** コメントを変える（自分の設定も変えられる。値は書き換えない） */
    fun setComment(id: String, comment: String) {
        val c = SettingsFileNames.cleanComment(comment)
        if (id == MINE) { b.mineComment = c; return }
        val f = file(id) ?: return
        b.writeFile(f.copy(doc = f.doc.copy(comment = c)))
    }

    /**
     * 書き出す中身（20261209-D06 から一覧の行の設定ファイル id。今使っているものに限らない）。値はその設定ファイルの変えた所だけ
     * （自分の設定は保存の値。使っている設定ファイルは設定画面で変えるたびに書いてあるので、保存の値が今の値）。識別名はいつも入る。
     * id の設定ファイルがなければ null
     */
    fun exportDoc(id: String, mineName: String, mineShort: String, source: SettingsFileSource): SettingsFileDoc? {
        if (id == MINE) return SettingsFileDoc(mineName, mineShortName(mineShort), b.mineComment, valuesOf(b.loadMine()), source, b.mineCounts)
        val f = file(id) ?: return null
        return SettingsFileDoc(f.doc.name, f.doc.shortName, f.doc.comment, valuesOf(settingsOf(f.doc.values, TravelMode.CAR)), source, f.doc.counts)
    }

    // ---- 設定を変えた回数（20261212-D07。設定ファイルごと。自端末の設定も）----

    /** 今使っている設定ファイルの回数 */
    fun counts(): Map<String, Int> = activeId?.let(::file)?.doc?.counts ?: b.mineCounts

    /** 今使っている設定ファイルの、items のそれぞれに 1 を足す（値は書き換えない） */
    fun addCounts(items: Collection<String>) {
        if (items.isEmpty()) return
        setCounts(ChangeCounts.add(counts(), items))
    }

    /** 今使っている設定ファイルの回数を全部 0 にする（開発者モードの「回数を 0 に戻す」） */
    fun resetCounts() = setCounts(emptyMap())

    private fun setCounts(c: Map<String, Int>) {
        val f = activeId?.let(::file)
        if (f == null) b.mineCounts = c else b.writeFile(f.copy(doc = f.doc.copy(counts = c)))
    }

    /** 書き出すファイルの名前に使う設定ファイル名（20261209-D06。自分の設定は mineName。なければ null） */
    fun nameOf(id: String, mineName: String): String? = if (id == MINE) mineName else file(id)?.doc?.name

    /**
     * 自分の設定の識別名の置き換え（20261209-D06。「自分」→「自端末」）: 保存してある識別名が前の初期値（「自分」・英語の「Mine」）のままなら、
     * 覚えを消して今の初期値（画面の言語の「自端末」）にする。利用者が自分で変えていたら、そのまま。置き換えたら true
     */
    fun migrateMineShortName(): Boolean {
        if (b.mineShortName !in OLD_MINE_SHORT_NAMES) return false
        b.mineShortName = null
        return true
    }

    companion object {
        /** 自分の設定の id */
        const val MINE = "mine"

        /** 前の版（20261209-D05）の自分の設定の識別名の初期値（日本語・英語）。migrateMineShortName で今の初期値にする */
        val OLD_MINE_SHORT_NAMES = setOf("自分", "Mine")

        /** 設定ファイルの値（保存の形 2。初期値から変えた所だけ。settingsFormat・travelMode は入れない） */
        fun valuesOf(s: NavSettings): Map<String, String> =
            SettingsCodec.encode(s).filterKeys { it != SettingsCodec.KEY_FORMAT && it != "travelMode" }

        /** 設定ファイルの値を読む（移動のプリセットは mode にする。読めない値は初期値） */
        fun settingsOf(values: Map<String, String>, mode: TravelMode): NavSettings =
            SettingsCodec.decode(values + (SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT) + ("travelMode" to mode.name))
    }
}
