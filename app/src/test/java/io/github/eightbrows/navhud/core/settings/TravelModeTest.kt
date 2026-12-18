package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.withOldRingOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 移動のプリセット: 自動車 / 歩行 / カスタム1〜3（20261121-D03 から、どれも値を変えられる）。§5.4・§6.9 */
class TravelModeTest {

    private val car = PresetValues.CAR

    @Test
    fun presetsKeepTheirValues() {
        val s0 = NavSettings()
        assertEquals(TravelMode.CAR, s0.travelMode)
        assertEquals(car, s0.activePreset)
        // 20261121-D03: 自動車も値を変えられる（自動車の値に残る）
        val ce = s0.editPreset { it.copy(reachRadiusM = 100.0) }
        assertEquals(100.0, ce.activePreset.reachRadiusM, 0.0)
        assertEquals(100.0, ce.carPreset.reachRadiusM, 0.0)
        assertEquals(car, ce.customPresets[0])
        // カスタム1 で到着半径 50m、カスタム2 で真横通過 OFF
        val s1 = s0.selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(reachRadiusM = 50.0) }
        assertEquals(50.0, s1.activePreset.reachRadiusM, 0.0)
        val s2 = s1.selectTravelMode(TravelMode.CUSTOM2).editPreset { it.copy(sidePass = false) }
        // カスタム2 は自動車の値で始まり、カスタム1 の変更は持ち込まない
        assertEquals(30.0, s2.activePreset.reachRadiusM, 0.0)
        assertEquals(false, s2.activePreset.sidePass)
        // 自動車に切り替えても、カスタムの値は消えない
        val s3 = s2.selectTravelMode(TravelMode.CAR)
        assertEquals(car, s3.activePreset)
        assertEquals(50.0, s3.selectTravelMode(TravelMode.CUSTOM1).activePreset.reachRadiusM, 0.0)
        assertEquals(false, s3.selectTravelMode(TravelMode.CUSTOM2).activePreset.sidePass)
        assertEquals(car, s3.selectTravelMode(TravelMode.CUSTOM3).activePreset)
        // 「自動車の値に戻す」: その枠だけ推奨値に
        val s4 = s3.selectTravelMode(TravelMode.CUSTOM1).editPreset { car }
        assertEquals(car, s4.activePreset)
        assertEquals(false, s4.selectTravelMode(TravelMode.CUSTOM2).activePreset.sidePass)
    }

    @Test
    fun slotsAreSavedAndLoaded() {
        val s = NavSettings()
            .selectTravelMode(TravelMode.CUSTOM3).editPreset { it.copy(passHoldSec = 9, sidePassMaxM = 200.0) }
            .selectTravelMode(TravelMode.CUSTOM2).editPreset { it.copy(reachRadiusM = 100.0) }
        val r = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, r)
        assertEquals(TravelMode.CUSTOM2, r.travelMode)
        assertEquals(100.0, r.activePreset.reachRadiusM, 0.0)
        assertEquals(9, r.selectTravelMode(TravelMode.CUSTOM3).activePreset.passHoldSec)
        assertEquals(200.0, r.selectTravelMode(TravelMode.CUSTOM3).activePreset.sidePassMaxM, 0.0)
    }

    @Test
    fun resetAllResetsEveryPreset() {
        // 20261121-D03: 「設定を初期値に戻す」は全部のプリセットと共通の値を初期値にする（前はカスタム1〜3 の値を残した）
        val edited = NavSettings(uiTheme = ColorTheme.AMBER, noFixTimeoutSec = 30)
            .editPreset { it.copy(reachRadiusM = 50.0) }
            .selectTravelMode(TravelMode.CUSTOM2)
            .editPreset { it.copy(reachRadiusM = 100.0, passHoldSec = 9) }
        val r = edited.resetAll()
        assertEquals(NavSettings(), r)
        assertEquals(TravelMode.CAR, r.travelMode)
        assertEquals(car, r.selectTravelMode(TravelMode.CUSTOM2).activePreset)
    }

    @Test
    fun migrationFromThePreviousVersion() {
        // D06・D07 の「カスタム」: 保存してあった値をカスタム1 に移し、カスタム1 を選ぶ。カスタム2・3 は自動車の値
        val old = mapOf(
            "travelMode" to "CUSTOM", "reachRadiusM" to "100.0", "sidePass" to "false", "sidePassMaxM" to "200.0",
            "sidePassDepartM" to "20.0", "passDetection" to "true", "passMaxApproachM" to "300.0", "passDepartM" to "50.0", "passHoldSec" to "5",
        )
        val m = SettingsCodec.decode(old)
        assertEquals(TravelMode.CUSTOM1, m.travelMode)
        // 移した値のほかは自動車の初期値（20261216-D11 から予測の距離環などは実機の設定。前はコンストラクタの初期値と同じだった）
        val p1 = PresetValues.CAR.copy(
            reachRadiusM = 100.0, sidePass = false, sidePassMaxM = 200.0, sidePassDepartM = 20.0, passDetection = true,
            passMaxApproachM = 300.0, passDepartM = 50.0, passHoldSec = 5,
        ).withOldRingOrder(TravelMode.CAR)
        // 前の版の保存なので、予測の距離環は前の並びの保存として読む（20261217-D01）
        val oldCar = car.withOldRingOrder(TravelMode.CAR)
        assertEquals(p1, m.activePreset)
        assertEquals(listOf(p1, oldCar, oldCar), m.customPresets)
        // D06・D07 の「自動車」はそのまま（保存してあった値に関わらず推奨値）
        val c = SettingsCodec.decode(old + ("travelMode" to "CAR"))
        assertEquals(TravelMode.CAR, c.travelMode)
        assertEquals(oldCar, c.activePreset)
        assertEquals(listOf(oldCar, oldCar, oldCar), c.customPresets)
        // D06 より前（移動手段の項目がない）: 到達半径 100m などをカスタム1 に
        val pre = SettingsCodec.decode(mapOf("reachRadiusM" to "100.0", "uiTheme" to "GREEN"))
        assertEquals(TravelMode.CUSTOM1, pre.travelMode)
        assertEquals(100.0, pre.activePreset.reachRadiusM, 0.0)
        assertEquals(100.0, pre.customPresets[0].reachRadiusM, 0.0)
        // 保存なし（新しく入れた端末）は自動車
        assertEquals(NavSettings(), SettingsCodec.decode(emptyMap()))
    }

    /** 20261119-D01: 真横通過の判定を始める速さは到達判定の値。自動車は 11 km/h で決まった値、カスタムの初期値も 11 km/h */
    @Test
    fun sidePassMinSpeedIsAReachValue() {
        assertEquals(11, PresetValues.CAR.sidePassMinKmh)
        val s0 = NavSettings()
        assertEquals(11, s0.activePreset.sidePassMinKmh)
        assertEquals(listOf(11, 11, 11), s0.customPresets.map { it.sidePassMinKmh })
        // 自動車も変えられる（20261121-D03）
        assertEquals(20, s0.editPreset { it.copy(sidePassMinKmh = 20) }.activePreset.sidePassMinKmh)
        // カスタムでは変えられ、枠に残る。自動車に戻すと 11 km/h
        val c1 = s0.selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(sidePassMinKmh = 20) }
        assertEquals(20, c1.activePreset.sidePassMinKmh)
        assertEquals(11, c1.selectTravelMode(TravelMode.CAR).activePreset.sidePassMinKmh)
        assertEquals(20, c1.selectTravelMode(TravelMode.CAR).selectTravelMode(TravelMode.CUSTOM1).activePreset.sidePassMinKmh)
        // 保存して読み直しても同じ
        val back = SettingsCodec.decode(SettingsCodec.encode(c1))
        assertEquals(c1, back)
        // 前の版の保存（この項目がない）: 自動車もカスタムも 11 km/h。範囲（1〜36）の外は 11 km/h
        val old = SettingsCodec.encode(c1).filterKeys { !it.endsWith("sidePassMinKmh") }
        val r = SettingsCodec.decode(old)
        assertEquals(11, r.activePreset.sidePassMinKmh)
        assertEquals(listOf(11, 11, 11), r.customPresets.map { it.sidePassMinKmh })
        assertEquals(11, SettingsCodec.decode(SettingsCodec.encode(c1) + ("custom1.sidePassMinKmh" to "0")).activePreset.sidePassMinKmh)
        assertEquals(36, SettingsCodec.decode(SettingsCodec.encode(c1) + ("custom1.sidePassMinKmh" to "36")).activePreset.sidePassMinKmh)
        // 方位を止める / 戻す速度を変えても、真横通過の速さは変わらない
        val h = c1.editPreset { it.copy(holdEnterKmh = 2, holdExitKmh = 30) }
        assertEquals(20, h.activePreset.sidePassMinKmh)
    }

    /** 20261119-D03: 方位を止める / 戻す速度は到達判定の値。自動車は 4 / 6 km/h で決まった値、カスタムの初期値も 4 / 6 km/h */
    @Test
    fun holdSpeedsAreReachValues() {
        fun kmh(s: NavSettings) = s.activePreset.holdEnterKmh to s.activePreset.holdExitKmh
        val s0 = NavSettings()
        assertEquals(4 to 6, kmh(s0))
        assertEquals(listOf(4 to 6, 4 to 6, 4 to 6), s0.customPresets.map { it.holdEnterKmh to it.holdExitKmh })
        // 自動車も変えられる（20261121-D03）
        assertEquals(9, s0.editPreset { it.copy(holdEnterKmh = 9, holdExitKmh = 20) }.carPreset.holdEnterKmh)
        // カスタムでは変えられ、枠に残る。プリセットを切り替えると、すぐにその値になる
        val c1 = s0.selectTravelMode(TravelMode.CUSTOM1).editPreset { it.copy(holdEnterKmh = 9, holdExitKmh = 20) }
        assertEquals(9 to 20, kmh(c1))
        assertEquals(4 to 6, kmh(c1.selectTravelMode(TravelMode.CAR)))
        assertEquals(4 to 6, kmh(c1.selectTravelMode(TravelMode.CUSTOM2)))
        assertEquals(9 to 20, kmh(c1.selectTravelMode(TravelMode.CAR).selectTravelMode(TravelMode.CUSTOM1)))
        // 選んでいるプリセットの値（activePreset）にも入る
        assertEquals(9 to 20, c1.activePreset.holdEnterKmh to c1.activePreset.holdExitKmh)
        // 「設定を初期値に戻す」: 全部初期値（20261121-D03 からカスタムも）
        val r = c1.resetAll()
        assertEquals(4 to 6, kmh(r))
        assertEquals(4 to 6, kmh(r.selectTravelMode(TravelMode.CUSTOM1)))
        // 保存して読み直しても同じ
        assertEquals(c1, SettingsCodec.decode(SettingsCodec.encode(c1)))
        // NavEngine に渡ると、その値で保持する（HeadingSelector は NavSettings の m/s の値を使う）
        assertEquals(NavSettings.kmhToMps(9), NavSettings.kmhToMps(c1.activePreset.holdEnterKmh), 1e-6f)
        assertEquals(NavSettings.kmhToMps(20), NavSettings.kmhToMps(c1.activePreset.holdExitKmh), 1e-6f)
    }

    /** 20261121-D01: 移動のプリセットは 自動車 / 歩行 / カスタム1〜3 の並び（画面のボタンの並び）。20261212-D08 から歩行のあとに航空機 */
    @Test
    fun presetOrder() {
        assertEquals(listOf(TravelMode.CAR, TravelMode.WALK, TravelMode.AIR, TravelMode.CUSTOM1, TravelMode.CUSTOM2, TravelMode.CUSTOM3), TravelMode.entries)
        assertEquals(listOf(TravelMode.CAR, TravelMode.WALK, TravelMode.AIR), TravelMode.FIXED)
        assertEquals(listOf(TravelMode.CUSTOM1, TravelMode.CUSTOM2, TravelMode.CUSTOM3), TravelMode.CUSTOMS)
    }

    /** 20261121-D01: 歩行のプリセットの初期値（20261121-D03 から変えられる。足した値は自動車と同じ） */
    @Test
    fun walkPresetDefaults() {
        val w = PresetValues.WALK
        assertEquals(15.0, w.reachRadiusM, 0.0)
        assertEquals(true, w.sidePass)
        assertEquals(2, w.sidePassMinKmh)
        assertEquals(50.0, w.sidePassMaxM, 0.0)
        assertEquals(5.0, w.sidePassDepartM, 0.0)
        assertEquals(true, w.passDetection)
        assertEquals(50.0, w.passMaxApproachM, 0.0)
        assertEquals(10.0, w.passDepartM, 0.0)
        assertEquals(3, w.passHoldSec)
        assertEquals(1 to 3, w.holdEnterKmh to w.holdExitKmh)
        // 20261121-D06 から位置だけ（前は GPS ＋ 位置）。向きを求める距離は 20261122-D01 から 4 m（前は 8 m）
        assertEquals(HeadingMethod.TRACK_ONLY, w.headingMethod)
        assertEquals(4, w.trackDistanceM)
        assertEquals(30f, w.maxBearingAccDeg)
        assertEquals(5, w.gsAverageSec)
        assertEquals(60, w.etaAverageSec)
        // 選ぶと今の値が全部歩行の値になる。変えると歩行の値に残る（20261121-D03）
        val s = NavSettings().selectTravelMode(TravelMode.WALK)
        assertEquals(w, s.activePreset)
        assertEquals(HeadingMethod.TRACK_ONLY, s.activePreset.headingMethod)
        assertEquals(30f, s.activePreset.maxBearingAccDeg)
        assertEquals(5, s.activePreset.gsAverageSec)
        assertEquals(60, s.activePreset.etaAverageSec)
        assertEquals(1 / 3.6f, NavSettings.kmhToMps(s.activePreset.holdEnterKmh), 1e-6f)
        val e = s.editPreset { it.copy(reachRadiusM = 100.0, maxBearingAccDeg = 45f) }
        assertEquals(100.0, e.walkPreset.reachRadiusM, 0.0)
        assertEquals(2, e.changedCount(TravelMode.WALK))
        // 足した値（縮尺・表）は自動車と同じ
        assertEquals(car.rangeStepsKm, w.rangeStepsKm)
        assertEquals(car.mapItems, w.mapItems)
        assertEquals(car.landmarks, w.landmarks)
        // 向きを求める距離は 20261122-D01 から歩行 4 m・自動車 8 m（前は両方 8 m）
        assertEquals(4, w.trackDistanceM)
        assertEquals(8, car.trackDistanceM)
        // 歩行の値は選べる値・範囲の中（設定画面・保存と同じ決まり）
        assertTrue(w.reachRadiusM in NavSettings.REACH_RADIUS_CHOICES_M)
        assertTrue(w.gsAverageSec in NavSettings.GS_AVERAGE_CHOICES_SEC)
        assertTrue(w.etaAverageSec in NavSettings.ETA_AVERAGE_CHOICES_SEC)
        assertTrue(w.maxBearingAccDeg in NavSettings.MAX_GPS_BEARING_ACC_DEG_RANGE)
        assertTrue(w.sidePassMaxM in NavSettings.SIDE_PASS_MAX_M_RANGE)
        assertTrue(w.sidePassDepartM in NavSettings.SIDE_PASS_DEPART_M_RANGE)
        assertTrue(w.passMaxApproachM in NavSettings.PASS_MAX_APPROACH_M_RANGE)
        assertTrue(w.passDepartM in NavSettings.PASS_DEPART_M_RANGE)
        assertEquals(NavSettings.holdSpeedsKmh(1, 3), w.holdEnterKmh to w.holdExitKmh)
        // 保存して読み直しても歩行
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        // 自動車に戻すと自動車の値（方位の出し方 GPS・精度 20°・GS 1 秒・ETA 10 秒）
        val c = s.selectTravelMode(TravelMode.CAR)
        assertEquals(car, c.activePreset)
        assertEquals(NavSettings(), c)
    }

    /** 20261121-D01: 方位の出し方・方位精度の上限・GS の平均・ETA の平均速度もプリセットの値。カスタムでは変えられる */
    @Test
    fun headingAndAveragingAreReachValues() {
        assertEquals(HeadingMethod.GPS, car.headingMethod)
        assertEquals(20f, car.maxBearingAccDeg)
        assertEquals(1, car.gsAverageSec)
        assertEquals(10, car.etaAverageSec)
        // カスタムの初期値は自動車と同じ
        assertEquals(List(3) { car }, NavSettings().customPresets)
        val c2 = NavSettings().selectTravelMode(TravelMode.CUSTOM2)
            .editPreset { it.copy(headingMethod = HeadingMethod.GPS_TRACK, maxBearingAccDeg = 45f, gsAverageSec = 3, etaAverageSec = 120) }
        assertEquals(HeadingMethod.GPS_TRACK, c2.activePreset.headingMethod)
        assertEquals(45f, c2.activePreset.maxBearingAccDeg)
        assertEquals(3, c2.activePreset.gsAverageSec)
        assertEquals(120, c2.activePreset.etaAverageSec)
        // 切り替えるとすぐその値。戻すと枠の値
        assertEquals(20f, c2.selectTravelMode(TravelMode.CAR).activePreset.maxBearingAccDeg)
        assertEquals(30f, c2.selectTravelMode(TravelMode.WALK).activePreset.maxBearingAccDeg)
        assertEquals(45f, c2.selectTravelMode(TravelMode.WALK).selectTravelMode(TravelMode.CUSTOM2).activePreset.maxBearingAccDeg)
        assertEquals(c2, SettingsCodec.decode(SettingsCodec.encode(c2)))
    }

    /** 20261121-D01: カスタムの「歩行の値にする」・「自動車の値にする」（どちらも枠の値を全部入れ替える） */
    @Test
    fun customCanTakeWalkOrCarValues() {
        val c1 = NavSettings().selectTravelMode(TravelMode.CUSTOM1).editPreset { PresetValues.WALK }
        assertEquals(PresetValues.WALK, c1.customPresets[0])
        assertEquals(PresetValues.WALK, c1.activePreset)
        assertEquals(TravelMode.CUSTOM1, c1.travelMode)
        // そのあと変えられる（歩行のプリセットそのものは変わらない）
        val c1b = c1.editPreset { it.copy(reachRadiusM = 20.0) }
        assertEquals(20.0, c1b.activePreset.reachRadiusM, 0.0)
        assertEquals(15.0, c1b.selectTravelMode(TravelMode.WALK).activePreset.reachRadiusM, 0.0)
        assertEquals(car, c1b.editPreset { PresetValues.CAR }.activePreset)
    }
}
