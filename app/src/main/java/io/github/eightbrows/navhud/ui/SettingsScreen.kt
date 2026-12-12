package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import io.github.eightbrows.navhud.core.nav.resetAllConfirm
import io.github.eightbrows.navhud.core.nav.copyConfirm
import io.github.eightbrows.navhud.core.nav.commonChangedCount
import io.github.eightbrows.navhud.core.nav.bandResetConfirm
import io.github.eightbrows.navhud.core.nav.ConfirmKind
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import io.github.eightbrows.navhud.core.nav.resetPreset
import io.github.eightbrows.navhud.core.nav.resetCustom
import io.github.eightbrows.navhud.core.nav.defaultsForDisplay
import io.github.eightbrows.navhud.core.nav.copyToCustom
import io.github.eightbrows.navhud.core.nav.changedCount
import io.github.eightbrows.navhud.core.nav.baseOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.AglNegative
import io.github.eightbrows.navhud.core.nav.ColorTheme
import io.github.eightbrows.navhud.core.nav.HeadingMethod
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.LanguageMode
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.nav.OwnshipPosition
import io.github.eightbrows.navhud.core.nav.ProfileSize
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.ReachProfile
import io.github.eightbrows.navhud.core.nav.TrackColor
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.nav.customIndex
import io.github.eightbrows.navhud.core.nav.editReach
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudFormat
import io.github.eightbrows.navhud.core.view.SettingKey
import io.github.eightbrows.navhud.core.view.SettingsGroupId
import io.github.eightbrows.navhud.core.view.SettingsOutline
import io.github.eightbrows.navhud.core.view.SettingsSectionId
import io.github.eightbrows.navhud.core.view.SettingsFilter
import io.github.eightbrows.navhud.core.view.SettingsSectionDef
import io.github.eightbrows.navhud.core.view.SettingsSelection
import androidx.compose.runtime.rememberUpdatedState
import io.github.eightbrows.navhud.core.view.SettingsState
import io.github.eightbrows.navhud.core.view.SettingsTag
import io.github.eightbrows.navhud.core.view.SettingsView
import io.github.eightbrows.navhud.core.io.LaunchVersions
import io.github.eightbrows.navhud.core.io.VersionMemory
import io.github.eightbrows.navhud.core.nav.AltFill
import io.github.eightbrows.navhud.source.AppPermission
import io.github.eightbrows.navhud.source.PermissionStatus
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

private val SectionTitle get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, color = HudColors.Scale)
private val RowLabel get() = TextStyle(fontSize = 14.sp, color = HudColors.Scale)
private val RowNote get() = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, color = HudColors.ScaleDim)
private val ValueText get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = HudColors.Scale)

/** 項目の名前の横の、設定を変えた回数（20261212-D07。開発者モードのとき。小さなシアンの文字） */
private val CountText get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HudColors.Predict)

/** いま描いている項目の、設定を変えた回数の文字（「×3」。null は出さない） */
private val LocalCountLabel = compositionLocalOf<String?> { null }

/** 項目の名前の横の「NEW」（20261212-D09。入った版が前に使っていた版より新しい項目） */
private val LocalNewMark = compositionLocalOf { false }

/** 「NEW」の文字（項目の名前の横・目次の欄のボタンの中。小さく） */
private val NewText get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = HudColors.SettingsNew)

/**
 * 設定画面。NavSettings のすべての値を変えられる。変えたらすぐ画面に反映し、保存する。
 *
 * 20261121-D03: いちばん上に、スクロールしても見える移動のプリセットの帯（PresetBand。プリセットのボタン・今のプリセット・変えた所の数・
 * 初期値に戻す / コピーする）。その下のセクション（測位と方位 / 到達の判定 / 縮尺 / 地図 / ランドマーク / 画面 / WP / 距離環と軌跡 / その他 /
 * 権限・情報・データの出典）の中を、小見出しで「自動車の値」（今のプリセットの値。プリセットの色）と「共通の値」に分ける。
 * 並びと中身の項目は core の SettingsOutline。各セクションは枠で囲む。20261212-D07 から目次で選んだ欄だけを出す（開く・閉じるはなくした。最後に選んだ欄を覚える）。
 * どの項目にも「（初期値：…）」を出す（プリセットの値は今のプリセットの元の初期値、共通の値はアプリの初期値）。
 * 初期値から変えた値は、黄色の地に黒の太字で強調する（項目名は変えない）。
 * 「設定を初期値に戻す」はいちばん下（全部のプリセットと共通の値を初期値にする）。
 */
