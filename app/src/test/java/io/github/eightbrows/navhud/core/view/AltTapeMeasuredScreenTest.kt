package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D09: 高度の表示の目盛りの数字が、測り直した画面（MeasuredScreen。NavHUD_Shots のメイン画面）で 2 つ以上見える。
 * プリセットの初期値 3 つ（自動車・歩行・航空機）× 幅の全部 × 文字の大きさの全部 × 海面の ON / OFF × 高度 × LIVE / REPLAY
 */
class AltTapeMeasuredScreenTest {

    private val m = HudMetrics().scaled(MeasuredScreen.DENSITY)
    private val fix = Fix(timeMs = 1_800_000_000_000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, bearingAccDeg = 5f, mslAltM = 500.0)

    @Test
    fun atLeastTwoTickLabelsOnTheMeasuredScreen() {
        val few = mutableListOf<String>()
        var cases = 0
        var minLabels = Int.MAX_VALUE
        for ((preset, base) in listOf("CAR" to AltTapeConfig.CAR, "WALK" to AltTapeConfig.WALK, "AIR" to AltTapeConfig.AIR)) {
            for (sea in listOf(true, false)) for (span in AltTape.SPAN_CHOICES_M) for (pct in NavSettings.ALT_TEXT_CHOICES_PCT) {
                for (alt in listOf(0.0, 3.0, 123.4, 500.0, 1_999.0, 3_776.0)) for ((screen, reserved) in listOf("LIVE" to MeasuredScreen.LIVE, "REPLAY" to MeasuredScreen.REPLAY)) {
                    val c = base.copy(on = true, sea = sea)
                    val st = NavState(
                        fix = fix, noFix = false, settings = NavSettings().editPreset { it.copy(altTape = c) }.copy(altLabelPct = pct),
                        rangeM = 1_000.0, altM = alt, aglM = 50.0, verticalSpeedMpm = 0.0, altTape = AltTapeState(span, alt - 50.0, null),
                    )
                    val scene = HudSceneBuilder.build(
                        st, MeasuredScreen.RECT, m, reserved, listOf(MeasuredScreen.NUMBER_BAND), buttonBoxes = listOf(MeasuredScreen.SIDE_COLUMN),
                    )
                    val tape = scene.altTape
                    val n = tape?.ticks?.count { it.label != null } ?: 0
                    cases++
                    minLabels = minOf(minLabels, n)
                    if (n < 2) few += "$preset sea=$sea span=$span pct=$pct alt=$alt $screen: ${if (tape == null) "テープなし" else "$n"}"
                }
            }
        }
        println("alt tape on the measured screen: $cases cases, fewest labels $minLabels")
        assertTrue("目盛りの数字が 2 つより少ない場面 ${few.size}/$cases:\n" + few.take(40).joinToString("\n"), few.isEmpty())
    }
}
