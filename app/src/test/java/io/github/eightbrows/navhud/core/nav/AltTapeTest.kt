package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.markText
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.presetItems
import io.github.eightbrows.navhud.core.settings.AglNegative
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.SettingsSectionId
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.AltMarkArrow
import io.github.eightbrows.navhud.core.view.AltMarkKind
import io.github.eightbrows.navhud.core.view.AltTapeBuilder
import io.github.eightbrows.navhud.core.view.AltTapeDraw
import io.github.eightbrows.navhud.core.view.AltTick
import io.github.eightbrows.navhud.core.view.AltTickKind
import io.github.eightbrows.navhud.core.view.AltTickPlan
import io.github.eightbrows.navhud.core.view.HudFormat
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 20261210-D03: 高度の表示（試験）。目盛りの自動（選び方・すぐ大きく・10 秒で小さく）と手動、矢印の長さ、V/S のバーの振れ幅と端で止める、
 * WP の標高（WP の値・標高のデータ・テープの外の印）、地表面（AGL から・データなし・マイナスで止める・テープの外の印）、海面（中・外）、
 * 地面に近づいたときの色（黄・赤）、出さないとき（全体 OFF・NO FIX・高度なし）、置き場所、設定の保存と初期値、見た目だけ
 */
class AltTapeTest {

    private val t0 = 1_800_000_000_000L
    private val zone = ZoneId.of("Asia/Tokyo")
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val m = HudMetrics()
    private val f = Fix(timeMs = t0, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f, mslAltM = 500.0)

    // 数値の欄・下の重ねた表示がないとき: 枠は上下 6 px あけて 1268 px、中央 640 px
    private val frameTop = Tuning.ALT_TAPE_END_GAP_DP
    private val frameBottom = 1280f - Tuning.ALT_TAPE_END_GAP_DP
    private val cy = (frameTop + frameBottom) / 2
    private val h = frameBottom - frameTop

    // 部品・目盛りは 20261216-D10 までの自動車の初期値（全部 ON・自動。D11 に初期値を実機の設定にした）
    private fun cfg(f: (AltTapeConfig) -> AltTapeConfig = { it }) = f(TestSettings.ALT_TAPE_CAR_BEFORE_D11.copy(on = true))
    private fun settings(c: AltTapeConfig = cfg()) = TestSettings.BEFORE_D11.editPreset { it.copy(altTape = c) }

    /** 高度 alt・V/S [m/s]・AGL・幅 span・WP の標高で描くもの */
    private fun draw(
        c: AltTapeConfig = cfg(),
        alt: Double? = 500.0,
        vsMps: Double? = 0.0,
        agl: Double? = null,
        span: Int = 100,
        wpElev: Double? = null,
        noFix: Boolean = false,
        reserved: HudInsets = HudInsets(),
        bands: List<ClosedFloatingPointRange<Float>> = emptyList(),
        aglNeg: AglNegative = AglNegative.ZERO,
    ): AltTapeDraw? {
        val ground = if (alt != null && agl != null) alt - agl else null
        val st = NavState(
            fix = f, noFix = noFix, settings = settings(c).copy(aglNegative = aglNeg), rangeM = 1000.0, altM = alt, aglM = agl,
            verticalSpeedMpm = vsMps?.let { it * 60 }, altTape = AltTapeState(span, ground, wpElev),
        )
        return HudSceneBuilder.build(st, rect, m, reserved, bands).altTape
    }

    @Test
    fun autoSpanChoice() {
        // 半分の幅 ≥ max(最小の幅 ÷ 2、|V/S| × 秒数) のいちばん小さい選べる幅
        assertEquals(50, AltTape.neededSpanM(50, 30, 0.0))
        assertEquals(50, AltTape.neededSpanM(50, 30, null))
        // 2 m/s × 30 秒 = 60 m → 半分 100 m の 200 m（100 m は半分 50 m で足りない）
        assertEquals(200, AltTape.neededSpanM(50, 30, 2.0))
        assertEquals(200, AltTape.neededSpanM(50, 30, -2.0))
        // ちょうど: 1 m/s × 50 秒 = 50 m → 100 m
        assertEquals(100, AltTape.neededSpanM(20, 50, 1.0))
        // 歩行: 最小 20 m・60 秒。0.3 m/s → 18 m → 50 m。0 なら 20 m
        assertEquals(20, AltTape.neededSpanM(20, 60, 0.0))
        assertEquals(50, AltTape.neededSpanM(20, 60, 0.3))
        // いちばん大きい幅でも足りなければ 5000 m
        assertEquals(5000, AltTape.neededSpanM(50, 120, 100.0))
        // 最小の幅がいちばん大きい値なら、V/S によらずその値
        assertEquals(5000, AltTape.neededSpanM(5000, 10, 3.0))
    }

    @Test
    fun autoSpanGrowsAtOnceAndShrinksAfterTenSeconds() {
        val s = AltTapeSpan()
        assertEquals(50, s.update(50, 0))
        // 大きくするのはすぐ
        assertEquals(200, s.update(200, 1000))
        // 小さくて足りる状態が 10 秒続くまでは 200 のまま
        assertEquals(200, s.update(50, 2000))
        assertEquals(200, s.update(100, 5000))
        assertEquals(200, s.update(50, 11_999))
        // 10 秒たったら、その間に要ったいちばん大きい幅（100）に
        assertEquals(100, s.update(50, 12_000))
        // 途中で大きい幅が要れば、待つのをやめる（もう一度 10 秒）
        assertEquals(100, s.update(50, 13_000))
        assertEquals(100, s.update(100, 15_000))
        assertEquals(100, s.update(50, 16_000))
        assertEquals(100, s.update(50, 25_999))
        assertEquals(50, s.update(50, 26_000))
        // reset のあとは、次の値をそのまま
        s.reset()
        assertNull(s.spanM)
        assertEquals(20, s.update(20, 30_000))
    }

    @Test
    fun engineUsesAutoOrManualSpan() {
        // 自動: 上りの V/S が大きくなると、すぐ幅が大きくなる。手動: いつも手動の幅
        fun run(c: AltTapeConfig): List<Int> {
            val e = NavEngine(settings(c), zone, SourceKind.REPLAY)
            val out = mutableListOf<Int>()
            for (i in 0..60) {
                // 30 秒までは平ら、そのあとは 5 m/s で上る
                val alt = 500.0 + if (i > 30) (i - 30) * 5.0 else 0.0
                val fx = f.copy(timeMs = t0 + i * 1000L, lon = TestGeo.lon(10.0 * i), mslAltM = alt)
                out += e.onFix(fx, fx.timeMs).altTape!!.spanM
            }
            return out
        }
        val auto = run(cfg())
        assertEquals(50, auto.first())
        assertTrue(auto.last() >= 200)
        // 一度大きくなったら、上りが続く間は小さくならない
        val firstBig = auto.indexOfFirst { it >= 200 }
        assertTrue(auto.drop(firstBig).all { it >= 200 })
        val manual = run(cfg { it.copy(auto = false, spanM = 1000) })
        assertTrue(manual.all { it == 1000 })
    }

    @Test
    fun scaleTicksAndLabelSteps() {
        // 刻みの元 = 幅 ÷ 3 以上の 1・2・5 の値（20261215-D01 から手動の 10 m も）
        val steps = AltTape.MANUAL_SPAN_CHOICES_M.associateWith { AltTapeBuilder.baseStepM(it) }
        assertEquals(mapOf(10 to 5, 20 to 10, 50 to 20, 100 to 50, 200 to 100, 500 to 200, 1000 to 500, 2000 to 1000, 5000 to 2000), steps)
        for (span in AltTape.MANUAL_SPAN_CHOICES_M) {
            for (alt in listOf(0.0, 3.0, 123.4, 777.0, 1999.0)) {
                val d = draw(alt = alt, span = span, c = cfg { it.copy(sea = false) })!!
                // 主な数字（中央の枠に隠れるものを除く）は 2 つ以上（20261215-D01。海面の印と同じ高さの数字は書かないので、海面は OFF）
                assertTrue("span $span alt $alt", d.ticks.count { it.major && it.label != null } >= 2)
                // 目盛りは高度の位置（上が高い）
                for (t in d.ticks) assertTrue(t.y >= d.frame.top && t.y <= d.frame.bottom)
            }
        }
        // 高度 500・幅 100: 刻み 50 では 450・550 がテープの端（数字を書けない）、500 が中央の枠で、数字が 1 つも見えないので、刻み 20。
        // 数字は目盛りの高さに書く（端の数字をテープの中へずらすのは 20261215-D01 でやめた）。
        // 海面の印（20261212-D01。テープの下の外なので下の端）と同じ高さのラベルは書かないので、ここでは海面を OFF にして見る
        val d = draw(c = cfg { it.copy(sea = false) })!!
        val majors = d.ticks.filter { it.major }.sortedBy { it.y }
        assertEquals(listOf("540", "520", null, "480", "460"), majors.map { it.label })
        for (t in majors) assertEquals(t.y, t.labelY, 0.01f)
        assertEquals(cy - 40 * h / 100, majors[0].y, 0.01f)
        // 高度 523: 480〜560（どれも書く）
        assertEquals(listOf("560", "540", "520", "500", "480"), draw(alt = 523.0)!!.ticks.filter { it.major }.sortedBy { it.y }.map { it.label })
        assertEquals("500", d.box!!.text)
        // 中央の枠は四捨五入した整数 m
        assertEquals("1235", draw(alt = 1234.5)!!.box!!.text)
        assertEquals("-3", draw(alt = -3.4)!!.box!!.text)
    }

