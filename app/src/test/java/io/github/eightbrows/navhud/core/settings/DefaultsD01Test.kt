package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.WpRingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 初期値の見直しと、予測の距離環の 10 本の枠の読み替え。
 * 前の保存・設定ファイル（並びの印 predictRingOrder がない）は、20261216-D11 までの並びで 10 本を組み立ててから、ON の分だけを
 * 新しい初期値の 10 本に移して読む。
 * どの保存も、ON の環の分（描く環）が前と同じになることを確かめる
 */
class DefaultsD01Test {

    /** 描く環の分（ON の分。重なりなし・小さい順） */
    private fun on(p: PresetValues) = PredictRings.minutesToDraw(p.predictRingSlots)

    /** 前の版の初期値で描いていた環の分 */
    private val before = mapOf(TravelMode.CAR to listOf(5, 10), TravelMode.WALK to listOf(5, 10, 15), TravelMode.AIR to listOf(5, 10, 20))

    /** プリセットの元（カスタムは customBase） */
    private fun NavSettings.base(m: TravelMode) = baseOf(m)

    /** 前の保存を読み、保存し直してもう一度読んでも同じで、ON の分が前と同じか */
    private fun assertKeepsRings(what: String, saved: Map<String, String>, expect: (TravelMode, NavSettings) -> List<Int>) {
        val s = SettingsCodec.decode(saved)
        for (m in TravelMode.entries) assertEquals("$what $m", expect(m, s), on(s.presetOf(m)))
        val enc = SettingsCodec.encode(s)
        assertEquals(what, SettingsCodec.RING_ORDER, enc[SettingsCodec.KEY_RING_ORDER])
        val again = SettingsCodec.decode(enc)
        assertEquals(what, s, again)
        assertEquals(what, enc, SettingsCodec.encode(again))
    }

