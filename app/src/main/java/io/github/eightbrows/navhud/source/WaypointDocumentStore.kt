package io.github.eightbrows.navhud.source

import android.content.Context
import android.net.Uri
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.FileKind
import io.github.eightbrows.navhud.core.io.FileKindException
import io.github.eightbrows.navhud.core.io.FileKinds
import io.github.eightbrows.navhud.core.io.WaypointCsv
import io.github.eightbrows.navhud.core.io.WaypointGpx
import io.github.eightbrows.navhud.core.io.WaypointParseResult
import io.github.eightbrows.navhud.core.model.Waypoint
import java.time.ZoneId

/** 読み込んだ WP リスト。 */
data class LoadedWaypoints(val uri: Uri, val displayName: String, val result: WaypointParseResult)

/**
 * WP リストのファイル（§6.5, §7）。アプリ内に DB は持たない。
 * 最後に読み込んだか書き出したファイルの URI を永続化し、起動時の「前回のリスト」で読み直す。
 */
class WaypointDocumentStore(context: Context) : DocumentMemory(context, PREFS, KEY_URI, KEY_RECENT) {

    /**
     * CSV か GPX を読む。中身で見分ける。軌跡のファイルなら FileKindException。ブロッキングなので IO スレッドで呼ぶ。
     */
    fun load(uri: Uri, zone: ZoneId): LoadedWaypoints {
        val bytes = stream(uri).use { it.readBytes() }
        // 中身が軌跡（track.csv・zip・<trk> だけの GPX）なら読み込まない
        if (FileKinds.detect(bytes) == FileKind.TRACK) throw FileKindException(FileKind.TRACK, displayName(uri))
        val result = if (WaypointGpx.looksLikeGpx(bytes)) WaypointGpx.parse(bytes, zone) else WaypointCsv.parse(bytes)
        return LoadedWaypoints(uri, displayName(uri), result)
    }

    /** CSV で書き出す（UTF-8 BOM 付き、CRLF）。ブロッキングなので IO スレッドで呼ぶ。 */
    fun save(uri: Uri, wps: List<Waypoint>): String {
        appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(WaypointCsv.encode(wps)) }
            ?: error(AppLanguage.localized(appContext).getString(R.string.err_file_write))
        return displayName(uri)
    }

    companion object {
        private const val PREFS = "waypoints"
        private const val KEY_URI = "list_uri"
        private const val KEY_RECENT = "list_recent"

        /** インポートで受ける MIME。GPX / CSV は端末によって MIME が違うので広めに受ける。 */
        val IMPORT_MIME_TYPES = arrayOf(
            "text/*",
            "application/csv",
            "application/gpx+xml",
            "application/xml",
            "application/octet-stream",
        )
        const val EXPORT_MIME_TYPE = "text/csv"
        const val EXPORT_DEFAULT_NAME = "waypoints.csv"
    }
}
