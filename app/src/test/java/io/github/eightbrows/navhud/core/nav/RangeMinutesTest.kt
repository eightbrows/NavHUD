package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changesFrom
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.PredictRingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 20261210-D01: 予測の距離環の「距離環に分」（値・四捨五入・<1 min・999 min・ARC は上だけ・North Up は上下・端にかかる文字・出さないとき）、
 * 文字の大きさ（範囲・刻み・初期値・効く所・省き方）、形の切り替え（時間の環を描かない・1 本残す環と次の WP の環は描く）。
 * 20261210-D02: 分の文字の上の端は数値の欄の下端、距離環に分の 1 本残す環は時間の環がないものとして決める、設定画面で 1〜10 本目を薄く出す
 */
class RangeMinutesTest {

    private val t0 = 1_800_000_000_000L
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val f = Fix(timeMs = t0, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)

    private fun settings(
        display: DisplayMode = DisplayMode.ARC,
        style: PredictRingStyle = PredictRingStyle.ON_RANGE,
        textPct: Int = 100,
    ) = NavSettings(displayMode = display).editPreset { it.copy(predictRings = true, predictRingStyle = style, predictTextPct = textPct) }

    private fun scene(
        s: NavSettings,
        rings: PredictRingsState? = PredictRingsState(10.0, emptyList()),
        rangeM: Double = 1000.0,
        numberBands: List<ClosedFloatingPointRange<Float>> = emptyList(),
        reserved: HudInsets = HudInsets(),
        noFix: Boolean = false,
        pan: PanView? = null,
    ): HudScene = HudSceneBuilder.build(
        NavState(fix = f, noFix = noFix, settings = s, rangeM = rangeM, predictRings = rings, pan = pan),
        rect, HudMetrics(), reserved, numberBands,
    )

    @Test
    fun minutesValueRoundingAndLimits() {
        // 分 = 距離 ÷（速さ × 係数）。1000 m ÷（10 m/s × 0.6）= 166.7 秒 = 2.78 分 → 3 分
        assertEquals(3, RangeMinutes.of(1000.0, 10.0, 0.6))
        // 四捨五入（ちょうど半分は上げる）: 150 m ÷ 1 m/s = 2.5 分 → 3 分、2.49 分 → 2 分
        assertEquals(3, RangeMinutes.of(150.0, 1.0, 1.0))
        assertEquals(2, RangeMinutes.of(149.4, 1.0, 1.0))
        // 1 分未満は「<1 min」（59.9 秒）、ちょうど 1 分は 1
        assertEquals(RangeMinutes.UNDER_ONE, RangeMinutes.of(59.9, 1.0, 1.0))
        assertEquals("<1 min", RangeMinutes.label(RangeMinutes.of(59.9, 1.0, 1.0)!!))
        assertEquals(1, RangeMinutes.of(60.0, 1.0, 1.0))
        // 上限 999（それより長くても 999）
        assertEquals(999, RangeMinutes.of(999.0 * 60, 1.0, 1.0))
        assertEquals(999, RangeMinutes.of(10_000_000.0, 1.0, 1.0))
        assertEquals("999 min", RangeMinutes.label(999))
        assertEquals("2 min", RangeMinutes.label(2))
        // 速さがない（ETA の速さが 0.5 m/s 未満。係数を掛ける前で見る）: 出さない
        assertNull(RangeMinutes.of(1000.0, null, 0.6))
        assertNull(RangeMinutes.of(1000.0, 0.49, 1.0))
        assertNotNull(RangeMinutes.of(1000.0, 0.5, 0.6))
    }

