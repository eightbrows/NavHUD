package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.MapLayer
import io.github.eightbrows.navhud.core.nav.AltFill
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.WpRingMode

enum class DisplayMode { ARC, NORTH_UP }

/** 基本色（UI の色・地図の色それぞれに選ぶ）。マゼンタ・警告色・グレーは固定 */
enum class ColorTheme { WHITE, GREEN, AMBER }

/**
 * ARC の自機の位置（WP ボタン列の上端からの距離）。高め・さらに高めは後方の WP・矢印に余裕を持たせる。
 * 保存値は名前（STANDARD / HIGH / HIGHER）。前からの2つの名前は変えない
 */
/**
 * ARC の自機の位置（§6.2）。下から5段。画面では 後4 / 後3 / 後2 / 後1 / 中央 と出す（「後」の数字が大きいほど下）。
 * STANDARD・HIGH・HIGHER は前からの段（保存値の名前は変えない）。CENTER は North Up の自機と同じ高さ、
 * NEAR_CENTER は HIGHER と CENTER のちょうど中間。
 */
enum class OwnshipPosition { STANDARD, HIGH, HIGHER, NEAR_CENTER, CENTER }

/**
 * 軌跡の線の色（20261216-D04 から、読み込んだ軌跡と通った跡の 2 つの設定で同じ一覧から選ぶ）。並びは設定画面の並び。
 * 実際の色は ui/HudColors で決める（読み込んだ軌跡には明るさ trackBrightnessPct を掛ける）。保存値は名前（前の版の名前はそのまま読める:
 * 読み込んだ軌跡の WHITE・GREEN・AMBER・CYAN・YELLOW・BLUE、20261216-D03 の通った跡の CURRENT（= MAP）・WHITE・YELLOW・LAVENDER・ORANGE）。
 * MAP は地図の色の薄い色（通った跡の今までの色）。シアンは予測の距離環と同じ系統の色（「これから・予測」の色として使う）
 */
enum class TrackColor { MAP, WHITE, YELLOW, CYAN, GREEN, AMBER, ORANGE, BLUE, LAVENDER }

/**
 * 地上高（AGL）が負（その場所の最高標高より低い）のときの出し方（20261025-D08）。保存値は名前。
 * ZERO = 「0 m」と出す（初期値）、SHOW = 負の値のまま警告の色で出す
 */
enum class AglNegative { ZERO, SHOW }

/**
 * 移動のプリセット（§5.4・§6.9。20261121-D01 で「到達判定のプリセット」から改名し、歩行を足した）。
 * 自動車（Tuning.CAR_*）と歩行（Tuning.WALK_*）は値が決まっていて変えられない。カスタム1〜3 は枠ごとに値を持つ。
 * 保存は名前（並びを変えても前の保存は読める）。画面のボタンもこの並び
 */
enum class TravelMode {
    CAR, WALK,
    /** 航空機（20261212-D08。歩行のあと・カスタムの前。初期値は PresetValues.AIR） */
    AIR,
    CUSTOM1, CUSTOM2, CUSTOM3;

    companion object {
        /** 初期値を決めたプリセット（自動車・歩行・航空機）。カスタムの元にもなる */
        val FIXED: List<TravelMode> = listOf(CAR, WALK, AIR)

        /** カスタム 1〜3 */
        val CUSTOMS: List<TravelMode> = listOf(CUSTOM1, CUSTOM2, CUSTOM3)
    }
}

/**
 * 方位の出し方（20261121-D01。移動のプリセットの値）。GPS = GPS の方位だけ（遅いときは保持。前からの出し方）、
 * GPS_TRACK = GPS の方位が使えないとき（保持の間と、方位精度が上限を超えて前の値のままの間）は、位置から求める向き（TRK）、
 * TRACK_ONLY = GPS の方位は使わず、いつも位置から求める向き（TRK。20261121-D04）。向きがまだないとき（起動直後・欠けのあと、
 * 決めた距離を歩くまで）は GPS_TRACK と同じ扱い（GPS の値・保持の値）。保存は名前
 */
enum class HeadingMethod { GPS, GPS_TRACK, TRACK_ONLY }

/**
 * 移動のプリセットの値の組（§5.4。到達の判定・方位・数値の平均・縮尺・地図とランドマークの表）（20261213-D05 に ReachProfile から名前を替えた。保存の名前は前のまま）。
 * 20261121-D01 で、方位の出し方・方位精度の上限・GS の平均・ETA の平均速度を足した。
 * 20261121-D03 で、位置から求める向きの距離・縮尺（使う縮尺・起動時の縮尺・起動時に自動縮尺・自動縮尺の限度 2 つ・細かい調整 3 つ）・
 * 地図の項目の表・ランドマークの表・標高プロファイルを足した（歩行の初期値は自動車と同じ）。
 * 20261216-D09 で標高プロファイルをなくした（前の保存・設定ファイルの profileSize は読み飛ばす。SettingsCodec）
 */
