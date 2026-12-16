package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.record.RecState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 位置のサービスの通知の決まり（GpsNotice。20261216-D04。D06 から上段は位置取得・下段は記録）: 前 / 裏で時間あり / 無制限 ×
 * 記録なし / 記録中 / 一時停止中 の作り分けと、残りの時間の 15 秒刻み。時計は数で置き換える
 */
class GpsNoticeTest {

    private val t0 = 2_000_000L

    private val fg = GpsNoticeState(foreground = true)
    private val bg = GpsNoticeState(foreground = false, untilMs = t0 + 285_000)
    private val un = GpsNoticeState(foreground = false, unlimited = true)

    @Test
    fun topIsPositionBottomIsRecording() {
        for (rec in RecState.entries) {
            // 上段: 前・無制限は「位置取得中 ・ アプリ終了まで」、裏で時間ありは「位置取得中 ・ あと 4:45 で取得停止」（記録の状態によらない）
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.UntilExit, rec), GpsNotice.lines(fg.copy(rec = rec), t0))
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.UntilExit, rec), GpsNotice.lines(un.copy(rec = rec), t0))
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.Left(285), rec), GpsNotice.lines(bg.copy(rec = rec), t0))
        }
        assertEquals("4:45", GpsNotice.minSec(285))
        assertEquals("30:00", GpsNotice.minSec(1800))
    }

    @Test
    fun leftTimeStepsOf15Seconds() {
        val b = GpsNoticeState(foreground = false, untilMs = t0 + 300_000)
        fun top(now: Long) = GpsNotice.lines(b, now).top
        assertEquals(GpsNoticeTop.Left(300), top(t0))
        assertEquals(GpsNoticeTop.Left(300), top(t0 + 14_999))
        assertEquals(GpsNoticeTop.Left(285), top(t0 + 15_000))
        assertEquals(GpsNoticeTop.Left(15), top(t0 + 299_000))
        // 書き換えるのは刻みが変わるときだけ（前・無制限・時間切れは、状態が変わるまで書き換えない）
        assertEquals(15_000L, GpsNotice.nextChangeInMs(b, t0))
        assertEquals(14_500L, GpsNotice.nextChangeInMs(b, t0 + 500))
        assertNull(GpsNotice.nextChangeInMs(fg, t0))
        assertNull(GpsNotice.nextChangeInMs(un, t0))
        assertNull(GpsNotice.nextChangeInMs(b, t0 + 300_000))
        // 記録の状態は刻みに関係しない（記録の時間は出さない）
        assertEquals(GpsNotice.nextChangeInMs(b, t0), GpsNotice.nextChangeInMs(b.copy(rec = RecState.RECORDING), t0))
    }

    @Test
    fun followsBackgroundGps() {
        val g = BackgroundGps()
        g.onForeground()
        g.onBackground(t0, 300)
        val st = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited, rec = RecState.RECORDING)
        assertEquals(GpsNoticeLines(GpsNoticeTop.Left(300), RecState.RECORDING), GpsNotice.lines(st, t0))
        g.onBackground(t0, -1)
        val u = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited, rec = RecState.PAUSED)
        assertEquals(GpsNoticeLines(GpsNoticeTop.UntilExit, RecState.PAUSED), GpsNotice.lines(u, t0))
    }
}
