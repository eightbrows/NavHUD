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
import io.github.eightbrows.navhud.core.nav.AltFill
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.settings.AglNegative
import io.github.eightbrows.navhud.core.settings.ColorTheme
import io.github.eightbrows.navhud.core.settings.HeadingMethod
import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.LaunchVersions
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.OwnshipPosition
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsFilter
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.TrackColor
import io.github.eightbrows.navhud.core.settings.VersionMemory
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.sound.WpSound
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
    /** 音の欄の試し聞き */
    val onPreviewSound: (WpSound) -> Unit,
) {
    /** 自動縮尺の 詳細の下限・広域の上限 [km] */
    val autoRangeKm: Pair<Double, Double> = RangeAuto.limitsKm(s.activePreset.rangeStepsKm, s.activePreset.autoMinRangeKm, s.activePreset.autoMaxRangeKm)

    /** 初期値から変えた項目（項目の印。絞り込みの「変えた項目」と同じ決まり） */
    val changed: Set<SettingKey> = SettingsFilter.changedItems(s, language, devMode)

    /** 項目の名前の横の、設定を変えた回数の文字（開発者モードのとき。0 なら null） */
    fun countLabel(item: String): String? = SettingsOutline.countLabel(devMode, files.counts[item] ?: 0)
}

/** 1 つの項目 key を描くときの、値と変え方 */
internal class ItemScope(val env: SettingsEnv, val key: SettingKey) {
    val s: NavSettings get() = env.s
    val def: NavSettings get() = env.def

    /** 初期値から変えているか（項目の名前の印） */
    val changed: Boolean get() = key in env.changed

    /** 値を変える */
    fun onChange(f: (NavSettings) -> NavSettings) = env.onItemChange(key.name, f)

    /** 今のプリセットの値を変える */
    fun onPreset(f: (PresetValues) -> PresetValues) = onChange { it.editPreset(f) }

    /** 表の 1 行の値を変える（回数は行ごとに数える。「MAP_TABLE.MOTORWAY」など） */
    fun onRowChange(row: String, f: (NavSettings) -> NavSettings) = env.onItemChange("${key.name}.$row", f)

    /** 表の 1 行の、設定を変えた回数の文字 */
    fun rowCount(row: String): String? = env.countLabel("${key.name}.$row")

