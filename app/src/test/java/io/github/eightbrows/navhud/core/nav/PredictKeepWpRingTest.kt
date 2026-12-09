package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.PredictRingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 20261209-D03: 予測の距離環の 10 本の枠・画面に 1 本残す環（時間は自動・ヒステリシス）・次の WP の環・文字が重なるときに省く。
 */
class PredictKeepWpRingTest {

    private val t0 = 1_800_000_000_000L
    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)

    private fun fix(sec: Double, east: Double, north: Double, speed: Double, bearing: Double) = Fix(
        timeMs = t0 + Math.round(sec * 1000),
        lat = TestGeo.lat(north), lon = TestGeo.lon(east),
        speedMps = speed.toFloat(), bearingDeg = bearing.toFloat(), horizAccM = 4f, bearingAccDeg = 5f,
    )

    private fun engine(mode: TravelMode = TravelMode.CAR, display: DisplayMode = DisplayMode.ARC, f: (ReachProfile) -> ReachProfile = { it }): NavEngine =
        NavEngine(NavSettings(displayMode = display).selectTravelMode(mode).editReach { f(it.copy(predictRings = true)) }, zone, SourceKind.REPLAY)

    /** 東へ v [m/s] で n 秒 */
    private fun goEast(e: NavEngine, n: Int, v: Double): NavState {
        var st: NavState? = null
        for (i in 0..n) {
            val fx = fix(i.toDouble(), v * i, 0.0, v, 90.0)
            st = e.onFix(fx, fx.timeMs)
        }
        return st!!
    }

    @Test
    fun keepRingPicksTheLongestRoundTime() {
        // 切りのいい値: 1・2・5・10・15・20・30・45・60・90・120・180・240・300・360・480・600 分
        assertEquals(listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 300, 360, 480, 600), io.github.eightbrows.navhud.core.Tuning.PREDICT_KEEP_RING_MIN)
        val k = KeepRing()
        // 10 m/s・収まる半径 20 km: 30 分（18 km）。45 分（27 km）は収まらない
        assertEquals(30, k.update(10.0, 20_000.0, 0L))
        // 1 m/s・収まる半径 1000 km: いちばん長い 600 分
        assertEquals(600, KeepRing().update(1.0, 1_000_000.0, 0L))
        // 1 分でも収まらない（20 m/s × 60 秒 = 1200 m > 1000 m）: 描かない
        assertNull(KeepRing().update(20.0, 1000.0, 0L))
        // 速さがない: 描かない
        assertNull(KeepRing().update(null, 1000.0, 0L))
        assertNull(KeepRing().update(0.0, 1000.0, 0L))
    }

    @Test
    fun keepRingHysteresis() {
        // 今の値が収まらなくなったらすぐ短い値にする。長い値にするのは、長い値の半径が端の手前の 90% 以内に収まる状態が 10 秒続いたときだけ
        val k = KeepRing()
        assertEquals(30, k.update(10.0, 20_000.0, 0L))
        // 11.2 m/s: 30 分 = 20.16 km > 20 km → すぐ 20 分
        assertEquals(20, k.update(11.2, 20_000.0, 1_000L))
        // 10.9 m/s: 30 分 = 19.6 km は収まるが、18 km（90%）を超えるので 20 分のまま
        assertEquals(20, k.update(10.9, 20_000.0, 2_000L))
        assertEquals(20, k.update(10.1, 20_000.0, 3_000L))
        // 9.9 m/s: 30 分 = 17.8 km ≤ 18 km。10 秒続くまでは 20 分のまま、続いたら 30 分
        assertEquals(20, k.update(9.9, 20_000.0, 4_000L))
        assertEquals(20, k.update(9.9, 20_000.0, 13_000L))
        assertEquals(30, k.update(9.9, 20_000.0, 14_000L))
        // 途中で上げられない点があると数え直す
        val k2 = KeepRing()
        k2.update(11.2, 20_000.0, 0L)
        k2.update(9.9, 20_000.0, 1_000L)
        k2.update(10.5, 20_000.0, 6_000L)
        assertEquals(20, k2.update(9.9, 20_000.0, 11_000L))
        assertEquals(30, k2.update(9.9, 20_000.0, 21_000L))
        // 幅も待ちもない形（比べ）: 10.9 m/s ですぐ 30 分に戻る
        val k0 = KeepRing(upMargin = 0.0, upHoldMs = 0L)
        k0.update(10.0, 20_000.0, 0L)
        assertEquals(20, k0.update(11.2, 20_000.0, 1_000L))
        assertEquals(30, k0.update(10.9, 20_000.0, 2_000L))
        // 測り直し
        k.reset()
        assertNull(k.minutes)
    }

    @Test
    fun keepRingLimitInArcAndNorthUp() {
        // 20261209-D04 から長い方向の縁まで: ARC は自機から地図の枠の上の縁まで、North Up は自機から上下の縁まで（枠の高さの半分）
        val vp = HudViewport(rect, HudMetrics())
        val arc = NavSettings(displayMode = DisplayMode.ARC)
        val nup = NavSettings(displayMode = DisplayMode.NORTH_UP)
        val ownArc = ownShipAt(rect, arc)
        assertEquals(ownArc.y - rect.top.toDouble(), vp.keepRingLimitM(1000.0, arc) * vp.pxPerM(1000.0, arc), 1e-3)
        // 前の限度（ARC は基準の距離環 = 縮尺）より遠い
        assertTrue(vp.keepRingLimitM(1000.0, arc) > 1000.0)
        assertEquals(640.0, vp.keepRingLimitM(1000.0, nup) * vp.pxPerM(1000.0, nup), 1e-3)
        assertEquals(rect.height / 2.0, ownShipAt(rect, nup).y.toDouble(), 1e-3)
        // 前の限度（自機から左右の縁 360 px）より遠い
        assertTrue(vp.keepRingLimitM(1000.0, nup) * vp.pxPerM(1000.0, nup) > 360.0)
    }

    @Test
    fun keepRingLimitInLandscape() {
        // 横長の画面（幅 > 高さ）: どちらの表示も、自機から左右の縁まで（自機は横の中央なので幅の半分）
        val wide = HudRect(0f, 0f, 1280f, 720f)
        val vp = HudViewport(wide, HudMetrics())
        for (mode in DisplayMode.entries) {
            val st = NavSettings(displayMode = mode)
            assertEquals(wide.width / 2.0, ownShipAt(wide, st).x.toDouble(), 1e-3)
            assertEquals("$mode", 640.0, vp.keepRingLimitM(1000.0, st) * vp.pxPerM(1000.0, st), 1e-3)
        }
    }

    /** 画面の自機の位置（HudSceneBuilder の投影の原点） */
    private fun ownShipAt(r: HudRect, st: NavSettings) =
        HudSceneBuilder.build(NavState(fix = fix(0.0, 0.0, 0.0, 10.0, 0.0), noFix = false, settings = st, rangeM = 1000.0), r).ownShip!!.at

    @Test
    fun engineGivesTheKeepRing() {
        // 自動車 15 m/s（係数 0.6 → 9 m/s）。縮尺（AUTO なし・起動時 R1 100m = 縮尺 200 m）: 1 分 = 540 m は収まらない
        val small = goEast(engine { it.copy(autoRange = false, initialRangeKm = 0.2) }, 30, 15.0)
        assertNull(small.predictRings!!.keep)
        // 縮尺 20 km: 30 分 = 16.2 km、45 分 = 24.3 km → 30 分
        val e = engine { it.copy(autoRange = false, initialRangeKm = 20.0) }
        val st = goEast(e, 30, 15.0)
        val keep = st.predictRings!!.keep!!
        assertEquals(30, keep.minutes)
        assertEquals(15.0 * 0.6 * 30 * 60, keep.radiusM, 50.0)
        // 設定が OFF なら出さない
        assertNull(goEast(engine { it.copy(autoRange = false, initialRangeKm = 20.0, predictKeepRing = false) }, 30, 15.0).predictRings!!.keep)
        // 全体が OFF なら何も出さない
        assertNull(goEast(engine { it.copy(predictRings = false) }, 30, 15.0).predictRings)
        // North Up（画面が分かる）: 収まる半径は上下の縁まで（20261209-D04。前は左右の縁まで）
        val en = engine(display = DisplayMode.NORTH_UP) { it.copy(autoRange = false, initialRangeKm = 20.0) }
        val vp = HudViewport(rect, HudMetrics())
        en.setViewport(vp)
        val stN = goEast(en, 30, 15.0)
        val limit = vp.keepRingLimitM(stN.rangeM, stN.settings)
        val kn = stN.predictRings!!.keep!!
        assertTrue(kn.radiusM <= limit)
        val next = io.github.eightbrows.navhud.core.Tuning.PREDICT_KEEP_RING_MIN.first { it > kn.minutes }
        assertTrue(9.0 * next * 60 > limit * 0.9)
    }

    @Test
    fun keepRingOnlyWhenNoSetRingIsOnScreen() {
        val f = fix(0.0, 0.0, 0.0, 10.0, 90.0)
        fun scene(rings: List<PredictRingM>) = HudSceneBuilder.build(
            NavState(fix = f, noFix = false, settings = NavSettings(), rangeM = 1000.0,
                predictRings = PredictRingsState(10.0, rings, keep = PredictRingM(1, 600.0))),
            rect,
        ).predictRings
        // 設定した環が全部画面の外（画面を全部囲む）: 1 本残す環を描く（点線の種類・「約1分」の文字）
        val off = scene(listOf(PredictRingM(30, 18_000.0), PredictRingM(60, 36_000.0)))
        assertEquals(listOf(PredictRingKind.KEEP), off.map { it.kind })
        assertEquals(1, off[0].minutes)
        assertNotNull(off[0].labelAt)
        // 設定した環が 1 本でも画面にあれば描かない
        val on = scene(listOf(PredictRingM(5, 900.0), PredictRingM(60, 36_000.0)))
        assertEquals(listOf(PredictRingKind.SET), on.map { it.kind })
        // ON の枠が 1 本もない（設定した環が画面にない）: 描く
        assertEquals(listOf(PredictRingKind.KEEP), scene(emptyList()).map { it.kind })
    }

    @Test
    fun wpRing() {
        // 次の WP（東 3 km）。歩行ではなく自動車 15 m/s
        fun run(f: (ReachProfile) -> ReachProfile): NavState {
            val e = engine { f(it.copy(autoRange = false, initialRangeKm = 5.0)) }
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(3000.0))))
            return goEast(e, 30, 15.0)
        }
        // 初期値は OFF
        assertNull(run { it }.predictRings!!.wp)
        val st = run { it.copy(predictWpRing = true) }
        val wp = st.predictRings!!.wp!!
        // 半径は次の WP までの直線距離、文字は WP の ETA の残り時間（画面の ETA と同じ値。四捨五入した分）
        assertEquals(st.nextWpDistanceM!!, wp.radiusM, 1e-9)
        assertEquals(((st.etaMs!! - st.nowMs!!) / 60_000.0).roundToInt(), wp.minutes)
        // 残り 2550 m ÷（15 × 0.6）= 283 秒 → 5 分
        assertEquals(5, wp.minutes)
        // 画面: WP の色の環（20261209-D04 から文字なし。分は次の WP の文字のいちばん上の行）
        val sc = HudSceneBuilder.build(st, rect)
        val w = sc.predictRings.single { it.kind == PredictRingKind.WP }
        val own = sc.ownShip!!.at
        assertEquals(own, w.center)
        assertNull(w.labelAt)
        val nextLines = (sc.wpMarks.firstOrNull { it.next }?.lines ?: sc.arrows.single().lines)
        assertEquals("5 min", nextLines.first())
        // 環の設定が OFF でも、次の WP の文字の分は出る
        val off = HudSceneBuilder.build(run { it }, rect)
        assertEquals("5 min", (off.wpMarks.firstOrNull { it.next }?.lines ?: off.arrows.single().lines).first())
        // 次の WP がない・ETA が出ていないときは出さない
        assertNull(PredictRings.wpRing(null, 1L, 0L))
        assertNull(PredictRings.wpRing(100.0, null, 0L))
        // 次の WP の環はラベルの残り時間が 0 より小さくならない
        assertEquals(0, PredictRings.wpRing(10.0, 1_000L, 5_000L)!!.minutes)
    }

    @Test
    fun overlappingLabelsDropTheShorterTime() {
        // 近い半径の環（10 分と 15 分が 30 px ほど）: 短い 10 分の文字を省く（環は描く）
        val f = fix(0.0, 0.0, 0.0, 1.0, 90.0)
        val rings = listOf(PredictRingM(10, 400.0), PredictRingM(15, 420.0), PredictRingM(30, 900.0))
        val sc = HudSceneBuilder.build(NavState(fix = f, noFix = false, settings = NavSettings(), rangeM = 1000.0, predictRings = PredictRingsState(1.0, rings)), rect)
        val by = sc.predictRings.associateBy { it.minutes }
        assertEquals(setOf(10, 15, 30), by.keys)
        assertNull(by[10]!!.labelAt)
        assertNotNull(by[15]!!.labelAt)
        assertNotNull(by[30]!!.labelAt)
        // 離れていれば両方出す
        val apart = HudSceneBuilder.build(
            NavState(fix = f, noFix = false, settings = NavSettings(), rangeM = 1000.0, predictRings = PredictRingsState(1.0, listOf(PredictRingM(10, 300.0), PredictRingM(30, 900.0)))),
            rect,
        ).predictRings
        assertTrue(apart.all { it.labelAt != null })
    }

    @Test
    fun tenSlotsAndSaving() {
        // 保存してある 1〜5 本目はそのまま引き継ぐ。6〜10 本目は初期値（OFF）
        val old = mapOf(
            SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT,
            "car.predictRings" to "true", "car.predictRing4On" to "true", "car.predictRing5Min" to "600",
        )
        val car = SettingsCodec.decode(old).carProfile
        assertEquals(10, car.predictRingSlots.size)
        assertEquals(PredictRing(true, 240), car.predictRingSlots[3])
        assertEquals(PredictRing(false, 600), car.predictRingSlots[4])
        assertEquals(PredictRings.CAR.drop(5), car.predictRingSlots.drop(5))
        assertTrue(car.predictKeepRing)
        assertFalse(car.predictWpRing)
        // 1 本残す（初期値 ON）・次の WP の環（初期値 OFF）・6〜10 本目を変えると保存する。変えた所は 1 つずつ
        val c = NavSettings().editReach { p ->
            p.copy(predictKeepRing = false, predictWpRing = true, predictRingSlots = p.predictRingSlots.mapIndexed { i, r -> if (i == 9) PredictRing(true, 180) else r })
        }
        assertEquals(3, c.changedCount(TravelMode.CAR))
        val enc = SettingsCodec.encode(c)
        assertEquals("false", enc["car.predictKeepRing"])
        assertEquals("true", enc["car.predictWpRing"])
        assertEquals("true", enc["car.predictRing10On"])
        assertNull(enc["car.predictRing10Min"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 初期値のままなら書かない
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { "predict" in it })
    }
}