@Composable
fun SettingsScreen(
    settings: NavSettings,
    /** 今の表示言語の選択 */
    language: LanguageMode,
    /** 権限の今の状態（画面に戻ってきたときに読み直したもの） */
    permissions: List<PermissionStatus>,
    /** バージョン（appVersionName） */
    versionName: String,
    /** 項目の操作でない変更（プリセットの帯・確かめの枠。設定を変えた回数に数えない） */
    onChange: ((NavSettings) -> NavSettings) -> Unit,
    onReset: () -> Unit,
    onLanguage: (LanguageMode) -> Unit,
    /** 端末の、このアプリの設定画面を開く */
    onOpenAppSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 項目の操作での変更（20261212-D07。設定を変えた回数に数える）。item は数える項目の名前（SettingKey の名前。地図・ランドマークの表は
     * 「MAP_TABLE.MOTORWAY」のように行ごと）
     */
    onItemChange: (String, (NavSettings) -> NavSettings) -> Unit = { _, f -> onChange(f) },
    /**
     * 前に最後に選んだもの（20261212-D07 の欄。20261212-D09 から目次の欄・タグ・状態のどれか。SettingsStore に保存。初めては数値の表示）
     */
    initialView: SettingsView = SettingsView.Section(SettingsOutline.DEFAULT_SECTION),
    /** 目次の欄か絞り込みを選んだ（保存する） */
    onView: (SettingsView) -> Unit = {},
    /** 版の覚え（20261212-D09）: 前に使っていた版より新しい版に入った項目に NEW。開発者モードのときその他の欄に出す */
    versions: LaunchVersions = LaunchVersions(null, null),
    /** 開発者モード（20261212-D07。端末の設定）。ON なら項目の名前の横に今の設定ファイルの回数を出し、「回数を 0 に戻す」を出す */
    devMode: Boolean = false,
    onDevMode: (Boolean) -> Unit = {},
    /** 「回数を 0 に戻す」（確かめのあと） */
    onResetCounts: () -> Unit = {},
    /** 設定ファイル（20261209-D04）: 今の設定ファイルと一覧 */
    files: SettingsFilesUi = SettingsFilesUi(),
    /** 設定ファイルの操作（設定ファイル名・識別名・コメント・書き出す・複製する・一覧を開く） */
    fileActions: SettingsFileActions = SettingsFileActions(),
) {
    val s = settings
    // 初期値（20261121-D03）: プリセットの値は今のプリセットの元の初期値（自動車・歩行・カスタムの元）、共通の値はアプリの初期値
    val def = s.defaultsForDisplay()
    // NEW の項目（20261212-D09）
    val newItems = remember(versions) { SettingsFilter.newItems(versions.prevUsed) }
    // 目次で選んだ欄か絞り込み（20261212-D07 の欄。20261212-D09 から絞り込みも。どれか 1 つ）と、絞り込みで出す項目
    // （選んだとき・開いたときに今の値で決め、値を変えても選び直すまで変えない。core の SettingsSelection）
    val latest by rememberUpdatedState(Triple(settings, language, devMode))
    val selection = remember {
        SettingsSelection(initialView) { v ->
            val (st, lang, dev) = latest
            SettingsFilter.snapshot(v, SettingsFilter.changedItems(st, lang, dev), newItems, dev)
        }
    }
    var view by remember { mutableStateOf(selection.view) }
    var shownKeys by remember { mutableStateOf(selection.shown) }
    // 囲みの中で出す項目（欄を選んでいるときは全部）
    val inner: (SettingKey) -> Boolean = { k -> view is SettingsView.Section || k in shownKeys }
    // 「回数を 0 に戻す」の確かめ（20261212-D07）
    var confirmResetCounts by remember { mutableStateOf(false) }
    fun countLabel(item: String): String? = SettingsOutline.countLabel(devMode, files.counts[item] ?: 0)
    // 確かめの枠（初期値に戻す・コピーする。20261121-D03）
    var dialog by remember { mutableStateOf<PresetDialog?>(null) }

    // 1 項目を描く（項目の並びは SettingsOutline.SECTIONS）。changed: 初期値から変えた値（黄色の反転で強調）
    val itemBody: @Composable (SettingKey) -> Unit = { key ->
        // 項目の操作は onItemChange（設定を変えた回数に数える。20261212-D07）
        val onChange: ((NavSettings) -> NavSettings) -> Unit = { f -> onItemChange(key.name, f) }
        fun judge(f: (ReachProfile) -> ReachProfile) = onChange { it.editReach(f) }
        val colors = listOf(
            stringResource(R.string.color_white) to ColorTheme.WHITE,
            stringResource(R.string.color_green) to ColorTheme.GREEN,
            stringResource(R.string.color_amber) to ColorTheme.AMBER,
        )
        val levels = NavSettings.MAP_LINE_LEVELS.map { it.toString() to it }
        val (lo, hi) = RangeAuto.limitsKm(s.rangeStepsKm, s.autoMinRangeKm, s.autoMaxRangeKm)
        when (key) {
            // ---- 測位と方位（プリセットの値）----
            // 方位の出し方（20261121-D01）: GPS / GPS＋位置
            SettingKey.HEADING_METHOD -> Choice(
                stringResource(R.string.heading_method),
                listOf(
                    "GPS" to HeadingMethod.GPS,
                    stringResource(R.string.heading_method_gps_track) to HeadingMethod.GPS_TRACK,
                    // 位置だけ（20261121-D04）
                    stringResource(R.string.heading_method_track_only) to HeadingMethod.TRACK_ONLY,
                ),
                s.headingMethod,
                note = stringResource(R.string.heading_method_note),
                default = def.headingMethod,
                changed = s.headingMethod != def.headingMethod,
            ) { v -> judge { it.copy(headingMethod = v) } }
            // 方位を止める・戻す速度: km/h の整数（1〜36）、1 km/h 刻み。戻す速度は止める速度より 2 km/h 以上大きい（NavSettings.holdSpeedsKmh）
            SettingKey.HOLD_ENTER -> {
                val now = NavSettings.holdSpeedKmh(s.holdEnterSpeedMps)
                val d0 = NavSettings.holdSpeedKmh(def.holdEnterSpeedMps)
                Stepper(stringResource(R.string.hold_enter), kmh(now), note = stringResource(R.string.hold_enter_note), defaultText = kmh(d0), changed = now != d0) { d ->
                    judge {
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
                    judge {
                        val (_, exit) = NavSettings.holdSpeedsKmh(it.holdEnterKmh, it.holdExitKmh + d)
                        it.copy(holdExitKmh = exit)
                    }
                }
            }
            // 方位精度の上限（20261121-D01 から移動のプリセットの値。5° 刻み）
            SettingKey.MAX_GPS_BEARING_ACC -> Stepper(
                stringResource(R.string.max_gps_bearing_acc), deg(s.maxGpsBearingAccDeg),
                note = stringResource(R.string.max_gps_bearing_acc_note),
                defaultText = deg(def.maxGpsBearingAccDeg), changed = s.maxGpsBearingAccDeg != def.maxGpsBearingAccDeg,
            ) { d -> judge { it.copy(maxBearingAccDeg = (it.maxBearingAccDeg + d * 5).coerceIn(NavSettings.MAX_GPS_BEARING_ACC_DEG_RANGE)) } }
            // 位置から求める向きの距離（20261121-D03。3〜20 m、1 m 刻み）
            SettingKey.TRACK_DISTANCE -> Stepper(
                stringResource(R.string.track_distance), "${s.trackDistanceM} m",
                // 精度が悪いときは自動で長くなる（20261122-D04。最長 Tuning.TRACK_HEADING_ACC_MAX_M）
                note = stringResource(R.string.track_distance_note, Tuning.TRACK_HEADING_ACC_MAX_M.toInt()),
                defaultText = "${def.trackDistanceM} m", changed = s.trackDistanceM != def.trackDistanceM,
            ) { d -> judge { it.copy(trackDistanceM = (it.trackDistanceM + d).coerceIn(NavSettings.TRACK_DISTANCE_M_RANGE)) } }
            SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.PREDICT_GROUP, SettingKey.PREDICT_RINGS_GROUP, SettingKey.ALT_TAPE_GROUP -> Unit // 囲み・まとまりはセクションの描き方で（renderKey）
            // 予測の線（試験の表示。20261208-D01）: オン / オフ（初期値はどのプリセットもオフ）。オフのときも下の 4 つは変えられる（薄く出す）
            SettingKey.PREDICT_LINE -> Toggle(
                stringResource(R.string.predict_line), s.predictLine, note = stringResource(R.string.predict_line_note),
                default = def.predictLine, changed = s.predictLine != def.predictLine,
            ) { v -> judge { it.copy(predictLine = v) } }
            // 反応の速さ: 1〜5（カルマンの q。Tuning.PREDICT_RESPONSE_Q）
            SettingKey.PREDICT_RESPONSE -> Stepper(
                stringResource(R.string.predict_response), "${s.predictResponse}", note = stringResource(R.string.predict_response_note),
                defaultText = "${def.predictResponse}", changed = s.predictResponse != def.predictResponse,
            ) { d -> judge { it.copy(predictResponse = (it.predictResponse + d).coerceIn(NavSettings.PREDICT_RESPONSE_RANGE)) } }
            // 曲がり方をならす時間: 1〜10 秒、1 秒刻み
            SettingKey.PREDICT_TURN_SMOOTH -> Stepper(
                stringResource(R.string.predict_turn_smooth), seconds(s.predictTurnSmoothSec), note = stringResource(R.string.predict_turn_smooth_note),
                defaultText = seconds(def.predictTurnSmoothSec), changed = s.predictTurnSmoothSec != def.predictTurnSmoothSec,
            ) { d -> judge { it.copy(predictTurnSmoothSec = (it.predictTurnSmoothSec + d).coerceIn(NavSettings.PREDICT_TURN_SMOOTH_SEC_RANGE)) } }
            // 曲がりが弱まる時間: 0.5 / 1 / 1.5 / 2 / 3 / 4 / 5 / 6 / 8 / 10 秒
            SettingKey.PREDICT_TURN_DECAY -> Stepper(
                stringResource(R.string.predict_turn_decay), secondsD(s.predictTurnDecaySec), note = stringResource(R.string.predict_turn_decay_note),
                defaultText = secondsD(def.predictTurnDecaySec), changed = s.predictTurnDecaySec != def.predictTurnDecaySec,
            ) { d -> judge { it.copy(predictTurnDecaySec = stepChoice(NavSettings.PREDICT_TURN_DECAY_CHOICES_SEC, it.predictTurnDecaySec, d)) } }
            // 予測する秒数（20261209-D01 で「線の長さ」から替えた）: 5〜60 秒、5 秒刻み（初期値 自動車 30 秒・歩行 10 秒）
            SettingKey.PREDICT_AHEAD -> Stepper(
                stringResource(R.string.predict_ahead), seconds(s.predictAheadSec), note = stringResource(R.string.predict_ahead_note),
                defaultText = seconds(def.predictAheadSec), changed = s.predictAheadSec != def.predictAheadSec,
            ) { d -> judge { it.copy(predictAheadSec = stepChoice(NavSettings.PREDICT_AHEAD_CHOICES_SEC, it.predictAheadSec, d)) } }
            // 予測の距離環（20261209-D01）: 全体の ON / OFF（初期値はどのプリセットも OFF）。OFF のときも 5 本の枠は変えられる（薄く出す）
            SettingKey.PREDICT_RINGS -> Toggle(
                stringResource(R.string.predict_rings), s.predictRings, note = stringResource(R.string.predict_rings_note),
                default = def.predictRings, changed = s.predictRings != def.predictRings,
            ) { v -> judge { it.copy(predictRings = v) } }
            // 予測の距離環の形（20261210-D01）: 時間の環（初期値）/ 距離環に分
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
            ) { v -> judge { it.copy(predictRingStyle = v) } }
            // 予測の距離環の文字の大きさ（20261210-D01）: 80〜150%、10% 刻み（初期値 100%）
            SettingKey.PREDICT_TEXT_SIZE -> Stepper(
                stringResource(R.string.predict_text_size), pct(s.predictTextPct), note = stringResource(R.string.predict_text_size_note),
                defaultText = pct(def.predictTextPct), changed = s.predictTextPct != def.predictTextPct,
            ) { d -> judge { it.copy(predictTextPct = stepChoice(NavSettings.PREDICT_TEXT_CHOICES_PCT, it.predictTextPct, d)) } }
            // 画面に 1 本残す環（20261209-D03。初期値 ON）
            SettingKey.PREDICT_KEEP_RING -> Toggle(
                stringResource(R.string.predict_keep_ring), s.predictKeepRing, note = stringResource(R.string.predict_keep_ring_note),
                default = def.predictKeepRing, changed = s.predictKeepRing != def.predictKeepRing,
            ) { v -> judge { it.copy(predictKeepRing = v) } }
            // WP の環（20261211-D02。初期値 OFF）: OFF / 自機中心 / WP 中心 / 中点中心。予測の距離環の囲みの外（全体によらず効く）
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
            ) { v -> judge { it.copy(wpRing = v) } }
            // ---- 高度の表示（試験。20261210-D03。移動のプリセットの値）----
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
                    judge { it.copy(altTape = set(it.altTape, v)) }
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
            ) { v -> judge { it.copy(altTape = it.altTape.copy(auto = v)) } }
            // 最小の幅・手動の幅: 20・50・100・200・500・1000・2000・5000 m（テープ全体の幅）
            SettingKey.ALT_TAPE_MIN_SPAN -> Stepper(
                stringResource(R.string.alt_tape_min_span), "${s.altTape.minSpanM} m", note = stringResource(R.string.alt_tape_min_span_note),
                defaultText = "${def.altTape.minSpanM} m", changed = s.altTape.minSpanM != def.altTape.minSpanM,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(minSpanM = stepChoice(AltTape.SPAN_CHOICES_M, it.altTape.minSpanM, d))) } }
            SettingKey.ALT_TAPE_AUTO_SEC -> Stepper(
                stringResource(R.string.alt_tape_auto_sec), seconds(s.altTape.autoSec), note = stringResource(R.string.alt_tape_auto_sec_note),
                defaultText = seconds(def.altTape.autoSec), changed = s.altTape.autoSec != def.altTape.autoSec,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(autoSec = stepChoice(AltTape.AUTO_SEC_CHOICES, it.altTape.autoSec, d))) } }
            SettingKey.ALT_TAPE_SPAN -> Stepper(
                stringResource(R.string.alt_tape_span), "${s.altTape.spanM} m", note = stringResource(R.string.alt_tape_span_note),
                defaultText = "${def.altTape.spanM} m", changed = s.altTape.spanM != def.altTape.spanM,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(spanM = stepChoice(AltTape.SPAN_CHOICES_M, it.altTape.spanM, d))) } }
            // 矢印の秒数: 5〜30 秒、5 秒刻み
            SettingKey.ALT_TAPE_ARROW_SEC -> Stepper(
                stringResource(R.string.alt_tape_arrow_sec), seconds(s.altTape.arrowSec), note = stringResource(R.string.alt_tape_arrow_sec_note),
                defaultText = seconds(def.altTape.arrowSec), changed = s.altTape.arrowSec != def.altTape.arrowSec,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(arrowSec = stepChoice(AltTape.ARROW_SEC_CHOICES, it.altTape.arrowSec, d))) } }
            // V/S の振れ幅: 0.2〜20 m/s
            SettingKey.ALT_TAPE_VS_FULL -> Stepper(
                stringResource(R.string.alt_tape_vs_full), mps(s.altTape.vsFullMps), note = stringResource(R.string.alt_tape_vs_full_note),
                defaultText = mps(def.altTape.vsFullMps), changed = s.altTape.vsFullMps != def.altTape.vsFullMps,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(vsFullMps = stepChoice(AltTape.VS_FULL_CHOICES_MPS, it.altTape.vsFullMps, d))) } }
            // 警告の高さ: 10〜500 m
            SettingKey.ALT_TAPE_WARN_M -> Stepper(
                stringResource(R.string.alt_tape_warn_m), "${s.altTape.warnM} m", note = stringResource(R.string.alt_tape_warn_m_note),
                defaultText = "${def.altTape.warnM} m", changed = s.altTape.warnM != def.altTape.warnM,
            ) { d -> judge { it.copy(altTape = it.altTape.copy(warnM = stepChoice(AltTape.WARN_CHOICES_M, it.altTape.warnM, d))) } }
            // 予測の距離環の 1〜10 本目（20261209-D03 に 5 本から 10 本にした）: ON / OFF と何分後か（PredictRings.MIN_CHOICES）
            SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
            SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10 -> {
                val i = SettingsOutline.PREDICT_RING_SLOT_ITEMS.indexOf(key)
                val now = s.predictRingSlots[i]
                val d0 = def.predictRingSlots[i]
                fun set(f: (PredictRing) -> PredictRing) = judge { p -> p.copy(predictRingSlots = p.predictRingSlots.mapIndexed { k, r -> if (k == i) f(r) else r }) }
                RingSlotRow(
                    stringResource(R.string.predict_ring_slot, i + 1), now, d0,
                    minutesText = { minutes(it) },
                    onToggle = { v -> set { it.copy(on = v) } },
                    onStep = { d -> set { it.copy(min = PredictRings.stepMin(it.min, d)) } },
                )
            }
            // 軌跡の点の間隔（20261122-D03）: 2 / 3 / 5 / 10 / 20 m
            SettingKey.TRACK_STEP -> Choice(
                stringResource(R.string.track_step),
                NavSettings.TRACK_STEP_CHOICES_M.map { "$it m" to it },
                s.trackStepM,
                note = stringResource(R.string.track_step_note),
                default = def.trackStepM,
                changed = s.trackStepM != def.trackStepM,
            ) { v -> judge { it.copy(trackStepM = v) } }
            // 軌跡のなめらかさ（20261122-D04）: なし / 2 / 3 / 4 m
            SettingKey.TRACK_SMOOTH -> Choice(
                stringResource(R.string.track_smooth),
                NavSettings.TRACK_SMOOTH_CHOICES_M.map { (if (it == 0) stringResource(R.string.track_smooth_off) else "$it m") to it },
                s.trackSmoothM,
                note = stringResource(R.string.track_smooth_note),
                default = def.trackSmoothM,
                changed = s.trackSmoothM != def.trackSmoothM,
            ) { v -> judge { it.copy(trackSmoothM = v) } }

            // ---- 測位と方位（共通の値）----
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
            SettingKey.ALT_OFFSET -> Stepper(
                stringResource(R.string.alt_offset), "%.0f".format(Locale.US, s.altOffsetM),
                note = stringResource(R.string.alt_offset_note), defaultText = meters(def.altOffsetM), changed = s.altOffsetM != def.altOffsetM,
            ) { d -> onChange { it.copy(altOffsetM = (it.altOffsetM + d).coerceIn(NavSettings.ALT_OFFSET_M_RANGE)) } }
            // 地上高の負の値（20261025-D08）: 0 にする（初期値）/ 負のまま出す（警告の色）
            SettingKey.AGL_NEGATIVE -> Choice(
                stringResource(R.string.agl_negative),
                listOf(stringResource(R.string.agl_negative_zero) to AglNegative.ZERO, stringResource(R.string.agl_negative_show) to AglNegative.SHOW),
                s.aglNegative,
                note = stringResource(R.string.agl_negative_note),
                default = def.aglNegative,
                changed = s.aglNegative != def.aglNegative,
            ) { v -> onChange { it.copy(aglNegative = v) } }

            // ---- 縮尺（プリセットの値。段は 6 列のマス。表示は自機から 1 つ目の距離環の距離）----
            SettingKey.RANGE_STEPS -> RangeGrid(
                stringResource(R.string.range_steps), stringResource(R.string.range_steps_note), RangeAuto.ALL_STEPS_KM,
                isOn = { km -> s.rangeStepsKm.any { abs(it - km) < 1e-9 } }, isDefault = { km -> def.rangeStepsKm.any { abs(it - km) < 1e-9 } },
                // 使う縮尺の初期値は短く（「全部」「25〜2.5k」。20261121-D03）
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
            // 地図を動かしたあと戻るまで（共通の値）
            SettingKey.PAN_RETURN -> Stepper(
                stringResource(R.string.pan_return), seconds(s.panReturnSec), defaultText = seconds(def.panReturnSec), changed = s.panReturnSec != def.panReturnSec,
            ) { d -> onChange { it.copy(panReturnSec = (it.panReturnSec + d * 5).coerceIn(NavSettings.PAN_RETURN_SEC_RANGE)) } }

            // ---- WP（共通の値）----
            SettingKey.WP_BUTTONS -> Stepper(
                stringResource(R.string.wp_buttons), count(s.wpButtonsMax), defaultText = count(def.wpButtonsMax), changed = s.wpButtonsMax != def.wpButtonsMax,
            ) { d -> onChange { it.copy(wpButtonsMax = (it.wpButtonsMax + d).coerceIn(NavSettings.WP_BUTTONS_MAX_RANGE)) } }
            SettingKey.HUD_WP_COUNT -> Stepper(
                stringResource(R.string.hud_wp_count), count(s.hudWpCount), defaultText = count(def.hudWpCount), changed = s.hudWpCount != def.hudWpCount,
            ) { d -> onChange { it.copy(hudWpCount = (it.hudWpCount + d).coerceIn(NavSettings.HUD_WP_COUNT_RANGE)) } }

            // ---- 到達の判定（プリセットの値）----
            SettingKey.ARRIVAL_RADIUS -> Choice(
                stringResource(R.string.arrival_radius),
                NavSettings.REACH_RADIUS_CHOICES_M.map { "%.0f".format(Locale.US, it) to it },
                s.reachRadiusM,
                default = def.reachRadiusM,
                changed = s.reachRadiusM != def.reachRadiusM,
            ) { v -> judge { it.copy(reachRadiusM = v) } }
            SettingKey.SIDE_PASS -> Toggle(
                stringResource(R.string.side_pass), s.sidePass, note = stringResource(R.string.side_pass_note), default = def.sidePass, changed = s.sidePass != def.sidePass,
            ) { v -> judge { it.copy(sidePass = v) } }
            SettingKey.SIDE_PASS_MAX -> Stepper(
                stringResource(R.string.side_pass_max),
                stringResource(R.string.within_meters, "%.0f".format(Locale.US, s.sidePassMaxM)),
                defaultText = stringResource(R.string.within_meters, "%.0f".format(Locale.US, def.sidePassMaxM)),
                changed = s.sidePassMaxM != def.sidePassMaxM,
            ) { d -> judge { it.copy(sidePassMaxM = (it.sidePassMaxM + d * 10).coerceIn(NavSettings.SIDE_PASS_MAX_M_RANGE)) } }
            SettingKey.SIDE_PASS_DEPART -> Stepper(
                stringResource(R.string.side_pass_depart), "+%.0f".format(Locale.US, s.sidePassDepartM),
                defaultText = "+%.0f".format(Locale.US, def.sidePassDepartM), changed = s.sidePassDepartM != def.sidePassDepartM,
            ) { d -> judge { it.copy(sidePassDepartM = (it.sidePassDepartM + d * 5).coerceIn(NavSettings.SIDE_PASS_DEPART_M_RANGE)) } }
            // 真横通過: 判定を始める速さ（20261119-D01。km/h の整数、1 km/h 刻み）
            SettingKey.SIDE_PASS_MIN_SPEED -> Stepper(
                stringResource(R.string.side_pass_min_speed), kmh(s.sidePassMinKmh),
                note = stringResource(R.string.side_pass_min_speed_note), defaultText = kmh(def.sidePassMinKmh), changed = s.sidePassMinKmh != def.sidePassMinKmh,
            ) { d -> judge { it.copy(sidePassMinKmh = (it.sidePassMinKmh + d).coerceIn(NavSettings.SIDE_PASS_MIN_SPEED_KMH_RANGE)) } }
            SettingKey.PASS_DETECTION -> Toggle(
                stringResource(R.string.pass_detection), s.passDetection, note = stringResource(R.string.pass_detection_note), default = def.passDetection,
                changed = s.passDetection != def.passDetection,
            ) { v -> judge { it.copy(passDetection = v) } }
            SettingKey.PASS_MAX -> Stepper(
                stringResource(R.string.pass_max), "%.0f".format(Locale.US, s.passMaxApproachM), defaultText = meters(def.passMaxApproachM),
                changed = s.passMaxApproachM != def.passMaxApproachM,
            ) { d -> judge { it.copy(passMaxApproachM = (it.passMaxApproachM + d * 50).coerceIn(NavSettings.PASS_MAX_APPROACH_M_RANGE)) } }
            SettingKey.PASS_DEPART -> Stepper(
                stringResource(R.string.pass_depart), "+%.0f".format(Locale.US, s.passDepartM), defaultText = "+%.0f".format(Locale.US, def.passDepartM),
                changed = s.passDepartM != def.passDepartM,
            ) { d -> judge { it.copy(passDepartM = (it.passDepartM + d * 10).coerceIn(NavSettings.PASS_DEPART_M_RANGE)) } }
            SettingKey.PASS_HOLD -> Stepper(
                stringResource(R.string.pass_hold), seconds(s.passHoldSec), defaultText = seconds(def.passHoldSec), changed = s.passHoldSec != def.passHoldSec,
            ) { d -> judge { it.copy(passHoldSec = (it.passHoldSec + d).coerceIn(NavSettings.PASS_HOLD_SEC_RANGE)) } }

            // ---- 画面: プリセットの値（標高プロファイル・数値の平均）----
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
            // 数値の平均（20261121-D01。自動車は GS 1 秒（今の点の速さ）・ETA 10 秒、歩行は 5 秒・60 秒）
            SettingKey.GS_AVERAGE -> Choice(
                stringResource(R.string.gs_average),
                NavSettings.GS_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
                s.gsAverageSec,
                note = stringResource(R.string.gs_average_note),
                default = def.gsAverageSec,
                changed = s.gsAverageSec != def.gsAverageSec,
            ) { v -> judge { it.copy(gsAverageSec = v) } }
            SettingKey.ETA_AVERAGE -> Choice(
                stringResource(R.string.eta_average),
                NavSettings.ETA_AVERAGE_CHOICES_SEC.map { seconds(it) to it },
                s.etaAverageSec,
                note = stringResource(R.string.eta_average_note),
                default = def.etaAverageSec,
                changed = s.etaAverageSec != def.etaAverageSec,
            ) { v -> judge { it.copy(etaAverageSec = v) } }
            // 進み具合の係数（20261209-D02。0.3〜1.0、0.05 刻み。自動車 0.6・歩行 0.8）: WP の ETA と予測の距離環に掛ける
            SettingKey.ETA_FACTOR -> Stepper(
                stringResource(R.string.eta_factor), factor(s.etaFactor), note = stringResource(R.string.eta_factor_note),
                defaultText = factor(def.etaFactor), changed = NavSettings.etaFactorChoice(s.etaFactor) != NavSettings.etaFactorChoice(def.etaFactor),
            ) { d -> judge { it.copy(etaFactor = stepChoice(NavSettings.ETA_FACTOR_CHOICES, NavSettings.etaFactorChoice(it.etaFactor) ?: it.etaFactor, d)) } }
            // ---- 画面: 共通の値 ----
            SettingKey.UI_COLOR -> Choice(
                stringResource(R.string.ui_color), colors, s.uiTheme, note = stringResource(R.string.ui_color_note), default = def.uiTheme, changed = s.uiTheme != def.uiTheme,
            ) { v -> onChange { it.copy(uiTheme = v) } }
            SettingKey.MAP_COLOR -> Choice(
                stringResource(R.string.map_color), colors, s.mapTheme, note = stringResource(R.string.map_color_note), default = def.mapTheme, changed = s.mapTheme != def.mapTheme,
            ) { v -> onChange { it.copy(mapTheme = v) } }
            SettingKey.BUTTON_OPACITY -> Choice(
                stringResource(R.string.button_opacity), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.buttonOpacityPct, default = def.buttonOpacityPct,
                changed = s.buttonOpacityPct != def.buttonOpacityPct,
            ) { v -> onChange { it.copy(buttonOpacityPct = v) } }
            // 高度のテープの塗りの濃さ（20261212-D07。共通の値。ボタンの不透明度と同じ並び。初期値 100% は不透明。60% が D06 と同じ濃さ）
            SettingKey.ALT_FILL -> Choice(
                stringResource(R.string.alt_fill), percentChoices(AltFill.CHOICES_PCT), s.altFillPct,
                note = stringResource(R.string.alt_fill_note), default = def.altFillPct, changed = s.altFillPct != def.altFillPct,
            ) { v -> onChange { it.copy(altFillPct = v) } }
            // 高度のテープの目盛りの数字・印の文字の大きさ（20261212-D10。共通の値。80〜150%、10% 刻み。初期値 130%・100%。中央の枠には効かない）
            SettingKey.ALT_LABEL_SIZE -> Stepper(
                stringResource(R.string.alt_label_size), pct(s.altLabelPct), note = stringResource(R.string.alt_label_size_note),
                defaultText = pct(def.altLabelPct), changed = s.altLabelPct != def.altLabelPct,
            ) { d -> onChange { it.copy(altLabelPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altLabelPct, d)) } }
            SettingKey.ALT_MARK_SIZE -> Stepper(
                stringResource(R.string.alt_mark_size), pct(s.altMarkPct), note = stringResource(R.string.alt_mark_size_note),
                defaultText = pct(def.altMarkPct), changed = s.altMarkPct != def.altMarkPct,
            ) { d -> onChange { it.copy(altMarkPct = stepChoice(NavSettings.ALT_TEXT_CHOICES_PCT, it.altMarkPct, d)) } }
            SettingKey.NUMBERS_OPACITY -> Choice(
                stringResource(R.string.numbers_opacity), percentChoices(NavSettings.OPACITY_CHOICES_PCT), s.numbersOpacityPct,
                note = stringResource(R.string.numbers_opacity_note), default = def.numbersOpacityPct, changed = s.numbersOpacityPct != def.numbersOpacityPct,
            ) { v -> onChange { it.copy(numbersOpacityPct = v) } }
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

            // ---- 距離環と軌跡（共通の値）----
            // 距離環の明るさ [%]（20261103-D01・D02 は段、20261104-D01 から %）。距離環の線だけ
            SettingKey.RING_BRIGHTNESS -> Choice(
                stringResource(R.string.ring_brightness), percentChoices(NavSettings.RING_BRIGHTNESS_CHOICES_PCT), s.ringBrightnessPct, default = def.ringBrightnessPct,
                changed = s.ringBrightnessPct != def.ringBrightnessPct,
            ) { v -> onChange { it.copy(ringBrightnessPct = v) } }
            SettingKey.RING_LABEL_SIZE -> Choice(
                stringResource(R.string.ring_label_size), percentChoices(NavSettings.RING_LABEL_SCALE_CHOICES_PCT), s.ringLabelScalePct, default = def.ringLabelScalePct,
                changed = s.ringLabelScalePct != def.ringLabelScalePct,
            ) { v -> onChange { it.copy(ringLabelScalePct = v) } }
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
            SettingKey.TRACK_BRIGHTNESS -> Choice(
                stringResource(R.string.track_brightness), percentChoices(NavSettings.TRACK_BRIGHTNESS_CHOICES_PCT), s.trackBrightnessPct, default = def.trackBrightnessPct,
                changed = s.trackBrightnessPct != def.trackBrightnessPct,
            ) { v -> onChange { it.copy(trackBrightnessPct = v) } }

            // ---- 地図（§8）: 項目ごとの「どの縮尺まで描くか」の表（プリセットの値）、まとめて消すスイッチと線の太さ・明るさ（共通の値）----
            // 背景地図が OFF のときは、表と線の項目は押せない（値は残る）
            SettingKey.MAP_TABLE -> {
                Text(stringResource(R.string.map_layers_note), style = RowNote)
                val rows = SettingsOutline.MAP_TABLE_ROWS
                RangeTable(
                    labels = rows.map { stringResource(mapItemLabel(it)) },
                    current = rows.map { s.mapRangeOf(it) },
                    defaults = rows.map { def.mapRangeOf(it) },
                    enabled = s.baseMap,
                    counts = rows.map { countLabel("${key.name}.${it.name}") },
                ) { i, v -> onItemChange("${key.name}.${rows[i].name}") { it.withMapRange(rows[i], v) } }
            }
            SettingKey.BASE_MAP -> Toggle(stringResource(R.string.base_map), s.baseMap, default = def.baseMap, changed = s.baseMap != def.baseMap) { v ->
                onChange { it.copy(baseMap = v) }
            }
            SettingKey.MAP_LINE_WIDTH -> Choice(
                stringResource(R.string.map_line_width), levels, s.mapLineWidth, enabled = s.baseMap, default = def.mapLineWidth, changed = s.mapLineWidth != def.mapLineWidth,
            ) { v -> onChange { it.copy(mapLineWidth = v) } }
            SettingKey.MAP_LINE_BRIGHTNESS -> Choice(
                stringResource(R.string.map_line_brightness), levels, s.mapLineBrightness, enabled = s.baseMap, default = def.mapLineBrightness,
                changed = s.mapLineBrightness != def.mapLineBrightness,
            ) { v -> onChange { it.copy(mapLineBrightness = v) } }

            // ---- ランドマーク（20261021-D04）: 空港・山頂の記号。背景地図のスイッチによらず押せて、描く ----
            SettingKey.LANDMARK_TABLE -> {
                Text(stringResource(R.string.landmarks_note), style = RowNote)
                val rows = SettingsOutline.LANDMARK_TABLE_ROWS
                RangeTable(
                    labels = rows.map { stringResource(landmarkLabel(it)) },
                    current = rows.map { s.landmarkRangeOf(it) },
                    defaults = rows.map { def.landmarkRangeOf(it) },
                    enabled = true,
                    counts = rows.map { countLabel("${key.name}.${it.name}") },
                ) { i, v -> onItemChange("${key.name}.${rows[i].name}") { it.withLandmarkRange(rows[i], v) } }
            }
            SettingKey.LANDMARK_BRIGHTNESS -> Choice(
                stringResource(R.string.landmark_brightness), levels, s.landmarkBrightness, default = def.landmarkBrightness,
                changed = s.landmarkBrightness != def.landmarkBrightness,
            ) { v -> onChange { it.copy(landmarkBrightness = v) } }

            // ---- その他（共通の値）----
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
                language,
                default = LanguageMode.SYSTEM,
                changed = language != LanguageMode.SYSTEM,
                onSelect = onLanguage,
            )

            // 開発者モード（20261212-D07。端末の設定で、設定ファイルには入れない。設定を変えた回数にも数えない）
            SettingKey.DEV_MODE -> Toggle(
                stringResource(R.string.dev_mode), devMode, note = stringResource(R.string.dev_mode_note), default = false, changed = devMode,
                onChange = onDevMode,
            )
            // 回数を 0 に戻す（開発者モードが ON のときだけ。確かめのあと、今の設定ファイルの回数を全部 0 にする）
            SettingKey.DEV_RESET_COUNTS -> if (devMode) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudButton(stringResource(R.string.dev_reset_counts), { confirmResetCounts = true })
                        if (LocalNewMark.current) NewMark()
                    }
                    Text(stringResource(R.string.dev_reset_counts_note), style = RowNote)
                }
            }
            // 版の覚え（20261212-D09。開発者モードのときだけ。見るだけ）: 前に使っていた版・最後に起動した版
            SettingKey.DEV_VERSIONS -> if (devMode) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Label(stringResource(R.string.dev_versions), note = stringResource(R.string.dev_versions_note))
                    val prev = when (versions.prevUsed) {
                        null -> stringResource(R.string.dev_versions_first)
                        VersionMemory.NONE -> stringResource(R.string.dev_versions_none)
                        else -> versions.prevUsed
                    }
                    Text(stringResource(R.string.dev_versions_prev, prev), style = ValueText.copy(fontSize = 13.sp))
                    Text(stringResource(R.string.dev_versions_last, versions.lastLaunched ?: stringResource(R.string.dev_versions_none)), style = ValueText.copy(fontSize = 13.sp))
                }
            }

            // ---- 設定ファイル（20261209-D04。NavSettings の外）----
            SettingKey.SETTINGS_FILE -> SettingsFileBlock(
                files,
                onRename = fileActions.onRename,
                onShortName = fileActions.onShortName,
                onComment = fileActions.onComment,
                onOpenList = fileActions.onOpenList,
            )

            // ---- 権限・情報・データの出典（中身は 20261104-D01 までと同じ。NavSettings の外: 見るだけ）----
            SettingKey.PERMISSIONS -> {
                SubHeading(stringResource(R.string.sec_permissions), first = true)
                Text(stringResource(R.string.permissions_note), style = RowNote)
                for (p in permissions) {
                    val (label, note) = when (p.permission) {
                        AppPermission.FINE_LOCATION -> R.string.perm_fine to R.string.perm_fine_note
                        AppPermission.COARSE_LOCATION -> R.string.perm_coarse to R.string.perm_coarse_note
                        AppPermission.NOTIFICATIONS -> R.string.perm_notifications to R.string.perm_notifications_note
                    }
                    PermissionRow(stringResource(label), stringResource(note), p.granted, onOpenAppSettings)
                }
            }
            SettingKey.ABOUT -> {
                SubHeading(stringResource(R.string.sec_about))
                InfoRow(stringResource(R.string.about_app), stringResource(R.string.about_app_value))
                InfoRow(stringResource(R.string.about_version), versionName)
                InfoRow(stringResource(R.string.about_license), "Apache License 2.0", "$REPO_URL/blob/main/LICENSE")
                InfoRow(stringResource(R.string.about_website), "eightbrows.github.io", WEBSITE_URL)
                // WP エディタ（20261102-D01）: WP設定の画面の「WP エディタ」と同じページ。アドレスが長いので、項目名の下にアドレス
                InfoLinkBlock(stringResource(R.string.about_wp_editor), WP_EDITOR_URL)
                InfoRow(stringResource(R.string.about_cheatsheet), "docs/cheatsheet.pdf", "$REPO_URL/blob/main/docs/cheatsheet.pdf")
                InfoRow(stringResource(R.string.about_formats), "docs/formats.pdf", "$REPO_URL/blob/main/docs/formats.pdf")
                Text(stringResource(R.string.about_links_note), style = RowNote)
            }
            // データの出典（20261023-D01。20261024-D02 で短くした）: データごとに、タイトル・組織名・URL・ライセンス・使用箇所・「〜をもとに作成」の文。
            // OurAirports はパブリックドメインなので、「〜をもとに作成」の文はない
            SettingKey.SOURCES -> {
                SubHeading(stringResource(R.string.sec_sources))
                Text(stringResource(R.string.sources_note), style = RowNote)
                SourceBlock(
                    stringResource(R.string.src_title_basemap), stringResource(R.string.src_org_basemap), BASEMAP_SOURCE_URL,
                    stringResource(R.string.src_license_basemap), stringResource(R.string.src_use_basemap),
                    stringResource(R.string.about_basemap_source, BASEMAP_SOURCE_URL),
                )
                SourceBlock(
                    stringResource(R.string.src_title_peak), stringResource(R.string.src_org_peak), PEAK_SOURCE_URL,
                    stringResource(R.string.src_license_peak), stringResource(R.string.src_use_peak),
                    stringResource(R.string.about_peak_source),
                )
                SourceBlock(
                    stringResource(R.string.src_title_airport), stringResource(R.string.src_org_airport), AIRPORT_SOURCE_URL,
                    stringResource(R.string.src_license_airport), stringResource(R.string.src_use_airport),
                    stringResource(R.string.about_airport_source, AIRPORT_SOURCE_URL),
                )
                // 地上高の最高標高（国土数値情報「標高・傾斜度5次メッシュ（G04-d）」。20261025-D07）
                SourceBlock(
                    stringResource(R.string.src_title_elevation), stringResource(R.string.src_org_elevation), ELEVATION_SOURCE_URL,
                    stringResource(R.string.src_license_elevation), stringResource(R.string.src_use_elevation),
                    stringResource(R.string.about_elevation_source),
                )
                SourceBlock(
                    stringResource(R.string.src_title_ourairports), stringResource(R.string.src_org_ourairports), OURAIRPORTS_URL,
                    stringResource(R.string.src_license_ourairports), stringResource(R.string.src_use_ourairports), null,
                )
            }
        }
    }

    // 囲み（測位と方位の「GPS の向き」「位置から求める向き」。20261121-D03）か、1 項目
    // 1 項目（名前の横の回数は、開発者モードのとき。20261212-D07）
    val item: @Composable (SettingKey) -> Unit = { key ->
        if (SettingsOutline.shownItem(key, devMode)) {
            CompositionLocalProvider(LocalCountLabel provides countLabel(key.name), LocalNewMark provides (key in newItems)) { itemBody(key) }
        }
    }

    val renderKey: @Composable (SettingKey) -> Unit = { k ->
        when (k) {
            // 方位の出し方が「位置だけ」のときは薄くして「使わない」（20261121-D04。変えることはできる）
            SettingKey.GPS_BOX -> HeadingBox(stringResource(R.string.box_gps), "GPS", HudColors.HeadingGps, used = s.headingMethod != HeadingMethod.TRACK_ONLY) {
                for (k2 in SettingsOutline.GPS_BOX_ITEMS) if (inner(k2)) item(k2)
            }
            // 方位の出し方が GPS のときは薄くして「使わない」（変えることはできる）
            SettingKey.TRK_BOX -> HeadingBox(stringResource(R.string.box_trk), "TRK", HudColors.HeadingTrack, used = s.headingMethod != HeadingMethod.GPS) {
                for (k2 in SettingsOutline.TRK_BOX_ITEMS) if (inner(k2)) item(k2)
            }
            // 予測の線（試験。20261208-D01）: 小見出しのまとまり。オフのときは 4 つの項目を薄くする（変えることはできる）
            SettingKey.PREDICT_GROUP -> PredictBox(stringResource(R.string.predict_box), on = s.predictLine) { detail ->
                if (!detail) { if (inner(SettingKey.PREDICT_LINE)) item(SettingKey.PREDICT_LINE) } else for (k2 in SettingsOutline.PREDICT_DETAIL_ITEMS) if (inner(k2)) item(k2)
            }
            // 予測の距離環（20261209-D01）: 予測の線と同じシアンの線の囲み。全体が OFF のときは中の項目（1 本残す・次の WP の環・10 本の枠）を薄くする
            // 20261210-D02 から、WP 中心の環は全体によらず効くので薄くしない。形が「距離環に分」のときは 1〜10 本目も薄くする（SettingsOutline.predictRingsDimmed）
            SettingKey.PREDICT_RINGS_GROUP -> PredictRingsBox(
                stringResource(R.string.predict_rings_box), SettingsOutline.PREDICT_RINGS_ITEMS.filter(inner),
                dimmed = { SettingsOutline.predictRingsDimmed(it, s.predictRings, s.predictRingStyle == PredictRingStyle.ON_RANGE) },
            ) { inner -> item(inner) }
            // 高度の表示（試験。20261210-D03）: HUD の緑の線の囲み。全体が OFF なら中の項目を薄くする（押せる）。使っていない値も薄くする
            SettingKey.ALT_TAPE_GROUP -> PredictRingsBox(
                stringResource(R.string.alt_tape_box), SettingsOutline.ALT_TAPE_ITEMS.filter(inner),
                dimmed = { SettingsOutline.altTapeDimmed(it, s.altTape) }, color = HudColors.AltTape,
            ) { inner -> item(inner) }
            else -> item(k)
        }
    }

    // 20261212-D07: 開いたときはいちばん上（目次の下に、最後に選んだ欄）から。20261212-D08 から、目次で選んでもスクロールしない（欄を替えるだけ）
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // 凡例のダイアログ（20261212-D08）
    var legend by remember { mutableStateOf(false) }
    val sections = SettingsOutline.SECTIONS
    val presetColor = presetColor(s.travelMode)
    // 「設定ファイル」の欄の見出し（20261209-D05）: 閉じていても、2 行目に今の設定ファイルの識別名と設定ファイル名を出す
    // （「設定ファイル」/「自端末 ／ 自端末の設定」。ほかの設定ファイルを使っているときはシアン）
    val filesHead = stringResource(
        R.string.sec_files_head,
        if (files.activeId == null) mineShortOr(files.activeShortName) else files.activeShortName,
        files.activeName ?: stringResource(R.string.files_mine),
    )
    Box(modifier.fillMaxSize().background(HudColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            // ほかの設定ファイルを使っているときの帯（20261209-D04。いちばん上。スクロールしても見える）
            files.activeName?.let { SettingsFileUsingBand(it) }
            // 移動のプリセットの帯（スクロールしても見える。20261121-D03）
            PresetBand(
                s,
                language,
                onSelect = { m -> onChange { it.selectTravelMode(m) } },
                onReset = { if (s.bandResetConfirm() != null) dialog = PresetDialog.ResetFixed(s.travelMode, s.changedCount(s.travelMode)) },
                onResetCustom = { dialog = PresetDialog.ResetCustom(s.travelMode) },
                onCopy = { dialog = PresetDialog.Copy(s.travelMode) },
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 見出しの行（20261212-D08 から右の端に「凡例」。印の説明は画面に出さず、ダイアログで出す）
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (part in SettingsOutline.HEADER) when (part) {
                        SettingsOutline.HeaderPart.BACK -> HudButton(stringResource(R.string.back), onBack)
                        SettingsOutline.HeaderPart.TITLE -> Text(stringResource(R.string.settings_title), style = SectionTitle.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
                        SettingsOutline.HeaderPart.LEGEND -> HudButton(stringResource(R.string.settings_legend), { legend = true }, small = true)
                    }
                }
                Text(stringResource(R.string.settings_note), style = RowNote)
                // 目次の欄のボタンと、その下の絞り込みのボタン（20261212-D09）。どれか 1 つだけを選ぶ（選んだものを光らせる）
                val select: (SettingsView) -> Unit = { v ->
                    if (v != view) onView(v)
                    // 絞り込みは選び直すたびに出す項目を決め直す
                    selection.select(v)
                    view = selection.view
                    shownKeys = selection.shown
                }
                val newSections = SettingsFilter.newSections(newItems, devMode)
                Toc(
                    titles = sections.map { sectionTitle(it.id) },
                    selected = sections.indexOfFirst { (view as? SettingsView.Section)?.id == it.id },
                    marks = sections.map { it.id in newSections },
                    onJump = { i -> select(SettingsView.Section(sections[i].id)) },
                )
                FilterButtons(view, onSelect = select)
                // 選んだ欄と「設定を初期値に戻す」（20261212-D08 から、短い欄の下は空けない）
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                // 1 つの欄の中身（共通の値 → プリセットの値 → 試験。絞り込みのときは合う項目だけの欄）
                val sectionBody: @Composable (SettingsSectionDef) -> Unit = { sec ->
                    // 20261212-D06: どの欄も 共通の値 → プリセットの値 → 試験 の順。ないまとまりの小見出しは出さない
                    // 共通の値（小さな見出しのまとまり・細かい調整はその下）
                    if (sec.hasCommon) {
                        SubHeading(stringResource(R.string.settings_common_values), first = true)
                        // 共通の値で変えた値は黄色の枠と黄色の文字（20261121-D04。プリセットの値は黄色の反転）
                        CompositionLocalProvider(LocalCommonValue provides true) {
                            for (k in sec.common) item(k)
                            for (g in sec.commonGroups) {
                                MiniHeading(groupTitle(g.id))
                                for (k in g.items) item(k)
                            }
                            if (sec.commonFine.isNotEmpty()) {
                                MiniHeading(stringResource(R.string.settings_fine))
                                for (k in sec.commonFine) item(k)
                            }
                        }
                    }
                    // プリセットの値（小見出し「自動車の値」など。プリセットの色）
                    // 20261212-D09: 絞り込みでは細かい調整だけが残ることがある
                    if (sec.preset.isNotEmpty() || sec.presetFine.isNotEmpty()) {
                        SubHeading(stringResource(R.string.settings_preset_values, presetName(s.travelMode)), first = !sec.hasCommon, color = presetColor)
                        for (k in sec.preset) renderKey(k)
                        if (sec.presetFine.isNotEmpty()) {
                            MiniHeading(stringResource(R.string.settings_fine))
                            for (k in sec.presetFine) renderKey(k)
                        }
                    }
                    // 試験（20261212-D06。プリセットの値）
                    if (sec.experimental.isNotEmpty()) {
                        SubHeading(stringResource(R.string.settings_experimental), first = !sec.hasCommon && sec.preset.isEmpty() && sec.presetFine.isEmpty())
                        for (k in sec.experimental) renderKey(k)
                    }
                    for (k in sec.plain) item(k)
                }
                when (val v = view) {
                    is SettingsView.Section -> for (sec in SettingsOutline.shown(v.id)) {
                        Section(
                            sectionTitle(sec.id),
                            subtitle = if (sec.id == SettingsSectionId.FILES) filesHead else null,
                            subtitleColor = if (files.activeId == null) HudColors.Scale else HudColors.Predict,
                            onToc = { scope.launch { scroll.animateScrollTo(0) } },
                        ) {
                            // 縮尺の見出しのすぐ下に 1 回だけ: 「自動縮尺」は画面の AUTO のこと
                            if (sec.id == SettingsSectionId.RANGE) Text(stringResource(R.string.range_auto_meaning), style = RowNote)
                            sectionBody(sec)
                        }
                    }
                    // 絞り込み（20261212-D09）: 合う項目だけを、もとの欄の名前の小見出しの下にまとめる（欄の並びは目次と同じ）
                    else -> {
                        val secs = SettingsFilter.sections(shownKeys)
                        val n = shownKeys.count { it !in SettingsOutline.BOXES }
                        Section(
                            filterTitle(v),
                            subtitle = stringResource(R.string.filter_count, n),
                            onToc = { scope.launch { scroll.animateScrollTo(0) } },
                        ) {
                            if (secs.isEmpty()) Text(stringResource(R.string.filter_none), style = RowLabel)
                            for (sec in secs) {
                                FilterSectionHeading(sectionTitle(sec.id))
                                sectionBody(sec)
                            }
                        }
                    }
                }
                // 設定を初期値に戻す（いちばん下。全部のプリセットと共通の値。言語・閉じたセクション・スクロール位置は変えない）。
                // 20261121-D04 から、ほかの「初期値に戻す」と同じ形の確かめの枠を出してから
                Row(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                    HudButton(stringResource(R.string.reset_settings), { if (s.resetAllConfirm() == ConfirmKind.RESET_ALL) dialog = PresetDialog.ResetAll })
                }
                }
            }
        }
        // 凡例（20261212-D08）: 印の説明の 4 行
        if (legend) {
            AlertDialog(
                onDismissRequest = { legend = false },
                title = { Text(stringResource(R.string.settings_legend)) },
                text = { MarkLegend() },
                confirmButton = { TextButton(onClick = { legend = false }) { Text(stringResource(R.string.close)) } },
            )
        }
        // 「回数を 0 に戻す」の確かめ（20261212-D07）
        if (confirmResetCounts) {
            AlertDialog(
                onDismissRequest = { confirmResetCounts = false },
                title = { Text(stringResource(R.string.dev_reset_counts)) },
                text = { Text(stringResource(R.string.dev_reset_counts_confirm)) },
                confirmButton = { TextButton(onClick = { confirmResetCounts = false; onResetCounts() }) { Text(stringResource(R.string.dev_reset_counts_ok)) } },
                dismissButton = { TextButton(onClick = { confirmResetCounts = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        // 確かめの枠（画面の中。20261121-D03）
        dialog?.let { d ->
            PresetDialogBox(d, s, onDismiss = { dialog = null }) { next ->
                when (next) {
                    is PresetAction.Apply -> { onChange(next.f); dialog = null }
                    is PresetAction.ResetAll -> { onReset(); dialog = null }
                    is PresetAction.Ask -> dialog = next.dialog
                }
            }
        }
    }
}

// 移動のプリセットの名前と色（presetName・presetColor）は PresetLabels.kt（20261121-D05。メイン画面の上部バーでも使う）

@Composable
private fun sectionTitle(id: SettingsSectionId): String = stringResource(
    when (id) {
        SettingsSectionId.POSITION_HEADING -> R.string.sec_position_heading
        SettingsSectionId.REACH -> R.string.sec_reach
        SettingsSectionId.RANGE -> R.string.sec_range
        SettingsSectionId.WP -> R.string.sec_wp
        SettingsSectionId.NUMBERS -> R.string.sec_display
        SettingsSectionId.TRACK -> R.string.sec_rings_track
        SettingsSectionId.MAP -> R.string.sec_map_layers
        SettingsSectionId.LANDMARKS -> R.string.sec_landmarks
        SettingsSectionId.ALT -> R.string.sec_alt
        SettingsSectionId.PREDICT -> R.string.sec_predict
        SettingsSectionId.LOOK -> R.string.sec_look
        SettingsSectionId.OTHER -> R.string.sec_other
        SettingsSectionId.FILES -> R.string.sec_files
        SettingsSectionId.INFO -> R.string.sec_info
    },
)

/** 見え方の欄の小さな見出し（20261212-D06） */
@Composable
private fun groupTitle(id: SettingsGroupId): String = stringResource(
    when (id) {
        SettingsGroupId.COLOR -> R.string.group_color
        SettingsGroupId.OPACITY -> R.string.group_opacity
        SettingsGroupId.BRIGHTNESS -> R.string.group_brightness
        SettingsGroupId.SIZE -> R.string.group_size
    },
)

// ---- 移動のプリセットの帯と確かめの枠（20261121-D03）----

/**
 * 移動のプリセットの帯（設定画面のいちばん上。スクロールしても見える）。
 * 1 行目: プリセットのボタン（変えた所があれば小さな「•」。選んでいるボタンの枠はプリセットの色）。
 * 2 行目: 色の点・「今：自動車」・カスタムなら元・「変えた所 3」（黄色の反転）か「初期値のまま」。
 * 3 行目: 自動車・歩行は「初期値に戻す」（変えた所がないときは押せない）、カスタムは「コピーする…」「初期値に戻す…」
 */
@Composable
private fun PresetBand(s: NavSettings, language: LanguageMode, onSelect: (TravelMode) -> Unit, onReset: () -> Unit, onResetCustom: () -> Unit, onCopy: () -> Unit) {
    val mode = s.travelMode
    val count = s.changedCount(mode)
    val custom = mode.customIndex != null
    Column(
        Modifier
            .fillMaxWidth()
            .background(HudColors.Background)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 幅 360dp でも 1 行に入るように、ボタンは小さめ（入らなければ折り返す）
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (m in TravelMode.entries) PresetButton(presetName(m), m == mode, presetColor(m), s.changedCount(m) > 0) { onSelect(m) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.align(Alignment.CenterVertically).size(10.dp).background(presetColor(mode), CircleShape))
            Text(stringResource(R.string.band_now, presetName(mode)), style = RowLabel, modifier = Modifier.align(Alignment.CenterVertically))
            if (custom) {
                val base = presetName(s.baseOf(mode))
                val copied = s.customCopied.getOrNull(mode.customIndex!!) == true
                Text(
                    stringResource(if (copied) R.string.band_origin_copied else R.string.band_origin_default, base),
                    style = RowNote.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
        // 変えた所の数（20261121-D04）: 「歩行 変えた所 2 ｜ 共通 変えた所 3」。プリセットは黄色の反転、共通は黄色の枠。0 なら「初期値のまま」
        val common = s.commonChangedCount(language)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(presetName(mode), style = RowNote.copy(fontSize = 12.sp, color = HudColors.Scale), modifier = Modifier.align(Alignment.CenterVertically))
            if (count > 0) {
                ChangedText(stringResource(R.string.band_changed, count), Modifier.align(Alignment.CenterVertically))
            } else {
                Text(stringResource(R.string.band_unchanged), style = RowNote.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
            }
            Text("｜", style = RowNote.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
            Text(stringResource(R.string.band_common), style = RowNote.copy(fontSize = 12.sp, color = HudColors.Scale), modifier = Modifier.align(Alignment.CenterVertically))
            if (common > 0) {
                ChangedText(stringResource(R.string.band_changed, common), Modifier.align(Alignment.CenterVertically), outline = true)
            } else {
                Text(stringResource(R.string.band_unchanged), style = RowNote.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (custom) {
                HudButton(stringResource(R.string.band_copy), onCopy, small = true)
                HudButton(stringResource(R.string.band_reset_custom), onResetCustom, small = true)
            } else {
                HudButton(stringResource(R.string.band_reset), onReset, enabled = count > 0, small = true)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Frame))
    }
}

/** 帯のプリセットのボタン: 選んでいるときはプリセットの色の太い枠。変えた所があれば名前の右に小さな「•」 */
@Composable
private fun PresetButton(text: String, on: Boolean, color: Color, changed: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        Modifier
            .border(if (on) SelectedFrame else 1.dp, if (on) color else HudColors.WpDisabled, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = ValueText.copy(fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal))
        if (changed) Text("•", style = ValueText.copy(fontSize = 12.sp, color = HudColors.Changed, fontWeight = FontWeight.Bold))
    }
}

/**
 * 共通の値の項目を描いている間 true（20261121-D04）。変えた値の強調を、プリセットの値の黄色の反転ではなく、黄色の枠と黄色の文字にする
 */
private val LocalCommonValue = staticCompositionLocalOf { false }

/**
 * 変えた値の強調の文字: プリセットの値は黄色の地に黒の太字、共通の値（outline）は黄色の枠に黄色の太字（地は塗らない。20261121-D04）
 */
@Composable
private fun ChangedText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = ValueText.copy(fontSize = 13.sp), outline: Boolean = LocalCommonValue.current,
) {
    val shape = RoundedCornerShape(3.dp)
    Text(
        text,
        style = style.copy(color = if (outline) HudColors.Changed else Color.Black, fontWeight = FontWeight.Bold),
        modifier = (if (outline) modifier.border(1.5.dp, HudColors.Changed, shape) else modifier.background(HudColors.Changed, shape))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 確かめの枠の種類 */
private sealed interface PresetDialog {
    /** 自動車・歩行を初期値に戻す */
    data class ResetFixed(val mode: TravelMode, val count: Int) : PresetDialog
    /** カスタムを初期値に戻す（自動車の初期値・歩行の初期値を選ぶ） */
    data class ResetCustom(val mode: TravelMode) : PresetDialog
    /** カスタムにコピーする（今の自動車・今の歩行を選ぶ） */
    data class Copy(val mode: TravelMode) : PresetDialog
    /** コピーするとき、そのカスタムに変えた所があれば上書きの確かめ */
    data class CopyOverwrite(val mode: TravelMode, val src: TravelMode, val count: Int) : PresetDialog
    /** 設定を初期値に戻す（全部のプリセットと共通の値。20261121-D04） */
    data object ResetAll : PresetDialog
}

/** 確かめの枠のボタンを押したとき: 設定を変えて閉じる（Apply）か、次の確かめへ（Ask） */
private sealed interface PresetAction {
    data class Apply(val f: (NavSettings) -> NavSettings) : PresetAction
    data class Ask(val dialog: PresetDialog) : PresetAction
    /** 設定を初期値に戻す（NavViewModel.resetSettings） */
    data object ResetAll : PresetAction
}

/** 確かめの枠（画面の中に重ねる）: 文と、縦に並べたボタン（いちばん下は「やめる」） */
@Composable
private fun PresetDialogBox(d: PresetDialog, s: NavSettings, onDismiss: () -> Unit, onAction: (PresetAction) -> Unit) {
    val name = presetName(d.modeOf())
    val (text, buttons) = when (d) {
        is PresetDialog.ResetFixed -> stringResource(R.string.dialog_reset_fixed, name, d.count) to listOf(
            DialogButtonSpec(stringResource(R.string.band_reset), null) { onAction(PresetAction.Apply { it.resetPreset(d.mode) }) },
        )
        is PresetDialog.ResetCustom -> stringResource(R.string.dialog_reset_custom, name) to TravelMode.FIXED.map { base ->
            DialogButtonSpec(stringResource(R.string.dialog_defaults_of, presetName(base)), null) { onAction(PresetAction.Apply { it.resetCustom(d.mode, base) }) }
        }
        is PresetDialog.Copy -> stringResource(R.string.dialog_copy, name) to TravelMode.FIXED.map { src ->
            val n = s.changedCount(src)
            DialogButtonSpec(
                stringResource(R.string.dialog_copy_now, presetName(src)),
                if (n > 0) stringResource(R.string.dialog_copy_with, n) else stringResource(R.string.dialog_copy_plain),
            ) {
                // そのカスタムに変えた所があれば、上書きの確かめ。なければそのまま入れる
                val mine = s.changedCount(d.mode)
                onAction(
                    if (s.copyConfirm(d.mode) == ConfirmKind.COPY_OVERWRITE) PresetAction.Ask(PresetDialog.CopyOverwrite(d.mode, src, mine))
                    else PresetAction.Apply { it.copyToCustom(d.mode, src) },
                )
            }
        }
        PresetDialog.ResetAll -> stringResource(R.string.dialog_reset_all) to listOf(
            DialogButtonSpec(stringResource(R.string.band_reset), null) { onAction(PresetAction.ResetAll) },
        )
        is PresetDialog.CopyOverwrite -> stringResource(R.string.dialog_copy_overwrite, name, d.count, presetName(d.src)) to listOf(
            DialogButtonSpec(stringResource(R.string.dialog_copy_ok), null) { onAction(PresetAction.Apply { it.copyToCustom(d.mode, d.src) }) },
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .background(HudColors.Background, RoundedCornerShape(8.dp))
                .border(1.dp, if (d == PresetDialog.ResetAll) HudColors.Scale else presetColor(d.modeOf()), RoundedCornerShape(8.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text, style = RowLabel.copy(lineHeight = 20.sp))
            for (b in buttons) DialogButton(b)
            DialogButton(DialogButtonSpec(stringResource(R.string.dialog_cancel), null, onDismiss))
        }
    }
}

private fun PresetDialog.modeOf(): TravelMode = when (this) {
    PresetDialog.ResetAll -> TravelMode.CAR
    is PresetDialog.ResetFixed -> mode
    is PresetDialog.ResetCustom -> mode
    is PresetDialog.Copy -> mode
    is PresetDialog.CopyOverwrite -> mode
}

private class DialogButtonSpec(val text: String, val sub: String?, val onClick: () -> Unit)

/** 確かめの枠のボタン（幅いっぱい。sub があれば下に小さく） */
@Composable
private fun DialogButton(b: DialogButtonSpec) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.Scale, RoundedCornerShape(4.dp))
            .clickable(onClick = b.onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(b.text, style = RowLabel.copy(fontWeight = FontWeight.Bold))
        b.sub?.let { Text(it, style = RowNote.copy(fontSize = 12.sp)) }
    }
}

/**
 * 測位と方位の囲み（20261121-D03）: 左にその色の線と札（GPS / TRK。HUD の HDG の付記と同じ色）、題名、中に項目。
 * used が false（方位の出し方が GPS のときの「位置から求める向き」）は薄くして「使わない」と出す（変えることはできる）
 */
@Composable
private fun HeadingBox(title: String, tag: String, color: Color, used: Boolean, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (used) 1f else 0.45f)
            .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                tag,
                style = ValueText.copy(fontSize = 11.sp, color = color, fontWeight = FontWeight.Bold),
                modifier = Modifier.border(1.dp, color, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
            )
            Text(title, style = RowLabel.copy(fontWeight = FontWeight.Bold))
            if (!used) Text(stringResource(R.string.box_not_used), style = RowNote.copy(fontSize = 12.sp))
        }
        content()
    }
}

/**
 * 予測の線のまとまり（試験。20261208-D01）: 左にシアンの縦線、小見出し「予測の線（試験）」、オン / オフ、その下に 4 つの項目。
 * オフのときは 4 つの項目だけを薄くする（押せる。HeadingBox の「使わない」と同じ薄さ）。content(false) がオン / オフ、content(true) が 4 つ
 */
@Composable
private fun PredictBox(title: String, on: Boolean, content: @Composable (detail: Boolean) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(HudColors.Predict, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = RowLabel.copy(fontWeight = FontWeight.Bold))
        content(false)
        Column(Modifier.fillMaxWidth().alpha(if (on) 1f else 0.45f), verticalArrangement = Arrangement.spacedBy(8.dp)) { content(true) }
    }
}

/**
 * 予測の距離環の囲み（20261210-D02 から。前は PredictBox）: 見た目は予測の線の囲みと同じ（左にシアンの縦線・小見出し）。
 * 項目ごとに薄くするかを dimmed で決める（押せる。薄さは PredictBox と同じ）
 */
@Composable
private fun PredictRingsBox(
    title: String, items: List<SettingKey>, dimmed: (SettingKey) -> Boolean, color: Color = HudColors.Predict, item: @Composable (SettingKey) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = RowLabel.copy(fontWeight = FontWeight.Bold))
        for (k in items) {
            Box(Modifier.fillMaxWidth().alpha(if (dimmed(k)) 0.45f else 1f)) { item(k) }
        }
    }
}

/**
 * 予測の距離環の 1 本の枠（20261209-D01）: 名前（「1 本目」と初期値「（初期値：ON・30 分）」）、右に ON / OFF のスイッチと、何分後かの − / ＋。
 * 初期値から変えた所（ON / OFF・分）は、それぞれ黄色で強調する
 */
@Composable
private fun RingSlotRow(
    label: String, now: PredictRing, default: PredictRing, minutesText: @Composable (Int) -> String,
    onToggle: (Boolean) -> Unit, onStep: (Int) -> Unit,
) {
    val value = minutesText(now.min)
    val defaultText = stringResource(R.string.predict_ring_default, if (default.on) "ON" else "OFF", minutesText(default.min))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) { Label(label, null, true, defaultText) }
        SettingsSwitch(now.on, true, now.on != default.on, onToggle)
        HudButton("−", { onStep(-1) }, small = true)
        Box(Modifier.widthIn(min = 60.dp), contentAlignment = Alignment.Center) {
            if (now.min != default.min) ChangedText(value, style = ValueText) else Text(value, style = ValueText, textAlign = TextAlign.Center)
        }
        HudButton("＋", { onStep(1) }, small = true)
    }
}