    @Test
    fun newDefaults() {
        val rings = listOf(1, 2, 3, 5, 10, 15, 20, 30, 40, 60).map { PredictRing(it == 5 || it == 10, it) }
        for (p in listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR)) {
            assertEquals(rings, p.predictRingSlots)
            assertEquals(120, p.predictTextPct)
            assertTrue(p.predictKeepRing)
            assertEquals(WpRingMode.MID, p.wpRing)
            assertEquals(MapRange.UPTO_5KM, p.mapItems[MapItem.PREF_ROAD])
        }
        // 高度の表示: 最小の幅 20 / 20 / 200 m、自動の秒数 30 秒、手動の幅 20 / 20 / 200 m
        assertEquals(listOf(20, 20, 200), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.altTape.minSpanM })
        assertEquals(listOf(30, 30, 30), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.altTape.autoSec })
        assertEquals(listOf(20, 20, 200), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.altTape.spanM })
        // 縮尺: 起動時 R1 250 m / 100 m / 2.5 km、自動縮尺の広域の上限 R1 250 m / 100 m / 2.5 km、待機 2 秒、WP を過ぎてから 10 秒
        assertEquals(listOf(0.5, 0.2, 5.0), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.initialRangeKm })
        assertEquals(listOf(0.5, 0.2, 5.0), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.autoMaxRangeKm })
        assertEquals(listOf(2, 2, 2), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.autoRangeZoomInDelaySec })
        assertEquals(listOf(10, 10, 10), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.autoHoldAfterWpSec })
        // 速いときに自動縮尺の広域の上限を広域側にする: 60 / 15 / 150 km/h、1 段、広げるまで 20 秒、戻すまで 10 秒
        assertEquals(listOf(60, 15, 150), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.autoWidenKmh })
        assertEquals(listOf(20, 20, 20), listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).map { it.autoWidenSec })
        for (p in listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR)) assertEquals(1 to 10, p.autoWidenSteps to p.autoWidenBackSec)
        assertEquals(listOf(1, 2, 3), NavSettings.AUTO_WIDEN_STEPS_CHOICES)
        assertTrue(listOf(PresetValues.CAR, PresetValues.WALK, PresetValues.AIR).all { it.autoWiden })
        // 速さの選べる値に OFF（0）はない
        assertFalse(0 in NavSettings.AUTO_WIDEN_KMH_CHOICES)
        for (v in listOf(5, 15, 60, 150, 300)) assertTrue("$v", v in NavSettings.AUTO_WIDEN_KMH_CHOICES)
        assertEquals(NavSettings.AUTO_WIDEN_KMH_CHOICES.sorted(), NavSettings.AUTO_WIDEN_KMH_CHOICES)
        assertEquals(5..60, NavSettings.AUTO_WIDEN_SEC_RANGE)
    }

    @Test
    fun theZoomInWaitFollowsTheDefaultUnlessChanged() {
        // 変えていない保存は新しい初期値（2 秒）。変えてある保存は、前の初期値と同じ 5 秒でも、そのまま読む
        val s = SettingsCodec.decode(mapOf("settingsFormat" to "2", "custom1.base" to "AIR", "walk.autoRangeZoomInDelaySec" to "5", "custom2.base" to "CAR", "custom2.autoRangeZoomInDelaySec" to "10"))
        assertEquals(listOf(2, 5, 2, 2, 10, 2), TravelMode.entries.map { s.presetOf(it).autoRangeZoomInDelaySec })
        val enc = SettingsCodec.encode(s)
        assertEquals("5", enc["walk.autoRangeZoomInDelaySec"])
        assertFalse("car.autoRangeZoomInDelaySec" in enc)
        assertEquals(s, SettingsCodec.decode(enc))
    }

    @Test
    fun newSettingsMissingInOldSavesAreTheNewDefaults() {
        // 前の保存・設定ファイルには、速さ・段数・2 つの時間がない: そのプリセットの新しい初期値（カスタムは元の初期値）
        val s = SettingsCodec.decode(mapOf("settingsFormat" to "2", "travelMode" to "WALK", "custom1.base" to "AIR"))
        assertEquals(listOf(60, 15, 150, 150, 60, 60), TravelMode.entries.map { s.presetOf(it).autoWidenKmh })
        assertTrue(TravelMode.entries.all { s.presetOf(it).run { autoWidenSec == 20 && autoWidenSteps == 1 && autoWidenBackSec == 10 } })
        assertTrue(SettingsCodec.encode(s).keys.none { it.contains("autoWiden") })
        // 変えた値は保存して読み戻せる。選べない値・範囲の外・5 秒刻みでない値は初期値
        val c = NavSettings().editPreset { it.copy(autoWidenKmh = 80, autoWidenSec = 45, autoWidenSteps = 3, autoWidenBackSec = 60) }
        val enc = SettingsCodec.encode(c)
        assertEquals("80", enc["car.autoWidenKmh"])
        assertEquals("45", enc["car.autoWidenSec"])
        assertEquals("3", enc["car.autoWidenSteps"])
        assertEquals("60", enc["car.autoWidenBackSec"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 20261217-D01 の保存（速さ・続ける時間だけ）はそのまま読み、段数・戻すまでの時間は初期値
        val d01 = SettingsCodec.decode(enc - setOf("car.autoWidenSteps", "car.autoWidenBackSec")).carPreset
        assertEquals(listOf(80, 45, 1, 10), listOf(d01.autoWidenKmh, d01.autoWidenSec, d01.autoWidenSteps, d01.autoWidenBackSec))
        for ((v, want) in listOf("0" to 1, "4" to 1, "x" to 1, "2" to 2)) {
            assertEquals(v, want, SettingsCodec.decode(enc + ("car.autoWidenSteps" to v)).carPreset.autoWidenSteps)
        }
        for ((v, want) in listOf("55" to 60, "400" to 60, "x" to 60, "-5" to 60, "100" to 100)) {
            assertEquals(v, want, SettingsCodec.decode(enc + ("car.autoWidenKmh" to v)).carPreset.autoWidenKmh)
        }
        for ((v, want) in listOf("3" to 20, "61" to 20, "22" to 20, "65" to 20, "5" to 5, "60" to 60)) {
            assertEquals(v, want, SettingsCodec.decode(enc + ("car.autoWidenSec" to v)).carPreset.autoWidenSec)
            assertEquals(v, if (want == 20) 10 else want, SettingsCodec.decode(enc + ("car.autoWidenBackSec" to v)).carPreset.autoWidenBackSec)
        }
        // 設定画面: 縮尺の欄のプリセットの値で、自動縮尺の広域の上限のすぐ後（巡航時の広域拡張の囲みの中）
        val range = SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.RANGE }
        val i = range.preset.indexOf(SettingKey.AUTO_MAX)
        assertEquals(
            listOf(SettingKey.AUTO_WIDEN, SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_SEC, SettingKey.AUTO_WIDEN_BACK_SEC),
            SettingsOutline.boxItems(range.preset[i + 1]),
        )
        assertEquals("20261217-D01", SettingsFilter.INTRODUCED[SettingKey.AUTO_WIDEN_SPEED])
        assertEquals("20261217-D01", SettingsFilter.INTRODUCED[SettingKey.AUTO_WIDEN_SEC])
        assertEquals("20261218-D01", SettingsFilter.INTRODUCED[SettingKey.AUTO_WIDEN_STEPS])
        assertEquals("20261218-D01", SettingsFilter.INTRODUCED[SettingKey.AUTO_WIDEN_BACK_SEC])
    }

    /** A02（2026-12-16 23:40）に実機から読んだ保存（設定の値の名前だけ。前回の位置・識別名・コメント・回数などは入れない） */
    private val deviceA02 = mapOf(
        "settingsFormat" to "2", "travelMode" to "CAR",
        "custom1.base" to "AIR", "custom1.copied" to "true", "custom1.altTapeMinSpanM" to "20",
        "custom2.base" to "CAR", "custom3.base" to "CAR",
        // 前の版の名前（今は読まない）
        "mapPrefRoads" to "false", "mapLayers" to "COASTLINE,ROAD", "mapBrightness" to "COASTLINE:5", "wpButtonsSide" to "RIGHT",
    )

    @Test
    fun deviceSaveKeepsTheRingMinutes() {
        // 自動車 5・10 分、歩行 5・10・15 分、航空機 5・10・20 分。カスタムは元に従う（カスタム1 は航空機、カスタム2・3 は自動車）
        assertKeepsRings("A02", deviceA02) { m, s -> before.getValue(s.base(m)) }
        val s = SettingsCodec.decode(deviceA02)
        assertEquals(listOf(5, 10, 20), on(s.presetOf(TravelMode.CUSTOM1)))
        assertEquals(20, s.presetOf(TravelMode.CUSTOM1).altTape.minSpanM)
        // 10 本の分はどれも新しい初期値と同じ（前の OFF の枠の分は残さない）。変えた所は 自動車 0・歩行 1（15 分の ON）・航空機 1（20 分の ON）、
        // カスタム1 は 20 分の ON と高度の表示の最小の幅の 2、カスタム2・3 は 0
        for (m in TravelMode.entries) assertEquals("$m", PredictRings.DEFAULT.map { it.min }, s.presetOf(m).predictRingSlots.map { it.min })
        assertEquals(PresetValues.CAR, s.carPreset)
        assertEquals(listOf(0, 1, 1, 2, 0, 0), listOf(TravelMode.CAR, TravelMode.WALK, TravelMode.AIR, TravelMode.CUSTOM1, TravelMode.CUSTOM2, TravelMode.CUSTOM3).map(s::changedCount))
        val rings = SettingsCodec.encode(s).filterKeys { "predictRing" in it && it != SettingsCodec.KEY_RING_ORDER }
        assertEquals(mapOf("walk.predictRing6On" to "true", "air.predictRing7On" to "true", "custom1.predictRing7On" to "true"), rings)
        // 新しく入れた端末（何も保存していない）は新しい初期値
        val fresh = SettingsCodec.decode(emptyMap())
        for (m in TravelMode.FIXED) assertEquals("$m", listOf(5, 10), on(fresh.presetOf(m)))
        assertEquals(NavSettings(), fresh)
        assertTrue(!SettingsCodec.oldRingOrder(emptyMap()))
        assertTrue(SettingsCodec.oldRingOrder(deviceA02))
        assertTrue(!SettingsCodec.oldRingOrder(SettingsCodec.encode(s)))
    }

    @Test
    fun olderSavesKeepTheRingMinutes() {
        // D11 の実機の保存（D10 で書いたもの。自動車の 1〜3 本目 OFF・6・7 本目 ON を書いてある）
        val d11 = mapOf(
            "settingsFormat" to "2", "travelMode" to "CAR",
            "car.predictRings" to "true", "car.predictKeepRing" to "false", "car.predictTextPct" to "120",
            "car.predictRing1On" to "false", "car.predictRing2On" to "false", "car.predictRing3On" to "false",
            "car.predictRing6On" to "true", "car.predictRing7On" to "true",
            "walk.predictRings" to "true", "air.predictRings" to "true",
            "custom1.base" to "AIR", "custom1.copied" to "true", "custom2.base" to "CAR", "custom3.base" to "CAR",
        )
        assertKeepsRings("D11", d11) { m, s -> before.getValue(s.base(m)) }
        // D11 より前（D08 のころ）の保存: 予測の距離環の値は書いていない
        val d08 = mapOf("settingsFormat" to "2", "travelMode" to "WALK", "car.reachRadiusM" to "50.0", "custom1.base" to "WALK")
        assertKeepsRings("D08", d08) { m, s -> before.getValue(s.base(m)) }
        // 前の形（20261121-D02 まで。保存の形の名前がない）
        val legacy = mapOf("uiTheme" to "GREEN", "reachRadiusM" to "30")
        assertKeepsRings("legacy", legacy) { m, s -> before.getValue(s.base(m)) }
        // 枠の分を変えていた保存: 自動車の 1 本目を 50 分・ON、歩行の 4 本目を ON
        val changed = mapOf(
            "settingsFormat" to "2", "travelMode" to "CAR",
            "car.predictRing1Min" to "50", "car.predictRing1On" to "true", "walk.predictRing4On" to "true",
        )
        assertKeepsRings("changed", changed) { m, s ->
            when (s.base(m)) {
                TravelMode.CAR -> if (m == TravelMode.CAR) listOf(5, 10, 50) else listOf(5, 10)
                TravelMode.WALK -> listOf(5, 10, 15, 20)
                else -> listOf(5, 10, 20)
            }
        }
    }

    @Test
    fun onMinutesMoveIntoTheNewTenSlots() {
        fun old(vararg on: Int, off: List<Int> = emptyList()) = on.map { PredictRing(true, it) } + off.map { PredictRing(false, it) }
        fun List<PredictRing>.text() = joinToString(",") { "${it.min}${if (it.on) "T" else ""}" }
        // 前の初期値（自動車・歩行・航空機）
        assertEquals("1,2,3,5T,10T,15,20,30,40,60", PredictRings.fromOldOrder(PredictRings.OLD_ORDER_CAR).text())
        assertEquals("1,2,3,5T,10T,15T,20,30,40,60", PredictRings.fromOldOrder(PredictRings.OLD_ORDER_WALK).text())
        assertEquals("1,2,3,5T,10T,15,20T,30,40,60", PredictRings.fromOldOrder(PredictRings.OLD_ORDER_AIR).text())
        // 新しい 10 本にない分は、いちばん大きい OFF の枠（60、次に 40）と入れ替える。60 が ON なら 40 から
        assertEquals("1,2,3,5T,10T,15,20,30,120T,240T", PredictRings.fromOldOrder(old(240, 5, 10, 120)).text())
        assertEquals("1,2,3,5,10,15,20,30,50T,60T", PredictRings.fromOldOrder(old(60, 50)).text())
        // 前に OFF だった 5・10 分は OFF。同じ分の枠が重なっていても 1 本（OFF の枠の分は見ない）
        assertEquals("1,2,3,5,10,15,20,30,40,60", PredictRings.fromOldOrder(old(off = listOf(5, 10, 90))).text())
        assertEquals("1,2,3,5T,10,15,20,30,40,60", PredictRings.fromOldOrder(old(5, 5, off = listOf(5, 480))).text())
        // 10 本とも新しい 10 本にない分で ON でも、全部残る
        val all = listOf(45, 50, 90, 120, 180, 240, 300, 360, 480, 600)
        assertEquals(all, PredictRings.minutesToDraw(PredictRings.fromOldOrder(old(*all.toIntArray()))))
    }

    @Test
    fun savesWrittenByD01AreReadAsTheyAre() {
        // 20261217-D01 が書き直した自動車の保存（並びの印あり。前の 10 本の分を分の順に並べたもの）: 並べ替えずにそのまま読む
        val old = listOf(5, 10, 15, 30, 60, 90, 120, 180, 240, 480).map { PredictRing(it <= 10, it) }
        val saved = SettingsCodec.encode(NavSettings().let { it.copy(carPreset = it.carPreset.copy(predictRingSlots = old)) })
        assertEquals("2", saved[SettingsCodec.KEY_RING_ORDER])
        assertFalse(SettingsCodec.oldRingOrder(saved))
        val s = SettingsCodec.decode(saved)
        assertEquals(old, s.carPreset.predictRingSlots)
        assertEquals(14, s.changedCount(TravelMode.CAR))
        assertEquals(saved, SettingsCodec.encode(s))
    }

    @Test
    fun d02FilesKeepTheRingMinutes() {
        val dir = listOf(File("src/test/resources/settings_d02/settings_files"), File("app/src/test/resources/settings_d02/settings_files")).first { it.isDirectory }
        val files = dir.listFiles()!!.sortedBy { it.name }
        assertEquals(10, files.size)
        for (f in files) {
            val doc = (SettingsFileJson.read(f.readBytes()) as SettingsFileRead.Ok).doc
            assertNull(f.name, doc.values[SettingsCodec.KEY_RING_ORDER])
            val s = SettingsLibrary.settingsOf(doc.values, TravelMode.CAR)
            for (m in TravelMode.entries) assertEquals("${f.name} $m", before.getValue(s.base(m)), on(s.presetOf(m)))
            // 読めない項目の知らせは出さない（枠は新しい並びに移す前の、ファイルの枠のまま比べる）
            assertTrue(f.name, SettingsCodec.importIssues(doc.values).none { "predictRing" in it.key })
            // 予測の距離環で変えた所は、ON の分の違い（歩行 15 分・航空機 20 分）だけ
            val rings = SettingsCodec.encode(s).filterKeys { "predictRing" in it && it != SettingsCodec.KEY_RING_ORDER && !it.endsWith("predictRings") }
            assertTrue("${f.name} $rings", rings.all { (k, v) -> v == "true" && (k.endsWith("Ring6On") || k.endsWith("Ring7On")) })
            // 書き直して読んでも同じ
            val values = SettingsLibrary.valuesOf(s)
            assertEquals(f.name, s, SettingsLibrary.settingsOf(values, TravelMode.CAR))
        }
    }

    @Test
    fun testSettingsBeforeD11AreUnchanged() {
        // テストで使う前の初期値（D10）は、今の初期値を変えても動かない
        assertEquals(listOf(30, 60, 120), on(TestSettings.CAR_BEFORE_D11))
        assertEquals(listOf(5, 10, 15), on(TestSettings.WALK_BEFORE_D11))
        assertEquals(listOf(5, 10, 20), on(TestSettings.AIR_BEFORE_D11))
    }
}
