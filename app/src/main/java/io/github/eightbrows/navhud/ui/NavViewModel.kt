package io.github.eightbrows.navhud.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.LastPositionSaver
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.replay.LiveClock
import io.github.eightbrows.navhud.core.replay.TickLoop
import io.github.eightbrows.navhud.core.settings.LaunchVersions
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.source.AppVersion
import io.github.eightbrows.navhud.source.BaseMapStore
import io.github.eightbrows.navhud.source.LiveLocationBus
import io.github.eightbrows.navhud.source.MaxElevStore
import io.github.eightbrows.navhud.source.NavLocationService
import io.github.eightbrows.navhud.source.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/**
 * 画面の元になるもの。NavState を StateFlow で公開する。LIVE は GPS（フォアグラウンドサービス）、REPLAY は track.csv。
 * 仕事は係に分ける: 再生（replay）・WP（waypoints）・設定（settings）・軌跡と WP を選ぶ画面（picker）。
 * ここに残すのは LIVE と INPUT の切り替え、時計の tick、地図の操作（縮尺・PAN）
 */
class NavViewModel(app: Application) : AndroidViewModel(app) {

    /** 起動のときに読んでおいたもの（AppStartup。画面は読み終わってからこのクラスを作る） */
    private val startup = AppStartup.get(app)
    private val settingsStore = startup.settingsStore
    private val fileStore = startup.fileStore
    private val library = startup.library

    /**
     * 版の覚え: 起動のとき 1 回。ほかの保存を書く前に、保存があるか（前の版から上げたか）を調べる（なので、ほかの係より先に作る）。
     * 前に使っていた版より新しい版に入った設定の項目に NEW を付ける（SettingsFilter.newItems）
     */
    val launchVersions: LaunchVersions = settingsStore.recordLaunch(AppVersion.name(app), SettingsStore.hasSaves(app))

    // 使っている設定ファイル（ふだんは自端末の設定）と INPUT（LIVE / REPLAY）で始める
    private val core = NavCore(app, viewModelScope, NavEngine(library.loadActive(), { ZoneId.systemDefault() }, settingsStore.input))
    private val files = OpenedFiles(app)

    val replay = ReplayController(core, files)
    val waypoints = WaypointController(core, files, replay)
    val settings = SettingsController(core, settingsStore, fileStore, library)
    val picker = PickerController(core, files, replay, waypoints)

    val state: StateFlow<NavState> get() = core.state
    val fixBlink: FixBlink get() = core.fixBlink
    val notices: StateFlow<List<UiText>> get() = core.notices
    val baseMap: StateFlow<BaseMap?> = core.baseMap.asStateFlow()

    private val _live = MutableStateFlow(LiveUiState())
    val live: StateFlow<LiveUiState> = _live.asStateFlow()

    private var panJob: Job? = null
    private var foreground = false

    /** 時計の tick（画面が前にある間だけ。core の TickLoop） */
    private val ticks = TickLoop(TICK_MS)

    /** 前回最後にいた位置を覚え直すか */
    private val lastPositionSaver = LastPositionSaver()
    private var lastLiveFix: Fix? = null

    init {
        // 位置が来るまでの地図の中心: 前回最後にいた位置、なければ皇居
        // （publish は、このクラスの全部の値ができてから動くよう、コルーチンで呼ぶ）
        LastPositionSaver.idleCenter(settingsStore.lastPosition).let { (lat, lon) ->
            core.engine.setIdleCenter(lat, lon)
            core.scope.launch { core.publish(core.engine.state) }
        }
        replay.openPrevious()
        waypoints.openPrevious()
        // LIVE: サービスが受け取った GPS の Fix
        core.scope.launch {
            LiveLocationBus.fixes.collect {
                if (core.kind == SourceKind.LIVE) {
                    core.publish(core.engine.onFix(it, LiveClock.nowMs()))
                    rememberPosition(it)
                }
            }
        }
        core.scope.launch {
            LiveLocationBus.gpsEnabled.collect { _live.value = _live.value.copy(gpsEnabled = it) }
        }
        // 最高標高のファイル（assets）を読む。読めたら地上高を出す
        core.scope.launch {
            val terrain = withContext(Dispatchers.IO) { MaxElevStore.load(core.app) }
            if (terrain != null) core.publish(core.engine.setTerrain(terrain))
        }
        // 背景地図のファイル（assets）を読む
        core.scope.launch {
            // 読むのはかたまりの見出しと点だけ。描くレイヤの線は、ここで（画面とは別のスレッドで）読んでから出す
            core.baseMap.value = withContext(Dispatchers.IO) { BaseMapStore.load(core.app).also { it.preload(core.engine.settings.mapLayersInUse()) } }
        }
    }

    /** LIVE の位置を、前回最後にいた位置として覚える（間引いて書く） */
    private fun rememberPosition(fix: Fix) {
        lastLiveFix = fix
        if (lastPositionSaver.shouldSave(fix)) settingsStore.lastPosition = fix.lat to fix.lon
    }

    override fun onCleared() {
        // 閉じるときは、間引いて書かなかった最後の位置も覚える
        lastLiveFix?.let { settingsStore.lastPosition = it.lat to it.lon }
    }

    // ---- LIVE（§6.8） ----

    /** 今の「現在時刻」。LIVE は端末の時刻、REPLAY は軌跡の時刻（軌跡がなければ null）。 */
    private fun nowMs(): Long? = if (core.kind == SourceKind.LIVE) LiveClock.nowMs() else replay.nowMs()

