package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.withOldRingOrder
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 移動のプリセットの決まり（20261121-D03）: どのプリセットも変えられる・変えた所だけを保存する・比べる初期値・初期値に戻す・コピーする・
 * 前の保存の読み替え・初期値が変わったときの付いていき方
 */
class PresetsTest {

    private val car = PresetValues.CAR
    private val walk = PresetValues.WALK

    @Test
    fun onlyChangedValuesAreSaved() {
        // 初期値のままなら、保存の形・移動のプリセット・カスタムの元だけ
        assertEquals(
            mapOf("settingsFormat" to "2", "travelMode" to "CAR", "predictRingOrder" to "2", "custom1.base" to "CAR", "custom2.base" to "CAR", "custom3.base" to "CAR"),
            SettingsCodec.encode(NavSettings()),
        )
        // 自動車の到着半径・地図の表 1 行・共通の値（色）を変える → その 3 つだけ
        val s = NavSettings(uiTheme = ColorTheme.GREEN)
            .editPreset { it.copy(reachRadiusM = 50.0, mapItems = it.mapItems + (MapItem.RAILWAY to MapRange.UPTO_10KM)) }
        val enc = SettingsCodec.encode(s) - setOf("settingsFormat", "travelMode", "predictRingOrder", "custom1.base", "custom2.base", "custom3.base")
        assertEquals(mapOf("uiTheme" to "GREEN", "car.reachRadiusM" to "50.0", "car.mapItems" to "RAILWAY:UPTO_10KM"), enc)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        assertEquals(2, s.changedCount(TravelMode.CAR))
        // 初期値と同じ値に戻すと、変えた所から外れる（保存しない）
        val back = s.editPreset { it.copy(reachRadiusM = car.reachRadiusM) }
        assertEquals(1, back.changedCount(TravelMode.CAR))
        assertNull(SettingsCodec.encode(back)["car.reachRadiusM"])
    }

