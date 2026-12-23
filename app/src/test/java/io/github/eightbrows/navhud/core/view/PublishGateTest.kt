package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 速い再生で画面に NavState を出す回数の上限（PublishGate）: 1 秒に 5 回まで。計算は全部の点で行い、最後の値も出す。
 * LIVE・×1・一時停止は、いつもすぐ出す
 */
class PublishGateTest {

    /** NavCore と同じ出し方（すぐ出す publish・刻みごとの paced・時計の tick）を、時刻を渡して動かす */
    private class Screen(val gate: PublishGate = PublishGate()) {
        val shownAt = ArrayList<Long>()
        var shown: NavState? = null

        fun publish(s: NavState, now: Long) {
            gate.shown(now)
            if (s !== shown) shownAt += now
            shown = s
        }

        fun paced(s: NavState, now: Long) {
            if (!gate.hold(s, now)) publish(s, now)
        }
    }

    private fun engine(kind: SourceKind, playing: Boolean) = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo")).apply {
        setSource(kind, kind == SourceKind.REPLAY && playing)
    }

    private fun NavEngine.point(k: Int) =
        onFix(fixAt(k * 1_000L, northM = k * 10.0, speed = 10f, bearing = 0f, acc = 4f), k * 1_000L)

    /** 0.05 秒ごとに新しい値を 10 秒（200 個）出したときの、画面に出した回数 */
    private fun shownIn10Sec(kind: SourceKind, playing: Boolean, speed: Int): Screen {
        val e = engine(kind, playing)
        return Screen(PublishGate().also { it.speed = speed }).also { s -> for (k in 0 until 200) s.paced(e.point(k), k * 50L) }
    }

    @Test
    fun fastReplayShowsAtMostFivePerSecond() {
        assertEquals(5, Tuning.FAST_REPLAY_UPDATES_PER_SEC)
        for (speed in listOf(2, 5, 10, 30)) {
            val s = shownIn10Sec(SourceKind.REPLAY, playing = true, speed = speed)
            assertEquals("×$speed", 50, s.shownAt.size)
            assertTrue("×$speed", s.shownAt.zipWithNext().all { (a, b) -> b - a >= 200L })
        }
    }

    @Test
    fun othersAreShownAtOnce() {
        assertEquals("×1", 200, shownIn10Sec(SourceKind.REPLAY, playing = true, speed = 1).shownAt.size)
        assertEquals("一時停止", 200, shownIn10Sec(SourceKind.REPLAY, playing = false, speed = 30).shownAt.size)
        // LIVE に切り替えても、倍速は REPLAY のまま残る: LIVE では効かない
        assertEquals("LIVE", 200, shownIn10Sec(SourceKind.LIVE, playing = false, speed = 30).shownAt.size)
    }

    @Test
    fun lastValueIsAlwaysShown() {
        val e = engine(SourceKind.REPLAY, playing = true)
        val s = Screen(PublishGate().also { it.speed = 10 })
        s.paced(e.point(0), 0)
        // 間隔の間に来た値はまだ出さない
        val held = e.point(1)
        s.paced(held, 50)
        assertFalse(s.shown === held)
        assertTrue(s.gate.hold(held, 199))
        // 新しい点が来なくても、次の tick（0.2 秒ごと）で最新が出る
        assertFalse(s.gate.hold(held, 200))
        s.paced(held, 200)
        assertSame(held, s.shown)

        // 一時停止・終わり: 待たずに出す（playing が false なので、間隔の途中でも hold にならない）
        val before = e.point(2)
        s.paced(before, 210)
        assertFalse(s.shown === before)
        val paused = e.setPlaying(false)
        assertFalse(s.gate.hold(paused, 211))
        s.paced(paused, 211)
        assertSame(paused, s.shown)
        assertEquals(2, paused.fix?.let { ((it.timeMs - fixAt(0).timeMs) / 1_000L).toInt() })
    }

    @Test
    fun directPublishAndSpeedChange() {
        val e = engine(SourceKind.REPLAY, playing = true)
        val s = Screen(PublishGate().also { it.speed = 30 })
        s.paced(e.point(0), 0)
        // シーク・ボタン・倍速の切り替えは publish で、間隔の途中でもすぐ出す
        val v = e.point(1)
        s.publish(v, 20)
        assertSame(v, s.shown)
        // すぐ出したあとは、そこから数える
        assertTrue(s.gate.hold(e.point(2), 219))
        assertFalse(s.gate.hold(e.point(3), 220))
        // ×1 に戻したら、間隔の途中でも待たない
        s.gate.speed = 1
        assertFalse(s.gate.hold(e.point(4), 21))
    }

    @Test
    fun calculationUsesEveryPointWhileShowingIsLimited() {
        // ×30 の再生: 0.05 秒ごとに 1〜2 点ずつ計算する。画面に出していない点で着いた WP も到達になり、通った跡も全部の点から作る
        val wps = listOf(wpAt("A", 300.0), wpAt("B", 600.0), wpAt("C", 900.0))
        fun run(speed: Int): Pair<NavState, Int> {
            val e = engine(SourceKind.REPLAY, playing = true)
            e.setWaypoints(wps)
            val s = Screen(PublishGate().also { it.speed = speed })
            var fixK = 0
            for (k in 0 until 80) {
                val now = k * 50L
                var st: NavState? = null
                while (fixK * 1_000L <= now * 30) st = e.point(fixK++)
                st?.let { s.paced(it, now) }
            }
            return e.state to s.shownAt.size
        }
        val (paced, few) = run(30)
        val (all, every) = run(1)
        assertEquals(all, paced)
        assertEquals(listOf(true, true, true), paced.waypoints.map { it.reached })
        assertTrue("$few", few <= 20)
        assertEquals(80, every)
    }
}
