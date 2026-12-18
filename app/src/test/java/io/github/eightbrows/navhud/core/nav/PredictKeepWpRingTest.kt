package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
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

    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)

    private fun engine(mode: TravelMode = TravelMode.CAR, display: DisplayMode = DisplayMode.ARC, f: (PresetValues) -> PresetValues = { it }): NavEngine =
        // 20261216-D10 までの初期値（自動車 30・60・120 分・1 本残す環 ON）で確かめる（D11 に実機の設定を初期値にした）
        NavEngine(TestSettings.BEFORE_D11.copy(displayMode = display).selectTravelMode(mode).editPreset { f(it.copy(predictRings = true)) }, zone, SourceKind.REPLAY)

    /** 東へ v [m/s] で n 秒 */
    private fun goEast(e: NavEngine, n: Int, v: Double): NavState {
        var st: NavState? = null
        for (i in 0..n) {
            val fx = fixSec(i.toDouble(), v * i, 0.0, v, 90.0)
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
        HudSceneBuilder.build(NavState(fix = fixSec(0.0, 0.0, 0.0, 10.0, 0.0), noFix = false, settings = st, rangeM = 1000.0), r).ownShip!!.at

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
        val f = fixSec(0.0, 0.0, 0.0, 10.0, 90.0)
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
        fun run(f: (PresetValues) -> PresetValues): NavState {
            val e = engine { f(it.copy(autoRange = false, initialRangeKm = 5.0)) }
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(3000.0))))
            return goEast(e, 30, 15.0)
        }
        // 20261211-D02: 次の WP の環は WP の環（WpRingTest）に移した。予測の距離環の中に WP の色の環はない（自機中心にしても）
        val st = run { it.copy(predictRings = true, wpRing = WpRingMode.OWN) }
        assertTrue(HudSceneBuilder.build(st, rect).predictRings.none { it.kind != PredictRingKind.SET && it.kind != PredictRingKind.KEEP })
        // 次の WP の文字のいちばん上の行の分（WP の ETA の残り時間。四捨五入）は、環の設定によらず出る
        // 残り 2550 m ÷（15 × 0.6）= 283 秒 → 5 分
        assertEquals(5, ((st.etaMs!! - st.nowMs!!) / 60_000.0).roundToInt())
        for (s in listOf(st, run { it })) {
            val sc = HudSceneBuilder.build(s, rect)
            assertEquals("5 min", (sc.wpMarks.firstOrNull { it.next }?.lines ?: sc.arrows.single().lines).first())
        }
    }

    @Test
    fun overlappingLabelsDropTheShorterTime() {
        // 近い半径の環（10 分と 15 分が 30 px ほど）: 短い 10 分の文字を省く（環は描く）
        val f = fixSec(0.0, 0.0, 0.0, 1.0, 90.0)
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
        // 前の並び（20261216-D11 まで）の保存: 保存してある枠と、前の並びの初期値で 10 本を組み立て、ON の分を新しい初期値の 10 本に移す（20261218-D01）
        val old = mapOf(
            SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT,
            "car.predictRings" to "true", "car.predictRing4On" to "true", "car.predictRing5Min" to "600",
        )
        val car = SettingsCodec.decode(old).carPreset
        assertEquals(10, car.predictRingSlots.size)
        // 前の並び: 30・60・120・240（ON）・600・5（ON）・10（ON）・15・90・180 分 → 新しい 10 本にない 240 分は、いちばん大きい OFF の 60 分と入れ替わる
        assertEquals(
            listOf(1 to false, 2 to false, 3 to false, 5 to true, 10 to true, 15 to false, 20 to false, 30 to false, 40 to false, 240 to true),
            car.predictRingSlots.map { it.min to it.on },
        )
        // 自動車の初期値: 1 本残す環 ON（20261217-D01 に戻した）・WP の環 中点中心
        assertTrue(car.predictKeepRing)
        assertEquals(WpRingMode.MID, car.wpRing)
        // 1 本残す（初期値 ON）・WP の環（初期値 中点中心）・6〜10 本目を変えると保存する。変えた所は 1 つずつ
        val c = NavSettings().editPreset { p ->
            p.copy(predictKeepRing = false, wpRing = WpRingMode.OWN, predictRingSlots = p.predictRingSlots.mapIndexed { i, r -> if (i == 9) PredictRing(true, 60) else r })
        }
        assertEquals(3, c.changedCount(TravelMode.CAR))
        val enc = SettingsCodec.encode(c)
        assertEquals("false", enc["car.predictKeepRing"])
        assertEquals("OWN", enc["car.wpRing"])
        assertEquals("true", enc["car.predictRing10On"])
        assertNull(enc["car.predictRing10Min"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 初期値のままなら書かない（並びの印 predictRingOrder のほか）
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { "predict" in it && it != SettingsCodec.KEY_RING_ORDER })
    }
}
