package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.replay.ReplayPlayer
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 調べ用: 記録の道のそばに WP を置き、各 WP の到達の前後 60 秒を 1 秒ずつ戻す先（進む先）にして、そこから再生したあとの到達の状態と次の WP を、
 * 始めから続けて再生したときと比べる。違う所を app/build/seek_back/diff.tsv に、まとめを summary.tsv に書き出す。
 * - back: 到達の 61 秒後まで再生してから戻し、到達の 120 秒後まで再生（到達が 1 点ごとに同じか）
 * - steps: 終わりから先頭まで 1 秒ずつ戻し続ける（戻した直後の状態が、続けて再生したときのその時刻と同じか）
 * - forward: 到達の 61 秒前から、到達の 30 秒前〜5 秒後の 1 秒ずつへ前へシークして、到達の 120 秒後まで再生
 *   （到達した WP と次の WP が同じか。数えるだけで、同じでなくてもよい）
 * back と forward は、WP が多い組では 40 か所ほどに間引く
 */
@Category(StudyTest::class)
class SeekBackSampleTest {
    private class Case(val name: String, val path: String, val mode: TravelMode, val spacingM: Double, val sideM: List<Double>, val radiusM: List<Double?>, val sidePass: Boolean = true)

    private val walk = "sample/walk/session_20261122_121430/track.csv"

    /** 道から横へ sideM（順に繰り返す）、WP ごとの半径 radiusM（順に繰り返す） */
    private val cases = listOf(
        Case("車", SampleTrack.PATH, TravelMode.CAR, 2_500.0, listOf(0.0, 40.0, -40.0, 60.0), listOf(null, null, null, 100.0)),
        Case("車・真横通過 OFF", SampleTrack.PATH, TravelMode.CAR, 2_500.0, listOf(0.0, 40.0, -50.0, 60.0), listOf(null), sidePass = false),
        Case("車・WP が 100 m ごと", SampleTrack.PATH, TravelMode.CAR, 100.0, listOf(0.0, 40.0, -40.0), listOf(null, null, 50.0, null)),
        Case("歩き", walk, TravelMode.WALK, 150.0, listOf(0.0, 25.0, -30.0), listOf(null, null, null, 40.0)),
        Case("歩き・真横通過 OFF", walk, TravelMode.WALK, 150.0, listOf(0.0, 25.0, -30.0), listOf(null), sidePass = false),
    )

    private fun load(path: String): List<Fix> {
        val f = listOf(File(path), File("../$path")).firstOrNull { it.exists() }
        assumeTrue("記録がないためスキップ: $path", f != null)
        return f!!.inputStream().use { TrackCsv.parse(it) }.fixes
    }

    private fun place(fixes: List<Fix>, c: Case): List<Waypoint> {
        val out = mutableListOf<Waypoint>()
        var run = 0.0
        for ((a, b) in fixes.zipWithNext()) {
            val d = Geo.distanceM(a.lat, a.lon, b.lat, b.lon)
            run += d
            if (run < c.spacingM * (out.size + 1) || d == 0.0) continue
            val n = out.size
            val side = c.sideM[n % c.sideM.size]
            val to = Math.toRadians(Geo.bearingDeg(a.lat, a.lon, b.lat, b.lon) + 90)
            out += Waypoint("W${n + 1}", TestGeo.lat(side * cos(to), b.lat), TestGeo.lon(side * sin(to), b.lat, b.lon), radiusM = c.radiusM[n % c.radiusM.size])
        }
        return out
    }

    private fun seek(e: NavEngine, p: ReplayPlayer, ms: Long): NavState {
        val r = p.seek(ms)
        e.seekReset(toStart = ms <= p.startMs!!, passed = r.passed, back = r.back)
        return e.onFix(r.last!!, ms)
    }

    /** 次の WP と、到達しているか・理由・時刻・いちばん近づいた距離（1 cm まで）が同じか */
    private fun same(a: NavState, b: NavState) = what(a, b).isEmpty()

    /** 違う所（なければ空） */
    private fun what(a: NavState, b: NavState): String {
        a.waypoints.indices.forEach { i ->
            val x = a.waypoints[i]
            val y = b.waypoints[i]
            if (x.reached != y.reached) return "W${i + 1} の到達 ${x.reached} → ${y.reached}"
            val p = x.reach ?: return@forEach
            val q = y.reach!!
            if (p.reason != q.reason) return "W${i + 1} の理由 ${p.reason} → ${q.reason}"
            if (p.timeMs != q.timeMs) return "W${i + 1} の時刻 ${(q.timeMs!! - p.timeMs!!) / 1000} 秒"
            if (abs(p.closestM!! - q.closestM!!) > 0.01) return "W${i + 1} の最接近 ${p.closestM} → ${q.closestM}"
        }
        return if (a.nextWpIndex != b.nextWpIndex) "次の WP" else ""
    }

    /** 次の WP と、到達しているかだけが同じか */
    private fun sameReached(a: NavState, b: NavState) = a.nextWpIndex == b.nextWpIndex && a.waypoints.indices.all { a.waypoints[it].reached == b.waypoints[it].reached }

