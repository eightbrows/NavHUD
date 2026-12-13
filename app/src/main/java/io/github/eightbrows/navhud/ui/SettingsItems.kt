package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.LaunchVersions
import io.github.eightbrows.navhud.core.io.VersionMemory
import io.github.eightbrows.navhud.core.nav.AglNegative
import io.github.eightbrows.navhud.core.nav.AltFill
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.ColorTheme
import io.github.eightbrows.navhud.core.nav.HeadingMethod
import io.github.eightbrows.navhud.core.nav.LanguageMode
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.OwnshipPosition
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.ProfileSize
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.ReachProfile
import io.github.eightbrows.navhud.core.nav.TrackColor
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.nav.editReach
import io.github.eightbrows.navhud.core.view.SettingKey
import io.github.eightbrows.navhud.core.view.SettingsOutline
import io.github.eightbrows.navhud.source.PermissionStatus
import java.util.Locale
import kotlin.math.abs

/** 設定画面の全部の項目が使うもの。SettingsScreen が 1 回作って、項目に渡す */
internal class SettingsEnv(
    val s: NavSettings,
    /** 初期値: プリセットの値は今のプリセットの元の初期値（自動車・歩行・航空機・カスタムの元）、共通の値はアプリの初期値 */
    val def: NavSettings,
    val language: LanguageMode,
    val permissions: List<PermissionStatus>,
    val versionName: String,
    val versions: LaunchVersions,
    val devMode: Boolean,
    val files: SettingsFilesUi,
    val fileActions: SettingsFileActions,
    /** 色の選択肢（UI の色・地図の色） */
    val colors: List<Pair<String, ColorTheme>>,
    /** 項目の操作での変更（設定を変えた回数に数える） */
    val onItemChange: (String, (NavSettings) -> NavSettings) -> Unit,
    val onLanguage: (LanguageMode) -> Unit,
    val onDevMode: (Boolean) -> Unit,
    /** 「回数を 0 に戻す」を押した（確かめを出す） */
    val onAskResetCounts: () -> Unit,
    val onOpenAppSettings: () -> Unit,
) {
    /** 自動縮尺の 詳細の下限・広域の上限 [km] */
    val autoRangeKm: Pair<Double, Double> = RangeAuto.limitsKm(s.rangeStepsKm, s.autoMinRangeKm, s.autoMaxRangeKm)

    /** 項目の名前の横の、設定を変えた回数の文字（開発者モードのとき。0 なら null） */
    fun countLabel(item: String): String? = SettingsOutline.countLabel(devMode, files.counts[item] ?: 0)
}

/** 1 つの項目 key を描くときの、値と変え方 */
internal class ItemScope(val env: SettingsEnv, val key: SettingKey) {
    val s: NavSettings get() = env.s
    val def: NavSettings get() = env.def

    /** 値を変える */
    fun onChange(f: (NavSettings) -> NavSettings) = env.onItemChange(key.name, f)

    /** 今のプリセットの値を変える */
    fun onProfile(f: (ReachProfile) -> ReachProfile) = onChange { it.editReach(f) }

    /** 表の 1 行の値を変える（回数は行ごとに数える。「MAP_TABLE.MOTORWAY」など） */
    fun onRowChange(row: String, f: (NavSettings) -> NavSettings) = env.onItemChange("${key.name}.$row", f)

    /** 表の 1 行の、設定を変えた回数の文字 */
    fun rowCount(row: String): String? = env.countLabel("${key.name}.$row")
}

/** 線の太さ・明るさの選択肢（段の番号） */
private val LINE_LEVELS = NavSettings.MAP_LINE_LEVELS.map { it.toString() to it }

/**
 * 1 つの項目を描く。並びは core の SettingsOutline.SECTIONS で決め、ここは項目から欄の関数を選ぶだけ
 * （SettingKey を足すと、ここがコンパイルできなくなるので忘れない）。囲みは SettingsScreen が描く
 */
@Composable
internal fun ItemScope.SettingItem() {
    when (key) {
        SettingKey.SETTINGS_FILE -> FilesItems()
        SettingKey.OWNSHIP_POSITION, SettingKey.PROFILE, SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE,
        SettingKey.ETA_FACTOR -> NumbersItems()
        SettingKey.PAN_RETURN, SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN,
        SettingKey.AUTO_MAX, SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP, SettingKey.ZOOM_IN_RATIO -> RangeItems()
        SettingKey.BASE_MAP, SettingKey.MAP_TABLE -> MapItems()
        SettingKey.LANDMARK_TABLE -> LandmarksItems()
        SettingKey.WP_BUTTONS, SettingKey.HUD_WP_COUNT, SettingKey.WP_RING -> WpItems()
        SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART,
        SettingKey.SIDE_PASS_MIN_SPEED, SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART,
        SettingKey.PASS_HOLD -> ReachItems()
        SettingKey.PREDICT_RINGS, SettingKey.PREDICT_RING_STYLE, SettingKey.PREDICT_TEXT_SIZE, SettingKey.PREDICT_KEEP_RING,
        SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4,
        SettingKey.PREDICT_RING_5, SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8,
        SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10 -> PredictRingsItems()
        SettingKey.PREDICT_LINE, SettingKey.PREDICT_RESPONSE, SettingKey.PREDICT_TURN_SMOOTH, SettingKey.PREDICT_TURN_DECAY,
        SettingKey.PREDICT_AHEAD -> PredictLineItems()
        SettingKey.AGL_NEGATIVE, SettingKey.ALT_OFFSET, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE,
        SettingKey.ALT_TAPE, SettingKey.ALT_TAPE_TAPE, SettingKey.ALT_TAPE_VS_BAR, SettingKey.ALT_TAPE_ARROW, SettingKey.ALT_TAPE_WP,
        SettingKey.ALT_TAPE_GROUND, SettingKey.ALT_TAPE_SEA, SettingKey.ALT_TAPE_WARN, SettingKey.ALT_TAPE_SCALE,
        SettingKey.ALT_TAPE_MIN_SPAN, SettingKey.ALT_TAPE_AUTO_SEC, SettingKey.ALT_TAPE_SPAN, SettingKey.ALT_TAPE_ARROW_SEC,
        SettingKey.ALT_TAPE_VS_FULL, SettingKey.ALT_TAPE_WARN_M -> AltItems()
        SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH -> TrackItems()
        SettingKey.UI_COLOR, SettingKey.MAP_COLOR, SettingKey.TRACK_COLOR, SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY,
        SettingKey.MAP_LINE_BRIGHTNESS, SettingKey.LANDMARK_BRIGHTNESS, SettingKey.RING_BRIGHTNESS, SettingKey.TRACK_BRIGHTNESS,
        SettingKey.MAP_LINE_WIDTH, SettingKey.RING_LABEL_SIZE -> LookItems()
        SettingKey.MAX_GPS_ACC, SettingKey.NO_FIX_TIMEOUT, SettingKey.HEADING_METHOD, SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT,
        SettingKey.MAX_GPS_BEARING_ACC, SettingKey.TRACK_DISTANCE -> PositionItems()
        SettingKey.KEEP_SCREEN_ON, SettingKey.APP_LANGUAGE, SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS,
        SettingKey.DEV_VERSIONS -> OtherItems()
        SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES -> InfoItems()
        SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.PREDICT_GROUP, SettingKey.PREDICT_RINGS_GROUP, SettingKey.ALT_TAPE_GROUP -> Unit
    }
}

