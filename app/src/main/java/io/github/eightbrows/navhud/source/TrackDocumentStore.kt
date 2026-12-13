package io.github.eightbrows.navhud.source

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import io.github.eightbrows.navhud.core.io.FileKind
import io.github.eightbrows.navhud.core.io.FileKindException
import io.github.eightbrows.navhud.core.io.FileKinds
import io.github.eightbrows.navhud.core.io.SessionZip
import io.github.eightbrows.navhud.core.io.StepsLoad
import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.io.TrackParseResult
import io.github.eightbrows.navhud.core.io.ZipSession

/**
 * 読み込んだトラック。displayName は画面のひとことに出す名前（zip は「ファイル名 / セッションの名前」）。
 * fileName はファイルの名前だけ、session は zip のセッションの名前（zip でなければ null）。
 * steps は同じセッションの歩数（steps.csv。zip のときだけ読む）
 */
data class LoadedTrack(
    val uri: Uri, val displayName: String, val result: TrackParseResult,
    val fileName: String = displayName, val session: String? = null,
    val steps: StepsLoad = StepsLoad.NONE,
    /** zip の中の track.csv の名前（zip でなければ null）と、セッションのコメント（meta.json。なければ空） */
    val entry: String? = null,
    val comment: String = "",
)

/** GpsLogger の zip の中のセッションの一覧（どれを再生するか選んでもらう）。 */
data class ZipSessions(val uri: Uri, val displayName: String, val sessions: List<ZipSession>)

/** ファイルを開いた結果: そのまま再生できるトラックか、zip のセッションの一覧。 */
sealed interface OpenedTrack {
    data class Track(val track: LoadedTrack) : OpenedTrack
    data class Sessions(val zip: ZipSessions) : OpenedTrack
}

/**
 * リプレイ用のファイル（track.csv か GpsLogger の zip）の覚えと読み込み（§6.7）。
 * ACTION_OPEN_DOCUMENT で選んだ URI の読み取り権限を永続化し、次回の起動で再利用する。
 * zip のときは、選んだセッション（zip の中の track.csv の名前）も覚える。
 */
class TrackDocumentStore(context: Context) : DocumentMemory(context, PREFS, KEY_URI, KEY_RECENT, KEY_ENTRY) {

    /** 前回選んだ zip のセッション（zip の中の track.csv の名前）。zip でない・まだ選んでいないなら null */
    val savedEntry: String? get() = memory.entry

    /** zip の中で選んだセッションを覚える。 */
    fun rememberEntry(entryName: String) = memory.rememberEntry(entryName)

    init {
        // 前の版の、軌跡と WP の組の覚え（今は使わない）を消す
        if (prefs.contains(KEY_PAIRS)) prefs.edit { remove(KEY_PAIRS) }
    }

    /**
     * URI のファイルを開く。ファイル削除・権限失効などで読めなければ例外を投げる。WP リストのファイルなら FileKindException。ブロッキングなので IO スレッドで呼ぶ。
     * - track.csv: そのまま読む。歩数は読まない（ファイルを 1 つだけ選んでもらうので、同じフォルダの steps.csv を読む権限がない）。
     * - zip（先頭が PK）: entryName のセッションがあればそれを読む。なければ（選んでいない・見つからない）セッションの一覧を返す。
     *   中身は展開せず、必要な track.csv と、同じセッションの steps.csv・meta.json だけを流し読みする。
     * @throws io.github.eightbrows.navhud.core.io.SessionZipException 壊れた zip、track.csv のない zip
     */
    fun open(uri: Uri, entryName: String?): OpenedTrack {
        val name = displayName(uri)
        // 先頭で見分ける: WP リスト（lat・lon の CSV・<wpt> のある GPX）なら読み込まない
        val head = stream(uri).use { FileAccess.readUpTo(it, FileKinds.HEAD_BYTES) }
        if (FileKinds.detect(head) == FileKind.WAYPOINTS) throw FileKindException(FileKind.WAYPOINTS, name)
        if (!SessionZip.isZip(head.copyOf(minOf(head.size, 4)))) {
            return OpenedTrack.Track(LoadedTrack(uri, name, stream(uri).use { TrackCsv.parse(it) }))
        }
        if (entryName != null) {
            stream(uri).use { SessionZip.readSession(it, entryName) }?.let { data ->
                val session = SessionZip.sessionName(entryName)
                return OpenedTrack.Track(
                    LoadedTrack(uri, if (session.isEmpty()) name else "$name / $session", data.track, name, session.ifEmpty { null }, data.steps, entryName, data.comment),
                )
            }
        }
        return OpenedTrack.Sessions(ZipSessions(uri, name, stream(uri).use { SessionZip.list(it) }))
    }

    /** Download フォルダを最初に開くファイル選択。 */
    class OpenTrackDocument : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: Context, input: Array<String>): Intent =
            super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, FileAccess.DOWNLOADS_URI)
    }

    companion object {
        private const val PREFS = "replay"
        private const val KEY_URI = "track_uri"
        private const val KEY_ENTRY = "track_zip_entry"
        private const val KEY_RECENT = "track_recent"
        private const val KEY_PAIRS = "track_wp_pairs"

        /** CSV は端末によって MIME が違うので広めに受ける。GpsLogger の zip も選べる。 */
        val MIME_TYPES = arrayOf(
            "text/*", "application/csv", "application/octet-stream",
            "application/zip", "application/x-zip-compressed", "application/x-zip",
        )
    }
}
