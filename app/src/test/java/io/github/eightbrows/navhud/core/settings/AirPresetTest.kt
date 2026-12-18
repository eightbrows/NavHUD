package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.withOldRingOrder
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.view.MainLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 航空機のプリセット（20261212-D08）: 歩行のあと・カスタム1〜3 の前。自動車・歩行と同じく決まった初期値。
 * 前の保存・設定ファイル（航空機の値がない）は初期値。設定ファイルの形式は 2 のまま
 */
class AirPresetTest {

    @Test
    fun orderAndFixedPresets() {
        assertEquals(listOf(TravelMode.CAR, TravelMode.WALK, TravelMode.AIR, TravelMode.CUSTOM1, TravelMode.CUSTOM2, TravelMode.CUSTOM3), TravelMode.entries)
        assertEquals(null, TravelMode.AIR.customIndex)
        assertEquals(TravelMode.AIR, NavSettings().baseOf(TravelMode.AIR))
        assertEquals(PresetValues.AIR, NavSettings().presetOf(TravelMode.AIR))
        assertEquals(PresetValues.AIR, SettingsDefaults.CURRENT.of(TravelMode.AIR))
    }

    @Test
    fun defaults() {
        val a = PresetValues.AIR
        // 広域の縮尺: 初期 5 km・AUTO の詳細側 0.5 km・広域側 5 km（R1 2.5 km。20261217-D01 から。前は 200 km（いちばん広域の段））
        assertEquals(5.0, a.initialRangeKm, 0.0)
        assertEquals(0.5, a.autoMinRangeKm, 0.0)
        assertEquals(5.0, a.autoMaxRangeKm, 0.0)
        assertTrue(a.autoRange)
        assertTrue(a.autoMaxRangeKm > PresetValues.CAR.autoMaxRangeKm)
        // 到着半径 1000 m（20261212-D09。選べる値のいちばん大きい値）・横の通過・通過の判定
        assertEquals(1000.0, a.reachRadiusM, 0.0)
        assertTrue(a.sidePass && a.passDetection)
        // 進み具合の係数 1.0
        assertEquals(1.0, a.etaFactor, 0.0)
        // 方位は GPS。止める / 戻す速度は地上の移動（タキシング）に合わせる
        assertEquals(HeadingMethod.GPS, a.headingMethod)
        assertEquals(8, a.holdEnterKmh)
        assertEquals(12, a.holdExitKmh)
        // 高度の表示 ON（前に挙げた航空機の値: 目盛り 自動・最小の幅 200 m・自動 30 秒・手動 200 m（20261217-D01 から。前は 1000 m）・矢印 10 秒・V/S 10 m/s・警告 150 m）
        val t = a.altTape
        assertTrue(t.on)
        assertEquals(AltTapeConfig.AIR, t)
        assertTrue(t.auto)
        assertTrue(t.tape && t.vsBar && t.arrow && t.wpMark && t.ground && t.sea)
        assertEquals(200, t.minSpanM)
        assertEquals(30, t.autoSec)
        assertEquals(200, t.spanM)
        assertEquals(10, t.arrowSec)
        assertEquals(10.0, t.vsFullMps, 0.0)
        assertTrue(t.warn)
        assertEquals(150, t.warnM)
        // 空港・滑走路は広域まで
        assertEquals(MapRange.UPTO_100KM, a.landmarks[LandmarkItem.AIRPORT_CIVIL_LARGE])
        assertEquals(MapRange.UPTO_100KM, a.landmarks[LandmarkItem.RUNWAY])
        assertTrue(a.landmarks.getValue(LandmarkItem.RUNWAY).ordinal >= PresetValues.CAR.landmarks.getValue(LandmarkItem.RUNWAY).ordinal)
        assertEquals(MapRange.UPTO_10KM, a.mapItems[MapItem.NATIONAL_ROAD])
        // 予測の距離環は ON（20261216-D11 に実機の設定にした。自動車・歩行と同じ）、WP の環は中点中心（20261217-D01 から。前は OFF）
        assertTrue(a.predictRings)
        assertEquals(WpRingMode.MID, a.wpRing)
        // 自動車・歩行とは違う
        assertNotEquals(PresetValues.CAR, a)
        assertNotEquals(PresetValues.WALK, a)
    }