    /** 項目の名前（SETTING_TITLES） */
    @Composable
    fun title(): String = stringResource(SETTING_TITLES.getValue(key))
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
        SettingKey.OWNSHIP_POSITION, SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE,
        SettingKey.ETA_FACTOR -> NumbersItems()
        SettingKey.PAN_RETURN, SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN,
        SettingKey.AUTO_MAX, SettingKey.AUTO_WIDEN, SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_SEC, SettingKey.AUTO_WIDEN_BACK_SEC,
        SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP,
        SettingKey.ZOOM_IN_RATIO -> RangeItems()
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
        SettingKey.AGL_NEGATIVE, SettingKey.ALT_OFFSET, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE,
        SettingKey.ALT_TAPE, SettingKey.ALT_TAPE_TAPE, SettingKey.ALT_TAPE_VS_BAR, SettingKey.ALT_TAPE_ARROW, SettingKey.ALT_TAPE_WP,
        SettingKey.ALT_TAPE_GROUND, SettingKey.ALT_TAPE_SEA, SettingKey.ALT_TAPE_WARN, SettingKey.ALT_TAPE_SCALE,
        SettingKey.ALT_TAPE_MIN_SPAN, SettingKey.ALT_TAPE_AUTO_SEC, SettingKey.ALT_TAPE_SPAN, SettingKey.ALT_TAPE_ARROW_SEC,
        SettingKey.ALT_TAPE_VS_FULL, SettingKey.ALT_TAPE_WARN_M -> AltItems()
        SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH, SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS, SettingKey.TRACK_WIDTH,
        SettingKey.TRAIL_COLOR, SettingKey.TRAIL_WIDTH -> TrackItems()
        SettingKey.SEEK_STEP_PRESS, SettingKey.SEEK_STEP_SEC -> ReplayItems()
        SettingKey.WP_SOUND, SettingKey.SOUND_VOLUME, SettingKey.SOUND_DUCK, SettingKey.SOUND_BACKGROUND,
        SettingKey.SOUND_SLOT_1, SettingKey.SOUND_SLOT_2, SettingKey.SOUND_SLOT_3, SettingKey.SOUND_SLOT_4, SettingKey.SOUND_SLOT_5,
        SettingKey.SOUND_SLOT_6, SettingKey.SOUND_SLOT_7, SettingKey.SOUND_SLOT_8, SettingKey.SOUND_SLOT_9,
        SettingKey.SOUND_SLOT_10, SettingKey.SOUND_LEAD_BLUETOOTH, SettingKey.SOUND_LEAD_SPEAKER, SettingKey.SOUND_TAIL -> SoundItems()
        SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2,
        SettingKey.UI_COLOR, SettingKey.MAP_COLOR, SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY,
        SettingKey.MAP_LINE_BRIGHTNESS, SettingKey.LANDMARK_BRIGHTNESS, SettingKey.RING_BRIGHTNESS,
        SettingKey.MAP_LINE_WIDTH, SettingKey.RING_LABEL_SIZE -> LookItems()
        SettingKey.MAX_GPS_ACC, SettingKey.NO_FIX_TIMEOUT, SettingKey.BACKGROUND_GPS, SettingKey.HEADING_METHOD, SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT,
        SettingKey.MAX_GPS_BEARING_ACC, SettingKey.TRACK_DISTANCE -> PositionItems()
        SettingKey.KEEP_SCREEN_ON, SettingKey.KEEP_SCREEN_AFTER, SettingKey.APP_LANGUAGE, SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS,
        SettingKey.DEV_VERSIONS -> OtherItems()
        SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES -> InfoItems()
        SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.AUTO_WIDEN_GROUP, SettingKey.PREDICT_RINGS_GROUP, SettingKey.ALT_TAPE_GROUP -> Unit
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
            title(),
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
            changed = changed,
        ) { v -> onChange { it.copy(ownshipPosition = v) } }
        // 数値の平均（自動車は GS 1 秒（今の点の速さ）・ETA 10 秒、歩行は 5 秒・60 秒）
        SettingKey.GS_AVERAGE -> Choice(
            title(),
            NavSettings.GS_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
            s.activePreset.gsAverageSec,
            note = stringResource(R.string.gs_average_note),
            default = def.activePreset.gsAverageSec,
            changed = changed,
        ) { v -> onPreset { it.copy(gsAverageSec = v) } }
        SettingKey.ETA_AVERAGE -> Choice(
            title(),
            NavSettings.ETA_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
            s.activePreset.etaAverageSec,
            note = stringResource(R.string.eta_average_note),
            default = def.activePreset.etaAverageSec,
            changed = changed,
        ) { v -> onPreset { it.copy(etaAverageSec = v) } }
        // 進み具合の係数（0.3〜1.0、0.05 刻み。自動車 0.6・歩行 0.8）: WP の ETA と予測の距離環に掛ける
        SettingKey.ETA_FACTOR -> Stepper(
            title(), factor(s.activePreset.etaFactor), note = stringResource(R.string.eta_factor_note),
            defaultText = factor(def.activePreset.etaFactor), changed = changed,
        ) { d -> onPreset { it.copy(etaFactor = stepChoice(NavSettings.ETA_FACTOR_CHOICES, NavSettings.etaFactorChoice(it.etaFactor) ?: it.etaFactor, d)) } }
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
            title(), seconds(s.panReturnSec), defaultText = seconds(def.panReturnSec), changed = changed,
        ) { d -> onChange { it.copy(panReturnSec = (it.panReturnSec + d * 5).coerceIn(NavSettings.PAN_RETURN_SEC_RANGE)) } }
        SettingKey.RANGE_STEPS -> RangeGrid(
            title(), stringResource(R.string.range_steps_note), RangeAuto.ALL_STEPS_KM,
            isOn = { km -> s.activePreset.rangeStepsKm.any { abs(it - km) < 1e-9 } }, isDefault = { km -> def.activePreset.rangeStepsKm.any { abs(it - km) < 1e-9 } },
            // 使う縮尺の初期値は短く（「全部」「25〜2.5k」）
            defaultText = SettingsOutline.rangeStepsSpan(def.activePreset.rangeStepsKm)?.let { (a, b) -> "${r1Label(a * 1000)}〜${r1Label(b * 1000)}" }
                ?: stringResource(R.string.range_steps_all),
            changed = changed,
        ) { km -> onPreset { it.copy(rangeStepsKm = SettingsOutline.toggleRangeStep(it.rangeStepsKm, km)) } }
        SettingKey.INITIAL_RANGE -> {
            val now = s.activePreset.rangeStepsKm.minByOrNull { abs(it - s.activePreset.initialRangeKm) }
            RangeGrid(
                title(), null, s.activePreset.rangeStepsKm,
                isOn = { it == now }, isDefault = { abs(it - def.activePreset.initialRangeKm) < 1e-9 },
                defaultText = r1Label(def.activePreset.initialRangeKm * 1000), changed = changed,
            ) { km -> onPreset { it.copy(initialRangeKm = km) } }
        }
        SettingKey.AUTO_ON_START -> Toggle(title(), s.activePreset.autoRange, default = def.activePreset.autoRange, changed = changed) { v ->
            onPreset { it.copy(autoRange = v) }
        }
        // 詳細の下限は使う段のうち広域の上限と同じか、それより詳細（少ないので、ほかの選ぶ項目と同じボタンの列）
        SettingKey.AUTO_MIN -> Choice(
            title(), s.activePreset.rangeStepsKm.filter { it <= hi }.map { r1Label(it * 1000) to it }, lo, default = def.activePreset.autoMinRangeKm,
            defaultText = r1Label(def.activePreset.autoMinRangeKm * 1000), changed = changed,
        ) { v -> onPreset { it.copy(autoMinRangeKm = v) } }
        // 広域の上限は詳細の下限から上（6 列のマス。選べない段のマスは空ける）
        SettingKey.AUTO_MAX -> RangeGrid(
            title(), stringResource(R.string.auto_max_note), s.activePreset.rangeStepsKm.filter { it >= lo },
            isOn = { it == hi }, isDefault = { abs(it - def.activePreset.autoMaxRangeKm) < 1e-9 },
            defaultText = r1Label(def.activePreset.autoMaxRangeKm * 1000), changed = changed,
        ) { km -> onPreset { it.copy(autoMaxRangeKm = km) } }
        // 巡航時の広域拡張の囲みの中: 広域を広げる速さ（5〜300 km/h の決まった値）・広げる段数（1〜3）・
        // 広げるまでの時間・戻すまでの時間（5〜60 秒、5 秒刻み）。OFF のとき薄くするのは SettingsScreen
        SettingKey.AUTO_WIDEN -> Toggle(
            title(), s.activePreset.autoWiden, note = stringResource(R.string.auto_widen_note), default = def.activePreset.autoWiden, changed = changed,
        ) { v -> onPreset { it.copy(autoWiden = v) } }
        SettingKey.AUTO_WIDEN_SPEED -> Stepper(
            title(), kmh(s.activePreset.autoWidenKmh), note = stringResource(R.string.auto_widen_speed_note),
            defaultText = kmh(def.activePreset.autoWidenKmh), changed = changed,
        ) { d -> onPreset { it.copy(autoWidenKmh = stepChoice(NavSettings.AUTO_WIDEN_KMH_CHOICES, it.autoWidenKmh, d)) } }
        SettingKey.AUTO_WIDEN_STEPS -> Choice(
            title(), NavSettings.AUTO_WIDEN_STEPS_CHOICES.map { stringResource(R.string.auto_widen_steps_value, it) to it }, s.activePreset.autoWidenSteps,
            note = stringResource(R.string.auto_widen_steps_note), default = def.activePreset.autoWidenSteps, changed = changed,
        ) { v -> onPreset { it.copy(autoWidenSteps = v) } }
        SettingKey.AUTO_WIDEN_SEC -> Stepper(
            title(), seconds(s.activePreset.autoWidenSec), note = stringResource(R.string.auto_widen_sec_note),
            defaultText = seconds(def.activePreset.autoWidenSec), changed = changed,
        ) { d -> onPreset { it.copy(autoWidenSec = stepWidenSec(it.autoWidenSec, d)) } }
        SettingKey.AUTO_WIDEN_BACK_SEC -> Stepper(
            title(), seconds(s.activePreset.autoWidenBackSec), note = stringResource(R.string.auto_widen_back_sec_note, Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC),
            defaultText = seconds(def.activePreset.autoWidenBackSec), changed = changed,
        ) { d -> onPreset { it.copy(autoWidenBackSec = stepWidenSec(it.autoWidenBackSec, d)) } }
        SettingKey.ZOOM_IN_DELAY -> Stepper(
            title(), seconds(s.activePreset.autoRangeZoomInDelaySec),
            note = stringResource(R.string.zoom_in_delay_note), defaultText = seconds(def.activePreset.autoRangeZoomInDelaySec),
            changed = changed,
        ) { d -> onPreset { it.copy(autoRangeZoomInDelaySec = (it.autoRangeZoomInDelaySec + d).coerceIn(NavSettings.AUTO_RANGE_ZOOM_IN_DELAY_SEC_RANGE)) } }
        // 決まった値から選ぶ: 0 / 5 / 10 / 15 / 20 / 30 / 60 秒
        SettingKey.HOLD_AFTER_WP -> Stepper(
            title(), seconds(s.activePreset.autoHoldAfterWpSec), defaultText = seconds(def.activePreset.autoHoldAfterWpSec),
            changed = changed,
        ) { d -> onPreset { it.copy(autoHoldAfterWpSec = stepChoice(NavSettings.AUTO_HOLD_AFTER_WP_CHOICES_SEC, it.autoHoldAfterWpSec, d)) } }
        SettingKey.ZOOM_IN_RATIO -> Stepper(
            title(), stringResource(R.string.zoom_in_ratio_value, "%.1f".format(Locale.US, s.activePreset.autoZoomInDistRatio)),
            note = stringResource(R.string.zoom_in_ratio_note),
            defaultText = stringResource(R.string.zoom_in_ratio_value, "%.1f".format(Locale.US, def.activePreset.autoZoomInDistRatio)),
            changed = changed,
        ) { d ->
            onPreset {
                val c = NavSettings.AUTO_ZOOM_IN_DIST_RATIO_CHOICES
                val i = c.indexOfFirst { v -> abs(v - it.autoZoomInDistRatio) < 1e-9 }.coerceAtLeast(0)
                it.copy(autoZoomInDistRatio = c[(i + d).coerceIn(0, c.lastIndex)])
            }
        }
        else -> Unit
    }
}

