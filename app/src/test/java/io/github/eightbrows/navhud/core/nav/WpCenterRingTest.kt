package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.view.CircleClip
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.PredictRingKind
import io.github.eightbrows.navhud.core.view.SettingKey
import io.github.eightbrows.navhud.core.view.SettingsOutline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 20261210-D02: WP 中心の環（次の WP を中心に自機を通る環）。半径・中心・画面の外の WP・交わらないとき・次の WP がない・NO FIX・PAN・
 * 予測の距離環の全体が OFF でも出る・次の WP の環と別々の ON / OFF・初期値 OFF・保存・設定画面で薄くしない・見た目だけ・画面にかかる弧の求め方
 */
class WpCenterRingTest {

    private val t0 = 1_800_000_000_000L
    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val f = Fix(timeMs = t0, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)

    private fun settings(on: Boolean = true, display: DisplayMode = DisplayMode.ARC, f: (ReachProfile) -> ReachProfile = { it }) =
        NavSettings(displayMode = display).editReach { f(it.copy(predictWpCenterRing = on)) }

    /** 次の WP は自機から東 east・北 north [m]（方位がないので、ARC も北が上） */
    private fun scene(
        s: NavSettings,
        east: Double = 300.0,
        north: Double = 400.0,
        next: Int? = 0,
        rangeM: Double = 1000.0,
        noFix: Boolean = false,
        pan: PanView? = null,
        rings: PredictRingsState? = null,
    ): HudScene = HudSceneBuilder.build(
        NavState(
            fix = f, noFix = noFix, settings = s, rangeM = rangeM, pan = pan, predictRings = rings,
            waypoints = listOf(Waypoint("A", TestGeo.lat(north), TestGeo.lon(east))), nextWpIndex = next,
        ),
        rect, HudMetrics(),
    )

    /** 折れ線の全部の点が、中心 c から半径 r の円の上にある（px） */
    private fun assertOnCircle(arcs: List<List<P>>, cx: Double, cy: Double, r: Double, tol: Double) {
        assertTrue(arcs.isNotEmpty())
        for (arc in arcs) for (p in arc) assertEquals(r, hypot(p.x - cx, p.y - cy), tol)
    }

    @Test
    fun radiusIsTheDistanceToTheNextWpAndPassesOwnShip() {
        // ARC（方位なし = 北が上）: 1 m = 360 / 1000 px。WP は東 300・北 400 m（500 m）
        val sc = scene(settings())
        val own = sc.ownShip!!.at
        val k = (rect.width / 2) / 1000.0
        val cx = own.x + 300 * k
        val cy = own.y - 400 * k
        // 中心は次の WP の印の位置
        val mark = sc.wpMarks.single { it.next }.at
        assertEquals(cx, mark.x.toDouble(), 0.01)
        assertEquals(cy, mark.y.toDouble(), 0.01)
        // 半径は自機から次の WP までの今の距離（500 m）。環は自機を通る
        assertOnCircle(sc.wpCenterRing, cx, cy, 500 * k, 0.05)
        assertEquals(500 * k, hypot(own.x - cx, own.y - cy), 0.01)
        // 画面にまるごと入る円は、閉じた 1 本の折れ線（始めと終わりが同じ点）
        assertEquals(1, sc.wpCenterRing.size)
        val arc = sc.wpCenterRing.single()
        assertEquals(arc.first().x, arc.last().x, 0.01f)
        assertEquals(arc.first().y, arc.last().y, 0.01f)
        // North Up でも同じ（中心は WP、自機を通る）
        val nu = scene(settings(display = DisplayMode.NORTH_UP))
        val nOwn = nu.ownShip!!.at
        val nMark = nu.wpMarks.single { it.next }.at
        val r = hypot((nOwn.x - nMark.x).toDouble(), (nOwn.y - nMark.y).toDouble())
        assertOnCircle(nu.wpCenterRing, nMark.x.toDouble(), nMark.y.toDouble(), r, 0.05)
    }

