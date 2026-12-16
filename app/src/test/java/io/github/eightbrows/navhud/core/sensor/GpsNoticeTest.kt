package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.record.RecState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 位置のサービスの通知の文の決まり（GpsNotice。20261216-D04）。時計は数で置き換える */
class GpsNoticeTest {

    private val t0 = 2_000_000L

    @Test
    fun foregroundBackgroundUnlimited() {
        assertEquals(GpsNoticeText.Foreground, GpsNotice.text(GpsNoticeState(), t0))
        assertEquals(GpsNoticeText.Foreground, GpsNotice.text(GpsNoticeState(rec = RecState.RECORDING), t0))
        val bg = GpsNoticeState(foreground = false, untilMs = t0 + 120_000)
        assertEquals(GpsNoticeText.Background(120), GpsNotice.text(bg, t0))
        // 15 秒の刻みに切り上げる（1:45 は残り 90 秒を超え 105 秒まで）
        assertEquals(GpsNoticeText.Background(120), GpsNotice.text(bg, t0 + 14_999))
        assertEquals(GpsNoticeText.Background(105), GpsNotice.text(bg, t0 + 15_000))
        assertEquals(GpsNoticeText.Background(105), GpsNotice.text(bg, t0 + 29_999))
        assertEquals(GpsNoticeText.Background(15), GpsNotice.text(bg, t0 + 119_000))
        assertEquals(GpsNoticeText.Background(0), GpsNotice.text(bg, t0 + 121_000))
        assertEquals("1:45", GpsNotice.minSec(105))
        assertEquals("10:00", GpsNotice.minSec(600))
        assertEquals(GpsNoticeText.Unlimited, GpsNotice.text(GpsNoticeState(foreground = false, unlimited = true), t0))
    }

    @Test
    fun refreshesOnlyWhenTheStepChanges() {
        val bg = GpsNoticeState(foreground = false, untilMs = t0 + 120_000)
        assertEquals(15_000L, GpsNotice.nextChangeInMs(bg, t0))
        assertEquals(14_500L, GpsNotice.nextChangeInMs(bg, t0 + 500))
        assertEquals(15_000L, GpsNotice.nextChangeInMs(bg, t0 + 15_000))
        // 直したあとの値は 1 つ下の刻み
        val at = t0 + 500 + 14_500
        assertEquals(GpsNoticeText.Background(105), GpsNotice.text(bg, at))
        // 前・無制限・時間切れは直さない
        assertNull(GpsNotice.nextChangeInMs(GpsNoticeState(), t0))
        assertNull(GpsNotice.nextChangeInMs(GpsNoticeState(foreground = false, unlimited = true), t0))
        assertNull(GpsNotice.nextChangeInMs(bg, t0 + 120_000))
    }

    @Test
    fun followsBackgroundGps() {
        // 画面が BackgroundGps から作る状態
        val g = BackgroundGps()
        g.onForeground()
        g.onBackground(t0, 300)
        val st = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited)
        assertEquals(GpsNoticeText.Background(300), GpsNotice.text(st, t0))
        g.onBackground(t0, -1)
        val un = GpsNoticeState(foreground = g.foreground, untilMs = g.remainingMs(t0)?.let { t0 + it }, unlimited = g.unlimited)
        assertEquals(GpsNoticeText.Unlimited, GpsNotice.text(un, t0))
    }
}
