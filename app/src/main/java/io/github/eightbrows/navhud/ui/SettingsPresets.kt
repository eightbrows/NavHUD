package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.settings.ConfirmKind
import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.copyConfirm
import io.github.eightbrows.navhud.core.settings.copyToCustom
import io.github.eightbrows.navhud.core.settings.customIndex
import io.github.eightbrows.navhud.core.settings.resetCustom
import io.github.eightbrows.navhud.core.settings.resetPreset
import io.github.eightbrows.navhud.core.view.SettingsTopLayout
import kotlin.math.roundToInt

// ---- 設定画面の上の固定の部分（移動のプリセット）と確かめの枠 ----

/**
 * 設定画面の上の固定の部分（スクロールしても見える。並びは core/view の SettingsTopLayout）。
 * 1 行目: 題「設定」（左の端）・選んでいるプリセットのボタン「自動車 ▼」（行の中央。押すとプリセットの一覧。選ぶとすぐ切り替わって一覧は閉じる。
 *   カスタムのときは一覧のいちばん下に「コピーする…」）・「閉じる」（右の端）。20261215-D01 から「凡例」は目次の見出しの行。
 * その下: 2 つの列。左はプリセットの名前（プリセットの色）と札、右は「共通」と札。札は「初期値」か「変えた所 N」（黄色の枠）で、
 *   カスタムなら 2 行目に元のプリセットの名前（「（航空機）」）。「変えた所 N」の札は全体の長押しで初期値に戻す確かめ
 *   （左はそのプリセット、右は共通の値。20261214-D03 から）
 */
