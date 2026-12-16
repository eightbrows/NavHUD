package io.github.eightbrows.navhud.core.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 裏に回ったあとも位置を取り続ける決まり（BackgroundGps。20261216-D03）。時計は数で置き換える（端末の経過時間 [ms]）
 */
class BackgroundGpsTest {

    private val t0 = 1_000_000L

    private fun live(g: BackgroundGps, now: Long) = g.action(live = true, granted = true, nowMs = now)

    @Test
    fun keepsForTheSetTimeThenStops() {
        val g = BackgroundGps()
        assertEquals(GpsAction.STOP, live(g, t0))
        g.onForeground()
        assertEquals(GpsAction.START, live(g, t0))
        // HOME（初期値 2 分）: 2 分の間は続ける（始めはしない）
        g.onBackground(t0, 120)
        assertEquals(GpsAction.KEEP, live(g, t0))
        assertEquals(GpsAction.KEEP, live(g, t0 + 30_000))
        assertEquals(GpsAction.KEEP, live(g, t0 + 119_999))
        assertEquals(120_000L, g.remainingMs(t0))
        assertEquals(90_000L, g.remainingMs(t0 + 30_000))
        // 2 分で止める
        assertEquals(GpsAction.STOP, live(g, t0 + 120_000))
        assertNull(g.remainingMs(t0 + 120_000))
        assertFalse(g.wanted(t0 + 150_000))
        // 止めたあと戻った: 今までどおり始める（付け直す）
        g.onForeground()
        assertEquals(GpsAction.START, live(g, t0 + 150_000))
    }

    @Test
    fun returningInTimeKeepsRunning() {
        val g = BackgroundGps()
        g.onForeground()
        g.onBackground(t0, 120)
        // 30 秒で戻る: 続けたまま（START は「動いていればそのまま」）
        g.onForeground()
        assertEquals(GpsAction.START, live(g, t0 + 30_000))
        assertNull(g.remainingMs(t0 + 30_000))
        // もう一度 HOME: そこから 2 分数え直す
        g.onBackground(t0 + 60_000, 120)
        assertEquals(GpsAction.KEEP, live(g, t0 + 179_999))
        assertEquals(GpsAction.STOP, live(g, t0 + 180_000))
    }

    @Test
    fun choices() {
        // しない（0）: 裏に回るとすぐ止める（D02 と同じ）
        BackgroundGps().apply {
            onForeground()
            onBackground(t0, 0)
            assertEquals(GpsAction.STOP, live(this, t0))
            assertNull(remainingMs(t0))
        }
        // 1・5・10 分
        for (sec in listOf(60, 300, 600)) BackgroundGps().apply {
            onForeground()
            onBackground(t0, sec)
            assertEquals("$sec", GpsAction.KEEP, live(this, t0 + sec * 1000L - 1))
            assertEquals("$sec", GpsAction.STOP, live(this, t0 + sec * 1000L))
        }
    }

    @Test
    fun unlimitedKeepsUntilStopped() {
        // 無制限（-1。20261216-D04）: 10 分を過ぎても、1 日たっても続ける。タイマーは要らない（残りは null）
        val g = BackgroundGps()
        g.onForeground()
        g.onBackground(t0, -1)
        assertTrue(g.unlimited)
        assertEquals(GpsAction.KEEP, live(g, t0 + 600_001))
        assertEquals(GpsAction.KEEP, live(g, t0 + 86_400_000))
        assertNull(g.remainingMs(t0 + 1))
        // REPLAY に切り替えた・権限がなくなった: 止める
        assertEquals(GpsAction.STOP, g.action(live = false, granted = true, nowMs = t0 + 1))
        assertEquals(GpsAction.STOP, g.action(live = true, granted = false, nowMs = t0 + 1))
        // 戻れば前の扱い（無制限ではない）
        g.onForeground()
        assertFalse(g.unlimited)
        assertEquals(GpsAction.START, live(g, t0 + 2))
        // 閉じた（「戻る」2 回・一覧から消した・通知の「終了」）: すぐ止める
        g.onBackground(t0 + 3, -1)
        g.stopNow()
        assertFalse(g.unlimited)
        assertEquals(GpsAction.STOP, live(g, t0 + 4))
    }

    @Test
    fun stopsAtOnce() {
        // アプリを閉じた（「戻る」・最近のアプリの一覧から消した）: 時間を待たずに止める
        val g = BackgroundGps()
        g.onForeground()
        g.stopNow()
        assertEquals(GpsAction.STOP, live(g, t0))
        // 裏で続けている途中で閉じた
        g.onForeground()
        g.onBackground(t0, 300)
        assertEquals(GpsAction.KEEP, live(g, t0 + 1_000))
        g.stopNow()
        assertEquals(GpsAction.STOP, live(g, t0 + 1_000))
        // LIVE でない（REPLAY に切り替えた）・位置の許可がない: 前にあっても止める
        g.onForeground()
        assertEquals(GpsAction.STOP, g.action(live = false, granted = true, nowMs = t0))
        assertEquals(GpsAction.STOP, g.action(live = true, granted = false, nowMs = t0))
        // 裏で続けている間に REPLAY になっても止める
        g.onBackground(t0, 120)
        assertEquals(GpsAction.STOP, g.action(live = false, granted = true, nowMs = t0 + 1_000))
        assertTrue(g.wanted(t0 + 1_000))
    }
}