/** 「細かい調整」の小さな見出し（プリセットの値・共通の値の中。20261121-D03） */
@Composable
private fun MiniHeading(text: String) {
    Text(text, style = RowNote.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
}

/** GitHub のリポジトリ（「情報」の欄のライセンス・チートシート・ファイル形式の説明のリンク先）。ファイルは main ブランチのものを開く */
private const val REPO_URL = "https://github.com/eightbrows/NavHUD"

/** 公式サイト（GpsLogger の「情報」の欄と同じ） */
private const val WEBSITE_URL = "https://eightbrows.github.io/"

/** 地図・ランドマークの表の列の見出し: OFF ／ 〜5k ／ 〜10k ／ 〜25k ／ 〜50k ／ 〜100k（SettingsOutline.TABLE_COLUMNS の順） */
@Composable
internal fun mapRangeLabel(r: MapRange): String = stringResource(
    when (r) {
        MapRange.OFF -> R.string.map_range_off
        MapRange.UPTO_5KM -> R.string.map_range_5
        MapRange.UPTO_10KM -> R.string.map_range_10
        MapRange.UPTO_25KM -> R.string.map_range_25
        MapRange.UPTO_50KM -> R.string.map_range_50
        MapRange.UPTO_100KM -> R.string.map_range_100
    },
)

internal fun landmarkLabel(item: LandmarkItem): Int = when (item) {
    LandmarkItem.AIRPORT_CIVIL_LARGE -> R.string.landmark_airport_civil_large
    LandmarkItem.AIRPORT_CIVIL_SMALL -> R.string.landmark_airport_civil_small
    LandmarkItem.AIRPORT_MIL_LARGE -> R.string.landmark_airport_mil_large
    LandmarkItem.AIRPORT_MIL_SMALL -> R.string.landmark_airport_mil_small
    LandmarkItem.AIRPORT_AREA -> R.string.landmark_airport_area
    LandmarkItem.AIRPORT_CODE -> R.string.landmark_airport_code
    LandmarkItem.RUNWAY -> R.string.landmark_runway
    LandmarkItem.RUNWAY_EXT -> R.string.landmark_runway_ext
    LandmarkItem.PEAK_HIGH -> R.string.landmark_peak_high
    LandmarkItem.PEAK_MID -> R.string.landmark_peak_mid
    LandmarkItem.PEAK_LOW -> R.string.landmark_peak_low
}

internal fun mapItemLabel(item: MapItem): Int = when (item) {
    MapItem.COASTLINE -> R.string.map_layer_coastline
    MapItem.PREF_BOUNDARY -> R.string.map_layer_pref_boundary
    MapItem.MUNI_BOUNDARY -> R.string.map_layer_muni_boundary
    MapItem.MOTORWAY -> R.string.map_item_motorway
    MapItem.OTHER_MOTORWAY -> R.string.map_item_other_motorway
    MapItem.NATIONAL_ROAD -> R.string.map_item_national_road
    MapItem.PREF_ROAD -> R.string.map_item_pref_road
    MapItem.SHINKANSEN -> R.string.map_item_shinkansen
    MapItem.RAILWAY -> R.string.map_layer_railway
    MapItem.WATER -> R.string.map_item_water
    MapItem.FERRY -> R.string.map_layer_ferry
}

/** 山頂の出典（国土地理院「日本の主な山岳標高（1003山）」のページ。CSV はこのページから取る） */
private const val PEAK_SOURCE_URL = "https://www.gsi.go.jp/kihonjohochousa/kihonjohochousa41139.html"

/** 空港の略号と自衛隊・米軍の飛行場の出典（OurAirports のデータのページ。パブリックドメイン） */
private const val OURAIRPORTS_URL = "https://ourairports.com/data/"

/** 空港の出典（国土数値情報「空港データ」のページ。2020 年版もこのページから取る） */
private const val AIRPORT_SOURCE_URL = "https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-C28-2021.html"

/** 地上高の最高標高の出典（国土数値情報「標高・傾斜度5次メッシュ（G04-d）」のページ。2011 年度版。20261025-D07） */
private const val ELEVATION_SOURCE_URL = "https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-G04-d.html"

/** 背景地図の出典（国土地理院「地球地図日本」のページ） */
private const val BASEMAP_SOURCE_URL = "https://www.gsi.go.jp/kankyochiri/gm_jpn.html"

/**
 * 決まった値から選ぶ項目の ＋ / −: 今の値（選べる値にないときは、それ以上で最初の値）から、d つ隣の値にする（端では止まる）。
 */
private fun <T : Comparable<T>> stepChoice(choices: List<T>, current: T, d: Int): T {
    val i = choices.indexOfFirst { it >= current }.let { if (it < 0) choices.lastIndex else it }
    return choices[(i + d).coerceIn(0, choices.lastIndex)]
}

// 数値は端末の言語によらず同じ書き方（Locale.US）で文字にしてから、言語ごとの単位の書き方に入れる
private fun kmh(kmh: Int) = "$kmh km/h"

private fun deg(d: Float) = "%.0f°".format(Locale.US, d)

/** m/s（高度の表示の V/S の振れ幅。0.2 → 「0.2 m/s」、2.0 → 「2 m/s」。20261210-D03） */
private fun mps(v: Double) = (if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()) + " m/s"

@Composable
private fun seconds(sec: Int) = stringResource(R.string.value_seconds, sec.toString())

/** 秒（小数。0.5 秒は「0.5 秒」、2.0 秒は「2 秒」。20261208-D01） */
@Composable
private fun secondsD(sec: Double) = stringResource(R.string.value_seconds, if (sec % 1.0 == 0.0) sec.toInt().toString() else sec.toString())

/** 分（予測の距離環。「30 分」「30 min」。20261209-D01） */
@Composable
private fun minutes(min: Int) = stringResource(R.string.value_minutes, min.toString())

private fun pct(p: Int) = "$p%"

/** 進み具合の係数の文字（0.60 の形） */
private fun factor(f: Double) = "%.2f".format(Locale.US, f)

/** % の選ぶボタン（「70%」など）。20261103-D02 */
private fun percentChoices(values: List<Int>): List<Pair<String, Int>> = values.map { pct(it) to it }

// 設定画面の距離は、m は数字だけ、km は「k」（距離環の文字と同じ書き方。20261020-D02）
private fun meters(m: Number) = "%.0f".format(Locale.US, m.toDouble())

/** 縮尺の段 [m] の表示: 自機から 1 つ目の距離環の距離（段の 1/2）を、距離環の文字と同じ書き方で（25 / 250 / 2.5k / 100k） */
private fun r1Label(rangeM: Double) = HudFormat.ringLabel(rangeM / 2)

@Composable
private fun count(n: Int) = stringResource(R.string.value_count, n.toString())

/**
 * 目次: セクションの見出しを、選択肢と同じ形のボタンで並べる（折り返す）。押すと、その欄だけを出して見出しまでスクロールする（20261212-D07）。
 * 選んでいる欄のボタンは選択肢と同じく水色の枠
 */
@Composable
private fun Toc(titles: List<String>, selected: Int, marks: List<Boolean>, onJump: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_toc), style = RowNote)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val mixed = mixedScripts(titles)
            // NEW の項目がある欄は、ボタンの中に小さな「NEW」（20261212-D09）
            titles.forEachIndexed { i, t -> Chip(t, on = i == selected, cjkHeight = mixed, badge = marks.getOrElse(i) { false }) { onJump(i) } }
        }
    }
}

