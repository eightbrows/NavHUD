package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.settings.NavSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 再生位置のスライダーの長押しからのコマ送り（SeekSteps。20261218-D02）: 指の動いた量から時刻を決める・始めと終わりで止まる・シークをまとめる */
class SeekStepsTest {

    private val start = 1_000_000L
    private val end = start + 3_600_000L
    private val base = start + 1_800_000L

    /** 1dp = 2px の画面（8dp = 16px）。指は 500px の所から */
    private fun steps(baseMs: Long = base, shownMs: Long = baseMs, sec: Int = 5) = SeekSteps(start, end, baseMs, shownMs, 500f, 16f, sec * 1000L)

    @Test
    fun eightDpIsFiveSeconds() {
        assertEquals(8f, Tuning.SEEK_STEP_DP)
        assertEquals(5, NavSettings().seekStepSec)
        val s = steps()
        // 8dp に届くまでは変わらない。上へ 8dp で 5 秒進む
        assertFalse(s.move(500f - 15.9f))
        assertEquals(base, s.timeMs)
        assertTrue(s.move(500f - 16f))
        assertEquals(base + 5_000, s.timeMs)
        // まとめて動いても、8dp ごとに 5 秒（上へ 8 × 10 dp = 50 秒）
        assertTrue(s.move(500f - 160f))
        assertEquals(base + 50_000, s.timeMs)
        // 下へ動かすと戻る: 始めの所より 8 × 3 dp 下で、15 秒前
        assertTrue(s.move(500f + 48f))
        assertEquals(base - 15_000, s.timeMs)
        assertEquals((base - 15_000 - start).toFloat() / (end - start), s.fraction)
    }

    @Test
    fun noFlickerAtTheBoundary() {
        // 進んだ所（8dp）で指が 1px ずつ揺れても、行ったり来たりしない。8dp 戻したら戻る
        val s = steps()
        s.move(484f)
        for (k in 0..20) assertFalse(s.move(484f + (k % 3 - 1)))
        assertEquals(base + 5_000, s.timeMs)
        assertTrue(s.move(500f))
        assertEquals(base, s.timeMs)
    }

    @Test
    fun stopsAtTheStartAndTheEnd() {
        val s = steps(baseMs = end - 12_000)
        s.move(500f - 16f * 2)
        assertEquals(end - 2_000, s.timeMs)
        s.move(500f - 16f * 3)
        assertEquals(end, s.timeMs)
        assertEquals(1f, s.fraction)
        // 端に着いたあとは変わらない。返したら、その 1 コマ目から戻る
        assertFalse(s.move(500f - 16f * 20))
        assertEquals(end, s.timeMs)
        assertTrue(s.move(500f - 16f * 19))
        assertEquals(end - 5_000, s.timeMs)
        val t = steps(baseMs = start + 7_000)
        t.move(500f + 16f * 50)
        assertEquals(start, t.timeMs)
        assertEquals(0f, t.fraction)
        // 始まりの時刻も範囲に収める
        assertEquals(end, steps(baseMs = end + 99_000).timeMs)
    }

    @Test
    fun fastMovesAreBundledAndTheLastIsAlwaysSought() {
        // 4 ms ごとに 1 コマずつ、1 秒（250 コマ）動かす。シークは 1 秒に十数回まで、いつもその時いちばん新しいコマ
        val s = steps()
        val sought = mutableListOf<Pair<Long, Long>>()
        var now = 10_000L
        for (k in 1..250) {
            now += 4
            s.move(500f - 16f * k)
            s.due(now)?.let { sought += now to it; assertEquals(s.timeMs, it) }
        }
        assertTrue("${sought.size}", sought.size in 10..14)
        assertTrue(sought.zipWithNext().all { (a, b) -> b.first - a.first >= Tuning.SEEK_STEP_MIN_GAP_MS })
        // 指が止まっても、間があいたら残りのコマへ必ずシークする
        assertTrue(sought.last().second < s.timeMs)
        val wait = s.waitMs(now)!!
        assertTrue(wait in 1..Tuning.SEEK_STEP_MIN_GAP_MS)
        assertNull(s.due(now + wait - 1))
        assertEquals(base + 250 * 5_000L, s.due(now + wait))
        assertNull(s.waitMs(now + wait))
        assertNull(s.release())
        // 間があく前に指を離しても、最後のコマへシークする
        s.move(500f - 16f * 251)
        assertNull(s.due(now + wait + 1))
        assertEquals(base + 251 * 5_000L, s.release())
        assertNull(s.release())
    }

    @Test
    fun nothingToSeekWithoutAChange() {
        // 今の時刻から始めて動かさなければ、シークしない（長押しして離しただけ）
        val s = steps()
        assertNull(s.waitMs(0))
        assertNull(s.due(0))
        assertNull(s.release())
        // まとめている間に元のコマへ戻ったら、シークは要らない
        s.move(484f)
        assertEquals(base + 5_000, s.due(0))
        s.move(468f)
        s.move(484f)
        assertNull(s.waitMs(10))
        assertNull(s.release())
        // 触った所から始めるときは、動かさなくても、すぐその時刻へ
        val t = steps(baseMs = base + 60_000, shownMs = base)
        assertEquals(0L, t.waitMs(5))
        assertEquals(base + 60_000, t.due(5))
    }

