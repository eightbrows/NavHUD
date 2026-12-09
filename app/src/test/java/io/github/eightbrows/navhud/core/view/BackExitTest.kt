package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ナビ画面の「戻る」の 2 回（20261209-D06）: 1 回目は案内だけ、2 秒のうちにもう一度で閉じる。過ぎたら元のまま */
class BackExitTest {

    @Test
    fun twiceWithinTwoSecondsCloses() {
        assertEquals(2_000L, Tuning.BACK_EXIT_WINDOW_MS)
        val b = BackExit()
        assertFalse(b.hintVisible(0))
        assertFalse(b.onBack(1_000))
        assertTrue(b.hintVisible(1_000))
        assertTrue(b.hintVisible(3_000))
        assertTrue(b.onBack(3_000))
        // 閉じたあとは、また 1 回目から
        assertFalse(b.hintVisible(3_100))
        assertFalse(b.onBack(3_100))
    }

    @Test
    fun afterTwoSecondsItIsTheFirstAgain() {
        val b = BackExit()
        assertFalse(b.onBack(0))
        assertFalse(b.hintVisible(2_001))
        // 2 秒を過ぎた「戻る」は 1 回目（閉じない。案内を出し直す）
        assertFalse(b.onBack(2_001))
        assertTrue(b.hintVisible(2_001))
        assertTrue(b.onBack(3_500))
    }
}
