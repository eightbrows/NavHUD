package io.github.eightbrows.navhud.ui

import android.net.Uri
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.CoordinateText
import io.github.eightbrows.navhud.core.io.FileKindException
import io.github.eightbrows.navhud.core.io.StartupWaypoints
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.TemporaryWaypoints
import io.github.eightbrows.navhud.core.nav.WaypointTimes
import io.github.eightbrows.navhud.core.view.LoadSummary
import io.github.eightbrows.navhud.source.AppLanguage
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** WP リストのファイルと、WP 関連の画面の状態。 */
data class WaypointUiState(
    /** 読み込んだか書き出したファイルの名前。リストなしなら null */
    val listName: String? = null,
    /** 未エクスポートの編集がある */
    val dirty: Boolean = false,
    val message: UiText? = null,
    /** 「前回のリスト」がある */
    val hasSavedList: Boolean = false,
    val loading: Boolean = false,
) {
    /**
     * WP リストをクリアしたあと: リストを読み込んでいないとき（起動のときに前回のリストを開かなかったとき）と同じ。
     * 前回のリストはない
     */
    fun cleared(message: UiText?): WaypointUiState =
        WaypointUiState(hasSavedList = false, message = message)
}

/** WP の係（§5.4, §6.4, §6.5）: WP リストのファイルを開く・外す・書き出す、一覧の編集 */
class WaypointController(private val core: NavCore, private val files: OpenedFiles, private val replay: ReplayController) {

    private val store get() = files.waypoints

    private val _wp = MutableStateFlow(WaypointUiState(hasSavedList = store.savedUri != null))
    val state: StateFlow<WaypointUiState> = _wp.asStateFlow()

    private val waypoints: List<Waypoint> get() = core.engine.state.waypoints

    /** 起動のとき: 前回のリストがあれば開く（なければ WP なしで始める。core の StartupWaypoints） */
    fun openPrevious() {
        if (StartupWaypoints.openPrevious(store.savedUri != null)) store.savedUri?.let { load(it, isSaved = true) }
    }

    fun load(uri: Uri, isSaved: Boolean) {
        _wp.value = _wp.value.copy(loading = true, message = null)
        core.scope.launch {
            runCatching { withContext(Dispatchers.IO) { store.load(uri, core.zone) } }
                .onSuccess { loaded ->
                    store.remember(uri, writable = false)
                    // 最近のファイル: 読み込めた（WP リストだった）ファイルだけ入れる
                    files.record(store, uri, loaded.displayName, count = loaded.result.waypoints.size)
                    core.publish(core.engine.setWaypoints(loaded.result.waypoints))
                    // ひとこと: 「WP 6 件（うち無効 1）を読み込みました（wp_profile.csv）」
                    val sum = LoadSummary.waypoints(loaded.result.waypoints)
                    core.showNotice(
                        if (sum.disabled > 0) uiText(R.string.notice_wp_loaded_disabled, sum.count.toString(), sum.disabled.toString(), loaded.displayName)
                        else uiText(R.string.notice_wp_loaded, sum.count.toString(), loaded.displayName),
                    )
                    val skipped = loaded.result.skippedLines
                    _wp.value = _wp.value.copy(
                        listName = loaded.displayName, dirty = false, loading = false, hasSavedList = true,
                        message = uiText(
                            R.string.msg_loaded, loaded.displayName, loaded.result.waypoints.size.toString(),
                            if (skipped > 0) uiText(R.string.msg_skipped_lines, skipped.toString()) else "",
                        ),
                    )
                }
                .onFailure { e ->
                    if (isSaved) files.forget(store)
                    // 違う種類のファイルだったら、最近のファイルに入れない（入っていれば消す）
                    if (e is FileKindException) files.record(store, uri, e.fileName, e)
                    val what = uiText(if (isSaved) R.string.what_last_list else R.string.what_chosen_file)
                    // 軌跡のファイルだった: 読み込まずに知らせる（前回のリストのときも同じ）
                    val message = waypointOpenError(e, what)
                    if (e is FileKindException) core.showNotice(message)
                    _wp.value = _wp.value.copy(
                        loading = false, hasSavedList = store.savedUri != null,
                        message = message,
                    )
                }
        }
    }

