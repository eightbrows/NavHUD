package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.fixAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayPlayerTest {

    // 1秒間隔、3000〜8000 は欠損
    private val track = listOf(fixAt(1_000), fixAt(2_000), fixAt(3_000), fixAt(8_000), fixAt(9_000))

    @Test
    fun emitsInOrderUpToNow() {
        val p = ReplayPlayer(track)
        assertEquals(1_000L, p.startMs)
        assertEquals(listOf(1_000L), p.due(1_000).map { it.timeMs })
        assertEquals(emptyList<Long>(), p.due(1_999).map { it.timeMs })
        assertEquals(listOf(2_000L, 3_000L), p.due(3_500).map { it.timeMs })
    }

    @Test
    fun nothingDuringGap() {
        val p = ReplayPlayer(track)
        p.due(3_000)
        for (t in 3_100L..7_900L step 100) assertTrue(p.due(t).isEmpty())
        assertEquals(listOf(8_000L), p.due(8_000).map { it.timeMs })
    }

    @Test
    fun finishesAfterLast() {
        val p = ReplayPlayer(track)
        assertFalse(p.finished)
        assertEquals(5, p.due(Long.MAX_VALUE).size)
        assertTrue(p.finished)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsortedTrack() {
        ReplayPlayer(listOf(fixAt(2_000), fixAt(1_000)))
    }

    /**
     * 読み込んだ時点の位置（20261102-D01）: LIVE のあいだに最初の点を出して捨てても、REPLAY に切り替えたときに
     * 止めている時刻（先頭）へシークし直せば、最初の点を自機の位置として出せる（飛ばした点はない）。
     */
    @Test
    fun firstFixCanBeShownAgainAtTheStoppedTime() {
        val p = ReplayPlayer(track)
        assertEquals(listOf(1_000L), p.due(1_000).map { it.timeMs })
        val r = p.seek(1_000)
        assertEquals(1_000L, r.last?.timeMs)
        assertTrue(r.passed.isEmpty())
        // 再生を始めると、次の点から出る
        assertEquals(listOf(2_000L), p.due(2_000).map { it.timeMs })
    }
}
