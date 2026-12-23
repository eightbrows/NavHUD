package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudViewport
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.time.ZoneId
import java.util.Locale

/**
 * 調べ用: 記録の道の上に WP を等間隔に置いて流し、WP に近づいて縮尺が変わったときの残りの距離を書き出す（app/build/auto_range_near/）。
 * 前の版の木で同じテストを動かして、ファイルを比べる。組: 移動のプリセット × ARC / North Up × LIVE / REPLAY の画面の大きさ。
 * - changes.tsv: 縮尺が変わった所（秒・WP の番号・残り・GS・変わる前と後の R1）
 * - summary.tsv: 変わった回数・行き戻り（同じ WP に向かう間に、詳細にした後で広域にした回数。巡航時の広域拡張によるものは別に数える）・
 *   WP が今の縮尺の距離（R1 の 2 倍）以内なのに判定の枠の外にいた秒数
 */
@Category(StudyTest::class)
class AutoRangeNearSampleTest {
    private class Case(val mode: TravelMode, val path: String, val spacingM: Double)

    private val cases = listOf(
        Case(TravelMode.CAR, SampleTrack.PATH, 2_500.0),
        Case(TravelMode.AIR, SampleTrack.PATH, 10_000.0),
        Case(TravelMode.WALK, "sample/walk/session_20261122_121430/track.csv", 300.0),
    )

    private fun load(path: String): List<Fix> {
        val f = listOf(File(path), File("../$path")).firstOrNull { it.exists() }
        assumeTrue("記録がないためスキップ: $path", f != null)
        return f!!.inputStream().use { TrackCsv.parse(it) }.fixes
    }

    /** 記録の道のりで spacingM ごとの点に WP を置く */
    private fun place(fixes: List<Fix>, spacingM: Double): List<Waypoint> {
        val out = mutableListOf<Waypoint>()
        var run = 0.0
        for ((a, b) in fixes.zipWithNext()) {
            run += Geo.distanceM(a.lat, a.lon, b.lat, b.lon)
            if (run >= spacingM * (out.size + 1)) out += Waypoint("W${out.size + 1}", b.lat, b.lon)
        }
        return out
    }

    @Test
    fun dumpChanges() {
        val dir = File("build/auto_range_near").apply { mkdirs() }
        val changes = StringBuilder("preset\tview\tscreen\tsec\twp\tdist_m\tgs_kmh\tfrom_r1\tto_r1\n")
        val summary = StringBuilder("preset\tview\tscreen\twps\tchanges\tback\tback_widen\toutside_sec\n")
        for (c in cases) {
            val fixes = load(c.path)
            val wps = place(fixes, c.spacingM)
            for (d in DisplayMode.entries) for ((screen, insets) in listOf("LIVE" to MeasuredScreen.LIVE, "REPLAY" to MeasuredScreen.REPLAY)) {
                val s = NavSettings(displayMode = d).selectTravelMode(c.mode)
                val vp = HudViewport(MeasuredScreen.RECT, HudMetrics().scaled(MeasuredScreen.DENSITY), insets)
                val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
                e.setWaypoints(wps)
                e.setViewport(vp)
                val id = "${c.mode}\t$d\t$screen"
                val t0 = fixes.first().timeMs
                val maxM = s.activePreset.autoMaxRangeKm * 1000 + 1e-6
                var last = e.state.rangeM
                var n = 0
                var back = 0
                var backWiden = 0
                var outsideMs = 0L
                var narrowedWp: Int? = null
                var prevT: Long? = null
                fun see(t: Long, f: Fix) {
                    val st = e.state
                    val wp = st.nextWpIndex
                    val dist = st.nextWpDistanceM
                    if (st.rangeM != last) {
                        n++
                        changes.append("$id\t${(t - t0) / 1000}\t${wp?.plus(1) ?: "-"}\t${dist?.let { "%.1f".format(Locale.US, it) } ?: "-"}\t")
                            .append("%.0f".format(Locale.US, (f.speedMps ?: 0f) * 3.6)).append("\t${(last / 2).toInt()}\t${(st.rangeM / 2).toInt()}\n")
                        if (st.rangeM < last) narrowedWp = wp else if (wp != null && wp == narrowedWp) { if (st.rangeM > maxM) backWiden++ else back++ }
                        last = st.rangeM
                    }
                    if (wp != null && dist != null && dist <= st.rangeM) {
                        val to = Geo.toEN(f.lat, f.lon, wps[wp].lat, wps[wp].lon)
                        if (!vp.fits(st.rangeM, to, st.heading.deg?.toDouble(), s)) prevT?.let { outsideMs += t - it }
                    }
                    prevT = t
                }
                var prev: Fix? = null
                for (f in fixes) {
                    prev?.let { p -> var t = p.timeMs + 1_000; while (t < f.timeMs) { e.onTick(t); see(t, p); t += 1_000 } }
                    e.onFix(f, f.timeMs)
                    see(f.timeMs, f)
                    prev = f
                }
                assertTrue(id, n > 0)
                summary.append("$id\t${wps.size}\t$n\t$back\t$backWiden\t${outsideMs / 1000}\n")
            }
        }
        File(dir, "changes.tsv").writeText(changes.toString())
        File(dir, "summary.tsv").writeText(summary.toString())
    }
}