    @Test
    fun comparedDefaults() {
        // 自動車は自動車の初期値、歩行は歩行の初期値と比べる
        val s = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(reachRadiusM = 30.0) }
        // 歩行の 30 m は歩行の初期値（15 m）と違う → 変えた所（自動車の初期値 30 m とは同じでも）
        assertEquals(1, s.changedCount(TravelMode.WALK))
        assertEquals("30.0", SettingsCodec.encode(s)["walk.reachRadiusM"])
        assertEquals(0, s.changedCount(TravelMode.CAR))
        // カスタムは元の初期値と比べる: 元が歩行なら、歩行の値は変えた所ではない
        val c = NavSettings().resetCustom(TravelMode.CUSTOM2, TravelMode.WALK)
        assertEquals(TravelMode.WALK, c.baseOf(TravelMode.CUSTOM2))
        assertEquals(walk, c.presetOf(TravelMode.CUSTOM2))
        assertEquals(0, c.changedCount(TravelMode.CUSTOM2))
        assertEquals("WALK", SettingsCodec.encode(c)["custom2.base"])
        assertTrue(SettingsCodec.encode(c).keys.none { it.startsWith("custom2.") && it != "custom2.base" })
        // 設定画面の初期値: プリセットの値は今のプリセットの元の初期値、共通の値はアプリの初期値
        val d = c.selectTravelMode(TravelMode.CUSTOM2).copy(uiTheme = ColorTheme.AMBER).defaultsForDisplay()
        assertEquals(15.0, d.activePreset.reachRadiusM, 0.0)
        assertEquals(NavSettings().uiTheme, d.uiTheme)
        // 共通の値はアプリの初期値と比べる（プリセットの変えた所には数えない）
        assertEquals(0, NavSettings(uiTheme = ColorTheme.AMBER).changedCount(TravelMode.CAR))
    }

    @Test
    fun countsAreByItemAndTableRow() {
        val s = NavSettings().editPreset {
            it.copy(
                holdEnterKmh = 2, holdExitKmh = 8, trackDistanceM = 12,
                mapItems = it.mapItems + (MapItem.RAILWAY to MapRange.UPTO_10KM) + (MapItem.PREF_ROAD to MapRange.UPTO_10KM),
                landmarks = it.landmarks + (LandmarkItem.PEAK_LOW to MapRange.OFF),
            )
        }
        // 止める・戻す 2、距離 1、地図の表 2 行、ランドマークの表 1 行
        assertEquals(6, s.changedCount(TravelMode.CAR))
        assertEquals(
            setOf("holdEnterKmh", "holdExitKmh", "trackDistanceM", "mapItems.RAILWAY", "mapItems.PREF_ROAD", "landmarks.PEAK_LOW"),
            s.carPreset.changesFrom(car).toSet(),
        )
    }

    @Test
    fun resetPresetAndResetCustom() {
        val s = NavSettings(uiTheme = ColorTheme.GREEN)
            .editPreset { it.copy(reachRadiusM = 50.0, passHoldSec = 9, gsAverageSec = 3) }
            .selectTravelMode(TravelMode.WALK).editPreset { it.copy(reachRadiusM = 20.0) }
            .selectTravelMode(TravelMode.CAR)
        assertEquals(3, s.changedCount(TravelMode.CAR))
        // 自動車の「初期値に戻す」: 自動車だけ。共通の値・歩行は変わらない。選んでいれば今の値も戻る
        val r = s.resetPreset(TravelMode.CAR)
        assertEquals(car, r.carPreset)
        assertEquals(car, r.activePreset)
        assertEquals(ColorTheme.GREEN, r.uiTheme)
        assertEquals(20.0, r.walkPreset.reachRadiusM, 0.0)
        assertEquals(0, r.changedCount(TravelMode.CAR))
        // カスタムの「初期値に戻す…」: 自動車の初期値・歩行の初期値（元も替わる）
        val c = s.selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(passHoldSec = 20) }
        val cw = c.resetCustom(TravelMode.CUSTOM1, TravelMode.WALK)
        assertEquals(walk, cw.activePreset)
        assertEquals(TravelMode.WALK, cw.baseOf(TravelMode.CUSTOM1))
        assertFalse(cw.customCopied[0])
        val cc = cw.resetCustom(TravelMode.CUSTOM1, TravelMode.CAR)
        assertEquals(car, cc.activePreset)
        assertEquals(TravelMode.CAR, cc.baseOf(TravelMode.CUSTOM1))
        // 変えた所がなくても使える（元を替えるだけ）
        assertEquals(walk, NavSettings().resetCustom(TravelMode.CUSTOM3, TravelMode.WALK).presetOf(TravelMode.CUSTOM3))
        // 「設定を初期値に戻す」は全部
        assertEquals(NavSettings(), cw.resetAll())
    }

    @Test
    fun copyToCustom() {
        val s = NavSettings()
            .selectTravelMode(TravelMode.WALK).editPreset { it.copy(reachRadiusM = 20.0, trackDistanceM = 10) }
            .selectTravelMode(TravelMode.CUSTOM2)
        // 「今の歩行」を入れる: 変えた所も含めて。元は歩行、コピーした印
        val c = s.copyToCustom(TravelMode.CUSTOM2, TravelMode.WALK)
        assertEquals(s.walkPreset, c.activePreset)
        assertEquals(TravelMode.WALK, c.baseOf(TravelMode.CUSTOM2))
        assertTrue(c.customCopied[1])
        // 比べるのは歩行の初期値なので、変えた所の数は今の歩行と同じ
        assertEquals(2, c.changedCount(TravelMode.CUSTOM2))
        assertEquals(c, SettingsCodec.decode(SettingsCodec.encode(c)))
        assertEquals("true", SettingsCodec.encode(c)["custom2.copied"])
        // 「今の自動車」（初期値のまま）を入れる
        val cc = c.copyToCustom(TravelMode.CUSTOM2, TravelMode.CAR)
        assertEquals(car, cc.activePreset)
        assertEquals(0, cc.changedCount(TravelMode.CUSTOM2))
        // 選んでいないカスタムに入れても、今の値は変わらない
        val other = s.copyToCustom(TravelMode.CUSTOM3, TravelMode.WALK)
        assertEquals(s.activePreset, other.activePreset)
        assertEquals(s.walkPreset, other.presetOf(TravelMode.CUSTOM3))
    }

    /** 初期値を差し替えて、変えていない項目が新しい初期値になり、変えた項目は残ることを確かめる */
    @Test
    fun unchangedValuesFollowNewDefaults() {
        val old = SettingsDefaults.CURRENT
        val s = NavSettings(noFixTimeoutSec = 30)
            .editPreset { it.copy(reachRadiusM = 50.0) }
            .selectTravelMode(TravelMode.WALK).editPreset { it.copy(sidePassMinKmh = 3) }
            .selectTravelMode(TravelMode.CAR)
        val saved = SettingsCodec.encode(s, old)
        // 新しい初期値: 自動車の止める / 戻す速度 5 / 8、真横通過の距離 120 m、歩行の到着半径 10 m、共通の位置精度の上限 10 m
        val newCar = car.copy(holdEnterKmh = 5, holdExitKmh = 8, sidePassMaxM = 120.0)
        val newWalk = walk.copy(reachRadiusM = 10.0)
        val new = SettingsDefaults(old.common.copy(maxGpsAccM = 10f), newCar, newWalk)
        val r = SettingsCodec.decode(saved, new)
        // 変えていない項目は新しい初期値
        assertEquals(5 to 8, r.carPreset.holdEnterKmh to r.carPreset.holdExitKmh)
        assertEquals(120.0, r.carPreset.sidePassMaxM, 0.0)
        assertEquals(10.0, r.walkPreset.reachRadiusM, 0.0)
        assertEquals(10f, r.maxGpsAccM)
        // 変えた項目は残る
        assertEquals(50.0, r.carPreset.reachRadiusM, 0.0)
        assertEquals(3, r.walkPreset.sidePassMinKmh)
        assertEquals(30, r.noFixTimeoutSec)
        // カスタム（元：自動車の初期値）も新しい自動車の初期値に付いていく
        assertEquals(newCar, r.presetOf(TravelMode.CUSTOM1))
        // 今の値は自動車（新しい初期値 + 変えた所）
        assertEquals(newCar.copy(reachRadiusM = 50.0), r.activePreset)
        // 変えた所の数は新しい初期値と比べて同じ
        assertEquals(1, r.changedCount(TravelMode.CAR, new))
        assertEquals(1, r.changedCount(TravelMode.WALK, new))
    }

    /** 前の形（20261121-D02 まで）の保存の読み替え: 前と同じに見える */
    @Test
    fun legacySaveIsConvertedWithoutChangingBehavior() {
        val legacy = mapOf(
            // 前の版の全体の値: 縮尺・地図の表・ランドマークの表・標高プロファイル（20261216-D09 でなくした。読み飛ばす）
            "rangeStepsKm" to "0.1,0.2,0.5,1.0,2.0", "initialRangeKm" to "1.0", "autoRange" to "false", "autoMinRangeKm" to "0.2", "autoMaxRangeKm" to "1.0",
            "autoRangeZoomInDelaySec" to "8", "autoHoldAfterWpSec" to "20", "autoZoomInR1Ratio" to "1.5",
            "mapItems" to "RAILWAY:UPTO_10KM", "landmarkItems" to "PEAK_LOW:OFF", "profileSize" to "SMALL",
            // 共通の値（初期値と同じものと違うもの）
            "uiTheme" to "WHITE", "mapTheme" to "AMBER", "maxGpsAccM" to "15.0",
            // カスタム1（全部の値を保存していた。初期値と違うのは到着半径だけ）
            "travelMode" to "CUSTOM1", "custom1.reachRadiusM" to "50.0", "custom1.sidePass" to "true", "custom1.holdEnterKmh" to "4", "custom1.holdExitKmh" to "6",
            // 前の版の全体の今の値（読まない）
            "reachRadiusM" to "50.0",
        )
        val s = SettingsCodec.decode(legacy)
        // 全体の値は全部のプリセットに入る（20261212-D08 の航空機は前の版になかったので初期値のまま）
        assertEquals(PresetValues.AIR.withOldRingOrder(TravelMode.AIR), s.airPreset)
        for (m in TravelMode.entries - TravelMode.AIR) {
            val p = s.presetOf(m)
            assertEquals(m.name, listOf(0.1, 0.2, 0.5, 1.0, 2.0), p.rangeStepsKm)
            assertEquals(1.0, p.initialRangeKm, 0.0)
            assertFalse(p.autoRange)
            assertEquals(0.2, p.autoMinRangeKm, 0.0)
            assertEquals(1.0, p.autoMaxRangeKm, 0.0)
            assertEquals(8, p.autoRangeZoomInDelaySec)
            assertEquals(20, p.autoHoldAfterWpSec)
            assertEquals(1.5, p.autoZoomInDistRatio, 0.0)
            assertEquals(MapRange.UPTO_10KM, p.mapItems[MapItem.RAILWAY])
            assertEquals(MapRange.OFF, p.landmarks[LandmarkItem.PEAK_LOW])
        }
        // 自動車・歩行の到達の判定などは初期値のまま（前は変えられなかった）
        assertEquals(30.0, s.carPreset.reachRadiusM, 0.0)
        assertEquals(walk.reachRadiusM, s.walkPreset.reachRadiusM, 0.0)
        // カスタム1 は元：自動車の初期値。保存の値で違う所（到着半径）が変えた所
        assertEquals(TravelMode.CAR, s.baseOf(TravelMode.CUSTOM1))
        assertEquals(50.0, s.activePreset.reachRadiusM, 0.0)
        assertEquals(TravelMode.CUSTOM1, s.travelMode)
        // 変えた所の数: 全体の値（縮尺 8・表 2 行。標高プロファイルは 20261216-D09 になくしたので数えない）＋ カスタム1 は到着半径も。
        // 20261217-D01 から、前の版の保存の予測の距離環は前の並び（30〜480 分）を並べ直して読むので、新しい初期値と違う枠の 14（分 10・ON 4）も入る
        assertEquals(10 + 14, s.changedCount(TravelMode.CAR))
        assertEquals(11 + 14, s.changedCount(TravelMode.CUSTOM1))
        // 書き直すと新しい形になり、読み直して同じ。共通の値は初期値と違う所だけ
        val enc = SettingsCodec.encode(s)
        assertEquals("2", enc["settingsFormat"])
        assertEquals("AMBER", enc["mapTheme"])
        assertNull(enc["uiTheme"])
        assertNull(enc["maxGpsAccM"])
        assertNull(enc["rangeStepsKm"])
        assertNull(enc["reachRadiusM"])
        assertEquals("50.0", enc["custom1.reachRadiusM"])
        assertNull(enc["custom1.sidePass"])
        assertEquals("RAILWAY:UPTO_10KM", enc["walk.mapItems"])
        assertEquals(s, SettingsCodec.decode(enc))
        // 保存のときに消す名前（前の形の全体の値・初期値に戻した値）は設定の名前。INPUT などは設定の名前ではない
        assertTrue(SettingsCodec.isSettingsKey("rangeStepsKm"))
        assertTrue(SettingsCodec.isSettingsKey("car.reachRadiusM"))
        assertTrue(SettingsCodec.isSettingsKey("uiTheme"))
        assertFalse(SettingsCodec.isSettingsKey("input"))
        assertFalse(SettingsCodec.isSettingsKey("settingsScrollY"))
        assertFalse(SettingsCodec.isSettingsKey("settingsClosedSections"))
        assertFalse(SettingsCodec.isSettingsKey("lastLat"))
        assertFalse(SettingsCodec.isSettingsKey(LanguageMode.PREF_KEY))
    }

    /** 新しい形では、移動のプリセットが自動車でも前の版の設定と見なさない（前の形の決まり「移動手段の項目がない → カスタム1」に当たらない） */
    @Test
    fun newFormatIsNotMistakenForAnOldVersion() {
        val s = NavSettings(uiTheme = ColorTheme.GREEN)
        val r = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(TravelMode.CAR, r.travelMode)
        assertEquals(s, r)
    }

    /** 位置から求める向きの距離（20261121-D03）: 3〜20 m、1 m 刻み。初期値は自動車 8 m・歩行 4 m（20261122-D01 から。前は 8 m） */
    @Test
    fun trackDistanceSetting() {
        assertEquals(3..20, NavSettings.TRACK_DISTANCE_M_RANGE)
        assertEquals(8, car.trackDistanceM)
        assertEquals(4, walk.trackDistanceM)
        assertEquals(8, NavSettings().activePreset.trackDistanceM)
        assertEquals(4, NavSettings().selectTravelMode(TravelMode.WALK).activePreset.trackDistanceM)
        val s = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(trackDistanceM = 12) }
        assertEquals(12, s.activePreset.trackDistanceM)
        assertEquals("12", SettingsCodec.encode(s)["walk.trackDistanceM"])
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        // 範囲の外は、そのプリセットの初期値（歩行は 4 m）
        assertEquals(4, SettingsCodec.decode(SettingsCodec.encode(s) + ("walk.trackDistanceM" to "25")).activePreset.trackDistanceM)
        assertEquals(4, SettingsCodec.decode(SettingsCodec.encode(s) + ("walk.trackDistanceM" to "2")).activePreset.trackDistanceM)
    }

    /** 選んでいるプリセットの値（縮尺・表など）を変えると、そのプリセットに残る（editPreset） */
    @Test
    fun currentValuesAreStoredInTheActivePreset() {
        val s = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(rangeStepsKm = listOf(0.1, 0.5), trackDistanceM = 13) }
        assertEquals(listOf(0.1, 0.5), s.walkPreset.rangeStepsKm)
        assertEquals(13, s.walkPreset.trackDistanceM)
        assertEquals(car, s.carPreset)
        // 自動車に切り替えると自動車の縮尺、歩行に戻すと歩行の縮尺
        assertEquals(car.rangeStepsKm, s.selectTravelMode(TravelMode.CAR).activePreset.rangeStepsKm)
        assertEquals(listOf(0.1, 0.5), s.selectTravelMode(TravelMode.CAR).selectTravelMode(TravelMode.WALK).activePreset.rangeStepsKm)
    }

    /** 20261121-D04: 共通の値の変えた所の数（アプリの初期値と比べる。プリセットの値は入れない） */
    @Test
    fun commonChangedCount() {
        assertEquals(0, NavSettings().commonChangedCount())
        val s = NavSettings(uiTheme = ColorTheme.GREEN, noFixTimeoutSec = 30, keepScreenOn = false)
            .editPreset { it.copy(reachRadiusM = 50.0) }
        assertEquals(3, s.commonChangedCount())
        assertEquals(setOf("uiTheme", "noFixTimeoutSec", "keepScreenOn"), SettingsCodec.commonChanges(s).toSet())
        assertEquals(1, s.changedCount(TravelMode.CAR))
        // 初期値に戻すと数から外れる
        assertEquals(2, s.copy(keepScreenOn = true).commonChangedCount())
        // プリセットの「初期値に戻す」は共通の値を変えない
        assertEquals(3, s.resetPreset(TravelMode.CAR).commonChangedCount())
        // 共通の値を初期値に戻すと 0
        assertEquals(0, s.resetCommon().commonChangedCount())
        // 初期値を差し替えると、その初期値と比べる
        val d = SettingsDefaults(NavSettings(uiTheme = ColorTheme.GREEN), PresetValues.CAR, PresetValues.WALK)
        assertEquals(2, s.commonChangedCount(d = d))
        // 表示言語（NavSettings の外）も、端末に合わせる以外なら 1 つ
        assertEquals(4, s.commonChangedCount(LanguageMode.ENGLISH))
        assertEquals(1, NavSettings().commonChangedCount(LanguageMode.JAPANESE))
        assertEquals(0, NavSettings().commonChangedCount(LanguageMode.SYSTEM))
    }

    /** 20261121-D04: 確かめの枠を出す決まり（設定画面はこのとおりに出す）。20261214-D03 から「変えた所 N」の長押し */
    @Test
    fun confirmations() {
        val s = NavSettings()
        // 2 行目の「変えた所 N」の長押し: 変えた所がなければ何もしない（確かめなし）、あれば確かめ。カスタムは元を選ぶ確かめ
        assertEquals(null, s.presetResetConfirm())
        assertEquals(ConfirmKind.RESET_PRESET, s.editPreset { it.copy(reachRadiusM = 50.0) }.presetResetConfirm())
        assertEquals(null, s.selectTravelMode(TravelMode.WALK).presetResetConfirm())
        assertEquals(ConfirmKind.RESET_PRESET, s.selectTravelMode(TravelMode.AIR).editPreset { it.copy(reachRadiusM = 50.0) }.presetResetConfirm())
        assertEquals(null, s.selectTravelMode(TravelMode.CUSTOM2).presetResetConfirm())
        assertEquals(ConfirmKind.RESET_CUSTOM, s.selectTravelMode(TravelMode.CUSTOM2).editPreset { it.copy(passHoldSec = 9) }.presetResetConfirm())
        // 3 行目（共通）の長押し: 共通の値か表示言語を変えていれば確かめ、なければ何もしない
        assertEquals(null, s.commonResetConfirm())
        assertEquals(null, s.editPreset { it.copy(reachRadiusM = 50.0) }.commonResetConfirm())
        assertEquals(ConfirmKind.RESET_COMMON, s.copy(uiTheme = ColorTheme.AMBER).commonResetConfirm())
        assertEquals(ConfirmKind.RESET_COMMON, s.commonResetConfirm(LanguageMode.ENGLISH))
        // コピー: そのカスタムに変えた所があれば上書きの確かめ、なければそのまま
        assertEquals(null, s.copyConfirm(TravelMode.CUSTOM1))
        val c = s.selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(passHoldSec = 9) }
        assertEquals(ConfirmKind.COPY_OVERWRITE, c.copyConfirm(TravelMode.CUSTOM1))
    }

    /**
     * 20261214-D03: 共通の値を初期値に戻す（3 行目の長押し）。プリセットの値（カスタムとその元も）と選んでいるプリセットは変えない。
     * 前の「設定を初期値に戻す」（resetAll）が戻していたものは、プリセットごとの戻し方と合わせて全部戻せる（選んでいるプリセットは一覧で選ぶ）
     */
    @Test
    fun resetCommonKeepsPresets() {
        val s = NavSettings(uiTheme = ColorTheme.AMBER, noFixTimeoutSec = 30, keepScreenOn = false, displayMode = DisplayMode.NORTH_UP)
            .selectTravelMode(TravelMode.WALK).editPreset { it.copy(reachRadiusM = 50.0) }
            .copyToCustom(TravelMode.CUSTOM2, TravelMode.WALK)
            .selectTravelMode(TravelMode.CUSTOM2).editPreset { it.copy(passHoldSec = 9) }
        assertEquals(4, s.commonChangedCount())
        val r = s.resetCommon()
        assertEquals(0, r.commonChangedCount())
        assertEquals(emptyList<String>(), SettingsCodec.commonChanges(r))
        assertEquals(TravelMode.CUSTOM2, r.travelMode)
        assertEquals(s.walkPreset, r.walkPreset)
        assertEquals(s.customPresets, r.customPresets)
        assertEquals(s.customBase, r.customBase)
        assertEquals(s.customCopied, r.customCopied)
        for (m in TravelMode.entries) assertEquals(m.name, s.changedCount(m), r.changedCount(m))
        // プリセットを 1 つずつ戻し、共通を戻し、自動車を選ぶと、前の「設定を初期値に戻す」と同じ
        var all = s.resetCommon()
        for (m in TravelMode.FIXED) all = all.resetPreset(m)
        for (m in TravelMode.entries.filter { it.customIndex != null }) all = all.resetCustom(m, TravelMode.CAR)
        assertEquals(s.resetAll(), all.selectTravelMode(TravelMode.CAR))
        // 初期値を差し替えると、その初期値に戻す
        val d = SettingsDefaults(NavSettings(uiTheme = ColorTheme.GREEN), PresetValues.CAR, PresetValues.WALK)
        assertEquals(ColorTheme.GREEN, s.resetCommon(d).uiTheme)
        assertEquals(0, s.resetCommon(d).commonChangedCount(d = d))
    }

    /**
     * 20261121-D06: 歩行の方位の出し方の初期値を GPS ＋ 位置 → 位置だけ に変えた。
     * 20261121-D05 の保存で歩行の方位の出し方を変えていない端末（walk.headingMethod がない）は新しい初期値に付いていき、
     * 変えた端末はそのまま。自動車は変わらない
     */
    @Test
    fun walkHeadingDefaultFollowsTheNewDefault() {
        // 20261121-D05 の保存（形 2）。歩行は到着半径だけ変えてある。カスタム1 は元が歩行で何も変えていない
        val unchanged = mapOf("settingsFormat" to "2", "travelMode" to "WALK", "walk.reachRadiusM" to "20",
            "custom1.base" to "WALK", "custom2.base" to "CAR", "custom3.base" to "CAR")
        // 前の版の保存なので、歩行の予測の距離環は前の並び（5・10・15 分が ON）を並べ直して読み、15 分の枠が変えた所に 1 つ入る（20261217-D01）
        val a = SettingsCodec.decode(unchanged)
        assertEquals(HeadingMethod.TRACK_ONLY, a.walkPreset.headingMethod)
        assertEquals(HeadingMethod.TRACK_ONLY, a.activePreset.headingMethod)
        assertEquals(HeadingMethod.TRACK_ONLY, a.presetOf(TravelMode.CUSTOM1).headingMethod)
        assertEquals(HeadingMethod.GPS, a.carPreset.headingMethod)
        assertEquals(20.0, a.walkPreset.reachRadiusM, 0.0)
        assertEquals(2, a.changedCount(TravelMode.WALK))
        // 歩行の方位の出し方を GPS に変えていた端末は GPS のまま（変えた所として残る）
        val gps = SettingsCodec.decode(unchanged + ("walk.headingMethod" to "GPS"))
        assertEquals(HeadingMethod.GPS, gps.walkPreset.headingMethod)
        assertEquals(HeadingMethod.GPS, gps.activePreset.headingMethod)
        assertEquals(3, gps.changedCount(TravelMode.WALK))
        assertEquals("GPS", SettingsCodec.encode(gps)["walk.headingMethod"])
        // 前に位置だけを選んでいた端末は、新しい初期値と同じになるので変えた所から外れ、次の保存で書かれない
        val trk = SettingsCodec.decode(unchanged + ("walk.headingMethod" to "TRACK_ONLY"))
        assertEquals(HeadingMethod.TRACK_ONLY, trk.walkPreset.headingMethod)
        assertEquals(2, trk.changedCount(TravelMode.WALK))
        assertEquals(null, SettingsCodec.encode(trk)["walk.headingMethod"])
        // 前の初期値（GPS ＋ 位置）に戻したい端末は、選べば変えた所として保存される
        val back = a.editPreset { it.copy(headingMethod = HeadingMethod.GPS_TRACK) }
        assertEquals("GPS_TRACK", SettingsCodec.encode(back)["walk.headingMethod"])
        assertEquals(HeadingMethod.GPS_TRACK, SettingsCodec.decode(SettingsCodec.encode(back)).walkPreset.headingMethod)
    }

    /**
     * 20261122-D01: 歩行の向きを求める距離の初期値を 8 m → 4 m に変えた。
     * 20261121-D06 の保存で歩行の距離を変えていない端末（walk.trackDistanceM がない）は 4 m に付いていき、変えた端末はそのまま。自動車は 8 m のまま
     */
    @Test
    fun walkTrackDistanceFollowsTheNewDefault() {
        // 20261121-D06 の保存（形 2）。歩行は到着半径だけ変えてある。カスタム1 は元が歩行、カスタム2 は元が自動車で何も変えていない
        val d06 = mapOf("settingsFormat" to "2", "travelMode" to "WALK", "walk.reachRadiusM" to "20",
            "custom1.base" to "WALK", "custom2.base" to "CAR", "custom3.base" to "CAR")
        // 前の版の保存なので、歩行の予測の距離環は前の並び（5・10・15 分が ON）を並べ直して読み、15 分の枠が変えた所に 1 つ入る（20261217-D01）
        val a = SettingsCodec.decode(d06)
        assertEquals(4, a.walkPreset.trackDistanceM)
        assertEquals(4, a.activePreset.trackDistanceM)
        assertEquals(4, a.presetOf(TravelMode.CUSTOM1).trackDistanceM)
        assertEquals(8, a.presetOf(TravelMode.CUSTOM2).trackDistanceM)
        assertEquals(8, a.carPreset.trackDistanceM)
        assertEquals(HeadingMethod.TRACK_ONLY, a.walkPreset.headingMethod)
        assertEquals(2, a.changedCount(TravelMode.WALK))
        // 歩行の距離を 10 m に変えていた端末は 10 m のまま（変えた所として残る）
        val ten = SettingsCodec.decode(d06 + ("walk.trackDistanceM" to "10"))
        assertEquals(10, ten.walkPreset.trackDistanceM)
        assertEquals(3, ten.changedCount(TravelMode.WALK))
        assertEquals("10", SettingsCodec.encode(ten)["walk.trackDistanceM"])
        // 前に 4 m を選んでいた端末は、新しい初期値と同じになるので変えた所から外れ、次の保存で書かれない
        val four = SettingsCodec.decode(d06 + ("walk.trackDistanceM" to "4"))
        assertEquals(4, four.walkPreset.trackDistanceM)
        assertEquals(2, four.changedCount(TravelMode.WALK))
        assertEquals(null, SettingsCodec.encode(four)["walk.trackDistanceM"])
        // 前の初期値（8 m）に戻したい端末は、選べば変えた所として保存される
        val eight = a.editPreset { it.copy(trackDistanceM = 8) }
        assertEquals("8", SettingsCodec.encode(eight)["walk.trackDistanceM"])
        assertEquals(8, SettingsCodec.decode(SettingsCodec.encode(eight)).walkPreset.trackDistanceM)
        // 自動車で 4 m にすると、自動車では変えた所（自動車の初期値は 8 m）
        val car4 = NavSettings().editPreset { it.copy(trackDistanceM = 4) }
        assertEquals("4", SettingsCodec.encode(car4)["car.trackDistanceM"])
    }
}