    @Test
    fun arcWritesAboveOnlyRightOfR1() {
        val sc = scene(settings())
        val own = sc.ownShip!!.at
        val d = sc.rangeMinutes
        assertTrue(d.isNotEmpty())
        // 縦の線は R1（縮尺の 1/2 = 500 m）の右の点を通る
        val pxPerM = (rect.width / 2) / 1000.0
        val x = own.x + 500 * pxPerM
        for (m in d) {
            assertEquals(x, m.point.x.toDouble(), 0.5)
            // 文字は交わりの点のすぐ右（文字の中心は点より右・同じ高さ）
            assertTrue(m.at.x > m.point.x)
            assertEquals(m.point.y, m.at.y, 0.01f)
            // 交わりは距離環の上（自機から環の半径）
            val r = 500 * m.ring * pxPerM
            assertEquals(r, sqrt(((m.point.x - own.x) * (m.point.x - own.x) + (m.point.y - own.y) * (m.point.y - own.y)).toDouble()), 0.5)
            // ARC は上の交わりだけ（R1 は右の点）
            if (m.ring == 1) assertEquals(own.y, m.point.y, 0.01f) else assertTrue(m.point.y < own.y)
            // 分は 環の距離 ÷（10 × 0.6）
            assertEquals(RangeMinutes.label(RangeMinutes.of(500.0 * m.ring, 10.0, 0.6)!!), m.text)
        }
        // 1 本の環に 1 つ
        assertEquals(d.size, d.map { it.ring }.toSet().size)
        assertEquals("1 min", d.single { it.ring == 1 }.text)
        assertEquals("3 min", d.single { it.ring == 2 }.text)
    }

    @Test
    fun northUpWritesAboveAndBelow() {
        val sc = scene(settings(display = DisplayMode.NORTH_UP))
        val own = sc.ownShip!!.at
        val byRing = sc.rangeMinutes.groupBy { it.ring }
        // R1 は右の点 1 つ（その上下に同じ分が並ぶ）
        assertEquals(1, byRing[1]!!.size)
        assertEquals(own.y, byRing[1]!!.single().point.y, 0.01f)
        // R2 は上下の両方、同じ分、R1 の右の点を真ん中にして同じ高さだけ離れる
        val r2 = byRing[2]!!
        assertEquals(2, r2.size)
        assertEquals(r2[0].text, r2[1].text)
        val (up, down) = r2.sortedBy { it.point.y }
        assertEquals(own.y - up.point.y, down.point.y - own.y, 0.01f)
        assertTrue(up.point.y < own.y && down.point.y > own.y)
    }

    @Test
    fun labelsAtTheEdgesAreSkipped() {
        // ARC は上へ環が続く: 数値の欄（400〜520 px）の下端より上にかかる文字は書かない（20261210-D02 から。前は数値の欄の上端）
        val all = scene(settings())
        val cut = scene(settings(), numberBands = listOf(400f..520f))
        assertTrue(cut.rangeMinutes.size < all.rangeMinutes.size)
        // 文字の上の端が 520 px より下（文字の中心はそれより下）
        assertTrue(cut.rangeMinutes.all { it.at.y > 520f })
        assertTrue(all.rangeMinutes.any { it.at.y < 520f })
        // North Up の下: WP ボタン列など（下の 400 px）にかかる文字は書かない
        val nAll = scene(settings(display = DisplayMode.NORTH_UP))
        val nCut = scene(settings(display = DisplayMode.NORTH_UP), reserved = HudInsets(bottom = 400f))
        assertTrue(nCut.rangeMinutes.size < nAll.rangeMinutes.size)
        assertTrue(nCut.rangeMinutes.all { it.at.y < rect.bottom - 400f })
        // 画面の右からはみ出す文字も書かない: PAN で自機を右へ寄せ、縦の線を画面の右の縁の近く（x = 677 px）にすると書かない
        for (m in nAll.rangeMinutes) assertTrue(m.at.x <= rect.right)
        var found = false
        for (west in 100..1500 step 5) {
            val sc = scene(settings(), pan = PanView(TestGeo.lat(0.0), TestGeo.lon(-west.toDouble()), 0.0))
            val own = sc.ownShip!!.at
            val r1 = sc.arcs.filter { abs(it.center.x - own.x) < 0.5f && abs(it.center.y - own.y) < 0.5f }.minOf { it.radius }
            val x = own.x + r1
            if (x > rect.right - 20f && x < rect.right) {
                assertTrue(sc.rangeMinutes.isEmpty())
                found = true
            }
        }
        assertTrue(found)
    }

