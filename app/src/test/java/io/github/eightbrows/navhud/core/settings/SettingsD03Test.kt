package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D03 の新しい設定 3 つ（裏に回ったあとも位置を取る時間 backgroundGpsSec・通った跡の色 trailColor・軌跡の線の太さ trackWidthPct）:
 * 初期値・前の保存を読んだとき・保存の読み書き・変えた所の数・絞り込みと印。
 * 20261216-D04 から: 色は読み込んだ軌跡と同じ一覧（TrackColor。今の色は MAP）、太さは読み込んだ軌跡の太さ（保存の名前 trackLineWidthPct）と
 * 通った跡の太さに分けた（D04 の分は SettingsD04Test）、裏の時間に無制限（-1）を足した
 */
class SettingsD03Test {

    private val def = NavSettings()

    @Test
    fun defaults() {
        assertEquals(300, def.backgroundGpsSec)
        // 通った跡の色は 20261216-D11 からオレンジ（実機の設定。前は地図の色）
        assertEquals(TrackColor.ORANGE, def.trailColor)
        assertEquals(100, def.trackWidthPct)
        assertEquals(listOf(0, 300, 600, 1800, -1), NavSettings.BACKGROUND_GPS_CHOICES_SEC)
        assertEquals(listOf(70, 100, 150, 200), NavSettings.TRACK_WIDTH_CHOICES_PCT)
        // 初期値なら保存に書かない（前の版と同じ保存）
        val saved = SettingsCodec.encode(def)
        assertFalse(saved.keys.any { it in setOf("backgroundGpsSec", "trailColor", "trackWidthPct", "trackLineWidthPct", "trailWidthPct") })
    }

    @Test
    fun oldSavesAndBadValuesReadAsDefaults() {
        // 前の版（20261216-D02）の保存: 新しい名前がない
        val old = SettingsCodec.encode(def.copy(noFixTimeoutSec = 20, trackColor = TrackColor.CYAN))
        val read = SettingsCodec.decode(old)
        assertEquals(20, read.noFixTimeoutSec)
        assertEquals(300, read.backgroundGpsSec)
        assertEquals(TrackColor.ORANGE, read.trailColor)
        assertEquals(100, read.trackWidthPct)
        // 読めない・選べない値は初期値（D04 からシアンは選べる）
        val bad = SettingsCodec.decode(old + mapOf("backgroundGpsSec" to "90", "trailColor" to "PINK", "trackWidthPct" to "120"))
        assertEquals(300, bad.backgroundGpsSec)
        assertEquals(TrackColor.ORANGE, bad.trailColor)
        assertEquals(100, bad.trackWidthPct)
    }

    @Test
    fun roundTrip() {
        for (sec in NavSettings.BACKGROUND_GPS_CHOICES_SEC) for (c in TrackColor.entries) for (w in NavSettings.TRACK_WIDTH_CHOICES_PCT) {
            val s = def.copy(backgroundGpsSec = sec, trailColor = c, trackWidthPct = w)
            assertEquals("$sec $c $w", s, SettingsCodec.decode(SettingsCodec.encode(s)))
        }
        // 保存の名前と書き方
        val m = SettingsCodec.encode(def.copy(backgroundGpsSec = 0, trailColor = TrackColor.LAVENDER, trackWidthPct = 200))
        assertEquals("0", m["backgroundGpsSec"])
        assertEquals("LAVENDER", m["trailColor"])
        assertEquals("200", m["trackLineWidthPct"])
        assertEquals("-1", SettingsCodec.encode(def.copy(backgroundGpsSec = -1))["backgroundGpsSec"])
    }

    @Test
    fun countedAndMarked() {
        val keys = mapOf(
            SettingKey.BACKGROUND_GPS to def.copy(backgroundGpsSec = 600),
            SettingKey.TRAIL_COLOR to def.copy(trailColor = TrackColor.WHITE),
            SettingKey.TRACK_WIDTH to def.copy(trackWidthPct = 150),
        )
        for ((k, s) in keys) {
            // 変えた所（共通の値）の数に入る・「変えた項目」の絞り込みと印に入る
            assertEquals(k.name, 1, SettingsCodec.commonChanges(s).size)
            assertTrue(k.name, k in SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
            assertFalse(k.name, k in SettingsFilter.changedItems(def, LanguageMode.SYSTEM, false))
            // 設定を変えた回数は項目の名前で数える
            assertEquals(mapOf(k.name to 1), ChangeCounts.add(emptyMap(), listOf(k.name)))
            // NEW の印（20261216-D02 から上げた）・設定画面の値の項目
            assertTrue(k.name, k in SettingsFilter.newItems("20261216-D02"))
            assertTrue(k.name, k in SettingsFilter.VALUE_ITEMS)
        }
        // 欄: 測位と方位の共通の値・軌跡の共通の値
        assertEquals(listOf(SettingKey.BACKGROUND_GPS), SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.POSITION_HEADING }.common)
        assertEquals(
            listOf(SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_COLOR, SettingKey.TRAIL_WIDTH),
            SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.TRACK }.common,
        )
    }
}
