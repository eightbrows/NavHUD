package io.github.eightbrows.navhud.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.LastPositionSaver
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.io.RecordCsv
import io.github.eightbrows.navhud.core.record.RecMenu
import io.github.eightbrows.navhud.core.record.RecState
import io.github.eightbrows.navhud.core.record.RecStop
import io.github.eightbrows.navhud.core.record.TrackRecording
import io.github.eightbrows.navhud.core.replay.LiveClock
import io.github.eightbrows.navhud.core.replay.TickLoop
import io.github.eightbrows.navhud.core.sensor.BackgroundGps
import io.github.eightbrows.navhud.core.sensor.GpsAction
import io.github.eightbrows.navhud.core.sensor.GpsNoticeState
import io.github.eightbrows.navhud.core.settings.LaunchVersions
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.KeepScreen
import io.github.eightbrows.navhud.core.view.ScreenBrightness
import io.github.eightbrows.navhud.source.AppVersion
import io.github.eightbrows.navhud.source.BaseMapStore
import io.github.eightbrows.navhud.source.CloseCause
import io.github.eightbrows.navhud.source.LiveLocationBus
import io.github.eightbrows.navhud.source.MaxElevStore
import io.github.eightbrows.navhud.source.NavLocationService
import io.github.eightbrows.navhud.source.SettingsStore
import io.github.eightbrows.navhud.source.TrackRecordFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/**
 * 画面の元になるもの。NavState を StateFlow で公開する。LIVE は GPS（フォアグラウンドサービス）、REPLAY は track.csv。
 * 仕事は係に分ける: 再生（replay）・WP（waypoints）・設定（settings）・軌跡と WP を選ぶ画面（picker）。
 * ここに残すのは LIVE と INPUT の切り替え、時計の tick、位置のサービスと通知の状態、軌跡の記録、地図の操作（縮尺・PAN）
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

    /** 設定の音の欄の試し聞き（全体や枠が OFF でも鳴らす。音量・ほかの音を小さくする設定は効く） */
    fun previewSound(sound: WpSound) = core.engine.settings.let { core.sounds.play(listOf(sound), it.wpSoundVolumePct, it.wpSoundDuck) }

    private var panJob: Job? = null

    /** 画面が前にあるか・裏に回ったあとも位置を取り続けるか（core の BackgroundGps） */
    private val gpsKeep = BackgroundGps()

    /** 裏で位置を取る時間が終わったら止めるタイマー */
    private var keepJob: Job? = null

    /** 端末の経過時間 [ms]（眠っている間も進む） */
    private fun elapsedMs(): Long = SystemClock.elapsedRealtime()

    /** 画面の常時点灯の決まり（core の KeepScreen。画面を作り直しても、待っている時間を数え続ける） */
    val keepScreen = KeepScreen()

    private val _brightness = MutableStateFlow(ScreenBrightness())

    /** 画面の明るさのどれを使っているか（core の ScreenBrightness。保存しない。画面を作り直しても続ける） */
    val brightness: StateFlow<ScreenBrightness> = _brightness.asStateFlow()

    /** 数値の欄のタップ: 明るさ 1 と 2 を切り替える（全点灯なら直前の方に戻す） */
    fun toggleBrightness() {
        _brightness.value = _brightness.value.tap()
    }

    /** 数値の欄の長押し: 全点灯 */
    fun fullBrightness() {
        _brightness.value = _brightness.value.longPress()
    }

    /** 時計の tick（画面が前にある間だけ。core の TickLoop） */
    private val ticks = TickLoop(TICK_MS)

    /** 軌跡の記録の決まり（core の TrackRecording）と、書くファイル */
    val recording = TrackRecording()
    private val recFile = TrackRecordFile(app)

    /** 記録した最初の点の時刻（FILE の履歴に出す） */
    private var recFirstFixMs: Long? = null

    private val _recState = MutableStateFlow(RecState.IDLE)

    /** 記録の状態（変わったときだけ。時間は recording.elapsedMs で読む） */
    val recState: StateFlow<RecState> = _recState.asStateFlow()

    private val _exit = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 通知の「終了」で画面を閉じる知らせ（「戻る」2 回と同じく、画面が finish する） */
    val exitRequests: SharedFlow<Unit> = _exit.asSharedFlow()

    /** サービスからのアプリを閉じる知らせを受ける所（LiveLocationBus.closeListener） */
    private val onClose: (CloseCause) -> Unit = { onCloseRequest(it) }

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
        // 裏に回ったあとも位置を取っている間に届いた位置も、今までどおり計算に入れる（画面は裏の間は読まない）。
        // 時間を過ぎていたら（裏の間はタイマーが遅れることがあるので、位置が来るたびにも見る）、ここで止める
        core.scope.launch {
            LiveLocationBus.fixes.collect {
                if (core.kind == SourceKind.LIVE) {
                    core.publish(core.engine.onFix(it, LiveClock.nowMs()))
                    core.ringWpSounds()
                    rememberPosition(it)
                    // 記録中は 1 点ずつファイルに書き足す（裏で位置を取っている間も）
                    if (recording.accepts()) writeRecord(it)
                }
                if (!gpsKeep.foreground && !gpsKeep.wanted(elapsedMs())) updateService()
            }
        }
        // 最近のアプリの一覧から消した・通知の「終了」（サービスから、その場で呼ばれる）
        LiveLocationBus.closeListener = onClose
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
        // アプリを閉じた（「戻る」で閉じた・最近のアプリの一覧から消した）: 裏で位置を取る時間を待たずに止める（記録中なら止めて保存する）
        gpsKeep.stopNow()
        stopRecording()
        NavLocationService.stop(core.app)
        if (LiveLocationBus.closeListener === onClose) LiveLocationBus.closeListener = null
    }

    // ---- LIVE ----

    /** 今の「現在時刻」。LIVE は端末の時刻、REPLAY は軌跡の時刻（軌跡がなければ null）。 */
    private fun nowMs(): Long? = if (core.kind == SourceKind.LIVE) LiveClock.nowMs() else replay.nowMs()

    /**
     * 画面が前面に来た（onStart）。時計の tick を始め（すぐ 1 回計算して出す）、LIVE なら位置のサービスを開始する。
     * tick は Fix が来ない欠損区間でも NO FIX とカウントダウンを進める
     */
    fun onForeground() {
        gpsKeep.onForeground()
        core.inFront = true
        keepJob?.cancel()
        // REPLAY を再生中に裏に回って止まっていたら、再生ボタンで知らせる
        replay.onForeground(elapsedMs())
        publishNotice()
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

    /**
     * 画面が裏に回った（onStop。画面を消したときも）。裏の間は tick も止める。REPLAY は一時停止にする（再生していたら、戻ったときに知らせる）。
     * LIVE の位置のサービスは、設定の「裏に回ったあとも位置を取る時間」だけ続けてから止める（0 はすぐ止める。
     * 無制限は止めない）。closing（「戻る」で閉じた）は待たずにすぐ止める。止めるとき記録中なら、止めて保存する
     */
    fun onBackground(closing: Boolean = false) {
        ticks.stop()
        core.inFront = false
        replay.onBackground(elapsedMs())
        if (closing) gpsKeep.stopNow() else gpsKeep.onBackground(elapsedMs(), core.engine.settings.backgroundGpsSec)
        publishNotice()
        updateService()
        gpsKeep.remainingMs(elapsedMs())?.let { left ->
            keepJob?.cancel()
            keepJob = core.scope.launch {
                delay(left)
                updateService()
            }
        }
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
        // REPLAY の自動停止の知らせは、LIVE に切り替えたらやめる
        if (next == SourceKind.LIVE) replay.clearAutoPause()
        core.publish(core.engine.switchSource(next, playing = next == SourceKind.LIVE))
        if (next == SourceKind.REPLAY) replay.showCurrentFix()
        nowMs()?.let { core.publish(core.engine.onTick(it)) }
        updateService()
    }

    /**
     * 位置のサービスを始める・止める。LIVE・位置の許可がある・前にある（か、裏に回ったあとの設定の時間の中）なら動かす。
     * 始めるのは前にあるときだけ（裏では始めない。裏で続けるのは、前にあるときに始めたサービス）
     */
    private fun updateService() {
        val ctx = core.app
        val action = gpsKeep.action(core.kind == SourceKind.LIVE, _live.value.permission == LocationPermission.GRANTED, elapsedMs())
        // GPS が止まるとき（REPLAY に切り替えた・閉じた・裏の時間が過ぎた・通知の「終了」）は、記録も止めて保存する
        if (recording.stopsWith(action)) stopRecording()
        when (action) {
            GpsAction.START -> NavLocationService.start(ctx)
            // 裏で続けている間: 何もしない（動いているサービスをそのまま）
            GpsAction.KEEP -> Unit
            GpsAction.STOP -> {
                keepJob?.cancel()
                NavLocationService.stop(ctx)
            }
        }
    }

    /** 通知に出す状態を、今の前・裏・記録の状態にする（サービスが通知の文を直す） */
    private fun publishNotice() {
        val now = elapsedMs()
        LiveLocationBus.setNotice(
            GpsNoticeState(
                foreground = gpsKeep.foreground,
                untilMs = gpsKeep.remainingMs(now)?.let { now + it },
                unlimited = gpsKeep.unlimited,
                rec = recording.state,
            ),
        )
    }

    /**
     * 最近のアプリの一覧から消した・通知の「終了」: 待たずに位置を止める（記録中なら止めて保存する）。
     * 「終了」は、そのあと「戻る」2 回と同じく画面を閉じる
     */
    private fun onCloseRequest(cause: CloseCause) {
        gpsKeep.stopNow()
        updateService()
        if (cause == CloseCause.EXIT) _exit.tryEmit(Unit)
    }

    // ---- 軌跡の記録 ----

    /** 記録を始める（記録のボタンの一覧の「記録を開始」。LIVE のときだけ） */
    private fun startRecording() {
        if (!recording.canStart(core.kind == SourceKind.LIVE)) return
        recording.start(elapsedMs(), System.currentTimeMillis())
        recFirstFixMs = null
        onRecChanged()
    }

    /** 記録のボタンの一覧で選んだ */
    fun onRecMenu(choice: RecMenu) {
        when (choice) {
            RecMenu.START -> {
                startRecording()
                return
            }
            RecMenu.LIVE_ONLY -> Unit
            RecMenu.PAUSE -> recording.pause(elapsedMs())
            RecMenu.RESUME -> recording.resume(elapsedMs())
            RecMenu.STOP_SAVE -> stopRecording()
            RecMenu.CANCEL -> Unit
        }
        onRecChanged()
    }

    private fun onRecChanged() {
        _recState.value = recording.state
        publishNotice()
    }

    /** 1 点を書き足す。書けなければ記録を止める（書けた所までは残す） */
    private fun writeRecord(fix: Fix) {
        val started = recording.startedWallMs ?: return
        try {
            val created = recFile.append(TrackRecording.fileName(started, ZoneId.systemDefault()), RecordCsv.line(fix))
            recording.onWritten()
            if (recFirstFixMs == null) recFirstFixMs = fix.timeMs
            // ファイルを作ったら、すぐ FILE の軌跡の履歴に入れる（最近のアプリの一覧から消すと、Android がすぐプロセスを終わらせ、
            // 保存のときの処理が動かないことがあるため。書いた所までは 1 点ごとに残っている）。保存したときにもう一度入れ直す
            created?.let { files.record(files.tracks, it.uri, it.name, startMs = fix.timeMs) }
        } catch (e: Exception) {
            core.showNotice(UiText(R.string.rec_failed, listOf(e.message ?: e.javaClass.simpleName)))
            stopRecording()
        }
    }

    /** 記録を止めて保存する（記録していなければ何もしない）。保存したら FILE の軌跡の履歴にも出す（作ったときに入れた行を、いちばん上に入れ直す）。点がなければファイルを残さない */
    private fun stopRecording() {
        val result = recording.stop() ?: return
        val saved = recFile.close()
        when (result) {
            RecStop.Empty -> core.showNotice(UiText(R.string.rec_empty))
            is RecStop.Saved -> if (saved != null) {
                files.record(files.tracks, saved.uri, saved.name, startMs = recFirstFixMs)
                core.showNotice(UiText(R.string.rec_saved, listOf(saved.name, result.points.toString())))
            }
        }
        recFirstFixMs = null
        onRecChanged()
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

    /** ピンチ: steps 段だけ ＋（正）か −（負）を押したのと同じ。 */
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
        core.publishPaced(core.engine.panBy(dxPx, dyPx))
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