    @Test
    fun oldSavesAndFilesGetTheDefaults() {
        // 前の版の保存（形 2・航空機の値なし）
        val old = SettingsCodec.encode(NavSettings().editPreset { it.copy(reachRadiusM = 50.0) }).filterKeys { !it.startsWith("air.") }
        assertEquals(PresetValues.AIR, SettingsCodec.decode(old).airPreset)
        // 航空機を選んだまま保存して読み直す（変えた値も）
        val s = NavSettings().selectTravelMode(TravelMode.AIR).editPreset { it.copy(reachRadiusM = 200.0) }
        val back = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(TravelMode.AIR, back.travelMode)
        assertEquals(200.0, back.presetOf(TravelMode.AIR).reachRadiusM, 0.0)
        assertEquals(200.0, back.selectTravelMode(TravelMode.CAR).airPreset.reachRadiusM, 0.0)
        assertEquals(s, back)
        assertEquals(1, s.changedCount(TravelMode.AIR))
        // 初期値のままなら air. の値は書かない
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { it.startsWith("air.") })
        // D07 の設定ファイル（形式 2・航空機の値なし）: 読める・航空機は初期値・知らない項目の知らせはない
        val json = """{"kind":"NavHUD-settings","fileFormat":2,"name":"旧","shortName":"旧","comment":"","settings":{"settingsFormat":"2","car.reachRadiusM":"50.0"}}"""
        val read = SettingsFileJson.read(json.toByteArray()) as SettingsFileRead.Ok
        val fs = SettingsLibrary.settingsOf(read.doc.values, TravelMode.AIR)
        // 前の版のファイルなので、予測の距離環は前の並びの保存として読む（20261217-D01）
        assertEquals(PresetValues.AIR.withOldRingOrder(TravelMode.AIR), fs.airPreset)
        assertEquals(50.0, fs.carPreset.reachRadiusM, 0.0)
        assertTrue(SettingsCodec.importIssues(read.doc.values).isEmpty())
        // 形式は 2 のまま
        assertEquals(2L, SettingsFileJson.FILE_FORMAT)
        assertEquals("2", SettingsCodec.FORMAT)
    }

    @Test
    fun customCanStartFromAir() {
        val s = NavSettings().resetCustom(TravelMode.CUSTOM2, TravelMode.AIR)
        assertEquals(TravelMode.AIR, s.baseOf(TravelMode.CUSTOM2))
        assertEquals(PresetValues.AIR, s.presetOf(TravelMode.CUSTOM2))
        assertEquals(0, s.changedCount(TravelMode.CUSTOM2))
        val c = NavSettings().selectTravelMode(TravelMode.AIR).editPreset { it.copy(etaFactor = 0.8) }.copyToCustom(TravelMode.CUSTOM1, TravelMode.AIR)
        assertEquals(0.8, c.presetOf(TravelMode.CUSTOM1).etaFactor, 0.0)
        assertEquals(c, SettingsCodec.decode(SettingsCodec.encode(c)))
        // 航空機は「初期値に戻す」で初期値に
        val r = NavSettings().selectTravelMode(TravelMode.AIR).editPreset { it.copy(reachRadiusM = 100.0) }.resetPreset(TravelMode.AIR)
        assertEquals(PresetValues.AIR, r.airPreset)
    }

    /** 上部バーの名前（日本語「航空機」・英語「Air」）。上部バーの幅の見積もりはいちばん長い「カスタム1」のまま */
    @Test
    fun topBarNames() {
        fun name(dir: String) = Regex("""<string name="travel_air">([^<]*)</string>""").find(File("src/main/res/$dir/strings.xml").readText())!!.groupValues[1]
        assertEquals("航空機", name("values-ja"))
        assertEquals("Air", name("values"))
        assertTrue(R.string::class.java.fields.any { it.name == "travel_air" })
        fun w(s: String): Float = s.sumOf { (if (it.code < 0x2000) 0.6 else 1.0) * 13.0 }.toFloat()
        assertEquals("カスタム1", MainLayout.longestBy(listOf("自動車", "歩行", "航空機", "カスタム1"), ::w))
        assertEquals("Custom 1", MainLayout.longestBy(listOf("Car", "Walk", "Air", "Custom 1"), ::w))
    }
}
