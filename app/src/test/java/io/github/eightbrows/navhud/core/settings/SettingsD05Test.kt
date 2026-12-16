package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D05 の「画面を離れた後の位置取得」（backgroundGpsSec）: 選べる値は なし・5 分・10 分・30 分・無制限、初期値 5 分。
 * 前の 1 分・2 分は 5 分に読み、ほかの値（なし・5 分・10 分・無制限）はそのまま。保存の名前と形（秒）は変えない
 */
class SettingsD05Test {

    private val def = NavSettings()

    @Test
    fun choicesAndDefault() {
        assertEquals(listOf(0, 300, 600, 1800, NavSettings.BACKGROUND_GPS_UNLIMITED), NavSettings.BACKGROUND_GPS_CHOICES_SEC)
        assertEquals(300, def.backgroundGpsSec)
        // 初期値（5 分）は保存に書かない
        assertFalse("backgroundGpsSec" in SettingsCodec.encode(def))
    }

    @Test
    fun oldSavesAreReadAsBefore() {
        // D03・D04 の 1 分・2 分は 5 分
        for (old in listOf("60", "120")) assertEquals(old, 300, SettingsCodec.decode(mapOf("backgroundGpsSec" to old)).backgroundGpsSec)
        // なし・5 分・10 分・無制限はそのまま、30 分（新しい）も読める
        for (v in listOf(0, 300, 600, 1800, -1)) assertEquals("$v", v, SettingsCodec.decode(mapOf("backgroundGpsSec" to "$v")).backgroundGpsSec)
        // 保存がない（D02 まで）・読めない・選べない値は初期値（5 分）
        for (bad in listOf(null, "abc", "90", "900", "-5")) {
            val m = if (bad == null) emptyMap() else mapOf("backgroundGpsSec" to bad)
            assertEquals("$bad", 300, SettingsCodec.decode(m).backgroundGpsSec)
        }
        // 2 分を読んだあと書き戻すと、初期値（5 分）なので保存から消える
        assertFalse("backgroundGpsSec" in SettingsCodec.encode(SettingsCodec.decode(mapOf("backgroundGpsSec" to "120"))))
    }

    @Test
    fun roundTripAndMarks() {
        for (v in NavSettings.BACKGROUND_GPS_CHOICES_SEC) {
            val s = def.copy(backgroundGpsSec = v)
            assertEquals("$v", s, SettingsCodec.decode(SettingsCodec.encode(s)))
            // 初期値以外は変えた所に入る
            assertEquals("$v", v != 300, SettingKey.BACKGROUND_GPS in SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
        }
        assertEquals("1800", SettingsCodec.encode(def.copy(backgroundGpsSec = 1800))["backgroundGpsSec"])
        assertTrue(SettingKey.BACKGROUND_GPS in SettingsFilter.VALUE_ITEMS)
    }
}
