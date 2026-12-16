package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TrackColor
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 軌跡の線の太さ（20261216-D03。D04 から 2 つ）: 読み込んだ軌跡の太さ（trackWidthPct）は全体の線に、通った跡の太さ（trailWidthPct）は
 * 再生済みの部分と LIVE の軌跡に、それぞれの今の太さを元に効く。初期値（100%）は今までの太さ。線の形（実線）・色の種類（Ink）は変えない。
 * 色（trackColor・trailColor）は描く色だけで、HudScene は同じ
 */
class TrackLineWidthTest {

    private val rect = HudRect(0f, 0f, 720f, 1200f)
    private val pts = (0..10).map { TrackPoint(TestGeo.lat(it * 50.0 - 250.0), TestGeo.lon(0.0), 1_000L * it) }

    private fun state(kind: SourceKind, s: NavSettings) = NavState(
        nowMs = 5_000, fix = fixAt(5_000), noFix = false, fixStatus = FixStatus.FIX, heading = Heading(0f, HeadingSrc.GPS),
        sourceKind = kind, settings = s, rangeM = 2_000.0,
        liveTrail = if (kind == SourceKind.LIVE) pts else emptyList(), replayTrack = if (kind == SourceKind.REPLAY) pts else emptyList(),
    )

    private fun trails(kind: SourceKind, s: NavSettings) = HudSceneBuilder.build(state(kind, s), rect, HudMetrics()).trails

    @Test
    fun widthFactorsOnTrackAndTrail() {
        for (tp in NavSettings.TRACK_WIDTH_CHOICES_PCT) for (dp in NavSettings.TRACK_WIDTH_CHOICES_PCT) {
            val s = NavSettings(trackWidthPct = tp, trailWidthPct = dp)
            val kt = tp / 100f
            val kd = dp / 100f
            val replay = trails(SourceKind.REPLAY, s)
            assertEquals(listOf(Ink.TRACK, Ink.TRACK_DONE), replay.map { it.ink })
            assertEquals(Tuning.TRACK_LINE_DP * kt, replay[0].widthDp, 1e-6f)
            assertEquals(Tuning.TRACK_DONE_LINE_DP * kd, replay[1].widthDp, 1e-6f)
            val live = trails(SourceKind.LIVE, s)
            assertEquals(listOf(Ink.TRACK_DONE), live.map { it.ink })
            assertEquals(Tuning.LIVE_TRAIL_LINE_DP * kd, live[0].widthDp, 1e-6f)
            // 形は実線のまま
            assertEquals(setOf(LineDash.SOLID), (replay + live).map { it.dash }.toSet())
        }
        // 初期値: 読み込んだ軌跡はちょうど今までの太さ（1 dp）、通った跡は 150%（20261216-D11 に実機の設定にした。前は 2・1.5 dp）
        assertEquals(listOf(1f, 3f), trails(SourceKind.REPLAY, NavSettings()).map { it.widthDp })
        assertEquals(listOf(2.25f), trails(SourceKind.LIVE, NavSettings()).map { it.widthDp })
    }

    @Test
    fun colorDoesNotChangeTheScene() {
        for (kind in SourceKind.entries) {
            val before = HudSceneBuilder.build(state(kind, NavSettings()), rect, HudMetrics())
            for (c in TrackColor.entries) {
                assertEquals("$kind $c", before, HudSceneBuilder.build(state(kind, NavSettings(trailColor = c)), rect, HudMetrics()))
                assertEquals("$kind $c", before, HudSceneBuilder.build(state(kind, NavSettings(trackColor = c)), rect, HudMetrics()))
            }
        }
    }
}