    @Test
    fun arrowLength() {
        // 1 m/s × 10 秒 = 10 m 上 → 幅 100 m で 10 × 1268 / 100 px 上
        val up = draw(vsMps = 1.0)!!.arrow!!
        assertEquals(cy - 10 * h / 100, up.toY, 0.01f)
        assertTrue(up.fromY > up.toY)
        // 下りは下へ。矢印の秒数 20 秒なら 2 倍
        val down = draw(c = cfg { it.copy(arrowSec = 20) }, vsMps = -1.0)!!.arrow!!
        assertEquals(cy + 20 * h / 100, down.toY, 0.01f)
        // テープの端で止める
        assertEquals(frameTop, draw(vsMps = 30.0)!!.arrow!!.toY, 0.01f)
        assertEquals(frameBottom, draw(vsMps = -30.0)!!.arrow!!.toY, 0.01f)
        // 短すぎる（中央の枠の中に収まる）・V/S がない・矢印が OFF なら描かない
        assertNull(draw(vsMps = 0.0)!!.arrow)
        assertNull(draw(vsMps = null)!!.arrow)
        assertNull(draw(c = cfg { it.copy(arrow = false) }, vsMps = 1.0)!!.arrow)
        assertEquals(510.0, AltTape.arrowTipM(500.0, 1.0, 10)!!, 1e-9)
        assertNull(AltTape.arrowTipM(500.0, null, 10))
    }

    @Test
    fun vsBarFullScaleAndClamp() {
        assertEquals(0.5, AltTape.vsBarRatio(1.0, 2.0), 1e-9)
        assertEquals(1.0, AltTape.vsBarRatio(5.0, 2.0), 1e-9)
        assertEquals(-1.0, AltTape.vsBarRatio(-5.0, 2.0), 1e-9)
        // 自動車の振れ幅 2 m/s: 1 m/s でテープの半分の高さの半分
        val bar = draw(vsMps = 1.0)!!.vsBar!!
        assertTrue(bar.up)
        assertEquals(cy, bar.zeroY, 0.01f)
        assertEquals(cy - h / 4, bar.endY, 0.01f)
        // 端で止める（上り・下り）
        assertEquals(frameTop, draw(vsMps = 9.0)!!.vsBar!!.endY, 0.01f)
        val down = draw(vsMps = -9.0)!!.vsBar!!
        assertFalse(down.up)
        assertEquals(frameBottom, down.endY, 0.01f)
        // バーはテープの左
        val d = draw(vsMps = 1.0)!!
        assertTrue(d.vsBar!!.right < d.frame.left)
        // 歩行の振れ幅 0.5 m/s: 0.25 m/s で半分
        assertEquals(cy - h / 4, draw(c = cfg { it.copy(vsFullMps = 0.5) }, vsMps = 0.25)!!.vsBar!!.endY, 0.01f)
        // V/S がない・OFF は出さない
        assertNull(draw(vsMps = null)!!.vsBar)
        assertNull(draw(c = cfg { it.copy(vsBar = false) }, vsMps = 1.0)!!.vsBar)
    }

    @Test
    fun wpElevationMarkAndEdges() {
        // テープの中: 高度 500・幅 100 で WP 530 → 中央から 30 m 上
        assertEquals(cy - 30 * h / 100, draw(wpElev = 530.0)!!.wpMark!!, 0.01f)
        // テープより上・下: 20261212-D02 から「410 WP ▶」を上の端・下の端に止める（値は四捨五入。前は「▲ WP 410」「▼ WP 380」）
        val up = draw(alt = 300.0, wpElev = 410.4)!!
        assertNull(up.wpMark)
        val e = up.marks.single { it.kind == AltMarkKind.WP }
        assertEquals(410, e.value)
        assertEquals(frameTop, e.y, 0.01f)
        assertEquals(false, e.pushed)
        val down = draw(alt = 500.0, wpElev = 379.6)!!.marks.single { it.kind == AltMarkKind.WP }
        assertEquals(380, down.value)
        assertTrue(down.y > cy)
        // 標高がない・OFF は出さない
        assertNull(draw(wpElev = null)!!.wpMark)
        assertNull(draw(c = cfg { it.copy(wpMark = false) }, wpElev = 530.0)!!.wpMark)
    }

    @Test
    fun wpElevationFromWaypointOrTerrain() {
        // エンジン: WP の値があればそれ、なければ標高のデータ（最高標高のファイル）のその地点の値、どちらもなければ null
        fun wpElev(wp: Waypoint, terrain: TerrainLookupFn?): Double? {
            val e = NavEngine(settings(), zone, SourceKind.REPLAY)
            e.setTerrain(terrain?.let { t -> io.github.eightbrows.navhud.core.io.TerrainLookup { lat, lon -> t(lat, lon) } })
            e.setWaypoints(listOf(wp))
            return e.onFix(f, t0).altTape!!.wpElevM
        }
        val wp = Waypoint("A", TestGeo.lat(1000.0), TestGeo.lon(0.0))
        assertEquals(410.0, wpElev(wp.copy(eleM = 410.0), { _, _ -> 999 })!!, 1e-9)
        assertEquals(999.0, wpElev(wp, { _, _ -> 999 })!!, 1e-9)
        assertNull(wpElev(wp, { _, _ -> null }))
        assertNull(wpElev(wp, null))
    }

    @Test
    fun groundFromAglAndEdges() {
        // 足元の地面 = 高度 − AGL。高度 500・AGL 20 → 480（中央から 20 m 下）
        val g = draw(agl = 20.0)!!.ground!!
        assertEquals(cy + 20 * h / 100, g.lineY!!, 0.01f)
        assertEquals(g.lineY, g.fillTop, 0.01f)
        assertEquals(GroundInk.NORMAL, g.ink)
        // AGL がマイナス（地面の下）: 中央の高さで止める
        val neg = draw(agl = -15.0)!!.ground!!
        assertEquals(cy, neg.lineY!!, 0.01f)
        // テープより下: 塗らない（印は aglAndMslMarks）
        assertNull(draw(alt = 1250.0, agl = 930.0)!!.ground)
        // 地面がテープより上（とても低い所を飛ぶのではなく、データの最高標高が高度より上 = AGL マイナス）でも中央で止まる
        assertEquals(cy, draw(alt = 500.0, agl = -400.0)!!.ground!!.lineY!!, 0.01f)
        // 標高のデータがない（AGL がない）・OFF は出さない
        assertNull(draw(agl = null)!!.ground)
        assertTrue(draw(agl = null)!!.marks.none { it.kind == AltMarkKind.AGL })
        assertNull(draw(c = cfg { it.copy(ground = false) }, agl = 20.0)!!.ground)
    }

    @Test
    fun engineGroundIsAltitudeMinusAgl() {
        val e = NavEngine(settings(), zone, SourceKind.REPLAY)
        e.setTerrain(io.github.eightbrows.navhud.core.io.TerrainLookup { _, _ -> 320 })
        val st = e.onFix(f, t0)
        assertEquals(180.0, st.aglM!!, 1e-9)
        assertEquals(320.0, st.altTape!!.groundM!!, 1e-9)
        // 標高のデータがなければ null
        val e2 = NavEngine(settings(), zone, SourceKind.REPLAY)
        assertNull(e2.onFix(f, t0).altTape!!.groundM)
    }

