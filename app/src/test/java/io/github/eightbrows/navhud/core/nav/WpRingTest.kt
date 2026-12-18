package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.changesFrom
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.CircleClip
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.P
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
 * 20261211-D02: WP の環（OFF / 自機中心 / WP 中心 / 中点中心。前の 20261210-D02 の WP 中心の環と 20261209-D03 の次の WP の環をまとめた）。
 * 3 つの中心と半径・画面の外の WP・交わらないとき・次の WP がない・NO FIX・PAN・予測の距離環の全体が OFF でも出る・1 つだけ描く・
 * 初期値 OFF・保存と前の保存からの移し・設定画面の置き場所・見た目だけ・画面にかかる弧の求め方
 */
class WpRingTest {

    private val t0 = 1_800_000_000_000L
    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val f = Fix(timeMs = t0, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)

    private fun settings(mode: WpRingMode = WpRingMode.WP, display: DisplayMode = DisplayMode.ARC, f: (PresetValues) -> PresetValues = { it }) =
        NavSettings(displayMode = display).editPreset { f(it.copy(wpRing = mode)) }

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
        assertOnCircle(sc.wpRing, cx, cy, 500 * k, 0.05)
        assertEquals(500 * k, hypot(own.x - cx, own.y - cy), 0.01)
        // 画面にまるごと入る円は、閉じた 1 本の折れ線（始めと終わりが同じ点）
        assertEquals(1, sc.wpRing.size)
        val arc = sc.wpRing.single()
        assertEquals(arc.first().x, arc.last().x, 0.01f)
        assertEquals(arc.first().y, arc.last().y, 0.01f)
        // North Up でも同じ（中心は WP、自機を通る）
        val nu = scene(settings(display = DisplayMode.NORTH_UP))
        val nOwn = nu.ownShip!!.at
        val nMark = nu.wpMarks.single { it.next }.at
        val r = hypot((nOwn.x - nMark.x).toDouble(), (nOwn.y - nMark.y).toDouble())
        assertOnCircle(nu.wpRing, nMark.x.toDouble(), nMark.y.toDouble(), r, 0.05)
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
        assertOnCircle(sc.wpRing, cx, cy, 20_000 * k, 0.05)
        for (arc in sc.wpRing) {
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
        assertTrue(far.wpRing.isNotEmpty())
        assertTrue(far.wpRing.sumOf { it.size } < 400)
        for (p in far.wpRing.flatten()) assertTrue(rect.contains(p))
    }

    @Test
    fun notDrawnWhenTheRingMissesTheScreen() {
        // PAN で自機から東 6 km を見る: 自機と WP（北 100 m）の小さな環は画面にかからない
        val pan = PanView(TestGeo.lat(0.0), TestGeo.lon(6000.0), 0.0)
        assertTrue(scene(settings(), east = 0.0, north = 100.0, pan = pan).wpRing.isEmpty())
        // 画面がまるごと環の中（画面にかかる線がない）も描かない（CircleClip）
        assertTrue(CircleClip.polylines(360.0, 640.0, 5000.0, rect).isEmpty())
        // 画面の外の小さな円
        assertTrue(CircleClip.polylines(-500.0, -500.0, 100.0, rect).isEmpty())
        // 自機が WP の上（半径 0）も描かない
        assertTrue(scene(settings(), east = 0.0, north = 0.0).wpRing.isEmpty())
    }

    @Test
    fun notDrawnWithoutNextWpOrAtNoFixButDrawnInPan() {
        // 次の WP がない（全部到達・WP なし）
        assertTrue(scene(settings(), next = null).wpRing.isEmpty())
        // NO FIX
        assertTrue(scene(settings(), noFix = true).wpRing.isEmpty())
        // PAN 中は描く（中心は WP の地図の上の位置、自機を通る）
        val pan = PanView(TestGeo.lat(200.0), TestGeo.lon(-100.0), 30.0)
        val sc = scene(settings(), pan = pan)
        val own = sc.ownShip!!.at
        val mark = sc.wpMarks.single { it.next }.at
        val r = hypot((own.x - mark.x).toDouble(), (own.y - mark.y).toDouble())
        assertTrue(r > 10)
        assertOnCircle(sc.wpRing, mark.x.toDouble(), mark.y.toDouble(), r, 0.05)
    }