    @Test
    fun notDrawnWhenNoSpeedNoFixOrTimeStyle() {
        // 予測の距離環の状態がない（全体 OFF・速さがない・NO FIX）: 書かない
        assertTrue(scene(settings(), rings = null).rangeMinutes.isEmpty())
        assertTrue(scene(settings(), noFix = true, rings = null).rangeMinutes.isEmpty())
        // ETA の速さが 0.5 m/s 未満（状態はあっても）: 書かない
        assertTrue(scene(settings(), rings = PredictRingsState(0.4, emptyList())).rangeMinutes.isEmpty())
        // 形が「時間の環」: 書かない（前と同じ）
        assertTrue(scene(settings(style = PredictRingStyle.TIME)).rangeMinutes.isEmpty())
        // エンジンでも: NO FIX・止まっている（速さがない）ときは状態が null
        assertNull(PredictRings.rings(true, PredictRings.CAR, 0.3, 0.6))
    }

    @Test
    fun panUsesOwnShipLikeTimeRings() {
        // PAN 中も自機を中心に（時間の環と同じ）
        val pan = PanView(TestGeo.lat(300.0), TestGeo.lon(200.0), 0.0)
        val sc = scene(settings(), pan = pan)
        val own = sc.ownShip!!.at
        assertTrue(sc.rangeMinutes.isNotEmpty())
        val pxPerM = (rect.width / 2) / 1000.0
        assertTrue(sc.rangeMinutes.all { abs(it.point.x - (own.x + 500 * pxPerM)) < 0.5 })
    }

    @Test
    fun styleSwitchKeepsKeepAndWpRings() {
        // 時間の環（設定した環）は描かない。1 本残す環はどちらの形でも描く（次の WP の環は 20261211-D02 から WP の環。WpRingTest）
        val rings = listOf(PredictRingM(30, 18_000.0), PredictRingM(60, 36_000.0))
        val st = PredictRingsState(10.0, rings, keep = PredictRingM(1, 600.0))
        val time = scene(settings(style = PredictRingStyle.TIME), rings = st).predictRings.map { it.kind }.toSet()
        val onRange = scene(settings(), rings = st).predictRings.map { it.kind }.toSet()
        assertEquals(setOf(PredictRingKind.KEEP), time)
        assertEquals(setOf(PredictRingKind.KEEP), onRange)
        // 設定した環が画面にあるとき: 時間の環は SET を描き（1 本残す環は出ない）、距離環に分は SET を描かない。
        // 距離環に分の 1 本残す環は、20261210-D02 から時間の環がないものとして決める（出る。前は出なかった）
        val near = PredictRingsState(10.0, listOf(PredictRingM(5, 900.0)), keep = PredictRingM(1, 600.0))
        assertEquals(setOf(PredictRingKind.SET), scene(settings(style = PredictRingStyle.TIME), rings = near).predictRings.map { it.kind }.toSet())
        assertEquals(setOf(PredictRingKind.KEEP), scene(settings(), rings = near).predictRings.map { it.kind }.toSet())
    }

    @Test
    fun topEdgeIsTheNumberPanelBottom() {
        // 20261210-D02: 分の文字を書く上の端は、数値の欄（TIME〜AGL）の下端。ARC・North Up とも、数値の欄に重なる文字は書かない
        for (display in listOf(DisplayMode.ARC, DisplayMode.NORTH_UP)) {
            val all = scene(settings(display = display))
            val band = 150f..450f
            val cut = scene(settings(display = display), numberBands = listOf(band))
            // 数値の欄の下端より上（数値の欄の中・上部バーの高さ）に中心がある文字は、欄がないときにはある
            assertTrue(display.name, all.rangeMinutes.any { it.at.y < band.endInclusive && it.at.y > band.start })
            // 欄があるときは 1 つもない（文字の中心は下端より下）
            assertTrue(display.name, cut.rangeMinutes.isNotEmpty())
            assertTrue(display.name, cut.rangeMinutes.all { it.at.y > band.endInclusive })
            // 文字は動かさない（交わりの点と同じ高さ）
            for (d in cut.rangeMinutes) assertEquals(d.point.y, d.at.y, 0.01f)
        }
        // 数値の欄が 2 つあれば、いちばん下の欄の下端
        val two = scene(settings(display = DisplayMode.NORTH_UP), numberBands = listOf(50f..120f, 150f..450f))
        assertTrue(two.rangeMinutes.all { it.at.y > 450f })
    }

