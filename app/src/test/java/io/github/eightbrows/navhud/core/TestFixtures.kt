package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.OwnshipPosition
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsFilter
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.SettingsSectionDef
import io.github.eightbrows.navhud.core.settings.SettingsTag
import io.github.eightbrows.navhud.core.view.AltMark
import io.github.eightbrows.navhud.core.view.AltTapeBuilder

// テストでよく使う準備の関数（20261213-D01 にまとめた）。位置は TestGeo の基準点から北・東へ何 m かで書く

/** 基準点から北へ northM・東へ eastM [m] の Fix（時刻は ms） */
fun fixAt(
    timeMs: Long, northM: Double = 0.0, eastM: Double = 0.0,
    speed: Float? = null, bearing: Float? = null, acc: Float? = null, bearingAcc: Float? = null,
) = Fix(
    timeMs = timeMs, lat = TestGeo.lat(northM), lon = TestGeo.lon(eastM),
    speedMps = speed, bearingDeg = bearing, horizAccM = acc, bearingAccDeg = bearingAcc,
)

/** 秒で書くテストの時刻 0 秒 */
const val FIX_T0 = 1_800_000_000_000L

/** FIX_T0 から sec 秒の Fix（東・北 [m] の順。速さ・方位つき。方位は 0〜360 に直す。水平精度 4 m・方位精度 5°） */
fun fixSec(sec: Double, eastM: Double, northM: Double, speed: Double, bearing: Double?, bearingAcc: Float? = 5f) = fixAt(
    FIX_T0 + Math.round(sec * 1000), northM, eastM,
    speed.toFloat(), bearing?.let { ((it % 360 + 360) % 360).toFloat() }, 4f, bearingAcc,
)

/** 基準点から北へ northM・東へ eastM [m] の WP */
fun wpAt(
    name: String, northM: Double, eastM: Double = 0.0,
    ele: Double? = null, radiusM: Double? = null, enabled: Boolean = true, reached: Boolean = false,
) = Waypoint(name, TestGeo.lat(northM), TestGeo.lon(eastM), ele, enabled = enabled, reached = reached, radiusM = radiusM)

/**
 * 基準点に自機がいる、HUD に描く状態（縮尺 2 km）。自機の位置は「標準」（24dp。座標をこの位置で確かめているため）。
 * settings を渡すと mode・position は使わない。設定は 20261216-D10 までの初期値（TestSettings.BEFORE_D11。D11 に実機の設定を初期値にし、
 * 自動車の高度の表示・予測の距離環・WP の環が ON になったので、描くものの位置を前と同じ値で確かめるため）
 */
fun stateAt(
    wps: List<Waypoint> = emptyList(), next: Int? = null, mode: DisplayMode = DisplayMode.ARC,
    headingDeg: Float? = 0f, rangeM: Double = 2_000.0, noFix: Boolean = false, pan: PanView? = null,
    position: OwnshipPosition = OwnshipPosition.STANDARD,
    settings: NavSettings = TestSettings.BEFORE_D11.copy(displayMode = mode, ownshipPosition = position),
) = NavState(
    nowMs = 0,
    fix = fixAt(0),
    noFix = noFix,
    heading = if (headingDeg == null) Heading.NONE else Heading(headingDeg, HeadingSrc.GPS),
    waypoints = wps,
    nextWpIndex = next,
    settings = settings,
    rangeM = rangeM,
    pan = pan,
)

/** 高度のテープの印の文字を 1 行にしたもの（「80 AGL ▶」） */
fun AltTapeBuilder.markText(e: AltMark): String = markParts(e).let { listOfNotNull(it.number, it.name, it.arrow).joinToString(" ") }

/** 設定の項目に付いたタグ */
fun SettingsFilter.tagsOf(k: SettingKey): Set<SettingsTag> = TAG_ITEMS.filterValues { k in it }.keys

/** 欄のプリセットの値の項目（試験の表示も。囲みの中の項目も入れ、囲みそのものは入れない） */
val SettingsSectionDef.presetItems: List<SettingKey>
    get() = (preset + presetFine + experimental).flatMap { k -> listOf(k) + SettingsOutline.boxItems(k) }.filter { it !in SettingsOutline.BOXES }

/**
 * 予測の距離環の枠が前の並び（20261216-D11 まで）の保存を読んだときの 10 本（20261217-D01）: 書いていない枠は、元（base）の前の並びの初期値を
 * 新しい初期値の 10 本に移したもの（PredictRings.fromOldOrder。20261218-D01）。前の版の保存を読むテストで、期待する値を作るのに使う
 */
fun PresetValues.withOldRingOrder(base: TravelMode): PresetValues = copy(
    predictRingSlots = PredictRings.fromOldOrder(
        when (base) {
            TravelMode.WALK -> PredictRings.OLD_ORDER_WALK
            TravelMode.AIR -> PredictRings.OLD_ORDER_AIR
            else -> PredictRings.OLD_ORDER_CAR
        },
    ),
)

/** 全部のプリセットを withOldRingOrder にした設定（カスタムは元で） */
fun NavSettings.withOldRingOrder(): NavSettings = copy(
    carPreset = carPreset.withOldRingOrder(TravelMode.CAR),
    walkPreset = walkPreset.withOldRingOrder(TravelMode.WALK),
    airPreset = airPreset.withOldRingOrder(TravelMode.AIR),
    customPresets = customPresets.mapIndexed { i, p -> p.withOldRingOrder(customBase.getOrNull(i) ?: TravelMode.CAR) },
)

/** 新しい並びの印（SettingsCodec.KEY_RING_ORDER）を付けた保存（20261217-D01。予測の距離環を読み替えない） */
fun Map<String, String>.withRingOrder(): Map<String, String> = this + (SettingsCodec.KEY_RING_ORDER to SettingsCodec.RING_ORDER)
