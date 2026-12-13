package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.SettingsFileJson
import io.github.eightbrows.navhud.core.settings.SettingsFileRead
import io.github.eightbrows.navhud.core.settings.SettingsLibrary
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.presetOf
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 到着半径に 1000 m を足した（20261212-D09）: 選べる値・航空機の初期値・前の保存と設定ファイルの値はそのまま */
class ReachRadius1000Test {

    @Test
    fun choicesAndAirDefault() {
        assertEquals(listOf(10.0, 15.0, 20.0, 30.0, 50.0, 100.0, 200.0, 500.0, 1000.0), NavSettings.REACH_RADIUS_CHOICES_M)
        assertEquals(1000.0, PresetValues.AIR.reachRadiusM, 0.0)
        // 自動車・歩行の初期値は前のまま
        assertEquals(30.0, PresetValues.CAR.reachRadiusM, 0.0)
        assertEquals(15.0, PresetValues.WALK.reachRadiusM, 0.0)
        // 1000 m はどのプリセットでも選べて、保存して読み直せる
        for (m in TravelMode.entries) {
            val s = NavSettings().selectTravelMode(m).editPreset { it.copy(reachRadiusM = 1000.0) }
            val back = SettingsCodec.decode(SettingsCodec.encode(s))
            assertEquals("$m", 1000.0, back.presetOf(m).reachRadiusM, 0.0)
        }
    }

    @Test
    fun oldSavesAreReadAsTheyAre() {
        // D08 の保存: 航空機で 500 m を選んでいた（そのときは初期値なので保存していない）→ 新しい初期値 1000 m に付いていく
        val d08 = SettingsCodec.encode(NavSettings().selectTravelMode(TravelMode.AIR))
        assertTrue(d08.keys.none { it.startsWith("air.reachRadiusM") })
        assertEquals(1000.0, SettingsCodec.decode(d08).airPreset.reachRadiusM, 0.0)
        // 保存してある値はそのまま読む（航空機 200 m・自動車 500 m）
        val saved = d08 + mapOf("air.reachRadiusM" to "200.0", "car.reachRadiusM" to "500.0")
        val s = SettingsCodec.decode(saved)
        assertEquals(200.0, s.airPreset.reachRadiusM, 0.0)
        assertEquals(500.0, s.carPreset.reachRadiusM, 0.0)
        // 設定ファイルの値もそのまま（1000 m も読める）
        val json = """{"kind":"NavHUD-settings","fileFormat":2,"name":"x","shortName":"x","comment":"","settings":{"settingsFormat":"2","car.reachRadiusM":"1000.0","walk.reachRadiusM":"500.0"}}"""
        val read = SettingsFileJson.read(json.toByteArray()) as SettingsFileRead.Ok
        val fs = SettingsLibrary.settingsOf(read.doc.values, TravelMode.CAR)
        assertEquals(1000.0, fs.carPreset.reachRadiusM, 0.0)
        assertEquals(500.0, fs.walkPreset.reachRadiusM, 0.0)
        assertEquals(1000.0, fs.airPreset.reachRadiusM, 0.0)
        assertTrue(SettingsCodec.importIssues(read.doc.values).isEmpty())
    }
}
