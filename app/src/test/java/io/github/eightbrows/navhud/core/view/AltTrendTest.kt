package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 高度の目盛りの数字の上下の記号（20261214-D03）: 上昇中は主な目盛りの数字の上に ▲、下降中は下に ▼。間の数字には付けない。
 * V/S がほぼ 0（±10 m/min 未満）・NO FIX では出さない。記号が中央の枠・印・ほかの数字・テープの端の外にかかる数字には付けない
 */
class AltTrendTest {

    private val m = HudMetrics()
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val reserved = HudInsets(top = 211f, right = 102f, bottom = 130f, rightSpan = 900f..1100f)
    private val numberBands = listOf(50f..211f)
    private val f = Fix(timeMs = 1_800_000_000_000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, mslAltM = 500.0)

    private fun state(
        alt: Double, vsMpm: Double?, span: Int = 500, label: Int = 130, mark: Int = 100, agl: Double? = null, wp: Double? = null, noFix: Boolean = false,
    ) = NavState(
        fix = f, noFix = noFix, rangeM = 1000.0, altM = alt, aglM = agl, verticalSpeedMpm = vsMpm,
        settings = NavSettings(altLabelPct = label, altMarkPct = mark).editPreset { it.copy(altTape = AltTapeConfig.CAR.copy(on = true)) },
        altTape = AltTapeState(span, agl?.let { alt - it }, wp),
    )

    private fun draw(st: NavState) = HudSceneBuilder.build(st, rect, m, reserved, numberBands).altTape!!

    /** 記号の箱（描く側と同じ: 印の文字の大きさの 1 文字・1 行） */
    private fun AltTapeDraw.box(g: AltTrend): HudRect {
        val hw = HudSceneBuilder.textBlockBox(listOf(g.glyph.glyph), P(0f, 0f), markSp, m).hw
        val hh = HudSceneBuilder.lineHeight(markSp, m) / 2
        return HudRect(g.x - hw, g.y - hh, g.x + hw, g.y + hh)
    }

    /** 目盛りの数字の箱 */
    private fun AltTapeDraw.labelBox(k: AltTick): HudRect {
        val sp = if (k.kind == AltTickKind.MID) labelSp * Tuning.ALT_TAPE_MID_LABEL_SCALE else labelSp
        val b = HudSceneBuilder.textBlockBox(listOf(k.label!!), P(0f, 0f), sp, m)
        return HudRect(labelRight - 2 * b.hw, k.labelY - b.hh, labelRight, k.labelY + b.hh)
    }

    /** 記号が付いた数字（真上か真下の主な目盛りの数字） */
    private fun AltTapeDraw.owner(g: AltTrend): AltTick = ticks.filter { it.label != null }.single { k ->
        val b = labelBox(k)
        abs((b.left + b.right) / 2 - g.x) < 0.01f && (abs(b.top - box(g).bottom) < 0.01f || abs(b.bottom - box(g).top) < 0.01f)
    }

    @Test
    fun climbingPutsUpTrianglesAboveMajorNumbers() {
        val t = draw(state(1100.0, vsMpm = 120.0))
        assertTrue(t.trends.isNotEmpty())
        for (g in t.trends) {
            assertEquals(AltMarkArrow.UP, g.glyph)
            val k = t.owner(g)
            assertEquals(AltTickKind.MAJOR, k.kind)
            // 数字の上（画面の y は下が大きい）
            assertTrue(g.y < k.labelY)
        }
    }

    @Test
    fun descendingPutsDownTrianglesBelowMajorNumbers() {
        val t = draw(state(1100.0, vsMpm = -40.0))
        assertTrue(t.trends.isNotEmpty())
        for (g in t.trends) {
            assertEquals(AltMarkArrow.DOWN, g.glyph)
            val k = t.owner(g)
            assertEquals(AltTickKind.MAJOR, k.kind)
            assertTrue(g.y > k.labelY)
        }
    }

    @Test
    fun levelOrNoFixShowsNothing() {
        assertEquals(10.0, Tuning.ALT_TAPE_TREND_MIN_MPM, 0.0)
        for (vs in listOf(0.0, 9.9, -9.9, 5.0)) assertEquals("vs=$vs", emptyList<AltTrend>(), draw(state(1100.0, vs)).trends)
        assertEquals(emptyList<AltTrend>(), draw(state(1100.0, null)).trends)
        // ±10 m/min からは出す
        assertTrue(draw(state(1100.0, 10.0)).trends.all { it.glyph == AltMarkArrow.UP } && draw(state(1100.0, 10.0)).trends.isNotEmpty())
        assertTrue(draw(state(1100.0, -10.0)).trends.all { it.glyph == AltMarkArrow.DOWN } && draw(state(1100.0, -10.0)).trends.isNotEmpty())
        // NO FIX はテープだけ
        assertEquals(emptyList<AltTrend>(), draw(state(1100.0, 300.0, noFix = true)).trends)
    }

    /** 記号の大きさは印の記号と同じ（印の文字の大きさの設定に合わせる） */
    @Test
    fun sizeFollowsTheMarkSetting() {
        for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) {
            val t = draw(state(1100.0, 120.0, mark = pct))
            assertEquals(Tuning.ALT_TAPE_MARK_SP * pct / 100f, t.markSp, 1e-4f)
        }
    }

    @Test
    fun trianglesNeverOverlapTheBoxMarksOrOtherNumbers() {
        var shown = 0
        var hidden = 0
        for (span in listOf(100, 200, 500, 1000, 2000)) for (label in listOf(80, 130, 150)) for (mark in listOf(80, 100, 150))
            for (alt in listOf(3.0, 47.0, 480.0, 1100.0, 1123.0, 2510.0)) for (vs in listOf(-300.0, -40.0, 40.0, 300.0))
                for (marks in listOf(false, true)) {
                    val st = state(alt, vs, span = span, label = label, mark = mark, agl = if (marks) 80.0 else null, wp = if (marks) alt + span * 0.3 else null)
                    val t = draw(st)
                    val what = "span=$span label=$label mark=$mark alt=$alt vs=$vs marks=$marks"
                    val labels = t.ticks.filter { it.label != null }
                    val markBoxes = AltTapeBuilder.markBoxes(t, m)
                    for (g in t.trends) {
                        val r = t.box(g)
                        val own = t.owner(g)
                        assertEquals(what, if (vs > 0) AltMarkArrow.UP else AltMarkArrow.DOWN, g.glyph)
                        assertTrue(what, r.top >= t.frame.top - 0.5f && r.bottom <= t.frame.bottom + 0.5f)
                        assertTrue(what, t.box?.rect?.overlaps(r) != true)
                        assertTrue(what, markBoxes.none(r::overlaps))
                        assertTrue(what, labels.filter { it !== own }.none { t.labelBox(it).overlaps(r) })
                    }
                    val majors = labels.count { it.kind == AltTickKind.MAJOR }
                    shown += t.trends.size
                    hidden += majors - t.trends.size
                    // 主な数字ごとに 1 つまで
                    assertTrue(what, t.trends.size <= majors)
                }
        // 付く場面も、かかるので付けない場面もある
        assertTrue("shown=$shown hidden=$hidden", shown > 100 && hidden > 10)
    }
}
