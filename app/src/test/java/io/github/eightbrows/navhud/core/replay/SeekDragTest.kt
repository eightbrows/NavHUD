package io.github.eightbrows.navhud.core.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 再生位置のスライダーの値（SeekDrag。20261216-D08）: 指が動いている間はいちばん新しい位置だけを持ち、
 * 離したときに必ず最後に動かした所の時刻を一度だけ返す
 */
class SeekDragTest {

    private val start = 1_000_000L
    private val end = start + 3_600_000L

    @Test
    fun releaseAlwaysGivesTheLatest() {
        val d = SeekDrag()
        // 指が何回動いても、途中の位置ではシークしない。離したときは最後の位置
        for (k in 0..300) d.move((k % 37) / 36f)
        d.move(0.25f)
        assertTrue(d.dragging)
        assertEquals(0.25f, d.shown(0.9f))
        assertEquals(start + 900_000L, d.release(start, end))
        // 離したあとは何も持たない（つまみは今の再生位置）
        assertFalse(d.dragging)
        assertNull(d.release(start, end))
        assertEquals(0.9f, d.shown(0.9f))
    }

    @Test
    fun sameTimeAsBefore() {
        // 前の版の式 start + ((end - start) * 位置).toLong() と同じ時刻
        val d = SeekDrag()
        for (f in listOf(0f, 0.001f, 0.333f, 0.5f, 0.77777f, 1f)) {
            d.move(f)
            assertEquals(start + ((end - start) * f).toLong(), d.release(start, end))
        }
    }

    @Test
    fun clampsAndTouchWithoutMoving() {
        val d = SeekDrag()
        // 触っただけ（動かさずに離す）でも、触った所へシークする
        d.move(0.6f)
        assertEquals(start + ((end - start) * 0.6f).toLong(), d.release(start, end))
        // 範囲の外は端に収める
        d.move(1.5f)
        assertEquals(end, d.release(start, end))
        d.move(-0.2f)
        assertEquals(start, d.release(start, end))
        // 触っていない
        assertNull(SeekDrag().release(start, end))
    }
}