data class PresetValues(
    val reachRadiusM: Double,
    val sidePass: Boolean,
    val sidePassMaxM: Double,
    val sidePassDepartM: Double,
    val passDetection: Boolean,
    val passMaxApproachM: Double,
    val passDepartM: Double,
    val passHoldSec: Int,
    /** 真横通過: 判定を始める速さ [km/h]（20261119-D01。前は方位を戻す速度を使っていた） */
    val sidePassMinKmh: Int = Tuning.CAR_SIDE_PASS_MIN_SPEED_KMH,
    /**
     * 方位を止める / 戻す速度 [km/h]（20261119-D03 からプリセットの値。前は全体の値）。
     * 戻す速度は止める速度より 2 km/h 以上大きい（NavSettings.holdSpeedsKmh）
     */
    val holdEnterKmh: Int = Tuning.HOLD_ENTER_SPEED_DEFAULT_KMH,
    val holdExitKmh: Int = Tuning.HOLD_EXIT_SPEED_DEFAULT_KMH,
    /** 方位の出し方（20261121-D01） */
    val headingMethod: HeadingMethod = HeadingMethod.GPS,
    /** 方位精度の上限 [°]（20261121-D01 からプリセットの値。前は全体の値） */
    val maxBearingAccDeg: Float = Tuning.CAR_MAX_BEARING_ACC_DEG,
    /** GS の平均 [秒]（20261121-D01。1 = 今の点の速さ） */
    val gsAverageSec: Int = Tuning.CAR_GS_AVERAGE_SEC,
    /** ETA の平均速度を測る時間 [秒]（20261121-D01 からプリセットの値。前は 10 秒で固定） */
    val etaAverageSec: Int = Tuning.CAR_ETA_AVERAGE_SEC,
    /** 進み具合の係数（20261209-D02。0.3〜1.0）: WP の ETA と予測の距離環に掛ける（Tuning.CAR_ETA_FACTOR） */
    val etaFactor: Double = Tuning.CAR_ETA_FACTOR,
    /** 位置から求める向きの距離 [m]（20261121-D03。3〜20 m） */
    val trackDistanceM: Int = Tuning.TRACK_HEADING_DISTANCE_M.toInt(),
    // 予測の線（試験の表示。20261208-D01）は 20261216-D10 になくした（前の保存・設定ファイルの値は読み飛ばす。SettingsCodec）
    /**
     * 予測の距離環（20261209-D01）: 全体の ON / OFF と、10 本の枠（ON / OFF・何分後か。20261209-D03 に 5 本から 10 本にした）。見た目だけ（PredictRings）。
     * 初期値（PresetValues.CAR など）は全体が ON、10 本は 1・2・3・5・10・15・20・30・40・60 分で 5・10 分だけ ON（20261217-D01 から。PredictRings.DEFAULT）。
     * 画面に 1 本残す環（predictKeepRing。初期値 ON）は 20261209-D03（次の WP の環は 20261211-D02 から wpRing）
     */
    val predictRings: Boolean = false,
    val predictRingSlots: List<PredictRing> = PredictRings.CAR,
    val predictKeepRing: Boolean = true,
    /**
     * 予測の距離環の形（20261210-D01）: 時間の環（TIME。初期値）か、距離環に分（ON_RANGE。時間の環は描かず、距離環に「何分か」を書く）。
     * 1 本残す環はどちらの形でも描く
     */
    val predictRingStyle: PredictRingStyle = PredictRingStyle.TIME,
    /** 予測の距離環の文字の大きさ [%]（20261210-D01。80〜150 の 10 刻み。距離環の数字の大きさに掛ける。距離環に分・時間の環・1 本残す環の文字） */
    val predictTextPct: Int = Tuning.PREDICT_TEXT_DEFAULT_PCT,
    /**
     * WP の環（20261211-D02。初期値 OFF。WpRingMode）: OFF / 自機中心 / WP 中心 / 中点中心。前の「次の WP の環」と「WP 中心の環」（20261210-D02）を
     * まとめた。見た目だけ。予測の距離環の全体の ON / OFF・形・速さによらず、この値だけで描くかを決める（次の WP があって、NO FIX でないとき）
     */
    val wpRing: WpRingMode = WpRingMode.OFF,
    /** 高度の表示（20261210-D03。AltTapeConfig。全体の初期値は OFF。歩行は目盛りの幅・秒数・振れ幅が自動車と違う） */
    val altTape: AltTapeConfig = AltTapeConfig.CAR,
    /** 軌跡の点の間隔 [m]（20261122-D03。読み込んだ軌跡はこの間隔に間引き、LIVE の軌跡はその半分ずつ足す） */
    val trackStepM: Int = Tuning.TRACK_DECIMATE_M.toInt(),
    /** 軌跡のなめらかさ σ [m]（20261122-D04。0 = なし。画面に描く線だけ） */
    val trackSmoothM: Int = 0,
    /** 縮尺（20261121-D03 からプリセットの値。意味は NavSettings の同じ名前の値） */
    val rangeStepsKm: List<Double> = Tuning.RANGE_DEFAULT_STEPS_KM,
    val initialRangeKm: Double = Tuning.INITIAL_RANGE_KM,
    val autoRange: Boolean = true,
    val autoMinRangeKm: Double = Tuning.AUTO_MIN_RANGE_KM,
    val autoMaxRangeKm: Double = Tuning.AUTO_MAX_RANGE_KM,
    val autoRangeZoomInDelaySec: Int = Tuning.AUTO_RANGE_ZOOM_IN_DELAY_SEC,
    val autoHoldAfterWpSec: Int = Tuning.AUTO_HOLD_AFTER_WP_SEC,
    val autoZoomInDistRatio: Double = Tuning.AUTO_ZOOM_IN_DIST_RATIO,
    /**
     * 巡航時の広域拡張（速いときに自動縮尺の広域の上限を広域側にする。20261217-D01。core/nav の AutoWiden）: ON / OFF（20261219-D01 から。
     * 前は速さ 0 が OFF）・広域を広げる速さ [km/h]・広げる段数・
     * 広げるまでの時間 [秒]・戻すまでの時間 [秒]（段数と戻すまでの時間は 20261218-D01 から。前は 1 段・広げるまでと同じ時間）。
     * 広域側にするのは、広げるまでの時間ごとに 1 段ずつ、広げる段数まで（20261218-D02 から。前は一度に）。
     * 戻すのは、速さの 8 割（Tuning.AUTO_WIDEN_BACK_RATIO）を下回る状態が、戻すまでの時間続いたとき（一度に元の上限まで）
     */
    val autoWiden: Boolean = true,
    val autoWidenKmh: Int = Tuning.CAR_AUTO_WIDEN_KMH,
    val autoWidenSteps: Int = Tuning.AUTO_WIDEN_STEPS,
    val autoWidenSec: Int = Tuning.AUTO_WIDEN_SEC,
    val autoWidenBackSec: Int = Tuning.AUTO_WIDEN_BACK_SEC,
    /** 地図の項目の表・ランドマークの表（20261121-D03 からプリセットの値） */
    val mapItems: Map<MapItem, MapRange> = NavSettings.DEFAULT_MAP_ITEMS,
    val landmarks: Map<LandmarkItem, MapRange> = NavSettings.DEFAULT_LANDMARKS,
) {
    companion object {
        /** 自動車の推奨値 */
        val CAR = PresetValues(
            reachRadiusM = Tuning.CAR_ARRIVAL_RADIUS_M,
            sidePass = Tuning.CAR_SIDE_PASS,
            sidePassMaxM = Tuning.CAR_SIDE_PASS_MAX_M,
            sidePassDepartM = Tuning.CAR_SIDE_PASS_DEPART_M,
            passDetection = Tuning.CAR_PASS_DETECTION,
            passMaxApproachM = Tuning.CAR_PASS_MAX_APPROACH_M,
            passDepartM = Tuning.CAR_PASS_DEPART_M,
            passHoldSec = Tuning.CAR_PASS_HOLD_SEC,
            sidePassMinKmh = Tuning.CAR_SIDE_PASS_MIN_SPEED_KMH,
            holdEnterKmh = Tuning.HOLD_ENTER_SPEED_DEFAULT_KMH,
            holdExitKmh = Tuning.HOLD_EXIT_SPEED_DEFAULT_KMH,
            headingMethod = HeadingMethod.GPS,
            maxBearingAccDeg = Tuning.CAR_MAX_BEARING_ACC_DEG,
            gsAverageSec = Tuning.CAR_GS_AVERAGE_SEC,
            etaAverageSec = Tuning.CAR_ETA_AVERAGE_SEC,
            // 20261216-D11: 実機の設定にした。予測の距離環 ON・WP の環 中点中心・高度の表示 ON（AltTapeConfig.CAR）。
            // 地図の項目（国道 R1 10 km・県道 R1 5 km まで）は DEFAULT_MAP_ITEMS。
            // 20261217-D01: 予測の距離環の 10 本は 3 つのプリセットで同じ（PredictRings.DEFAULT）、文字 120%（Tuning.PREDICT_TEXT_DEFAULT_PCT）、
            // 画面に 1 本残す環は ON に戻した（D11 は OFF）
            predictRings = true,
            predictRingSlots = PredictRings.CAR,
            wpRing = WpRingMode.MID,
            altTape = AltTapeConfig.CAR,
        )

        /** 歩行の初期値（20261121-D01。調べ 20261119-D03-WALK の案。20261121-D03 で足した値は自動車と同じ） */
        val WALK = PresetValues(
            reachRadiusM = Tuning.WALK_ARRIVAL_RADIUS_M,
            sidePass = Tuning.WALK_SIDE_PASS,
            sidePassMaxM = Tuning.WALK_SIDE_PASS_MAX_M,
            sidePassDepartM = Tuning.WALK_SIDE_PASS_DEPART_M,
            passDetection = Tuning.WALK_PASS_DETECTION,
            passMaxApproachM = Tuning.WALK_PASS_MAX_APPROACH_M,
            passDepartM = Tuning.WALK_PASS_DEPART_M,
            passHoldSec = Tuning.WALK_PASS_HOLD_SEC,
            sidePassMinKmh = Tuning.WALK_SIDE_PASS_MIN_SPEED_KMH,
            holdEnterKmh = Tuning.WALK_HOLD_ENTER_KMH,
            holdExitKmh = Tuning.WALK_HOLD_EXIT_KMH,
            // 20261121-D06 から位置だけ（調べ 20261121-D05-HDGWALK の 4.1。前は GPS ＋ 位置）
            headingMethod = HeadingMethod.TRACK_ONLY,
            // 20261122-D01 から 4 m（調べ 20261122-HDGCORNER。前は 8 m）
            trackDistanceM = Tuning.WALK_TRACK_DISTANCE_M,
            // 20261122-D03: 軌跡は 3 m 間隔（平均した方位線は 20261208-D01 で外した）
            trackStepM = Tuning.WALK_TRACK_STEP_M,
            // 20261122-D04: 軌跡のなめらかさ 3 m（調べ 20261122-WALK3）
            trackSmoothM = Tuning.WALK_TRACK_SMOOTH_M,
            // 予測の距離環の 10 本は 20261217-D01 から自動車と同じ（前は 5・10・15 分が ON）
            predictRingSlots = PredictRings.WALK,
            maxBearingAccDeg = Tuning.WALK_MAX_BEARING_ACC_DEG,
            gsAverageSec = Tuning.WALK_GS_AVERAGE_SEC,
            etaAverageSec = Tuning.WALK_ETA_AVERAGE_SEC,
            // 20261209-D02: 進み具合の係数 0.8
            etaFactor = Tuning.WALK_ETA_FACTOR,
            // 20261210-D03: 高度の表示（全体はオフ）。目盛りの最小の幅 20 m・自動の秒数 30 秒・手動の幅 20 m（20261217-D01 から。前は 60 秒・50 m）・振れ幅 0.5 m/s
            altTape = AltTapeConfig.WALK,
            // 20261216-D11: 実機の設定にした。予測の距離環 ON。地図の項目は自動車と同じ DEFAULT_MAP_ITEMS
            predictRings = true,
            // 20261217-D01: WP の環 中点中心、起動時の縮尺・自動縮尺の広域の上限 R1 100 m（前は OFF・R1 250 m）
            wpRing = WpRingMode.MID,
            initialRangeKm = Tuning.WALK_INITIAL_RANGE_KM,
            autoMaxRangeKm = Tuning.WALK_AUTO_MAX_RANGE_KM,
            // 20261217-D01: 速いとき（15 km/h 以上が 20 秒）に自動縮尺の広域の上限を広域側にする
            autoWidenKmh = Tuning.WALK_AUTO_WIDEN_KMH,
        )

        /**
         * 航空機の初期値（20261212-D08）。空を飛ぶ・地上を走る（タキシング）前提: 縮尺は広域まで（自動縮尺の広域の上限 R1 2.5 km。20261217-D01 から。前は R1 100 km）、
         * 到着半径・真横通過・通過判定は大きく、方位は GPS（止める / 戻す速度は地上を動く速さ）、進み具合の係数 1.0、
         * 高度の表示 ON（20261210-D03 のおすすめの値）、空港の敷地は R1 25 km まで。値は Tuning.AIR_*
         */
        val AIR = PresetValues(
            reachRadiusM = Tuning.AIR_ARRIVAL_RADIUS_M,
            sidePass = true,
            sidePassMaxM = Tuning.AIR_SIDE_PASS_MAX_M,
            sidePassDepartM = Tuning.AIR_SIDE_PASS_DEPART_M,
            passDetection = true,
            passMaxApproachM = Tuning.AIR_PASS_MAX_APPROACH_M,
            passDepartM = Tuning.AIR_PASS_DEPART_M,
            passHoldSec = Tuning.AIR_PASS_HOLD_SEC,
            sidePassMinKmh = Tuning.AIR_SIDE_PASS_MIN_SPEED_KMH,
            holdEnterKmh = Tuning.AIR_HOLD_ENTER_KMH,
            holdExitKmh = Tuning.AIR_HOLD_EXIT_KMH,
            headingMethod = HeadingMethod.GPS,
            maxBearingAccDeg = Tuning.CAR_MAX_BEARING_ACC_DEG,
            gsAverageSec = Tuning.CAR_GS_AVERAGE_SEC,
            etaAverageSec = Tuning.AIR_ETA_AVERAGE_SEC,
            etaFactor = Tuning.AIR_ETA_FACTOR,
            trackDistanceM = Tuning.TRACK_HEADING_DISTANCE_MAX_M,
            // 20261216-D11: 実機の設定にした。予測の距離環 ON。20261217-D01: 10 本は自動車と同じ（前は 5・10・20 分が ON）・WP の環 中点中心
            predictRings = true,
            predictRingSlots = PredictRings.AIR,
            wpRing = WpRingMode.MID,
            altTape = AltTapeConfig.AIR,
            trackStepM = Tuning.AIR_TRACK_STEP_M,
            initialRangeKm = Tuning.AIR_INITIAL_RANGE_KM,
            autoMinRangeKm = Tuning.AIR_AUTO_MIN_RANGE_KM,
            autoMaxRangeKm = Tuning.AIR_AUTO_MAX_RANGE_KM,
            autoRangeZoomInDelaySec = Tuning.AIR_AUTO_RANGE_ZOOM_IN_DELAY_SEC,
            autoHoldAfterWpSec = Tuning.AIR_AUTO_HOLD_AFTER_WP_SEC,
            // 20261217-D01: 速いとき（150 km/h 以上が 20 秒）に自動縮尺の広域の上限を広域側にする
            autoWidenKmh = Tuning.AIR_AUTO_WIDEN_KMH,
            mapItems = NavSettings.AIR_MAP_ITEMS,
            landmarks = NavSettings.AIR_LANDMARKS,
        )
    }
}

