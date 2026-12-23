package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 版の比べ方と、前に使っていた版の決まりと NEW の付き方 */
class AppVersionsTest {

    @Test
    fun compareDateThenNumber() {
        // 日付が先
        assertTrue(AppVersions.compare("20261213-D01", "20261212-D09") > 0)
        assertTrue(AppVersions.compare("20261130-D99", "20261201-D01") < 0)
        // 同じ日付なら番号（数として比べる: 10 > 9）
        assertTrue(AppVersions.compare("20261212-D10", "20261212-D09") > 0)
        assertTrue(AppVersions.compare("20261212-D07", "20261212-D08") < 0)
        assertEquals(0, AppVersions.compare("20261212-D08", "20261212-D08"))
    }

    @Test
    fun letterIsNotCompared() {
        // D と R は比べない（日付と番号だけ）
        assertEquals(0, AppVersions.compare("20261212-R05", "20261212-D05"))
        assertTrue(AppVersions.compare("20261212-D07", "20261212-R05") > 0)
        assertTrue(AppVersions.compare("20261212-R05", "20261212-D04") > 0)
    }

    @Test
    fun unreadableNamesAreOldest() {
        for (bad in listOf(null, "", "abc", "2026-12-12", "20261212D08", "20261212-08", "1.0")) {
            assertNull(bad, AppVersions.parse(bad))
            assertTrue("$bad", AppVersions.compare("20200101-D01", bad) > 0)
            assertTrue("$bad", AppVersions.compare(bad, "20200101-D01") < 0)
            assertEquals(0, AppVersions.compare(bad, "xyz"))
        }
        assertEquals(AppVersions.Parsed(20261212, 9), AppVersions.parse(" 20261212-D09 "))
    }

    @Test
    fun launchRules() {
        val cur = "20261212-D09"
        // 同じ版: 何もしない
        assertNull(VersionMemory.onLaunch(LaunchVersions(cur, "20261212-D08"), true, cur))
        // 版が上がった: 前に使っていた版 = 最後に起動した版、最後に起動した版 = 今の版
        assertEquals(LaunchVersions(cur, "20261212-D08"), VersionMemory.onLaunch(LaunchVersions("20261212-D08", "20261212-D07"), true, cur))
        // 版が下がっても「違えば」入れる
        assertEquals(LaunchVersions("20261212-D08", cur), VersionMemory.onLaunch(LaunchVersions(cur, null), true, "20261212-D08"))
        // 覚えがなく、ほかの保存がある: 前の版から上げた → 前に使っていた版は「なし」
        assertEquals(LaunchVersions(cur, VersionMemory.NONE), VersionMemory.onLaunch(LaunchVersions(null, null), true, cur))
        // 何もない: 初めて入れた → 前に使っていた版は null（NEW を付けない）
        assertEquals(LaunchVersions(cur, null), VersionMemory.onLaunch(LaunchVersions(null, null), false, cur))
        // 初めて入れたあと同じ版で起動しても変わらない。次に版が上がれば前の版が入る
        assertNull(VersionMemory.onLaunch(LaunchVersions(cur, null), true, cur))
        assertEquals(LaunchVersions("20261213-D01", cur), VersionMemory.onLaunch(LaunchVersions(cur, null), true, "20261213-D01"))
    }