/** 再生: シークバーの長押しからのコマ送り */
@Composable
private fun ItemScope.ReplayItems() {
    when (key) {
        SettingKey.SEEK_STEP_PRESS -> Choice(
            title(), NavSettings.SEEK_STEP_PRESS_CHOICES_MS.map { secondsOf(it) to it }, s.seekStepPressMs,
            note = stringResource(R.string.seek_step_press_note), default = def.seekStepPressMs, changed = changed,
        ) { v -> onChange { it.copy(seekStepPressMs = v) } }
        SettingKey.SEEK_STEP_SEC -> Choice(
            title(), NavSettings.SEEK_STEP_CHOICES_SEC.map { seconds(it) to it }, s.seekStepSec,
            note = stringResource(R.string.seek_step_sec_note), default = def.seekStepSec, changed = changed,
        ) { v -> onChange { it.copy(seekStepSec = v) } }
        else -> Unit
    }
}

/** 地図: 項目ごとの「どの縮尺まで描くか」の表と、まとめて消すスイッチ */
@Composable
private fun ItemScope.MapItems() {
    when (key) {
        SettingKey.BASE_MAP -> Toggle(title(), s.baseMap, default = def.baseMap, changed = changed) { v ->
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
            title(), count(s.wpButtonsMax), defaultText = count(def.wpButtonsMax), changed = changed,
        ) { d -> onChange { it.copy(wpButtonsMax = (it.wpButtonsMax + d).coerceIn(NavSettings.WP_BUTTONS_MAX_RANGE)) } }
        SettingKey.HUD_WP_COUNT -> Stepper(
            title(), count(s.hudWpCount), defaultText = count(def.hudWpCount), changed = changed,
        ) { d -> onChange { it.copy(hudWpCount = (it.hudWpCount + d).coerceIn(NavSettings.HUD_WP_COUNT_RANGE)) } }
        // WP の環（初期値 OFF）: OFF / 自機中心 / WP 中心 / 中点中心。予測の距離環の囲みの外（全体によらず効く）
        SettingKey.WP_RING -> Choice(
            title(),
            listOf(
                stringResource(R.string.wp_ring_off) to WpRingMode.OFF,
                stringResource(R.string.wp_ring_own) to WpRingMode.OWN,
                stringResource(R.string.wp_ring_wp) to WpRingMode.WP,
                stringResource(R.string.wp_ring_mid) to WpRingMode.MID,
            ),
            s.activePreset.wpRing,
            note = stringResource(R.string.wp_ring_note),
            default = def.activePreset.wpRing,
            changed = changed,
        ) { v -> onPreset { it.copy(wpRing = v) } }
        else -> Unit
    }
}

