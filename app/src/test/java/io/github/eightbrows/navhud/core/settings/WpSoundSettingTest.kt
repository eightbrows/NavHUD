package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP の音の設定（音の欄。共通の値）: 初期値・保存と読み戻し・前の保存・変えた枠だけを書く */
class WpSoundSettingTest {

    private val def = NavSettings()

    private fun slot(on: Boolean, m: Int, s: WpSound) = WpSoundSlot(on, m, s)

    @Test
    fun defaults() {
        assertFalse(def.wpSound)
        assertEquals(NavSettings.WP_SOUND_VOLUME_SYSTEM, def.wpSoundVolumePct)
        assertTrue(def.wpSoundDuck)
        assertTrue(def.wpSoundBackground)
        assertEquals(listOf(0, 10, 20, 30, 40, 50, 60, 70, 80, 90), NavSettings.WP_SOUND_VOLUME_CHOICES_PCT)
        assertEquals(listOf(10, 20, 30, 50, 100, 200, 300, 500, 1_000, 2_000, 3_000, 5_000, 10_000, 20_000, WpSoundSlot.PASSED), WpSoundSlot.DISTANCE_CHOICES_M)
        assertEquals(
            listOf(
                slot(true, 1_000, WpSound.MARKER_OUTER), slot(false, 1_000, WpSound.VOICE_1000),
                slot(true, 500, WpSound.MARKER_MIDDLE), slot(false, 500, WpSound.VOICE_500),
                slot(true, 100, WpSound.MARKER_INNER), slot(false, 100, WpSound.VOICE_100),
                slot(false, 50, WpSound.VOICE_50), slot(false, 30, WpSound.VOICE_30), slot(false, 10, WpSound.VOICE_10),
                slot(false, WpSoundSlot.PASSED, WpSound.PASSED_CHORD),
            ),
            def.wpSoundSlots,
        )
        assertTrue(SettingsCodec.encode(def).keys.none { it.startsWith("wpSound") })
    }

    @Test
    fun onlyChangedSlotsAreSaved() {
        val s = def.copy(wpSound = true, wpSoundSlots = def.wpSoundSlots.mapIndexed { i, x -> if (i == 9) x.copy(on = true) else if (i == 1) x.copy(distanceM = 20_000) else x })
        val saved = SettingsCodec.encode(s).filterKeys { it.startsWith("wpSound") }
        assertEquals(mapOf("wpSound" to "true", "wpSoundSlot2" to "OFF:20000:VOICE_1000", "wpSoundSlot10" to "ON:PASSED:PASSED_CHORD"), saved)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        assertEquals(setOf(SettingKey.WP_SOUND, SettingKey.SOUND_SLOT_2, SettingKey.SOUND_SLOT_10), SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
        assertEquals(3, s.commonChangedCount())
    }

    @Test
    fun everyValueReadsBack() {
        for (m in WpSoundSlot.DISTANCE_CHOICES_M) for (w in WpSound.entries) for (on in listOf(true, false)) {
            val x = slot(on, m, w)
            assertEquals(x, WpSoundSlot.decode(x.encode()))
        }
        for (v in NavSettings.WP_SOUND_VOLUME_CHOICES_PCT) {
            val s = def.copy(wpSoundVolumePct = v, wpSoundDuck = false, wpSoundBackground = false)
            assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        }
        // プリセットを替えても同じ値（共通の値）
        assertTrue(def.copy(wpSound = true).selectTravelMode(TravelMode.AIR).wpSound)
    }

    @Test
    fun oldSavesAndBadValuesReadTheDefaults() {
        for (old in listOf(emptyMap(), mapOf("settingsFormat" to "2", "screenBrightness2Pct" to "20"), mapOf("colorTheme" to "AMBER"))) {
            val s = SettingsCodec.decode(old)
            assertEquals(def.wpSoundSlots, s.wpSoundSlots)
            assertFalse(s.wpSound)
            assertEquals(0, s.wpSoundVolumePct)
            assertTrue(s.wpSoundDuck && s.wpSoundBackground)
        }
        for (bad in listOf("", "x", "ON:1000", "ON:0:PASSED_CHORD", "ON:15:VOICE_10", "ON:1000:NOPE", "true:1000:VOICE_10", "ON:-1:VOICE_10")) {
            assertNull(bad, WpSoundSlot.decode(bad))
            assertEquals(bad, def.wpSoundSlots, SettingsCodec.decode(mapOf("wpSoundSlot1" to bad)).wpSoundSlots)
        }
        for (bad in listOf("5", "100", "-1", "x")) assertEquals(0, SettingsCodec.decode(mapOf("wpSoundVolumePct" to bad)).wpSoundVolumePct)
    }

    @Test
    fun sectionAndDimming() {
        val sec = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.SOUND }
        val top = listOf(SettingKey.WP_SOUND, SettingKey.SOUND_VOLUME, SettingKey.SOUND_DUCK, SettingKey.SOUND_BACKGROUND)
        assertEquals(top + SettingsOutline.SOUND_SLOT_ITEMS, sec.allItems)
        assertEquals(10, SettingsOutline.SOUND_SLOT_ITEMS.size)
        assertEquals(sec.allItems.toSet() - SettingKey.WP_SOUND, SettingKey.entries.filter { SettingsOutline.soundDimmed(it, false) }.toSet())
        assertTrue(SettingKey.entries.none { SettingsOutline.soundDimmed(it, true) })
        assertEquals(sec.allItems.toSet(), SettingsFilter.newItems("20261223-D05"))
    }
}
