package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.TerrainLookup
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.ReachInfo
import io.github.eightbrows.navhud.core.model.ReachReason
import io.github.eightbrows.navhud.core.model.ReplayReach
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.baseOf
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundCues
import java.time.LocalTime
import java.time.ZoneId

/**
 * NavState を更新する純粋ロジック。Android に依存しない。
 * 入力は「Fix 到着」「時刻の tick」の2種類（コンパスは使わない）。時刻は常に呼び出し側が渡す。
 * スレッドセーフではないので、1つのスレッドから呼ぶこと。
 *
 * @param zoneOf 目標/締切時刻（ローカル時刻）を解釈するタイムゾーン。計算のたびに読む（途中で端末のタイムゾーンが
 *   変わっても、TIME・ETA の表示がずれないように）
 */
class NavEngine(
    settings: NavSettings = NavSettings(),
    private val zoneOf: () -> ZoneId = { ZoneId.systemDefault() },
    sourceKind: SourceKind = SourceKind.REPLAY,
) {
    /** 決まったタイムゾーンで作る（テストなど） */
    constructor(settings: NavSettings, zone: ZoneId, sourceKind: SourceKind = SourceKind.REPLAY) : this(settings, { zone }, sourceKind)

    var settings: NavSettings = settings
        private set

    private val headingSelector = HeadingSelector()

    /** 位置から求める向き（TRK。方位の出し方が「GPS ＋ 位置」のときだけ使う） */
    private val trackHeading = TrackHeading()

    /** 画面に 1 本残す環の時間（ヒステリシスのために今の値を覚える） */
    private val keepRing = KeepRing()
    /** 高度の表示の目盛りの自動の幅 */
    private val altTapeSpan = AltTapeSpan()

    /** 速いときに自動縮尺の広域の上限を広域側にする */
    private val autoWiden = AutoWiden()

    /** 画面の GS の平均に使う、直前の Fix（GS の平均の選べる値のいちばん長い秒数まで持つ） */
    private val gsHistory = ArrayDeque<Fix>()
    private val rangeSelector = RangeSelector(
        settings.activePreset.rangeStepsKm, settings.activePreset.initialRangeKm, settings.activePreset.autoRange,
        autoMinKm = settings.activePreset.autoMinRangeKm, autoMaxKm = settings.activePreset.autoMaxRangeKm,
    )
    /**
     * ETA の平均速度（ETA だけに使う）。秒数は移動のプリセットの値（自動車 10 秒・歩行 60 秒）。
     * 履歴は選べる値のいちばん長い秒数まで持つ（短い秒数の値は、前の 10 秒だけ持っていたときと同じ）
     */
    private val rateTracker = RateTracker(maxWindowSec = NavSettings.ETA_AVERAGE_CHOICES_SEC.max())

    /** V/S（点ごとの傾きを時定数 τ でなまらせる） */
    private val vsTracker = VerticalSpeedTracker()

    /** V/S に点を入れる。高さは ALT と同じ。点の間が「測位が途切れたとみなす時間」を超えたら測り直す */
    private fun addVerticalSpeed(fix: Fix) = vsTracker.add(fix, settings.noFixTimeoutSec * 1000L, ::seaLevelM)
    private val passDetector = PassDetector()
    private val sidePassDetector = SidePassDetector()

    /** AUTO の待機: 到達した WP を通り過ぎたか。真横通過と同じ判定（SidePassDetector.updatePassed） */
    private val passedDetector = SidePassDetector()

    /** 通り過ぎるのを待っている、最後に到達した WP の番号（null なら待っていない） */
    private var waitingPassIndex: Int? = null

    /** この Fix の判定で到達にした WP と理由（到達した順。次の WP が変わったときの待ち方は最後のもので決める） */
    private val reachedNow = mutableListOf<Pair<Int, ReachReason>>()

    /** WP までの距離で鳴らす音の決まりと、まだ鳴らしていない音（takeWpSounds で取り出す） */
    private val soundCues = WpSoundCues()
    private var wpSounds: List<WpSound> = emptyList()

    /** REPLAY で音を鳴らせる状態か（×1 で再生中。ReplayController が伝える）。LIVE ではいつも鳴らせる */
    var replaySoundOn: Boolean = false
        set(v) {
            if (field != v) soundCues.rebase()
            field = v
        }

    /** 前に取り出してから鳴らすことになった音（続けて鳴らす順。なければ空）。何点かまとめて入れたときは、最後に鳴らすことになった点の音 */
    fun takeWpSounds(): List<WpSound> = wpSounds.also { wpSounds = emptyList() }

    /** 到達の理由に書く「いちばん近づいた距離」: 次の WP ごとに、隣り合う Fix を結んだ線分との最短距離を追う */
    private var closestKey: Any? = null
    private var closestM = Double.POSITIVE_INFINITY
    private var prevFix: Fix? = null

    /** シークで飛ばした区間の Fix を判定にかけている間（後方へのシークで判定をやり直している間も） */
    private var seeking = false

    /** 読み込んだ軌跡の番号（読み込むたびに変える。ReplayReach.track） */
    private var trackNo = 0

    /** REPLAY で今の次の WP の判定を始めた所。後方へのシークで、ここから判定をやり直す。まだ判定していなければ null */
    private class Judging(val key: Any, val fromMs: Long, val fromCheck: Int)
    private var judging: Judging? = null

    /** 次に入れる Fix で始める判定。後方へのシークのすぐあと、シーク先の Fix では次の WP の判定がまだ（途中からしか）始まっていないときに変える */
    private var firstCheck = CHECK_RADIUS

    private var lastFix: Fix? = null
    /** 最後に Fix を受け取った時刻（onFix / onFixes の nowMs）。LIVE の NO FIX の判定に使う */
    private var lastFixAtMs: Long? = null
    private var waypoints: List<Waypoint> = emptyList()
    private var nowMs: Long? = null
    private var sourceKind = sourceKind
    private var playing = sourceKind == SourceKind.LIVE
    /** 画面の表示枠（AUTO 縮尺の判定用）。まだ分からなければ距離で判定する。 */
    private var viewport: MapViewport? = null
    /** LIVE の軌跡と、REPLAY のトラック全体（軌跡の表示） */
    private val liveTrail = LiveTrail()
    private var replayTrack: List<TrackPoint> = emptyList()

    /** 間引く前の REPLAY のトラック（なめらかにする前の点でもある） */
    private var replayRaw: List<TrackPoint> = emptyList()

    /** 読み込んだ軌跡の歩数（軌跡の時刻に置いたもの）。なければ null */
    private var replaySteps: StepsTimeline? = null
    /** PAN の表示（null なら通常の表示） */
    private var pan: PanView? = null

    /** 最高標高の検索（地上高の計算）。まだ読んでいなければ null */
    private var terrain: TerrainLookup? = null

    /** 位置がないときの地図の中心（NavState.idleCenter） */
    private var idleCenter: Pair<Double, Double>? = null

    /**
     * 位置がまだないあいだの縮尺（Tuning.IDLE_RANGE_KM）にする前の段。null なら、位置がないあいだの縮尺ではない。
     * 最初の位置が来たら（PAN 中なら PAN が終わったら）、AUTO なら AUTO が待たずに決め、AUTO が OFF ならこの段に戻す
     * （AUTO が OFF で、位置がないあいだに段を変えていたら、戻さずに変えた段のまま）
     */
    private var rangeBeforeIdle: Double? = null

    /** 位置がないあいだに ＋ / − ・ピンチ・ダブルタップで段を変えたか */
    private var idleRangeChanged = false

    /** ＋ / − ・ピンチ・ダブルタップで AUTO をそのままにするか: PAN 中と、位置がまだないあいだ */
    private val keepAuto: Boolean get() = pan != null || rangeBeforeIdle != null
    /**
     * AUTO の待機を始める（次の recompute で、そこから設定の秒数のあいだ段を動かさない）。到達した WP を通り過ぎたとき、
     * 真横通過・手動で到達にしたとき、手動で未到達に戻したとき
     */
    private var wpChanged = false

    var state: NavState = NavState()
        private set

    init {
        applySettings(settings)
        recompute()
    }

    fun onFix(fix: Fix, nowMs: Long): NavState {
        ingest(fix)
        widenFix(fix, nowMs)
        this.nowMs = nowMs
        lastFixAtMs = nowMs
        if (pan == null) leaveIdleRange()
        return recompute()
    }

    /**
     * 何点かの Fix をまとめて入れる（リプレイの倍速）。1点ずつ onFix したのと同じ判定をし、NavState は最後に1回だけ作る。
     */
    fun onFixes(fixes: List<Fix>, nowMs: Long): NavState {
        fixes.forEach {
            ingest(it)
            widenFix(it, nowMs)
        }
        this.nowMs = nowMs
        if (fixes.isNotEmpty()) lastFixAtMs = nowMs
        if (pan == null) leaveIdleRange()
        return recompute()
    }

    /** AutoWiden に Fix の時刻を渡す（NO FIX の判定と同じ時刻: LIVE は受け取った時刻、REPLAY は Fix の時刻） */
    private fun widenFix(fix: Fix, nowMs: Long) =
        autoWiden.onFix(if (sourceKind == SourceKind.LIVE) nowMs else fix.timeMs, settings.noFixTimeoutSec * 1000L)

    private fun ingest(fix: Fix) {
        // リプレイの巻き戻し・別ファイルなどで時刻が戻ったら、位置に関する履歴を捨てる
        lastFix?.let { if (fix.timeMs < it.timeMs) clearHistory() }
        prevFix = lastFix
        lastFix = fix
        headingSelector.update(fix)
        trackHeading.update(fix, settings.maxGpsAccM, settings.noFixTimeoutSec * 1000L, settings.activePreset.trackDistanceM.toDouble())
        addGroundSpeed(fix)
        rateTracker.add(fix)
        addVerticalSpeed(fix)
        val nextBefore = WaypointNav.nextIndex(waypoints)
        judge(fix, firstCheck)
        firstCheck = CHECK_RADIUS
        if (WaypointNav.nextIndex(waypoints) != nextBefore) onNextChanged(reachedNow.lastOrNull())
        checkPassedReached(fix)
        // シークで飛ばした区間の点では鳴らさない（このあと数え直す）
        if (!seeking) {
            val sounds = soundCues.onFix(
                fix, prevFix, waypoints, nextBefore, WaypointNav.nextIndex(waypoints), reachedNow, settings,
                audible = sourceKind == SourceKind.LIVE || replaySoundOn,
            )
            if (sounds.isNotEmpty()) wpSounds = sounds
        }
        // LIVE の軌跡（起動してからの分。保存しない）
        if (sourceKind == SourceKind.LIVE) liveTrail.add(fix)
    }

    /** 到達の判定。from: この Fix で始める判定（ReplayReach.fromCheck。ふだんは 0 で全部） */
    private fun judge(fix: Fix, from: Int) {
        reachedNow.clear()
        if (from <= CHECK_RADIUS) checkRadius(fix)
        if (from <= CHECK_SIDE) checkSidePass(fix)
        if (from <= CHECK_PASS) checkPass(fix)
    }

    /** 画面の GS の平均に点を入れる（時刻が戻ったら捨てる。いちばん長い選べる秒数より古い点は捨てる） */
    private fun addGroundSpeed(fix: Fix) {
        if (gsHistory.isNotEmpty() && fix.timeMs < gsHistory.last().timeMs) gsHistory.clear()
        gsHistory.addLast(fix)
        val keep = NavSettings.GS_AVERAGE_CHOICES_SEC.max() * 1000L
        while (fix.timeMs - gsHistory.first().timeMs >= keep) gsHistory.removeFirst()
    }

    /**
     * 画面の GS [m/s]: 直前 gsAverageSec 秒（最後の Fix の時刻から数えて、その秒数より新しい点）の速さの平均。
     * 1 秒なら今の点の速さ（前からの出し方）。速さのある点がなければ null。到達の判定・方位など、ほかの計算には使わない
     */
    private fun groundSpeed(fix: Fix?): Float? {
        if (fix == null) return null
        val n = settings.activePreset.gsAverageSec
        if (n <= 1) return fix.speedMps
        val v = gsHistory.filter { fix.timeMs - it.timeMs < n * 1000L }.mapNotNull { it.speedMps }
        return if (v.isEmpty()) null else (v.sumOf { it.toDouble() } / v.size).toFloat()
    }

    /**
     * 今の位置の状態（state.fixStatus）が、位置を受け取らないまま時間がたったことで始まったなら、その時刻 [ms]
     * （NO FIX は最後に位置を受け取ってから noFixTimeoutSec、精度ではない WEAK は Tuning.FIX_WEAK_AGE_MS たった時刻。時刻の決まりは recompute と同じ）。
     * それ以外（FIX・精度の WEAK・位置がまだない）は null。見た目だけ: 画面が裏から戻ったとき、点滅を状態が変わった時刻から数えるのに使う
     */
    fun fixStatusSinceMs(): Long? {
        val lastFixMs = (if (sourceKind == SourceKind.LIVE) lastFixAtMs else lastFix?.timeMs) ?: return null
        return when (state.fixStatus) {
            FixStatus.NO_FIX -> lastFixMs + settings.noFixTimeoutSec * 1000L
            FixStatus.WEAK -> if ((lastFix?.horizAccM ?: 0f) > Tuning.FIX_WEAK_ACC_M) null else lastFixMs + Tuning.FIX_WEAK_AGE_MS
            FixStatus.FIX -> null
        }
    }

    /** 時刻だけを進める。Fix が来なくても NO FIX とカウントダウンが更新される。 */
    fun onTick(nowMs: Long): NavState {
        this.nowMs = nowMs
        return recompute()
    }

    fun updateSettings(s: NavSettings): NavState {
        // 表示モードが変わったら PAN をやめる（画面の上の向きの決め方が変わるため）
        if (s.displayMode != settings.displayMode) pan = null
        // 標高オフセットが変わると高さが跳ぶ（楕円体高 − オフセットのとき）ので、V/S は測り直す
        if (s.altOffsetM != settings.altOffsetM) vsTracker.clear()
        // 軌跡の点の間隔・なめらかさ（プリセットの値）が変わったら、読み込んだ軌跡を作り直す（LIVE の軌跡は、これから足す点から）
        val restep = s.activePreset.trackStepM != settings.activePreset.trackStepM || s.activePreset.trackSmoothM != settings.activePreset.trackSmoothM || s.noFixTimeoutSec != settings.noFixTimeoutSec
        settings = s
        applySettings(s)
        if (restep) replayTrack = replayTrackOf(replayRaw)
        return recompute()
    }

    private fun applySettings(s: NavSettings) {
        liveTrail.minStepM = Trail.liveStepM(s.activePreset.trackStepM)
        liveTrail.gapMs = s.noFixTimeoutSec * 1000L
        liveTrail.smoothM = s.activePreset.trackSmoothM.toDouble()
        headingSelector.holdEnterSpeedMps = NavSettings.kmhToMps(s.activePreset.holdEnterKmh)
        headingSelector.holdExitSpeedMps = NavSettings.kmhToMps(s.activePreset.holdExitKmh)
        headingSelector.maxAccM = s.maxGpsAccM
        headingSelector.maxBearingAccDeg = s.activePreset.maxBearingAccDeg
        rangeSelector.setSteps(s.activePreset.rangeStepsKm)
        rangeSelector.zoomInDelayMs = s.activePreset.autoRangeZoomInDelaySec * 1000L
        rangeSelector.setAutoLimits(s.activePreset.autoMinRangeKm, s.activePreset.autoMaxRangeKm)
        rangeSelector.holdAfterWpMs = s.activePreset.autoHoldAfterWpSec * 1000L
        rangeSelector.zoomInDistRatio = s.activePreset.autoZoomInDistRatio
    }

    /** 最高標高の検索を渡す（読み終わったとき）。地上高（NavState.aglM）が出るようになる */
    fun setTerrain(lookup: TerrainLookup?): NavState {
        terrain = lookup
        return recompute()
    }

    /**
     * 海抜高度 [m]（ALT・地上高に使う）: Fix.mslAltM（AltitudeConverter。Android 14 以上）があればそれ、
     * なければ 楕円体高 − 標高オフセット（ALT もこの値）
     */
    private fun seaLevelM(fix: Fix): Double? = fix.mslAltM ?: fix.altRawM?.let { it - settings.altOffsetM }

    /**
     * 地上高 [m] = 海抜高度 − 最高標高。海抜高度は Fix.mslAltM（AltitudeConverter）、なければ 楕円体高 − 標高オフセット。
     * 高さがない・最高標高が分からない（範囲外・unknown・まだ読んでいない）ときは null。負になってもそのまま返す
     */
    private fun aboveGroundM(fix: Fix): Double? {
        val msl = seaLevelM(fix) ?: return null
        val ground = terrain?.maxElevationM(fix.lat, fix.lon) ?: return null
        return msl - ground
    }

    /** 画面の大きさ・帯が変わったとき（AUTO 縮尺は、次の WP がこの表示枠に収まる最小の段を選ぶ）。 */
    fun setViewport(vp: MapViewport?): NavState {
        viewport = vp
        return recompute()
    }

    /**
     * PAN: 指を (dxPx, dyPx) 動かした分、地図を動かす。PAN でなければ、今の表示枠の中心から始める
     * （ARC は今の機首方位で向きを固定）。PAN 中は縮尺の AUTO を止める。画面の大きさが分からないときは何もしない。
     * Fix がないときは、位置がないときの地図の中心（idleCenter）から始める
     */
    fun panBy(dxPx: Float, dyPx: Float): NavState {
        val vp = viewport ?: return state
        val current = pan ?: startPan(vp) ?: return state
        pan = Pan.drag(current, dxPx, dyPx, vp.pxPerM(rangeSelector.rangeM, settings))
        return recompute()
    }

    /** 今の表示で表示枠の中心にある地点から PAN を始める。基準は自機、位置がなければ idleCenter。どちらもなければ null */
    private fun startPan(vp: MapViewport): PanView? {
        val (lat, lon) = lastFix?.let { it.lat to it.lon } ?: idleCenter ?: return null
        val offset = vp.frameCenterOffset(rangeSelector.rangeM, state.heading.deg?.toDouble(), settings)
        return Pan.start(lat, lon, offset, panUpDeg())
    }

    /**
     * 位置（Fix）がないときに地図の中心にする地点（前回の位置か皇居）。位置が来れば自機の位置に移る。
     * まだ位置が来ていなければ、縮尺を Tuning.IDLE_RANGE_KM（R1 10 km）にする（AUTO はそのまま）
     */
    fun setIdleCenter(lat: Double, lon: Double): NavState {
        idleCenter = lat to lon
        if (lastFix == null && rangeBeforeIdle == null) {
            rangeBeforeIdle = rangeSelector.rangeM
            idleRangeChanged = false
            rangeSelector.setRange(Tuning.IDLE_RANGE_KM * 1000)
        }
        return recompute()
    }

    /** 位置がまだないあいだの縮尺をやめる（最初の位置が来たとき。PAN 中なら PAN が終わったとき）。AUTO なら待たずに決め直す */
    private fun leaveIdleRange() {
        val before = rangeBeforeIdle ?: return
        if (lastFix == null) return
        rangeBeforeIdle = null
        val changed = idleRangeChanged
        idleRangeChanged = false
        when {
            rangeSelector.auto -> rangeSelector.decideNow()
            // AUTO が OFF: 位置がないあいだに段を変えていたら、その段のまま。変えていなければ起動したときの段に戻す
            changed -> Unit
            else -> rangeSelector.setRange(before)
        }
    }

    /** 縮尺を変える操作。位置がないあいだに段が変わったら覚えておく */
    private inline fun changeRange(action: () -> Unit) {
        val before = rangeSelector.rangeM
        action()
        if (rangeBeforeIdle != null && rangeSelector.rangeM != before) idleRangeChanged = true
    }

    /** PAN: 地点 (lat, lon) を表示枠の中心にする（WP ボタンの長押し）。向きは PAN 中ならそのまま。 */
    fun panTo(lat: Double, lon: Double): NavState {
        pan = PanView(lat, lon, pan?.upDeg ?: panUpDeg())
        return recompute()
    }

    /**
     * PAN をやめて現在地の表示に戻る。AUTO が ON なら、待たずに縮尺を決め直す。
     * PAN 中に最初の位置が来ていたら、位置がないあいだの縮尺もここでやめる。位置がまだなければ、idleCenter の表示に戻る
     */
    fun endPan(): NavState {
        if (pan != null) rangeSelector.decideNow()
        pan = null
        leaveIdleRange()
        return recompute()
    }

    private fun panUpDeg(): Double =
        if (settings.displayMode == DisplayMode.ARC) state.heading.deg?.toDouble() ?: 0.0 else 0.0

    /** 縮尺の ＋（1段詳細へ）。AUTO は OFF（PAN 中は AUTO をそのままにし、現在地に戻ったら AUTO が決め直す）。 */
    fun zoomIn(): NavState {
        changeRange { rangeSelector.zoomIn(keepAuto = keepAuto) }
        return recompute()
    }

    /**
     * 地図のダブルタップ: 画面の (xPx, yPx) を基準に 1段詳細にする。タップした地点が指の下に残るよう、PAN にして中心を寄せる。
     * AUTO の扱いは ＋ と同じ（PAN でなければ OFF、PAN 中はそのまま）。いちばん詳細な段なら何もしない（PAN にもしない）。
     * PAN でなく、画面の大きさが分からないときも何もしない（panBy と同じ）。Fix がないときは idleCenter から PAN にする
     */
    fun zoomInAt(xPx: Float, yPx: Float): NavState {
        if (!rangeSelector.canZoomIn) return state
        val vp = viewport ?: return state
        val keep = keepAuto
        val current = pan ?: startPan(vp) ?: return state
        val before = vp.pxPerM(rangeSelector.rangeM, settings)
        changeRange { rangeSelector.zoomIn(keepAuto = keep) }
        val after = vp.pxPerM(rangeSelector.rangeM, settings)
        val (cx, cy) = vp.panCenterPx()
        pan = Pan.zoomAbout(current, xPx - cx, yPx - cy, before, after)
        return recompute()
    }

    /** 縮尺の −（1段広域へ）。AUTO は OFF（PAN 中は ＋ と同じ）。 */
    fun zoomOut(): NavState {
        changeRange { rangeSelector.zoomOut(keepAuto = keepAuto) }
        return recompute()
    }

    /**
     * 地図の 2 本指のタップ: − を 1 回押したのと同じ（PAN でないときは PAN にしない。AUTO の扱いも − と同じ。
     * 位置がないあいだに段を変えたら、変えた段として数える）。いちばん広域の段なら何もしない（AUTO も変えない）
     */
    fun zoomOutByTwoFingerTap(): NavState {
        if (!rangeSelector.canZoomOut) return state
        return zoomOut()
    }

    /**
     * ピンチ: steps 段だけ詳細（正）か広域（負）にする。AUTO の扱いは ＋ / − と同じ。
     * 使う段に入れていない段も含めた全段（R1 25 m〜100 km）を 1 段ずつ動く（＋ / − とダブルタップは使う段だけ）
     */
    fun zoomBy(steps: Int): NavState {
        changeRange { repeat(kotlin.math.abs(steps)) { rangeSelector.pinchStep(inward = steps > 0, keepAuto = keepAuto) } }
        return recompute()
    }

    /** 縮尺の AUTO の ON / OFF。 */
    fun toggleAutoRange(): NavState {
        rangeSelector.setAuto(!rangeSelector.auto)
        return recompute()
    }


    fun setWaypoints(wps: List<Waypoint>): NavState {
        // 通り過ぎるのを待っていた WP が、同じ番号・同じ位置で残っていなければ（別のリストなど）待つのをやめる
        waitingPassIndex?.let { i ->
            val old = waypoints.getOrNull(i)
            val new = wps.getOrNull(i)
            if (old == null || new == null || old.lat != new.lat || old.lon != new.lon) {
                waitingPassIndex = null
                rangeSelector.stopWaitingForPass()
            }
        }
        waypoints = wps
        return recompute()
    }

    fun toggleReached(index: Int): NavState {
        val nextBefore = WaypointNav.nextIndex(waypoints)
        waypoints = WaypointNav.toggleReached(waypoints, index)
        // 手動で到達にしたら理由は「手動」（時刻だけ）
        waypoints.getOrNull(index)?.takeIf { it.reached }?.let { wp ->
            waypoints = waypoints.toMutableList().also { it[index] = wp.copy(reach = ReachInfo(ReachReason.MANUAL, nowMs ?: lastFix?.timeMs)) }
        }
        // 手動のときは通り過ぎるのを待たず、すぐ秒数を数え始める
        if (WaypointNav.nextIndex(waypoints) != nextBefore) {
            onNextChanged(null)
            soundCues.stopHolding()
        }
        return recompute()
    }

    fun setSource(kind: SourceKind, playing: Boolean): NavState {
        sourceKind = kind
        this.playing = playing
        return recompute()
    }

    /**
     * LIVE ⇔ REPLAY の切替。RATE の履歴・通過判定の記録・時刻をリセットし、WP の到達状態は残す。
     */
    fun switchSource(kind: SourceKind, playing: Boolean): NavState {
        clearHistory()
        nowMs = null
        sourceKind = kind
        this.playing = playing
        return recompute()
    }

    fun setPlaying(playing: Boolean): NavState {
        this.playing = playing
        return recompute()
    }

    /**
     * REPLAY のトラック全体。軌跡の表示に使う。軌跡の点の間隔（プリセットの値）に間引いて持つ（間隔を変えたら
     * 間引き直すので、間引く前の点も持つ）
     */
    fun setReplayTrack(points: List<TrackPoint>): NavState {
        newTrack()
        replayRaw = points
        replayTrack = replayTrackOf(points)
        return recompute()
    }

    /** 軌跡を読み込んだ・外した: ここまでの到達は、このあとの後方へのシークで未到達に戻さない */
    private fun newTrack() {
        trackNo++
        judging = null
    }

    /**
     * 読み込んだ軌跡の歩数。REPLAY では、軌跡と同じ時刻（トラックの時計）に流す（シーク・倍速も同じ。今の時刻までの数を数えるので）。
     * 軌跡を読み直すときは、軌跡と一緒に入れ直す（歩数がなければ null）
     */
    fun setReplaySteps(steps: StepsTimeline?): NavState {
        replaySteps = steps
        return recompute()
    }

    /**
     * 描く REPLAY のトラック: 軌跡のなめらかさ（プリセットの値。0 ならそのまま）でなめらかにしてから、軌跡の点の間隔に間引く。
     * 画面に描く線だけで、到達の判定・向き・GS などの計算には使わない
     */
    private fun replayTrackOf(points: List<TrackPoint>): List<TrackPoint> =
        Trail.smoothThenThin(points, settings.activePreset.trackSmoothM.toDouble(), settings.noFixTimeoutSec * 1000L, settings.activePreset.trackStepM.toDouble())

    /**
     * 読み込んでいるトラックをクリアする: トラックを読み込んでいないときと同じにする。
     * REPLAY なら自機の位置・RATE の履歴・通過判定の記録・時刻も消す（NO FIX。地図は位置がないときの中心で、
     * 縮尺は起動したときと同じ、位置がないあいだの縮尺 R1 10 km。位置が来たときの決まりも起動したときと同じ）。
     * LIVE のときは LIVE の位置はそのまま。WP リストと到達の状態は変えない。
     */
    fun clearReplayTrack(): NavState {
        newTrack()
        replayTrack = emptyList()
        replayRaw = emptyList()
        replaySteps = null
        if (sourceKind == SourceKind.REPLAY) {
            clearHistory()
            nowMs = null
            idleCenter?.let { (lat, lon) -> return setIdleCenter(lat, lon) }
        }
        return recompute()
    }

    /**
     * V/S に、シーク先の前の Fix（ReplayPlayer の SeekResult.before。τ の 10 倍の長さ）を入れて、V を作っておく（一次遅れ）。
     * seekReset・REPLAY への切り替えのあと、シーク先の Fix を入れる前に呼ぶ。V/S だけで、到達の判定・方位などには使わない
     * （シークのすぐあとから、続けて再生したときとほぼ同じ値が出る）
     */
    fun primeVerticalSpeed(before: List<Fix>) {
        before.forEach(::addVerticalSpeed)
    }

    /**
     * リプレイのシーク: RATE の履歴・通過判定の記録・GPS 方位の保持・PAN をリセットする。このあと呼び出し側がシーク先の Fix を入れる。
     * - 前方へのシーク: 飛ばした区間の Fix（passed）を先に通常どおりの到達判定（WP ごとの半径・到達半径・真横通過・通過判定）にかけ、
     *   トラックが通った WP を到達にする。
     * - 後方へのシーク: 最初の Fix からシーク先の Fix まで（back。SeekResult.back）を渡すと、シーク先より後にこの軌跡の再生で
     *   自動で到達した WP を未到達に戻す（rewind）。手動・LIVE・前に読み込んだ軌跡での到達は残す。
     *   トラックの先頭まで戻したとき（toStart）は、すべて未到達に戻す。
     */
    fun seekReset(toStart: Boolean, passed: List<Fix> = emptyList(), back: List<Fix> = emptyList()): NavState {
        seeking = true
        passed.forEach(::ingest)
        seeking = false
        clearHistory()
        // 地図が跳ぶので、AUTO は待たずに縮尺を決め直す（一時停止中はトラックの時計が進まず、詳細にする方向の待ちが終わらないため）。
        // 飛ばした区間で到達した WP を通り過ぎるのも待たない
        wpChanged = false
        rangeSelector.decideNow()
        nowMs = null
        if (toStart) {
            waypoints = waypoints.map { it.copy(reached = false, reach = null) }
            judging = null
        } else if (back.isNotEmpty()) {
            rewind(back)
        }
        return recompute()
    }

    /**
     * 後方へのシークの到達の扱い（track は最初の Fix からシーク先の Fix まで）。シーク先より後の到達を未到達に戻し、
     * 次の WP になってからシーク先の 1 つ前までの Fix を、到達の判定だけにかけ直す。いちばん近づいた距離などが続けて再生したときと
     * 同じになるので、通り過ぎてから到達と判定されるまでの間に戻しても、同じ所で到達になる。シーク先の Fix は、このあと呼び出し側が入れる
     */
    private fun rewind(track: List<Fix>) {
        val last = track.last()
        val old = waypoints
        waypoints = old.map { wp ->
            val r = wp.reach
            if (wp.reached && r?.replay?.track == trackNo && (r.timeMs ?: 0L) > last.timeMs) wp.copy(reached = false, reach = null) else wp
        }
        val i = WaypointNav.nextIndex(waypoints)
        val key = i?.let(::keyOf)
        val undone = i?.takeIf { old[it].reached }?.let { old[it].reach?.replay }
        val from = (if (undone != null) Judging(key!!, undone.fromMs, undone.fromCheck) else judging)?.takeIf { it.key == key }
        judging = from?.takeIf { it.fromMs <= last.timeMs }
        if (from == null) return
        firstCheck = if (from.fromMs > last.timeMs) CHECK_NONE else if (from.fromMs == last.timeMs) from.fromCheck else CHECK_RADIUS
        if (from.fromMs > last.timeMs) return
        val first = track.binarySearchBy(from.fromMs) { it.timeMs }.let { if (it < 0) -it - 1 else it }
        seeking = true
        prevFix = track.getOrNull(first - 1)
        for (k in first until track.size - 1) {
            judge(track[k], if (k == first) from.fromCheck else CHECK_RADIUS)
            prevFix = track[k]
        }
        // いちばん近づいた距離には、シーク先の Fix までの線分も入れる（シーク先の Fix は、前の Fix がないものとして入るので）
        if (firstCheck == CHECK_RADIUS) WaypointNav.nextIndex(waypoints)?.let { closestTo(it, last) }
        seeking = false
        prevFix = null
    }

    /** 位置・時刻に関する状態を捨てる（新しいトラックを読んだときなど）。WP と設定は残す。 */
    fun resetPosition(): NavState {
        clearHistory()
        nowMs = null
        return recompute()
    }

    /** WP ごとの半径・到着半径（1・2）: 次の WP がその半径に入ったら到達にする。 */
    private fun checkRadius(fix: Fix) {
        val i = WaypointNav.nextIndex(waypoints)
        startJudging(i, fix, CHECK_RADIUS)
        if (i == null) return
        val wp = waypoints[i]
        closestTo(i, fix)
        if (Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon) <= (wp.radiusM ?: settings.activePreset.reachRadiusM)) {
            markReached(i, if (wp.radiusM != null) ReachReason.RADIUS else ReachReason.ARRIVAL, fix)
        }
    }

    /** 次の WP を見分けるキー（番号と座標） */
    private fun keyOf(i: Int): Any = waypoints[i].let { Triple(i, it.lat, it.lon) }

    /** 次の WP（i）の判定を始めた所を覚える（REPLAY だけ。同じ WP なら始めのまま） */
    private fun startJudging(i: Int?, fix: Fix, check: Int) {
        if (sourceKind != SourceKind.REPLAY) return
        val key = i?.let(::keyOf)
        if (key != judging?.key) judging = key?.let { Judging(it, fix.timeMs, check) }
    }

    /** 次の WP（i）にいちばん近づいた距離 [m]。この Fix の分も入れて返す。次の WP が変わったら数え直す。 */
    private fun closestTo(i: Int, fix: Fix): Double {
        val wp = waypoints[i]
        val key = keyOf(i)
        if (key != closestKey) {
            closestKey = key
            closestM = Double.POSITIVE_INFINITY
        }
        val p = prevFix
        val d = if (p == null) Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon) else PassDetector.segmentDistanceM(p, fix, wp)
        if (d < closestM) closestM = d
        return closestM
    }

    /** 次の WP（i）を到達にして、理由・Fix の時刻・いちばん近づいた距離を記録する。 */
    private fun markReached(i: Int, reason: ReachReason, fix: Fix) {
        reachedNow += i to reason
        val closest = closestTo(i, fix)
        val replay = if (sourceKind == SourceKind.REPLAY) judging?.let { ReplayReach(trackNo, it.fromMs, it.fromCheck) } else null
        waypoints = waypoints.toMutableList().also {
            it[i] = it[i].copy(reached = true, reach = ReachInfo(reason, fix.timeMs, closest, viaSeek = seeking, replay = replay))
        }
    }

    /** 真横通過。走行中に次の WP が真横か後ろになり、いちばん近づいた距離から離れたら到達にする。 */
    private fun checkSidePass(fix: Fix) {
        val i = WaypointNav.nextIndex(waypoints)
        startJudging(i, fix, CHECK_SIDE)
        if (i == null) {
            sidePassDetector.reset()
            return
        }
        val wp = waypoints[i]
        if (sidePassDetector.update(fix, wp, keyOf(i), settings)) markReached(i, ReachReason.SIDE, fix)
    }

    /** 通過判定（予備。方位が取れない場面用）。次の WP に最接近したあと離れていったら到達にする。 */
    private fun checkPass(fix: Fix) {
        val i = WaypointNav.nextIndex(waypoints)
        startJudging(i, fix, CHECK_PASS)
        if (!settings.activePreset.passDetection || i == null) {
            passDetector.reset()
            return
        }
        val wp = waypoints[i]
        if (passDetector.update(fix, wp, keyOf(i), settings)) markReached(i, ReachReason.PASS, fix)
    }

    /**
     * 次の WP が変わったときの AUTO の待ち方。reached はこの Fix で到達にした WP と理由（手動のトグルは null）。
     * - 真横通過で到達・手動: もう通り過ぎている（手動は待たない）ので、すぐ秒数を数え始める
     * - WP ごとの半径・到着半径・通過判定で到達: その WP を通り過ぎるまで段を動かさない（待っている WP は最後に到達したもの）
     */
    private fun onNextChanged(reached: Pair<Int, ReachReason>?) {
        if (reached == null || reached.second == ReachReason.SIDE) {
            waitingPassIndex = null
            rangeSelector.stopWaitingForPass()
            wpChanged = true
        } else {
            waitingPassIndex = reached.first
            passedDetector.reset()
            wpChanged = false
            rangeSelector.waitForPass()
        }
    }

    /** 最後に到達した WP を通り過ぎたら、そこから秒数を数え始める（真横通過と同じ条件。距離の上限なし）。 */
    private fun checkPassedReached(fix: Fix) {
        val i = waitingPassIndex ?: return
        val wp = waypoints.getOrNull(i) ?: return
        if (passedDetector.updatePassed(fix, wp, Triple(i, wp.lat, wp.lon), settings)) {
            waitingPassIndex = null
            wpChanged = true
        }
    }

    private fun clearHistory() {
        firstCheck = CHECK_RADIUS
        lastFix = null
        soundCues.reset()
        wpSounds = emptyList()
        waitingPassIndex = null
        passedDetector.reset()
        rangeSelector.stopWaitingForPass()
        lastFixAtMs = null
        pan = null
        rateTracker.clear()
        vsTracker.clear()
        headingSelector.reset()
        trackHeading.reset()
        keepRing.reset()
        altTapeSpan.reset()
        autoWiden.reset()
        rangeSelector.widenSteps = 0
        gsHistory.clear()
        passDetector.reset()
        sidePassDetector.reset()
        prevFix = null
        closestKey = null
    }

    private fun recompute(): NavState {
        val now = nowMs
        val fix = lastFix
        // NO FIX: LIVE は「今 − 最後に Fix を受け取った時刻」。Fix の時刻は GPS の時刻で、端末の時計とずれることがあるため
        // （GS・RATE などは Fix の時刻のまま）。REPLAY は「今（トラックの時計）− 最後の Fix の時刻」
        val lastFixMs = if (sourceKind == SourceKind.LIVE) lastFixAtMs else fix?.timeMs
        val noFix = now == null || isNoFix(now, lastFixMs, settings.noFixTimeoutSec * 1000L)
        // NO FIX 中の古い Fix の方位は「今使える GPS 方位」として扱わない
        val heading = headingSelector.select(settings.activePreset.headingMethod, noFix, trackHeading.deg)
        // V/S: NO FIX のときは出さない。測り始め・測り直しから τ 秒は出さない
        val vs = if (noFix) null else vsTracker.metersPerMinute()

        val next = WaypointNav.nextIndex(waypoints)
        val wp = next?.let { waypoints[it] }
        val dist = if (fix != null && wp != null) Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon) else null
        val bearing = if (fix != null && wp != null) Geo.bearingDeg(fix.lat, fix.lon, wp.lat, wp.lon) else null
        // ETA: 直前 etaAverageSec 秒（移動のプリセットの値。自動車 10 秒）の平均速度。履歴が足りなければ、ある分（最低 10 秒）の平均速度
        val etaSpeed = rateTracker.etaSpeed(settings.activePreset.etaAverageSec)
        // 進み具合の係数（プリセットの値）を掛けた速さで残り時間を出す（出す / 出さないは掛ける前の速さで見る）
        val eta = if (now != null && dist != null) WaypointNav.etaMs(now, dist, etaSpeed, settings.activePreset.etaFactor) else null
        // 到達した WP を通り過ぎたら（真横通過・手動は到達したら）、そこから設定の秒数のあいだ AUTO の段を動かさない（時刻はトラックの時刻）
        if (wpChanged && now != null) {
            rangeSelector.holdForWpChange(now)
            wpChanged = false
        }
        // 巡航時の広域拡張: 速いときに自動縮尺の広域の上限を広域側にする。GS（画面と同じ平均した速さ）で決める。AUTO でないとき・OFF のときは元に戻す。
        // 1 段ずつ。NO FIX は 60 秒までそのまま。PAN 中も数える。時刻はトラックの時刻（REPLAY）・端末の時刻（LIVE）
        if (now != null) {
            val p = settings.activePreset
            rangeSelector.widenSteps = autoWiden.update(
                now, groundSpeed(fix)?.toDouble(), active = p.autoWiden && rangeSelector.auto, noFixTimeoutMs = settings.noFixTimeoutSec * 1000L,
                kmh = p.autoWidenKmh, maxSteps = minOf(p.autoWidenSteps, rangeSelector.stepsAboveMax), holdSec = p.autoWidenSec, backSec = p.autoWidenBackSec,
            )
        }
        // 縮尺の AUTO: 次の WP を収める段を基本に、[詳細の限度, 広域の限度] の中で1段ずつ。WP を区別できる幅を優先する
        val rangeM = when {
            // PAN 中は AUTO を止める（＋ / − は効く）
            pan != null -> rangeSelector.also { it.restartWait() }.rangeM
            // 位置がまだないあいだ（前回の位置か皇居を中心にしている）: R1 10 km か、そこから ＋ / − ・ピンチで変えた段
            rangeBeforeIdle != null -> rangeSelector.rangeM
            now == null -> rangeSelector.rangeM
            // 次の WP がない: 詳細の限度〜広域の限度の中央の段
            next == null -> rangeSelector.update(null, now)
            // 位置がまだ分からない: 今の段のまま
            fix == null -> rangeSelector.rangeM
            else -> rangeSelector.update(rangeProbe(fix, next, heading.deg?.toDouble()), now)
        }

        // 地上高: 数値の欄と高度の表示で同じ値を使う（最高標高の検索は 1 回）
        val agl = if (noFix || fix == null) null else aboveGroundM(fix)
        state = NavState(
            nowMs = now,
            fix = fix,
            noFix = noFix,
            // 位置の状態（見た目だけ）: LIVE は受け取った時刻から、REPLAY はトラックの時計で最後の点の時刻から
            fixStatus = FixStatus.of(noFix, fix?.horizAccM, if (now != null && lastFixMs != null) now - lastFixMs else null),
            heading = heading,
            // 予測の距離環: ETA と同じ平均の速さ × 進み具合の係数。NO FIX・位置がないときは出さない（PAN 中は出す）
            predictRings = predictRingsState(noFix, fix, etaSpeed, rangeM, now),
            groundSpeedMps = groundSpeed(fix),
            altM = fix?.let(::seaLevelM),
            aglM = agl,
            verticalSpeedMpm = vs,
            altTape = altTapeState(fix, vs, wp, now, agl),
            waypoints = waypoints,
            nextWpIndex = next,
            nextWpBearingDeg = bearing,
            nextWpDistanceM = dist,
            etaMs = eta,
            targetCountdownSec = countdown(now, wp?.targetTime),
            deadlineCountdownSec = countdown(now, wp?.deadlineTime),
            sourceKind = sourceKind,
            playing = playing,
            settings = settings,
            rangeM = rangeM,
            rangeAuto = rangeSelector.auto,
            rangeWidenedSteps = rangeSelector.widenedSteps,
            pan = pan,
            liveTrail = liveTrail.points,
            replayTrack = replayTrack,
            steps = stepsState(now),
            idleCenter = idleCenter,
        )
        return state
    }

    /**
     * 予測の距離環: ETA と同じ平均の速さ × 進み具合の係数。NO FIX・位置がないときは出さない（PAN 中は出す）。
     * 画面に 1 本残す環（設定が ON のとき時間を選ぶ。描くかは画面の側が、設定した環が画面にあるかで決める）。
     * 次の WP の環は WP の環（画面の側の HudSceneBuilder.wpRing。予測の距離環によらない）
     */
    private fun predictRingsState(noFix: Boolean, fix: Fix?, etaSpeed: Double?, rangeM: Double, now: Long?): PredictRingsState? {
        val base = if (noFix || fix == null) null else PredictRings.rings(settings.activePreset.predictRings, settings.activePreset.predictRingSlots, etaSpeed, settings.activePreset.etaFactor)
        if (base == null || !settings.activePreset.predictKeepRing) keepRing.reset()
        base ?: return null
        val keep = if (settings.activePreset.predictKeepRing) {
            val v = base.speedMps * settings.activePreset.etaFactor
            val limit = viewport?.keepRingLimitM(rangeM, settings) ?: rangeM
            keepRing.update(v, limit, now ?: fix?.timeMs ?: 0L)?.let { PredictRingM(it, v * it * 60.0) }
        } else null
        return base.copy(keep = keep)
    }

    /**
     * 高度の表示: 全体が OFF なら null。目盛りの幅は手動ならその幅、自動なら AltTapeSpan（要る幅は V/S から。
     * NO FIX・V/S がまだないときは V/S 0 として数える。時刻は今の時刻（REPLAY はトラックの時計））。
     * 足元の地面の標高 = 高度 − AGL（数値の欄と同じ値。AGL がなければ null）。次の WP の標高は WP の値、なければ標高のデータ（最高標高のファイル）のその地点の値
     */
    private fun altTapeState(fix: Fix?, vsMpm: Double?, wp: Waypoint?, now: Long?, agl: Double?): AltTapeState? {
        val c = settings.activePreset.altTape
        if (!c.on) {
            altTapeSpan.reset()
            return null
        }
        val span = if (!c.auto) c.spanM
        else altTapeSpan.update(AltTape.neededSpanM(c.minSpanM, c.autoSec, vsMpm?.let { it / 60.0 }), now ?: fix?.timeMs ?: 0L)
        val alt = fix?.let(::seaLevelM)
        val ground = if (alt != null && agl != null) alt - agl else null
        val wpElev = wp?.let { it.eleM ?: terrain?.maxElevationM(it.lat, it.lon)?.toDouble() }
        return AltTapeState(span, ground, wpElev)
    }

    /** 今の時刻（REPLAY のトラックの時計）までの歩数。REPLAY で歩数があるときだけ */
    private fun stepsState(now: Long?): StepsState? {
        val s = replaySteps ?: return null
        if (sourceKind != SourceKind.REPLAY || now == null) return null
        return StepsState(s.total, s.countUntil(now), s.lastStepMs(now), s.countUntil(now, byRecv = true))
    }

    /**
     * AUTO の判定の問い。画面が分かれば次の WP を画面に投影して枠に収まるか、見えている隣り合う目標の間隔を見る。
     * 画面が分からなければ距離で判定する（次の WP が「縮尺 × Tuning.RANGE_DISTANCE_FIT_RATIO」以内）。
     * 隣り合う目標: 次の WP から先の有効・未到達の WP（HUD に描く数まで）。到達済みと自機は数えない。
     */
    private fun rangeProbe(fix: Fix, next: Int, headingDeg: Double?): RangeProbe {
        val wp = waypoints[next]
        val target = Geo.toEN(fix.lat, fix.lon, wp.lat, wp.lon)
        val vp = viewport
        if (vp == null) {
            val dist = Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon)
            return object : RangeProbe {
                override fun fits(rangeM: Double) = dist <= rangeM * Tuning.RANGE_DISTANCE_FIT_RATIO
                override val distanceM = dist
                override val targetKey = Triple(next, wp.lat, wp.lon)
            }
        }
        val points = (next until waypoints.size)
            .map { waypoints[it] }
            .filter { it.enabled && !it.reached }
            .take(settings.hudWpCount.coerceAtLeast(1))
            .map { Geo.toEN(fix.lat, fix.lon, it.lat, it.lon) }
        val s = settings
        return object : RangeProbe {
            override fun fits(rangeM: Double) = vp.fits(rangeM, target, headingDeg, s)
            override fun separated(rangeM: Double) = vp.separated(rangeM, points, headingDeg, s)
            override val distanceM = Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon)
            override val targetKey = Triple(next, wp.lat, wp.lon)
        }
    }

    private fun countdown(now: Long?, target: LocalTime?): Long? =
        if (now != null && target != null) WaypointNav.countdownSec(now, target, zoneOf()) else null

    private companion object {
        /** 到達の判定の順（ReplayReach.fromCheck） */
        const val CHECK_RADIUS = 0
        const val CHECK_SIDE = 1
        const val CHECK_PASS = 2
        const val CHECK_NONE = 3
    }
}