    /**
     * 画面が前面に来た（onStart）。時計の tick を始め（すぐ 1 回計算して出す）、LIVE なら位置のサービスを開始する。
     * tick は Fix が来ない欠損区間でも NO FIX とカウントダウンを進める
     */
    fun onForeground() {
        foreground = true
        ticks.start(core.scope) { first ->
            nowMs()?.let {
                val st = core.engine.onTick(it)
                // 裏から戻った最初の 1 回: 裏の間に位置の状態が変わっていたら、点滅は変わった時刻から数える
                // ほかの tick: 画面に出る値（時刻の秒・NO FIX・カウントダウンなど）が変わらなければ出さない
                if (first) core.publishResumed(st, core.engine.fixStatusSinceMs()) else core.publishTick(st, replay.seekRange())
            }
        }
        updateService()
    }

    /** 画面が裏に回った（onStop。画面を消したときも）。フォアグラウンドのみで動作する（§6.8）。裏の間は tick も止める */
    fun onBackground() {
        foreground = false
        ticks.stop()
        replay.pause()
        updateService()
    }

    /** 位置情報の権限の結果。FINE がなければ GPS_PROVIDER は使えない。 */
    fun onLocationPermission(fine: Boolean, coarse: Boolean) {
        val p = when {
            fine -> LocationPermission.GRANTED
            coarse -> LocationPermission.APPROXIMATE_ONLY
            else -> LocationPermission.DENIED
        }
        _live.value = _live.value.copy(permission = p)
        updateService()
    }

    /** LIVE ⇔ REPLAY。RATE の履歴・通過判定の記録はリセットし、WP の到達状態は残す。 */
    fun toggleSourceKind() = setSourceKind(if (core.kind == SourceKind.LIVE) SourceKind.REPLAY else SourceKind.LIVE)

    /** INPUT を変える（保存する）。 */
    fun setSourceKind(next: SourceKind) {
        if (next == core.kind) return
        settingsStore.input = next
        replay.pause()
        core.publish(core.engine.switchSource(next, playing = next == SourceKind.LIVE))
        if (next == SourceKind.REPLAY) replay.showCurrentFix()
        nowMs()?.let { core.publish(core.engine.onTick(it)) }
        updateService()
    }

    private fun updateService() {
        val ctx = core.app
        if (foreground && core.kind == SourceKind.LIVE && _live.value.permission == LocationPermission.GRANTED) {
            NavLocationService.start(ctx)
        } else {
            NavLocationService.stop(ctx)
        }
    }

    // ---- 縮尺・PAN ----

    /** 縮尺の ＋ / − / AUTO */
    fun zoomIn() {
        core.publish(core.engine.zoomIn())
        restartPanTimer()
    }

    fun zoomOut() {
        core.publish(core.engine.zoomOut())
        restartPanTimer()
    }

    /** 地図の 2 本指のタップ: − と同じ（いちばん広域の段では何もしない） */
    fun twoFingerTap() {
        val before = core.engine.state
        val after = core.engine.zoomOutByTwoFingerTap()
        if (after === before) return   // いちばん広域の段: 何もしない
        core.publish(after)
        restartPanTimer()
    }

    /** ピンチ（§6.12）: steps 段だけ ＋（正）か −（負）を押したのと同じ。 */
    fun zoomBy(steps: Int) {
        if (steps == 0) return
        core.publish(core.engine.zoomBy(steps))
        restartPanTimer()
    }

    /** 地図のダブルタップ: タップした所を基準に 1段詳細にして PAN にする。現在地に戻る時間は PAN と同じ。 */
    fun zoomInAt(xPx: Float, yPx: Float) {
        core.publish(core.engine.zoomInAt(xPx, yPx))
        restartPanTimer()
    }

    fun toggleAutoRange() = core.publish(core.engine.toggleAutoRange())

    /** HUD の描画領域が変わったとき（AUTO 縮尺は、次の WP がこの表示枠に収まる最小の段を選ぶ）。 */
    fun setViewport(viewport: HudViewport) = core.publish(core.engine.setViewport(viewport))

    /** PAN: ドラッグの量 [px] だけ地図を動かす。操作がないまま設定の秒数たったら現在地へ戻る。 */
    fun panBy(dxPx: Float, dyPx: Float) {
        core.publish(core.engine.panBy(dxPx, dyPx))
        restartPanTimer()
    }

    /** WP ボタンの長押し: その WP を地図の中心にした PAN にする。 */
    fun panToWaypoint(index: Int) {
        val wp = core.engine.state.waypoints.getOrNull(index) ?: return
        core.publish(core.engine.panTo(wp.lat, wp.lon))
        restartPanTimer()
    }

    /** 現在地の表示に戻る。 */
    fun endPan() {
        panJob?.cancel()
        core.publish(core.engine.endPan())
    }

    /** PAN の自動復帰の時計（端末の時計で数える。リプレイの一時停止中も戻る）。 */
    private fun restartPanTimer() {
        panJob?.cancel()
        if (core.engine.state.pan == null) return
        panJob = core.scope.launch {
            delay(core.engine.settings.panReturnSec * 1000L)
            core.publish(core.engine.endPan())
        }
    }

    companion object {
        private const val TICK_MS = Tuning.TICK_MS
    }
}

enum class LocationPermission {
    /** まだ聞いていない */
    UNKNOWN,
    GRANTED,

    /** おおよその位置だけ許可（GPS_PROVIDER は使えない） */
    APPROXIMATE_ONLY,
    DENIED,
}

/** LIVE の状態（NavState の外の、権限・端末の設定）。 */
data class LiveUiState(
    val permission: LocationPermission = LocationPermission.UNKNOWN,
    /** 端末の位置情報（GPS）がオン */
    val gpsEnabled: Boolean = true,
)
