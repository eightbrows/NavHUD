package io.github.eightbrows.navhud.ui

import android.app.Application
import android.net.Uri
import io.github.eightbrows.navhud.core.io.RecentFile
import io.github.eightbrows.navhud.core.io.RecentFiles
import io.github.eightbrows.navhud.source.DocumentMemory
import io.github.eightbrows.navhud.source.FileAccess
import io.github.eightbrows.navhud.source.TrackDocumentStore
import io.github.eightbrows.navhud.source.WaypointDocumentStore

/**
 * 軌跡と WP のファイルの覚え（前回のファイル・最近のファイル）と、読み書きの権限を返す決まり。
 * 権限を返すのは、軌跡・WP のどちらの覚えにもなくなったファイルだけ（RecentFiles.shouldRelease）
 */
class OpenedFiles(private val app: Application) {

    val tracks = TrackDocumentStore(app)
    val waypoints = WaypointDocumentStore(app)

    /**
     * 開いた結果を最近のファイルに反映する（RecentFiles.recordOpen）: 読めたら入れ、違う種類のファイルなら入れない（入っていれば消す）。
     * 軌跡はセッション・最初の点の時刻・コメント、WP は数も入れる
     */
    fun record(
        memory: DocumentMemory, uri: Uri, name: String, error: Throwable? = null,
        entry: String? = null, startMs: Long? = null, comment: String? = null, count: Int? = null,
    ) = record(memory, RecentFile(uri.toString(), name, System.currentTimeMillis(), entry, startMs, comment?.ifEmpty { null }, count), error)

    fun record(memory: DocumentMemory, file: RecentFile, error: Throwable? = null) = releaseUnused(memory.recordRecent(file, error))

    /** 前回のファイルを忘れる（読めなかったとき・クリアしたとき） */
    fun forget(memory: DocumentMemory) = releaseUnused(listOf(memory.forget()))

    /** 最近のファイルから消す（✕） */
    fun removeRecent(memory: DocumentMemory, uri: String, entry: String? = null) {
        memory.removeRecent(uri, entry)
        releaseUnused(listOf(uri))
    }

    /** どこにも使っていないファイルの権限を返す */
    fun releaseUnused(uris: Collection<String?>) {
        val inUse = tracks.inUse() + waypoints.inUse()
        uris.filterNotNull().distinct().filter { RecentFiles.shouldRelease(it, inUse) }.forEach { FileAccess.release(app, it) }
    }
}