    @Test
    fun seaInsideAndOutside() {
        // 高度 30・幅 100: 0 m は中央から 30 m 下に青の線、そこから下を塗る
        val s = draw(alt = 30.0)!!.sea!!
        assertEquals(cy + 30 * h / 100, s.lineY!!, 0.01f)
        assertEquals(frameBottom, frameBottom)
        // 高度がマイナス（海面より下）: 線はテープより上なら null、テープ全体を塗る
        val under = draw(alt = -80.0)!!.sea!!
        assertNull(under.lineY)
        assertEquals(frameTop, under.fillTop, 0.01f)
        // テープより下: 塗らず、下の端に「SEA ▶」の印だけ（20261212-D03。D01・D02 は「MSL 500」）
        val high = draw(alt = 500.0)!!
        assertNull(high.sea)
        assertEquals(listOf(AltMarkKind.SEA), high.marks.map { it.kind })
        assertNull(high.marks.single().value)
        assertEquals(frameBottom, high.marks.single().y, 0.01f)
        // OFF は出さない
        assertTrue(draw(c = cfg { it.copy(sea = false) })!!.marks.isEmpty())
    }

    @Test
    fun groundProximityColors() {
        val warn = cfg { it.copy(warn = true, warnM = 30) }
        fun ink(agl: Double, vs: Double = 0.0, c: AltTapeConfig = warn) = draw(c = c, span = 500, agl = agl, vsMps = vs)!!.ground!!.ink
        // AGL 100・V/S 0 → 茶色
        assertEquals(GroundInk.NORMAL, ink(100.0))
        // 矢印の先（−10 m/s × 10 秒 = 100 m 下）が地表面に届く → 黄
        assertEquals(GroundInk.CAUTION, ink(100.0, -10.0))
        assertEquals(GroundInk.NORMAL, ink(100.0, -9.9))
        // AGL が警告の高さ未満 → 赤（上りでも）
        assertEquals(GroundInk.WARNING, ink(29.0, 2.0))
        assertEquals(GroundInk.NORMAL, ink(30.0))
        // テープの外の「▶AGL」の印も同じ色（20261212-D01。前は「▼ 地表」「AGL」）
        val far = draw(c = warn.copy(spanM = 20, auto = false), span = 20, agl = 100.0, vsMps = -10.0)!!
        assertEquals(GroundInk.CAUTION, far.marks.single { it.kind == AltMarkKind.AGL }.ink)
        // 地面に近づいたときの色が OFF（初期値）なら、いつも茶色
        assertEquals(GroundInk.NORMAL, ink(10.0, -10.0, cfg()))
    }

    @Test
    fun notShown() {
        // 全体 OFF
        assertNull(draw(c = cfg { it.copy(on = false) }))
        // 高度がない（高度のない記録）
        assertNull(draw(alt = null))
        // エンジン: 全体 OFF なら状態も null
        val e = NavEngine(settings(cfg { it.copy(on = false) }), zone, SourceKind.REPLAY)
        assertNull(e.onFix(f, t0).altTape)
        // NO FIX: 灰色のテープと「---」だけ（ラベル・V/S のバー・矢印・印・地表面・海面は出さない）
        val stale = draw(noFix = true, vsMps = 2.0, agl = 20.0, wpElev = 530.0, alt = 30.0)!!
        assertTrue(stale.stale)
        assertEquals("---", stale.box!!.text)
        assertTrue(stale.ticks.isNotEmpty())
        assertTrue(stale.ticks.all { it.label == null })
        assertNull(stale.vsBar)
        assertNull(stale.arrow)
        assertNull(stale.wpMark)
        assertNull(stale.ground)
        assertNull(stale.sea)
        assertTrue(stale.marks.isEmpty())
        // テープが OFF なら目盛り・中央の枠は描かない（ほかの部品は描く）
        val noTape = draw(c = cfg { it.copy(tape = false) }, vsMps = 1.0)!!
        assertFalse(noTape.tape)
        assertNull(noTape.box)
        assertTrue(noTape.ticks.isEmpty())
        assertNotNull(noTape.vsBar)
        assertNotNull(noTape.arrow)
    }

    @Test
    fun placementAtTheRightEdge() {
        // 20261211-D01: 画面の右端（すき間 3dp）、幅 20dp（20261211-D02 から 10dp）。数値の欄の下端から下の重ねた表示の上まで（右の操作列の幅 reserved.right には寄らない）
        val d = draw(reserved = HudInsets(top = 300f, right = 96f, bottom = 200f), bands = listOf(120f..300f), vsMps = 1.0)!!
        assertEquals(720f - Tuning.ALT_TAPE_EDGE_GAP_DP, d.frame.right, 0.01f)
        assertEquals(15f, d.frame.width, 0.01f)
        assertEquals(300f + Tuning.ALT_TAPE_END_GAP_DP, d.frame.top, 0.01f)
        assertEquals(1280f - 200f - Tuning.ALT_TAPE_END_GAP_DP, d.frame.bottom, 0.01f)
        // 中央の枠はテープの右の縁から左へ 60dp（左は地図の上に張り出す）
        val box = d.box!!.rect
        assertEquals(d.frame.right, box.right, 0.01f)
        assertEquals(Tuning.ALT_TAPE_BOX_WIDTH_DP, box.width, 0.01f)
        // V/S のバーはテープのすぐ左、矢印はその左（20261212-D10。前はテープの中）、ラベルは矢印の左に右寄せ
        val bar = d.vsBar!!
        assertEquals(d.frame.left - Tuning.ALT_TAPE_VS_BAR_GAP_DP, bar.right, 0.01f)
        assertTrue(d.labelRight < bar.left)
        val a = d.arrow!!
        assertTrue(a.x + Tuning.ALT_TAPE_ARROW_HEAD_DP * 0.6f < bar.left && a.x - Tuning.ALT_TAPE_ARROW_HEAD_DP * 0.6f > d.labelRight)
        // 文字を置かない所: テープと V/S のバー（上から下まで）、中央の枠
        val keep = AltTapeBuilder.keepOut(d, 1f)
        assertEquals(listOf(bar.left, box.left), keep.map { it.left })
        assertEquals(d.frame.height, keep[0].height, 0.01f)
        // 高さが足りなければ出さない
        assertNull(draw(reserved = HudInsets(top = 600f, bottom = 620f)))
    }

    @Test
    fun boxFitsLongValues() {
        // 中央の枠に「-999」「12345」が入る（文字の幅の見積もり + 右の余白 ≤ 枠の幅）
        for (v in listOf(-999.0, 12345.0, -12.0, 4321.0)) {
            val d = draw(alt = v, span = 100)!!
            assertEquals(Math.round(v).toString(), d.box!!.text)
            val hw = HudSceneBuilder.textBlockBox(listOf(d.box.text), io.github.eightbrows.navhud.core.view.P(0f, 0f), Tuning.ALT_TAPE_VALUE_SP, m).hw
            assertTrue(v.toString(), 2 * hw + Tuning.ALT_TAPE_BOX_TEXT_PAD_DP * 2 <= d.box.rect.width)
        }
    }

    @Test
    fun labelsAvoidTheColumnButtons() {
        // 目盛りのラベルはテープの左。操作列のボタン（avoid）にかかるラベルは書かない（かからないラベルは書く）
        // 海面の印（20261212-D01。下の端）のラベルの間引きを除くため、海面は OFF
        val st = NavState(fix = f, noFix = false, settings = settings(cfg { it.copy(sea = false) }), altM = 500.0, verticalSpeedMpm = 0.0, altTape = AltTapeState(100, null, null))
        val free = AltTapeBuilder.build(st, rect, HudInsets(), emptyList(), m)!!
        val labels = free.ticks.filter { it.label != null }
        assertTrue(labels.size >= 2)
        // 上のラベルの高さに、ラベルの所までかかるボタン
        val upper = labels.minBy { it.labelY }
        val button = HudRect(free.labelRight - 10f, upper.labelY - 5f, free.labelRight + 0f, upper.labelY + 5f)
        val avoided = AltTapeBuilder.build(st, rect, HudInsets(), emptyList(), m, avoid = listOf(button))!!
        assertEquals(free.ticks.map { it.y }, avoided.ticks.map { it.y })
        assertNull(avoided.ticks.first { it.y == upper.y }.label)
        assertEquals(labels.size - 1, avoided.ticks.count { it.label != null })
    }

    @Test
    fun columnStaysAtTheRightEdgeAndTheTapeStopsAboveIt() {
        // 20261212-D01: 高度の表示が ON でも右の操作列は右端（D01〜D02 は中央の枠の左）。テープは操作列の上の端の END_GAP 上で止める
        assertTrue(AltTapeBuilder.isOn(NavState(settings = settings())))
        assertFalse(AltTapeBuilder.isOn(NavState(settings = settings(cfg { it.copy(on = false) }))))
        assertEquals(HudRect(660f, 900f, 720f, 1080f), io.github.eightbrows.navhud.core.view.MainLayout.sideColumn(720f, 60f, 900f, 1080f))
        val d = draw(reserved = HudInsets(top = 300f, right = 60f, bottom = 200f, rightSpan = 900f..1080f))!!
        assertEquals(900f - Tuning.ALT_TAPE_END_GAP_DP, d.frame.bottom, 0.01f)
        assertEquals(300f + Tuning.ALT_TAPE_END_GAP_DP, d.frame.top, 0.01f)
        // 操作列がない（right が 0）なら前と同じく下の重ねた表示の上まで
        assertEquals(1080f - Tuning.ALT_TAPE_END_GAP_DP, draw(reserved = HudInsets(top = 300f, bottom = 200f, rightSpan = 900f..1080f))!!.frame.bottom, 0.01f)
    }

