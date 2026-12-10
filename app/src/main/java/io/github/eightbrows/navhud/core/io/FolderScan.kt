package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning
import java.time.ZoneId

/** フォルダの中の 1 つ（20261209-D07）: 場所（URI の文字）・名前・大きさ [バイト]・更新日時 [epoch ms]・フォルダか */
data class FolderDoc(val uri: String, val name: String, val size: Long, val modifiedMs: Long, val isDir: Boolean = false)

/** ファイルの鍵（20261209-D07）: 場所・大きさ・更新日時。どれかが変わったら読み直す */
data class FileStamp(val uri: String, val size: Long, val modifiedMs: Long)

/**
 * フォルダの一覧の 1 行（20261209-D07。軌跡と WP を選ぶ画面）。軌跡は 1 セッション 1 行（zip に 2 つ入っていれば 2 行）。
 * entry は zip の中の track.csv の名前（zip でなければ null）、timeMs は軌跡の始まり（分からなければ null。画面は更新日時を出す）、
 * comment はセッションのコメント、count は WP の数
 */
data class ScanItem(
    val uri: String,
    val name: String,
    val size: Long,
    val modifiedMs: Long,
    val entry: String? = null,
    val timeMs: Long? = null,
    val comment: String? = null,
    val count: Int? = null,
) {
    val stamp: FileStamp get() = FileStamp(uri, size, modifiedMs)
}

/**
 * フォルダのスキャンの結果（20261209-D07）: フォルダ（ツリーの URI の文字）・フォルダの名前・スキャンした日時・行（新しい順）・
 * 見て違う種類だったファイル（次のスキャンで読み直さない）
 */
data class FolderScanResult(
    val folder: String,
    val folderName: String,
    val scannedAtMs: Long,
    val items: List<ScanItem>,
    val skipped: List<FileStamp> = emptyList(),
) {
    /** ファイルの数（zip の 2 つのセッションは 1 つ） */
    val fileCount: Int get() = items.map { it.uri }.distinct().size
}

/**
 * フォルダの一覧（20261209-D07。軌跡と WP を選ぶ画面の「フォルダ」）。フォルダの中だけを見る（下の階層は見ない）。
 * 軌跡は GpsLogger の zip と軌跡の CSV、WP は CSV と GPX（中身の見分けは FileKinds）。新しい順（更新日時）に max 行まで。
 * 前のスキャンで見たファイル（場所・大きさ・更新日時が同じ）は読み直さない。Android に依存しない
 */
object FolderScan {

