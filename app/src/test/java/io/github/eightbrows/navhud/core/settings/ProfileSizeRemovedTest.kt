package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D09 でなくした標高プロファイル（保存の名前 profileSize）: 前の版の保存・設定ファイルにあっても、エラーにせず読み飛ばす。
 * ほかの値は前と同じに読み、書き戻しには入れない。読めない項目にも数えない
 */
class ProfileSizeRemovedTest {

    private val others = mapOf("settingsFormat" to "2", "travelMode" to "WALK", "car.reachRadiusM" to "50.0", "walk.gsAverageSec" to "5", "panReturnSec" to "45")

    /** 保存の形 2（各プリセットの profileSize）: ほかの値は profileSize がないときと同じに読み、書き戻しには入れない */
    @Test
    fun savedPresetValuesAreSkipped() {
        val withOld = others + mapOf(
            "car.profileSize" to "SMALL", "walk.profileSize" to "LARGE", "air.profileSize" to "MEDIUM",
            "custom1.profileSize" to "SMALL", "custom2.profileSize" to "nope", "custom3.profileSize" to "OFF",
        )
        val s = SettingsCodec.decode(withOld)
        assertEquals(SettingsCodec.decode(others), s)
        assertEquals(SettingsCodec.encode(SettingsCodec.decode(others)), SettingsCodec.encode(s))
        assertTrue(SettingsCodec.encode(s).keys.none { it.endsWith("profileSize") })
        assertTrue(SettingsCodec.fullValues(s).keys.none { it.endsWith("profileSize") })
        // 変えた所の数にも入らない
        for (m in TravelMode.entries) assertEquals(m.name, SettingsCodec.decode(others).changedCount(m), s.changedCount(m))
    }

    /** 前の形（20261121-D02 まで）の全体の profileSize: ほかの値は前と同じに読み、移動のプリセットの見分けも前と同じ */
    @Test
    fun legacyGlobalValueIsSkipped() {
        val legacy = mapOf("rangeStepsKm" to "0.1,0.5,1.0", "uiTheme" to "AMBER", "travelMode" to "CUSTOM")
        assertEquals(SettingsCodec.decode(legacy), SettingsCodec.decode(legacy + ("profileSize" to "LARGE")))
        // 設定の名前が profileSize だけの前の保存も、前と同じく前の版の設定として読む（カスタム1）
        assertEquals(TravelMode.CUSTOM1, SettingsCodec.decode(mapOf("profileSize" to "SMALL")).travelMode)
        assertEquals(TravelMode.CAR, SettingsCodec.decode(emptyMap()).travelMode)
    }

    /** 端末の保存からは、読み込みのときに消す名前（SettingsStore.load）。保存のときも設定の名前として片付ける */
    @Test
    fun removedFromTheDeviceSave() {
        for (k in listOf("profileSize", "car.profileSize", "walk.profileSize", "air.profileSize", "custom1.profileSize", "custom3.profileSize")) {
            assertTrue(k, SettingsCodec.isObsoleteKey(k))
            assertTrue(k, SettingsCodec.isSettingsKey(k))
        }
        assertFalse(SettingsCodec.isObsoleteKey("car.reachRadiusM"))
    }

    /** 設定ファイル（JSON）: 読み込みはエラーにならず、profileSize は読めない項目に数えない */
    @Test
    fun settingsFileWithProfileSizeIsRead() {
        val json = """
            { "kind": "NavHUD-settings", "fileFormat": 2, "name": "前の版", "shortName": "前", "comment": "",
              "appVersion": "20261216-D08", "travelMode": "CAR",
              "settings": { "settingsFormat": "2", "car.profileSize": "MEDIUM", "walk.profileSize": "SMALL", "car.reachRadiusM": "50.0" } }
        """.trimIndent()
        val r = SettingsFileJson.read(json.toByteArray())
        assertTrue("$r", r is SettingsFileRead.Ok)
        val doc = (r as SettingsFileRead.Ok).doc
        assertEquals(mapOf("car.profileSize" to "MEDIUM", "walk.profileSize" to "SMALL", "car.reachRadiusM" to "50.0"), doc.values)
        assertTrue(SettingsCodec.importIssues(doc.values).isEmpty())
        val s = SettingsCodec.decode(doc.values + ("settingsFormat" to "2"))
        assertEquals(50.0, s.carPreset.reachRadiusM, 0.0)
        // （前の版のファイルなので、予測の距離環の枠は並べ直した値を書く。20261217-D01）
        assertEquals(mapOf("car.reachRadiusM" to "50.0"), SettingsCodec.encode(s).filterKeys { it.startsWith("car.") && !it.startsWith("car.predictRing") })
        // 書き直した設定ファイルには入らない
        val again = SettingsFileJson.write(doc.copy(values = SettingsCodec.encode(s) - "settingsFormat" - "travelMode"))
        assertFalse(again.contains("profileSize"))
    }
}