    @Test
    fun everySecondAroundEachReach() {
        val dir = File("build/seek_back").apply { mkdirs() }
        val diff = StringBuilder("case\tkind\twp\treason\tdt\tnext_ref\tnext\treached_ref\treached\twhat\n")
        val sum = StringBuilder("case\tkind\treason\twps\tseeks\tdiffs\tdiffs_after_play\tseek_max_ms\tseek_mean_us\n")
        var failures = 0
        for (c in cases) {
            val fixes = load(c.path)
            val wps = place(fixes, c)
            val s = NavSettings().selectTravelMode(c.mode).editPreset { it.copy(sidePass = c.sidePass, passDetection = true) }
            fun engine() = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY).apply { setWaypoints(wps) }
            val ref = HashMap<Long, NavState>()
            engine().let { e -> fixes.forEach { ref[it.timeMs] = e.onFix(it, it.timeMs) } }
            val end = ref.getValue(fixes.last().timeMs)
            fun at(ms: Long) = ref.getValue(fixes[fixes.binarySearchBy(ms) { it.timeMs }.let { if (it < 0) -it - 2 else it }].timeMs)
            fun row(kind: String, k: Int, dt: Long, a: NavState, b: NavState, w: String) = diff.append("${c.name}\t$kind\tW${k + 1}\t${end.waypoints[k].reach!!.reason}\t$dt\t${a.nextWpIndex?.plus(1)}\t${b.nextWpIndex?.plus(1)}\t${a.waypoints.count { it.reached }}\t${b.waypoints.count { it.reached }}\t$w\n")
            val reached = end.waypoints.indices.filter { end.waypoints[it].reached }.let { all -> all.filterIndexed { i, _ -> i % ((all.size + 39) / 40) == 0 } }
            for (kind in listOf("back", "forward")) {
                val n = sortedMapOf<String, IntArray>()
                for (k in reached) {
                    val r = end.waypoints[k].reach!!
                    val t = r.timeMs!!
                    val o = n.getOrPut(r.reason.name) { IntArray(4) }
                    o[0]++
                    // 続けて再生したエンジンを、ここまで進めておく
                    fun fresh(ms: Long): Pair<NavEngine, ReplayPlayer> {
                        val e = engine()
                        val p = ReplayPlayer(fixes)
                        e.onFixes(p.due(ms), ms)
                        return e to p
                    }
                    var ready = if (kind == "back") fresh(t + 61_000) else null
                    for (dt in if (kind == "back") -60L..60L else -30L..5L) {
                        val to = t + dt * 1000
                        if (to <= fixes.first().timeMs || to > fixes.last().timeMs) continue
                        val (e, p) = ready ?: fresh(t - 61_000)
                        o[1]++
                        val now = seek(e, p, to)
                        var first = if (kind == "back") what(at(to), now) else ""
                        for (f in p.due(t + if (kind == "back") 61_000 else 120_000)) {
                            val st = e.onFix(f, f.timeMs)
                            if (kind == "back" && first.isEmpty()) first = what(ref.getValue(f.timeMs), st)
                        }
                        val last = t + if (kind == "back") 61_000 else 120_000
                        val play = sameReached(e.state, at(last))
                        if (first.isNotEmpty()) o[2]++
                        if (!play) o[3]++
                        if (first.isNotEmpty() || !play) {
                            row(kind, k, dt, at(last), e.state, first)
                            if (kind == "back") ready = fresh(t + 61_000)
                        }
                    }
                }
                n.forEach { (reason, o) ->
                    sum.append("${c.name}\t$kind\t$reason\t${o[0]}\t${o[1]}\t${o[2]}\t${o[3]}\t-\t-\n")
                    if (kind == "back") failures += o[2] + o[3]
                }
            }
            // 終わりから 1 秒ずつ戻し続ける
            val e = engine()
            val p = ReplayPlayer(fixes)
            e.onFixes(p.due(fixes.last().timeMs), fixes.last().timeMs)
            var seeks = 0
            var bad = 0
            var maxNs = 0L
            var allNs = 0L
            var ms = fixes.last().timeMs - 1_000
            while (ms > fixes.first().timeMs) {
                val t0 = System.nanoTime()
                val st = seek(e, p, ms)
                val ns = System.nanoTime() - t0
                maxNs = maxOf(maxNs, ns)
                allNs += ns
                seeks++
                if (!same(st, at(ms))) {
                    bad++
                    diff.append("${c.name}\tsteps\t-\t-\t${(ms - fixes.first().timeMs) / 1000}\t${at(ms).nextWpIndex?.plus(1)}\t${st.nextWpIndex?.plus(1)}\t${at(ms).waypoints.count { it.reached }}\t${st.waypoints.count { it.reached }}\t${what(at(ms), st)}\n")
                }
                ms -= 1_000
            }
            failures += bad
            sum.append("${c.name}\tsteps\t-\t${reached.size}\t$seeks\t$bad\t-\t${maxNs / 1_000_000}\t${allNs / seeks / 1000}\n")
        }
        File(dir, "diff.tsv").writeText(diff.toString())
        File(dir, "summary.tsv").writeText(sum.toString())
        assertEquals("後方へのシークで、続けて再生したときと違う所（build/seek_back/diff.tsv）", 0, failures)
    }
}