/** 設定ファイル */
@Composable
private fun ItemScope.FilesItems() {
    when (key) {
        SettingKey.SETTINGS_FILE -> SettingsFileBlock(env.files, env.fileActions)
        else -> Unit
    }
}

/** 数値の表示 */
@Composable
private fun ItemScope.NumbersItems() {
    when (key) {
        SettingKey.OWNSHIP_POSITION -> Choice(
            stringResource(R.string.ownship_position),
            listOf(
                // 左が一番下の段、右が中央: 後4 / 後3 / 後2 / 後1 / 中央（英語は Aft 4 … Aft 1 / Center）。
                // 「後」の数字が大きいほど、自機を後ろ（下）に置く。保存値の名前は変えない
                stringResource(R.string.position_aft, "4") to OwnshipPosition.STANDARD,
                stringResource(R.string.position_aft, "3") to OwnshipPosition.HIGH,
                stringResource(R.string.position_aft, "2") to OwnshipPosition.HIGHER,
                stringResource(R.string.position_aft, "1") to OwnshipPosition.NEAR_CENTER,
                stringResource(R.string.position_center) to OwnshipPosition.CENTER,
            ),
            s.ownshipPosition,
            note = stringResource(R.string.ownship_position_note),
            default = def.ownshipPosition,
            changed = s.ownshipPosition != def.ownshipPosition,
        ) { v -> onChange { it.copy(ownshipPosition = v) } }
        SettingKey.PROFILE -> Choice(
            stringResource(R.string.profile),
            listOf(
                "OFF" to ProfileSize.OFF,
                stringResource(R.string.size_small) to ProfileSize.SMALL,
                stringResource(R.string.size_medium) to ProfileSize.MEDIUM,
                stringResource(R.string.size_large) to ProfileSize.LARGE,
            ),
            s.profileSize,
            note = stringResource(R.string.profile_note),
            default = def.profileSize,
            changed = s.profileSize != def.profileSize,
        ) { v -> onChange { it.copy(profileSize = v) } }
        // 数値の平均（自動車は GS 1 秒（今の点の速さ）・ETA 10 秒、歩行は 5 秒・60 秒）
        SettingKey.GS_AVERAGE -> Choice(
            stringResource(R.string.gs_average),
            NavSettings.GS_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
            s.gsAverageSec,
            note = stringResource(R.string.gs_average_note),
            default = def.gsAverageSec,
            changed = s.gsAverageSec != def.gsAverageSec,
        ) { v -> onProfile { it.copy(gsAverageSec = v) } }
        SettingKey.ETA_AVERAGE -> Choice(
            stringResource(R.string.eta_average),
            NavSettings.ETA_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
            s.etaAverageSec,
            note = stringResource(R.string.eta_average_note),
            default = def.etaAverageSec,
            changed = s.etaAverageSec != def.etaAverageSec,
        ) { v -> onProfile { it.copy(etaAverageSec = v) } }
        // 進み具合の係数（0.3〜1.0、0.05 刻み。自動車 0.6・歩行 0.8）: WP の ETA と予測の距離環に掛ける
        SettingKey.ETA_FACTOR -> Stepper(
            stringResource(R.string.eta_factor), factor(s.etaFactor), note = stringResource(R.string.eta_factor_note),
            defaultText = factor(def.etaFactor), changed = NavSettings.etaFactorChoice(s.etaFactor) != NavSettings.etaFactorChoice(def.etaFactor),
        ) { d -> onProfile { it.copy(etaFactor = stepChoice(NavSettings.ETA_FACTOR_CHOICES, NavSettings.etaFactorChoice(it.etaFactor) ?: it.etaFactor, d)) } }
        else -> Unit
    }
}

