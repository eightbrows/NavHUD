package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 画面の常時点灯の決まり（KeepScreen）: 使う場面だけ点けたままにし、離れたら設定の時間のあとでやめる */
class KeepScreenTest {

    private val min = 60_000L

    @Test
    fun scenes() {
        fun use(main: Boolean = true, kind: SourceKind, located: Boolean = true, playing: Boolean = false) = KeepScreen.inUse(main, kind, located, playing)
        assertTrue("メイン画面で LIVE", use(kind = SourceKind.LIVE))
        assertTrue("メイン画面で再生中", use(kind = SourceKind.REPLAY, playing = true))
        assertTrue("再生は位置の権限によらない", use(kind = SourceKind.REPLAY, playing = true, located = false))
        assertFalse("一時停止・終わり", use(kind = SourceKind.REPLAY))
        assertFalse("権限のない LIVE", use(kind = SourceKind.LIVE, located = false))
        // 設定・FILE・WP設定（mainShown が false）: LIVE でも再生中でもやめる
        assertFalse(use(main = false, kind = SourceKind.LIVE))
        assertFalse(use(main = false, kind = SourceKind.REPLAY, playing = true))
    }

    @Test
    fun turnsOffAfterTheWait() {
        val k = KeepScreen()
        k.onScene(true, 0)
        assertTrue(k.isOn(true, 5, 100 * min))
        assertNull("使う場面では待たない", k.nextChangeInMs(true, 5, 100 * min))
        // 一時停止
        k.onScene(false, 100 * min)
        assertTrue(k.isOn(true, 5, 100 * min))
        assertEquals(5 * min, k.nextChangeInMs(true, 5, 100 * min))
        assertTrue(k.isOn(true, 5, 105 * min - 1))
        assertEquals(1L, k.nextChangeInMs(true, 5, 105 * min - 1))
        assertFalse(k.isOn(true, 5, 105 * min))
        assertNull(k.nextChangeInMs(true, 5, 105 * min))
        // やめたあとに再生を始めたら、また点ける
        k.onScene(true, 200 * min)
        assertTrue(k.isOn(true, 5, 200 * min))
    }

    @Test
    fun movingBetweenOtherScenesDoesNotRestartTheWait() {
        val k = KeepScreen()
        k.onScene(true, 0)
        k.onScene(false, 10 * min)
        // 一時停止 → 設定 → FILE
        k.onScene(false, 12 * min)
        k.onScene(false, 14 * min)
        assertEquals(1 * min, k.nextChangeInMs(true, 5, 14 * min))
        assertFalse(k.isOn(true, 5, 15 * min))
    }

    @Test
    fun comingBackCancelsTheWait() {
        val k = KeepScreen()
        k.onScene(true, 0)
        k.onScene(false, 10 * min)
        k.onScene(true, 13 * min)
        assertNull(k.nextChangeInMs(true, 5, 13 * min))
        assertTrue(k.isOn(true, 5, 60 * min))
        // もう一度離れたら、そこから数え直す
        k.onScene(false, 60 * min)
        assertEquals(5 * min, k.nextChangeInMs(true, 5, 60 * min))
    }

    @Test
    fun offAndNoWait() {
        val k = KeepScreen()
        k.onScene(true, 0)
        // 設定が OFF: どの場面でも点けない
        assertFalse(k.isOn(false, 30, 0))
        k.onScene(false, min)
        assertFalse(k.isOn(false, 30, min))
        assertNull(k.nextChangeInMs(false, 30, min))
        // 「すぐ」: 離れたときにやめる
        assertFalse(k.isOn(true, 0, min))
        assertNull(k.nextChangeInMs(true, 0, min))
        k.onScene(true, 2 * min)
        assertTrue(k.isOn(true, 0, 2 * min))
    }

    @Test
    fun changingTheTimeCountsFromWhenItWasLeft() {
        val k = KeepScreen()
        k.onScene(true, 0)
        // 設定画面で 3 分たったところで、時間を変える
        k.onScene(false, 0)
        assertFalse("1 分に短くした: もう過ぎている", k.isOn(true, 1, 3 * min))
        assertEquals("10 分に長くした: 残り 7 分", 7 * min, k.nextChangeInMs(true, 10, 3 * min))
    }

    @Test
    fun openingInAnotherSceneCountsFromThen() {
        // アプリを開いて、最初に出たのが一時停止の REPLAY
        val k = KeepScreen()
        k.onScene(false, 50 * min)
        assertTrue(k.isOn(true, 5, 50 * min))
        assertFalse(k.isOn(true, 5, 55 * min))
    }
}
