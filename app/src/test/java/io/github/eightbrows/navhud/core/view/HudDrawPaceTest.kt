package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 速い再生の HUD の描き直しの上限（HudDrawPace。20261216-D07）: 1 秒に 5 回まで。計算（NavState）は全部の点で行い、
 * 最後の点も描く。速い再生でないときは、いつも最新（今までと同じ）
 */
class HudDrawPaceTest {

    /** 値（同じものかで比べる。NavState と同じ） */
    private class V(val k: Int)

    private val vs = List(300) { V(it) }

    @Test
    fun notFastAlwaysShowsTheLatest() {
        val pace = HudDrawPace<V>()
        for (t in 0 until 100) {
            assertSame(vs[t], pace.pick(vs[t], fast = false, nowMs = t * 50L))
            assertEquals(0L, pace.waitMs(vs[t], t * 50L))
        }
    }

    @Test
    fun fastShowsAtMostFivePerSecondAndTheLast() {
        assertEquals(5, Tuning.FAST_REPLAY_DRAWS_PER_SEC)
        val pace = HudDrawPace<V>()
        // 0.05 秒ごとに新しい値（×30 の再生の刻み）を 10 秒
        val shownAt = ArrayList<Long>()
        var last: V? = null
        for (k in 0 until 200) {
            val now = k * 50L
            val v = pace.pick(vs[k], fast = true, nowMs = now)
            if (v !== last) shownAt += now
            last = v
            // 出していない値は、前に出してから 0.2 秒たつまで待つ
            if (v !== vs[k]) assertEquals(200L - (now - shownAt.last()), pace.waitMs(vs[k], now))
        }
        assertEquals(50, shownAt.size)
        assertTrue(shownAt.zipWithNext().all { (a, b) -> b - a >= 200L })
        // 最後の値（199）はまだ出していない: 待ったあとに出す（新しい値が来なくても）
        val end = 199 * 50L
        val wait = pace.waitMs(vs[199], end)
        assertTrue(wait in 1L..200L)
        assertSame(vs[199], pace.pick(vs[199], fast = true, nowMs = end + wait))
        assertEquals(0L, pace.waitMs(vs[199], end + wait))
        // 一時停止（速い再生でなくなった）: すぐ最新
        assertSame(vs[200], pace.pick(vs[200], fast = false, nowMs = end + wait + 10))
    }

    @Test
    fun calculationUsesEveryPointWhileDrawingIsLimited() {
        // ×30 の再生: 1 秒ごとの点を 0.05 秒ごとに 1〜2 点ずつ計算する。HUD に出すのは 1 秒に 5 回まで。
        // WP の到達は全部の点で判定する（描いていない点で着いた WP も到達になる）
        val wps = listOf(wpAt("A", 300.0), wpAt("B", 600.0), wpAt("C", 900.0))
        fun run(fast: Boolean): Pair<NavState, Int> {
            val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"))
            e.setWaypoints(wps)
            val pace = HudDrawPace<NavState>()
            var drawn = 0
            var shown: NavState? = null
            var st: NavState? = null
            var fixK = 0
            for (k in 0 until 80) {
                val now = k * 50L
                // 0.05 秒 × 30 倍 = 1.5 秒分の点
                while (fixK * 1_000L <= now * 30) {
                    st = e.onFix(fixAt(fixK * 1_000L, northM = fixK * 10.0, speed = 10f, bearing = 0f, acc = 4f), fixK * 1_000L)
                    fixK++
                }
                val v = pace.pick(st!!, fast, now)
                if (v !== shown) drawn++
                shown = v
            }
            return st!! to drawn
        }
        val (paced, drawn) = run(fast = true)
        val (all, every) = run(fast = false)
        // 計算の結果は同じ（到達・次の WP）
        assertEquals(all.waypoints.map { it.reached }, paced.waypoints.map { it.reached })
        assertEquals(all.nextWpIndex, paced.nextWpIndex)
        assertEquals(listOf(true, true, true), paced.waypoints.map { it.reached })
        // 描く回数: 4 秒で 20 回まで（速い再生でないと 80 回）
        assertTrue("$drawn", drawn <= 20)
        assertEquals(80, every)
    }

    @Test
    fun sameValueIsNotRedrawn() {
        val pace = HudDrawPace<String>()
        val a = "a"
        assertSame(a, pace.pick(a, true, 0))
        assertSame(a, pace.pick(a, true, 10))
        assertEquals(0L, pace.waitMs(a, 10))
    }
}
