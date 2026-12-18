package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.WaypointCsv
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.activePreset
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
 * 調べ用（20261217-D01）: 車の記録（track.csv）を自動車の初期値（広域を広げる速さ 60 km/h・1 段・広げるまで 20 秒・戻すまで 10 秒。
 * 20261218-D01 から）で REPLAY に流し、自動縮尺の広域の上限を広域側にした時刻・戻した時刻と、そのときの GS・縮尺を書き出す（build/auto_widen/car.txt）。
 * 画面はエミュレータで測った寸法（REPLAY）、WP は wp_profile.csv。Fix の間も 1 秒ごとに時計を進める。track.csv がなければスキップする
 */
@Category(StudyTest::class)
class AutoWidenSampleTest {

    @Test
    fun widenAndBackOnTheCarTrack() {
        val fixes = SampleTrack.fixes()
        val jst = ZoneId.of("Asia/Tokyo")
        val settings = NavSettings()
        val e = NavEngine(settings, jst, SourceKind.REPLAY)
        e.setWaypoints(WaypointCsv.parse(WP_PROFILE).waypoints)
        e.setViewport(HudViewport(MeasuredScreen.RECT, HudMetrics().scaled(MeasuredScreen.DENSITY), MeasuredScreen.REPLAY))
        val fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(jst)
        val sb = StringBuilder("time\tevent\tgs_kmh\trange_r1_m\n")
        var widened = false
        var widenedSince: Long? = null
        var widenedMs = 0L
        var events = 0
        var maxRange = 0.0
        var widenedRangeMs = 0L
        var prevT: Long? = null
        fun check(t: Long) {
            val st = e.state
            if (st.rangeWidenedSteps > 0 && st.rangeM > settings.activePreset.autoMaxRangeKm * 1000 + 1e-6) prevT?.let { widenedRangeMs += t - it }
            maxRange = maxOf(maxRange, st.rangeM)
            if ((st.rangeWidenedSteps > 0) != widened) {
                widened = st.rangeWidenedSteps > 0
                events++
                val gs = st.groundSpeedMps?.let { "%.1f".format(Locale.US, it * 3.6) } ?: ""
                sb.append(fmt.format(Instant.ofEpochMilli(t))).append('\t').append(if (widened) "widen" else if (st.noFix) "back(NO FIX)" else if (!st.rangeAuto) "back(AUTO OFF)" else "back(slow)").append('\t').append(gs)
                    .append('\t').append((st.rangeM / 2).toInt()).append('\n')
                if (widened) widenedSince = t else widenedSince?.let { widenedMs += t - it }.also { widenedSince = null }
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
        widenedSince?.let { widenedMs += fixes.last().timeMs - it }
        val total = fixes.last().timeMs - fixes.first().timeMs
        sb.append("\n# 記録 ").append(fmt.format(Instant.ofEpochMilli(fixes.first().timeMs))).append("〜").append(fmt.format(Instant.ofEpochMilli(fixes.last().timeMs)))
            .append(" 切り替え ").append(events).append(" 回、広域側にしていた時間 ").append(widenedMs / 1000).append(" 秒 / ").append(total / 1000).append(" 秒")
            .append("、広域側にした段にいた時間 ").append(widenedRangeMs / 1000).append(" 秒、いちばん広域の段 R1 ").append((maxRange / 2).toInt()).append(" m\n")
        val dir = File("build/auto_widen").apply { mkdirs() }
        File(dir, "car.txt").writeText(sb.toString())
        println(sb)
        assertTrue(events > 0)
    }
}