/** 到達の判定 */
@Composable
private fun ItemScope.ReachItems() {
    when (key) {
        SettingKey.ARRIVAL_RADIUS -> Choice(
            title(),
            NavSettings.REACH_RADIUS_CHOICES_M.map { "%.0f".format(Locale.US, it) to it },
            s.activePreset.reachRadiusM,
            default = def.activePreset.reachRadiusM,
            changed = changed,
        ) { v -> onPreset { it.copy(reachRadiusM = v) } }
        SettingKey.SIDE_PASS -> Toggle(
            title(), s.activePreset.sidePass, note = stringResource(R.string.side_pass_note), default = def.activePreset.sidePass, changed = changed,
        ) { v -> onPreset { it.copy(sidePass = v) } }
        SettingKey.SIDE_PASS_MAX -> Stepper(
            title(),
            stringResource(R.string.within_meters, "%.0f".format(Locale.US, s.activePreset.sidePassMaxM)),
            defaultText = stringResource(R.string.within_meters, "%.0f".format(Locale.US, def.activePreset.sidePassMaxM)),
            changed = changed,
        ) { d -> onPreset { it.copy(sidePassMaxM = (it.sidePassMaxM + d * 10).coerceIn(NavSettings.SIDE_PASS_MAX_M_RANGE)) } }
        SettingKey.SIDE_PASS_DEPART -> Stepper(
            title(), "+%.0f".format(Locale.US, s.activePreset.sidePassDepartM),
            defaultText = "+%.0f".format(Locale.US, def.activePreset.sidePassDepartM), changed = changed,
        ) { d -> onPreset { it.copy(sidePassDepartM = (it.sidePassDepartM + d * 5).coerceIn(NavSettings.SIDE_PASS_DEPART_M_RANGE)) } }
        // 真横通過: 判定を始める速さ（km/h の整数、1 km/h 刻み）
        SettingKey.SIDE_PASS_MIN_SPEED -> Stepper(
            title(), kmh(s.activePreset.sidePassMinKmh),
            note = stringResource(R.string.side_pass_min_speed_note), defaultText = kmh(def.activePreset.sidePassMinKmh), changed = changed,
        ) { d -> onPreset { it.copy(sidePassMinKmh = (it.sidePassMinKmh + d).coerceIn(NavSettings.SIDE_PASS_MIN_SPEED_KMH_RANGE)) } }
        SettingKey.PASS_DETECTION -> Toggle(
            title(), s.activePreset.passDetection, note = stringResource(R.string.pass_detection_note), default = def.activePreset.passDetection,
            changed = changed,
        ) { v -> onPreset { it.copy(passDetection = v) } }
        SettingKey.PASS_MAX -> Stepper(
            title(), "%.0f".format(Locale.US, s.activePreset.passMaxApproachM), defaultText = meters(def.activePreset.passMaxApproachM),
            changed = changed,
        ) { d -> onPreset { it.copy(passMaxApproachM = (it.passMaxApproachM + d * 50).coerceIn(NavSettings.PASS_MAX_APPROACH_M_RANGE)) } }
        SettingKey.PASS_DEPART -> Stepper(
            title(), "+%.0f".format(Locale.US, s.activePreset.passDepartM), defaultText = "+%.0f".format(Locale.US, def.activePreset.passDepartM),
            changed = changed,
        ) { d -> onPreset { it.copy(passDepartM = (it.passDepartM + d * 10).coerceIn(NavSettings.PASS_DEPART_M_RANGE)) } }
        SettingKey.PASS_HOLD -> Stepper(
            title(), seconds(s.activePreset.passHoldSec), defaultText = seconds(def.activePreset.passHoldSec), changed = changed,
        ) { d -> onPreset { it.copy(passHoldSec = (it.passHoldSec + d).coerceIn(NavSettings.PASS_HOLD_SEC_RANGE)) } }
        else -> Unit
    }
}

