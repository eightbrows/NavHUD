package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.record.RecState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * 位置のサービスの通知の決まり（GpsNotice。20261216-D04。D06 から上段は位置取得・下段は記録）: 前 / 裏で時間あり / 無制限 ×
 * 記録なし / 記録中 / 一時停止中 の作り分けと、残りの時間の 15 秒刻み（D07 から分・秒とも 2 桁の「04:45後に停止」）。時計は数で置き換える
 */
class GpsNoticeTest {

    private val t0 = 2_000_000L

    private val fg = GpsNoticeState(foreground = true)
    private val bg = GpsNoticeState(foreground = false, untilMs = t0 + 285_000)
    private val un = GpsNoticeState(foreground = false, unlimited = true)

    @Test
    fun topIsPositionBottomIsRecording() {
        for (rec in RecState.entries) {
            // 上段: 前・無制限は「位置取得中 ・ アプリ終了まで」、裏で時間ありは「位置取得中 ・ 04:45後に停止」（記録の状態によらない）
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.UntilExit, rec), GpsNotice.lines(fg.copy(rec = rec), t0))
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.UntilExit, rec), GpsNotice.lines(un.copy(rec = rec), t0))
            assertEquals("$rec", GpsNoticeLines(GpsNoticeTop.Left(285), rec), GpsNotice.lines(bg.copy(rec = rec), t0))
        }
        // 分・秒とも 2 桁（20261216-D07）
        assertEquals("04:45", GpsNotice.minSec(285))
        assertEquals("30:00", GpsNotice.minSec(1800))
        assertEquals("00:15", GpsNotice.minSec(15))
        assertEquals("00:00", GpsNotice.minSec(0))
    }

    /** strings.xml の上段の文（日本語・英語）に残りの時間を入れた形（20261216-D07: 「位置取得中 ・ 04:45後に停止」） */
    private fun topLeft(lang: String, sec: Int): String {
        val xml = File("src/main/res/$lang/strings.xml").readText()
        val f = Regex("""<string name="notif_top_left">([^<]*)</string>""").find(xml)!!.groupValues[1]
        return f.replace("%1\$s", GpsNotice.minSec(sec))
    }

    @Test
    fun topTextIsShort() {
        assertEquals("位置取得中 ・ 04:45後に停止", topLeft("values-ja", 285))
        assertEquals("Getting position · stops in 04:45", topLeft("values", 285))
        // 30 分: 30:00 から 15 秒ごとに減る（00:15 まで）
        val b = GpsNoticeState(foreground = false, untilMs = t0 + 1_800_000)
        val shown = (0..1_800).map { s -> (GpsNotice.lines(b, t0 + s * 1_000L).top as? GpsNoticeTop.Left)?.leftSec }.distinct()
        assertEquals((1_800 downTo 0 step 15).toList(), shown)
        assertEquals("位置取得中 ・ 30:00後に停止", topLeft("values-ja", shown.first()!!))
        assertEquals("位置取得中 ・ 29:45後に停止", topLeft("values-ja", shown[1]!!))
        assertEquals("位置取得中 ・ 00:15後に停止", topLeft("values-ja", shown[shown.size - 2]!!))
        assertEquals("Getting position · stops in 30:00", topLeft("values", 1_800))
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