/** 仕様の設定値（既定値つき）。SettingsStore が SharedPreferences に保存する（§6.9）。 */
data class NavSettings(
    /** GPS 方位を使う最大の水平精度 [m]（§5.2）。3 / 5 / 10 / 15 / 20 / 30 / 50 / 100 から選ぶ */
    val maxGpsAccM: Float = 15f,
    /**
     * 移動のプリセット（§5.4・§6.9）。計算と画面が使うプリセットの値は、このプリセットの値（activePreset。carPreset などのどれか 1 つで、写しは持たない）。
     * 切り替えは selectTravelMode、値を変えるのは editPreset
     */
    val travelMode: TravelMode = TravelMode.CAR,
    /** カスタム1〜3 の枠ごとの値（3つ）。最初は自動車の値 */
    val customPresets: List<PresetValues> = List(3) { PresetValues.CAR },
    /**
     * 自動車・歩行の値（20261121-D03 から変えられる）。保存は初期値（PresetValues.CAR / WALK）と違う所だけ
     */
    val carPreset: PresetValues = PresetValues.CAR,
    val walkPreset: PresetValues = PresetValues.WALK,
    /** 航空機の値（20261212-D08。保存は初期値 PresetValues.AIR と違う所だけ。前の版の保存・設定ファイルにないときは初期値） */
    val airPreset: PresetValues = PresetValues.AIR,
    /** カスタム1〜3 の元（自動車・歩行・航空機のどれか。20261121-D03）。変えたかどうかは元の初期値と比べる（コピーしたときも） */
    val customBase: List<TravelMode> = List(3) { TravelMode.CAR },
    /**
     * カスタム1〜3 を「今の自動車 / 今の歩行」からコピーしたか（20261121-D03）。保存の形を変えないために残す。
     * 20261215-D01 から画面では使わない（前は「（元：今の歩行）」の出し分け。今はコピーしても元のプリセットの名前だけ）
     */
    val customCopied: List<Boolean> = List(3) { false },
    /** NO FIX とみなす秒数（§5.5）。3 / 5 / 10 / 15 / 20 / 30 / 60 / 120 から選ぶ */
    val noFixTimeoutSec: Int = 10,
    /**
     * LIVE で画面を離れた後の位置取得の秒数（20261216-D03。core/sensor の BackgroundGps）。0（なし）/ 300 / 600 / 1800 /
     * BACKGROUND_GPS_UNLIMITED（無制限。20261216-D04）。20261216-D05 から初期値は 5 分（前は 2 分）。
     * 初期値は 2 分（メールの確認などで少し裏に回しても、戻ってすぐ位置が使える）
     */
    val backgroundGpsSec: Int = BACKGROUND_GPS_DEFAULT_SEC,
    /** 標高オフセット [m]。標高 = 楕円体高 − これ（§6.8） */
    val altOffsetM: Double = 36.0,
    /** 地上高の負の値の出し方（20261025-D08）。初期値は 0 にする */
    val aglNegative: AglNegative = AglNegative.ZERO,
    /** 表示モード（§6.1）。初期値は ARC（20261025-D03 で ARC に戻した。D01・D02 は実機の設定の North Up） */
    val displayMode: DisplayMode = DisplayMode.ARC,
    /** 横並びの WP ボタン列に一度に見せる数（ボタンの幅はこれで決まる。超える分は左右にスクロール） */
    val wpButtonsMax: Int = 5,
    /** HUD に描く WP の数（次の WP から先） */
    val hudWpCount: Int = 10,
    /** UI の色（上部バー・数値・操作列・WP ボタン列・再生の操作列） */
    val uiTheme: ColorTheme = ColorTheme.WHITE,
    /** 地図の色（地図の Canvas に描くもの） */
    val mapTheme: ColorTheme = ColorTheme.GREEN,
    /** ARC の自機の位置（5段）。既定は下から4段目（NEAR_CENTER。保存がない・読めない値も同じ。20261025-D01 で実機の設定に合わせた。前は HIGHER） */
    val ownshipPosition: OwnshipPosition = OwnshipPosition.NEAR_CENTER,
    /** PAN（ドラッグで地図を動かす）のあと、操作がないまま現在地へ戻るまで [秒] */
    val panReturnSec: Int = 30,
    /** 画面常時点灯（§6.8） */
    val keepScreenOn: Boolean = true,
    /** 背景地図（§8）の線を描く。OFF なら、mapItems によらず線を全部描かない（ランドマーク landmarks は別。20261021-D04） */
    val baseMap: Boolean = true,
    /**
     * ランドマークの明るさの段（1〜6。20261022-D01）。段 4 が掛ける数 1 の見え方。空港の記号・敷地・略号・山頂の三角の全部に効く
     * （掛ける数は線の明るさと同じ Tuning.BASEMAP_BRIGHTNESS_FACTORS。明るくする方は白に近づける。HudColors.landmark）
     */
    val landmarkBrightness: Int = DEFAULT_LANDMARK_BRIGHTNESS,
    /** 背景地図の線の太さの段（1〜6。Tuning.BASEMAP_WIDTH_FACTORS を全部の線の太さに掛ける） */
    val mapLineWidth: Int = DEFAULT_MAP_LINE_WIDTH,
    /** 背景地図の線の明るさの段（1〜6。Tuning.BASEMAP_BRIGHTNESS_FACTORS を全部の線の色に掛ける。ランドマークの記号には掛けない） */
    val mapLineBrightness: Int = DEFAULT_MAP_LINE_BRIGHTNESS,
    /** 地図に重ねるボタン（上部バー・操作列・WP ボタン列・再生の操作列）の不透明度 [%]。20〜100、10 刻み */
    val buttonOpacityPct: Int = Tuning.BUTTON_OPACITY_DEFAULT_PCT,
    /** 数値（4行）の不透明度 [%]。20〜100、10 刻み。警告の表示は常に 100% */
    val numbersOpacityPct: Int = Tuning.NUMBERS_OPACITY_DEFAULT_PCT,
    /** 高度のテープの塗り（地表面・海面）の濃さ [%]（20261212-D07。選べる値はボタンの不透明度と同じ。100% は不透明。core の AltFill） */
    val altFillPct: Int = AltFill.DEFAULT_PCT,
    /** 高度のテープの目盛りの数字の大きさ [%]（20261212-D10。Tuning.ALT_TAPE_LABEL_SP を 100% とする。中央の枠には掛けない） */
    val altLabelPct: Int = Tuning.ALT_LABEL_DEFAULT_PCT,
    /** 高度のテープの印（「80 AGL ▶」など）の文字の大きさ [%]（20261212-D10。Tuning.ALT_TAPE_MARK_SP を 100% とする） */
    val altMarkPct: Int = Tuning.ALT_MARK_DEFAULT_PCT,
    /** 読み込んだ軌跡（REPLAY のトラック全体の線）の色。既定は黄 */
    val trackColor: TrackColor = TrackColor.YELLOW,
    /** 読み込んだ軌跡の明るさ [%]。25 / 50 / 75 / 100（100 がいちばん明るい）。どの色にも掛ける */
    val trackBrightnessPct: Int = Tuning.TRACK_BRIGHTNESS_DEFAULT_PCT,
    /**
     * 読み込んだ軌跡の全体の線の太さ [%]（20261216-D04。D03 は 3 本に効く「軌跡の線の太さ」だった。その保存は 2 つの両方に読む）。
     * 今の太さを元に掛ける。70 / 100 / 150 / 200（細い・ふつう・太い・とても太い）
     */
    val trackWidthPct: Int = TRACK_WIDTH_DEFAULT_PCT,
    /**
     * 通った跡の色（20261216-D03）: LIVE の軌跡と、REPLAY の再生済みの部分の線。初期値はオレンジ（20261216-D11 に実機の設定にした。
     * 前は地図の色（薄い））。読み込んだ軌跡の全体の線は trackColor のまま
     */
    val trailColor: TrackColor = TrackColor.ORANGE,
    /**
     * 通った跡の線の太さ [%]（20261216-D04）: REPLAY の再生済みの部分と LIVE の軌跡。選べる値は trackWidthPct と同じ。
     * 初期値は 150（太い。20261216-D11 に実機の設定にした。前は 100）
     */
    val trailWidthPct: Int = TRAIL_WIDTH_DEFAULT_PCT,
    /** シークバーのコマ送りに入る長押しの時間 [ms] と、コマ送りの秒数（指を 8dp 動かすごと）（20261219-D01。core/replay の SeekSteps） */
    val seekStepPressMs: Int = Tuning.SEEK_STEP_LONG_PRESS_MS,
    val seekStepSec: Int = Tuning.SEEK_STEP_SEC,
    /** 距離環の数字の大きさ [%]。Tuning.RING_LABEL_SP（10sp）を 100% として 100 / 125 / 150 / 175 / 200 */
    val ringLabelScalePct: Int = Tuning.RING_LABEL_SCALE_DEFAULT_PCT,
    /**
     * 距離環の明るさ [%]（20261104-D01 から %。20 / 40 / 60 / 80 / 100。20261103-D01・D02 は段）。距離環の線の色の RGB に p / 100 を掛ける。
     * 距離環の数字・方位の目盛りと文字には掛けない。初期値 80%（D02 の段 5、D01 の段 3 と同じ明るさ。D13 までの距離環の 0.8 倍）
     */
    val ringBrightnessPct: Int = Tuning.RING_BRIGHTNESS_DEFAULT_PCT,
) {
    /** その項目をどの縮尺まで描くか */
    fun mapRangeOf(item: MapItem): MapRange = activePreset.mapItems[item] ?: MapRange.OFF

    /** その項目の描く縮尺を変えた設定 */
    fun withMapRange(item: MapItem, range: MapRange): NavSettings = editPreset { it.copy(mapItems = it.mapItems + (item to range)) }

    /** そのランドマークの項目をどの縮尺まで描くか */
    fun landmarkRangeOf(item: LandmarkItem): MapRange = activePreset.landmarks[item] ?: MapRange.OFF

    /** そのランドマークの項目の描く縮尺を変えた設定 */
    fun withLandmarkRange(item: LandmarkItem, range: MapRange): NavSettings = editPreset { it.copy(landmarks = it.landmarks + (item to range)) }

    /**
     * OFF でない項目が使うファイルのレイヤ（使うときに開くレイヤ。BaseMap.preload）。点のレイヤは読み込みのときに全部読むので入れない。
     * 空港の敷地・滑走路・滑走路の延長線（線のレイヤ）は、ランドマークのその項目が OFF でなければ入れる（背景地図のスイッチによらない。20261022-D01・20261024-D04・D05）
     */
    fun mapLayersInUse(): Set<MapLayer> =
        MapItem.entries.filter { mapRangeOf(it) != MapRange.OFF }.flatMap { it.layers }.toSet() +
            listOf(LandmarkItem.AIRPORT_AREA, LandmarkItem.RUNWAY, LandmarkItem.RUNWAY_EXT).filter { landmarkRangeOf(it) != MapRange.OFF }.map { it.layer }

    companion object {
        /**
         * 背景地図の項目の初期値（自動車・歩行。20261025-D01 で実機の設定に合わせた）: 海岸線・県境・高速道路・新幹線・河川と湖沼・航路は「〜100k」、
         * 国道は「〜10k」、市町村界・県道は「〜5k」、その他の自動車専用道路・在来線は OFF。
         * 20261216-D11 に実機の設定にした（国道は「〜25k」から「〜10k」、県道は OFF から「〜5k」）。
         * 前（20261021-D01〜20261024-D09）は高速道路・国道が「〜100k」、ほかは OFF
         */
        val DEFAULT_MAP_ITEMS: Map<MapItem, MapRange> = MapItem.entries.associateWith {
            when (it) {
                MapItem.COASTLINE, MapItem.PREF_BOUNDARY, MapItem.MOTORWAY, MapItem.SHINKANSEN, MapItem.WATER, MapItem.FERRY -> MapRange.UPTO_100KM
                MapItem.NATIONAL_ROAD -> MapRange.UPTO_10KM
                MapItem.MUNI_BOUNDARY, MapItem.PREF_ROAD -> MapRange.UPTO_5KM
                MapItem.OTHER_MOTORWAY, MapItem.RAILWAY -> MapRange.OFF
            }
        }
        /**
         * ランドマークの初期値（20261025-D01 で実機の設定に合わせた）: 空港の敷地は「〜5k」、ほかは「〜100k」。
         * 前（20261022-D01〜20261024-D09）は空港の敷地が「〜10k」、空港の略号が「〜25k」
         */
        val DEFAULT_LANDMARKS: Map<LandmarkItem, MapRange> = LandmarkItem.entries.associateWith {
            if (it == LandmarkItem.AIRPORT_AREA) MapRange.UPTO_5KM else MapRange.UPTO_100KM
        }

        /**
         * 航空機の地図の線（20261212-D08）: 20261217-D01 から自動車・歩行と同じ（国道「〜10k」・県道「〜5k」。D11 までは県道 OFF）
         */
        val AIR_MAP_ITEMS: Map<MapItem, MapRange> = DEFAULT_MAP_ITEMS

        /** 航空機のランドマーク（20261212-D08）: 空港・滑走路・山頂は全部 R1 100 km まで、空港の敷地は R1 25 km まで */
        val AIR_LANDMARKS: Map<LandmarkItem, MapRange> = LandmarkItem.entries.associateWith {
            if (it == LandmarkItem.AIRPORT_AREA) MapRange.UPTO_25KM else MapRange.UPTO_100KM
        }
        /** 背景地図の線の太さ・明るさの段（1〜6。1 がいちばん細い・暗い） */
        val MAP_LINE_LEVELS = 1..Tuning.BASEMAP_WIDTH_FACTORS.size
        /** 背景地図の線の太さ・明るさ、ランドマークの明るさの、掛ける数が 1（もとの太さ・色）の段 */
        const val MAP_LINE_DEFAULT_LEVEL = 4
        /**
         * 設定の初期値（20261025-D01 で実機の設定に合わせた。前はどれも 4）: 線の太さ 4・線の明るさ 3・ランドマークの明るさ 3
         * （線の太さは 20261216-D11 に実機の設定の 4 にした。前は 2）
         */
        const val DEFAULT_MAP_LINE_WIDTH = 4
        const val DEFAULT_MAP_LINE_BRIGHTNESS = 3
        const val DEFAULT_LANDMARK_BRIGHTNESS = 3
        val WP_BUTTONS_MAX_RANGE = 3..6
        val PAN_RETURN_SEC_RANGE = 5..60
        val HUD_WP_COUNT_RANGE = 1..20
        /** 到着半径 [m] の選べる値（20261121-D01 で歩行のために 10・15・20 m を足した。20261212-D09 で航空機のために 1000 m を足した） */
        val REACH_RADIUS_CHOICES_M = listOf(10.0, 15.0, 20.0, 30.0, 50.0, 100.0, 200.0, 500.0, 1000.0)

        /** 位置から求める向きの距離 [m] の範囲（20261121-D03。1 m 刻み） */
        val TRACK_DISTANCE_M_RANGE = Tuning.TRACK_HEADING_DISTANCE_MIN_M..Tuning.TRACK_HEADING_DISTANCE_MAX_M

        /** 軌跡の点の間隔 [m]（20261122-D03。自動車 10 m・歩行 3 m） */
        val TRACK_STEP_CHOICES_M = listOf(2, 3, 5, 10, 20)

        /** 軌跡のなめらかさ σ [m]（20261122-D04。0 = なし・自動車、3 m = 歩行） */
        val TRACK_SMOOTH_CHOICES_M = Tuning.TRACK_SMOOTH_CHOICES_M

        /** GS の平均 [秒] の選べる値（20261121-D01。1 = 今の点の速さ） */
        val GS_AVERAGE_CHOICES_SEC = listOf(1, 3, 5, 10)

        /** ETA の平均速度を測る時間 [秒] の選べる値（20261121-D01） */
        val ETA_AVERAGE_CHOICES_SEC = listOf(10, 20, 30, 60, 120)

        /** 進み具合の係数の選べる値（20261209-D02。0.3〜1.0、0.05 刻み） */
        val ETA_FACTOR_CHOICES = Tuning.ETA_FACTOR_CHOICES

        /** 進み具合の係数の選べる値のうち v と同じもの（小数の誤差は見ない）。なければ null */
        fun etaFactorChoice(v: Double): Double? = ETA_FACTOR_CHOICES.firstOrNull { kotlin.math.abs(it - v) < 1e-6 }

        // 設定画面のステッパーで変えられる範囲。読み込み（SettingsCodec）でも、範囲外の値はその項目だけ初期値にする（§6.9）
        /**
         * 保持に入る / 解く速度 [km/h]: 1〜36 の整数、1 km/h 刻み。解く速度は入る速度より Tuning.HOLD_SPEED_MIN_GAP_KMH（2 km/h）以上大きい
         * （入る速度は 1〜34、解く速度は 入る速度 + 2〜36。20261119-D01 まで差は 1 km/h 以上）。保存は m/s のままで、読むときに一番近い km/h の整数に合わせる
         */
        val HOLD_SPEED_KMH_RANGE = 1..36

        /** 保持に入る速度と解く速度の差の最小 [km/h] */
        const val HOLD_SPEED_MIN_GAP_KMH = Tuning.HOLD_SPEED_MIN_GAP_KMH

        /**
         * 保持に入る / 解く速度 [km/h] を、範囲と差の決まりに合わせる（設定画面・読み込み共通）。入る速度は 1〜34 に収め、
         * 解く速度は 入る速度 + 2〜36 に収める（差が足りなければ解く速度を上げる）
         */
        fun holdSpeedsKmh(enterKmh: Int, exitKmh: Int): Pair<Int, Int> {
            val r = HOLD_SPEED_KMH_RANGE
            val enter = enterKmh.coerceIn(r.first, r.last - HOLD_SPEED_MIN_GAP_KMH)
            return enter to exitKmh.coerceIn(enter + HOLD_SPEED_MIN_GAP_KMH, r.last)
        }

        /** 真横通過: 判定を始める速さ [km/h] の範囲（1 km/h 刻み） */
        val SIDE_PASS_MIN_SPEED_KMH_RANGE = 1..36

        /** km/h の整数 → m/s */
        fun kmhToMps(kmh: Int): Float = kmh / 3.6f

        /** m/s → 一番近い km/h の整数（1〜36 の中） */
        fun holdSpeedKmh(mps: Float): Int = Math.round(mps * 3.6f).coerceIn(HOLD_SPEED_KMH_RANGE)

        /** GPS の水平精度の上限 [m] の選べる値 */
        val MAX_GPS_ACC_CHOICES_M = listOf(3f, 5f, 10f, 15f, 20f, 30f, 50f, 100f)

        /** NO FIX とみなす時間 [秒] の選べる値 */
        val NO_FIX_TIMEOUT_CHOICES_SEC = listOf(3, 5, 10, 15, 20, 30, 60, 120)

        /**
         * 画面を離れた後の位置取得の秒数の選べる値（20261216-D03。0 は「なし」。20261216-D04 から -1 の「無制限」。
         * 20261216-D05 から なし・5 分・10 分・30 分・無制限。1 分・2 分はなくし、前の保存は 5 分に読む: readBackgroundGpsSec）
         */
        val BACKGROUND_GPS_CHOICES_SEC = listOf(0, 300, 600, 1800, BACKGROUND_GPS_UNLIMITED)

        /** なくした 1 分・2 分（20261216-D05）。前の保存にあれば 5 分に読む */
        private val BACKGROUND_GPS_OLD_SEC = setOf(60, 120)

        /** 保存の秒数を読む: 選べる値ならそのまま、なくした 1 分・2 分は 5 分、ほかは初期値（def） */
        fun readBackgroundGpsSec(v: Int?, def: Int): Int = when {
            v == null -> def
            v in BACKGROUND_GPS_CHOICES_SEC -> v
            v in BACKGROUND_GPS_OLD_SEC -> 300
            else -> def
        }

        /** 裏に回ったあとも位置を取る時間の「無制限」（20261216-D04。閉じる・REPLAY に切り替える・通知の「終了」まで続ける） */
        const val BACKGROUND_GPS_UNLIMITED = -1
        const val BACKGROUND_GPS_DEFAULT_SEC = 300

        /** 軌跡の線の太さ [%] の選べる値と初期値（20261216-D03。細い・ふつう・太い・とても太い。読み込んだ軌跡と通った跡で同じ） */
        val TRACK_WIDTH_CHOICES_PCT = listOf(70, 100, 150, 200)
        const val TRACK_WIDTH_DEFAULT_PCT = 100

        /** 通った跡の線の太さの初期値（20261216-D11。読み込んだ軌跡は TRACK_WIDTH_DEFAULT_PCT のまま） */
        const val TRAIL_WIDTH_DEFAULT_PCT = 150

        /** コマ送りに入る長押しの時間 [ms] と、コマ送りの秒数の選べる値（20261219-D01） */
        val SEEK_STEP_PRESS_CHOICES_MS = listOf(400, 600, 800, 1000, 1500)
        val SEEK_STEP_CHOICES_SEC = listOf(1, 2, 5, 10, 15, 30, 60)

        /**
         * 速いときに自動縮尺の広域の上限を広域側にする速さ（広域を広げる速さ）[km/h] の選べる値（20261217-D01。5〜300 km/h。0 = OFF は
         * 20261219-D01 になくし、巡航時の広域拡張の ON / OFF にした。         * 30 km/h までは 5 刻み、100 km/h までは 10 刻み、そこから 120・150・200・250・300）
         */
        val AUTO_WIDEN_KMH_CHOICES: List<Int> = (5..30 step 5) + (40..100 step 10) + listOf(120, 150, 200, 250, 300)

        /** 広げる段数の選べる値（20261218-D01） */
        val AUTO_WIDEN_STEPS_CHOICES: List<Int> = listOf(1, 2, 3)

        /** 広げるまでの時間・戻すまでの時間 [秒] の範囲と刻み（20261217-D01。5〜60 秒、5 秒刻み） */
        val AUTO_WIDEN_SEC_RANGE = 5..60
        const val AUTO_WIDEN_SEC_STEP = 5

        /** WP を通り過ぎてから縮尺を変えるまで [秒] の選べる値 */
        val AUTO_HOLD_AFTER_WP_CHOICES_SEC = listOf(0, 5, 10, 15, 20, 30, 60)

        /** 選べる値の中で v に一番近いもの（ちょうど真ん中なら小さい方） */
        fun nearestInt(choices: List<Int>, v: Int): Int = choices.minBy { kotlin.math.abs(it.toLong() - v) }

        fun nearestFloat(choices: List<Float>, v: Float): Float = choices.minBy { kotlin.math.abs(it - v) }
        val MAX_GPS_BEARING_ACC_DEG_RANGE = 5f..90f
        val SIDE_PASS_MAX_M_RANGE = 30.0..500.0
        val SIDE_PASS_DEPART_M_RANGE = 5.0..100.0
        val PASS_MAX_APPROACH_M_RANGE = 50.0..2000.0
        val PASS_DEPART_M_RANGE = 10.0..500.0
        val PASS_HOLD_SEC_RANGE = 1..60

        val ALT_OFFSET_M_RANGE = -200.0..200.0
        val AUTO_RANGE_ZOOM_IN_DELAY_SEC_RANGE = 0..30

        /** 不透明度・読み込んだ軌跡の明るさ・距離環の明るさ [%] の選べる値（20 / 40 / 60 / 80 / 100。20261104-D01） */
        val OPACITY_CHOICES_PCT = Tuning.PCT_CHOICES
        val TRACK_BRIGHTNESS_CHOICES_PCT = Tuning.PCT_CHOICES
        val RING_BRIGHTNESS_CHOICES_PCT = Tuning.PCT_CHOICES

        /** pct に一番近い選べる値（ちょうど真ん中なら大きい方。20261104-D01）。範囲の外も一番近い端 */
        fun nearestPct(pct: Int): Int = Tuning.PCT_CHOICES.minWith(compareBy<Int>({ kotlin.math.abs(it - pct) }, { -it }))

        /** % の保存値を読む（20261104-D01）: 20〜100 の中なら一番近い選べる値、外なら null（初期値にする） */
        fun readPct(pct: Int): Int? = if (pct in Tuning.PCT_MIN..Tuning.PCT_MAX) nearestPct(pct) else null

        /**
         * 前の版の距離環の明るさの段を、同じ明るさの % にしてから一番近い選べる値に読む（20261104-D01）。
         * D01（ringBrightnessLevel。0.4〜1.6）: 1→40、2→60、3→80、4→100、5・6→100（130%・160% は一番近い 100%）。
         * D02（ringLineBrightnessLevel。0.2〜1.0）: 1→20、2→40（30% はちょうど真ん中なので大きい方）、3→40、4→60、5→80、6→100。1〜6 の外は null
         */
        fun ringBrightnessPctFromLevel(level: Int, factors: List<Float>): Int? =
            factors.getOrNull(level - 1)?.let { nearestPct(Math.round(it * 100)) }

        /** 距離環の数字の大きさ [%] の選べる値 */
        val RING_LABEL_SCALE_CHOICES_PCT = Tuning.RING_LABEL_SCALE_CHOICES_PCT
        /** 予測の距離環の文字の大きさの選べる値 [%]（20261210-D01。80〜150 の 10 刻み） */
        val PREDICT_TEXT_CHOICES_PCT = Tuning.PREDICT_TEXT_CHOICES_PCT

        /** 高度のテープの目盛り・印の文字の大きさの選べる値 [%]（20261212-D10。予測の距離環の文字の大きさと同じ並び） */
        val ALT_TEXT_CHOICES_PCT = Tuning.PREDICT_TEXT_CHOICES_PCT

        /** 距離環の数字の大きさ [%] を、一番近い選べる値にする（範囲の外は端の段。段の間はちょうど真ん中にならない） */
        fun nearestRingLabelScalePct(pct: Int): Int = RING_LABEL_SCALE_CHOICES_PCT.minBy { kotlin.math.abs(it.toLong() - pct) }


        /** 詳細へ切り替える距離の倍率の選べる値（1.0, 1.1, … 2.0）。足し算の誤差が残らないよう、刻みの数から作って丸める */
        val AUTO_ZOOM_IN_DIST_RATIO_CHOICES: List<Double> = run {
            val n = Math.round((Tuning.AUTO_ZOOM_IN_DIST_RATIO_MAX - Tuning.AUTO_ZOOM_IN_DIST_RATIO_MIN) / Tuning.AUTO_ZOOM_IN_DIST_RATIO_STEP).toInt()
            (0..n).map { i -> Math.round((Tuning.AUTO_ZOOM_IN_DIST_RATIO_MIN + i * Tuning.AUTO_ZOOM_IN_DIST_RATIO_STEP) * 1e6) / 1e6 }
        }

        /** 倍率を、一番近い選べる値にする（上限を超えていれば上限、下限より小さければ下限） */
        fun nearestZoomInDistRatio(v: Double): Double = AUTO_ZOOM_IN_DIST_RATIO_CHOICES.minBy { kotlin.math.abs(it - v) }
    }
}