/** 縮尺 */
@Composable
private fun ItemScope.RangeItems() {
    val (lo, hi) = env.autoRangeKm
    when (key) {
        // 地図を動かしたあと戻るまで（共通の値）
        SettingKey.PAN_RETURN -> Stepper(
            stringResource(R.string.pan_return), seconds(s.panReturnSec), defaultText = seconds(def.panReturnSec), changed = s.panReturnSec != def.panReturnSec,
        ) { d -> onChange { it.copy(panReturnSec = (it.panReturnSec + d * 5).coerceIn(NavSettings.PAN_RETURN_SEC_RANGE)) } }
        SettingKey.RANGE_STEPS -> RangeGrid(
            stringResource(R.string.range_steps), stringResource(R.string.range_steps_note), RangeAuto.ALL_STEPS_KM,
            isOn = { km -> s.rangeStepsKm.any { abs(it - km) < 1e-9 } }, isDefault = { km -> def.rangeStepsKm.any { abs(it - km) < 1e-9 } },
            // 使う縮尺の初期値は短く（「全部」「25〜2.5k」）
            defaultText = SettingsOutline.rangeStepsSpan(def.rangeStepsKm)?.let { (a, b) -> "${r1Label(a * 1000)}〜${r1Label(b * 1000)}" }
                ?: stringResource(R.string.range_steps_all),
            changed = s.rangeStepsKm != def.rangeStepsKm,
        ) { km -> onChange { it.copy(rangeStepsKm = SettingsOutline.toggleRangeStep(it.rangeStepsKm, km)) } }
        SettingKey.INITIAL_RANGE -> {
            val now = s.rangeStepsKm.minByOrNull { abs(it - s.initialRangeKm) }
            RangeGrid(
                stringResource(R.string.initial_range), null, s.rangeStepsKm,
                isOn = { it == now }, isDefault = { abs(it - def.initialRangeKm) < 1e-9 },
                defaultText = r1Label(def.initialRangeKm * 1000), changed = s.initialRangeKm != def.initialRangeKm,
            ) { km -> onChange { it.copy(initialRangeKm = km) } }
        }
        SettingKey.AUTO_ON_START -> Toggle(stringResource(R.string.auto_on_start), s.autoRange, default = def.autoRange, changed = s.autoRange != def.autoRange) { v ->
            onChange { it.copy(autoRange = v) }
        }
        // 詳細の下限は使う段のうち広域の上限と同じか、それより詳細（少ないので、ほかの選ぶ項目と同じボタンの列）
        SettingKey.AUTO_MIN -> Choice(
            stringResource(R.string.auto_min), s.rangeStepsKm.filter { it <= hi }.map { r1Label(it * 1000) to it }, lo, default = def.autoMinRangeKm,
            defaultText = r1Label(def.autoMinRangeKm * 1000), changed = s.autoMinRangeKm != def.autoMinRangeKm,
        ) { v -> onChange { it.copy(autoMinRangeKm = v) } }
        // 広域の上限は詳細の下限から上（6 列のマス。選べない段のマスは空ける）
        SettingKey.AUTO_MAX -> RangeGrid(
            stringResource(R.string.auto_max), stringResource(R.string.auto_max_note), s.rangeStepsKm.filter { it >= lo },
            isOn = { it == hi }, isDefault = { abs(it - def.autoMaxRangeKm) < 1e-9 },
            defaultText = r1Label(def.autoMaxRangeKm * 1000), changed = s.autoMaxRangeKm != def.autoMaxRangeKm,
        ) { km -> onChange { it.copy(autoMaxRangeKm = km) } }
        SettingKey.ZOOM_IN_DELAY -> Stepper(
            stringResource(R.string.zoom_in_delay), seconds(s.autoRangeZoomInDelaySec),
            note = stringResource(R.string.zoom_in_delay_note), defaultText = seconds(def.autoRangeZoomInDelaySec),
            changed = s.autoRangeZoomInDelaySec != def.autoRangeZoomInDelaySec,
        ) { d -> onChange { it.copy(autoRangeZoomInDelaySec = (it.autoRangeZoomInDelaySec + d).coerceIn(NavSettings.AUTO_RANGE_ZOOM_IN_DELAY_SEC_RANGE)) } }
        // 決まった値から選ぶ: 0 / 5 / 10 / 15 / 20 / 30 / 60 秒
        SettingKey.HOLD_AFTER_WP -> Stepper(
            stringResource(R.string.hold_after_wp), seconds(s.autoHoldAfterWpSec), defaultText = seconds(def.autoHoldAfterWpSec),
            changed = s.autoHoldAfterWpSec != def.autoHoldAfterWpSec,
        ) { d -> onChange { it.copy(autoHoldAfterWpSec = stepChoice(NavSettings.AUTO_HOLD_AFTER_WP_CHOICES_SEC, it.autoHoldAfterWpSec, d)) } }
        SettingKey.ZOOM_IN_RATIO -> Stepper(
            stringResource(R.string.zoom_in_ratio), stringResource(R.string.zoom_in_ratio_value, "%.1f".format(Locale.US, s.autoZoomInDistRatio)),
            note = stringResource(R.string.zoom_in_ratio_note),
            defaultText = stringResource(R.string.zoom_in_ratio_value, "%.1f".format(Locale.US, def.autoZoomInDistRatio)),
            changed = abs(s.autoZoomInDistRatio - def.autoZoomInDistRatio) > 1e-9,
        ) { d ->
            onChange {
                val c = NavSettings.AUTO_ZOOM_IN_DIST_RATIO_CHOICES
                val i = c.indexOfFirst { v -> abs(v - it.autoZoomInDistRatio) < 1e-9 }.coerceAtLeast(0)
                it.copy(autoZoomInDistRatio = c[(i + d).coerceIn(0, c.lastIndex)])
            }
        }
        else -> Unit
    }
}

/** 地図: 項目ごとの「どの縮尺まで描くか」の表と、まとめて消すスイッチ */
@Composable
private fun ItemScope.MapItems() {
    when (key) {
        SettingKey.BASE_MAP -> Toggle(stringResource(R.string.base_map), s.baseMap, default = def.baseMap, changed = s.baseMap != def.baseMap) { v ->
            onChange { it.copy(baseMap = v) }
        }
        // 背景地図が OFF のときは、表と線の項目は押せない（値は残る）
        SettingKey.MAP_TABLE -> {
            Text(stringResource(R.string.map_layers_note), style = HudText.noteSmall)
            val rows = SettingsOutline.MAP_TABLE_ROWS
            RangeTable(
                labels = rows.map { stringResource(mapItemLabel(it)) },
                current = rows.map { s.mapRangeOf(it) },
                defaults = rows.map { def.mapRangeOf(it) },
                enabled = s.baseMap,
                counts = rows.map { rowCount(it.name) },
            ) { i, v -> onRowChange(rows[i].name) { it.withMapRange(rows[i], v) } }
        }
        else -> Unit
    }
}

/** ランドマーク: 空港・山頂の記号。背景地図のスイッチによらず押せて、描く */
@Composable
private fun ItemScope.LandmarksItems() {
    when (key) {
        SettingKey.LANDMARK_TABLE -> {
            Text(stringResource(R.string.landmarks_note), style = HudText.noteSmall)
            val rows = SettingsOutline.LANDMARK_TABLE_ROWS
            RangeTable(
                labels = rows.map { stringResource(landmarkLabel(it)) },
                current = rows.map { s.landmarkRangeOf(it) },
                defaults = rows.map { def.landmarkRangeOf(it) },
                enabled = true,
                counts = rows.map { rowCount(it.name) },
            ) { i, v -> onRowChange(rows[i].name) { it.withLandmarkRange(rows[i], v) } }
        }
        else -> Unit
    }
}

/** WP */
@Composable
private fun ItemScope.WpItems() {
    when (key) {
        SettingKey.WP_BUTTONS -> Stepper(
            stringResource(R.string.wp_buttons), count(s.wpButtonsMax), defaultText = count(def.wpButtonsMax), changed = s.wpButtonsMax != def.wpButtonsMax,
        ) { d -> onChange { it.copy(wpButtonsMax = (it.wpButtonsMax + d).coerceIn(NavSettings.WP_BUTTONS_MAX_RANGE)) } }
        SettingKey.HUD_WP_COUNT -> Stepper(
            stringResource(R.string.hud_wp_count), count(s.hudWpCount), defaultText = count(def.hudWpCount), changed = s.hudWpCount != def.hudWpCount,
        ) { d -> onChange { it.copy(hudWpCount = (it.hudWpCount + d).coerceIn(NavSettings.HUD_WP_COUNT_RANGE)) } }
        // WP の環（初期値 OFF）: OFF / 自機中心 / WP 中心 / 中点中心。予測の距離環の囲みの外（全体によらず効く）
        SettingKey.WP_RING -> Choice(
            stringResource(R.string.wp_ring),
            listOf(
                stringResource(R.string.wp_ring_off) to WpRingMode.OFF,
                stringResource(R.string.wp_ring_own) to WpRingMode.OWN,
                stringResource(R.string.wp_ring_wp) to WpRingMode.WP,
                stringResource(R.string.wp_ring_mid) to WpRingMode.MID,
            ),
            s.wpRing,
            note = stringResource(R.string.wp_ring_note),
            default = def.wpRing,
            changed = s.wpRing != def.wpRing,
        ) { v -> onProfile { it.copy(wpRing = v) } }
        else -> Unit
    }
}

