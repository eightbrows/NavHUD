package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.OwnshipPosition
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.TrackColor
import io.github.eightbrows.navhud.core.settings.editPreset

/** テスト用の設定。 */
object TestSettings {
    /**
     * 20261010-D02 までの初期値のうち、縮尺と RATE に関わるもの（使う段 100m〜20km、起動時 1km、AUTO の広域の限度 1km の段、
     * ARC の自機の位置 高め、HUD に描く WP の数 15。RATE 60 秒は 20261104-D03 で設定がなくなった）。表示モードはそのころの初期値の ARC（20261025-D01 で初期値が North Up になったので書いた）。
     * D03 で初期値を変えたあとも、AUTO 縮尺の計算の決まりを、前と同じ値で確かめるために使う。
     */
    val BEFORE_D03 = NavSettings(
        displayMode = DisplayMode.ARC,
        ownshipPosition = OwnshipPosition.HIGH,
        hudWpCount = 15,
    ).editPreset { it.copy(
        rangeStepsKm = listOf(0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0),
        initialRangeKm = 1.0,
        autoMaxRangeKm = 1.0,
    ) }

    /** 20261024-D09 までの背景地図の項目の初期値（高速道路・国道は「〜100k」、ほかは OFF） */
    val MAP_ITEMS_BEFORE_1025_D01: Map<MapItem, MapRange> = MapItem.entries.associateWith {
        if (it in setOf(MapItem.MOTORWAY, MapItem.NATIONAL_ROAD)) MapRange.UPTO_100KM else MapRange.OFF
    }

    /** 20261024-D09 までのランドマークの初期値（空港の敷地「〜10k」、空港の略号「〜25k」、ほかは「〜100k」） */
    val LANDMARKS_BEFORE_1025_D01: Map<LandmarkItem, MapRange> = LandmarkItem.entries.associateWith {
        when (it) {
            LandmarkItem.AIRPORT_AREA -> MapRange.UPTO_10KM
            LandmarkItem.AIRPORT_CODE -> MapRange.UPTO_25KM
            else -> MapRange.UPTO_100KM
        }
    }

    /**
     * 20261024-D09 までの初期値（20261025-D01 で実機の設定を初期値にした。変わった項目だけ前の値に戻す）。
     * 初期値を「ふつうの設定」として使っていた動きのテストを、前と同じ値で確かめるために使う。
     */
    val BEFORE_1025_D01 = NavSettings(
        displayMode = DisplayMode.ARC,
        ownshipPosition = OwnshipPosition.HIGHER,
        landmarkBrightness = 4,
        mapLineWidth = 4,
        mapLineBrightness = 4,
        trackBrightnessPct = 75,
    ).editPreset { it.copy(
        rangeStepsKm = listOf(0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0),
        mapItems = MAP_ITEMS_BEFORE_1025_D01,
        landmarks = LANDMARKS_BEFORE_1025_D01,
    ) }
    /** 20261216-D10 までの自動車の高度の表示（全体 OFF・部品は ON・目盛り 自動・最小の幅 50 m・手動の幅 100 m。D11・20261217-D01 に初期値を変えた） */
    val ALT_TAPE_CAR_BEFORE_D11 = AltTapeConfig(minSpanM = 50, spanM = 100)

    /** 20261216-D10 までの背景地図の項目の初期値（国道「〜25k」・県道 OFF） */
    val MAP_ITEMS_BEFORE_D11: Map<MapItem, MapRange> = NavSettings.DEFAULT_MAP_ITEMS + mapOf(
        MapItem.NATIONAL_ROAD to MapRange.UPTO_25KM,
        MapItem.PREF_ROAD to MapRange.OFF,
    )

    /** 20261216-D10 までの自動車の予測の距離環の枠（30・60・120 分が ON） */
    val CAR_RINGS_BEFORE_D11: List<PredictRing> =
        listOf(30, 60, 120, 240, 480, 5, 10, 15, 90, 180).mapIndexed { i, m -> PredictRing(i < 3, m) }

    /**
     * 20261216-D10 までの自動車・歩行・航空機の初期値（D11 に実機の設定を初期値にした。変わった項目だけ前の値に戻す）。
     * 初期値を「ふつうの値」として使っていた動きのテストを、前と同じ値で確かめるために使う
     */
    val CAR_BEFORE_D11: PresetValues = PresetValues.CAR.copy(
        predictRings = false,
        predictRingSlots = CAR_RINGS_BEFORE_D11,
        predictKeepRing = true,
        predictTextPct = 100,
        wpRing = WpRingMode.OFF,
        altTape = ALT_TAPE_CAR_BEFORE_D11,
        mapItems = MAP_ITEMS_BEFORE_D11,
        // 速いときに広域の上限を広域側にする（20261217-D01 に足した）は、前はなかったので OFF
        autoWiden = false,
    )
    // 歩行・航空機は 20261217-D01 にも初期値を変えたので、D10 の値を全部書く
    val WALK_BEFORE_D11: PresetValues = PresetValues.WALK.copy(
        predictRings = false,
        mapItems = MAP_ITEMS_BEFORE_D11,
        predictRingSlots = PredictRings.OLD_ORDER_WALK,
        predictTextPct = 100,
        wpRing = WpRingMode.OFF,
        altTape = AltTapeConfig.WALK.copy(autoSec = 60, spanM = 50),
        initialRangeKm = 0.5,
        autoMaxRangeKm = 0.5,
        autoWiden = false,
    )
    val AIR_BEFORE_D11: PresetValues = PresetValues.AIR.copy(
        predictRings = false,
        predictRingSlots = PredictRings.OLD_ORDER_AIR,
        predictTextPct = 100,
        wpRing = WpRingMode.OFF,
        altTape = AltTapeConfig.AIR.copy(spanM = 1000),
        autoMaxRangeKm = 200.0,
        autoRangeZoomInDelaySec = 10,
        autoHoldAfterWpSec = 20,
        mapItems = NavSettings.DEFAULT_MAP_ITEMS + (MapItem.PREF_ROAD to MapRange.OFF),
        autoWiden = false,
    )

    /** 20261216-D10 までの初期値の設定（共通の値: 線の太さ 2・通った跡は地図の色で太さ 100%） */
    val BEFORE_D11 = NavSettings(
        mapLineWidth = 2,
        trailColor = TrackColor.MAP,
        trailWidthPct = 100,
        carPreset = CAR_BEFORE_D11,
        walkPreset = WALK_BEFORE_D11,
        airPreset = AIR_BEFORE_D11,
        customPresets = List(3) { CAR_BEFORE_D11 },
    )
}