/** 予測の距離環の囲みの中 */
@Composable
private fun ItemScope.PredictRingsItems() {
    when (key) {
        // 予測の距離環: 全体の ON / OFF（初期値はどのプリセットも OFF）。OFF のときも 5 本の枠は変えられる（薄く出す）
        SettingKey.PREDICT_RINGS -> Toggle(
            title(), s.activePreset.predictRings, note = stringResource(R.string.predict_rings_note),
            default = def.activePreset.predictRings, changed = changed,
        ) { v -> onPreset { it.copy(predictRings = v) } }
        // 予測の距離環の形: 時間の環（初期値）/ 距離環に分
        SettingKey.PREDICT_RING_STYLE -> Choice(
            title(),
            listOf(
                stringResource(R.string.predict_ring_style_time) to PredictRingStyle.TIME,
                stringResource(R.string.predict_ring_style_on_range) to PredictRingStyle.ON_RANGE,
            ),
            s.activePreset.predictRingStyle,
            note = stringResource(R.string.predict_ring_style_note),
            default = def.activePreset.predictRingStyle,
            changed = changed,
        ) { v -> onPreset { it.copy(predictRingStyle = v) } }
        // 予測の距離環の文字の大きさ: 80〜150%、10% 刻み（初期値 100%）
        SettingKey.PREDICT_TEXT_SIZE -> Stepper(
            title(), pct(s.activePreset.predictTextPct), note = stringResource(R.string.predict_text_size_note),
            defaultText = pct(def.activePreset.predictTextPct), changed = changed,
        ) { d -> onPreset { it.copy(predictTextPct = stepChoice(NavSettings.PREDICT_TEXT_CHOICES_PCT, it.predictTextPct, d)) } }
        // 画面に 1 本残す環（初期値 ON）
        SettingKey.PREDICT_KEEP_RING -> Toggle(
            title(), s.activePreset.predictKeepRing, note = stringResource(R.string.predict_keep_ring_note),
            default = def.activePreset.predictKeepRing, changed = changed,
        ) { v -> onPreset { it.copy(predictKeepRing = v) } }
        // 予測の距離環の 1〜10 本目: ON / OFF と何分後か（PredictRings.MIN_CHOICES）
        SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
        SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10 -> {
            val i = SettingsOutline.PREDICT_RING_SLOT_ITEMS.indexOf(key)
            val now = s.activePreset.predictRingSlots[i]
            val d0 = def.activePreset.predictRingSlots[i]
            fun set(f: (PredictRing) -> PredictRing) = onPreset { p -> p.copy(predictRingSlots = p.predictRingSlots.mapIndexed { k, r -> if (k == i) f(r) else r }) }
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

/** 高度の表示（囲みの中も） */
@Composable
private fun ItemScope.AltItems() {
    when (key) {
        // 地上高の負の値: 0 にする（初期値）/ 負のまま出す（警告の色）
        SettingKey.AGL_NEGATIVE -> Choice(
            title(),
            listOf(stringResource(R.string.agl_negative_zero) to AglNegative.ZERO, stringResource(R.string.agl_negative_show) to AglNegative.SHOW),
            s.aglNegative,
            note = stringResource(R.string.agl_negative_note),
            default = def.aglNegative,
            changed = changed,
        ) { v -> onChange { it.copy(aglNegative = v) } }
        SettingKey.ALT_OFFSET -> Stepper(
            title(), "%.0f".format(Locale.US, s.altOffsetM),
            note = stringResource(R.string.alt_offset_note), defaultText = meters(def.altOffsetM), changed = changed,
        ) { d -> onChange { it.copy(altOffsetM = (it.altOffsetM + d).coerceIn(NavSettings.ALT_OFFSET_M_RANGE)) } }
        // 高度のテープの塗りの濃さ（共通の値。ボタンの不透明度と同じ並び。初期値 100% は不透明。% がそのまま不透明度）
        SettingKey.ALT_FILL -> Choice(
            title(), percentChoices(AltFill.CHOICES_PCT), s.altFillPct,
            note = stringResource(R.string.alt_fill_note), default = def.altFillPct, changed = changed,
        ) { v -> onChange { it.copy(altFillPct = v) } }
        // 高度のテープの目盛りの数字・印の文字の大きさ（共通の値。80〜150%、10% 刻み。初期値 130%・100%。中央の枠には効かない）
        SettingKey.ALT_LABEL_SIZE -> Stepper(
            title(), pct(s.altLabelPct), note = stringResource(R.string.alt_label_size_note),
            defaultText = pct(def.altLabelPct), changed = changed,
        ) { d -> onChange { it.copy(altLabelPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altLabelPct, d)) } }
        SettingKey.ALT_MARK_SIZE -> Stepper(
            title(), pct(s.altMarkPct), note = stringResource(R.string.alt_mark_size_note),
            defaultText = pct(def.altMarkPct), changed = changed,
        ) { d -> onChange { it.copy(altMarkPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altMarkPct, d)) } }
        SettingKey.ALT_TAPE, SettingKey.ALT_TAPE_TAPE, SettingKey.ALT_TAPE_VS_BAR, SettingKey.ALT_TAPE_ARROW, SettingKey.ALT_TAPE_WP,
        SettingKey.ALT_TAPE_GROUND, SettingKey.ALT_TAPE_SEA, SettingKey.ALT_TAPE_WARN -> {
            val c = s.activePreset.altTape
            val d0 = def.activePreset.altTape
            val (note, get, set) = when (key) {
                SettingKey.ALT_TAPE -> AltToggle(R.string.alt_tape_note, { it.on }) { t, v -> t.copy(on = v) }
                SettingKey.ALT_TAPE_TAPE -> AltToggle(R.string.alt_tape_tape_note, { it.tape }) { t, v -> t.copy(tape = v) }
                SettingKey.ALT_TAPE_VS_BAR -> AltToggle(R.string.alt_tape_vs_bar_note, { it.vsBar }) { t, v -> t.copy(vsBar = v) }
                SettingKey.ALT_TAPE_ARROW -> AltToggle(R.string.alt_tape_arrow_note, { it.arrow }) { t, v -> t.copy(arrow = v) }
                SettingKey.ALT_TAPE_WP -> AltToggle(R.string.alt_tape_wp_note, { it.wpMark }) { t, v -> t.copy(wpMark = v) }
                SettingKey.ALT_TAPE_GROUND -> AltToggle(R.string.alt_tape_ground_note, { it.ground }) { t, v -> t.copy(ground = v) }
                SettingKey.ALT_TAPE_SEA -> AltToggle(R.string.alt_tape_sea_note, { it.sea }) { t, v -> t.copy(sea = v) }
                else -> AltToggle(R.string.alt_tape_warn_note, { it.warn }) { t, v -> t.copy(warn = v) }
            }
            Toggle(title(), get(c), note = stringResource(note), default = get(d0), changed = changed) { v ->
                onPreset { it.copy(altTape = set(it.altTape, v)) }
            }
        }
        // 目盛り: 自動（初期値）/ 手動
        SettingKey.ALT_TAPE_SCALE -> Choice(
            title(),
            listOf(stringResource(R.string.alt_tape_scale_auto) to true, stringResource(R.string.alt_tape_scale_manual) to false),
            s.activePreset.altTape.auto,
            note = stringResource(R.string.alt_tape_scale_note, Tuning.ALT_TAPE_SHRINK_HOLD_SEC),
            default = def.activePreset.altTape.auto,
            changed = changed,
        ) { v -> onPreset { it.copy(altTape = it.altTape.copy(auto = v)) } }
        // 最小の幅・手動の幅: 20・50・100・200・500・1000・2000・5000 m（テープ全体の幅）
        SettingKey.ALT_TAPE_MIN_SPAN -> Stepper(
            title(), "${s.activePreset.altTape.minSpanM} m", note = stringResource(R.string.alt_tape_min_span_note),
            defaultText = "${def.activePreset.altTape.minSpanM} m", changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(minSpanM = stepChoice(AltTape.SPAN_CHOICES_M, it.altTape.minSpanM, d))) } }
        SettingKey.ALT_TAPE_AUTO_SEC -> Stepper(
            title(), seconds(s.activePreset.altTape.autoSec), note = stringResource(R.string.alt_tape_auto_sec_note),
            defaultText = seconds(def.activePreset.altTape.autoSec), changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(autoSec = stepChoice(AltTape.AUTO_SEC_CHOICES, it.altTape.autoSec, d))) } }
        SettingKey.ALT_TAPE_SPAN -> Stepper(
            title(), "${s.activePreset.altTape.spanM} m", note = stringResource(R.string.alt_tape_span_note),
            defaultText = "${def.activePreset.altTape.spanM} m", changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(spanM = stepChoice(AltTape.MANUAL_SPAN_CHOICES_M, it.altTape.spanM, d))) } }
        // 矢印の秒数: 5〜30 秒、5 秒刻み
        SettingKey.ALT_TAPE_ARROW_SEC -> Stepper(
            title(), seconds(s.activePreset.altTape.arrowSec), note = stringResource(R.string.alt_tape_arrow_sec_note),
            defaultText = seconds(def.activePreset.altTape.arrowSec), changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(arrowSec = stepChoice(AltTape.ARROW_SEC_CHOICES, it.altTape.arrowSec, d))) } }
        // V/S の振れ幅: 0.2〜20 m/s
        SettingKey.ALT_TAPE_VS_FULL -> Stepper(
            title(), mps(s.activePreset.altTape.vsFullMps), note = stringResource(R.string.alt_tape_vs_full_note),
            defaultText = mps(def.activePreset.altTape.vsFullMps), changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(vsFullMps = stepChoice(AltTape.VS_FULL_CHOICES_MPS, it.altTape.vsFullMps, d))) } }
        // 警告の高さ: 10〜500 m
        SettingKey.ALT_TAPE_WARN_M -> Stepper(
            title(), "${s.activePreset.altTape.warnM} m", note = stringResource(R.string.alt_tape_warn_m_note),
            defaultText = "${def.activePreset.altTape.warnM} m", changed = changed,
        ) { d -> onPreset { it.copy(altTape = it.altTape.copy(warnM = stepChoice(AltTape.WARN_CHOICES_M, it.altTape.warnM, d))) } }
        else -> Unit
    }
}