    @Test
    fun newMarks() {
        // 入った版は 20261212-R05 より後だけ
        assertTrue(SettingsFilter.INTRODUCED.values.all { AppVersions.compare(it, "20261212-R05") > 0 })
        val d07 = setOf(SettingKey.ALT_FILL, SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS)
        val d09 = setOf(SettingKey.DEV_VERSIONS)
        val d10 = setOf(SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE)
        // 裏に回ったあとも位置を取る時間・通った跡の色。読み込んだ軌跡の太さ・通った跡の太さ
        val d1216 = setOf(SettingKey.BACKGROUND_GPS, SettingKey.TRAIL_COLOR, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_WIDTH)
        val d1216d04 = setOf(SettingKey.TRACK_WIDTH, SettingKey.TRAIL_WIDTH)
        // 広域を広げる速さ・広げるまでの時間、広げる段数・戻すまでの時間、
        // 巡航時の広域拡張の ON / OFF・コマ送りの 2 つ、止めた後も点けておく時間
        // 画面の明るさ 1・2
        // 音の欄（WP の音）と、無音の調整
        val d1223d08 = SettingsOutline.SOUND_SILENCE_ITEMS.toSet()
        val d1223d06 = (SettingsOutline.SOUND_SLOT_ITEMS + SettingKey.WP_SOUND + SettingKey.SOUND_VOLUME + SettingKey.SOUND_DUCK + SettingKey.SOUND_BACKGROUND).toSet() + d1223d08
        val d1223d05 = setOf(SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2) + d1223d06
        val d1223 = setOf(SettingKey.KEEP_SCREEN_AFTER) + d1223d05
        val d1219 = setOf(SettingKey.AUTO_WIDEN, SettingKey.SEEK_STEP_PRESS, SettingKey.SEEK_STEP_SEC) + d1223
        val d1218 = setOf(SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_BACK_SEC) + d1219
        val d1217 = setOf(SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_SEC) + d1218
        // 初めて入れた: 付けない
        assertEquals(emptySet<SettingKey>(), SettingsFilter.newItems(null))
        // 前の版を覚えていない（なし）: 入った版が書いてある項目に全部
        assertEquals(d07 + d09 + d10 + d1216 + d1217, SettingsFilter.newItems(VersionMemory.NONE))
        // R05 から上げた: D07・D09・D10・20261216-D03 の項目
        assertEquals(d07 + d09 + d10 + d1216 + d1217, SettingsFilter.newItems("20261212-R05"))
        // D07 から上げた: D09・D10 の項目だけ（D07 の項目は前の版で入っていた）。D09 からは D10 の項目だけ
        assertEquals(d09 + d10 + d1216 + d1217, SettingsFilter.newItems("20261212-D07"))
        assertEquals(d09 + d10 + d1216 + d1217, SettingsFilter.newItems("20261212-D08"))
        assertEquals(d10 + d1216 + d1217, SettingsFilter.newItems("20261212-D09"))
        // 20261216-D02 から上げた: 20261216-D03・D04 の 4 つだけ
        assertEquals(d1216 + d1217, SettingsFilter.newItems("20261212-D10"))
        // 20261216-D03 から上げた: D04 の 2 つだけ
        assertEquals(d1216d04 + d1217, SettingsFilter.newItems("20261216-D03"))
        assertEquals(d1216 + d1217, SettingsFilter.newItems("20261216-D02"))
        // 同じ版・新しい版から: 付けない
        assertEquals(d1217, SettingsFilter.newItems("20261216-D04"))
        assertEquals(d1218, SettingsFilter.newItems("20261217-D01"))
        assertEquals(d1219, SettingsFilter.newItems("20261218-D02"))
        assertEquals(d1223, SettingsFilter.newItems("20261219-D01"))
        assertEquals(d1223d05, SettingsFilter.newItems("20261223-R04"))
        assertEquals(d1223d08, SettingsFilter.newItems("20261223-D07"))
        assertEquals(emptySet<SettingKey>(), SettingsFilter.newItems("20270101-D01"))
        // 前からある項目（入った版なし）には付かない
        assertFalse(AppVersions.isNew(null, VersionMemory.NONE))
        // 目次の欄の印: NEW の項目がある欄（開発者モードが OFF なら、出さない項目は数えない）
        assertEquals(setOf(SettingsSectionId.ALT, SettingsSectionId.OTHER), SettingsFilter.newSections(d07 + d09, false))
        assertEquals(emptySet<SettingsSectionId>(), SettingsFilter.newSections(d09, false))
        assertEquals(setOf(SettingsSectionId.OTHER), SettingsFilter.newSections(d09, true))
    }
}
