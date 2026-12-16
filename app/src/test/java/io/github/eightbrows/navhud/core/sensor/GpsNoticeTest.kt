package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.record.RecState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 位置のサービスの通知の決まり（GpsNotice。20261216-D04。D05 から 2 行）: 1 行目はいつも「位置取得中」、2 行目の作り分け
 * （記録の状態 × 前 / 裏で時間あり / 無制限）と、残りの時間の 15 秒刻み。時計は数で置き換える
 */
class GpsNoticeTest {

    private val t0 = 2_000_000L

    private val fg = GpsNoticeState(foreground = true)
    private val bg = GpsNoticeState(foreground = false, untilMs = t0 + 285_000)
    private val un = GpsNoticeState(foreground = false, unlimited = true)

    private fun line(s: GpsNoticeState, rec: RecState, now: Long = t0) = GpsNotice.line(s.copy(rec = rec), now)

    @Test
    fun secondLineByState() {
        val left = GpsNoticePart.Left(285)
        // 記録していない: 前・無制限は「記録なし」、裏で時間ありは「あと 4:45 で停止」
        assertEquals(listOf(GpsNoticePart.NoRecord), line(fg, RecState.IDLE))
        assertEquals(listOf(GpsNoticePart.NoRecord), line(un, RecState.IDLE))
        assertEquals(listOf(left), line(bg, RecState.IDLE))
        // 記録中: 裏で時間ありは「記録中 ・ あと 4:45 で停止」、前・無制限は「記録中 ・ 終了を押すまで」
        assertEquals(listOf(GpsNoticePart.Recording, left), line(bg, RecState.RECORDING))
        assertEquals(listOf(GpsNoticePart.Recording, GpsNoticePart.UntilExit), line(fg, RecState.RECORDING))
        assertEquals(listOf(GpsNoticePart.Recording, GpsNoticePart.UntilExit), line(un, RecState.RECORDING))
        // 一時停止中: 「記録を一時停止中」、裏で時間ありなら残りの時間を続ける
        assertEquals(listOf(GpsNoticePart.Paused), line(fg, RecState.PAUSED))
        assertEquals(listOf(GpsNoticePart.Paused), line(un, RecState.PAUSED))
        assertEquals(listOf(GpsNoticePart.Paused, left), line(bg, RecState.PAUSED))
        assertEquals("4:45", GpsNotice.minSec(285))
        assertEquals("30:00", GpsNotice.minSec(1800))
    }

    @Test
    fun leftTimeStepsOf15Seconds() {
        val b = GpsNoticeState(foreground = false, untilMs = t0 + 300_000)
        assertEquals(listOf(GpsNoticePart.Left(300)), GpsNotice.line(b, t0))
        assertEquals(listOf(GpsNoticePart.Left(300)), GpsNotice.line(b, t0 + 14_999))
        assertEquals(listOf(GpsNoticePart.Left(285)), GpsNotice.line(b, t0 + 15_000))
        assertEquals(listOf(GpsNoticePart.Left(15)), GpsNotice.line(b, t0 + 299_000))
        // 直すのは刻みが変わるときだけ
        assertEquals(15_000L, GpsNotice.nextChangeInMs(b, t0))
        assertEquals(14_500L, GpsNotice.nextChangeInMs(b, t0 + 500))
        assertNull(GpsNotice.nextChangeInMs(fg, t0))
        assertNull(GpsNotice.nextChangeInMs(un, t0))
        assertNull(GpsNotice.nextChangeInMs(b, t0 + 300_000))
    }

    @Test
    fun followsBackgroundGps() {
        // 画面が BackgroundGps から作る状態（初期値の 5 分・無制限）
        val g = BackgroundGps()
        g.onForeground()
        g.onBackground(t0, 300)
        val st = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited, rec = RecState.RECORDING)
        assertEquals(listOf(GpsNoticePart.Recording, GpsNoticePart.Left(300)), GpsNotice.line(st, t0))
        g.onBackground(t0, -1)
        val u = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited, rec = RecState.RECORDING)
        assertEquals(listOf(GpsNoticePart.Recording, GpsNoticePart.UntilExit), GpsNotice.line(u, t0))
    }
}
