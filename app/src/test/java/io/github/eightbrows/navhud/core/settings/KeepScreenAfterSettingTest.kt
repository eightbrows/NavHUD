package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「止めた後も点けておく時間」（keepScreenAfterMin。共通の値）: すぐ・1・2・5・10・30 分、初期値 5 分 */
class KeepScreenAfterSettingTest {

    private val def = NavSettings()

    @Test
    fun choicesAndDefault() {
        assertEquals(listOf(0, 1, 2, 5, 10, 30), NavSettings.KEEP_SCREEN_AFTER_CHOICES_MIN)
        assertEquals(5, def.keepScreenAfterMin)
        assertTrue(def.keepScreenOn)
        assertFalse("keepScreenAfterMin" in SettingsCodec.encode(def))
    }

    @Test
    fun oldSavesReadTheDefaultAndKeepScreenOnStays() {
        for (on in listOf(true, false)) {
            val s = SettingsCodec.decode(mapOf("settingsFormat" to "2", "keepScreenOn" to "$on"))
            assertEquals(on, s.keepScreenOn)
            assertEquals(5, s.keepScreenAfterMin)
        }
        for (bad in listOf("", "x", "3", "-1", "300")) assertEquals(bad, 5, SettingsCodec.decode(mapOf("keepScreenAfterMin" to bad)).keepScreenAfterMin)
    }

    @Test
    fun savedAndReadBack() {
        for (v in NavSettings.KEEP_SCREEN_AFTER_CHOICES_MIN) {
            val s = def.copy(keepScreenAfterMin = v)
            assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
            assertEquals("$v", v != 5, SettingKey.KEEP_SCREEN_AFTER in SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
        }
        assertEquals("0", SettingsCodec.encode(def.copy(keepScreenAfterMin = 0))["keepScreenAfterMin"])
    }

    @Test
    fun placedRightUnderKeepScreenOnAndMarkedNew() {
        val other = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.OTHER }.common
        assertEquals(other.indexOf(SettingKey.KEEP_SCREEN_ON) + 1, other.indexOf(SettingKey.KEEP_SCREEN_AFTER))
        assertTrue(SettingKey.KEEP_SCREEN_AFTER in SettingsFilter.newItems("20261223-D02"))
        assertFalse(SettingKey.KEEP_SCREEN_AFTER in SettingsFilter.newItems("20261223-D03"))
    }
}