    @Test
    fun keepLabelIsBelowTheNumberPanel() {
        // 20261210-D03: 1 本残す環の文字（「≈20 min」）は、数値の欄の下端より下で環に沿って置く（距離環に分・時間の環のどちらも）
        val keep = PredictRingsState(10.0, emptyList(), keep = PredictRingM(1, 600.0))
        for (style in PredictRingStyle.values()) for (display in DisplayMode.values()) {
            val free = scene(settings(display = display, style = style), rings = keep)
            val own = free.ownShip!!.at
            val r = free.predictRings.single { it.kind == PredictRingKind.KEEP }.radiusPx
            // 環のいちばん上の点を数値の欄に入れる
            val bandBottom = own.y - r + 60f
            val sc = scene(settings(display = display, style = style), rings = keep, numberBands = listOf(50f..bandBottom))
            val ring = sc.predictRings.single { it.kind == PredictRingKind.KEEP }
            val at = assertNotNull(ring.labelAt).let { ring.labelAt!! }
            val hh = HudSceneBuilder.lineHeight(HudSceneBuilder.predictSp(sc.let { settings(display = display, style = style) }), HudMetrics()) / 2
            assertTrue("$style $display ${at.y}", at.y - hh >= bandBottom - 0.01f)
            // 文字の下の角は環の上（環に沿って回した点の近く）
            val d = sqrt(((at.x - own.x) * (at.x - own.x) + (at.y - own.y) * (at.y - own.y)).toDouble())
            assertTrue(d > r * 0.8)
            // 置けない（数値の欄が画面のほとんど）なら文字を省く（環は描く）
            val full = scene(settings(display = display, style = style), rings = keep, numberBands = listOf(0f..1279f))
            assertNull(full.predictRings.single { it.kind == PredictRingKind.KEEP }.labelAt)
        }
        // 設定した環（時間の環の文字）は前と同じ（数値の欄にかかっても置く。20261210-D02 と同じ）
        val set = PredictRingsState(10.0, listOf(PredictRingM(1, 600.0)))
        val a = scene(settings(style = PredictRingStyle.TIME), rings = set).predictRings.single().labelAt
        val b = scene(settings(style = PredictRingStyle.TIME), rings = set, numberBands = listOf(0f..1279f)).predictRings.single().labelAt
        assertEquals(a, b)
    }