    @Test
    fun offScreenWpDrawsOnlyThePartOnScreen() {
        // WP が北 20 km（縮尺 1 km の画面のずっと外）: 画面にかかる弧だけを描く。点は全部画面の中で、両端は画面の縁
        val sc = scene(settings(), east = 0.0, north = 20_000.0)
        val own = sc.ownShip!!.at
        val k = (rect.width / 2) / 1000.0
        val cx = own.x.toDouble()
        val cy = own.y - 20_000 * k
        assertTrue(cy < rect.top)
        assertOnCircle(sc.wpCenterRing, cx, cy, 20_000 * k, 0.05)
        for (arc in sc.wpCenterRing) {
            for (p in arc) assertTrue(rect.contains(p))
            for (end in listOf(arc.first(), arc.last())) {
                val edges = listOf(end.x - rect.left, end.x - rect.right, end.y - rect.top, end.y - rect.bottom)
                assertTrue("$end", edges.any { kotlin.math.abs(it) < 0.01f })
            }
        }
        // 自機は円の上
        assertEquals(20_000 * k, hypot(own.x - cx, own.y - cy), 0.05)
        // とても遠い WP（北 2000 km）でも、画面にかかる所だけの少ない点で描く
        val far = scene(settings(), east = 0.0, north = 2_000_000.0)
        assertTrue(far.wpCenterRing.isNotEmpty())
        assertTrue(far.wpCenterRing.sumOf { it.size } < 400)
        for (p in far.wpCenterRing.flatten()) assertTrue(rect.contains(p))
    }

    @Test
    fun notDrawnWhenTheRingMissesTheScreen() {
        // PAN で自機から東 6 km を見る: 自機と WP（北 100 m）の小さな環は画面にかからない
        val pan = PanView(TestGeo.lat(0.0), TestGeo.lon(6000.0), 0.0)
        assertTrue(scene(settings(), east = 0.0, north = 100.0, pan = pan).wpCenterRing.isEmpty())
        // 画面がまるごと環の中（画面にかかる線がない）も描かない（CircleClip）
        assertTrue(CircleClip.polylines(360.0, 640.0, 5000.0, rect).isEmpty())
        // 画面の外の小さな円
        assertTrue(CircleClip.polylines(-500.0, -500.0, 100.0, rect).isEmpty())
        // 自機が WP の上（半径 0）も描かない
        assertTrue(scene(settings(), east = 0.0, north = 0.0).wpCenterRing.isEmpty())
    }

    @Test
    fun notDrawnWithoutNextWpOrAtNoFixButDrawnInPan() {
        // 次の WP がない（全部到達・WP なし）
        assertTrue(scene(settings(), next = null).wpCenterRing.isEmpty())
        // NO FIX
        assertTrue(scene(settings(), noFix = true).wpCenterRing.isEmpty())
        // PAN 中は描く（中心は WP の地図の上の位置、自機を通る）
        val pan = PanView(TestGeo.lat(200.0), TestGeo.lon(-100.0), 30.0)
        val sc = scene(settings(), pan = pan)
        val own = sc.ownShip!!.at
        val mark = sc.wpMarks.single { it.next }.at
        val r = hypot((own.x - mark.x).toDouble(), (own.y - mark.y).toDouble())
        assertTrue(r > 10)
        assertOnCircle(sc.wpCenterRing, mark.x.toDouble(), mark.y.toDouble(), r, 0.05)
    }