    /** 名前で先に選ぶ（中身を読むのは、この名前のものだけ） */
    fun nameOk(name: String, want: FileKind): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (want) {
            FileKind.TRACK -> ext == "zip" || ext == "csv"
            FileKind.WAYPOINTS -> ext == "csv" || ext == "gpx"
            FileKind.UNKNOWN -> false
        }
    }

    /** 見るファイル: フォルダでなく、名前の合うもの。更新日時の新しい順（同じなら名前の順） */
    fun candidates(docs: List<FolderDoc>, want: FileKind): List<FolderDoc> =
        docs.filter { !it.isDir && nameOk(it.name, want) }.sortedWith(compareBy<FolderDoc>({ -it.modifiedMs }, { it.name }))

    /**
     * スキャンする。
     * @param previous 前のスキャンの結果（なければ null）。場所・大きさ・更新日時が同じファイルは、その行（違う種類だったものは飛ばす）を使う
     * @param inspect ファイルの中身を見て行を作る（違う種類・読めないなら空）
     */
    fun scan(
        folder: String,
        folderName: String,
        docs: List<FolderDoc>,
        want: FileKind,
        previous: FolderScanResult?,
        nowMs: Long,
        max: Int = Tuning.PICKER_FOLDER_MAX,
        inspect: (FolderDoc) -> List<ScanItem>,
    ): FolderScanResult {
        val prevItems = previous?.takeIf { it.folder == folder }?.items.orEmpty().groupBy { it.stamp }
        val prevSkipped = previous?.takeIf { it.folder == folder }?.skipped.orEmpty().toSet()
        val items = ArrayList<ScanItem>()
        val skipped = ArrayList<FileStamp>()
        for (doc in candidates(docs, want)) {
            if (items.size >= max) break
            val stamp = FileStamp(doc.uri, doc.size, doc.modifiedMs)
            val rows = when {
                stamp in prevSkipped -> emptyList()
                else -> prevItems[stamp]?.map { it.copy(name = doc.name) } ?: inspect(doc)
            }
            if (rows.isEmpty()) skipped += stamp else items += rows
        }
        return FolderScanResult(folder, folderName, nowMs, items.take(max), skipped)
    }

    /**
     * 軌跡のフォルダの CSV: 先頭（FileKinds.HEAD_BYTES まで）で見分け、軌跡なら 1 行（始まりは先頭の最初の点）。違う種類なら空
     */
    fun trackCsv(doc: FolderDoc, head: ByteArray): List<ScanItem> {
        if (FileKinds.detect(head) != FileKind.TRACK || SessionZip.isZip(head.copyOf(minOf(head.size, 4)))) return emptyList()
        val text = String(head, Charsets.UTF_8)
        // 途中で切れた最後の行は使わない
        val whole = if (head.size >= FileKinds.HEAD_BYTES) text.substringBeforeLast('\n') else text
        val start = runCatching { TrackCsv.summarize(whole.lineSequence()).startMs }.getOrNull()
        return listOf(ScanItem(doc.uri, doc.name, doc.size, doc.modifiedMs, timeMs = start))
    }

    /** 軌跡のフォルダの zip: セッションごとに 1 行（SessionZip.peek の結果。セッションがなければ空） */
    fun trackZip(doc: FolderDoc, sessions: List<SessionPeek>): List<ScanItem> =
        sessions.map { ScanItem(doc.uri, doc.name, doc.size, doc.modifiedMs, it.entryName, it.startMs, it.comment.ifEmpty { null }) }

    /** WP のフォルダの CSV・GPX: 中身全部で見分けて数える。WP リストでなければ・読めなければ・WP が 0 なら空 */
    fun waypoints(doc: FolderDoc, bytes: ByteArray, zone: ZoneId): List<ScanItem> {
        if (FileKinds.detect(bytes) == FileKind.TRACK) return emptyList()
        val gpx = WaypointGpx.looksLikeGpx(bytes)
        if (!gpx && FileKinds.detect(bytes) != FileKind.WAYPOINTS) return emptyList()
        val n = runCatching { (if (gpx) WaypointGpx.parse(bytes, zone) else WaypointCsv.parse(bytes)).waypoints.size }.getOrNull() ?: return emptyList()
        if (n == 0) return emptyList()
        return listOf(ScanItem(doc.uri, doc.name, doc.size, doc.modifiedMs, count = n))
    }

    // ---- 覚えておく形（アプリのキャッシュに置く） ----

    private val CONTROL = Regex("[\\t\\r\\n]+")
    private fun clean(s: String) = s.replace(CONTROL, " ")

    /**
     * 文字にする: 1 行目「F TAB フォルダ TAB フォルダの名前 TAB スキャンした日時」、行は
     * 「I TAB 場所 TAB 名前 TAB 大きさ TAB 更新日時 TAB セッション TAB 始まり TAB コメント TAB WP の数」、違う種類は「X TAB 場所 TAB 大きさ TAB 更新日時」
     */
    fun encode(r: FolderScanResult): String = buildString {
        append("F\t").append(r.folder).append('\t').append(clean(r.folderName)).append('\t').append(r.scannedAtMs).append('\n')
        for (i in r.items) {
            append(
                listOf(
                    "I", i.uri, clean(i.name), i.size.toString(), i.modifiedMs.toString(), i.entry.orEmpty(),
                    i.timeMs?.toString().orEmpty(), i.comment?.let(::clean).orEmpty(), i.count?.toString().orEmpty(),
                ).joinToString("\t"),
            ).append('\n')
        }
        for (s in r.skipped) append("X\t").append(s.uri).append('\t').append(s.size).append('\t').append(s.modifiedMs).append('\n')
    }

    /** encode の逆。読めなければ null（キャッシュがないのと同じ） */
    fun decode(text: String?): FolderScanResult? {
        if (text.isNullOrEmpty()) return null
        val lines = text.split('\n').filter { it.isNotEmpty() }
        val h = lines.firstOrNull()?.split('\t') ?: return null
        if (h.size != 4 || h[0] != "F") return null
        val at = h[3].toLongOrNull() ?: return null
        val items = ArrayList<ScanItem>()
        val skipped = ArrayList<FileStamp>()
        for (l in lines.drop(1)) {
            val p = l.split('\t')
            when {
                p[0] == "I" && p.size == 9 -> {
                    val size = p[3].toLongOrNull() ?: continue
                    val mod = p[4].toLongOrNull() ?: continue
                    items += ScanItem(p[1], p[2], size, mod, p[5].ifEmpty { null }, p[6].toLongOrNull(), p[7].ifEmpty { null }, p[8].toIntOrNull())
                }
                p[0] == "X" && p.size == 4 -> {
                    skipped += FileStamp(p[1], p[2].toLongOrNull() ?: continue, p[3].toLongOrNull() ?: continue)
                }
            }
        }
        return FolderScanResult(h[1], h[2], at, items, skipped)
    }
}