/** 到達の判定 */
@Composable
private fun ItemScope.ReachItems() {
    when (key) {
        SettingKey.ARRIVAL_RADIUS -> Choice(
            stringResource(R.string.arrival_radius),
            NavSettings.REACH_RADIUS_CHOICES_M.map { "%.0f".format(Locale.US, it) to it },
            s.reachRadiusM,
            default = def.reachRadiusM,
            changed = s.reachRadiusM != def.reachRadiusM,
        ) { v -> onProfile { it.copy(reachRadiusM = v) } }
        SettingKey.SIDE_PASS -> Toggle(
            stringResource(R.string.side_pass), s.sidePass, note = stringResource(R.string.side_pass_note), default = def.sidePass, changed = s.sidePass != def.sidePass,
        ) { v -> onProfile { it.copy(sidePass = v) } }
        SettingKey.SIDE_PASS_MAX -> Stepper(
            stringResource(R.string.side_pass_max),
            stringResource(R.string.within_meters, "%.0f".format(Locale.US, s.sidePassMaxM)),
            defaultText = stringResource(R.string.within_meters, "%.0f".format(Locale.US, def.sidePassMaxM)),
            changed = s.sidePassMaxM != def.sidePassMaxM,
        ) { d -> onProfile { it.copy(sidePassMaxM = (it.sidePassMaxM + d * 10).coerceIn(NavSettings.SIDE_PASS_MAX_M_RANGE)) } }
        SettingKey.SIDE_PASS_DEPART -> Stepper(
            stringResource(R.string.side_pass_depart), "+%.0f".format(Locale.US, s.sidePassDepartM),
            defaultText = "+%.0f".format(Locale.US, def.sidePassDepartM), changed = s.sidePassDepartM != def.sidePassDepartM,
        ) { d -> onProfile { it.copy(sidePassDepartM = (it.sidePassDepartM + d * 5).coerceIn(NavSettings.SIDE_PASS_DEPART_M_RANGE)) } }
        // 真横通過: 判定を始める速さ（km/h の整数、1 km/h 刻み）
        SettingKey.SIDE_PASS_MIN_SPEED -> Stepper(
            stringResource(R.string.side_pass_min_speed), kmh(s.sidePassMinKmh),
            note = stringResource(R.string.side_pass_min_speed_note), defaultText = kmh(def.sidePassMinKmh), changed = s.sidePassMinKmh != def.sidePassMinKmh,
        ) { d -> onProfile { it.copy(sidePassMinKmh = (it.sidePassMinKmh + d).coerceIn(NavSettings.SIDE_PASS_MIN_SPEED_KMH_RANGE)) } }
        SettingKey.PASS_DETECTION -> Toggle(
            stringResource(R.string.pass_detection), s.passDetection, note = stringResource(R.string.pass_detection_note), default = def.passDetection,
            changed = s.passDetection != def.passDetection,
        ) { v -> onProfile { it.copy(passDetection = v) } }
        SettingKey.PASS_MAX -> Stepper(
            stringResource(R.string.pass_max), "%.0f".format(Locale.US, s.passMaxApproachM), defaultText = meters(def.passMaxApproachM),
            changed = s.passMaxApproachM != def.passMaxApproachM,
        ) { d -> onProfile { it.copy(passMaxApproachM = (it.passMaxApproachM + d * 50).coerceIn(NavSettings.PASS_MAX_APPROACH_M_RANGE)) } }
        SettingKey.PASS_DEPART -> Stepper(
            stringResource(R.string.pass_depart), "+%.0f".format(Locale.US, s.passDepartM), defaultText = "+%.0f".format(Locale.US, def.passDepartM),
            changed = s.passDepartM != def.passDepartM,
        ) { d -> onProfile { it.copy(passDepartM = (it.passDepartM + d * 10).coerceIn(NavSettings.PASS_DEPART_M_RANGE)) } }
        SettingKey.PASS_HOLD -> Stepper(
            stringResource(R.string.pass_hold), seconds(s.passHoldSec), defaultText = seconds(def.passHoldSec), changed = s.passHoldSec != def.passHoldSec,
        ) { d -> onProfile { it.copy(passHoldSec = (it.passHoldSec + d).coerceIn(NavSettings.PASS_HOLD_SEC_RANGE)) } }
        else -> Unit
    }
}

/** 予測の距離環の囲みの中 */
@Composable
private fun ItemScope.PredictRingsItems() {
    when (key) {
        // 予測の距離環: 全体の ON / OFF（初期値はどのプリセットも OFF）。OFF のときも 5 本の枠は変えられる（薄く出す）
        SettingKey.PREDICT_RINGS -> Toggle(
            stringResource(R.string.predict_rings), s.predictRings, note = stringResource(R.string.predict_rings_note),
            default = def.predictRings, changed = s.predictRings != def.predictRings,
        ) { v -> onProfile { it.copy(predictRings = v) } }
        // 予測の距離環の形: 時間の環（初期値）/ 距離環に分
        SettingKey.PREDICT_RING_STYLE -> Choice(
            stringResource(R.string.predict_ring_style),
            listOf(
                stringResource(R.string.predict_ring_style_time) to PredictRingStyle.TIME,
                stringResource(R.string.predict_ring_style_on_range) to PredictRingStyle.ON_RANGE,
            ),
            s.predictRingStyle,
            note = stringResource(R.string.predict_ring_style_note),
            default = def.predictRingStyle,
            changed = s.predictRingStyle != def.predictRingStyle,
        ) { v -> onProfile { it.copy(predictRingStyle = v) } }
        // 予測の距離環の文字の大きさ: 80〜150%、10% 刻み（初期値 100%）
        SettingKey.PREDICT_TEXT_SIZE -> Stepper(
            stringResource(R.string.predict_text_size), pct(s.predictTextPct), note = stringResource(R.string.predict_text_size_note),
            defaultText = pct(def.predictTextPct), changed = s.predictTextPct != def.predictTextPct,
        ) { d -> onProfile { it.copy(predictTextPct = stepChoice(NavSettings.PREDICT_TEXT_CHOICES_PCT, it.predictTextPct, d)) } }
        // 画面に 1 本残す環（初期値 ON）
        SettingKey.PREDICT_KEEP_RING -> Toggle(
            stringResource(R.string.predict_keep_ring), s.predictKeepRing, note = stringResource(R.string.predict_keep_ring_note),
            default = def.predictKeepRing, changed = s.predictKeepRing != def.predictKeepRing,
        ) { v -> onProfile { it.copy(predictKeepRing = v) } }
        // 予測の距離環の 1〜10 本目: ON / OFF と何分後か（PredictRings.MIN_CHOICES）
        SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
        SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10 -> {
            val i = SettingsOutline.PREDICT_RING_SLOT_ITEMS.indexOf(key)
            val now = s.predictRingSlots[i]
            val d0 = def.predictRingSlots[i]
            fun set(f: (PredictRing) -> PredictRing) = onProfile { p -> p.copy(predictRingSlots = p.predictRingSlots.mapIndexed { k, r -> if (k == i) f(r) else r }) }
            RingSlotRow(
                stringResource(R.string.predict_ring_slot, i + 1), now, d0,
                minutesText = { minutes(it) },
                onToggle = { v -> set { it.copy(on = v) } },
                onStep = { d -> set { it.copy(min = PredictRings.stepMin(it.min, d)) } },
            )
        }
        else -> Unit
    }
}

