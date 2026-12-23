package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.SettingsTable
import org.junit.Assert.assertEquals
import org.junit.Test

/** 設定の値の項目の名前（SETTING_TITLES）は、設定の表の項目の全部にある（予測の距離環と音の枠のほか） */
class SettingTitlesTest {
    @Test
    fun everyRowHasATitle() {
        val keys = (SettingsTable.COMMON + SettingsTable.PRESET).mapNotNull { it.key }.toSet() - SettingsOutline.PREDICT_RING_SLOT_ITEMS.toSet() - SettingsOutline.SOUND_SLOT_ITEMS.toSet()
        assertEquals(keys, SETTING_TITLES.keys)
    }
}
