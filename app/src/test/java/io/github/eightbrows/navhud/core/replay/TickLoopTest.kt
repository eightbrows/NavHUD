package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.wpAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 時計の tick を、画面が前にある間だけ動かす決まり（TickLoop）。裏に回した間は計算しない・前に戻ったらすぐ 1 回計算する */
class TickLoopTest {
    /** 待ち方の差し替え: send するたびに 1 回だけ待ちが終わる（時間は進めない） */
    private class Gate {
        val ch = Channel<Unit>(Channel.UNLIMITED)
        val sleep: suspend (Long) -> Unit = { ch.receive() }

        /** 待ちを n 回終わらせて、ループを進める */
        suspend fun pass(n: Int = 1) {
            repeat(n) { ch.send(Unit); repeat(3) { yield() } }
        }
    }

    private suspend fun settle() = repeat(3) { yield() }

    @Test
    fun ticksAtOnceThenOnEveryInterval() = runBlocking {
        val loop = TickLoop(200)
        val gate = Gate()
        var n = 0
        loop.start(this, gate.sleep) { n++ }
        settle()
        assertEquals("始めたらすぐ 1 回", 1, n)
        assertTrue(loop.running)
        gate.pass(3)
        assertEquals("待ちが終わるたびに 1 回", 4, n)
        loop.stop()
    }

    @Test
    fun noTickWhileStoppedAndOneTickRightAfterRestart() = runBlocking {
        val loop = TickLoop(200)
        val gate = Gate()
        var n = 0
        loop.start(this, gate.sleep) { n++ }
        settle()
        gate.pass(2)
        assertEquals(3, n)
        // 裏に回した: 止めたら、待ちが何回終わっても計算しない
        loop.stop()
        assertFalse(loop.running)
        gate.pass(10)
        settle()
        assertEquals("止めている間は計算しない", 3, n)
        // 前に戻った: すぐ 1 回
        val gate2 = Gate()
        loop.start(this, gate2.sleep) { n++ }
        settle()
        assertEquals("戻ってすぐ 1 回", 4, n)
        gate2.pass()
        assertEquals(5, n)
        loop.stop()
    }

    @Test
    fun onlyTheTickRightAfterStartIsFirst() = runBlocking {
        val loop = TickLoop(200)
        val gate = Gate()
        val firsts = mutableListOf<Boolean>()
        loop.start(this, gate.sleep) { firsts += it }
        settle()
        gate.pass(2)
        loop.stop()
        val gate2 = Gate()
        loop.start(this, gate2.sleep) { firsts += it }
        settle()
        gate2.pass()
        loop.stop()
        assertEquals("始めてすぐの 1 回だけ first（裏から戻った最初の計算）", listOf(true, false, false, true, false), firsts)
    }

    @Test
    fun startingTwiceKeepsOneLoop() = runBlocking {
        val loop = TickLoop(200)
        val gate = Gate()
        var n = 0
        loop.start(this, gate.sleep) { n++ }
        // 画面の作り直し（言語の切り替えなど）で onStart がもう一度来ても、ループは 1 つのまま（すぐの 1 回も足さない）
        loop.start(this, gate.sleep) { n += 100 }
        settle()
        assertEquals(1, n)
        gate.pass(2)
        assertEquals(3, n)
        loop.stop()
    }

    /**
     * LIVE で位置が来なくなってすぐ裏に回し、NO FIX の秒数を過ぎてから前に戻す。戻ってすぐの 1 回で NO FIX になり、
     * 裏の間も 0.2 秒ごとに計算し続けたときと全く同じ NavState になる（時間の扱いは前と同じ）
     */
    @Test
    fun afterTheNoFixTimePassesInTheBackgroundTheFirstTickIsNoFix() {
        for (awayMs in listOf(3_000L, 10_200L, 65_000L)) {
            val s = NavSettings()
            val wps = listOf(wpAt("A", 3000.0), wpAt("B", 6000.0))
            // stopped: TickLoop で裏の間は止める。always: 0.2 秒ごとに計算し続ける（前の動き）
            val stopped = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.LIVE).apply { setWaypoints(wps) }
            val always = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.LIVE).apply { setWaypoints(wps) }
            var now = FIX_T0
            for (k in 0..20) {
                val f = fixAt(FIX_T0 + k * 1000L, northM = k * 15.0, speed = 15f, bearing = 0f, acc = 4f)
                now = f.timeMs
                stopped.onFix(f, now)
                always.onFix(f, now)
            }
            val t0 = now
            var last: NavState? = null
            runBlocking {
                val loop = TickLoop(200)
                val gate = Gate()
                loop.start(this, gate.sleep) { last = stopped.onTick(now) }
                settle()
                // HOME: 止める。裏の間は計算しない
                loop.stop()
                var t = t0
                while (t < t0 + awayMs) {
                    t += 200
                    always.onTick(t)
                }
                now = t
                // 前に戻った: すぐ 1 回
                loop.start(this as CoroutineScope, Gate().sleep) { last = stopped.onTick(now) }
                settle()
                loop.stop()
            }
            val back = requireNotNull(last)
            assertEquals("戻ってすぐの時刻（離れていた ${awayMs} ms）", now, back.nowMs)
            assertEquals("NO FIX（離れていた ${awayMs} ms）", awayMs >= s.noFixTimeoutSec * 1000L, back.noFix)
            assertEquals("止めずに計算し続けたときと同じ NavState（離れていた ${awayMs} ms）", always.state, back)
        }
    }
}