/**
 * 絞り込みのボタン（20261212-D09。目次の下。目次と同じくスクロールの中）: 1 行目がタグ（#見え方・#WP・#高度・#予測）、
 * 2 行目が状態（変えた項目・試験・廃止予定・新しい項目）。目次の欄のボタンと合わせて、どれか 1 つだけを選ぶ
 */
@Composable
private fun FilterButtons(view: SettingsView, onSelect: (SettingsView) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_filter), style = RowNote)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (b in SettingsFilter.TAG_BUTTONS) Chip(filterTitle(b), on = view == b, cjkHeight = true) { onSelect(b) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (b in SettingsFilter.STATE_BUTTONS) Chip(filterTitle(b), on = view == b, cjkHeight = true) { onSelect(b) }
        }
    }
}

/** 絞り込みの名前（ボタンと、絞り込みの枠の見出し） */
@Composable
private fun filterTitle(v: SettingsView): String = when (v) {
    is SettingsView.Section -> sectionTitle(v.id)
    is SettingsView.Tag -> stringResource(
        when (v.tag) {
            SettingsTag.LOOK -> R.string.filter_tag_look
            SettingsTag.WP -> R.string.filter_tag_wp
            SettingsTag.ALT -> R.string.filter_tag_alt
            SettingsTag.PREDICT -> R.string.filter_tag_predict
        },
    )
    is SettingsView.State -> stringResource(
        when (v.state) {
            SettingsState.CHANGED -> R.string.filter_changed
            SettingsState.EXPERIMENTAL -> R.string.filter_experimental
            SettingsState.NEW -> R.string.filter_new
        },
    )
}

