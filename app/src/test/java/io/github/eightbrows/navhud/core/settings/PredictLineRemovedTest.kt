package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261216-D10 でなくした予測の線（保存の名前 predictLine・predictResponse・predictTurnSmoothSec・predictTurnDecaySec・predictLengthSec）:
 * 前の版の保存・設定ファイルにあっても、エラーにせず読み飛ばす。ほかの値は前と同じに読み、書き戻しには入れない。読めない項目にも数えない
 * （20261216-D09 の profileSize と同じ扱い）
 */
class PredictLineRemovedTest {

    private val names = listOf("predictLine", "predictResponse", "predictTurnSmoothSec", "predictTurnDecaySec", "predictLengthSec")
    private val presets = listOf("car.", "walk.", "air.", "custom1.", "custom2.", "custom3.")
    private val others = mapOf(
        "settingsFormat" to "2", "travelMode" to "WALK", "car.reachRadiusM" to "50.0", "walk.predictRings" to "true", "walk.predictKeepRing" to "false",
        "panReturnSec" to "45",
    )

    /** 前の版の値（読める値・範囲の外・読めない文字を混ぜる） */
    private val oldValues: Map<String, String> = presets.flatMap { pre ->
        listOf(pre + "predictLine" to "true", pre + "predictResponse" to "5", pre + "predictTurnSmoothSec" to "99", pre + "predictTurnDecaySec" to "abc", pre + "predictLengthSec" to "20")
    }.toMap()

    /** 保存の形 2: ほかの値（予測の距離環も）は予測の線の値がないときと同じに読み、書き戻しには入れない。変えた所の数にも入らない */
    @Test
    fun savedValuesAreSkipped() {
        val s = SettingsCodec.decode(others + oldValues)
        val plain = SettingsCodec.decode(others)
        assertEquals(plain, s)
        assertTrue(s.walkPreset.predictRings)
        assertFalse(s.walkPreset.predictKeepRing)
        assertEquals(SettingsCodec.encode(plain), SettingsCodec.encode(s))
        assertTrue(SettingsCodec.encode(s).keys.none { k -> names.any { k.endsWith(it) } })
        assertTrue(SettingsCodec.fullValues(s).keys.none { k -> names.any { k.endsWith(it) } })
        for (m in TravelMode.entries) assertEquals(m.name, plain.changedCount(m), s.changedCount(m))
    }

    /** 端末の保存からは、読み込みのときに消す名前（SettingsStore.load）。保存のときも設定の名前として片付ける */
    @Test
    fun removedFromTheDeviceSave() {
        for (k in oldValues.keys) {
            assertTrue(k, SettingsCodec.isObsoleteKey(k))
            assertTrue(k, SettingsCodec.isSettingsKey(k))
        }
        // 予測の距離環の名前は消さない
        assertFalse(SettingsCodec.isObsoleteKey("walk.predictRings"))
        assertFalse(SettingsCodec.isObsoleteKey("car.predictKeepRing"))
    }

    /** 設定ファイル（JSON）: 読み込みはエラーにならず、予測の線の値は読めない項目に数えない */
    @Test
    fun settingsFileWithPredictLineIsRead() {
        val json = """
            { "kind": "NavHUD-settings", "fileFormat": 2, "name": "前の版", "shortName": "前", "comment": "",
              "settings": { "settingsFormat": "2", "walk.etaFactor": "0.5", "walk.predictLine": "true", "car.predictLengthSec": "45",
                "car.predictRings": "false" } }
        """.trimIndent()
        val r = SettingsFileJson.read(json.toByteArray())
        assertTrue("$r", r is SettingsFileRead.Ok)
        val doc = (r as SettingsFileRead.Ok).doc
        assertTrue(SettingsCodec.importIssues(doc.values).isEmpty())
        val s = SettingsCodec.decode(doc.values + ("settingsFormat" to "2"))
        assertEquals(0.5, s.walkPreset.etaFactor, 0.0)
        assertFalse(s.carPreset.predictRings)
        val again = SettingsFileJson.write(doc.copy(values = SettingsCodec.encode(s) - "settingsFormat" - "travelMode"))
        assertFalse(again.contains("predictLine"))
        assertFalse(again.contains("predictLengthSec"))
        assertTrue(again.contains("\"car.predictRings\": \"false\""))
    }
}