/** 軌跡 */
@Composable
private fun ItemScope.TrackItems() {
    when (key) {
        // 軌跡の点の間隔: 2 / 3 / 5 / 10 / 20 m
        SettingKey.TRACK_STEP -> Choice(
            title(),
            NavSettings.TRACK_STEP_CHOICES_M.map { "$it m" to it },
            s.activePreset.trackStepM,
            note = stringResource(R.string.track_step_note),
            default = def.activePreset.trackStepM,
            changed = changed,
        ) { v -> onPreset { it.copy(trackStepM = v) } }
        // 軌跡のなめらかさ: なし / 2 / 3 / 4 m
        SettingKey.TRACK_SMOOTH -> Choice(
            title(),
            NavSettings.TRACK_SMOOTH_CHOICES_M.map { (if (it == 0) stringResource(R.string.track_smooth_off) else "$it m") to it },
            s.activePreset.trackSmoothM,
            note = stringResource(R.string.track_smooth_note),
            default = def.activePreset.trackSmoothM,
            changed = changed,
        ) { v -> onPreset { it.copy(trackSmoothM = v) } }
        // 読み込んだ軌跡の色・明るさ・太さ、通った跡の色・太さ。色は 2 つとも同じ一覧
        SettingKey.TRACK_COLOR -> Choice(
            title(), trackColorChoices(), s.trackColor, note = stringResource(R.string.track_color_note), default = def.trackColor, changed = changed,
        ) { v -> onChange { it.copy(trackColor = v) } }
        SettingKey.TRACK_BRIGHTNESS -> Choice(
            title(), percentChoices(NavSettings.TRACK_BRIGHTNESS_CHOICES_PCT), s.trackBrightnessPct, default = def.trackBrightnessPct,
            changed = changed,
        ) { v -> onChange { it.copy(trackBrightnessPct = v) } }
        SettingKey.TRACK_WIDTH -> Choice(
            title(), trackWidthChoices(), s.trackWidthPct, note = stringResource(R.string.track_width_note), default = def.trackWidthPct, changed = changed,
        ) { v -> onChange { it.copy(trackWidthPct = v) } }
        SettingKey.TRAIL_COLOR -> Choice(
            title(), trackColorChoices(), s.trailColor, note = stringResource(R.string.trail_color_note), default = def.trailColor, changed = changed,
        ) { v -> onChange { it.copy(trailColor = v) } }
        SettingKey.TRAIL_WIDTH -> Choice(
            title(), trackWidthChoices(), s.trailWidthPct, note = stringResource(R.string.trail_width_note), default = def.trailWidthPct, changed = changed,
        ) { v -> onChange { it.copy(trailWidthPct = v) } }
        else -> Unit
    }
}

/**
 * 軌跡の線の色の一覧（読み込んだ軌跡と通った跡で同じ）: 地図の色（薄い）・白・黄・シアン・緑・琥珀・オレンジ・青・ラベンダー
 * （TrackColor の並び）
 */
