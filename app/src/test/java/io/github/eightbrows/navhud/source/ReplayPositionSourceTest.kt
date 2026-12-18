package io.github.eightbrows.navhud.source

import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.replay.ReplayClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayPositionSourceTest {

    @Test
    fun emitsWholeTrackInOrderThenCompletes() = runBlocking {
        val track = listOf(1_000L, 2_000L, 3_000L, 10_000L, 11_000L).map { Fix(timeMs = it, lat = 33.0, lon = 133.0) }
        // 時計を読むたびに実時間が 1 秒進む偽の実時間
        var real = 0L
        val clock = ReplayClock { real.also { real += 1_000 } }
        val source = ReplayPositionSource(track, clock, pollMs = 1)
        assertEquals(1_000L, clock.nowMs())

        clock.play()
        val emitted = source.fixes.toList()
        assertEquals(track, emitted)
        assertTrue(source.finished)
    }

    /** 再生中に終わりまでシークしたら、終わりの時刻で時計を止める（20261219-D01。前は進み続けて NO FIX になった）。終わりより前なら再生を続ける */
    @Test
    fun seekToTheEndStopsTheClock() {
        val track = (0..9).map { Fix(timeMs = 1_000L + it * 1_000L, lat = 33.0, lon = 133.0) }
        for (speed in listOf(1, 30)) for (to in listOf(10_000L, 99_000L)) {
            var real = 0L
            val clock = ReplayClock { real }
            val source = ReplayPositionSource(track, clock)
            clock.setSpeed(speed)
            clock.play()
            // 途中: 再生を続ける（終わりの 1 点前も）
            assertEquals(4_000L, source.seek(4_000L).last?.timeMs)
            assertTrue(clock.playing)
            source.seek(9_999L)
            assertTrue(clock.playing)
            // 終わり（と、その先）: 止まる。最後の点が出ていて、時間がたっても時刻は進まない
            val r = source.seek(to)
            assertEquals(10_000L, r.last?.timeMs)
            assertFalse(clock.playing)
            assertTrue(source.finished)
            real += 60_000
            assertEquals(to, clock.nowMs())
            // 戻せば、また再生できる
            source.seek(5_000L)
            assertFalse(source.finished)
            clock.play()
            real += 100
            assertEquals(5_000L + 100L * speed, clock.nowMs())
        }
        // 一時停止中はそのまま
        val clock = ReplayClock { 0L }
        val paused = ReplayPositionSource(track, clock)
        paused.seek(10_000L)
        assertFalse(clock.playing)
        assertTrue(paused.finished)
    }

    /**
     * 再生していない間の刻み（batches）: 読み込んだ直後の最初の点と、一時停止した時刻までの点は出し、そのあとは再生を始めるまで何も出さない。
     * 再生を始めればすぐ続きを出す（出す点と順は、止まっている間も刻み続けていた前の動きと同じ）
     */
    @Test
    fun batchesWaitWhileNotPlayingAndEmitTheSamePoints() = runBlocking {
        val track = (0..9).map { Fix(timeMs = 1_000L + it * 1_000L, lat = 33.0, lon = 133.0) }
        var real = 0L
        val clock = ReplayClock { real }
        val source = ReplayPositionSource(track, clock, pollMs = 5)
        val got = mutableListOf<List<Long>>()
        val job = launch { source.batches.collect { b -> got += b.map { it.timeMs } } }
        delay(50)
        // 一時停止のまま: 最初の点（時計は最初の点の時刻）だけ
        assertEquals(listOf(listOf(1_000L)), got)
        real += 100_000
        delay(50)
        assertEquals("止まっている間は何も出さない", 1, got.size)
        // 再生: 実時間で 3.5 秒進めると 4.5 秒までの点
        clock.play()
        real += 3_500
        delay(50)
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L), got.flatten())
        // 一時停止の前に進んだ分（5.5 秒まで）は、止めたあとの 1 回で出す
        real += 1_000
        clock.pause()
        delay(50)
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L, 5_000L), got.flatten())
        val n = got.size
        real += 100_000
        delay(50)
        assertEquals("止めたあとは出さない", n, got.size)
        // シーク（止めたまま）で先へ: 飛ばした点は出さない（シークの結果として呼び出し側が出す）
        source.seek(8_000L)
        clock.play()
        real += 1_000
        delay(50)
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L, 5_000L, 9_000L), got.flatten())
        job.cancel()
    }
}
