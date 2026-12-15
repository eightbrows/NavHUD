package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * REPLAY が自動で止まったことの知らせ（AutoPauseNotice。20261216-D03）: いつ点滅を始めて、いつやめるか。時計は数で置き換える
 */
class AutoPauseNoticeTest {

    private val t0 = 5_000_000L

    @Test
    fun blinksAfterReturnOnlyWhenItWasPlaying() {
        val n = AutoPauseNotice()
        // 再生中に HOME → 戻る: 知らせる
        n.onBackground(wasPlaying = true, nowMs = t0)
        assertFalse(n.active(t0 + 5_000))
        n.onForeground(t0 + 10_000)
        assertTrue(n.active(t0 + 10_000))
        assertEquals(t0 + 10_000, n.sinceMs)
        // 自分で一時停止してから HOME → 戻る: 知らせない
        val m = AutoPauseNotice()
        m.onBackground(wasPlaying = false, nowMs = t0)
        m.onForeground(t0 + 10_000)
        assertFalse(m.active(t0 + 10_000))
        assertFalse(m.lit(t0 + 10_000))
        assertNull(m.nextChangeInMs(t0 + 10_000))
    }

    @Test
    fun shortFlashEveryFewSeconds() {
        val n = AutoPauseNotice()
        n.onBackground(true, t0)
        val r = t0 + 1_000
        n.onForeground(r)
        val period = Tuning.REPLAY_AUTO_PAUSE_FLASH_PERIOD_MS
        val flash = Tuning.REPLAY_AUTO_PAUSE_FLASH_MS
        assertEquals(3_000L, period)
        assertTrue(flash in 200L..600L)
        // 戻ってすぐ光る → flash で消える → period でまた光る
        assertTrue(n.lit(r))
        assertTrue(n.lit(r + flash - 1))
        assertFalse(n.lit(r + flash))
        assertFalse(n.lit(r + period - 1))
        assertTrue(n.lit(r + period))
        assertEquals(flash, n.nextChangeInMs(r))
        assertEquals(period - flash, n.nextChangeInMs(r + flash))
        // 光っている時間は 3 秒のうち短く（数秒に 1 回、短く光る）
        val litMs = (0 until period step 10).count { n.lit(r + it) } * 10
        assertEquals(flash, litMs.toLong())
    }

    @Test
    fun stopsAfterTwoMinutes() {
        val n = AutoPauseNotice()
        n.onBackground(true, t0)
        n.onForeground(t0)
        val show = Tuning.REPLAY_AUTO_PAUSE_NOTICE_MS
        assertEquals(120_000L, show)
        assertTrue(n.active(t0 + show - 1))
        assertFalse(n.active(t0 + show))
        assertFalse(n.lit(t0 + show))
        assertNull(n.nextChangeInMs(t0 + show))
        // 終わりの直前: 次の変わり目は終わり
        assertEquals(1L, n.nextChangeInMs(t0 + show - 1))
        // 終わったあと（自分で止めたまま）HOME → 戻る: もう知らせない
        n.onBackground(false, t0 + show + 1_000)
        n.onForeground(t0 + show + 5_000)
        assertFalse(n.active(t0 + show + 5_000))
    }

    @Test
    fun clearStopsAtOnce() {
        // 再生を押した・LIVE に切り替えた・ほかの軌跡を読み込んだ
        val n = AutoPauseNotice()
        n.onBackground(true, t0)
        n.onForeground(t0 + 1_000)
        n.clear()
        assertFalse(n.active(t0 + 1_000))
        assertNull(n.sinceMs)
        // 裏にいる間に clear（読み込んだなど）: 戻っても知らせない
        n.onBackground(true, t0 + 2_000)
        n.clear()
        n.onForeground(t0 + 3_000)
        assertFalse(n.active(t0 + 3_000))
    }

    @Test
    fun backgroundAgainWhileBlinkingBlinksAgainOnReturn() {
        val n = AutoPauseNotice()
        n.onBackground(true, t0)
        n.onForeground(t0 + 1_000)
        // 点滅中にもう一度 HOME（一時停止のまま）→ 戻る: 戻った所から知らせ直す
        n.onBackground(false, t0 + 30_000)
        assertFalse(n.active(t0 + 40_000))
        n.onForeground(t0 + 60_000)
        assertEquals(t0 + 60_000, n.sinceMs)
        assertTrue(n.active(t0 + 60_000 + 119_000))
    }
}