@Composable
private fun trackColorChoices(): List<Pair<String, TrackColor>> = TrackColor.entries.map { c ->
    stringResource(
        when (c) {
            TrackColor.MAP -> R.string.color_map_dim
            TrackColor.WHITE -> R.string.color_white
            TrackColor.YELLOW -> R.string.color_yellow
            TrackColor.CYAN -> R.string.color_cyan
            TrackColor.GREEN -> R.string.color_green
            TrackColor.AMBER -> R.string.color_amber
            TrackColor.ORANGE -> R.string.color_orange
            TrackColor.BLUE -> R.string.color_blue
            TrackColor.LAVENDER -> R.string.color_lavender
        },
    ) to c
}

/** 軌跡の線の太さの一覧（細い / ふつう / 太い / とても太い = 70 / 100 / 150 / 200 %。読み込んだ軌跡と通った跡で同じ） */
@Composable
private fun trackWidthChoices(): List<Pair<String, Int>> = NavSettings.TRACK_WIDTH_CHOICES_PCT.zip(
    listOf(R.string.track_width_thin, R.string.track_width_normal, R.string.track_width_thick, R.string.track_width_thicker),
).map { (pct, label) -> stringResource(label) to pct }

/** 見え方 */
@Composable
private fun ItemScope.LookItems() {
    when (key) {
        // 画面の明るさ 1・2（数値の欄のタップで切り替える。使っている方を変えると、すぐ画面の明るさになる）
        SettingKey.SCREEN_BRIGHTNESS_1 -> Choice(
            title(), NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT.map { brightnessValue(it) to it }, s.screenBrightness1Pct,
            note = stringResource(R.string.brightness_1_note), default = def.screenBrightness1Pct, changed = changed,
        ) { v -> onChange { it.copy(screenBrightness1Pct = v) } }
        SettingKey.SCREEN_BRIGHTNESS_2 -> Choice(
            title(), NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT.map { brightnessValue(it) to it }, s.screenBrightness2Pct,
            note = stringResource(R.string.brightness_2_note), default = def.screenBrightness2Pct, changed = changed,
        ) { v -> onChange { it.copy(screenBrightness2Pct = v) } }
        SettingKey.UI_COLOR -> Choice(
            title(), env.colors, s.uiTheme, note = stringResource(R.string.ui_color_note), default = def.uiTheme, changed = changed,
        ) { v -> onChange { it.copy(uiTheme = v) } }
        SettingKey.MAP_COLOR -> Choice(
            title(), env.colors, s.mapTheme, note = stringResource(R.string.map_color_note), default = def.mapTheme, changed = changed,
        ) { v -> onChange { it.copy(mapTheme = v) } }
        SettingKey.BUTTON_OPACITY -> Choice(
            title(), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.buttonOpacityPct, default = def.buttonOpacityPct,
            changed = changed,
        ) { v -> onChange { it.copy(buttonOpacityPct = v) } }
        SettingKey.NUMBERS_OPACITY -> Choice(
            title(), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.numbersOpacityPct,
            note = stringResource(R.string.numbers_opacity_note), default = def.numbersOpacityPct, changed = changed,
        ) { v -> onChange { it.copy(numbersOpacityPct = v) } }
        SettingKey.MAP_LINE_BRIGHTNESS -> Choice(
            title(), LINE_LEVELS, s.mapLineBrightness, enabled = s.baseMap, default = def.mapLineBrightness,
            changed = changed,
        ) { v -> onChange { it.copy(mapLineBrightness = v) } }
        SettingKey.LANDMARK_BRIGHTNESS -> Choice(
            title(), LINE_LEVELS, s.landmarkBrightness, default = def.landmarkBrightness,
            changed = changed,
        ) { v -> onChange { it.copy(landmarkBrightness = v) } }
        // 距離環の明るさ [%]。距離環の線だけ
        SettingKey.RING_BRIGHTNESS -> Choice(
            title(), percentChoices(NavSettings.RING_BRIGHTNESS_CHOICES_PCT), s.ringBrightnessPct, default = def.ringBrightnessPct,
            changed = changed,
        ) { v -> onChange { it.copy(ringBrightnessPct = v) } }
        SettingKey.MAP_LINE_WIDTH -> Choice(
            title(), LINE_LEVELS, s.mapLineWidth, enabled = s.baseMap, default = def.mapLineWidth, changed = changed,
        ) { v -> onChange { it.copy(mapLineWidth = v) } }
        SettingKey.RING_LABEL_SIZE -> Choice(
            title(), percentChoices(NavSettings.RING_LABEL_SCALE_CHOICES_PCT), s.ringLabelScalePct, default = def.ringLabelScalePct,
            changed = changed,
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
            title(), meters(s.maxGpsAccM),
            note = stringResource(R.string.max_gps_acc_note), defaultText = meters(def.maxGpsAccM), changed = changed,
        ) { d -> onChange { it.copy(maxGpsAccM = stepChoice(NavSettings.MAX_GPS_ACC_CHOICES_M, it.maxGpsAccM, d)) } }
        // 決まった値から選ぶ: 3 / 5 / 10 / 15 / 20 / 30 / 60 / 120 秒
        // 裏に回ったあとも位置を取る時間: しない / 1 分 / 2 分 / 5 分 / 10 分
        SettingKey.BACKGROUND_GPS -> Choice(
            title(),
            NavSettings.BACKGROUND_GPS_CHOICES_SEC.map {
                when (it) {
                    0 -> stringResource(R.string.background_gps_off)
                    NavSettings.BACKGROUND_GPS_UNLIMITED -> stringResource(R.string.background_gps_unlimited)
                    else -> minutes(it / 60)
                } to it
            },
            s.backgroundGpsSec,
            note = stringResource(R.string.background_gps_note),
            default = def.backgroundGpsSec,
            changed = changed,
        ) { v -> onChange { it.copy(backgroundGpsSec = v) } }
        SettingKey.NO_FIX_TIMEOUT -> Stepper(
            title(), seconds(s.noFixTimeoutSec),
            note = stringResource(R.string.no_fix_timeout_note), defaultText = seconds(def.noFixTimeoutSec), changed = changed,
        ) { d -> onChange { it.copy(noFixTimeoutSec = stepChoice(NavSettings.NO_FIX_TIMEOUT_CHOICES_SEC, it.noFixTimeoutSec, d)) } }
        // 方位の出し方: GPS / GPS＋位置
        SettingKey.HEADING_METHOD -> Choice(
            title(),
            listOf(
                "GPS" to HeadingMethod.GPS,
                stringResource(R.string.heading_method_gps_track) to HeadingMethod.GPS_TRACK,
                // 位置だけ
                stringResource(R.string.heading_method_track_only) to HeadingMethod.TRACK_ONLY,
            ),
            s.activePreset.headingMethod,
            note = stringResource(R.string.heading_method_note),
            default = def.activePreset.headingMethod,
            changed = changed,
        ) { v -> onPreset { it.copy(headingMethod = v) } }
        // 方位を止める・戻す速度: km/h の整数（1〜36）、1 km/h 刻み。戻す速度は止める速度より 2 km/h 以上大きい（NavSettings.holdSpeedsKmh）
        SettingKey.HOLD_ENTER -> {
            val now = s.activePreset.holdEnterKmh
            val d0 = def.activePreset.holdEnterKmh
            Stepper(title(), kmh(now), note = stringResource(R.string.hold_enter_note), defaultText = kmh(d0), changed = changed) { d ->
                onPreset {
                    val (enter, exit) = NavSettings.holdSpeedsKmh(it.holdEnterKmh + d, it.holdExitKmh)
                    it.copy(holdEnterKmh = enter, holdExitKmh = exit)
                }
            }
        }
        SettingKey.HOLD_EXIT -> {
            val now = s.activePreset.holdExitKmh
            val d0 = def.activePreset.holdExitKmh
            Stepper(title(), kmh(now), note = stringResource(R.string.hold_exit_note), defaultText = kmh(d0), changed = changed) { d ->
                // 戻す速度は止める速度 + 2 より下げない（止める速度は動かさない）
                onPreset {
                    val (_, exit) = NavSettings.holdSpeedsKmh(it.holdEnterKmh, it.holdExitKmh + d)
                    it.copy(holdExitKmh = exit)
                }
            }
        }
        // 方位精度の上限（移動のプリセットの値。5° 刻み）
        SettingKey.MAX_GPS_BEARING_ACC -> Stepper(
            title(), deg(s.activePreset.maxBearingAccDeg),
            note = stringResource(R.string.max_gps_bearing_acc_note),
            defaultText = deg(def.activePreset.maxBearingAccDeg), changed = changed,
        ) { d -> onPreset { it.copy(maxBearingAccDeg = (it.maxBearingAccDeg + d * 5).coerceIn(NavSettings.MAX_GPS_BEARING_ACC_DEG_RANGE)) } }
        // 位置から求める向きの距離（3〜20 m、1 m 刻み）
        SettingKey.TRACK_DISTANCE -> Stepper(
            title(), "${s.activePreset.trackDistanceM} m",
            // 精度が悪いときは自動で長くなる（最長 Tuning.TRACK_HEADING_ACC_MAX_M）
            note = stringResource(R.string.track_distance_note, Tuning.TRACK_HEADING_ACC_MAX_M.toInt()),
            defaultText = "${def.activePreset.trackDistanceM} m", changed = changed,
        ) { d -> onPreset { it.copy(trackDistanceM = (it.trackDistanceM + d).coerceIn(NavSettings.TRACK_DISTANCE_M_RANGE)) } }
        else -> Unit
    }
}