/** 絞り込みの枠の中の、もとの欄の名前の小見出し（20261212-D09。下に線） */
@Composable
private fun FilterSectionHeading(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, style = SectionTitle.copy(fontWeight = FontWeight.Bold))
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Scale))
    }
}

/** 小さな「NEW」（20261212-D09） */
@Composable
private fun NewMark(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.new_mark), style = NewText, modifier = modifier)
}

/**
 * セクションの枠（全体を線で囲む）。見出しの右に「▲ 目次」（押すと、いちばん上の目次に戻る）。
 * 20261212-D07 から開く・閉じるはない（目次で選んだ欄だけを出す）
 */
@Composable
private fun Section(
    title: String,
    onToc: () -> Unit,
    modifier: Modifier = Modifier,
    /** 見出しの 2 行目（20261209-D05。「設定ファイル」の欄の、今の設定ファイル） */
    subtitle: String? = null,
    subtitleColor: Color = HudColors.Scale,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.WpReached, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).heightIn(min = 36.dp), verticalArrangement = Arrangement.Center) {
                Text(title, style = SectionTitle)
                subtitle?.let { Text(it, style = SectionTitle.copy(fontSize = 14.sp, color = subtitleColor)) }
            }
            Chip(stringResource(R.string.back_to_toc), on = false, compact = true, onClick = onToc)
        }
        content()
    }
}

