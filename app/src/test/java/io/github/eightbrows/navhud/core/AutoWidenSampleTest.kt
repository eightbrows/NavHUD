package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.WaypointCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudViewport
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 調べ用（20261217-D01）: 車の記録（track.csv）を自動車の初期値（広域を広げる速さ 60 km/h・広げるまで 20 秒・戻すまで 10 秒。20261218-D01 から）で、
 * 段数 1（初期値）と段数 3 で REPLAY に流し、自動縮尺の広域の上限を広域側にした時刻・戻した時刻と、そのときの段数・GS・縮尺を書き出す
 * （build/auto_widen/car_1.txt・car_3.txt。段数を分けて 1 段ずつ見るのは 20261218-D02 から）。
 * 画面はエミュレータで測った寸法（REPLAY）、WP は wp_profile.csv。Fix の間も 1 秒ごとに時計を進める。track.csv がなければスキップする
 */
@Category(StudyTest::class)
class AutoWidenSampleTest {

    private val jst = ZoneId.of("Asia/Tokyo")
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(jst)
    private fun time(ms: Long) = fmt.format(Instant.ofEpochMilli(ms))

    @Test
    fun widenAndBackOnTheCarTrack() {
        val fixes = SampleTrack.fixes()
        val dir = File("build/auto_widen").apply { mkdirs() }
        for (steps in listOf(1, 3)) {
            val (text, events) = run(fixes, steps)
            File(dir, "car_$steps.txt").writeText(text)
            println(text)
            assertTrue("$steps", events > 0)
        }
    }

    /** 段数 steps で流して、段数が変わった所ごとに 1 行を書く。返すのは文と、変わった回数 */
    private fun run(fixes: List<Fix>, steps: Int): Pair<String, Int> {
        val settings = NavSettings().editPreset { it.copy(autoWidenSteps = steps) }
        val e = NavEngine(settings, jst, SourceKind.REPLAY)
        e.setWaypoints(WaypointCsv.parse(WP_PROFILE).waypoints)
        e.setViewport(HudViewport(MeasuredScreen.RECT, HudMetrics().scaled(MeasuredScreen.DENSITY), MeasuredScreen.REPLAY))
        val sb = StringBuilder("time\tevent\tsteps\tgs_kmh\trange_r1_m\n")
        var level = 0
        var events = 0
        var maxRange = 0.0
        // 段数ごとにいた時間 [ms] と、広域側にした段の縮尺にいた時間 [ms]
        val levelMs = LongArray(steps + 1)
        var widenedRangeMs = 0L
        var prevT: Long? = null
        fun check(t: Long) {
            val st = e.state
            prevT?.let {
                levelMs[level] += t - it
                if (st.rangeWidenedSteps > 0 && st.rangeM > settings.activePreset.autoMaxRangeKm * 1000 + 1e-6) widenedRangeMs += t - it
            }
            maxRange = maxOf(maxRange, st.rangeM)
            if (st.rangeWidenedSteps != level) {
                val event = when {
                    st.rangeWidenedSteps > level -> "widen"
                    st.noFix -> "back(NO FIX)"
                    !st.rangeAuto -> "back(AUTO OFF)"
                    else -> "back(slow)"
                }
                val gs = st.groundSpeedMps?.let { "%.1f".format(Locale.US, it * 3.6) } ?: ""
                sb.append(time(t)).append('\t').append(event).append('\t').append(level).append("->").append(st.rangeWidenedSteps)
                    .append('\t').append(gs).append('\t').append((st.rangeM / 2).toInt()).append('\n')
                level = st.rangeWidenedSteps
                events++
            }
            prevT = t
        }
        var prev: Long? = null
        for (f in fixes) {
            prev?.let { p -> var t = p + 1_000; while (t < f.timeMs) { e.onTick(t); check(t); t += 1_000 } }
            e.onFix(f, f.timeMs)
            check(f.timeMs)
            prev = f.timeMs
        }
        sb.append("\n# 段数 ").append(steps).append(" 記録 ").append(time(fixes.first().timeMs)).append("〜").append(time(fixes.last().timeMs))
            .append(" 切り替え ").append(events).append(" 回、段数ごとの時間 ").append(levelMs.withIndex().joinToString("・") { "${it.index} 段 ${it.value / 1000} 秒" })
            .append("、広域側にした段の縮尺にいた時間 ").append(widenedRangeMs / 1000).append(" 秒、いちばん広域の縮尺 R1 ").append((maxRange / 2).toInt()).append(" m\n")
        return sb.toString() to events
    }
}
