package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.record.TrackRecording
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.wpAt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** FILE の画面を開いている間は、メイン画面が値を読まない（ScreenReading）。計算は続き、閉じたらすぐ最新が出る */
class ScreenReadingTest {

    private suspend fun settle() = repeat(3) { yield() }

    @Test
    fun mainReadsOnlyWhenVisibleAndNotCovered() {
        assertTrue(ScreenReading.main(onScreen = true, pickerOpen = false))
        assertFalse("FILE を開いている", ScreenReading.main(onScreen = true, pickerOpen = true))
        assertFalse("裏に回した", ScreenReading.main(onScreen = false, pickerOpen = false))
        assertFalse(ScreenReading.main(onScreen = false, pickerOpen = true))
    }

    @Test
    fun stopsWhileFileIsOpenAndShowsTheLatestOnClose() = runBlocking {
        val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"))
        e.setWaypoints(listOf(wpAt("A", 300.0), wpAt("B", 900.0)))
        val state = MutableStateFlow(e.state)
        fun move(k: Int) {
            state.value = e.onFix(fixAt(k * 1_000L, northM = k * 10.0, speed = 10f, bearing = 0f, acc = 4f), k * 1_000L)
        }
        val shown = ArrayList<NavState>()
        fun read(pickerOpen: Boolean) = launch { ScreenReading.follow(state, ScreenReading.main(true, pickerOpen)) { shown += it } }

        var job = read(pickerOpen = false)
        settle()
        for (k in 0 until 5) { move(k); settle() }
        assertEquals("始めの値と 5 点", 6, shown.size)

        // FILE を開く: 50 点進んでも、画面は 1 回も更新しない
        job.cancel()
        job = read(pickerOpen = true)
        settle()
        for (k in 5 until 55) { move(k); settle() }
        assertEquals(6, shown.size)
        // 計算は続いている: 開いている間に WP A に着いた
        assertTrue(state.value.waypoints[0].reached)
        assertFalse(shown.last().waypoints[0].reached)

        // 閉じる: 新しい点を待たずに、すぐ最新の値が 1 回で出る
        job.cancel()
        job = read(pickerOpen = false)
        settle()
        assertEquals(7, shown.size)
        assertEquals(state.value, shown.last())
        move(55); settle()
        assertEquals(8, shown.size)
        job.cancel()
    }
}