/** 選んでいるプリセットの値（計算と画面が使う値。そのプリセットの値そのもので、写しではない）。 */
val NavSettings.activePreset: PresetValues
    get() = presetOf(travelMode)

/** カスタムの枠の番号（0〜2）。自動車・歩行なら null。 */
val TravelMode.customIndex: Int?
    get() = when (this) {
        TravelMode.CAR, TravelMode.WALK, TravelMode.AIR -> null
        TravelMode.CUSTOM1 -> 0
        TravelMode.CUSTOM2 -> 1
        TravelMode.CUSTOM3 -> 2
    }

/** そのプリセットの値（選んでいなくても）。 */
fun NavSettings.presetOf(m: TravelMode): PresetValues = when (m) {
    TravelMode.CAR -> carPreset
    TravelMode.WALK -> walkPreset
    TravelMode.AIR -> airPreset
    else -> customPresets.getOrNull(m.customIndex!!) ?: PresetValues.CAR
}

/** そのプリセットの値を p にする（選んでいるプリセットなら、計算と画面が使う値も p になる）。 */
fun NavSettings.withPreset(m: TravelMode, p: PresetValues): NavSettings = when (m) {
    TravelMode.CAR -> copy(carPreset = p)
    TravelMode.WALK -> copy(walkPreset = p)
    TravelMode.AIR -> copy(airPreset = p)
    else -> copy(customPresets = customPresets.toMutableList().also { it[m.customIndex!!] = p })
}

/** 移動のプリセットを切り替える（それぞれのプリセットの値は変えない）。 */
fun NavSettings.selectTravelMode(m: TravelMode): NavSettings = copy(travelMode = m)

/** 選んでいるプリセットの値を変える（20261121-D03 から自動車・歩行も変えられる）。 */
fun NavSettings.editPreset(f: (PresetValues) -> PresetValues): NavSettings = withPreset(travelMode, f(activePreset))