    @Test
    fun rangeMinutesStayRightOfOwnShipWithTheTape() {
        // 20261211-D01: テープを出しても距離環に分は R1 の右の縦の線（D03 の「左に書く」はやめた）。テープ・中央の枠にかかる文字だけ省く
        fun minutes(on: Boolean): Pair<List<io.github.eightbrows.navhud.core.view.RangeMinuteDraw>, List<HudRect>> {
            val s = NavSettings(displayMode = DisplayMode.NORTH_UP)
                .editPreset { it.copy(predictRings = true, predictRingStyle = PredictRingStyle.ON_RANGE, altTape = cfg { c -> c.copy(on = on) }) }
            val st = NavState(
                fix = f, settings = s, rangeM = 1000.0, altM = 500.0, verticalSpeedMpm = 0.0,
                predictRings = PredictRingsState(3.0, emptyList()), altTape = if (on) AltTapeState(100, null, null) else null,
            )
            val sc = HudSceneBuilder.build(st, rect, m, HudInsets(top = 300f, right = 60f, bottom = 140f), listOf(60f..300f))
            return sc.rangeMinutes to (sc.altTape?.let { AltTapeBuilder.keepOut(it, 1f) } ?: emptyList())
        }
        val own = rect.centerX
        val (off, _) = minutes(false)
        val (on, keep) = minutes(true)
        assertTrue(off.isNotEmpty() && off.all { it.point.x > own })
        assertTrue(on.isNotEmpty() && on.all { it.point.x > own && it.at.x > it.point.x })
        // ON の文字は OFF の文字のうち、テープ・中央の枠にかからないもの（同じ位置）
        assertTrue(on.all { d -> off.any { it.text == d.text && it.at == d.at } })
        // テープは上から下まであるので、ON の文字の中心はどれもテープ（と V/S のバー）より左
        assertTrue(on.all { it.at.x < keep[0].left })
    }

    @Test
    fun rangeMinutesSkipTheTrackColumn() {
        // 20261211-D01: 左の列（軌跡の操作）にかかる分の文字は書かない（ほかは同じ）
        val s = NavSettings(displayMode = DisplayMode.NORTH_UP)
            .editPreset { it.copy(predictRings = true, predictRingStyle = PredictRingStyle.ON_RANGE) }
        val st = NavState(fix = f, settings = s, rangeM = 1000.0, predictRings = PredictRingsState(3.0, emptyList()))
        val res = HudInsets(top = 300f, bottom = 140f)
        val all = HudSceneBuilder.build(st, rect, m, res, listOf(60f..300f)).rangeMinutes
        assertTrue(all.size >= 2)
        val hit = all.first()
        val column = HudRect(hit.at.x - 5f, hit.at.y - 5f, hit.at.x + 5f, hit.at.y + 5f)
        val skipped = HudSceneBuilder.build(st, rect, m, res, listOf(60f..300f), trackColumn = column).rangeMinutes
        assertEquals(all.filter { it != hit }.map { it.text to it.at }, skipped.filter { it.at != hit.at }.map { it.text to it.at })
        assertTrue(skipped.none { it.at == hit.at })
        // 左の列にかからなければ同じ
        assertEquals(all, HudSceneBuilder.build(st, rect, m, res, listOf(60f..300f), trackColumn = HudRect(0f, 300f, 60f, 1140f)).rangeMinutes)
    }

    @Test
    fun arrowsAvoidTheTapeAndTheMovedColumn() {
        // 高度の表示が ON なら、画面外の矢印はテープ（と V/S のバー）より左。OFF は前と同じ（画面の右の縁まで）
        fun arrows(on: Boolean): List<io.github.eightbrows.navhud.core.view.EdgeArrow> {
            val s = NavSettings(displayMode = DisplayMode.NORTH_UP).editPreset { it.copy(altTape = cfg { c -> c.copy(on = on) }) }
            val wp = Waypoint("E", TestGeo.lat(3000.0), TestGeo.lon(5000.0))
            val st = NavState(
                fix = f, noFix = false, settings = s, rangeM = 1000.0, altM = 500.0, verticalSpeedMpm = 0.0, waypoints = listOf(wp), nextWpIndex = 0,
                altTape = if (on) AltTapeState(100, null, null) else null,
            )
            return HudSceneBuilder.build(st, rect, m, HudInsets(top = 300f, right = 60f, bottom = 140f, rightSpan = 500f..780f), listOf(60f..300f)).arrows
        }
        val off = arrows(false)
        val on = arrows(true)
        assertEquals(1, off.size)
        assertEquals(1, on.size)
        val strip = 720f - (Tuning.ALT_TAPE_EDGE_GAP_DP + Tuning.ALT_TAPE_WIDTH_DP + Tuning.ALT_TAPE_VS_BAR_GAP_DP + Tuning.ALT_TAPE_VS_BAR_DP)
        assertTrue(on.single().at.x < strip - Tuning.HUD_EDGE_INSET_DP + 0.5f)
        // この WP の矢印は操作列の切り欠きに当たる: 20261212-D01 から操作列は ON でも右端なので、ON / OFF とも同じ所
        assertEquals(off.single().at.x, on.single().at.x, 1f)
    }

