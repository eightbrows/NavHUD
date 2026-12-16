package io.github.eightbrows.navhud.core.record

import io.github.eightbrows.navhud.core.sensor.BackgroundGps
import io.github.eightbrows.navhud.core.sensor.GpsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 軌跡の記録の決まり（TrackRecording。20261216-D04）。時計は数で置き換える（端末の経過時間 [ms]） */
class TrackRecordingTest {

    private val t0 = 5_000_000L

    @Test
    fun startPauseResumeStop() {
        val r = TrackRecording()
        // REPLAY では始められない
        assertFalse(r.canStart(live = false))
        assertTrue(r.canStart(live = true))
        // 記録していない: LIVE は「記録を開始」だけ、REPLAY は「LIVE の時だけ記録できます」の知らせだけ（20261216-D05）
        assertEquals(listOf(RecMenu.START), r.menu(live = true))
        assertEquals(listOf(RecMenu.LIVE_ONLY), r.menu(live = false))
        assertTrue(r.start(t0, 1_797_000_000_000L))
        assertEquals(RecState.RECORDING, r.state)
        assertFalse(r.canStart(live = true))
        assertFalse(r.start(t0, 0L))
        assertEquals(listOf(RecMenu.PAUSE, RecMenu.STOP_SAVE, RecMenu.CANCEL), r.menu(live = true))
        // 記録中は書く
        assertTrue(r.accepts())
        r.onWritten()
        r.onWritten()
        assertEquals(65_000L, r.elapsedMs(t0 + 65_000))
        // 一時停止: 書かない・時間を数えない
        r.pause(t0 + 65_000)
        assertEquals(RecState.PAUSED, r.state)
        assertFalse(r.accepts())
        assertEquals(listOf(RecMenu.RESUME, RecMenu.STOP_SAVE, RecMenu.CANCEL), r.menu(live = true))
        assertEquals(65_000L, r.elapsedMs(t0 + 300_000))
        assertNull(r.nextChangeInMs(t0 + 300_000))
        // 再開: 続きから数える
        r.resume(t0 + 300_000)
        assertTrue(r.accepts())
        assertEquals(75_500L, r.elapsedMs(t0 + 310_500))
        assertEquals(500L, r.nextChangeInMs(t0 + 310_500))
        r.onWritten()
        // 停止して保存: 書いた点の数
        assertEquals(RecStop.Saved(3), r.stop())
        assertEquals(RecState.IDLE, r.state)
        assertNull(r.startedWallMs)
        assertEquals(0L, r.elapsedMs(t0 + 400_000))
        // 記録していなければ止めるものはない
        assertNull(r.stop())
    }

    @Test
    fun noPointsKeepsNoFile() {
        val r = TrackRecording()
        r.start(t0, 0L)
        r.pause(t0 + 1_000)
        assertEquals(RecStop.Empty, r.stop())
    }

    @Test
    fun stopsAndSavesWhenGpsStops() {
        // GPS が止まるとき（REPLAY に切り替えた・閉じた・一覧から消した・通知の「終了」・裏の時間が過ぎた）は止めて保存する
        val r = TrackRecording()
        for (a in GpsAction.entries) assertFalse(r.stopsWith(a))
        r.start(t0, 0L)
        assertTrue(r.stopsWith(GpsAction.STOP))
        assertFalse(r.stopsWith(GpsAction.START))
        assertFalse(r.stopsWith(GpsAction.KEEP))
        r.pause(t0)
        assertTrue(r.stopsWith(GpsAction.STOP))
        // 裏に回っても、位置を取っている間（KEEP）は記録を続け、時間が過ぎたら（STOP）止める
        val g = BackgroundGps()
        g.onForeground()
        r.resume(t0)
        g.onBackground(t0, 120)
        assertFalse(r.stopsWith(g.action(live = true, granted = true, nowMs = t0 + 60_000)))
        assertTrue(r.stopsWith(g.action(live = true, granted = true, nowMs = t0 + 120_000)))
        // 無制限は時間では止めない。REPLAY に切り替えたら止める
        g.onBackground(t0, -1)
        assertFalse(r.stopsWith(g.action(live = true, granted = true, nowMs = t0 + 86_400_000)))
        assertTrue(r.stopsWith(g.action(live = false, granted = true, nowMs = t0 + 1)))
        // 閉じた（「戻る」2 回・一覧から消した・通知の「終了」）
        g.stopNow()
        assertTrue(r.stopsWith(g.action(live = true, granted = true, nowMs = t0 + 1)))
    }

    @Test
    fun labelsAndFileName() {
        // 記録していない: 「--:--」。記録中・一時停止中: 1 時間未満は分:秒、1 時間からは時:分:秒（20261216-D05）
        assertEquals("--:--", TrackRecording.timeText(RecState.IDLE, 754_999))
        assertEquals("12:34", TrackRecording.timeText(RecState.RECORDING, 754_999))
        assertEquals("0:05", TrackRecording.timeText(RecState.PAUSED, 5_000))
        assertEquals("59:59", TrackRecording.timeText(RecState.RECORDING, 3_599_999))
        assertEquals("1:00:00", TrackRecording.timeText(RecState.RECORDING, 3_600_000))
        assertEquals("1:02:34", TrackRecording.timeText(RecState.PAUSED, 3_754_000))
        assertEquals("10:00:00", TrackRecording.timeText(RecState.RECORDING, 36_000_000))
        // 記録を始めた日時（端末のタイムゾーン）
        val ms = java.time.ZonedDateTime.of(2026, 12, 16, 9, 41, 5, 0, ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
        assertEquals("navhud_20261216_094105.csv", TrackRecording.fileName(ms, ZoneId.of("Asia/Tokyo")))
    }
}
