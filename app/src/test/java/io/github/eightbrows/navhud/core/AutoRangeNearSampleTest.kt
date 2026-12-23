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
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.P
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
 * - changes.tsv: 縮尺が変わった所（秒・WP の番号・残り・GS・変わる前と後の R1・進む向きから見た WP の向き・詳細にした条件・
 *   変わった直後に WP の印がボタンの列の裏か・WP の印から画面のいちばん近い端まで（数値の下・左右・下。外なら負）の dp）。
 *   条件: fit = 1 段詳細に入る、near = 近さの条件だけ、other = ほか
 * - summary.tsv: 変わった回数・行き戻り（同じ WP に向かう間に、詳細にした後で広域にした回数。巡航時の広域拡張によるものは別に数える）・
 *   その WP に向けて詳細にした後、通過する前に、WP の印の中心が画面の外・縁の余白（edgeInset）の枠の外にいた秒数・
 *   近さの条件だけで詳細にした回数・その WP に向けて初めて詳細にしてから通過するまでの秒数と、そのうち WP の印が左の列・右の操作列の裏にあった秒数
 * - outside.tsv: その WP に向けて詳細にした後、通過する前に画面の外に出た場面（始めの秒・続いた秒・WP・残り・GS・R1・向き・いちばん外の dp）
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

    /** 左の列: REPLAY は数値の下端から WP ボタン列の上端まで。LIVE は上の 2 つのボタンだけ */
    private fun leftColumn(screen: String): HudRect {
        val top = MeasuredScreen.LIVE.top
        val live = (2 * Tuning.TRACK_BUTTON_HEIGHT_DP + Tuning.SIDE_BUTTON_GAP_DP + 2 * Tuning.SIDE_COLUMN_PADDING_V_DP) * MeasuredScreen.DENSITY
        return HudRect(16f, top, MeasuredScreen.REPLAY.left, if (screen == "REPLAY") MeasuredScreen.RECT.bottom - MeasuredScreen.REPLAY.bottom else top + live)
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
        val changes = StringBuilder("preset\tview\tscreen\tsec\twp\tdist_m\tgs_kmh\tfrom_r1\tto_r1\trel_deg\tby\tbehind\tedge_dp\n")
        val summary = StringBuilder("preset\tview\tscreen\twps\tchanges\tback\tback_widen\tout_screen_sec\tout_inset_sec\tnear_only\tto_pass_sec\tbehind_left_sec\tbehind_right_sec\n")
        val outside = StringBuilder("preset\tview\tscreen\tsec\tlast_sec\twp\tdist_m\tgs_kmh\tr1\trel_deg\tworst_dp\n")
        for (c in cases) {
            val fixes = load(c.path)
            val wps = place(fixes, c.spacingM)
            for (d in DisplayMode.entries) for ((screen, insets) in listOf("LIVE" to MeasuredScreen.LIVE, "REPLAY" to MeasuredScreen.REPLAY)) {
                val s = NavSettings(displayMode = d).selectTravelMode(c.mode)
                val m = HudMetrics().scaled(MeasuredScreen.DENSITY)
                val rect = MeasuredScreen.RECT
                val vp = HudViewport(rect, m, insets)
                val screenFrame = HudRect(rect.left, rect.top + insets.top, rect.right, rect.bottom)
                val insetFrame = screenFrame.inset(m.edgeInset)
                /** 画面のいちばん近い端まで [dp]（外なら負） */
                fun edgeDp(p: P) = minOf(p.x - screenFrame.left, screenFrame.right - p.x, p.y - screenFrame.top, screenFrame.bottom - p.y) / m.density
                val left = leftColumn(screen)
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
                var outScreenMs = 0L
                var outInsetMs = 0L
                /** 画面の外に出ている場面: 始めの時刻・始めの行・いちばん外の dp */
                var out: Triple<Long, String, Float>? = null
                var nearOnly = 0
                var toPassMs = 0L
                var leftMs = 0L
                var rightMs = 0L
                /** その WP に向けて初めて詳細にしてから通過するまでの WP（番号 → 前の距離）。通過: 次の WP が変わったあと、離れ始めた時 */
                val towards = mutableMapOf<Int, Double>()
                val narrowed = mutableSetOf<Int>()
                var narrowedWp: Int? = null
                var prevT: Long? = null
                fun see(t: Long, f: Fix) {
                    val st = e.state
                    val wp = st.nextWpIndex
                    val dist = st.nextWpDistanceM
                    val heading = st.heading.deg?.toDouble()
                    fun at(k: Int): P = HudSceneBuilder.projection(s, rect, HudSceneBuilder.avoidFrame(rect, insets), st.rangeM, heading, m)
                        .toScreen(Geo.toEN(f.lat, f.lon, wps[k].lat, wps[k].lon))
                    fun behind(p: P): String = if (left.contains(p)) "left" else if (MeasuredScreen.SIDE_COLUMN.contains(p)) "right" else "-"
                    if (st.rangeM != last) {
                        val by = when {
                            wp == null || dist == null || st.rangeM > last -> "-"
                            vp.fits(st.rangeM, Geo.toEN(f.lat, f.lon, wps[wp].lat, wps[wp].lon), heading, s, 1.0 / Tuning.AUTO_ZOOM_IN_FIT_RATIO) -> "fit"
                            dist <= Tuning.AUTO_ZOOM_IN_NEAR_RATIO * st.rangeM / 2 -> "near"
                            else -> "other"
                        }
                        if (by == "near") nearOnly++
                        if (wp != null && st.rangeM < last && narrowed.add(wp)) towards[wp] = Double.MAX_VALUE
                        val rel = if (wp != null && heading != null) Geo.angleDiff(heading, Geo.bearingDeg(f.lat, f.lon, wps[wp].lat, wps[wp].lon)) else null
                        n++
                        changes.append("$id\t${(t - t0) / 1000}\t${wp?.plus(1) ?: "-"}\t${dist?.let { "%.1f".format(Locale.US, it) } ?: "-"}\t")
                            .append("%.0f".format(Locale.US, (f.speedMps ?: 0f) * 3.6)).append("\t${(last / 2).toInt()}\t${(st.rangeM / 2).toInt()}\t${rel?.let { "%.0f".format(Locale.US, it) } ?: "-"}\t$by\t${wp?.let { behind(at(it)) } ?: "-"}\t${wp?.let { "%.0f".format(Locale.US, edgeDp(at(it))) } ?: "-"}\n")
                        if (st.rangeM < last) narrowedWp = wp else if (wp != null && wp == narrowedWp) { if (st.rangeM > maxM) backWiden++ else back++ }
                        last = st.rangeM
                    }
                    val p = if (wp != null && wp == narrowedWp) at(wp) else null
                    if (p != null) prevT?.let { if (!screenFrame.contains(p)) outScreenMs += t - it; if (!insetFrame.contains(p)) outInsetMs += t - it }
                    if (p != null && !screenFrame.contains(p)) {
                        val rel = heading?.let { h -> Geo.angleDiff(h, Geo.bearingDeg(f.lat, f.lon, wps[wp!!].lat, wps[wp].lon)) }
                        val o = out ?: Triple(t, "${wp!! + 1}\t${"%.0f".format(Locale.US, dist)}\t${"%.0f".format(Locale.US, (f.speedMps ?: 0f) * 3.6)}\t${(st.rangeM / 2).toInt()}\t${rel?.let { "%.0f".format(Locale.US, it) } ?: "-"}", 0f)
                        out = o.copy(third = minOf(o.third, edgeDp(p)))
                    } else {
                        out?.let { (from, row, worst) -> outside.append("$id\t${(from - t0) / 1000}\t${(t - from) / 1000}\t$row\t${"%.0f".format(Locale.US, worst)}\n") }
                        out = null
                    }
                    for ((k, before) in towards.toMap()) {
                        val d = Geo.distanceM(f.lat, f.lon, wps[k].lat, wps[k].lon)
                        if (wp != k && d > before) {
                            towards.remove(k)
                            continue
                        }
                        // 詳細にしたその時（before がまだない）は、そこから数え始める
                        if (before < Double.MAX_VALUE) prevT?.let {
                            toPassMs += t - it
                            when (behind(at(k))) { "left" -> leftMs += t - it; "right" -> rightMs += t - it }
                        }
                        towards[k] = d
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
                summary.append("$id\t${wps.size}\t$n\t$back\t$backWiden\t${outScreenMs / 1000}\t${outInsetMs / 1000}\t$nearOnly\t${toPassMs / 1000}\t${leftMs / 1000}\t${rightMs / 1000}\n")
            }
        }
        File(dir, "changes.tsv").writeText(changes.toString())
        File(dir, "outside.tsv").writeText(outside.toString())
        File(dir, "summary.tsv").writeText(summary.toString())
    }
}
