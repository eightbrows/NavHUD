package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261215-D01: 高度の目盛りの数字の置き方。
 * - 主な目盛りの刻みは、中央の枠に隠れる数字を除いて主な数字がいつも 2 つ以上見えるように選ぶ（labelStepM）。
 * - 数字は目盛りの高さに書き、いちばん上の数字の上・いちばん下の数字の下にテープの端との余裕（細かい目盛り 1 つ分。2dp 以上）を取る。
 * - 数字どうし・数字と中央の枠は重ならない。
 * テープの高さ（dp）・幅（手動の幅の選べる値全部）・文字の大きさ（選べる値全部）・高度（刻みの中の 40 か所）で確かめる
 */
class AltTapeTicksTest {

    private val f = Fix(
        timeMs = 1_800_000_000_000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f,
        bearingAccDeg = 5f, mslAltM = 500.0,
    )

    /** テープの高さ heightDp・密度 d・幅 span・文字 pct% で、高度 alt の描くもの（印は出さない） */
    private fun draw(span: Int, alt: Double, heightDp: Float, pct: Int, d: Float): AltTapeDraw? {
        val m = HudMetrics().scaled(d)
        val rect = HudRect(0f, 0f, 400f * d, (heightDp + 2 * Tuning.ALT_TAPE_END_GAP_DP) * d)
        val c = AltTapeConfig.CAR.copy(on = true, auto = false, spanM = span, sea = false, ground = false, wpMark = false)
        val st = NavState(
            fix = f, noFix = false, settings = NavSettings().editPreset { it.copy(altTape = c) }.copy(altLabelPct = pct), rangeM = 1000.0,
            altM = alt, verticalSpeedMpm = 0.0, altTape = AltTapeState(span, null, null),
        )
        return HudSceneBuilder.build(st, rect, m, HudInsets(), emptyList()).altTape
    }

