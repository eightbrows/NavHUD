package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSilence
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
        assertEquals(listOf(10, 20, 30, 50, 100, 200, 250, 300, 500, 1_000, 2_000, 2_500, 3_000, 5_000, 10_000, 20_000, WpSoundSlot.PASSED), WpSoundSlot.DISTANCE_CHOICES_M)
        assertEquals(
            listOf(
                slot(false, 5_000, WpSound.VOICE_5000), slot(false, 2_500, WpSound.VOICE_2500), slot(false, 1_000, WpSound.VOICE_1000),
                slot(false, 500, WpSound.VOICE_500), slot(false, 250, WpSound.VOICE_250), slot(false, 100, WpSound.VOICE_100),
                slot(false, 50, WpSound.VOICE_50), slot(false, 30, WpSound.VOICE_30), slot(false, 10, WpSound.VOICE_10),
                slot(false, WpSoundSlot.PASSED, WpSound.PASSED_CHORD),
            ),
            def.wpSoundSlots,
        )
        // 選ぶ一覧の順: マーカー・読み上げ（距離の大きい順）・和音
        assertEquals(
            listOf(
                WpSound.MARKER_OUTER, WpSound.MARKER_MIDDLE, WpSound.MARKER_INNER, WpSound.VOICE_5000, WpSound.VOICE_2500, WpSound.VOICE_1000,
                WpSound.VOICE_500, WpSound.VOICE_250, WpSound.VOICE_100, WpSound.VOICE_50, WpSound.VOICE_30, WpSound.VOICE_10, WpSound.PASSED_CHORD,
            ),
            WpSound.entries.toList(),
        )
        assertTrue(SettingsCodec.encode(def).keys.none { it.startsWith("wpSound") })
    }

    @Test
    fun onlyChangedSlotsAreSaved() {
        val s = def.copy(wpSound = true, wpSoundSlots = def.wpSoundSlots.mapIndexed { i, x -> if (i == 9) x.copy(on = true) else if (i == 1) x.copy(distanceM = 20_000) else x })
        val saved = SettingsCodec.encode(s).filterKeys { it.startsWith("wpSound") }
        assertEquals(mapOf("wpSound" to "true", "wpSoundRow2" to "OFF:20000:VOICE_2500", "wpSoundRow10" to "ON:PASSED:PASSED_CHORD"), saved)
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
            assertEquals(bad, def.wpSoundSlots, SettingsCodec.decode(mapOf("wpSoundRow1" to bad)).wpSoundSlots)
        }
        for (bad in listOf("5", "100", "-1", "x")) assertEquals(0, SettingsCodec.decode(mapOf("wpSoundVolumePct" to bad)).wpSoundVolumePct)
    }

    /** 20261223-D06 の保存: 枠（wpSoundSlot1〜10）は使わずに新しい初期値、ほかはそのまま読む */
    @Test
    fun slotsSavedByD06AreDropped() {
        val d06 = mapOf(
            "settingsFormat" to "2", "travelMode" to "WALK", "predictRingOrder" to "2",
            "wpSound" to "true", "wpSoundVolumePct" to "70", "wpSoundDuck" to "false", "wpSoundBackground" to "false",
            "wpSoundSlot1" to "OFF:1000:MARKER_OUTER", "wpSoundSlot2" to "ON:1000:VOICE_1000", "wpSoundSlot10" to "ON:PASSED:PASSED_CHORD",
        )
        val s = SettingsCodec.decode(d06)
        assertEquals(def.copy(wpSound = true, wpSoundVolumePct = 70, wpSoundDuck = false, wpSoundBackground = false).selectTravelMode(TravelMode.WALK), s)
        assertTrue(s.wpSoundSlots.none { it.on })
        // 端末の保存からは読み込みのときに消し、設定ファイルでは読めない項目に数えない
        assertEquals((1..10).map { "wpSoundSlot$it" }.toSet(), SettingsCodec.OLD_SOUND_SLOT_KEYS)
        for (k in SettingsCodec.OLD_SOUND_SLOT_KEYS) assertTrue(k, SettingsCodec.isObsoleteKey(k) && SettingsCodec.isSettingsKey(k))
        assertEquals(emptyList<SettingsCodec.ImportIssue>(), SettingsCodec.importIssues(d06))
        val next = SettingsCodec.encode(s)
        assertTrue(next.keys.none { it in SettingsCodec.OLD_SOUND_SLOT_KEYS })
        assertEquals(s, SettingsCodec.decode(next))
    }

    /** 今の版で保存した枠は、前の名前が一緒に残っていても、そのまま読む */
    @Test
    fun slotsSavedNowReadBack() {
        val s = def.copy(wpSound = true, wpSoundSlots = def.wpSoundSlots.mapIndexed { i, x -> WpSoundSlot(i % 2 == 0, WpSoundSlot.DISTANCE_CHOICES_M[i + 5], WpSound.entries[12 - i]) })
        val saved = SettingsCodec.encode(s)
        for (i in 1..10) assertEquals(s.wpSoundSlots[i - 1].encode(), saved["wpSoundRow$i"])
        assertEquals(s, SettingsCodec.decode(saved))
        assertEquals(s, SettingsCodec.decode(saved + ("wpSoundSlot1" to "ON:20000:VOICE_10")))
        assertTrue(saved.keys.none(SettingsCodec::isObsoleteKey))
        assertEquals(emptyList<SettingsCodec.ImportIssue>(), SettingsCodec.importIssues(saved))
    }

    /** 無音の調整: 初期値・選べる値・保存と読み戻し・ない保存と読めない値は初期値 */
    @Test
    fun silences() {
        assertEquals(listOf(0, 100, 200, 300, 500, 700, 1_000, 1_500), WpSoundSilence.CHOICES_MS)
        fun values(s: NavSettings) = listOf(s.wpSoundLeadBluetoothMs, s.wpSoundLeadSpeakerMs, s.wpSoundTailMs)
        assertEquals(listOf(0, 0, 0), values(def))
        for (a in WpSoundSilence.CHOICES_MS) for (b in WpSoundSilence.CHOICES_MS) for (c in WpSoundSilence.CHOICES_MS) {
            val s = def.copy(wpSoundLeadBluetoothMs = a, wpSoundLeadSpeakerMs = b, wpSoundTailMs = c)
            assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        }
        // 変えた値だけを書く
        val saved = SettingsCodec.encode(def.copy(wpSoundLeadSpeakerMs = 100, wpSoundTailMs = 1_000)).filterKeys { it.startsWith("wpSound") }
        assertEquals(mapOf("wpSoundLeadSpeakerMs" to "100", "wpSoundTailMs" to "1000"), saved)
        // 20261223-D08（初期値は 500・100・500）で変えた値の保存は、そのまま読む。0 に変えていた保存も 0
        assertEquals(listOf(100, 0, 100), values(SettingsCodec.decode(mapOf("settingsFormat" to "2", "wpSoundLeadBluetoothMs" to "100", "wpSoundTailMs" to "100"))))
        assertEquals(listOf(1_500, 700, 300), values(SettingsCodec.decode(mapOf("settingsFormat" to "2", "wpSoundLeadBluetoothMs" to "1500", "wpSoundLeadSpeakerMs" to "700", "wpSoundTailMs" to "300"))))
        assertEquals(listOf(0, 0, 0), values(SettingsCodec.decode(mapOf("settingsFormat" to "2", "wpSoundLeadBluetoothMs" to "0", "wpSoundLeadSpeakerMs" to "0", "wpSoundTailMs" to "0"))))
        // 無音を変えていない保存（20261223-D07・D08）: 音の値はそのまま、無音は 0
        val d07 = mapOf("settingsFormat" to "2", "wpSound" to "true", "wpSoundVolumePct" to "70", "wpSoundRow1" to "ON:5000:VOICE_5000")
        val s = SettingsCodec.decode(d07)
        assertEquals(listOf(0, 0, 0), values(s))
        assertTrue(s.wpSound && s.wpSoundSlots[0].on)
        assertEquals(70, s.wpSoundVolumePct)
        for (bad in listOf("50", "-100", "2000", "0.5", "x", "")) {
            assertEquals(bad, listOf(0, 0, 0), values(SettingsCodec.decode(mapOf("wpSoundLeadBluetoothMs" to bad, "wpSoundLeadSpeakerMs" to bad, "wpSoundTailMs" to bad))))
        }
    }

    @Test
    fun sectionAndDimming() {
        val sec = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.SOUND }
        val top = listOf(SettingKey.WP_SOUND, SettingKey.SOUND_VOLUME, SettingKey.SOUND_DUCK, SettingKey.SOUND_BACKGROUND)
        assertEquals(top + SettingsOutline.SOUND_SLOT_ITEMS + SettingsOutline.SOUND_SILENCE_ITEMS, sec.allItems)
        assertEquals(listOf(SettingsGroupId.SOUND_SLOTS, SettingsGroupId.SOUND_SILENCE), sec.commonGroups.map { it.id })
        assertEquals(10, SettingsOutline.SOUND_SLOT_ITEMS.size)
        assertEquals(sec.allItems.toSet() - SettingKey.WP_SOUND, SettingKey.entries.filter { SettingsOutline.soundDimmed(it, false) }.toSet())
        assertTrue(SettingKey.entries.none { SettingsOutline.soundDimmed(it, true) })
        assertEquals(sec.allItems.toSet(), SettingsFilter.newItems("20261223-D05"))
    }
}