    /**
     * WP リストを外す: リストを空にし、前回のリストの覚えも消す（次の起動では自動で開かない）。書き出していない編集も消える（確認は画面の側で出す）。
     * 画面はリストを読み込んでいないときと同じ。message は WP設定の画面に出すひとこと
     */
    fun clear(message: UiText? = uiText(R.string.msg_wp_cleared)) {
        files.forget(store)
        core.publish(core.engine.setWaypoints(emptyList()))
        _wp.value = _wp.value.cleared(message)
    }

    fun clearMessage() {
        _wp.value = _wp.value.copy(message = null)
    }

    /** エクスポート（CSV）。キャンセルなら null。 */
    fun export(uri: Uri?) {
        if (uri == null) return
        val wps = waypoints
        core.scope.launch {
            runCatching { withContext(Dispatchers.IO) { store.save(uri, wps) } }
                .onSuccess { name ->
                    store.remember(uri, writable = true)
                    _wp.value = _wp.value.copy(
                        listName = name, dirty = false, hasSavedList = true,
                        message = uiText(R.string.msg_exported, name, wps.size.toString()),
                    )
                }
                .onFailure { e -> _wp.value = _wp.value.copy(message = uiText(R.string.msg_export_failed, e.reason())) }
        }
    }

    /** 編集した WP リストを反映する。未エクスポートの編集ありにする。 */
    private fun edit(wps: List<Waypoint>, message: UiText? = null) {
        core.publish(core.engine.setWaypoints(wps))
        _wp.value = _wp.value.copy(dirty = true, message = message)
    }

    /** 新しい WP の名前の既定値（WP<番号>）。 */
    fun defaultName(): String = "WP${waypoints.size + 1}"

    fun add(wp: Waypoint) = edit(waypoints + wp, uiText(R.string.msg_added, wp.name))

    fun update(index: Int, wp: Waypoint) {
        if (index !in waypoints.indices) return
        edit(waypoints.toMutableList().also { it[index] = wp })
    }

    fun delete(index: Int) {
        if (index !in waypoints.indices) return
        val name = waypoints[index].name
        edit(waypoints.toMutableList().also { it.removeAt(index) }, uiText(R.string.msg_deleted, name))
    }

    fun move(from: Int, to: Int) {
        if (from !in waypoints.indices || to !in waypoints.indices || from == to) return
        edit(waypoints.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    fun setEnabled(index: Int, enabled: Boolean) {
        if (index !in waypoints.indices) return
        edit(waypoints.toMutableList().also { it[index] = it[index].copy(enabled = enabled) })
    }

    /** 逆順にする（§6.5）: 並びを反転し、到達済みをすべて解除する。 */
    fun reverse() {
        if (waypoints.size < 2) return
        edit(WaypointTimes.reverse(waypoints), uiText(R.string.msg_reversed))
    }

    /** 時刻を一括調整する（§6.5）。基準の WP（index）の目標時刻を target にして、前後を決め直す。 */
    fun adjustTimes(index: Int, target: LocalTime) {
        val next = WaypointTimes.adjust(waypoints, index, target)
        if (next == waypoints) return
        edit(next, uiText(R.string.msg_times_adjusted, waypoints[index].name))
    }

    /** クリップボードの座標（"34.69370, 135.50230"）から WP を追加する。 */
    fun paste(text: String?) {
        val ll = text?.let(CoordinateText::parse)
        if (ll == null) {
            _wp.value = _wp.value.copy(message = uiText(R.string.msg_no_clipboard_coord))
            return
        }
        add(Waypoint(defaultName(), ll.lat, ll.lon))
    }

    fun toggleReached(index: Int) = core.publish(core.engine.toggleReached(index))

    /** 開発用: トラックから仮 WP を入れる（WP リストが空のときだけ）。 */
    val canLoadTemporary: Boolean get() = waypoints.isEmpty() && replay.fixes.size >= 2

    fun loadTemporary() {
        if (!canLoadTemporary) return
        core.publish(core.engine.setWaypoints(TemporaryWaypoints.fromTrack(replay.fixes, core.zone)))
        _wp.value = _wp.value.copy(listName = AppLanguage.localized(core.app).getString(R.string.temp_wp_list), dirty = false, message = null)
    }
}

/** WP リストのファイルを開けなかったときの知らせ（軌跡のファイルだったときは、そう知らせる）。what は「選んだファイル」「前回のリスト」 */
internal fun waypointOpenError(e: Throwable, what: UiText): UiText =
    (e as? FileKindException)?.let { uiText(R.string.msg_not_wp_list, it.fileName) } ?: uiText(R.string.msg_read_failed, what, e.reason())