    @Test
    fun longPressIsDecidedByTheTimeOfEachMove() {
        // 0.4 秒にしたとき: 0.4 秒までに 8dp（16px）より動いたらドラッグ。それまでに動かなければ長押し
        fun press() = SeekPress(downMs = 1_000, downX = 50f, downY = 500f, slopPx = 16f, longPressMs = 400)
        assertEquals(1_400L, press().deadlineMs)
        val still = press()
        assertEquals(SeekPress.Kind.WAITING, still.move(1_100, 50f, 510f))
        assertEquals(SeekPress.Kind.WAITING, still.move(1_400, 50f, 516f))
        still.still()
        assertEquals(SeekPress.Kind.STEPS, still.kind)
        assertEquals(516f, still.y)
        val drag = press()
        assertEquals(SeekPress.Kind.DRAG, drag.move(1_300, 50f, 516.5f))
        // 一度決まったら変わらない
        drag.still()
        assertEquals(SeekPress.Kind.DRAG, drag.move(2_000, 50f, 500f))
        // 横に大きく動いてもドラッグ
        assertEquals(SeekPress.Kind.DRAG, press().move(1_200, 80f, 500f))
        // まとめて遅れて届いても、動きの時刻で決める: 時間が来たあとに動き始めた指は長押し。数え始めは、時間が来る前の位置
        val late = press()
        late.move(1_390, 50f, 504f)
        assertEquals(SeekPress.Kind.STEPS, late.move(1_410, 50f, 490f))
        assertEquals(504f, late.y)
        // 時間が来る前から動いていた指はドラッグ
        val moving = press()
        for (k in 1..60) moving.move(1_000L + k * 10, 50f, 500f - k * 1.2f)
        assertEquals(SeekPress.Kind.DRAG, moving.kind)
        // 途中の点が届かず、時間の前と後の 2 点だけのときは、来た時刻（1,400）の位置を間から決める（1,450 で 54px なら 48px、17px なら 15.1px）
        assertEquals(SeekPress.Kind.DRAG, press().move(1_450, 50f, 446f))
        assertEquals(SeekPress.Kind.STEPS, press().move(1_450, 50f, 483f))
    }

    @Test
    fun longPressTimeOfTheSettingIsUsed() {
        // 設定「コマ送りに入る長押しの時間」（20261219-D01）: その時間まではふつうのドラッグ、過ぎてから動いたら長押し
        assertEquals(800, NavSettings().seekStepPressMs)
        assertEquals(listOf(400, 600, 800, 1000, 1500), NavSettings.SEEK_STEP_PRESS_CHOICES_MS)
        for (ms in NavSettings.SEEK_STEP_PRESS_CHOICES_MS) {
            fun press() = SeekPress(1_000, 50f, 500f, 16f, ms.toLong()).also { it.move(1_000L + ms - 10, 50f, 500f) }
            assertEquals(1_000L + ms, press().deadlineMs)
            assertEquals("$ms", SeekPress.Kind.WAITING, press().move(1_000L + ms, 50f, 500f))
            assertEquals("$ms", SeekPress.Kind.DRAG, press().move(1_000L + ms, 50f, 540f))
            assertEquals("$ms", SeekPress.Kind.STEPS, press().move(1_000L + ms + 200, 50f, 540f))
        }
    }

    @Test
    fun secondsOfTheSettingAreUsed() {
        // 設定「コマ送りの秒数」（20261219-D01）: 8dp ごとにその秒数。始めと終わりで止まるのも同じ
        assertEquals(listOf(1, 2, 5, 10, 15, 30, 60), NavSettings.SEEK_STEP_CHOICES_SEC)
        for (sec in NavSettings.SEEK_STEP_CHOICES_SEC) {
            val s = steps(sec = sec)
            assertTrue(s.move(500f - 16f * 3))
            assertEquals(base + sec * 3_000L, s.timeMs)
            assertTrue(s.move(500f + 16f))
            assertEquals(base - sec * 1_000L, s.timeMs)
            s.move(500f - 16f * 5_000)
            assertEquals(end, s.timeMs)
        }
    }

    @Test
    fun startsFromNowNearTheThumbOrFromTheTouchedPlace() {
        // つまみの中心から 24dp（48px）の中なら今の時刻、外なら触った所の時刻
        assertEquals(24f, Tuning.SEEK_STEP_GRAB_DP)
        for ((y, want) in listOf(400f to 1L, 448f to 1L, 352f to 1L, 449f to 2L, 300f to 2L))
            assertEquals("$y", want, SeekSteps.baseMs(y, 400f, 48f, nowMs = 1L, touchedMs = 2L))
    }

    @Test
    fun clearEndsTheDragWithoutASeek() {
        val d = SeekDrag()
        d.move(0.4f)
        d.clear()
        assertFalse(d.dragging)
        assertNull(d.release(start, end))
        assertEquals(0.7f, d.shown(0.7f))
    }
}