    @Test
    fun independentOfPredictRingsAndOfTheNextWpRing() {
        // 予測の距離環の全体が OFF（状態がない = 速さもない）でも、この設定だけで描く
        val ringsOff = settings { it.copy(predictRings = false) }
        assertFalse(ringsOff.predictRings)
        assertTrue(scene(ringsOff, rings = null).wpCenterRing.isNotEmpty())
        // 形が「距離環に分」でも同じ
        val onRange = settings { it.copy(predictRings = true, predictRingStyle = PredictRingStyle.ON_RANGE) }
        assertTrue(scene(onRange, rings = PredictRingsState(10.0, emptyList())).wpCenterRing.isNotEmpty())
        // 設定が OFF なら、予測の距離環が ON でも描かない
        assertTrue(scene(settings(on = false) { it.copy(predictRings = true) }, rings = PredictRingsState(10.0, emptyList())).wpCenterRing.isEmpty())
        // 次の WP の環とは別々: 次の WP の環だけ ON → 次の WP の環だけ、WP 中心の環だけ ON → WP 中心の環だけ
        fun engineScene(wpRing: Boolean, center: Boolean): HudScene {
            val s = NavSettings().selectTravelMode(TravelMode.WALK)
                .editReach { it.copy(predictRings = true, predictWpRing = wpRing, predictWpCenterRing = center) }
            val e = NavEngine(s, zone, SourceKind.REPLAY)
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(400.0))))
            var st: NavState? = null
            for (i in 0..60) {
                val fx = Fix(timeMs = t0 + i * 1000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(1.5 * i), speedMps = 1.5f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)
                st = e.onFix(fx, fx.timeMs)
            }
            return HudSceneBuilder.build(st!!, rect, HudMetrics())
        }
        val wpOnly = engineScene(wpRing = true, center = false)
        assertTrue(wpOnly.predictRings.any { it.kind == PredictRingKind.WP })
        assertTrue(wpOnly.wpCenterRing.isEmpty())
        val centerOnly = engineScene(wpRing = false, center = true)
        assertTrue(centerOnly.predictRings.none { it.kind == PredictRingKind.WP })
        assertTrue(centerOnly.wpCenterRing.isNotEmpty())
        val both = engineScene(wpRing = true, center = true)
        assertTrue(both.predictRings.any { it.kind == PredictRingKind.WP })
        assertTrue(both.wpCenterRing.isNotEmpty())
    }

    @Test
    fun defaultOffSavingAndSettingsScreen() {
        // 初期値はどのプリセットも OFF
        assertFalse(ReachProfile.CAR.predictWpCenterRing)
        assertFalse(ReachProfile.WALK.predictWpCenterRing)
        assertFalse(NavSettings().predictWpCenterRing)
        assertTrue(scene(NavSettings()).wpCenterRing.isEmpty())
        // 保存して読み戻す（初期値から変えた所だけを書く）。プリセットの変えた所に数える
        val s = NavSettings().selectTravelMode(TravelMode.WALK).editReach { it.copy(predictWpCenterRing = true) }
        val enc = SettingsCodec.encode(s)
        assertEquals("true", enc["walk.predictWpCenterRing"])
        assertTrue(SettingsCodec.decode(enc).predictWpCenterRing)
        assertNull(SettingsCodec.encode(NavSettings())["car.predictWpCenterRing"])
        assertEquals(listOf("predictWpCenterRing"), s.reachProfile.changesFrom(ReachProfile.WALK))
        assertEquals(1, s.changedCount(TravelMode.WALK))
        // 読めない値はそのプリセットの初期値（OFF）
        assertFalse(SettingsCodec.decode(enc + mapOf("walk.predictWpCenterRing" to "maybe")).predictWpCenterRing)
        // 設定画面: 予測の距離環の囲みの中、「次の WP の環」のすぐ下。全体が OFF でも薄くしない
        val items = SettingsOutline.PREDICT_RINGS_ITEMS
        assertEquals(items.indexOf(SettingKey.PREDICT_WP_RING) + 1, items.indexOf(SettingKey.PREDICT_WP_CENTER_RING))
        assertFalse(SettingsOutline.predictRingsDimmed(SettingKey.PREDICT_WP_CENTER_RING, ringsOn = false, onRange = false))
        assertFalse(SettingsOutline.predictRingsDimmed(SettingKey.PREDICT_WP_CENTER_RING, ringsOn = false, onRange = true))
        assertTrue(SettingsOutline.predictRingsDimmed(SettingKey.PREDICT_WP_RING, ringsOn = false, onRange = false))
    }

    @Test
    fun displayOnly() {
        // WP 中心の環のオン / オフで、HDG・GS・ETA・縮尺・AUTO・到達の判定は同じ
        fun run(on: Boolean): List<String> {
            val e = NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editReach { it.copy(predictWpCenterRing = on) }, zone, SourceKind.REPLAY)
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(60.0)), Waypoint("B", TestGeo.lat(40.0), TestGeo.lon(80.0))))
            return (0..60).map { i ->
                val fx = Fix(
                    timeMs = t0 + i * 1000L, lat = TestGeo.lat(0.3 * sin(i.toDouble()) + if (i > 40) 0.8 * (i - 40) else 0.0), lon = TestGeo.lon(1.5 * i),
                    speedMps = 1.5f, bearingDeg = (90.0 + 5 * sin(i * 0.7)).toFloat(), horizAccM = 4f, bearingAccDeg = 5f,
                )
                val st = e.onFix(fx, fx.timeMs)
                "${st.heading.deg} ${st.groundSpeedMps} ${st.etaMs} ${st.rangeM} ${st.rangeAuto} ${st.nextWpIndex} ${st.waypoints.map { it.reached }}"
            }
        }
        assertEquals(run(false), run(true))
    }

    @Test
    fun circleClipArcs() {
        // 円が画面の左の縁をまたぐ: 画面の中の弧 1 本（両端は左の縁）
        val a = CircleClip.polylines(0.0, 640.0, 100.0, rect)
        assertEquals(1, a.size)
        assertEquals(0f, a.single().first().x, 0.01f)
        assertEquals(0f, a.single().last().x, 0.01f)
        assertTrue(a.single().all { it.x >= 0f })
        // 左上の角を囲む円: 角の中の弧 1 本（上の縁 → 左の縁）
        val b = CircleClip.polylines(-30.0, -40.0, 100.0, rect).single()
        val ends = setOf(b.first(), b.last())
        assertTrue(ends.any { kotlin.math.abs(it.y) < 0.01f } && ends.any { kotlin.math.abs(it.x) < 0.01f })
        // 画面の縦を横切る大きな円（中心が画面の左のずっと外）: 上の縁から下の縁までの弧 1 本
        val c = CircleClip.polylines(-100_000.0, 640.0, 100_360.0, rect).single()
        assertEquals(setOf(0f, 1280f), setOf(c.first().y, c.last().y).map { Math.round(it).toFloat() }.toSet())
        // 中心が画面の中で、4 つの縁をまたぐ円: 四隅の 4 本の弧
        assertEquals(4, CircleClip.polylines(360.0, 640.0, 700.0, rect).size)
        // 弧の点と弧の離れは小さい（弦のまん中が円から 0.3 px 以内）
        for (arc in CircleClip.polylines(360.0, 640.0, 300.0, rect)) for ((p, q) in arc.zipWithNext()) {
            val m = P((p.x + q.x) / 2, (p.y + q.y) / 2)
            assertEquals(300.0, hypot(m.x - 360.0, m.y - 640.0), 0.3)
        }
        // 1 周を細かく見ても、画面の中の弧だけ（自前の確かめ: 角度を 3600 に分けて、画面の中の点はどれも弧の近くにある）
        val arcs = CircleClip.polylines(100.0, 100.0, 300.0, rect)
        for (i in 0 until 3600) {
            val t = 2 * PI * i / 3600
            val x = 100.0 + 300.0 * cos(t)
            val y = 100.0 + 300.0 * sin(t)
            if (x < 1 || x > 719 || y < 1 || y > 1279) continue
            assertTrue(arcs.flatten().any { hypot(it.x - x, it.y - y) < 6.0 })
        }
    }
}