/** 予測の線の囲みの中。オフのときも変えられる（薄く出す） */
@Composable
private fun ItemScope.PredictLineItems() {
    when (key) {
        // 予測の線（試験の表示）: オン / オフ（初期値はどのプリセットもオフ）。オフのときも下の 4 つは変えられる（薄く出す）
        SettingKey.PREDICT_LINE -> Toggle(
            stringResource(R.string.predict_line), s.predictLine, note = stringResource(R.string.predict_line_note),
            default = def.predictLine, changed = s.predictLine != def.predictLine,
        ) { v -> onProfile { it.copy(predictLine = v) } }
        // 反応の速さ: 1〜5（カルマンの q。Tuning.PREDICT_RESPONSE_Q）
        SettingKey.PREDICT_RESPONSE -> Stepper(
            stringResource(R.string.predict_response), "${s.predictResponse}", note = stringResource(R.string.predict_response_note),
            defaultText = "${def.predictResponse}", changed = s.predictResponse != def.predictResponse,
        ) { d -> onProfile { it.copy(predictResponse = (it.predictResponse + d).coerceIn(NavSettings.PREDICT_RESPONSE_RANGE)) } }
        // 曲がり方をならす時間: 1〜10 秒、1 秒刻み
        SettingKey.PREDICT_TURN_SMOOTH -> Stepper(
            stringResource(R.string.predict_turn_smooth), seconds(s.predictTurnSmoothSec), note = stringResource(R.string.predict_turn_smooth_note),
            defaultText = seconds(def.predictTurnSmoothSec), changed = s.predictTurnSmoothSec != def.predictTurnSmoothSec,
        ) { d -> onProfile { it.copy(predictTurnSmoothSec = (it.predictTurnSmoothSec + d).coerceIn(NavSettings.PREDICT_TURN_SMOOTH_SEC_RANGE)) } }
        // 曲がりが弱まる時間: 0.5 / 1 / 1.5 / 2 / 3 / 4 / 5 / 6 / 8 / 10 秒
        SettingKey.PREDICT_TURN_DECAY -> Stepper(
            stringResource(R.string.predict_turn_decay), secondsD(s.predictTurnDecaySec), note = stringResource(R.string.predict_turn_decay_note),
            defaultText = secondsD(def.predictTurnDecaySec), changed = s.predictTurnDecaySec != def.predictTurnDecaySec,
        ) { d -> onProfile { it.copy(predictTurnDecaySec = stepChoice(NavSettings.PREDICT_TURN_DECAY_CHOICES_SEC, it.predictTurnDecaySec, d)) } }
        // 予測する秒数（保存の名前は predictLengthSec）: 5〜60 秒、5 秒刻み（初期値 自動車 30 秒・歩行 10 秒）
        SettingKey.PREDICT_AHEAD -> Stepper(
            stringResource(R.string.predict_ahead), seconds(s.predictAheadSec), note = stringResource(R.string.predict_ahead_note),
            defaultText = seconds(def.predictAheadSec), changed = s.predictAheadSec != def.predictAheadSec,
        ) { d -> onProfile { it.copy(predictAheadSec = stepChoice(NavSettings.PREDICT_AHEAD_CHOICES_SEC, it.predictAheadSec, d)) } }
        else -> Unit
    }
}

