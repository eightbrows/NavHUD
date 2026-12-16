package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.WpRingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D11: 開発者の実機の保存の値を初期値にした（共通の値と自動車・歩行・航空機。カスタムと端末ごとの値は入れない）。
 * 保存は初期値から変えた所だけなので、実機の保存は新しい版でも前と同じ値で読めること、変えていない項目の付いていき方を確かめる
 */
class DeviceDefaultsD11Test {

    /** 20261216-D10 までの初期値（前の版の読み方） */
    private val before = SettingsDefaults(TestSettings.BEFORE_D11, TestSettings.CAR_BEFORE_D11, TestSettings.WALK_BEFORE_D11, TestSettings.AIR_BEFORE_D11)

    /** 実機の保存（D10。設定の値の名前だけ。前回の位置・識別名・コメント・回数などは入れない） */
    private val device = mapOf(
        "settingsFormat" to "2", "travelMode" to "CAR",
        "mapLineWidthLevel" to "4", "trailColor" to "ORANGE", "trailWidthPct" to "150",
        "car.predictRings" to "true", "car.predictKeepRing" to "false", "car.predictTextPct" to "120", "car.wpRing" to "MID",
        "car.altTape" to "true", "car.altTapeVsBar" to "false", "car.altTapeArrow" to "false", "car.altTapeWarn" to "true",
        "car.altTapeAuto" to "false", "car.altTapeSpanM" to "20",
        "car.predictRing1On" to "false", "car.predictRing2On" to "false", "car.predictRing3On" to "false",
        "car.predictRing6On" to "true", "car.predictRing7On" to "true",
        "car.mapItems" to "NATIONAL_ROAD:UPTO_10KM,PREF_ROAD:UPTO_5KM",
        "walk.predictRings" to "true", "walk.mapItems" to "NATIONAL_ROAD:UPTO_10KM,PREF_ROAD:UPTO_5KM",
        "air.predictRings" to "true",
        "custom1.base" to "AIR", "custom1.copied" to "true", "custom1.altTapeMinSpanM" to "20",
        "custom2.base" to "CAR", "custom2.mapItems" to "NATIONAL_ROAD:UPTO_10KM,PREF_ROAD:UPTO_5KM",
        "custom3.base" to "CAR",
        // 前の版の名前（今は読まない）
        "mapPrefRoads" to "false", "mapLayers" to "COASTLINE,ROAD", "mapBrightness" to "COASTLINE:5", "wpButtonsSide" to "RIGHT",
    )

    private fun noCustom(m: Map<String, String>) = m.filterKeys { !it.startsWith("custom") }

    @Test
    fun theDeviceSaveIsNowTheDefault() {
        val old = SettingsCodec.decode(device, before)
        val now = SettingsCodec.decode(device)
        // 共通の値と自動車・歩行・航空機は、前の版と同じ値で読む
        assertEquals(noCustom(SettingsCodec.fullValues(old)), noCustom(SettingsCodec.fullValues(now)))
        // その値が新しい初期値（変えた所はない）
        assertEquals(noCustom(SettingsCodec.fullValues(old)), noCustom(SettingsCodec.fullValues(NavSettings())))
        assertEquals(emptyList<String>(), SettingsCodec.commonChanges(now))
        for (m in TravelMode.FIXED) assertEquals("$m", 0, now.changedCount(m))
        // 保存し直すと、共通の値と自動車・歩行・航空機は何も書かない（保存の形・選んでいるプリセット・カスタムだけ）
        assertEquals(setOf("settingsFormat", "travelMode"), noCustom(SettingsCodec.encode(now)).keys)
    }

    @Test
    fun newDefaults() {
        val d = NavSettings()
        // 共通の値: 線の太さ 4・通った跡はオレンジで 150%
        assertEquals(4, d.mapLineWidth)
        assertEquals(TrackColor.ORANGE, d.trailColor)
        assertEquals(150, d.trailWidthPct)
        assertEquals(100, d.trackWidthPct)
        // 自動車
        val car = PresetValues.CAR
        assertTrue(car.predictRings)
        assertEquals(listOf(5, 10), PredictRings.minutesToDraw(car.predictRingSlots))
        assertFalse(car.predictKeepRing)
        assertEquals(120, car.predictTextPct)
        assertEquals(WpRingMode.MID, car.wpRing)
        assertEquals(TestSettings.ALT_TAPE_CAR_BEFORE_D11.copy(on = true, vsBar = false, arrow = false, warn = true, auto = false, spanM = 20), car.altTape)
        // 地図の項目: 自動車と歩行は国道 R1 10 km・県道 R1 5 km まで。航空機は前のまま（国道 R1 10 km・県道 OFF）
        for (p in listOf(car, PresetValues.WALK)) {
            assertEquals(MapRange.UPTO_10KM, p.mapItems[MapItem.NATIONAL_ROAD])
            assertEquals(MapRange.UPTO_5KM, p.mapItems[MapItem.PREF_ROAD])
        }
        assertEquals(TestSettings.AIR_BEFORE_D11.mapItems, PresetValues.AIR.mapItems)
        assertEquals(MapRange.OFF, PresetValues.AIR.mapItems[MapItem.PREF_ROAD])
        // 歩行・航空機は予測の距離環だけ ON にした（ほかは前のまま）
        assertEquals(TestSettings.WALK_BEFORE_D11.copy(predictRings = true, mapItems = car.mapItems), PresetValues.WALK)
        assertEquals(TestSettings.AIR_BEFORE_D11.copy(predictRings = true), PresetValues.AIR)
        // 自動車のほかの値は前のまま
        assertEquals(
            TestSettings.CAR_BEFORE_D11.copy(
                predictRings = true, predictRingSlots = car.predictRingSlots, predictKeepRing = false, predictTextPct = 120,
                wpRing = WpRingMode.MID, altTape = car.altTape, mapItems = car.mapItems,
            ),
            car,
        )
    }

    @Test
    fun valuesThatFollowTheNewDefaults() {
        val old = SettingsCodec.decode(device, before)
        val now = SettingsCodec.decode(device)
        // カスタムは元の初期値と比べて変えた所だけを保存しているので、変えていない項目は新しい初期値に付いていく:
        // カスタム1（元: 航空機）は予測の距離環が ON になる
        val c1 = SettingsCodec.diff(old, now).filter { it.group == TravelMode.CUSTOM1 }.map { it.field }
        assertEquals(listOf("predictRings"), c1)
        // カスタム2・3（元: 自動車）は、自動車の新しい初期値になる（カスタム2 の地図の項目は保存の値のままで同じ）
        assertEquals(PresetValues.CAR, now.customPresets[2])
        assertEquals(PresetValues.CAR, now.customPresets[1])
        assertEquals(PresetValues.CAR.mapItems, old.customPresets[1].mapItems)
        // 前の版で初期値のままだった項目: 保存のない値は新しい初期値（例: 前の初期値のままの設定ファイルの通った跡の色）
        assertEquals(TrackColor.MAP, SettingsCodec.decode(mapOf("settingsFormat" to "2"), before).trailColor)
        assertEquals(TrackColor.ORANGE, SettingsCodec.decode(mapOf("settingsFormat" to "2")).trailColor)
    }
}
