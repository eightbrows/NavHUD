package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 画面の明るさ 1・2（screenBrightness1Pct・screenBrightness2Pct。共通の値）: 端末に合わせる（0）と 1〜100%、初期値は端末に合わせると 10% */
class ScreenBrightnessSettingTest {

    private val def = NavSettings()

    @Test
    fun choicesAndDefaults() {
        assertEquals(listOf(0, 1, 3, 5, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100), NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT)
        assertEquals(NavSettings.SCREEN_BRIGHTNESS_SYSTEM, def.screenBrightness1Pct)
        assertEquals(10, def.screenBrightness2Pct)
        assertFalse(SettingsCodec.encode(def).keys.any { it.startsWith("screenBrightness") })
    }

    @Test
    fun oldSavesAndBadValuesReadTheDefaults() {
        for (old in listOf(emptyMap(), mapOf("settingsFormat" to "2", "keepScreenOn" to "false"), mapOf("colorTheme" to "AMBER"))) {
            val s = SettingsCodec.decode(old)
            assertEquals(0, s.screenBrightness1Pct)
            assertEquals(10, s.screenBrightness2Pct)
        }
        for (bad in listOf("", "x", "2", "-1", "15", "101", "0.5")) {
            val s = SettingsCodec.decode(mapOf("screenBrightness1Pct" to bad, "screenBrightness2Pct" to bad))
            assertEquals(bad, 0, s.screenBrightness1Pct)
            assertEquals(bad, 10, s.screenBrightness2Pct)
        }
    }

    @Test
    fun savedAndReadBack() {
        for (v in NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT) {
            val s = def.copy(screenBrightness1Pct = v, screenBrightness2Pct = v)
            assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
            val changed = SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false)
            assertEquals("$v", v != 0, SettingKey.SCREEN_BRIGHTNESS_1 in changed)
            assertEquals("$v", v != 10, SettingKey.SCREEN_BRIGHTNESS_2 in changed)
        }
        // 明るさ 2 の「端末に合わせる」も保存する
        assertEquals("0", SettingsCodec.encode(def.copy(screenBrightness2Pct = 0))["screenBrightness2Pct"])
    }

    @Test
    fun commonValuesInTheLookSectionAndMarkedNew() {
        val look = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.LOOK }
        val two = listOf(SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2)
        assertEquals(two, look.commonGroups.first().items)
        assertTrue(SettingsFilter.TAG_ITEMS.getValue(SettingsTag.LOOK).containsAll(two))
        assertTrue(SettingsFilter.newItems("20261223-R04").containsAll(two))
        assertTrue(SettingsFilter.newItems("20261223-D05").none { it in two })
        // プリセットを替えても同じ値
        assertEquals(50, def.copy(screenBrightness2Pct = 50).selectTravelMode(TravelMode.WALK).screenBrightness2Pct)
    }
}