    @Test
    fun keepRingAlwaysWithMinutesOnRange() {
        // 20261210-D02: 距離環に分のときは、時間の環（1〜10 本目）がないものとして 1 本残す環を決める: 設定した環が画面にあっても出る
        val onScreenSet = PredictRingsState(10.0, listOf(PredictRingM(1, 300.0), PredictRingM(2, 600.0)), keep = PredictRingM(1, 600.0))
        assertEquals(listOf(PredictRingKind.KEEP), scene(settings(), rings = onScreenSet).predictRings.map { it.kind })
        // 時間の環のときは今のまま（設定した環が画面にあれば 1 本残す環は出ない）
        assertEquals(setOf(PredictRingKind.SET), scene(settings(style = PredictRingStyle.TIME), rings = onScreenSet).predictRings.map { it.kind }.toSet())
        // ON の枠が 1 本もなくても出る（前と同じ）。文字は「≈1 min」の位置に置く
        val keepOnly = PredictRingsState(10.0, emptyList(), keep = PredictRingM(1, 600.0))
        assertNotNull(scene(settings(), rings = keepOnly).predictRings.single { it.kind == PredictRingKind.KEEP }.labelAt)
        // 1 本残す環が画面の外（画面を全部囲む）なら描かない
        val far = PredictRingsState(10.0, emptyList(), keep = PredictRingM(600, 2_000_000.0))
        assertTrue(scene(settings(), rings = far).predictRings.isEmpty())
        // エンジン: 距離環に分で、設定した環（歩行 5・10・15 分）があっても、1 本残す環の時間を選ぶ（画面の端の手前 = 縮尺に収まる値）
        val e = NavEngine(
            NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(predictRings = true, predictRingStyle = PredictRingStyle.ON_RANGE) },
            java.time.ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY,
        )
        var st: NavState? = null
        for (i in 0..60) {
            val fx = Fix(timeMs = t0 + i * 1000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(1.5 * i), speedMps = 1.5f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f)
            st = e.onFix(fx, fx.timeMs)
        }
        val k = st!!.predictRings!!.keep!!
        assertTrue(k.radiusM <= st.rangeM)
        val sc = HudSceneBuilder.build(st, rect, HudMetrics())
        assertTrue(sc.predictRings.any { it.kind == PredictRingKind.KEEP })
        assertTrue(sc.predictRings.none { it.kind == PredictRingKind.SET })
        // 「画面に 1 本残す」が OFF なら出ない（前と同じ）
        val off = HudSceneBuilder.build(st.copy(predictRings = st.predictRings.copy(keep = null)), rect, HudMetrics())
        assertTrue(off.predictRings.none { it.kind == PredictRingKind.KEEP })
    }

    @Test
    fun ringSlotsAreDimmedWithMinutesOnRange() {
        // 設定画面: 距離環に分のときは 1〜10 本目を薄く出す（押せる）。形・文字の大きさ・1 本残す・次の WP の環は全体の ON / OFF だけで決める
        val slot = io.github.eightbrows.navhud.core.settings.SettingKey.PREDICT_RING_3
        val style = io.github.eightbrows.navhud.core.settings.SettingKey.PREDICT_RING_STYLE
        val keep = io.github.eightbrows.navhud.core.settings.SettingKey.PREDICT_KEEP_RING
        val dim = io.github.eightbrows.navhud.core.settings.SettingsOutline::predictRingsDimmed
        assertTrue(!dim(slot, true, false))
        assertTrue(dim(slot, true, true))
        assertTrue(dim(slot, false, false))
        assertTrue(!dim(style, true, true))
        assertTrue(dim(style, false, true))
        assertTrue(!dim(keep, true, true))
        assertTrue(dim(keep, false, false))
    }

    @Test
    fun textSizeChoicesDefaultAndSaving() {
        assertEquals(listOf(80, 90, 100, 110, 120, 130, 140, 150), NavSettings.PREDICT_TEXT_CHOICES_PCT)
        // どのプリセットも 120%（自動車は 20261216-D11、歩行・航空機は 20261217-D01 から。前は 100%）
        assertEquals(120, PresetValues.CAR.predictTextPct)
        assertEquals(120, PresetValues.WALK.predictTextPct)
        assertEquals(120, PresetValues.AIR.predictTextPct)
        assertEquals(PredictRingStyle.TIME, PresetValues.CAR.predictRingStyle)
        assertEquals(PredictRingStyle.TIME, PresetValues.WALK.predictRingStyle)
        // 保存して読み戻す（初期値から変えた所だけを書く）
        val s = NavSettings().editPreset { it.copy(predictRingStyle = PredictRingStyle.ON_RANGE, predictTextPct = 130) }
        val enc = SettingsCodec.encode(s)
        assertEquals("ON_RANGE", enc["car.predictRingStyle"])
        assertEquals("130", enc["car.predictTextPct"])
        val back = SettingsCodec.decode(enc)
        assertEquals(PredictRingStyle.ON_RANGE, back.activePreset.predictRingStyle)
        assertEquals(130, back.activePreset.predictTextPct)
        // 初期値のままなら書かない（前の版の保存と同じ）
        val plain = SettingsCodec.encode(NavSettings())
        assertNull(plain["car.predictRingStyle"])
        assertNull(plain["car.predictTextPct"])
        // 選べない値・読めない値はそのプリセットの初期値
        val bad = SettingsCodec.decode(enc + mapOf("car.predictTextPct" to "125", "car.predictRingStyle" to "XYZ"))
        assertEquals(120, bad.activePreset.predictTextPct)
        assertEquals(PredictRingStyle.TIME, bad.activePreset.predictRingStyle)
        // プリセットの変えた所に数える
        assertEquals(listOf("predictRingStyle", "predictTextPct"), s.activePreset.changesFrom(PresetValues.CAR))
    }

    @Test
    fun textSizeAppliesToAllPredictLabels() {
        // 距離環の数字の大きさ（初期値 125%）× 予測の距離環の文字の大きさ
        val base = Tuning.RING_LABEL_SP * Tuning.RING_LABEL_SCALE_DEFAULT_PCT / 100f
        assertEquals(base, HudSceneBuilder.predictSp(settings()), 1e-4f)
        assertEquals(base * 0.8f, HudSceneBuilder.predictSp(settings(textPct = 80)), 1e-4f)
        assertEquals(base * 1.5f, HudSceneBuilder.predictSp(settings(textPct = 150)), 1e-4f)
        // 距離環に分: 大きいと文字の中心が点から遠い（文字の幅の半分）
        val small = scene(settings(textPct = 80)).rangeMinutes.single { it.ring == 1 }
        val large = scene(settings(textPct = 150)).rangeMinutes.single { it.ring == 1 }
        assertTrue(large.at.x - large.point.x > small.at.x - small.point.x)
        // 時間の環・1 本残す環の文字も（同じく、文字の中心が環の上の点から遠い）
        val keepOnly = PredictRingsState(10.0, emptyList(), keep = PredictRingM(1, 600.0))
        val k80 = scene(settings(style = PredictRingStyle.TIME, textPct = 80), rings = keepOnly).predictRings.single().labelAt!!
        val k150 = scene(settings(style = PredictRingStyle.TIME, textPct = 150), rings = keepOnly).predictRings.single().labelAt!!
        assertTrue(k150.x > k80.x)
        val setOnly = PredictRingsState(10.0, listOf(PredictRingM(10, 600.0)))
        val s80 = scene(settings(style = PredictRingStyle.TIME, textPct = 80), rings = setOnly).predictRings.single().labelAt!!
        val s150 = scene(settings(style = PredictRingStyle.TIME, textPct = 150), rings = setOnly).predictRings.single().labelAt!!
        assertTrue(s150.x > s80.x)
    }

    @Test
    fun droppingShorterLabelsWorksAtEverySize() {
        // 10 分と 30 分の環。間が狭いと 10 分の文字を省く。大きい文字ほど、省き始める間が広い
        fun dropped(gapM: Double, pct: Int): Boolean {
            val st = PredictRingsState(10.0, listOf(PredictRingM(10, 400.0), PredictRingM(30, 400.0 + gapM)))
            val by = scene(settings(style = PredictRingStyle.TIME, textPct = pct), rings = st).predictRings.associateBy { it.minutes }
            assertNotNull(by[30]!!.labelAt)
            return by[10]!!.labelAt == null
        }
        fun threshold(pct: Int): Double = (0..400 step 2).map { it.toDouble() }.first { !dropped(it, pct) }
        val t80 = threshold(80)
        val t100 = threshold(100)
        val t150 = threshold(150)
        assertTrue("80% $t80 < 100% $t100", t80 < t100)
        assertTrue("100% $t100 < 150% $t150", t100 < t150)
        // どの大きさでも、すぐ近い環（20 m）なら省く
        for (pct in NavSettings.PREDICT_TEXT_CHOICES_PCT) assertTrue(dropped(20.0, pct))
        // 距離環に分の文字どうしも、重なるときは短い時間（内側の環）を省く: 150% でも重ならない形で全部置く
        val big = scene(settings(textPct = 150)).rangeMinutes
        for (i in big.indices) for (j in i + 1 until big.size) {
            val a = big[i]
            val b = big[j]
            assertTrue(abs(a.at.y - b.at.y) > 1f || abs(a.at.x - b.at.x) > 1f)
        }
    }
}