/** 高度の表示（囲みの中も） */
@Composable
private fun ItemScope.AltItems() {
    when (key) {
        // 地上高の負の値: 0 にする（初期値）/ 負のまま出す（警告の色）
        SettingKey.AGL_NEGATIVE -> Choice(
            stringResource(R.string.agl_negative),
            listOf(stringResource(R.string.agl_negative_zero) to AglNegative.ZERO, stringResource(R.string.agl_negative_show) to AglNegative.SHOW),
            s.aglNegative,
            note = stringResource(R.string.agl_negative_note),
            default = def.aglNegative,
            changed = s.aglNegative != def.aglNegative,
        ) { v -> onChange { it.copy(aglNegative = v) } }
        SettingKey.ALT_OFFSET -> Stepper(
            stringResource(R.string.alt_offset), "%.0f".format(Locale.US, s.altOffsetM),
            note = stringResource(R.string.alt_offset_note), defaultText = meters(def.altOffsetM), changed = s.altOffsetM != def.altOffsetM,
        ) { d -> onChange { it.copy(altOffsetM = (it.altOffsetM + d).coerceIn(NavSettings.ALT_OFFSET_M_RANGE)) } }
        // 高度のテープの塗りの濃さ（共通の値。ボタンの不透明度と同じ並び。初期値 100% は不透明。% がそのまま不透明度）
        SettingKey.ALT_FILL -> Choice(
            stringResource(R.string.alt_fill), percentChoices(AltFill.CHOICES_PCT), s.altFillPct,
            note = stringResource(R.string.alt_fill_note), default = def.altFillPct, changed = s.altFillPct != def.altFillPct,
        ) { v -> onChange { it.copy(altFillPct = v) } }
        // 高度のテープの目盛りの数字・印の文字の大きさ（共通の値。80〜150%、10% 刻み。初期値 130%・100%。中央の枠には効かない）
        SettingKey.ALT_LABEL_SIZE -> Stepper(
            stringResource(R.string.alt_label_size), pct(s.altLabelPct), note = stringResource(R.string.alt_label_size_note),
            defaultText = pct(def.altLabelPct), changed = s.altLabelPct != def.altLabelPct,
        ) { d -> onChange { it.copy(altLabelPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altLabelPct, d)) } }
        SettingKey.ALT_MARK_SIZE -> Stepper(
            stringResource(R.string.alt_mark_size), pct(s.altMarkPct), note = stringResource(R.string.alt_mark_size_note),
            defaultText = pct(def.altMarkPct), changed = s.altMarkPct != def.altMarkPct,
        ) { d -> onChange { it.copy(altMarkPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altMarkPct, d)) } }
        SettingKey.ALT_TAPE, SettingKey.ALT_TAPE_TAPE, SettingKey.ALT_TAPE_VS_BAR, SettingKey.ALT_TAPE_ARROW, SettingKey.ALT_TAPE_WP,
        SettingKey.ALT_TAPE_GROUND, SettingKey.ALT_TAPE_SEA, SettingKey.ALT_TAPE_WARN -> {
            val c = s.altTape
            val d0 = def.altTape
            val (label, note, get, set) = when (key) {
                SettingKey.ALT_TAPE -> AltToggle(R.string.alt_tape, R.string.alt_tape_note, { it.on }) { t, v -> t.copy(on = v) }
                SettingKey.ALT_TAPE_TAPE -> AltToggle(R.string.alt_tape_tape, R.string.alt_tape_tape_note, { it.tape }) { t, v -> t.copy(tape = v) }
                SettingKey.ALT_TAPE_VS_BAR -> AltToggle(R.string.alt_tape_vs_bar, R.string.alt_tape_vs_bar_note, { it.vsBar }) { t, v -> t.copy(vsBar = v) }
                SettingKey.ALT_TAPE_ARROW -> AltToggle(R.string.alt_tape_arrow, R.string.alt_tape_arrow_note, { it.arrow }) { t, v -> t.copy(arrow = v) }
                SettingKey.ALT_TAPE_WP -> AltToggle(R.string.alt_tape_wp, R.string.alt_tape_wp_note, { it.wpMark }) { t, v -> t.copy(wpMark = v) }
                SettingKey.ALT_TAPE_GROUND -> AltToggle(R.string.alt_tape_ground_part, R.string.alt_tape_ground_note, { it.ground }) { t, v -> t.copy(ground = v) }
                SettingKey.ALT_TAPE_SEA -> AltToggle(R.string.alt_tape_sea_part, R.string.alt_tape_sea_note, { it.sea }) { t, v -> t.copy(sea = v) }
                else -> AltToggle(R.string.alt_tape_warn, R.string.alt_tape_warn_note, { it.warn }) { t, v -> t.copy(warn = v) }
            }
            Toggle(stringResource(label), get(c), note = stringResource(note), default = get(d0), changed = get(c) != get(d0)) { v ->
                onProfile { it.copy(altTape = set(it.altTape, v)) }
            }
        }
        // 目盛り: 自動（初期値）/ 手動
        SettingKey.ALT_TAPE_SCALE -> Choice(
            stringResource(R.string.alt_tape_scale),
            listOf(stringResource(R.string.alt_tape_scale_auto) to true, stringResource(R.string.alt_tape_scale_manual) to false),
            s.altTape.auto,
            note = stringResource(R.string.alt_tape_scale_note, Tuning.ALT_TAPE_SHRINK_HOLD_SEC),
            default = def.altTape.auto,
            changed = s.altTape.auto != def.altTape.auto,
        ) { v -> onProfile { it.copy(altTape = it.altTape.copy(auto = v)) } }
        // 最小の幅・手動の幅: 20・50・100・200・500・1000・2000・5000 m（テープ全体の幅）
        SettingKey.ALT_TAPE_MIN_SPAN -> Stepper(
            stringResource(R.string.alt_tape_min_span), "${s.altTape.minSpanM} m", note = stringResource(R.string.alt_tape_min_span_note),
            defaultText = "${def.altTape.minSpanM} m", changed = s.altTape.minSpanM != def.altTape.minSpanM,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(minSpanM = stepChoice(AltTape.SPAN_CHOICES_M, it.altTape.minSpanM, d))) } }
        SettingKey.ALT_TAPE_AUTO_SEC -> Stepper(
            stringResource(R.string.alt_tape_auto_sec), seconds(s.altTape.autoSec), note = stringResource(R.string.alt_tape_auto_sec_note),
            defaultText = seconds(def.altTape.autoSec), changed = s.altTape.autoSec != def.altTape.autoSec,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(autoSec = stepChoice(AltTape.AUTO_SEC_CHOICES, it.altTape.autoSec, d))) } }
        SettingKey.ALT_TAPE_SPAN -> Stepper(
            stringResource(R.string.alt_tape_span), "${s.altTape.spanM} m", note = stringResource(R.string.alt_tape_span_note),
            defaultText = "${def.altTape.spanM} m", changed = s.altTape.spanM != def.altTape.spanM,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(spanM = stepChoice(AltTape.SPAN_CHOICES_M, it.altTape.spanM, d))) } }
        // 矢印の秒数: 5〜30 秒、5 秒刻み
        SettingKey.ALT_TAPE_ARROW_SEC -> Stepper(
            stringResource(R.string.alt_tape_arrow_sec), seconds(s.altTape.arrowSec), note = stringResource(R.string.alt_tape_arrow_sec_note),
            defaultText = seconds(def.altTape.arrowSec), changed = s.altTape.arrowSec != def.altTape.arrowSec,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(arrowSec = stepChoice(AltTape.ARROW_SEC_CHOICES, it.altTape.arrowSec, d))) } }
        // V/S の振れ幅: 0.2〜20 m/s
        SettingKey.ALT_TAPE_VS_FULL -> Stepper(
            stringResource(R.string.alt_tape_vs_full), mps(s.altTape.vsFullMps), note = stringResource(R.string.alt_tape_vs_full_note),
            defaultText = mps(def.altTape.vsFullMps), changed = s.altTape.vsFullMps != def.altTape.vsFullMps,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(vsFullMps = stepChoice(AltTape.VS_FULL_CHOICES_MPS, it.altTape.vsFullMps, d))) } }
        // 警告の高さ: 10〜500 m
        SettingKey.ALT_TAPE_WARN_M -> Stepper(
            stringResource(R.string.alt_tape_warn_m), "${s.altTape.warnM} m", note = stringResource(R.string.alt_tape_warn_m_note),
            defaultText = "${def.altTape.warnM} m", changed = s.altTape.warnM != def.altTape.warnM,
        ) { d -> onProfile { it.copy(altTape = it.altTape.copy(warnM = stepChoice(AltTape.WARN_CHOICES_M, it.altTape.warnM, d))) } }
        else -> Unit
    }
}

/** 軌跡 */
@Composable
private fun ItemScope.TrackItems() {
    when (key) {
        // 軌跡の点の間隔: 2 / 3 / 5 / 10 / 20 m
        SettingKey.TRACK_STEP -> Choice(
            stringResource(R.string.track_step),
            NavSettings.TRACK_STEP_CHOICES_M.map { "$it m" to it },
            s.trackStepM,
            note = stringResource(R.string.track_step_note),
            default = def.trackStepM,
            changed = s.trackStepM != def.trackStepM,
        ) { v -> onProfile { it.copy(trackStepM = v) } }
        // 軌跡のなめらかさ: なし / 2 / 3 / 4 m
        SettingKey.TRACK_SMOOTH -> Choice(
            stringResource(R.string.track_smooth),
            NavSettings.TRACK_SMOOTH_CHOICES_M.map { (if (it == 0) stringResource(R.string.track_smooth_off) else "$it m") to it },
            s.trackSmoothM,
            note = stringResource(R.string.track_smooth_note),
            default = def.trackSmoothM,
            changed = s.trackSmoothM != def.trackSmoothM,
        ) { v -> onProfile { it.copy(trackSmoothM = v) } }
        else -> Unit
    }
}

