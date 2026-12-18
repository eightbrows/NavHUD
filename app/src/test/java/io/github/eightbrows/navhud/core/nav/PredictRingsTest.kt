package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.presetOf
import io.github.eightbrows.navhud.core.settings.resetCustom
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.sin

/**
 * 20261209-D01: 予測の距離環（速さ × 時間の環）の計算・出さないとき・描く所・設定と保存・見た目だけ。
 * 20261209-D02: 半径に進み具合の係数を掛ける（出す / 出さないは掛ける前の速さ）
 * 20261209-D03: 枠は 10 本。ON の枠がなくても状態は出す（1 本残す環・次の WP の環のため。PredictKeepWpRingTest）
 */
class PredictRingsTest {

    private val t0 = FIX_T0
    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)

    private fun engine(mode: TravelMode = TravelMode.WALK, on: Boolean = true, display: DisplayMode = DisplayMode.ARC): NavEngine =
        NavEngine(NavSettings(displayMode = display).selectTravelMode(mode).editPreset { it.copy(predictRings = on) }, zone, SourceKind.REPLAY)

    /** 東へ v [m/s] で n 秒 */
    private fun goEast(e: NavEngine, n: Int, v: Double = 1.5): NavState {
        var st: NavState? = null
        for (i in 0..n) {
            val f = fixSec(i.toDouble(), v * i, 0.0, v, 90.0)
            st = e.onFix(f, f.timeMs)
        }
        return st!!
    }

    @Test
    fun defaults() {
        // 全体はどのプリセットも ON（20261216-D11 に実機の設定にした。前は OFF）。10 本は 20261217-D01 から 3 つのプリセットで同じで、
        // 分の小さい順に 1・2・3・5・10・15・20・30・40・60 分、4 本目（5 分）と 5 本目（10 分）だけ ON
        assertTrue(PresetValues.CAR.predictRings)
        assertTrue(PresetValues.WALK.predictRings)
        assertTrue(PresetValues.AIR.predictRings)
        assertTrue(NavSettings().activePreset.predictRings)
        val expected = listOf(1, 2, 3, 5, 10, 15, 20, 30, 40, 60).map { PredictRing(it == 5 || it == 10, it) }
        for (p in listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR)) assertEquals(expected, p.predictRingSlots)
        assertEquals(expected.map { it.min }, expected.map { it.min }.sorted())
        assertEquals(PredictRings.WALK, NavSettings().selectTravelMode(TravelMode.WALK).activePreset.predictRingSlots)
        // 前の並び（20261216-D11 まで。前の保存の読み替えに使う）
        assertEquals(listOf(30, 60, 120, 240, 480, 5, 10, 15, 90, 180), PredictRings.OLD_ORDER_CAR.map { it.min })
        assertEquals(listOf(5, 10), PredictRings.OLD_ORDER_CAR.filter { it.on }.map { it.min })
        assertEquals(listOf(5, 10, 15), PredictRings.OLD_ORDER_WALK.filter { it.on }.map { it.min })
        assertEquals(listOf(5, 10, 20), PredictRings.OLD_ORDER_AIR.filter { it.on }.map { it.min })
        // 選べる分: 1〜600 分の中で小さい順・重なりなし、短い所が細かい（1〜10 は 1 分刻み）。初期値は全部選べる値
        val c = PredictRings.MIN_CHOICES
        assertEquals(1, c.first())
        assertEquals(600, c.last())
        assertEquals(c.sorted().distinct(), c)
        assertEquals((1..10).toList(), c.take(10))
        assertTrue((PredictRings.CAR + PredictRings.WALK).all { it.min in c })
        assertEquals(10, PredictRings.SLOTS)
    }

    @Test
    fun ringsFromSpeedAndTime() {
        // 半径 = 速さ × 分 × 60。ON の枠だけ、同じ分は 1 本、小さい順
        val slots = listOf(PredictRing(true, 30), PredictRing(true, 10), PredictRing(false, 60), PredictRing(true, 10), PredictRing(true, 5))
        assertEquals(listOf(5, 10, 30), PredictRings.minutesToDraw(slots))
        val r = PredictRings.rings(true, slots, 2.0)!!
        assertEquals(listOf(PredictRingM(5, 600.0), PredictRingM(10, 1200.0), PredictRingM(30, 3600.0)), r.rings)
        // 全体が OFF・速さがない・ETA が出ない速さ（0.5 m/s 未満）: 出さない。ON の枠がないときは環が空（20261209-D03）
        assertNull(PredictRings.rings(false, slots, 2.0))
        assertNull(PredictRings.rings(true, slots, null))
        assertNull(PredictRings.rings(true, slots, 0.49))
        assertNotNull(PredictRings.rings(true, slots, 0.5))
        assertEquals(emptyList<PredictRingM>(), PredictRings.rings(true, slots.map { it.copy(on = false) }, 2.0)!!.rings)
        // 20261209-D02: 進み具合の係数を半径に掛ける。出す / 出さないは掛ける前の速さで見る（0.5 m/s × 0.3 でも出す）
        assertEquals(listOf(360.0, 720.0, 2160.0), PredictRings.rings(true, slots, 2.0, 0.6)!!.rings.map { it.radiusM })
        assertNotNull(PredictRings.rings(true, slots, 0.5, 0.3))
        assertNull(PredictRings.rings(true, slots, 0.49, 1.0))
        // − / ＋ は選べる値を 1 つずつ。端で止まる。選べない値からは一番近い値から
        assertEquals(15, PredictRings.stepMin(10, 1))
        assertEquals(9, PredictRings.stepMin(10, -1))
        assertEquals(1, PredictRings.stepMin(1, -1))
        assertEquals(600, PredictRings.stepMin(600, 1))
        assertEquals(15, PredictRings.stepMin(11, 1))
    }

    @Test
    fun engineUsesTheEtaSpeed() {
        // 東へ 1.5 m/s: ETA と同じ平均の速さ（歩行 60 秒。足りなければ 10 秒以上ある分）で、5・10 分の環（20261217-D01 から。前は 15 分も）。WP がなくても出す
        val e = engine()
        // 10 秒未満は ETA の速さがないので出さない
        assertNull(goEast(e, 5).predictRings)
        val st = goEast(engine(), 30)
        val pr = st.predictRings!!
        assertEquals(1.5, pr.speedMps, 0.01)
        assertEquals(listOf(5, 10), pr.rings.map { it.minutes })
        // 半径 = 速さ × 時間 × 進み具合の係数（歩行 0.8。20261209-D02）
        assertEquals(1.5 * 300 * 0.8, pr.rings[0].radiusM, 3.0)
        assertEquals(1.5 * 300, goEast(NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(predictRings = true, etaFactor = 1.0) }, zone, SourceKind.REPLAY), 30)
            .predictRings!!.rings[0].radiusM, 3.0)
        // 全体が OFF なら出さない
        assertNull(goEast(engine(on = false), 30).predictRings)
        // 自動車: 5・10 分（20261216-D11 から。前は 30・60・120 分）
        assertEquals(listOf(5, 10), goEast(engine(TravelMode.CAR), 30, 15.0).predictRings!!.rings.map { it.minutes })
        // PAN 中も出す
        val e2 = engine()
        goEast(e2, 30)
        assertNotNull(e2.panTo(TestGeo.lat(500.0), TestGeo.lon(0.0)).predictRings)
        // NO FIX では出さない
        assertNull(e2.onTick(t0 + 45_000L).predictRings)
    }

    @Test
    fun drawnAroundTheOwnship() {
        val f = fixSec(0.0, 0.0, 0.0, 1.5, 90.0)
        for (mode in DisplayMode.entries) {
            val rings = PredictRingsState(1.5, listOf(PredictRingM(5, 450.0), PredictRingM(10, 900.0), PredictRingM(600, 1e7)))
            val st = NavState(fix = f, noFix = false, settings = NavSettings(displayMode = mode), rangeM = 1000.0, predictRings = rings)
            val sc = HudSceneBuilder.build(st, rect)
            val own = sc.ownShip!!.at
            // 画面を全部囲む環（600 分）は描かない
            assertEquals(listOf(5, 10), sc.predictRings.map { it.minutes }.sorted())
            for (r in sc.predictRings) {
                assertEquals(own, r.center)
                // 文字は画面の中、環のいちばん上の点の右上
                val at = r.labelAt!!
                assertTrue(rect.contains(at))
                assertTrue("$at", at.x > own.x && at.y < own.y - r.radiusPx)
            }
            // 半径は距離環と同じ縮尺: ARC は縮尺（1000 m）が画面の幅の半分
            if (mode == DisplayMode.ARC) assertEquals(450 * 0.36f, sc.predictRings.single { it.minutes == 5 }.radiusPx, 0.01f)
        }
    }

    @Test
    fun panAndOffScreen() {
        // PAN 中も自機を中心に描く。自機が遠くて環が画面と交わらないなら描かない
        val e = engine()
        goEast(e, 30)
        val near = e.panTo(TestGeo.lat(300.0), TestGeo.lon(45.0))
        val sc = HudSceneBuilder.build(near, rect)
        assertTrue(sc.predictRings.isNotEmpty())
        assertTrue(sc.predictRings.all { it.center == sc.ownShip!!.at })
        val far = e.panTo(TestGeo.lat(50_000.0), TestGeo.lon(45.0))
        val sc2 = HudSceneBuilder.build(far, rect)
        // 縮尺は同じ（ずっと遠い所を見ている）: 自機からの環はどれも画面に届かない
        assertNotNull(far.predictRings)
        assertTrue(sc2.predictRings.isEmpty())
    }

    @Test
    fun displayOnly() {
        // 予測の距離環のオン / オフ・枠を変えても、HDG・GS・ETA・縮尺・到達の判定は同じ
        fun run(f: (PresetValues) -> PresetValues): List<String> {
            val e = NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editPreset(f), zone, SourceKind.REPLAY)
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(60.0))))
            return (0..40).map { i ->
                val fx = fixSec(i.toDouble(), 1.5 * i, 0.3 * sin(i.toDouble()), 1.5, 90.0 + 5 * sin(i * 0.7))
                val st = e.onFix(fx, fx.timeMs)
                "${st.heading.deg} ${st.groundSpeedMps} ${st.etaMs} ${st.rangeM} ${st.rangeAuto} ${st.nextWpIndex} ${st.waypoints.map { it.reached }}"
            }
        }
        val off = run { it }
        assertEquals(off, run { it.copy(predictRings = true) })
        assertEquals(off, run { it.copy(predictRings = true, predictRingSlots = List(10) { k -> PredictRing(true, 1 + k) }) })
        assertEquals(off, run { it.copy(predictRings = true, predictKeepRing = false, wpRing = WpRingMode.OWN) })
    }

    @Test
    fun settingsSaving() {
        // 初期値のままなら保存しない（並びの印 predictRingOrder のほか）
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { "predictRing" in it && it != SettingsCodec.KEY_RING_ORDER })
        // 変えた所: 全体 1・4 本目の ON と分で 3（全体は 20261216-D11 から初期値 ON なので OFF にする。4 本目は初期値 5 分・ON）
        val c = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { p ->
            p.copy(predictRings = false, predictRingSlots = p.predictRingSlots.mapIndexed { k, r -> if (k == 3) PredictRing(false, 40) else r })
        }
        assertEquals(3, c.changedCount(TravelMode.WALK))
        val enc = SettingsCodec.encode(c)
        assertEquals("false", enc["walk.predictRings"])
        assertEquals("false", enc["walk.predictRing4On"])
        assertEquals("40", enc["walk.predictRing4Min"])
        assertNull(enc["walk.predictRing1Min"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 範囲の外・選べない値は、そのプリセットの初期値（2 本目は 2 分、4 本目は 5 分）
        for (bad in listOf("0", "11", "601", "35", "abc", "-5")) {
            val d = SettingsCodec.decode(enc + mapOf("walk.predictRing2Min" to bad, "walk.predictRing4Min" to bad)).walkPreset
            assertEquals(bad, 2, d.predictRingSlots[1].min)
            assertEquals(bad, 5, d.predictRingSlots[3].min)
            assertFalse(d.predictRingSlots[3].on)
        }
        // 自動車の範囲の外は自動車の初期値（新しい並びの保存。1 本目は 1 分）
        val car = SettingsCodec.decode(mapOf(SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT, SettingsCodec.KEY_RING_ORDER to SettingsCodec.RING_ORDER, "car.predictRing1Min" to "1000")).carPreset
        assertEquals(1, car.predictRingSlots[0].min)
        // カスタムは元の初期値と比べる・読む（歩行から作ったカスタムの 5・10・15 分は変えた所でない）
        val cu = NavSettings().resetCustom(TravelMode.CUSTOM2, TravelMode.WALK)
        assertEquals(PredictRings.WALK, cu.presetOf(TravelMode.CUSTOM2).predictRingSlots)
        assertEquals(0, cu.changedCount(TravelMode.CUSTOM2))
        val cuBad = SettingsCodec.decode(SettingsCodec.encode(cu) + mapOf("custom2.predictRing3Min" to "7000"))
        assertEquals(3, cuBad.presetOf(TravelMode.CUSTOM2).predictRingSlots[2].min)
        // 名前は設定の名前（保存のときの片付けで消さない）
        assertTrue(SettingsCodec.isSettingsKey("walk.predictRing4Min"))
        assertFalse(SettingsCodec.isObsoleteKey("walk.predictRing4Min"))
    }
}