/** セクションの中の小見出し（「細かい調整」・権限・情報・データの出典）。右に細い線。たたまない */
@Composable
private fun SubHeading(text: String, first: Boolean = false, color: Color = HudColors.ScaleDim) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, style = SectionTitle.copy(fontSize = 13.sp, color = color))
        Box(Modifier.weight(1f).height(1.dp).background(HudColors.WpReached))
    }
}

/**
 * 項目の名前の行: 名前と「（初期値：…）」を 1 行に並べる（幅が足りないときだけ、初期値を次の行に送る）。
 * defaultText は初期値の値の文字（null なら初期値を書かない）。
 */
@Composable
private fun NameLine(text: String, defaultText: String?, enabled: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = if (enabled) RowLabel else RowLabel.copy(color = HudColors.WpReached), modifier = Modifier.align(Alignment.CenterVertically))
        // 設定を変えた回数（20261212-D07。開発者モードのとき。「×3」）
        LocalCountLabel.current?.let { Text(it, style = CountText, modifier = Modifier.align(Alignment.CenterVertically)) }
        // 新しい項目（20261212-D09）
        if (LocalNewMark.current) NewMark(Modifier.align(Alignment.CenterVertically))
        defaultText?.let { Text(stringResource(R.string.default_value, it), style = RowNote, modifier = Modifier.align(Alignment.CenterVertically)) }
    }
}