/** 見え方 */
@Composable
private fun ItemScope.LookItems() {
    when (key) {
        SettingKey.UI_COLOR -> Choice(
            stringResource(R.string.ui_color), env.colors, s.uiTheme, note = stringResource(R.string.ui_color_note), default = def.uiTheme, changed = s.uiTheme != def.uiTheme,
        ) { v -> onChange { it.copy(uiTheme = v) } }
        SettingKey.MAP_COLOR -> Choice(
            stringResource(R.string.map_color), env.colors, s.mapTheme, note = stringResource(R.string.map_color_note), default = def.mapTheme, changed = s.mapTheme != def.mapTheme,
        ) { v -> onChange { it.copy(mapTheme = v) } }
        SettingKey.TRACK_COLOR -> Choice(
            stringResource(R.string.track_color),
            listOf(
                stringResource(R.string.color_white) to TrackColor.WHITE,
                stringResource(R.string.color_green) to TrackColor.GREEN,
                stringResource(R.string.color_amber) to TrackColor.AMBER,
                stringResource(R.string.color_cyan) to TrackColor.CYAN,
                stringResource(R.string.color_yellow) to TrackColor.YELLOW,
                stringResource(R.string.color_blue) to TrackColor.BLUE,
            ),
            s.trackColor,
            note = stringResource(R.string.track_color_note),
            default = def.trackColor,
            changed = s.trackColor != def.trackColor,
        ) { v -> onChange { it.copy(trackColor = v) } }
        SettingKey.BUTTON_OPACITY -> Choice(
            stringResource(R.string.button_opacity), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.buttonOpacityPct, default = def.buttonOpacityPct,
            changed = s.buttonOpacityPct != def.buttonOpacityPct,
        ) { v -> onChange { it.copy(buttonOpacityPct = v) } }
        SettingKey.NUMBERS_OPACITY -> Choice(
            stringResource(R.string.numbers_opacity), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.numbersOpacityPct,
            note = stringResource(R.string.numbers_opacity_note), default = def.numbersOpacityPct, changed = s.numbersOpacityPct != def.numbersOpacityPct,
        ) { v -> onChange { it.copy(numbersOpacityPct = v) } }
        SettingKey.MAP_LINE_BRIGHTNESS -> Choice(
            stringResource(R.string.map_line_brightness), LINE_LEVELS, s.mapLineBrightness, enabled = s.baseMap, default = def.mapLineBrightness,
            changed = s.mapLineBrightness != def.mapLineBrightness,
        ) { v -> onChange { it.copy(mapLineBrightness = v) } }
        SettingKey.LANDMARK_BRIGHTNESS -> Choice(
            stringResource(R.string.landmark_brightness), LINE_LEVELS, s.landmarkBrightness, default = def.landmarkBrightness,
            changed = s.landmarkBrightness != def.landmarkBrightness,
        ) { v -> onChange { it.copy(landmarkBrightness = v) } }
        // 距離環の明るさ [%]。距離環の線だけ
        SettingKey.RING_BRIGHTNESS -> Choice(
            stringResource(R.string.ring_brightness), percentChoices(NavSettings.RING_BRIGHTNESS_CHOICES_PCT), s.ringBrightnessPct, default = def.ringBrightnessPct,
            changed = s.ringBrightnessPct != def.ringBrightnessPct,
        ) { v -> onChange { it.copy(ringBrightnessPct = v) } }
        SettingKey.TRACK_BRIGHTNESS -> Choice(
            stringResource(R.string.track_brightness), percentChoices(NavSettings.TRACK_BRIGHTNESS_CHOICES_PCT), s.trackBrightnessPct, default = def.trackBrightnessPct,
            changed = s.trackBrightnessPct != def.trackBrightnessPct,
        ) { v -> onChange { it.copy(trackBrightnessPct = v) } }
        SettingKey.MAP_LINE_WIDTH -> Choice(
            stringResource(R.string.map_line_width), LINE_LEVELS, s.mapLineWidth, enabled = s.baseMap, default = def.mapLineWidth, changed = s.mapLineWidth != def.mapLineWidth,
        ) { v -> onChange { it.copy(mapLineWidth = v) } }
        SettingKey.RING_LABEL_SIZE -> Choice(
            stringResource(R.string.ring_label_size), percentChoices(NavSettings.RING_LABEL_SCALE_CHOICES_PCT), s.ringLabelScalePct, default = def.ringLabelScalePct,
            changed = s.ringLabelScalePct != def.ringLabelScalePct,
        ) { v -> onChange { it.copy(ringLabelScalePct = v) } }
        else -> Unit
    }
}

