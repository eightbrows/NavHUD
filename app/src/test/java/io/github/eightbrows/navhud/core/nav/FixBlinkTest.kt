package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.ui.NavCore
import io.github.eightbrows.navhud.ui.NavViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置の状態の点滅: WEAK・NO FIX になってから 30 秒、0.5 秒点く・0.5 秒消えるをくり返し、そのあとは点いたまま。
 * 状態が変わるとまた 30 秒点滅する。FIX は点滅しない
 */
class FixBlinkTest {

    @Test
    fun valuesAreInTuning() {
        assertEquals(30_000L, Tuning.FIX_BLINK_DURATION_MS)
        assertEquals(500L, Tuning.FIX_BLINK_HALF_MS)
    }

    @Test
    fun weakAndNoFixBlinkFor30Seconds() {
        for (s in listOf(FixStatus.WEAK, FixStatus.NO_FIX)) {
            val b = FixBlink()
            b.update(s, 1_000)
            // 点くのが先: 0〜0.5 秒点く、0.5〜1 秒消える、1〜1.5 秒点く …
            assertTrue(b.lit(1_000))
            assertTrue(b.lit(1_499))
            assertFalse(b.lit(1_500))
            assertFalse(b.lit(1_999))
            assertTrue(b.lit(2_000))
            assertTrue(b.blinking(1_000 + 29_999))
            assertFalse(b.lit(1_000 + 29_500))
            // 30 秒で止まり、点いたまま
            assertFalse(b.blinking(31_000))
            for (t in 31_000L..40_000L step 250) assertTrue(b.lit(t))
            // 同じ状態を渡し続けても、また点滅しない
            b.update(s, 35_000)
            assertFalse(b.blinking(35_000))
        }
    }

    @Test
    fun changingTheStatusBlinksAgain() {
        val b = FixBlink()
        b.update(FixStatus.FIX, 0)
        b.update(FixStatus.WEAK, 10_000)
        assertTrue(b.blinking(10_000))
        assertFalse(b.blinking(40_000))
        // WEAK → NO FIX: そこからまた 30 秒
        b.update(FixStatus.NO_FIX, 50_000)
        assertTrue(b.blinking(50_000))
        assertFalse(b.lit(50_600))
        assertTrue(b.blinking(79_999))
        // NO FIX → WEAK（点滅の途中でも）: そこからまた 30 秒
        b.update(FixStatus.WEAK, 60_000)
        assertTrue(b.blinking(89_999))
        assertFalse(b.blinking(90_000))
        // WEAK → FIX: 点滅しない
        b.update(FixStatus.FIX, 70_000)
        assertFalse(b.blinking(70_000))
        assertTrue(b.lit(70_700))
    }

    @Test
    fun fixNeverBlinks() {
        val b = FixBlink()
        // 何も渡していない・FIX は点いたまま
        assertTrue(b.lit(0))
        b.update(FixStatus.FIX, 0)
        for (t in 0L..5_000L step 100) assertTrue(b.lit(t))
        assertNull(b.nextChangeInMs(100))
    }

    /** 画面を離れて戻っても（同じ FixBlink に同じ状態を渡すだけなので）数え直さない。NavViewModel の NavCore が持つ */
    @Test
    fun returningToTheScreenDoesNotRestart() {
        val b = FixBlink()
        b.update(FixStatus.WEAK, 0)
        b.update(FixStatus.WEAK, 20_000)
        assertTrue(b.blinking(29_999))
        assertFalse(b.blinking(30_000))
        // 画面が作り直されても残るもの（NavViewModel → その中の NavCore）が持っている
        assertTrue(NavViewModel::class.java.declaredFields.any { it.type == NavCore::class.java })
        assertTrue(NavCore::class.java.declaredFields.any { it.type == FixBlink::class.java })
    }

    @Test
    fun nextChangeIsTheNextHalfSecond() {
        val b = FixBlink()
        b.update(FixStatus.NO_FIX, 0)
        assertEquals(500L, b.nextChangeInMs(0))
        assertEquals(200L, b.nextChangeInMs(300))
        assertEquals(500L, b.nextChangeInMs(500))
        assertNull(b.nextChangeInMs(30_000))
    }

    /**
     * 点滅の「消えている」間も文字を出す。WEAK は明るい黄色と暗い黄色（40%）、NO FIX は反転（赤の地に黒の文字）と
     * 通常（暗い地に赤の文字）。点滅のあとは点いたまま（WEAK は明るい黄色・NO FIX は反転）。速さ・30 秒・状態が変わると始め直すのは変わらない
     */
    @Test
    fun offPhaseStillShowsTheText() {
        assertEquals(0.4f, io.github.eightbrows.navhud.core.Tuning.FIX_BLINK_WEAK_DIM, 0f)
        assertEquals(FixLook(inverted = false, textLevel = 1f), FixLook.of(FixStatus.WEAK, lit = true))
        assertEquals(FixLook(inverted = false, textLevel = 0.4f), FixLook.of(FixStatus.WEAK, lit = false))
        assertEquals(FixLook(inverted = true, textLevel = 1f), FixLook.of(FixStatus.NO_FIX, lit = true))
        assertEquals(FixLook(inverted = false, textLevel = 1f), FixLook.of(FixStatus.NO_FIX, lit = false))
        assertEquals(FixLook(inverted = false, textLevel = 1f), FixLook.of(FixStatus.FIX, lit = true))
        // どの見た目も文字は見える（0 にならない）
        for (s in FixStatus.entries) for (lit in listOf(true, false)) assertTrue(FixLook.of(s, lit).textLevel > 0f)
        val b = FixBlink()
        b.update(FixStatus.WEAK, 0)
        assertEquals(1f, b.look(FixStatus.WEAK, 0).textLevel, 0f)
        assertEquals(0.4f, b.look(FixStatus.WEAK, 500).textLevel, 0f)
        assertEquals(1f, b.look(FixStatus.WEAK, 1_000).textLevel, 0f)
        assertEquals(1f, b.look(FixStatus.WEAK, 30_500).textLevel, 0f)
        b.update(FixStatus.NO_FIX, 40_000)
        assertTrue(b.look(FixStatus.NO_FIX, 40_000).inverted)
        assertFalse(b.look(FixStatus.NO_FIX, 40_500).inverted)
        assertTrue(b.look(FixStatus.NO_FIX, 41_000).inverted)
        // 30 秒たったら反転のまま
        assertTrue(b.look(FixStatus.NO_FIX, 70_500).inverted)
    }
}

/** 点滅している間か（次に変わる時刻があるか） */
private fun FixBlink.blinking(nowMs: Long) = nextChangeInMs(nowMs) != null