/** 項目の名前の行（名前と初期値）と、その下の補足文 */
@Composable
private fun Label(text: String, note: String? = null, enabled: Boolean = true, defaultText: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        NameLine(text, defaultText, enabled)
        note?.let { Text(it, style = RowNote) }
    }
}

/** 権限の1行: 名前と補足文、右に今の状態（未許可は警告の色）。押すと、端末のこのアプリの設定画面が開く。 */
@Composable
private fun PermissionRow(label: String, note: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) { Label(label, note) }
        Text(
            stringResource(if (granted) R.string.perm_status_granted else R.string.perm_status_denied),
            style = ValueText.copy(color = if (granted) HudColors.Scale else HudColors.Warning),
            textAlign = TextAlign.End,
        )
    }
}

/** 情報の1行: 左に項目名、右に値。url があればリンク（下線と ↗ を付け、押すとブラウザで開く）。 */
@Composable
private fun InfoRow(label: String, value: String, url: String? = null) {
    val uriHandler = LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            // 開けるアプリ（ブラウザ）がない端末では何もしない
            .then(if (url == null) Modifier else Modifier.clickable { runCatching { uriHandler.openUri(url) } }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) { Label(label) }
        if (url == null) {
            Text(value, style = ValueText, textAlign = TextAlign.End)
        } else {
            Text(value, style = ValueText.copy(textDecoration = TextDecoration.Underline), textAlign = TextAlign.End)
            Text("↗", style = ValueText)
        }
    }
}

/** 情報の、アドレスの長いリンク（20261102-D01）: 項目名の下に URL（下線と ↗。押すとブラウザで開く。データの出典の URL と同じ） */
@Composable
private fun InfoLinkBlock(label: String, url: String) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Label(label)
        Text(
            "$url ↗",
            style = RowLabel.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable { runCatching { uriHandler.openUri(url) } },
        )
    }
}

/**
 * データの出典の 1 つ分（20261023-D01。20261024-D02 で短くした）: タイトル（データの名前。太字）・組織名・URL（下線。押すとブラウザで開く）・
 * ライセンス（規約の名前と、最新の規約を参照してほしい一文）・使用箇所（このアプリで使っている所）・「〜をもとに作成」の文 attribution（なければ書かない）
 */
@Composable
private fun SourceBlock(title: String, org: String, url: String, license: String, use: String, attribution: String?) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = RowLabel.copy(fontWeight = FontWeight.Bold))
        Text(org, style = RowLabel.copy(fontSize = 13.sp))
        Text(
            "$url ↗",
            style = RowLabel.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable { runCatching { uriHandler.openUri(url) } },
        )
        Text(stringResource(R.string.src_license_fmt, license), style = RowNote)
        Text(stringResource(R.string.src_use_fmt, use), style = RowNote)
        attribution?.let { Text(it, style = RowNote) }
    }
}

@Composable
private fun <T> Choice(
    label: String,
    options: List<Pair<String, T>>,
    selected: T?,
    note: String? = null,
    enabled: Boolean = true,
    /** 初期値（選ぶ項目）。そのボタンを塗り、名前の行に「（初期値：…）」と書く。null なら塗らない */
    default: T? = null,
    /** 名前の行の初期値の文字（null なら default のボタンの文字） */
    defaultText: String? = null,
    /** 初期値から変えた値（選んでいるボタンを黄色の反転。20261121-D03） */
    changed: Boolean = false,
    onSelect: (T) -> Unit,
) {
    val mixed = mixedScripts(options.map { it.first })
    val defText = defaultText ?: options.firstOrNull { it.second == default }?.first
    val buttons: @Composable () -> Unit = {
        // ボタンが 2 行以上になるときも、各行を右端にそろえる（20261104-D01）
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((text, value) in options) {
                Chip(text, value == selected, enabled, isDefault = default != null && value == default, cjkHeight = mixed, changed = changed) { onSelect(value) }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // 名前は左、ボタンの列は右端。収まらないときは名前を上の行（左）に、ボタンの列をその下の行（右端）に置く（20261104-D01）
        NameAndButtons(name = { NameLine(label, defText, enabled) }, buttons = buttons)
        note?.let { Text(it, style = RowNote) }
    }
}

/**
 * 名前とボタンの列: 1 行に収まれば同じ行に置き、ボタンの列を右端に揃える。
 * 収まらなければ、ボタンの列を名前の下の行の右端に置く（20261104-D01。前は項目によって左に寄せていた）。
 */
@Composable
private fun NameAndButtons(name: @Composable () -> Unit, buttons: @Composable () -> Unit) {
    Layout(content = { Box { name() }; Box { buttons() } }) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val rowGap = 4.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val n = measurables[0].measure(loose)
        val b = measurables[1].measure(loose)
        val width = constraints.maxWidth
        if (n.width + gap + b.width <= width) {
            val h = maxOf(n.height, b.height)
            layout(width, h) {
                n.placeRelative(0, (h - n.height) / 2)
                b.placeRelative(width - b.width, (h - b.height) / 2)
            }
        } else {
            layout(width, n.height + rowGap + b.height) {
                n.placeRelative(0, 0)
                b.placeRelative(width - b.width, n.height + rowGap)
            }
        }
    }
}

/** 縮尺の段のマスの幅（6 列。「2.5k」「100k」が入る幅） */
private val RangeCellWidth = 46.dp

/**
 * 縮尺の段を選ぶ 6 列のマス（20261104-D02）: 名前は上の行の左、マスはその下の行に右寄せ。
 * 上の行が R1 25 / 50 / 100 / 250 / 500 / 1k、下の行が 2.5k / 5k / 10k / 25k / 50k / 100k。choicesKm にない段のマスは空ける（列を揃える）。
 * ボタンの見た目は選ぶボタンと同じ（初期値は塗り、選んでいる段は水色の枠と点）
 */
@Composable
private fun RangeGrid(
    label: String, note: String?, choicesKm: List<Double>,
    isOn: (Double) -> Boolean, isDefault: (Double) -> Boolean,
    /** 名前の行の初期値の文字（20261121-D03） */
    defaultText: String? = null,
    /** 初期値から変えた値（選んでいるマスを黄色の反転） */
    changed: Boolean = false,
    onTap: (Double) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(label, note, defaultText = defaultText)
        Column(Modifier.align(Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in SettingsOutline.rangeGridSlots(choicesKm).chunked(SettingsOutline.RANGE_GRID_COLUMNS)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (km in row) {
                        Box(Modifier.width(RangeCellWidth)) {
                            if (km != null) Chip(r1Label(km * 1000), isOn(km), compact = true, isDefault = isDefault(km), fillWidth = true, changed = changed) { onTap(km) }
                        }
                    }
                }
            }
        }
    }
}

/** 表のマスの幅と高さ（押しやすさのため高さは 36dp 以上） */
private val TableCellWidth = 34.dp
private val TableCellHeight = 36.dp

/**
 * 地図・ランドマークの「どの縮尺まで描くか」の表（20261104-D02）。行が項目、列が OFF / 〜5k / 〜10k / 〜25k / 〜50k / 〜100k
 * （列の見出しは表の上に 1 回だけ）。マスは丸のボタン: 今の値は水色の丸（中を塗る）、初期値のマスは灰色の塗り。
 * 項目の名前は左の残りの幅で折り返す。enabled が false（背景地図が OFF）のときは暗くして押せない（値は残る）
 */