/** 測位と方位（囲みの中も） */
@Composable
private fun ItemScope.PositionItems() {
    when (key) {
        // 決まった値から選ぶ（＋ / − で次の値へ）: 3 / 5 / 10 / 15 / 20 / 30 / 50 / 100 m
        SettingKey.MAX_GPS_ACC -> Stepper(
            stringResource(R.string.max_gps_acc), meters(s.maxGpsAccM),
            note = stringResource(R.string.max_gps_acc_note), defaultText = meters(def.maxGpsAccM), changed = s.maxGpsAccM != def.maxGpsAccM,
        ) { d -> onChange { it.copy(maxGpsAccM = stepChoice(NavSettings.MAX_GPS_ACC_CHOICES_M, it.maxGpsAccM, d)) } }
        // 決まった値から選ぶ: 3 / 5 / 10 / 15 / 20 / 30 / 60 / 120 秒
        SettingKey.NO_FIX_TIMEOUT -> Stepper(
            stringResource(R.string.no_fix_timeout), seconds(s.noFixTimeoutSec),
            note = stringResource(R.string.no_fix_timeout_note), defaultText = seconds(def.noFixTimeoutSec), changed = s.noFixTimeoutSec != def.noFixTimeoutSec,
        ) { d -> onChange { it.copy(noFixTimeoutSec = stepChoice(NavSettings.NO_FIX_TIMEOUT_CHOICES_SEC, it.noFixTimeoutSec, d)) } }
        // 方位の出し方: GPS / GPS＋位置
        SettingKey.HEADING_METHOD -> Choice(
            stringResource(R.string.heading_method),
            listOf(
                "GPS" to HeadingMethod.GPS,
                stringResource(R.string.heading_method_gps_track) to HeadingMethod.GPS_TRACK,
                // 位置だけ
                stringResource(R.string.heading_method_track_only) to HeadingMethod.TRACK_ONLY,
            ),
            s.headingMethod,
            note = stringResource(R.string.heading_method_note),
            default = def.headingMethod,
            changed = s.headingMethod != def.headingMethod,
        ) { v -> onProfile { it.copy(headingMethod = v) } }
        // 方位を止める・戻す速度: km/h の整数（1〜36）、1 km/h 刻み。戻す速度は止める速度より 2 km/h 以上大きい（NavSettings.holdSpeedsKmh）
        SettingKey.HOLD_ENTER -> {
            val now = NavSettings.holdSpeedKmh(s.holdEnterSpeedMps)
            val d0 = NavSettings.holdSpeedKmh(def.holdEnterSpeedMps)
            Stepper(stringResource(R.string.hold_enter), kmh(now), note = stringResource(R.string.hold_enter_note), defaultText = kmh(d0), changed = now != d0) { d ->
                onProfile {
                    val (enter, exit) = NavSettings.holdSpeedsKmh(it.holdEnterKmh + d, it.holdExitKmh)
                    it.copy(holdEnterKmh = enter, holdExitKmh = exit)
                }
            }
        }
        SettingKey.HOLD_EXIT -> {
            val now = NavSettings.holdSpeedKmh(s.holdExitSpeedMps)
            val d0 = NavSettings.holdSpeedKmh(def.holdExitSpeedMps)
            Stepper(stringResource(R.string.hold_exit), kmh(now), note = stringResource(R.string.hold_exit_note), defaultText = kmh(d0), changed = now != d0) { d ->
                // 戻す速度は止める速度 + 2 より下げない（止める速度は動かさない）
                onProfile {
                    val (_, exit) = NavSettings.holdSpeedsKmh(it.holdEnterKmh, it.holdExitKmh + d)
                    it.copy(holdExitKmh = exit)
                }
            }
        }
        // 方位精度の上限（移動のプリセットの値。5° 刻み）
        SettingKey.MAX_GPS_BEARING_ACC -> Stepper(
            stringResource(R.string.max_gps_bearing_acc), deg(s.maxGpsBearingAccDeg),
            note = stringResource(R.string.max_gps_bearing_acc_note),
            defaultText = deg(def.maxGpsBearingAccDeg), changed = s.maxGpsBearingAccDeg != def.maxGpsBearingAccDeg,
        ) { d -> onProfile { it.copy(maxBearingAccDeg = (it.maxBearingAccDeg + d * 5).coerceIn(NavSettings.MAX_GPS_BEARING_ACC_DEG_RANGE)) } }
        // 位置から求める向きの距離（3〜20 m、1 m 刻み）
        SettingKey.TRACK_DISTANCE -> Stepper(
            stringResource(R.string.track_distance), "${s.trackDistanceM} m",
            // 精度が悪いときは自動で長くなる（最長 Tuning.TRACK_HEADING_ACC_MAX_M）
            note = stringResource(R.string.track_distance_note, Tuning.TRACK_HEADING_ACC_MAX_M.toInt()),
            defaultText = "${def.trackDistanceM} m", changed = s.trackDistanceM != def.trackDistanceM,
        ) { d -> onProfile { it.copy(trackDistanceM = (it.trackDistanceM + d).coerceIn(NavSettings.TRACK_DISTANCE_M_RANGE)) } }
        else -> Unit
    }
}

/** その他 */
@Composable
private fun ItemScope.OtherItems() {
    when (key) {
        SettingKey.KEEP_SCREEN_ON -> Toggle(
            stringResource(R.string.keep_screen_on), s.keepScreenOn, default = def.keepScreenOn, changed = s.keepScreenOn != def.keepScreenOn,
        ) { v -> onChange { it.copy(keepScreenOn = v) } }
        // 選ぶと画面が作り直されて、すぐに切り替わる。「設定を初期値に戻す」では変えない（NavSettings の外）
        SettingKey.APP_LANGUAGE -> Choice(
            stringResource(R.string.app_language),
            listOf(
                stringResource(R.string.language_system) to LanguageMode.SYSTEM,
                stringResource(R.string.language_japanese) to LanguageMode.JAPANESE,
                stringResource(R.string.language_english) to LanguageMode.ENGLISH,
            ),
            env.language,
            default = LanguageMode.SYSTEM,
            changed = env.language != LanguageMode.SYSTEM,
            onSelect = env.onLanguage,
        )
        // 開発者モード（端末の設定で、設定ファイルには入れない。設定を変えた回数にも数えない）
        SettingKey.DEV_MODE -> Toggle(
            stringResource(R.string.dev_mode), env.devMode, note = stringResource(R.string.dev_mode_note), default = false, changed = env.devMode,
            onChange = env.onDevMode,
        )
        // 回数を 0 に戻す（開発者モードが ON のときだけ。確かめのあと、今の設定ファイルの回数を全部 0 にする）
        SettingKey.DEV_RESET_COUNTS -> if (env.devMode) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudButton(stringResource(R.string.dev_reset_counts), { env.onAskResetCounts() })
                    if (LocalNewMark.current) NewMark()
                }
                Text(stringResource(R.string.dev_reset_counts_note), style = HudText.noteSmall)
            }
        }
        // 版の覚え（開発者モードのときだけ。見るだけ）: 前に使っていた版・最後に起動した版
        SettingKey.DEV_VERSIONS -> if (env.devMode) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Label(stringResource(R.string.dev_versions), note = stringResource(R.string.dev_versions_note))
                val prev = when (env.versions.prevUsed) {
                    null -> stringResource(R.string.dev_versions_first)
                    VersionMemory.NONE -> stringResource(R.string.dev_versions_none)
                    else -> env.versions.prevUsed
                }
                Text(stringResource(R.string.dev_versions_prev, prev), style = HudText.mono14.copy(fontSize = 13.sp))
                Text(stringResource(R.string.dev_versions_last, env.versions.lastLaunched ?: stringResource(R.string.dev_versions_none)), style = HudText.mono14.copy(fontSize = 13.sp))
            }
        }
        else -> Unit
    }
}

/**
 * 決まった値から選ぶ項目の ＋ / −: 今の値（選べる値にないときは、それ以上で最初の値）から、d つ隣の値にする（端では止まる）。
 */
private fun <T : Comparable<T>> stepChoice(choices: List<T>, current: T, d: Int): T {
    val i = choices.indexOfFirst { it >= current }.let { if (it < 0) choices.lastIndex else it }
    return choices[(i + d).coerceIn(0, choices.lastIndex)]
}

/** 高度の表示の ON / OFF の項目: 名前・説明・値の読み方・書き方 */
private data class AltToggle(
    val label: Int,
    val note: Int,
    val get: (AltTapeConfig) -> Boolean,
    val set: (AltTapeConfig, Boolean) -> AltTapeConfig,
)
