package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 設定の表（20261213-D05）の決まり */
class SettingsTableTest {

    private val rows = SettingsTable.COMMON + SettingsTable.PRESET

    /** 保存の名前は重ならない */
    @Test
    fun namesAreUnique() {
        val names = rows.map { it.name }
        assertEquals(names.size, names.toSet().size)
    }

    /** 表の項目は、どれも設定画面の欄にある（表示モードのほか） */
    @Test
    fun everyKeyIsOnTheScreen() {
        val onScreen = SettingsOutline.SECTIONS.flatMap { it.allItems }.flatMap { listOf(it) + SettingsOutline.boxItems(it) }.toSet()
        val keys = rows.mapNotNull { it.key }.toSet()
        assertTrue((keys - onScreen).toString(), (keys - onScreen).isEmpty())
        assertEquals(listOf("displayMode"), rows.filter { it.key == null }.map { it.name })
    }

    /** 初期値の設定を書いて読むと、同じ設定に戻る（全部の値を書く fullValues の名前は、表の名前に頭を付けたもの） */
    @Test
    fun encodeAndDecodeEveryRow() {
        val s = NavSettings()
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val full = SettingsCodec.fullValues(s).keys
        for (f in SettingsTable.COMMON) assertTrue(f.name, f.name in full)
        for (f in SettingsTable.PRESET) assertTrue(f.name, "car.${f.name}" in full && "custom3.${f.name}" in full)
    }

    /** 値を変えた行は、読み書きしても同じ値に戻る（行の読み方と書き方が合っている） */
    @Test
    fun changedValueSurvivesWriteAndRead() {
        val s = NavSettings().editPreset { it.copy(predictTextPct = 120, holdEnterKmh = 5, holdExitKmh = 9, etaFactor = 0.75) }
            .copy(altLabelPct = 90, ringBrightnessPct = 40, displayMode = DisplayMode.NORTH_UP)
        val back = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, back)
        assertEquals(setOf(SettingKey.PREDICT_TEXT_SIZE, SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT, SettingKey.ETA_FACTOR, SettingKey.ALT_LABEL_SIZE, SettingKey.RING_BRIGHTNESS),
            SettingsFilter.changedItems(back, LanguageMode.SYSTEM, false))
    }
}