@Composable
internal fun SettingsTop(
    s: NavSettings,
    language: LanguageMode,
    onSelect: (TravelMode) -> Unit,
    /** 左の札（プリセット）の長押し */
    onResetPreset: () -> Unit,
    /** 右の札（共通）の長押し */
    onResetCommon: () -> Unit,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    val mode = s.travelMode
    Column(
        Modifier
            .fillMaxWidth()
            .background(HudColors.Background)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HeadRow(s, onSelect, onCopy, onClose)
        // 札の高さ: 2 行の文字が入る高さ（どの札も同じ。長押ししやすいように 44dp 以上）
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // 文字を測るのは、文字の大きさ（density）が変わったときだけ（20261216-D06。設定を変えるたびには測らない）
        val chipH = remember(measurer, density) {
            with(density) {
                SettingsTopLayout.chipHeight(
                    measurer.measure("0", ChipStyle).size.height.toFloat(), measurer.measure("0", ChipNoteStyle).size.height.toFloat(),
                    ChipPadV.toPx(), SettingsTopLayout.CHIP_MIN_HEIGHT_DP.dp.toPx(),
                ).toDp()
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (col in SettingsTopLayout.STATUS_COLUMNS) {
                val chip = SettingsTopLayout.statusChip(s, col, language)
                when (col) {
                    SettingsTopLayout.StatusColumn.PRESET ->
                        StatusColumn(presetName(mode), presetColor(mode), chip, chipH, onResetPreset, Modifier.weight(1f))
                    SettingsTopLayout.StatusColumn.COMMON ->
                        StatusColumn(stringResource(R.string.band_common), HudColors.Scale, chip, chipH, onResetCommon, Modifier.weight(1f))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Frame))
    }
}

/** 札の列の上の名前（「自動車」「共通」） */
private val StatusNameStyle get() = HudText.label.copy(fontSize = 13.sp)

/** 札の 1 行目（「初期値」「変えた所 N」）と 2 行目（カスタムの元「（航空機）」。小さく灰色） */
private val ChipStyle get() = HudText.mono14.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
private val ChipNoteStyle get() = HudText.noteSmall.copy(fontSize = 11.sp, lineHeight = 13.sp)

/** 札の上下の余白 */
private val ChipPadV = 4.dp

/**
 * 1 行目: 題（左の端）・プリセットのボタン（中央。一覧）・「閉じる」（右の端）（FILE の画面と同じ形）。置き場所は SettingsTopLayout.headPlaces
 * （プリセットのボタンは名前が切れずに入る幅。題・「閉じる」とすき間 8dp をあけて入らないときだけ縮め、名前を … で省く）
 */
@Composable
private fun HeadRow(s: NavSettings, onSelect: (TravelMode) -> Unit, onCopy: () -> Unit, onClose: () -> Unit) {
    val mode = s.travelMode
    var open by remember { mutableStateOf(false) }
    val head = SettingsTopLayout.HEAD
    Layout(
        content = {
            for (part in head) when (part) {
                SettingsTopLayout.HeadPart.TITLE -> Text(stringResource(R.string.settings_title), style = HudText.mono15.copy(fontSize = 18.sp), maxLines = 1)
                SettingsTopLayout.HeadPart.PRESET -> Box {
                    PresetMenuButton(presetName(mode), presetColor(mode)) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        MenuTitle(stringResource(R.string.topbar_preset_title))
                        for (m in TravelMode.entries) {
                            MenuRow(presetName(m), presetColor(m), current = m == mode, changed = s.changedCount(m) > 0) {
                                open = false
                                if (m != mode) onSelect(m)
                            }
                        }
                        // カスタムを選んでいるときだけ、いちばん下に「コピーする…」（20261214-D03。前は帯のボタン）
                        if (mode.customIndex != null) {
                            Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(HudColors.Frame))
                            MenuRow(stringResource(R.string.band_copy), HudColors.Scale, current = false) {
                                open = false
                                onCopy()
                            }
                        }
                    }
                }
                SettingsTopLayout.HeadPart.CLOSE -> HudButton(stringResource(R.string.close), onClose, small = true)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val w = c.maxWidth
        val wanted = head.mapIndexed { i, _ -> ms[i].maxIntrinsicWidth(loose.maxHeight).toFloat() }
        val places = SettingsTopLayout.headPlaces(
            w.toFloat(), wanted[head.indexOf(SettingsTopLayout.HeadPart.TITLE)], wanted[head.indexOf(SettingsTopLayout.HeadPart.PRESET)],
            wanted[head.indexOf(SettingsTopLayout.HeadPart.CLOSE)], 8.dp.toPx(),
        )
        val placed = head.indices.map { i -> places[i] to ms[i].measure(loose.copy(maxWidth = places[i].width.roundToInt())) }
        val h = placed.maxOf { it.second.height }
        layout(w, h) {
            for ((place, p) in placed) p.place(place.left.roundToInt(), (h - p.height) / 2)
        }
    }
}

/** 1 行目のプリセットのボタン: プリセットの色の太い枠と文字、名前の右に「▼」（名前が入らなければ … で省く。▼ は残す） */
@Composable
private fun PresetMenuButton(text: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val style = HudText.mono14.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
    Row(
        Modifier
            .border(SelectedFrame, color, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(" ▼", style = style, maxLines = 1)
    }
}

/**
 * 札の列: 上に名前（name。nameColor）、その下に札（高さ chipH）。札は「初期値」（灰色の枠）か「変えた所 N」（黄色の枠）で、
 * カスタムなら 2 行目に元（「（航空機）」。小さく灰色）。「変えた所 N」の札は全体が Android のふつうの長押しで onLongPress
 * （初期値に戻す確かめ）。「初期値」の札は長押ししても何もしない
 */
@Composable
private fun StatusColumn(name: String, nameColor: Color, chip: SettingsTopLayout.StatusChip, chipH: Dp, onLongPress: () -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, style = StatusNameStyle.copy(color = nameColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val shape = RoundedCornerShape(4.dp)
        val frame = if (chip.resettable) HudColors.Changed else HudColors.ScaleDim
        val press = if (!chip.resettable) Modifier else {
            Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress, onLongClickLabel = stringResource(R.string.band_reset))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .height(chipH)
                .clip(shape)
                .border(if (chip.resettable) 1.5.dp else 1.dp, frame, shape)
                .then(press)
                .padding(horizontal = 8.dp, vertical = ChipPadV),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (chip.resettable) stringResource(R.string.band_changed, chip.changed) else stringResource(R.string.band_unchanged),
                style = ChipStyle.copy(color = if (chip.resettable) HudColors.Changed else HudColors.Scale),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            chip.origin?.let {
                Text(stringResource(R.string.band_origin, presetName(it)), style = ChipNoteStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 確かめの枠の種類 */
internal sealed interface PresetDialog {
    /** 自動車・歩行を初期値に戻す */
    data class ResetFixed(val mode: TravelMode, val count: Int) : PresetDialog
    /** カスタムを初期値に戻す（自動車の初期値・歩行の初期値を選ぶ） */
    data class ResetCustom(val mode: TravelMode) : PresetDialog
    /** カスタムにコピーする（今の自動車・今の歩行を選ぶ） */
    data class Copy(val mode: TravelMode) : PresetDialog
    /** コピーするとき、そのカスタムに変えた所があれば上書きの確かめ */
    data class CopyOverwrite(val mode: TravelMode, val src: TravelMode, val count: Int) : PresetDialog
    /** 共通の値を初期値に戻す（3 行目の「変えた所 N」の長押し。20261214-D03）。language は表示言語を変えているか */
    data class ResetCommon(val count: Int, val language: Boolean) : PresetDialog
}

/** 確かめの枠のボタンを押したとき: 設定を変えて閉じる（Apply）か、次の確かめへ（Ask） */
internal sealed interface PresetAction {
    data class Apply(val f: (NavSettings) -> NavSettings) : PresetAction
    data class Ask(val dialog: PresetDialog) : PresetAction
    /** 共通の値を初期値に戻す（表示言語も「端末に合わせる」に。表示言語は NavSettings の外なので、呼ぶ側が戻す） */
    data object ResetCommon : PresetAction
}

/** プリセットの確かめ: 文と「する」「やめる」。選ぶものがあるとき（どのプリセットの値にするか）は、文の下に縦に並べたボタン */
@Composable
internal fun PresetDialogBox(d: PresetDialog, s: NavSettings, onDismiss: () -> Unit, onAction: (PresetAction) -> Unit) {
    val quit = stringResource(R.string.quit)
    when (d) {
        is PresetDialog.ResetFixed -> ConfirmDialog(
            stringResource(R.string.band_reset), stringResource(R.string.dialog_reset_fixed, presetName(d.mode), d.count), stringResource(R.string.band_reset),
            onConfirm = { onAction(PresetAction.Apply { it.resetPreset(d.mode) }) }, onDismiss = onDismiss,
        )
        is PresetDialog.ResetCustom -> HudDialog(
            stringResource(R.string.band_reset), onDismiss, confirm = null, dismiss = { DialogButton(quit, onDismiss) },
        ) {
            ChoiceList(stringResource(R.string.dialog_reset_custom, presetName(d.mode))) {
                for (base in TravelMode.FIXED) {
                    ChoiceButton(stringResource(R.string.dialog_defaults_of, presetName(base))) { onAction(PresetAction.Apply { it.resetCustom(d.mode, base) }) }
                }
            }
        }
        is PresetDialog.Copy -> HudDialog(
            stringResource(R.string.dialog_copy_title), onDismiss, confirm = null, dismiss = { DialogButton(quit, onDismiss) },
        ) {
            ChoiceList(stringResource(R.string.dialog_copy, presetName(d.mode))) {
                for (src in TravelMode.FIXED) {
                    val n = s.changedCount(src)
                    ChoiceButton(
                        stringResource(R.string.dialog_copy_now, presetName(src)),
                        if (n > 0) stringResource(R.string.dialog_copy_with, n) else stringResource(R.string.dialog_copy_plain),
                    ) {
                        // そのカスタムに変えた所があれば、上書きの確かめ。なければそのまま入れる
                        onAction(
                            if (s.copyConfirm(d.mode) == ConfirmKind.COPY_OVERWRITE) PresetAction.Ask(PresetDialog.CopyOverwrite(d.mode, src, s.changedCount(d.mode)))
                            else PresetAction.Apply { it.copyToCustom(d.mode, src) },
                        )
                    }
                }
            }
        }
        is PresetDialog.CopyOverwrite -> ConfirmDialog(
            stringResource(R.string.dialog_copy_title), stringResource(R.string.dialog_copy_overwrite, presetName(d.mode), d.count, presetName(d.src)),
            stringResource(R.string.dialog_copy_ok),
            onConfirm = { onAction(PresetAction.Apply { it.copyToCustom(d.mode, d.src) }) }, onDismiss = onDismiss,
        )
        is PresetDialog.ResetCommon -> ConfirmDialog(
            stringResource(R.string.band_reset),
            stringResource(R.string.dialog_reset_common, d.count) + if (d.language) stringResource(R.string.dialog_reset_common_language) else "",
            stringResource(R.string.band_reset),
            onConfirm = { onAction(PresetAction.ResetCommon) }, onDismiss = onDismiss,
        )
    }
}

/** 確かめの文と、その下に縦に並べた選ぶボタン */
@Composable
private fun ChoiceList(text: String, buttons: @Composable () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text)
        buttons()
    }
}

/** 選ぶボタン（幅いっぱい。sub があれば下に小さく） */
@Composable
private fun ChoiceButton(text: String, sub: String? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.Scale, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = HudText.label.copy(fontWeight = FontWeight.Bold))
        sub?.let { Text(it, style = HudText.noteSmall.copy(fontSize = 12.sp)) }
    }
}