    private fun labelHh(pct: Int, d: Float) = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_LABEL_SP * pct / 100f, HudMetrics().scaled(d)) / 2
    private fun boxHh(d: Float) = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_VALUE_SP, HudMetrics().scaled(d)) / 2 + Tuning.ALT_TAPE_BOX_PAD_DP * d

    /** その組で、選んだ刻みが「主な数字が 2 つ以上」を満たせるか（満たせない組は、テープが低い・文字が大きい） */
    private fun fits(span: Int, heightPx: Float, pct: Int, d: Float): Boolean {
        val hh = labelHh(pct, d)
        val step = AltTapeBuilder.labelStepM(span, heightPx, hh, boxHh(d), d)
        val px = step * heightPx / span
        return px <= AltTapeBuilder.labelReach(heightPx, px, hh, boxHh(d), d)
    }

    private val heightsDp = listOf(100f, 140f, 180f, 220f, 260f, 320f, 400f, 520f)

    @Test
    fun atLeastTwoMajorLabelsWhereTheStepFits() {
        val d = 2f
        var checked = 0
        val failing = sortedSetOf<String>()
        for (span in AltTape.MANUAL_SPAN_CHOICES_M) for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) for (hDp in heightsDp) {
            val ok = fits(span, hDp * d, pct, d)
            if (!ok) failing += "${hDp.toInt()}dp ${pct}% ${span}m"
            for (i in 0 until 40) {
                val alt = 1000.0 + span * i / 40.0 + 0.013
                val t = draw(span, alt, hDp, pct, d) ?: continue
                val majors = t.ticks.count { it.major && it.label != null }
                if (ok) {
                    assertTrue("span $span pct $pct h $hDp alt $alt: $majors", majors >= 2)
                    checked++
                }
            }
        }
        println("満たせない組（テープの高さ・文字の大きさ・幅）: ${failing.size}")
        failing.forEach(::println)
        assertTrue(checked > 10000)
        // ふつうのテープの高さ（220dp 以上）では、どの幅・文字の大きさでも満たせる
        assertTrue(failing.toString(), failing.none { it.substringBefore("dp").toInt() >= 220 })
    }

    @Test
    fun labelsSitOnTheirTicksWithMarginsAndNeverOverlap() {
        val d = 2.75f
        for (span in AltTape.MANUAL_SPAN_CHOICES_M) for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) for (hDp in heightsDp) for (i in 0 until 20) {
            val alt = -30.0 + span * i / 20.0 + 0.007
            val t = draw(span, alt, hDp, pct, d) ?: continue
            val box = t.box!!.rect
            val labelSp = t.labelSp
            fun hh(k: AltTick) = HudSceneBuilder.lineHeight(if (k.kind == AltTickKind.MID) labelSp * Tuning.ALT_TAPE_MID_LABEL_SCALE else labelSp, HudMetrics().scaled(d)) / 2
            val majorsY = t.ticks.filter { it.major }.map { it.y }.sorted()
            val stepPx = majorsY.zipWithNext { a, b -> b - a }.minOrNull() ?: continue
            val margin = AltTapeBuilder.endMargin(stepPx, d)
            val labels = t.ticks.filter { it.label != null }.sortedBy { it.labelY }
            val at = "span $span pct $pct h $hDp alt $alt"
            for (k in labels) {
                // 目盛りの高さに書く（ずらさない）
                assertEquals(at, k.y, k.labelY, 0.01f)
                // テープの端との余裕
                assertTrue("$at ${k.label}", k.labelY - hh(k) >= t.frame.top + margin - 0.02f)
                assertTrue("$at ${k.label}", k.labelY + hh(k) <= t.frame.bottom - margin + 0.02f)
                assertTrue(margin >= Tuning.ALT_TAPE_LABEL_END_MIN_DP * d - 0.01f)
                // 中央の枠と重ならない
                assertTrue("$at ${k.label}", k.labelY + hh(k) <= box.top + 0.02f || k.labelY - hh(k) >= box.bottom - 0.02f)
            }
            // 数字どうしは重ならない
            for ((a, b) in labels.zipWithNext()) assertTrue("$at ${a.label} ${b.label}", b.labelY - a.labelY >= hh(a) + hh(b) - 0.02f)
        }
    }

    @Test
    fun stepChoice() {
        // 刻みの元は幅 ÷ 3 以上の 1・2・5 の値。幅の半分の刻み（20 → 10・100 → 50 など）では、中央の枠のそばにしか数字が来ない高さがあるので小さくする
        val d = 1f
        val hh = labelHh(130, d)
        val bh = boxHh(d)
        // テープの高さ 800dp: 幅の 0.4 倍の刻み（50 → 20 など）はそのまま、0.5 倍（100 → 50 など）は 1 段小さく
        assertEquals(20, AltTapeBuilder.labelStepM(100, 800f, hh, bh, d))
        assertEquals(5, AltTapeBuilder.labelStepM(20, 800f, hh, bh, d))
        assertEquals(2, AltTapeBuilder.labelStepM(10, 800f, hh, bh, d))
        assertEquals(20, AltTapeBuilder.labelStepM(50, 800f, hh, bh, d))
        assertEquals(200, AltTapeBuilder.labelStepM(500, 800f, hh, bh, d))
        assertEquals(2000, AltTapeBuilder.labelStepM(5000, 800f, hh, bh, d))
        // 400dp では 0.4 倍の刻みも端の余裕と枠で足りないので 1 段小さく（50 → 10）
        assertEquals(10, AltTapeBuilder.labelStepM(50, 400f, hh, bh, d))
        // 低いテープでは数字が重ならない刻みまでしか小さくしない
        for (h in listOf(80f, 100f, 122f, 140f)) for (span in AltTape.MANUAL_SPAN_CHOICES_M) {
            val low = AltTapeBuilder.labelStepM(span, h, hh, bh, d)
            assertTrue("$span $h $low", low * h / span >= 2 * hh - 1e-3f || low == AltTapeBuilder.baseStepM(span))
        }
        // 刻みは幅によらず 1・2・5 の値
        for (span in AltTape.MANUAL_SPAN_CHOICES_M) for (h in 100..800 step 20) {
            val s = AltTapeBuilder.labelStepM(span, h.toFloat(), hh, bh, d)
            var p = 1
            while (p * 10 <= s) p *= 10
            assertTrue("$span $h $s", s / p in setOf(1, 2, 5) && s % p == 0)
            assertTrue(s <= AltTapeBuilder.baseStepM(span))
        }
    }

    /** レポートの表: 幅と文字の大きさごとに、主な数字が 2 つ以上見えるテープの高さの下限 [dp]（調べるだけ） */
    @Test
    fun minimumHeights() {
        val d = 1f
        for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) {
            val row = AltTape.MANUAL_SPAN_CHOICES_M.map { span -> (80..600).firstOrNull { h -> (h..600).all { fits(span, it.toFloat(), pct, d) } } }
            println("MINH ${pct}% " + row.joinToString(" "))
            assertTrue(row.all { it != null && it < 220 })
        }
        // 幅 10 m の数字は整数（刻み 5 m の間の 2.5 m のような整数でない間の数字は書かない）
        for (hDp in heightsDp) for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) {
            val t = draw(10, 500.3, hDp, pct, 2f) ?: continue
            assertTrue(t.ticks.filter { it.label != null }.all { it.label!!.toIntOrNull() != null })
        }
    }
}
