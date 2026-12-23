package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D04 の軌跡の設定: 「軌跡」の欄に 5 つ（読み込んだ軌跡の色・明るさ・太さ、通った跡の色・太さ）、色は 2 つとも同じ一覧、
 * 太さは 2 つに分けた（D03 の trackWidthPct は両方に読む）、裏の時間の無制限。前の版（D02・D03）の保存がそのまま読めること
 */
class SettingsD04Test {

    private val def = NavSettings()

    @Test
    fun colorListAndDefaults() {
        // 一覧: 地図の色（薄い）・白・黄・シアン・緑・琥珀・オレンジ・青・ラベンダー
        assertEquals(
            listOf("MAP", "WHITE", "YELLOW", "CYAN", "GREEN", "AMBER", "ORANGE", "BLUE", "LAVENDER"),
            TrackColor.entries.map { it.name },
        )
        // 初期値: 読み込んだ軌跡は黄・太さふつう。通った跡はオレンジ・太い
        assertEquals(TrackColor.YELLOW, def.trackColor)
        assertEquals(TrackColor.ORANGE, def.trailColor)
        assertEquals(100, def.trackWidthPct)
        assertEquals(150, def.trailWidthPct)
        assertEquals(300, def.backgroundGpsSec)
        assertEquals(-1, NavSettings.BACKGROUND_GPS_UNLIMITED)
        assertTrue(NavSettings.BACKGROUND_GPS_UNLIMITED in NavSettings.BACKGROUND_GPS_CHOICES_SEC)
    }

    @Test
    fun d02SavesReadAsBefore() {
        // D02 の保存: 読み込んだ軌跡の色・明るさだけ（前の 6 色のどれも、保存の値のまま読める）
        for (old in listOf("WHITE", "GREEN", "AMBER", "CYAN", "YELLOW", "BLUE")) {
            val read = SettingsCodec.decode(mapOf("trackColor" to old, "trackBrightnessPct" to "60"))
            assertEquals(old, read.trackColor.name)
            assertEquals(60, read.trackBrightnessPct)
            // 保存のない通った跡は初期値（オレンジ・150%）
            assertEquals(TrackColor.ORANGE, read.trailColor)
            assertEquals(100, read.trackWidthPct)
            assertEquals(150, read.trailWidthPct)
        }
    }

    @Test
    fun d03SavesReadAsBefore() {
        // D03 の「軌跡の線の太さ」（3 本に効いていた）は、読み込んだ軌跡と通った跡の両方に入る
        for (w in NavSettings.TRACK_WIDTH_CHOICES_PCT) {
            val read = SettingsCodec.decode(mapOf("trackWidthPct" to "$w"))
            assertEquals(w, read.trackWidthPct)
            assertEquals(w, read.trailWidthPct)
        }
        // D03 の通った跡の色: 今の色（CURRENT）は地図の色（薄い）、ほかは同じ名前
        val d03 = mapOf("CURRENT" to TrackColor.MAP, "WHITE" to TrackColor.WHITE, "YELLOW" to TrackColor.YELLOW, "LAVENDER" to TrackColor.LAVENDER, "ORANGE" to TrackColor.ORANGE)
        for ((saved, c) in d03) assertEquals(saved, c, SettingsCodec.decode(mapOf("trailColor" to saved)).trailColor)
        // 新しい名前があればそちら（D03 の名前は読み替えにだけ使う）
        val both = SettingsCodec.decode(mapOf("trackWidthPct" to "150", "trackLineWidthPct" to "70", "trailWidthPct" to "200"))
        assertEquals(70, both.trackWidthPct)
        assertEquals(200, both.trailWidthPct)
        // 読めない値は初期値（D03 の名前も）
        val bad = SettingsCodec.decode(mapOf("trackWidthPct" to "120", "trailColor" to "PINK"))
        assertEquals(100, bad.trackWidthPct)
        assertEquals(150, bad.trailWidthPct)
        assertEquals(TrackColor.ORANGE, bad.trailColor)
        // D03 の名前は設定の名前（保存のときに消す）。新しい保存には書かない
        assertTrue(SettingsCodec.isSettingsKey("trackWidthPct"))
        val saved = SettingsCodec.encode(SettingsCodec.decode(mapOf("trackWidthPct" to "200")))
        assertEquals(mapOf("trackLineWidthPct" to "200", "trailWidthPct" to "200"), saved.filterKeys { "Width" in it })
    }