/** その他 */
@Composable
private fun ItemScope.OtherItems() {
    when (key) {
        SettingKey.KEEP_SCREEN_ON -> Toggle(
            title(), s.keepScreenOn, default = def.keepScreenOn, changed = changed,
        ) { v -> onChange { it.copy(keepScreenOn = v) } }
        // 止めた後も点けておく時間: すぐ / 1 / 2 / 5 / 10 / 30 分。画面常時点灯が OFF なら効かないので薄く出す
        SettingKey.KEEP_SCREEN_AFTER -> Choice(
            title(),
            NavSettings.KEEP_SCREEN_AFTER_CHOICES_MIN.map { (if (it == 0) stringResource(R.string.keep_screen_after_now) else minutes(it)) to it },
            s.keepScreenAfterMin,
            note = stringResource(R.string.keep_screen_after_note),
            enabled = s.keepScreenOn,
            default = def.keepScreenAfterMin,
            changed = changed,
        ) { v -> onChange { it.copy(keepScreenAfterMin = v) } }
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
            changed = changed,
            onSelect = env.onLanguage,
        )
        // 開発者モード（端末の設定で、設定ファイルには入れない。設定を変えた回数にも数えない）
        SettingKey.DEV_MODE -> Toggle(
            stringResource(R.string.dev_mode), env.devMode, note = stringResource(R.string.dev_mode_note), default = false, changed = changed,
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

/** 広げるまでの時間・戻すまでの時間の ＋ / −（5 秒ずつ、5〜60 秒で止まる） */
private fun stepWidenSec(sec: Int, d: Int): Int = (sec + d * NavSettings.AUTO_WIDEN_SEC_STEP).coerceIn(NavSettings.AUTO_WIDEN_SEC_RANGE)

/** 高度の表示の ON / OFF の項目: 説明・値の読み方・書き方（名前は SETTING_TITLES） */
private data class AltToggle(
    val note: Int,
    val get: (AltTapeConfig) -> Boolean,
    val set: (AltTapeConfig, Boolean) -> AltTapeConfig,
)