    @Test
    fun displayOnly() {
        // 全体を ON にしても、HDG・GS・ETA・縮尺・到達・次の WP は同じ
        fun run(c: AltTapeConfig): List<NavState> {
            val e = NavEngine(settings(c), zone, SourceKind.REPLAY)
            e.setTerrain(io.github.eightbrows.navhud.core.io.TerrainLookup { _, _ -> 100 })
            e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(300.0)), Waypoint("B", TestGeo.lat(0.0), TestGeo.lon(900.0), eleM = 650.0)))
            return (0..80).map { i ->
                val fx = f.copy(timeMs = t0 + i * 1000L, lon = TestGeo.lon(12.0 * i), mslAltM = 500.0 + i * 2.0)
                e.onFix(fx, fx.timeMs)
            }
        }
        val off = run(cfg { it.copy(on = false) })
        val on = run(cfg { it.copy(warn = true) })
        for ((a, b) in off.zip(on)) {
            assertNull(a.altTape)
            assertNotNull(b.altTape)
            assertEquals(a.copy(settings = b.settings), b.copy(altTape = null))
        }
    }

    @Test
    fun defaultsAndSaving() {
        // 歩行の初期値: 全体 OFF、部品は ON（地面に近づいたときの色だけ OFF）、目盛り 自動
        for (c in listOf(PresetValues.WALK.altTape, NavSettings().selectTravelMode(TravelMode.WALK).activePreset.altTape)) {
            assertFalse(c.on)
            assertTrue(c.tape && c.vsBar && c.arrow && c.wpMark && c.ground && c.sea && c.auto)
            assertFalse(c.warn)
            assertEquals(10, c.arrowSec)
            assertEquals(30, c.warnM)
        }
        // 自動車の初期値（20261216-D11 に実機の設定にした）: 全体 ON、V/S のバーと矢印は OFF、地面に近づいたときの色は ON、目盛り 手動 20 m
        for (c in listOf(PresetValues.CAR.altTape, NavSettings().activePreset.altTape)) {
            assertTrue(c.on && c.tape && c.wpMark && c.ground && c.sea && c.warn)
            assertFalse(c.vsBar || c.arrow || c.auto)
            assertEquals(10, c.arrowSec)
            assertEquals(30, c.warnM)
        }
        val car = PresetValues.CAR.altTape
        // 最小の幅は 20261217-D01 から 20 m（前は 50 m）
        assertEquals(listOf(20, 30, 20), listOf(car.minSpanM, car.autoSec, car.spanM))
        assertEquals(2.0, car.vsFullMps, 1e-9)
        val walk = PresetValues.WALK.altTape
        // 自動の秒数 30 秒・手動の幅 20 m（20261217-D01 から。前は 60 秒・50 m）
        assertEquals(listOf(20, 30, 20), listOf(walk.minSpanM, walk.autoSec, walk.spanM))
        assertEquals(0.5, walk.vsFullMps, 1e-9)
        assertEquals(walk, NavSettings().selectTravelMode(TravelMode.WALK).activePreset.altTape)
        // 範囲: 最小の幅 20〜5000、手動の幅 10〜5000（20261215-D01 から 10 m を足した。小さい順）、自動の秒数 10〜120、矢印 5〜30、
        // 振れ幅 0.2〜20、警告 10〜500
        assertEquals(listOf(20, 50, 100, 200, 500, 1000, 2000, 5000), AltTape.SPAN_CHOICES_M)
        assertEquals(listOf(10, 20, 50, 100, 200, 500, 1000, 2000, 5000), AltTape.MANUAL_SPAN_CHOICES_M)
        assertEquals(AltTape.MANUAL_SPAN_CHOICES_M.sorted(), AltTape.MANUAL_SPAN_CHOICES_M)
        assertEquals(10, AltTape.AUTO_SEC_CHOICES.first()); assertEquals(120, AltTape.AUTO_SEC_CHOICES.last())
        assertEquals(5, AltTape.ARROW_SEC_CHOICES.first()); assertEquals(30, AltTape.ARROW_SEC_CHOICES.last())
        assertEquals(0.2, AltTape.VS_FULL_CHOICES_MPS.first(), 1e-9); assertEquals(20.0, AltTape.VS_FULL_CHOICES_MPS.last(), 1e-9)
        assertEquals(10, AltTape.WARN_CHOICES_M.first()); assertEquals(500, AltTape.WARN_CHOICES_M.last())
        // 初期値のままなら何も書かない
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { it.contains("altTape") })
        // 機体向けのおすすめの値（カスタム）が保存・読み込みで戻る
        val plane = AltTapeConfig(
            on = true, warn = true, minSpanM = 200, autoSec = 30, spanM = 1000, arrowSec = 10, vsFullMps = 10.0, warnM = 150,
        )
        val s = NavSettings().selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(altTape = plane) }
        assertEquals(plane, SettingsCodec.decode(SettingsCodec.encode(s)).activePreset.altTape)
        // 選べない値・読めない値はそのプリセットの初期値
        val enc = SettingsCodec.encode(NavSettings().editPreset { it.copy(altTape = it.altTape.copy(on = true)) })
        val bad = SettingsCodec.decode(enc + mapOf("car.altTapeMinSpanM" to "30", "car.altTapeVsFullMps" to "x", "car.altTapeWarnM" to "999"))
        assertTrue(bad.activePreset.altTape.on)
        assertEquals(20, bad.activePreset.altTape.minSpanM)
        assertEquals(2.0, bad.activePreset.altTape.vsFullMps, 1e-9)
        assertEquals(30, bad.activePreset.altTape.warnM)
        // 手動の幅: 10 m を選べて保存・読み込みで戻る。10 m より小さい値は 10 m として読む。選べない値（30 m）は初期値（20261215-D01）
        val ten = NavSettings().editPreset { it.copy(altTape = it.altTape.copy(on = true, auto = false, spanM = 10)) }
        assertEquals("10", SettingsCodec.encode(ten)["car.altTapeSpanM"])
        assertEquals(10, SettingsCodec.decode(SettingsCodec.encode(ten)).activePreset.altTape.spanM)
        for ((v, want) in listOf("5" to 10, "1" to 10, "0" to 10, "-20" to 10, "30" to 20, "100" to 100, "x" to 20)) {
            assertEquals(v, want, SettingsCodec.decode(enc + mapOf("car.altTapeSpanM" to v)).activePreset.altTape.spanM)
        }
        // 自動の最小の幅には 10 m を足さない
        assertEquals(20, SettingsCodec.decode(enc + mapOf("car.altTapeMinSpanM" to "10")).activePreset.altTape.minSpanM)
    }

    @Test
    fun settingsBox() {
        // 20261212-D06 から「高度の表示」の欄のプリセットの値の囲み（前は「画面」の欄の試験）。囲みの中は全体・部品 7 つ・目盛り・幅と秒数・矢印の秒数・振れ幅・警告の高さ
        val display = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.ALT }
        assertEquals(listOf(SettingKey.ALT_TAPE_GROUP), display.preset)
        assertTrue(display.experimental.isEmpty())
        assertEquals(SettingKey.ALT_TAPE, SettingsOutline.ALT_TAPE_ITEMS.first())
        assertEquals(15, SettingsOutline.ALT_TAPE_ITEMS.size)
        assertTrue(display.presetItems.containsAll(SettingsOutline.ALT_TAPE_ITEMS))
        // 全体 OFF: 全体のスイッチのほかは薄い（押せる）
        val off = TestSettings.ALT_TAPE_CAR_BEFORE_D11
        assertFalse(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE, off))
        assertTrue(SettingsOutline.ALT_TAPE_ITEMS.drop(1).all { SettingsOutline.altTapeDimmed(it, off) })
        // 全体 ON: 部品は薄くしない。使っていない値は薄い（自動なら手動の幅、地面に近づいたときの色が OFF なら警告の高さ）
        val on = off.copy(on = true)
        assertFalse(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_WARN, on))
        assertFalse(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_MIN_SPAN, on))
        assertTrue(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_SPAN, on))
        assertTrue(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_WARN_M, on))
        val manual = on.copy(auto = false, warn = true)
        assertTrue(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_MIN_SPAN, manual))
        assertTrue(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_AUTO_SEC, manual))
        assertFalse(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_SPAN, manual))
        assertFalse(SettingsOutline.altTapeDimmed(SettingKey.ALT_TAPE_WARN_M, manual))
    }

    /**
     * 20261211-D02: テープの幅 10dp → 20261214-D01 から 15dp（1.5 倍）。目盛り・WP の印はテープの中に収まる。V/S のバーとラベルは前と同じくテープの左
     * （矢印は 20261212-D10 からテープの左の外側）。中央の枠の幅は 60dp のまま
     */
    @Test
    fun thinTapeKeepsItsPartsInside() {
        assertEquals(15f, Tuning.ALT_TAPE_WIDTH_DP, 0f)
        assertEquals(60f, Tuning.ALT_TAPE_BOX_WIDTH_DP, 0f)
        // 主な目盛りはテープの幅いっぱい（2dp の線）、間の目盛りは幅の 6 割、細かい目盛りはそれより短い（20261215-D01）
        assertEquals(2f, Tuning.ALT_TAPE_TICK_MAJOR_LINE_DP, 0f)
        assertEquals(0.6f, Tuning.ALT_TAPE_TICK_MID_RATIO, 0f)
        assertTrue(Tuning.ALT_TAPE_TICK_FINE_DP < Tuning.ALT_TAPE_TICK_MID_RATIO * Tuning.ALT_TAPE_WIDTH_DP)
        assertTrue(Tuning.ALT_TAPE_WP_MARK_DP <= Tuning.ALT_TAPE_WIDTH_DP)
        val d = draw(vsMps = 2.0, wpElev = 520.0)!!
        val a = d.arrow!!
        // 矢印は 20261212-D10 からテープの外（左）
        assertEquals(d.frame.left - Tuning.ALT_TAPE_ARROW_X_DP, a.x, 0.01f)
        assertNotNull(d.wpMark)
        val bar = d.vsBar!!
        assertEquals(d.frame.left - Tuning.ALT_TAPE_VS_BAR_GAP_DP, bar.right, 0.01f)
        assertEquals(Tuning.ALT_TAPE_VS_BAR_DP, bar.right - bar.left, 0.01f)
        // 矢印の部品が OFF なら、ラベルは前と同じく V/S のバーのすぐ左
        assertEquals(bar.left - Tuning.ALT_TAPE_LABEL_GAP_DP, draw(c = cfg { it.copy(arrow = false) }, vsMps = 2.0)!!.labelRight, 0.01f)
        assertEquals(Tuning.ALT_TAPE_BOX_WIDTH_DP, d.box!!.rect.width, 0.01f)
    }

    /** 20261211-D02: 地表面は茶色の半透明の塗り（地表面の線から下）。境目の線（黄・赤も）は今のまま。海面は青の塗りのまま */
    @Test
    fun groundIsAFillFromTheSurfaceDown() {
        val d = draw(agl = 30.0)!!
        val g = d.ground!!
        // 塗りの上端は地表面の線（足元の地面の標高 470 m）、下はテープの下端まで（画面の側は fillTop から frame.bottom を塗る）
        assertEquals(g.lineY!!, g.fillTop, 0.01f)
        assertTrue(g.fillTop > d.frame.centerY && g.fillTop < d.frame.bottom)
        // 境目の線の太さは同じ
        assertEquals(2f, Tuning.ALT_TAPE_EDGE_LINE_DP, 0f)
    }

    /**
     * 20261212-D01: テープは右の操作列の上で止まるので、テープの端の文字と AGL / SEA の印は操作列のボタンにかからない（minLeft は決めない）。
     * 同じ高さにボタンがあれば、前と同じくボタンの右まで（minLeft）
     */
    @Test
    fun edgeTextsDoNotReachTheColumn() {
        val st = NavState(
            fix = f, noFix = false, settings = settings(), rangeM = 1000.0, altM = 500.0, aglM = 400.0,
            verticalSpeedMpm = 0.0, altTape = AltTapeState(100, 100.0, 300.0),
        )
        val reserved = HudInsets(top = 300f, right = 60f, bottom = 200f, rightSpan = 900f..1080f)
        val col = io.github.eightbrows.navhud.core.view.MainLayout.sideColumn(720f, 60f, 900f, 1080f)
        val buttons = io.github.eightbrows.navhud.core.view.MainLayout.sideButtons(col, 52f, 6f, 6f, pan = true)
        val d = AltTapeBuilder.build(st, rect, reserved, emptyList(), m, avoid = listOf(col) + buttons.all)!!
        val bottom = d.marks.filter { it.y > d.frame.centerY }
        assertEquals(setOf(AltMarkKind.AGL, AltMarkKind.SEA, AltMarkKind.WP), bottom.map { it.kind }.toSet())
        val lh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_MARK_SP, m)
        for (e in bottom) {
            assertNull(e.minLeft)
            assertTrue(e.y + lh / 2 <= buttons.minus.top)
        }
        // 操作列がテープの横にある（前の置き方）なら、前と同じくボタンの右まで
        val side = HudRect(600f, 800f, 660f, 1080f)
        val beside = AltTapeBuilder.build(st, rect, HudInsets(top = 300f, bottom = 200f), emptyList(), m, avoid = listOf(side))!!
        assertTrue(beside.marks.filter { it.y > 800f }.all { it.minLeft == side.right + Tuning.ALT_TAPE_VS_BAR_GAP_DP })
    }

    private val lh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_MARK_SP, m)
    /** 中央の枠の近く（これより近い印は枠の外へ押し出す）: 枠の上下の半分 + 文字の高さの半分 */
    private val near = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_VALUE_SP, m) / 2 + Tuning.ALT_TAPE_BOX_PAD_DP + lh / 2
    private fun marks(d: AltTapeDraw) = d.marks.associateBy { it.kind }

    /**
     * 20261212-D03: 印の形はいつも 1 行（20261212-D10 から「数字 名前 ▶」）（「20 AGL ▶」「50 WP ▶」）、海面は数字なしの「SEA ▶」（right はテープの左の縁）。▶ はその高さを指し、
     * テープの外なら端に止める（WP は上・下の端、AGL は下の端、SEA は下の外なら下の端・上の外なら上の端）。標高のデータがなければ AGL は出さない
     */
    @Test
    fun marksPointAtTheirHeightsAndStopAtTheEnds() {
        val frameLeft = 720f - Tuning.ALT_TAPE_EDGE_GAP_DP - Tuning.ALT_TAPE_WIDTH_DP
        // テープの中: 高度 30・AGL 20（地面 10 m）・WP 50 → AGL は中央から 20 m 下、SEA（0 m）は 30 m 下、WP は 20 m 上
        val inside = marks(draw(alt = 30.0, agl = 20.0, wpElev = 50.0)!!)
        assertEquals(cy + 20 * h / 100, inside.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(cy + 30 * h / 100, inside.getValue(AltMarkKind.SEA).y, 0.01f)
        assertEquals(cy - 20 * h / 100, inside.getValue(AltMarkKind.WP).y, 0.01f)
        assertEquals(listOf("20 AGL ▶", "SEA ▶", "50 WP ▶"), listOf(AltMarkKind.AGL, AltMarkKind.SEA, AltMarkKind.WP).map { AltTapeBuilder.markText(inside.getValue(it)) })
        for (e in inside.values) {
            assertFalse(e.pushed)
            assertEquals(frameLeft, e.right, 0.01f)
        }
        // WP がテープの中なら、前と同じくマゼンタの三角も描く
        assertEquals(cy - 20 * h / 100, draw(alt = 30.0, agl = 20.0, wpElev = 50.0)!!.wpMark!!, 0.01f)
        // テープの外: WP は上なら上の端、AGL・SEA は下の端（高度 1250・AGL 930・WP 1400）。20261212-D04 から端に止めた印は ▲ / ▼
        val out = marks(draw(alt = 1250.4, agl = 930.0, wpElev = 1400.0)!!)
        assertEquals(frameTop, out.getValue(AltMarkKind.WP).y, 0.01f)
        assertEquals(frameBottom, out.getValue(AltMarkKind.SEA).y, 0.01f)
        assertEquals(frameBottom - lh, out.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(listOf("930 AGL ▼", "SEA ▼", "1400 WP ▲"), listOf(AltMarkKind.AGL, AltMarkKind.SEA, AltMarkKind.WP).map { AltTapeBuilder.markText(out.getValue(it)) })
        // WP がテープより下なら下の端
        assertEquals(frameBottom, marks(draw(alt = 500.0, agl = 20.0, wpElev = 300.0, c = cfg { it.copy(sea = false) })!!).getValue(AltMarkKind.WP).y, 0.01f)
        // SEA は海面より下にいるとき（海面がテープより上）は上の端
        val under = marks(draw(alt = -200.0)!!).getValue(AltMarkKind.SEA)
        assertEquals(frameTop, under.y, 0.01f)
        assertEquals("SEA ▲", AltTapeBuilder.markText(under))
        // 標高のデータがない: AGL は出さない。地表面・海面・WP の印が OFF・NO FIX は出さない
        assertEquals(setOf(AltMarkKind.SEA), marks(draw(alt = 30.0, agl = null)!!).keys)
        assertEquals(setOf(AltMarkKind.SEA), marks(draw(c = cfg { it.copy(ground = false) }, alt = 30.0, agl = 20.0)!!).keys)
        assertEquals(setOf(AltMarkKind.AGL), marks(draw(c = cfg { it.copy(sea = false) }, alt = 30.0, agl = 20.0)!!).keys)
        assertEquals(setOf(AltMarkKind.AGL, AltMarkKind.SEA), marks(draw(c = cfg { it.copy(wpMark = false) }, alt = 30.0, agl = 20.0, wpElev = 50.0)!!).keys)
        assertTrue(draw(alt = 30.0, agl = 20.0, wpElev = 50.0, noFix = true)!!.marks.isEmpty())
    }

    /**
     * 20261212-D04: 印の三角は、指す高さがテープの範囲の中なら ▶、上の端を越えたら ▲（上の端に止める）、下の端を越えたら ▼（下の端に止める）。
     * 中央の枠の近くから押し出した印は範囲の中なので ▶。SEA も同じ。重なって 1 行ずらした印も、越えた向きの三角のまま
     */
    @Test
    fun markArrowsShowWhetherTheHeightIsOnTheTape() {
        fun arrows(d: AltTapeDraw) = d.marks.associate { it.kind to it.arrow }
        // 範囲の中: 全部 ▶
        assertEquals(mapOf(AltMarkKind.AGL to AltMarkArrow.RIGHT, AltMarkKind.SEA to AltMarkArrow.RIGHT, AltMarkKind.WP to AltMarkArrow.RIGHT),
            arrows(draw(alt = 30.0, agl = 20.0, wpElev = 50.0)!!))
        // 上の端を越える: WP ▲（上の端）。下の端を越える: AGL・SEA ▼（下の端と 1 行上）
        val out = draw(alt = 1250.0, agl = 930.0, wpElev = 1400.0)!!
        assertEquals(mapOf(AltMarkKind.AGL to AltMarkArrow.DOWN, AltMarkKind.SEA to AltMarkArrow.DOWN, AltMarkKind.WP to AltMarkArrow.UP), arrows(out))
        assertEquals(frameTop, out.marks.single { it.kind == AltMarkKind.WP }.y, 0.01f)
        // WP が下の端を越える: 「300 WP ▼」（SEA・AGL の上に 1 行ずつずらしても ▼）
        val low = draw(alt = 1250.0, agl = 930.0, wpElev = 300.0)!!
        assertEquals("300 WP ▼", AltTapeBuilder.markText(low.marks.single { it.kind == AltMarkKind.WP }))
        assertEquals(frameBottom - 2 * lh, low.marks.single { it.kind == AltMarkKind.WP }.y, 0.01f)
        // 内陸で海面が下の端を越える: 「SEA ▼」。0 m 未満にいて海面が上の端を越える: 「SEA ▲」
        assertEquals("SEA ▼", AltTapeBuilder.markText(draw(alt = 500.0)!!.marks.single()))
        assertEquals("SEA ▲", AltTapeBuilder.markText(draw(alt = -200.0)!!.marks.single()))
        // 上の端のすぐ内側（高度 500・幅 100 で WP 549）は範囲の中なので ▶
        assertEquals(AltMarkArrow.RIGHT, draw(alt = 500.0, wpElev = 549.0, c = cfg { it.copy(sea = false) })!!.marks.single().arrow)
        // 中央の枠の近くから押し出した印は ▶（上・下とも。SEA・AGL のマイナスも）
        val c = cfg { it.copy(auto = false, spanM = 500) }
        val pushed = draw(c = c, span = 500, alt = 410.0, agl = 3.0, wpElev = 412.0)!!
        assertTrue(pushed.marks.filter { it.kind != AltMarkKind.SEA }.all { it.pushed && it.arrow == AltMarkArrow.RIGHT })
        assertEquals("SEA ▶", AltTapeBuilder.markText(draw(c = c, span = 500, alt = 2.0)!!.marks.single()))
        assertEquals("-29 AGL ▶", AltTapeBuilder.markText(draw(alt = 500.0, agl = -29.0, aglNeg = AglNegative.SHOW)!!.marks.single { it.kind == AltMarkKind.AGL }))
        assertEquals("0 AGL ▶", AltTapeBuilder.markText(draw(alt = 500.0, agl = -29.0)!!.marks.single { it.kind == AltMarkKind.AGL }))
    }

    /** 20261212-D03: 重なるとき、SEA は AGL のすぐ下（下の端より下なら SEA が下の端・AGL がその上）、WP は空いている行へ 1 行ずつ。下の端では下から SEA・AGL・WP */
    @Test
    fun overlappingMarksAreShifted() {
        // 海の上 36 m（地面 = 海面 = 0 m）: AGL がその高さ、SEA はその 1 行下
        val sea = marks(draw(alt = 36.0, agl = 36.0)!!)
        assertEquals(cy + 36 * h / 100, sea.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(sea.getValue(AltMarkKind.AGL).y + lh, sea.getValue(AltMarkKind.SEA).y, 0.01f)
        // 3 つとも下の外: 下の端から SEA・AGL・WP の順
        val all = marks(draw(alt = 1250.0, agl = 930.0, wpElev = 300.0)!!)
        assertEquals(frameBottom, all.getValue(AltMarkKind.SEA).y, 0.01f)
        assertEquals(frameBottom - lh, all.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(frameBottom - 2 * lh, all.getValue(AltMarkKind.WP).y, 0.01f)
        // AGL と SEA だけが下の外（WP はテープの中）でも、下の端から SEA・AGL
        val two = marks(draw(alt = 1250.0, agl = 930.0, wpElev = 1230.0)!!)
        assertEquals(frameBottom, two.getValue(AltMarkKind.SEA).y, 0.01f)
        assertEquals(frameBottom - lh, two.getValue(AltMarkKind.AGL).y, 0.01f)
        // テープの中で WP が AGL と同じ高さ: WP は中央の枠から離れる向き（下）へ 1 行
        val same = marks(draw(alt = 60.0, agl = 30.0, wpElev = 30.0, c = cfg { it.copy(sea = false) })!!)
        assertEquals(cy + 30 * h / 100, same.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(same.getValue(AltMarkKind.AGL).y + lh, same.getValue(AltMarkKind.WP).y, 0.01f)
        // どの組み合わせでも、印どうしは 1 行以上離れ、テープの端の間にある
        for (alt in listOf(0.0, 3.0, 20.0, 45.0, 120.0, 900.0)) for (agl in listOf(0.0, 2.0, 25.0, 300.0)) for (wp in listOf(alt - 60, alt - 1, alt + 1, alt + 30, alt + 200)) {
            val es = draw(alt = alt, agl = agl.coerceAtMost(alt.coerceAtLeast(0.0) + 1000), wpElev = wp)!!.marks
            for (i in es.indices) for (j in i + 1 until es.size) assertTrue("$alt $agl $wp ${es[i]} ${es[j]}", kotlin.math.abs(es[i].y - es[j].y) >= lh - 0.02f)
            assertTrue(es.all { it.y >= frameTop - 0.02f && it.y <= frameBottom + 0.02f })
        }
    }

    /**
     * 20261212-D03: 指す高さが中央の枠の近くなら枠の外へ押し出す（上なら枠のすぐ上、下か同じならすぐ下）。印は ▲ / ▼ にせず ▶ のまま。
     * 同じ側に 2 つ以上なら今の高度に近い順に外へ 1 行ずつ。押し出した印の行の目盛りのラベルは書かない
     */
    @Test
    fun marksNearTheBoxArePushedOut() {
        // 幅 500 m（1 m ≒ 2.5 px）: 2 m 上・下は枠の近く
        assertTrue(2 * h / 500 < near)
        val c = cfg { it.copy(auto = false, spanM = 500) }
        // WP 412（高度 410）: 枠のすぐ上に「412 WP ▶」。WP 408 は枠のすぐ下
        val upWp = marks(draw(c = c, span = 500, alt = 410.0, wpElev = 412.0)!!).getValue(AltMarkKind.WP)
        assertTrue(upWp.pushed)
        assertEquals(cy - near, upWp.y, 0.01f)
        assertEquals("412 WP ▶", AltTapeBuilder.markText(upWp))
        val downWp = marks(draw(c = c, span = 500, alt = 410.0, wpElev = 408.0)!!).getValue(AltMarkKind.WP)
        assertTrue(downWp.pushed)
        assertEquals(cy + near, downWp.y, 0.01f)
        // 同じ高さは下
        assertEquals(cy + near, marks(draw(c = c, span = 500, alt = 410.0, wpElev = 410.0)!!).getValue(AltMarkKind.WP).y, 0.01f)
        // AGL 2: 枠のすぐ下に「2 AGL ▶」
        val agl2 = marks(draw(c = c, span = 500, alt = 410.0, agl = 2.0)!!).getValue(AltMarkKind.AGL)
        assertTrue(agl2.pushed)
        assertEquals("2 AGL ▶", AltTapeBuilder.markText(agl2))
        assertEquals(cy + near, agl2.y, 0.01f)
        // 同じ側に 2 つ: 今の高度に近い順（WP 409 は 1 m・AGL 3 は 3 m）に枠から外へ
        val two = marks(draw(c = c, span = 500, alt = 410.0, agl = 3.0, wpElev = 409.0)!!)
        assertEquals(cy + near, two.getValue(AltMarkKind.WP).y, 0.01f)
        assertEquals(cy + near + lh, two.getValue(AltMarkKind.AGL).y, 0.01f)
        // SEA: 海面のすぐ上（高度 2）は枠のすぐ下、海面のすぐ下（高度 −2）は枠のすぐ上。どちらも「SEA ▶」
        val above = marks(draw(c = c, span = 500, alt = 2.0)!!).getValue(AltMarkKind.SEA)
        assertTrue(above.pushed)
        assertEquals(cy + near, above.y, 0.01f)
        val under = marks(draw(c = c, span = 500, alt = -2.0)!!).getValue(AltMarkKind.SEA)
        assertTrue(under.pushed)
        assertEquals(cy - near, under.y, 0.01f)
        assertEquals("SEA ▶", AltTapeBuilder.markText(under))
        // 地上近く（高度 3・AGL 1・海面 3 m 下）: 下に AGL（1 m）、その下に SEA（3 m）
        val low = marks(draw(c = c, span = 500, alt = 3.0, agl = 1.0)!!)
        assertEquals(cy + near, low.getValue(AltMarkKind.AGL).y, 0.01f)
        assertEquals(cy + near + lh, low.getValue(AltMarkKind.SEA).y, 0.01f)
        // 押し出した印の行の目盛りのラベルは書かない
        val labelHh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_LABEL_SP * NavSettings().altLabelPct / 100f, m) / 2
        for ((alt, wp) in listOf(410.0 to 409.0, 455.0 to 454.0, 452.0 to 452.0)) {
            val d = draw(c = c, span = 500, alt = alt, wpElev = wp, agl = 1.0)!!
            assertTrue(d.ticks.filter { it.label != null }.none { k -> d.marks.any { kotlin.math.abs(it.y - k.labelY) < lh / 2 + labelHh } })
        }
        // 押し出した印は中央の枠にかからない
        val box = draw(c = c, span = 500, alt = 410.0, agl = 3.0, wpElev = 409.0)!!.box!!.rect
        for (e in two.values) assertTrue(e.y - lh / 2 >= box.bottom - 0.01f || e.y + lh / 2 <= box.top + 0.01f)
    }

    /** 20261212-D02: AGL の印の値は設定「AGL のマイナス」に従う（数値の欄と同じ）。20261212-D03 から「0 にする」は「0 AGL ▶」（枠のすぐ下）、「出す」は「-29 AGL ▶」（すぐ上） */
    @Test
    fun negativeAglFollowsTheSetting() {
        val zero = marks(draw(alt = 500.0, agl = -29.0)!!).getValue(AltMarkKind.AGL)
        assertEquals("0 AGL ▶", AltTapeBuilder.markText(zero))
        assertTrue(zero.pushed)
        assertEquals(cy + near, zero.y, 0.01f)
        assertEquals(HudFormat.agl(-29.0, AglNegative.ZERO).text, "${zero.value} m")
        val show = marks(draw(alt = 500.0, agl = -29.0, aglNeg = AglNegative.SHOW)!!).getValue(AltMarkKind.AGL)
        assertEquals("-29 AGL ▶", AltTapeBuilder.markText(show))
        assertTrue(show.pushed)
        assertEquals(cy - near, show.y, 0.01f)
        assertEquals(HudFormat.agl(-29.0, AglNegative.SHOW).text, "${show.value} m")
        // 丸めて 0（−0.4 m）はどちらの設定でも「0 AGL ▶」で枠のすぐ下
        for (s in AglNegative.entries) {
            val e = marks(draw(alt = 500.0, agl = -0.4, aglNeg = s)!!).getValue(AltMarkKind.AGL)
            assertEquals("0 AGL ▶", AltTapeBuilder.markText(e))
            assertEquals(cy + near, e.y, 0.01f)
        }
        // 塗りは前と同じく中央の高さで止める
        assertEquals(cy, draw(alt = 500.0, agl = -29.0, aglNeg = AglNegative.SHOW)!!.ground!!.lineY!!, 0.01f)
        // 正の AGL は設定によらず同じ
        assertEquals(marks(draw(alt = 500.0, agl = 20.0)!!), marks(draw(alt = 500.0, agl = 20.0, aglNeg = AglNegative.SHOW)!!))
    }

    /**
     * 20261214-D01: 細かい目盛り（主な目盛りの間隔の 10 等分）と間の数字（半分の所。40 と 30 の間の 35）。
     * 高度 500・幅 100（20261215-D01 から主な目盛り 20 m ごと）: 細かい目盛りは 2 m ごと、間の目盛りは 450〜550 の 10 の位が奇数の所、
     * 主な目盛りは 460〜540。テープの端の 450・550 には数字を書かない
     */
    @Test
    fun fineTicksAndMidLabels() {
        val d = draw(c = cfg { it.copy(sea = false) })!!
        // 値: y から戻す（px/m = h / 100）
        fun valueOf(t: AltTick) = Math.round(500.0 + (cy - t.y) / (h / 100.0)).toInt()
        val byKind = d.ticks.groupBy({ it.kind }, ::valueOf)
        assertEquals(listOf(460, 480, 500, 520, 540), byKind[AltTickKind.MAJOR]!!.sorted())
        assertEquals(listOf(450, 470, 490, 510, 530, 550), byKind[AltTickKind.MID]!!.sorted())
        assertEquals((450..550 step 2).filter { it % 10 != 0 }, byKind[AltTickKind.FINE]!!.sorted())
        // 間の数字は書く（中央の枠と重ならない。テープの端の 450・550 は書かない）
        assertEquals(setOf("470", "490", "510", "530"), d.ticks.filter { it.kind == AltTickKind.MID }.mapNotNull { it.label }.toSet())
        // 細かい目盛りに数字はない
        assertTrue(d.ticks.filter { it.kind == AltTickKind.FINE }.all { it.label == null })
        // 幅 50（主な目盛り 20 m）: 40 と 20 の間に 30
        val d50 = draw(alt = 37.0, span = 50, c = cfg { it.copy(sea = false) })!!
        assertTrue("30" in d50.ticks.filter { it.kind == AltTickKind.MID }.mapNotNull { it.label })
        // 幅 20（主な目盛り 5 m）: 間の目盛り 32.5・37.5 などに数字は書かない（整数でない）。35 は主な数字
        val d20 = draw(alt = 37.0, span = 20, c = cfg { it.copy(sea = false) })!!
        assertTrue(d20.ticks.filter { it.kind == AltTickKind.MID }.all { it.label == null })
        assertTrue("35" in d20.ticks.filter { it.major }.mapNotNull { it.label })
    }

    /** 詰まるときの減らし方: まず間の数字を消し、まだ詰まるなら細かい線を減らす（10 等分 → 間の目盛りだけ → なし） */
    @Test
    fun tickPlanDropsMidLabelsFirstThenFineTicks() {
        val label = 22f
        val mid = 18f
        // 余裕があれば 10 等分と間の数字
        assertEquals(AltTickPlan(10, true), AltTapeBuilder.tickPlan(300f, label, mid, 1f))
        // 間の数字が収まらない（半分 20 < 20 + 2）: 間の数字だけ消す（細かい線は 4 px ごとなのでそのまま）
        assertEquals(AltTickPlan(10, false), AltTapeBuilder.tickPlan(40f, label, mid, 1f))
        // 細かい線が 4 px より詰まる: 間の目盛りだけ（間の数字は出さない）
        assertEquals(AltTickPlan(2, false), AltTapeBuilder.tickPlan(39f, 1f, 1f, 1f))
        // 間の目盛りも詰まる: 主な目盛りだけ
        assertEquals(AltTickPlan(1, false), AltTapeBuilder.tickPlan(7f, 1f, 1f, 1f))
        // 間の数字は、細かい線を減らすときには必ず出さない
        for (px in (1..400).map { it.toFloat() }) {
            val p = AltTapeBuilder.tickPlan(px, 1f, 1f, 1f)
            if (p.fineDiv != Tuning.ALT_TAPE_FINE_DIVS.first()) assertFalse("px $px", p.midLabels)
        }
    }

    /**
     * どの幅・文字の大きさ・テープの高さでも、目盛りの数字（主な数字・間の数字）どうしが重ならない。
     * 細かい目盛りの間隔は ALT_TAPE_FINE_MIN_GAP_DP 以上
     */
    @Test
    fun tickLabelsNeverOverlap() {
        var midShown = 0
        var midDropped = 0
        for (span in AltTape.SPAN_CHOICES_M) for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) for (bandBottom in listOf(0f, 700f, 1000f, 1120f, 1170f)) {
            for (alt in listOf(0.0, 7.0, 123.4, 500.0, 1999.0)) {
                val st0 = settings(cfg { it.copy(sea = false) }).copy(altLabelPct = pct)
                val st = NavState(
                    fix = f, noFix = false, settings = st0, rangeM = 1000.0, altM = alt, verticalSpeedMpm = 0.0, altTape = AltTapeState(span, null, null),
                )
                val d = HudSceneBuilder.build(st, rect, m, HudInsets(), listOf(0f..bandBottom)).altTape ?: continue
                val labelSp = Tuning.ALT_TAPE_LABEL_SP * pct / 100f
                fun hh(t: AltTick) = HudSceneBuilder.lineHeight(if (t.kind == AltTickKind.MID) labelSp * Tuning.ALT_TAPE_MID_LABEL_SCALE else labelSp, m) / 2
                val labeled = d.ticks.filter { it.label != null }.sortedBy { it.labelY }
                for ((a, b) in labeled.zipWithNext()) {
                    assertTrue("span $span pct $pct band $bandBottom alt $alt: ${a.label} ${b.label}", b.labelY - a.labelY >= hh(a) + hh(b) - 0.01f)
                }
                // 数字はテープの上下の端の中
                for (t in labeled) assertTrue(t.labelY - hh(t) >= d.frame.top - 0.01f && t.labelY + hh(t) <= d.frame.bottom + 0.01f)
                // 細かい目盛りを含めた線の間隔
                val ys = d.ticks.map { it.y }.sorted()
                val inner = ys.filter { it > d.frame.top + 0.5f && it < d.frame.bottom - 0.5f }
                for ((a, b) in inner.zipWithNext()) assertTrue("span $span pct $pct band $bandBottom", b - a >= Tuning.ALT_TAPE_FINE_MIN_GAP_DP - 0.01f)
                if (d.ticks.any { it.kind == AltTickKind.MID && it.label != null }) midShown++
                if (d.ticks.none { it.kind == AltTickKind.MID && it.label != null }) midDropped++
            }
        }
        // 両方の場合を通っている（低いテープ・大きな文字では間の数字を出さない）
        assertTrue("shown $midShown dropped $midDropped", midShown > 0 && midDropped > 0)
    }
}

/** 標高のデータの代わり（テスト用） */
private typealias TerrainLookupFn = (Double, Double) -> Int?