    @Test
    fun independentOfPredictRingsAndOfTheNextWpRing() {
        // 予測の距離環の全体が OFF（状態がない = 速さもない）でも、この設定だけで描く
        val ringsOff = settings { it.copy(predictRings = false) }
        assertFalse(ringsOff.activePreset.predictRings)
        assertTrue(scene(ringsOff, rings = null).wpRing.isNotEmpty())
        // 形が「距離環に分」でも同じ
        val onRange = settings { it.copy(predictRings = true, predictRingStyle = PredictRingStyle.ON_RANGE) }
        assertTrue(scene(onRange, rings = PredictRingsState(10.0, emptyList())).wpRing.isNotEmpty())
        // 設定が OFF なら、予測の距離環が ON でも描かない
        assertTrue(scene(settings(WpRingMode.OFF) { it.copy(predictRings = true) }, rings = PredictRingsState(10.0, emptyList())).wpRing.isEmpty())
        // エンジンから: 予測の距離環の全体が OFF のまま、どの形でも 1 つの環（1 本以上の弧）だけ。予測の距離環の中に WP の色の環はもうない
        fun engineScene(mode: WpRingMode): HudScene {
            // 予測の距離環は 20261216-D11 から初期値 ON なので OFF にする
            val s = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(wpRing = mode, predictRings = false) }
            val e = NavEngine(s, zone, SourceKind.REPLAY)
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(400.0))))
            var st: NavState? = null
            for (i in 0..60) {
                val fx = Fix(timeMs = t0 + i * 1000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(1.5 * i), speedMps = 1.5f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)
                st = e.onFix(fx, fx.timeMs)
            }
            return HudSceneBuilder.build(st!!, rect, HudMetrics())
        }
        assertTrue(engineScene(WpRingMode.OFF).wpRing.isEmpty())
        for (m in listOf(WpRingMode.OWN, WpRingMode.WP, WpRingMode.MID)) {
            val sc = engineScene(m)
            assertTrue("$m", sc.wpRing.isNotEmpty())
            assertTrue("$m", sc.predictRings.isEmpty())
        }
    }

    @Test
    fun defaultOffSavingAndSettingsScreen() {
        // 初期値: どのプリセットも中点中心（自動車は 20261216-D11、歩行・航空機は 20261217-D01 から。前は OFF）
        assertEquals(WpRingMode.MID, PresetValues.CAR.wpRing)
        assertEquals(WpRingMode.MID, PresetValues.WALK.wpRing)
        assertEquals(WpRingMode.MID, PresetValues.AIR.wpRing)
        assertEquals(WpRingMode.MID, NavSettings().activePreset.wpRing)
        assertTrue(scene(NavSettings()).wpRing.isNotEmpty())
        assertTrue(scene(NavSettings().selectTravelMode(TravelMode.WALK)).wpRing.isNotEmpty())
        assertTrue(scene(NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(wpRing = WpRingMode.OFF) }).wpRing.isEmpty())
        // 保存して読み戻す（初期値から変えた所だけを書く）。プリセットの変えた所に 1 つ数える
        for (m in listOf(WpRingMode.OWN, WpRingMode.WP, WpRingMode.OFF)) {
            val s = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(wpRing = m) }
            val enc = SettingsCodec.encode(s)
            assertEquals(m.name, enc["walk.wpRing"])
            assertEquals(m, SettingsCodec.decode(enc).activePreset.wpRing)
            assertEquals(listOf("wpRing"), s.activePreset.changesFrom(PresetValues.WALK))
            assertEquals(1, s.changedCount(TravelMode.WALK))
            // 読めない値はそのプリセットの初期値（中点中心）
            assertEquals(WpRingMode.MID, SettingsCodec.decode(enc + mapOf("walk.wpRing" to "maybe")).activePreset.wpRing)
        }
        assertNull(SettingsCodec.encode(NavSettings())["car.wpRing"])
        // 前の 2 つの名前は書かない
        val enc = SettingsCodec.encode(NavSettings().editPreset { it.copy(wpRing = WpRingMode.OWN) })
        assertTrue(enc.keys.none { it.endsWith("predictWpRing") || it.endsWith("predictWpCenterRing") })
        // 設定画面: 20261212-D06 から「WP」の欄のプリセットの値（前は予測の距離環の囲みのすぐ下）。予測の距離環の囲みの中ではない
        val wp = SettingsOutline.SECTIONS.single { SettingKey.WP_RING in it.preset }
        assertEquals(io.github.eightbrows.navhud.core.settings.SettingsSectionId.WP, wp.id)
        assertFalse(SettingKey.WP_RING in SettingsOutline.PREDICT_RINGS_ITEMS)
    }

    @Test
    fun migrationFromTheTwoOldSettings() {
        fun read(vararg kv: Pair<String, String>) = SettingsCodec.decode(mapOf(SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT) + kv)
        // 次の WP の環が ON → 自機中心（WP 中心の環も ON でも自機中心）
        assertEquals(WpRingMode.OWN, read("car.predictWpRing" to "true").carPreset.wpRing)
        assertEquals(WpRingMode.OWN, read("car.predictWpRing" to "true", "car.predictWpCenterRing" to "true").carPreset.wpRing)
        // そうでなく WP 中心の環が ON → WP 中心
        assertEquals(WpRingMode.WP, read("walk.predictWpCenterRing" to "true").walkPreset.wpRing)
        assertEquals(WpRingMode.WP, read("walk.predictWpRing" to "false", "walk.predictWpCenterRing" to "true").walkPreset.wpRing)
        // 両方 OFF → OFF。保存がない → 初期値（自動車は 20261216-D11、歩行は 20261217-D01 から中点中心）
        assertEquals(WpRingMode.OFF, read("car.predictWpRing" to "false", "car.predictWpCenterRing" to "false").carPreset.wpRing)
        assertEquals(WpRingMode.MID, read().carPreset.wpRing)
        assertEquals(WpRingMode.MID, read().walkPreset.wpRing)
        // プリセットごと（カスタムも）
        assertEquals(WpRingMode.WP, read("custom1.predictWpCenterRing" to "true").customPresets[0].wpRing)
        // 新しい名前があれば、それを使う
        assertEquals(WpRingMode.MID, read("car.wpRing" to "MID", "car.predictWpRing" to "true").carPreset.wpRing)
        // 前の 2 つの名前は読み込みのときに消す（SettingsStore.load）。設定ファイルにあっても読めない項目に数えない
        assertTrue(SettingsCodec.isObsoleteKey("car.predictWpRing"))
        assertTrue(SettingsCodec.isObsoleteKey("walk.predictWpCenterRing"))
        assertTrue(SettingsCodec.isObsoleteKey("custom2.predictWpRing"))
        assertFalse(SettingsCodec.isObsoleteKey("car.wpRing"))
        assertTrue(SettingsCodec.importIssues(mapOf("car.predictWpRing" to "true", "walk.predictWpCenterRing" to "false")).isEmpty())
        // 移したあとに保存し直すと、新しい名前だけ
        val enc = SettingsCodec.encode(read("car.predictWpRing" to "true", "walk.predictWpCenterRing" to "true"))
        assertEquals("OWN", enc["car.wpRing"])
        assertEquals("WP", enc["walk.wpRing"])
        assertTrue(enc.keys.none { SettingsCodec.isObsoleteKey(it) })
        // fromOld の表
        assertEquals(WpRingMode.OWN, WpRingMode.fromOld(true, null))
        assertEquals(WpRingMode.WP, WpRingMode.fromOld(null, true))
        assertEquals(WpRingMode.OFF, WpRingMode.fromOld(false, null))
        assertNull(WpRingMode.fromOld(null, null))
    }

    @Test
    fun ownAndMidCenters() {
        // ARC（北が上）: WP は東 300・北 400 m（500 m）。1 m = 360 / 1000 px
        val k = (rect.width / 2) / 1000.0
        // 自機中心: 中心は自機、半径 500 m（WP を通る）
        val own = scene(settings(WpRingMode.OWN))
        val o = own.ownShip!!.at
        val mark = own.wpMarks.single { it.next }.at
        assertOnCircle(own.wpRing, o.x.toDouble(), o.y.toDouble(), 500 * k, 0.05)
        assertEquals(500 * k, hypot((mark.x - o.x).toDouble(), (mark.y - o.y).toDouble()), 0.01)
        // 中点中心: 中心は自機と WP の真ん中、半径 250 m（直径 = 自機と WP の距離。両方を通る）
        val mid = scene(settings(WpRingMode.MID))
        val mx = (o.x + mark.x) / 2.0
        val my = (o.y + mark.y) / 2.0
        assertOnCircle(mid.wpRing, mx, my, 250 * k, 0.05)
        assertEquals(250 * k, hypot(o.x - mx, o.y - my), 0.01)
        assertEquals(250 * k, hypot(mark.x - mx, mark.y - my), 0.01)
        // 画面にまるごと入るので、閉じた 1 本
        assertEquals(1, mid.wpRing.size)
        // North Up でも同じ
        val nu = scene(settings(WpRingMode.MID, display = DisplayMode.NORTH_UP))
        val no = nu.ownShip!!.at
        val nm = nu.wpMarks.single { it.next }.at
        val r = hypot((no.x - nm.x).toDouble(), (no.y - nm.y).toDouble()) / 2
        assertOnCircle(nu.wpRing, (no.x + nm.x) / 2.0, (no.y + nm.y) / 2.0, r, 0.05)
        val nOwn = scene(settings(WpRingMode.OWN, display = DisplayMode.NORTH_UP))
        assertOnCircle(nOwn.wpRing, no.x.toDouble(), no.y.toDouble(), 2 * r, 0.05)
        // 中心と半径の式
        assertEquals(Triple(10.0, 20.0, 50.0), HudSceneBuilder.wpRingCircle(WpRingMode.OWN, 10.0, 20.0, 40.0, 60.0))
        assertEquals(Triple(40.0, 60.0, 50.0), HudSceneBuilder.wpRingCircle(WpRingMode.WP, 10.0, 20.0, 40.0, 60.0))
        assertEquals(Triple(25.0, 40.0, 25.0), HudSceneBuilder.wpRingCircle(WpRingMode.MID, 10.0, 20.0, 40.0, 60.0))
        assertNull(HudSceneBuilder.wpRingCircle(WpRingMode.OFF, 10.0, 20.0, 40.0, 60.0))
    }

    @Test
    fun offScreenWpOwnAndMid() {
        // WP が北 20 km（画面のずっと外）: 中点中心は自機を通るので、画面にかかる弧だけ（点は全部画面の中）
        val mid = scene(settings(WpRingMode.MID), east = 0.0, north = 20_000.0)
        assertTrue(mid.wpRing.isNotEmpty())
        for (p in mid.wpRing.flatten()) assertTrue(rect.contains(p))
        // 自機中心は画面がまるごと環の中（画面にかかる線がない）なので描かない。WP が北 1.5 km なら画面にかかる所だけ描く
        assertTrue(scene(settings(WpRingMode.OWN), east = 0.0, north = 20_000.0).wpRing.isEmpty())
        val near = scene(settings(WpRingMode.OWN), east = 0.0, north = 1_500.0)
        assertTrue(near.wpRing.isNotEmpty())
        for (p in near.wpRing.flatten()) assertTrue(rect.contains(p))
        // どの形も、次の WP がない・NO FIX では描かず、PAN 中は描く
        val pan = PanView(TestGeo.lat(200.0), TestGeo.lon(-100.0), 30.0)
        for (m in listOf(WpRingMode.OWN, WpRingMode.WP, WpRingMode.MID)) {
            assertTrue("$m", scene(settings(m), next = null).wpRing.isEmpty())
            assertTrue("$m", scene(settings(m), noFix = true).wpRing.isEmpty())
            assertTrue("$m", scene(settings(m), pan = pan).wpRing.isNotEmpty())
        }
    }

    @Test
    fun displayOnly() {
        // WP の環のオン / オフで、HDG・GS・ETA・縮尺・AUTO・到達の判定は同じ
        fun run(on: Boolean): List<String> {
            val e = NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(wpRing = if (on) WpRingMode.MID else WpRingMode.OFF) }, zone, SourceKind.REPLAY)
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
