package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.view.ScreenBrightness.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 画面の明るさの切り替え: タップで 1 と 2、長押しで全点灯、全点灯からのタップで直前の方 */
class ScreenBrightnessTest {

    private val s = NavSettings(screenBrightness1Pct = 60, screenBrightness2Pct = 3)

    @Test
    fun startsWithOneThatFollowsTheDevice() {
        val b = ScreenBrightness()
        assertEquals(Slot.ONE, b.slot)
        assertFalse(b.full)
        assertEquals(ScreenBrightness.WINDOW_SYSTEM, ScreenBrightness.windowValue(b.pct(NavSettings())), 0f)
    }

    @Test
    fun tapSwitchesBetweenOneAndTwo() {
        val pcts = generateSequence(ScreenBrightness()) { it.tap() }.take(5).map { it.pct(s) }.toList()
        assertEquals(listOf(60, 3, 60, 3, 60), pcts)
        assertEquals(10, ScreenBrightness().tap().pct(NavSettings()))
    }

    @Test
    fun longPressIsFullAndTapGoesBackToTheLastOne() {
        for (before in listOf(ScreenBrightness(), ScreenBrightness().tap())) {
            val full = before.longPress()
            assertTrue(full.full)
            assertEquals(100, full.pct(s))
            // もう一度の長押しは全点灯のまま。直前の方も忘れない
            assertEquals(full, full.longPress())
            assertEquals(before, full.tap())
            assertEquals(before, full.longPress().tap())
        }
    }

    @Test
    fun changingTheValueInUseChangesTheBrightnessAtOnce() {
        val two = ScreenBrightness().tap()
        assertEquals(50, two.pct(s.copy(screenBrightness2Pct = 50)))
        // 使っていない方・全点灯の間は変わらない
        assertEquals(3, two.pct(s.copy(screenBrightness1Pct = 50)))
        assertEquals(100, two.longPress().pct(s.copy(screenBrightness1Pct = 50, screenBrightness2Pct = 50)))
    }

    @Test
    fun windowValueOfEveryChoice() {
        assertEquals(-1f, ScreenBrightness.windowValue(NavSettings.SCREEN_BRIGHTNESS_SYSTEM), 0f)
        assertEquals(0.01f, ScreenBrightness.windowValue(1), 1e-6f)
        assertEquals(0.1f, ScreenBrightness.windowValue(10), 1e-6f)
        assertEquals(1f, ScreenBrightness.windowValue(100), 0f)
        // % は必ず 0 より大きい（0 は端末によって画面が消える）
        val values = NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT.drop(1).map(ScreenBrightness::windowValue)
        assertTrue(values.all { it > 0f && it <= 1f })
        assertEquals(values.sorted(), values)
    }
}