@Composable
private fun RangeTable(
    labels: List<String>,
    current: List<MapRange>,
    defaults: List<MapRange>,
    enabled: Boolean,
    /** 行ごとの設定を変えた回数の文字（20261212-D07。開発者モードのとき「×3」。null は出さない） */
    counts: List<String?> = emptyList(),
    onSelect: (Int, MapRange) -> Unit,
) {
    val head = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = if (enabled) HudColors.ScaleDim else HudColors.WpReached)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f))
            for (c in SettingsOutline.TABLE_COLUMNS) {
                Box(Modifier.width(TableCellWidth), contentAlignment = Alignment.Center) {
                    Text(mapRangeLabel(c), style = head, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                }
            }
        }
        for (i in labels.indices) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Frame))
            Row(Modifier.fillMaxWidth().heightIn(min = TableCellHeight), verticalAlignment = Alignment.CenterVertically) {
                // 項目の名前と、その下に「（初期値：〜100k）」（20261121-D03）
                Column(Modifier.weight(1f).padding(end = 4.dp, top = 2.dp, bottom = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            labels[i],
                            style = RowLabel.copy(fontSize = 13.sp, lineHeight = 16.sp, color = if (enabled) HudColors.Scale else HudColors.WpReached),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        counts.getOrNull(i)?.let { Text(it, style = CountText) }
                    }
                    Text(stringResource(R.string.default_value, mapRangeLabel(defaults[i])), style = RowNote.copy(fontSize = 10.sp, lineHeight = 12.sp))
                }
                val changed = current[i] != defaults[i]
                for (cell in SettingsOutline.tableRow(current[i], defaults[i])) {
                    RadioCell(cell.selected, cell.isDefault, enabled, changed = changed && cell.selected) { onSelect(i, cell.column) }
                }
            }
        }
    }
}

/** 表の 1 マス: 丸（今の値は水色の太い輪と中の点）。初期値のマスは灰色で塗る */
@Composable
private fun RadioCell(selected: Boolean, isDefault: Boolean, enabled: Boolean, changed: Boolean = false, onClick: () -> Unit) {
    val mark = if (enabled) HudColors.SettingsSelected else HudColors.SettingsSelectedDim
    val ring = if (enabled) HudColors.WpDisabled else HudColors.WpReached
    Box(
        Modifier.size(TableCellWidth, TableCellHeight).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isDefault) {
            Box(
                Modifier
                    .size(TableCellWidth - 4.dp, TableCellHeight - 6.dp)
                    .background(if (enabled) HudColors.SettingsDefaultCell else HudColors.SettingsDefaultCellDim, RoundedCornerShape(4.dp)),
            )
        }
        // 初期値から変えた行の選んでいるマス（20261121-D03）: 黄色の地に黒の点（ほかの強調と同じ形）。
        // 共通の値なら黄色の枠に黄色の点（20261121-D04。今は表は全部プリセットの値）
        if (changed && LocalCommonValue.current) {
            Box(Modifier.size(22.dp).border(2.dp, HudColors.Changed, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(9.dp).background(HudColors.Changed, CircleShape))
            }
        } else if (changed) {
            Box(Modifier.size(22.dp).background(HudColors.Changed, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(9.dp).background(Color.Black, CircleShape))
            }
        } else {
            Box(
                Modifier.size(18.dp).border(if (selected) 2.dp else 1.dp, if (selected) mark else ring, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Box(Modifier.size(8.dp).background(mark, CircleShape))
            }
        }
    }
}

/** 選んでいる値の印の点（水色。塗ったボタンの上でも見えるよう、背景の色のふちを付ける） */
@Composable
private fun SelectedDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .background(HudColors.Background, CircleShape)
            .padding(1.5.dp)
            .background(color, CircleShape),
    )
}

/** 選んでいるボタンの水色の枠の太さ（仮。20261021-D01） */
private val SelectedFrame = 2.5.dp

/**
 * 選ぶボタン（20261021-D01 で初期値と選んでいる値の見た目を入れ替えた）。
 * - isDefault（初期値）: テーマの色で塗る（反転表示）
 * - on（今選んでいる）: 水色の太い枠と、右上の水色の点
 * - 初期値を選んでいるとき: 塗り＋水色の太い枠＋点
 * 押せないとき（自動車の固定値・背景地図が OFF）は、塗りと文字をグレー、水色を暗い水色にする
 */
@Composable
private fun Chip(
    text: String, on: Boolean, enabled: Boolean = true, compact: Boolean = false, isDefault: Boolean = false,
    /** 日本語の字体の文字のボタンと同じ並びにあるとき true: 英字だけのボタンも、日本語の字体の文字と同じ高さにする（20261024-D08） */
    cjkHeight: Boolean = false,
    /** 親の幅いっぱいにする（縮尺の段のマス。文字は真ん中） */
    fillWidth: Boolean = false,
    /** 初期値から変えた値の項目（選んでいるボタンを黄色の地に黒の太字。20261121-D03） */
    changed: Boolean = false,
    /** 文字のあとに小さな「NEW」（20261212-D09。目次の欄のボタン） */
    badge: Boolean = false,
    onClick: () -> Unit,
) {
    val hi = changed && on
    // 共通の値（20261121-D04）: 黄色の枠と黄色の文字（地は塗らない）。プリセットの値: 黄色の地に黒の太字
    val outline = hi && LocalCommonValue.current
    val shape = RoundedCornerShape(4.dp)
    val c = if (enabled) HudColors.Scale else HudColors.WpReached
    val mark = if (enabled) HudColors.SettingsSelected else HudColors.SettingsSelectedDim
    val frame = when {
        on -> mark
        isDefault -> c
        else -> HudColors.WpDisabled
    }
    Box(if (fillWidth) Modifier.fillMaxWidth() else Modifier) {
        Box(
            (if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .border(if (on) SelectedFrame else 1.dp, if (outline) HudColors.Changed else frame, shape)
                .background(if (hi && !outline) HudColors.Changed else if (isDefault) defaultFill(c) else HudColors.Background, shape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            val style = ValueText.copy(
                color = if (outline) HudColors.Changed else if (hi) Color.Black else if (isDefault) HudColors.Background else c,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = if (hi) FontWeight.Bold else FontWeight.Normal,
            )
            // 日本語の画面では、英字だけのボタン（OFF・WP など）が、「〜5k」「小」など日本語の字体の文字を含むボタンより低く、上に寄っていた
            // （日本語の字体のほうが行が高い）。日本語の字体の行と同じ高さ・同じベースラインに置いて揃える（20261024-D08。英語の並びは英字だけなので変わらない）
            if (badge) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(text, style = style)
                    NewMark()
                }
            } else if (cjkHeight && !hasCjk(text)) CjkLineText(text, style) else Text(text, style = style)
        }
        if (on) SelectedDot(mark, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp))
    }
}

/**
 * 英字だけの文字を、日本語の字体の文字を含む行と同じ高さ・同じベースラインで描く（20261024-D08）。
 * 見えない「〜」（日本語の字体で描かれる）を測って、その行の高さとベースラインに合わせる（「〜」は描かない。幅は文字の幅のまま）
 */
@Composable
private fun CjkLineText(text: String, style: TextStyle) {
    Layout(content = { Text("〜", style = style); Text(text, style = style) }) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val ref = measurables[0].measure(loose)
        val t = measurables[1].measure(loose)
        val top = (ref[FirstBaseline] - t[FirstBaseline]).coerceAtLeast(0)
        layout(t.width, maxOf(ref.height, top + t.height)) { t.placeRelative(0, top) }
    }
}

/** 日本語の字体で描く文字（かな・漢字・全角の記号など。U+3000 から）を含むか（20261024-D08） */
private fun hasCjk(s: String): Boolean = s.any { it >= '　' }

/** 選択肢の並びに、日本語の字体の文字を含むものと含まないものが混ざっているか（20261024-D08） */
private fun mixedScripts(texts: List<String>): Boolean = texts.any(::hasCjk) && !texts.all(::hasCjk)

/**
 * 印の説明（凡例。「塗り・灰色のマス ＝ 初期値」「水色の枠・水色の丸 ＝ 選んでいる値」など 4 行）。20261212-D08 から「凡例」のダイアログの中だけ。
 * 見本はボタン・表のマスと同じ描き方の小さな形
 */
@Composable
private fun MarkLegend() {
    val shape = RoundedCornerShape(3.dp)
    val note = RowNote.copy(fontSize = 14.sp, lineHeight = 18.sp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (m in SettingsOutline.LEGEND) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (m) {
                SettingsOutline.LegendMark.DEFAULT -> {
                    Box(Modifier.size(18.dp, 12.dp).background(defaultFill(HudColors.Scale), shape))
                    Box(Modifier.size(14.dp).background(HudColors.SettingsDefaultCell, shape))
                    Text(stringResource(R.string.settings_mark_default), style = note)
                }
                SettingsOutline.LegendMark.SELECTED -> {
                    Box {
                        Box(Modifier.padding(top = 3.dp, end = 3.dp).size(18.dp, 12.dp).border(2.dp, HudColors.SettingsSelected, shape))
                        SelectedDot(HudColors.SettingsSelected, Modifier.align(Alignment.TopEnd))
                    }
                    Box(Modifier.size(12.dp).border(2.dp, HudColors.SettingsSelected, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(5.dp).background(HudColors.SettingsSelected, CircleShape))
                    }
                    Text(stringResource(R.string.settings_mark_selected), style = note)
                }
                SettingsOutline.LegendMark.CHANGED_PRESET -> {
                    Box(Modifier.size(18.dp, 12.dp).background(HudColors.Changed, shape))
                    Text(stringResource(R.string.settings_mark_changed), style = note)
                }
                // 共通の値で変えた値は黄色の枠（20261121-D04）
                SettingsOutline.LegendMark.CHANGED_COMMON -> {
                    Box(Modifier.size(18.dp, 12.dp).border(1.5.dp, HudColors.Changed, shape))
                    Text(stringResource(R.string.settings_mark_changed_common), style = note)
                }
            }
        }
    }
}

@Composable
private fun Stepper(
    label: String, value: String, note: String? = null, defaultText: String? = null, enabled: Boolean = true,
    /** 初期値から変えた値（値を黄色の地に黒の太字。20261121-D03） */
    changed: Boolean = false,
    onStep: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) { Label(label, note, enabled, defaultText) }
        HudButton("−", { onStep(-1) }, enabled = enabled, small = true)
        Box(Modifier.widthIn(min = 64.dp), contentAlignment = Alignment.Center) {
            if (changed) {
                ChangedText(value, style = ValueText)
            } else {
                Text(value, style = if (enabled) ValueText else ValueText.copy(color = HudColors.WpReached), textAlign = TextAlign.Center)
            }
        }
        HudButton("＋", { onStep(1) }, enabled = enabled, small = true)
    }
}

/**
 * 初期値のボタンの塗り（20261024-D04）: テーマの色の明るさに Tuning.SETTINGS_DEFAULT_FILL_FACTOR を掛けた色（少し暗くして、
 * 選んでいる値の水色の枠と見分けやすく、文字（黒）も読めるように）
 */
private fun defaultFill(c: Color): Color {
    val k = Tuning.SETTINGS_DEFAULT_FILL_FACTOR
    return Color(red = c.red * k, green = c.green * k, blue = c.blue * k, alpha = c.alpha)
}

@Composable
private fun SettingsSwitch(on: Boolean, enabled: Boolean, changed: Boolean = false, onChange: (Boolean) -> Unit) {
    // 初期値から変えた値（20261121-D03）: 黄色の地に黒のつまみ（ほかの強調と同じ色）
    Switch(
        checked = on,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = if (changed && LocalCommonValue.current) {
            // 共通の値（20261121-D04）: 黄色の枠と黄色のつまみ（地は塗らない）
            SwitchDefaults.colors(
                checkedThumbColor = HudColors.Changed,
                checkedTrackColor = HudColors.Background,
                checkedBorderColor = HudColors.Changed,
                uncheckedThumbColor = HudColors.Changed,
                uncheckedTrackColor = HudColors.Background,
                uncheckedBorderColor = HudColors.Changed,
            )
        } else if (changed) {
            SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = HudColors.Changed,
                checkedBorderColor = HudColors.Changed,
                uncheckedThumbColor = Color.Black,
                uncheckedTrackColor = HudColors.Changed,
                uncheckedBorderColor = HudColors.Changed,
            )
        } else {
            SwitchDefaults.colors(
                checkedThumbColor = HudColors.Background,
                checkedTrackColor = HudColors.Scale,
                checkedBorderColor = HudColors.Scale,
                uncheckedThumbColor = HudColors.ScaleDim,
                uncheckedTrackColor = HudColors.Background,
                uncheckedBorderColor = HudColors.WpDisabled,
            )
        },
    )
}

@Composable
private fun Toggle(
    label: String,
    on: Boolean,
    note: String? = null,
    enabled: Boolean = true,
    /** 初期値（ON / OFF）。名前の行に「（初期値：ON）」と書く。null なら書かない */
    default: Boolean? = null,
    /** 初期値から変えた値（20261121-D03） */
    changed: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Label(label, note, enabled, default?.let { if (it) "ON" else "OFF" }) }
        SettingsSwitch(on, enabled, changed, onChange)
    }
}

/** 高度の表示の ON / OFF の項目（20261210-D03）: 名前・説明・値の読み方・書き方 */
private data class AltToggle(
    val label: Int,
    val note: Int,
    val get: (AltTapeConfig) -> Boolean,
    val set: (AltTapeConfig, Boolean) -> AltTapeConfig,
)