    @Test
    fun roundTrip() {
        for (tc in TrackColor.entries) for (dc in TrackColor.entries) {
            val s = def.copy(trackColor = tc, trailColor = dc)
            assertEquals("$tc $dc", s, SettingsCodec.decode(SettingsCodec.encode(s)))
        }
        for (tw in NavSettings.TRACK_WIDTH_CHOICES_PCT) for (dw in NavSettings.TRACK_WIDTH_CHOICES_PCT) {
            val s = def.copy(trackWidthPct = tw, trailWidthPct = dw)
            assertEquals("$tw $dw", s, SettingsCodec.decode(SettingsCodec.encode(s)))
        }
        val unlimited = def.copy(backgroundGpsSec = NavSettings.BACKGROUND_GPS_UNLIMITED)
        assertEquals(unlimited, SettingsCodec.decode(SettingsCodec.encode(unlimited)))
        // 保存の名前（移した 2 つは前のまま）
        val m = SettingsCodec.encode(def.copy(trackColor = TrackColor.CYAN, trackBrightnessPct = 40, trackWidthPct = 150, trailColor = TrackColor.CYAN, trailWidthPct = 70))
        assertEquals(
            mapOf("trackColor" to "CYAN", "trackBrightnessPct" to "40", "trackLineWidthPct" to "150", "trailColor" to "CYAN", "trailWidthPct" to "70"),
            m.filterKeys { it.startsWith("track") || it.startsWith("trail") },
        )
    }

    @Test
    fun trackSectionAndMarks() {
        val track = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.TRACK }
        assertEquals(
            listOf(SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_COLOR, SettingKey.TRAIL_WIDTH),
            track.common,
        )
        // 見え方の欄からは外した（同じ項目を 2 か所に出さない）
        val look = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.LOOK }
        assertFalse(look.allItems.any { it in track.common })
        assertEquals(1, SettingsOutline.SECTIONS.count { s -> SettingKey.TRACK_COLOR in s.allItems })
        // タグ「見え方」は 5 つとも付ける（色・明るさ・太さ）
        assertTrue(track.common.all { it in SettingsFilter.TAG_ITEMS.getValue(SettingsTag.LOOK) })
        // 変えた所の数・変えた印・NEW（新しい 2 つ）
        val keys = mapOf(
            SettingKey.TRACK_WIDTH to def.copy(trackWidthPct = 200),
            SettingKey.TRAIL_WIDTH to def.copy(trailWidthPct = 70),
            SettingKey.TRAIL_COLOR to def.copy(trailColor = TrackColor.CYAN),
            SettingKey.TRACK_COLOR to def.copy(trackColor = TrackColor.MAP),
        )
        for ((k, s) in keys) {
            assertEquals(k.name, 1, SettingsCodec.commonChanges(s).size)
            assertTrue(k.name, k in SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
        }
        // 20261217-D01・20261218-D01 の 4 つ（速いときに自動縮尺の広域の上限を広域側にする）も
        val widen = setOf(SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_SEC, SettingKey.AUTO_WIDEN_BACK_SEC)
        // 20261219-D01 の 3 つ（巡航時の広域拡張の ON / OFF・コマ送りの 2 つ）と、20261223-D03 の 1 つ（止めた後も点けておく時間）・20261223-D05 の 2 つ（画面の明るさ 1・2）も
        val d1219 = setOf(SettingKey.AUTO_WIDEN, SettingKey.SEEK_STEP_PRESS, SettingKey.SEEK_STEP_SEC, SettingKey.KEEP_SCREEN_AFTER) +
            setOf(SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2) +
            // 20261223-D06 の音の欄
            SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.SOUND }.allItems
        assertEquals(setOf(SettingKey.TRACK_WIDTH, SettingKey.TRAIL_WIDTH) + widen + d1219, SettingsFilter.newItems("20261216-D03"))
    }
}
