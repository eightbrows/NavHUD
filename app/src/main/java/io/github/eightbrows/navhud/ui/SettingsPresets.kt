package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import io.github.eightbrows.navhud.core.settings.baseOf
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.commonChangedCount
import io.github.eightbrows.navhud.core.settings.copyConfirm
import io.github.eightbrows.navhud.core.settings.copyToCustom
import io.github.eightbrows.navhud.core.settings.customIndex
import io.github.eightbrows.navhud.core.settings.resetCustom
import io.github.eightbrows.navhud.core.settings.resetPreset
import io.github.eightbrows.navhud.core.view.SettingsTopLayout
import kotlin.math.roundToInt

// ---- 設定画面の上の固定の部分（移動のプリセット）と確かめの枠 ----

/**
 * 設定画面の上の固定の部分（スクロールしても見える。20261214-D02 から 3 行。並びは core/view の SettingsTopLayout）。
 * 1 行目: 題「設定」・中央に選んでいるプリセットのボタン「自動車 ▼」（押すとプリセットの一覧。選ぶとすぐ切り替わって一覧は閉じる）・右に「閉じる」。
 *   詰まるときは中央のボタンを左へ寄せる（SettingsTopLayout.presetButton）。
 * 2 行目: 「自動車：初期値のまま」か「自動車：変えた所 3」（黄色の反転）。カスタムなら元（「（元：自動車の初期値）」）。右の端に「凡例」。
 * 3 行目: 「共通：初期値のまま」か「共通：変えた所 2」（黄色の枠）。右の端に、自動車・歩行・航空機は「初期値に戻す」（変えた所がないときは押せない）、
 *   カスタムは「コピーする…」「初期値に戻す…」。2 行目と 3 行目の「：」の位置はそろえる（名前の欄は 2 つの名前の長い方の幅）。
 * 前の「← 戻る」・プリセットのボタンの 2 行・「● 今：自動車」の行はなくした
 */
@Composable
internal fun SettingsTop(
    s: NavSettings,
    language: LanguageMode,
    onSelect: (TravelMode) -> Unit,
    onReset: () -> Unit,
    onResetCustom: () -> Unit,
    onCopy: () -> Unit,
    onLegend: () -> Unit,
    onClose: () -> Unit,
) {
    val mode = s.travelMode
    val custom = mode.customIndex != null
    Column(
        Modifier
            .fillMaxWidth()
            .background(HudColors.Background)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HeadRow(s, onSelect, onClose)
        val names = SettingsTopLayout.STATUS_ROWS.map {
            when (it) {
                SettingsTopLayout.StatusRow.PRESET -> presetName(mode)
                SettingsTopLayout.StatusRow.COMMON -> stringResource(R.string.band_common)
            }
        }
        // 名前の欄の幅（「：」をそろえる）
        val measurer = rememberTextMeasurer()
        val nameW = with(LocalDensity.current) { names.maxOf { measurer.measure(it, StatusNameStyle).size.width }.toDp() }
        SettingsTopLayout.STATUS_ROWS.forEachIndexed { i, row ->
            when (row) {
                SettingsTopLayout.StatusRow.PRESET -> StatusLine(
                    names[i], presetColor(mode), nameW, s.changedCount(mode), outline = false,
                    note = if (custom) {
                        val copied = s.customCopied.getOrNull(mode.customIndex!!) == true
                        stringResource(if (copied) R.string.band_origin_copied else R.string.band_origin_default, presetName(s.baseOf(mode)))
                    } else null,
                ) { HudButton(stringResource(R.string.settings_legend), onLegend, small = true) }
                SettingsTopLayout.StatusRow.COMMON -> StatusLine(names[i], HudColors.Scale, nameW, s.commonChangedCount(language), outline = true, note = null) {
                    if (custom) {
                        HudButton(stringResource(R.string.band_copy), onCopy, small = true)
                        HudButton(stringResource(R.string.band_reset_custom), onResetCustom, small = true)
                    } else {
                        HudButton(stringResource(R.string.band_reset), onReset, enabled = s.changedCount(mode) > 0, small = true)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Frame))
    }
}

/** 2 行目・3 行目の名前（「自動車」「共通」）と状態の文字 */
private val StatusNameStyle get() = HudText.label.copy(fontSize = 13.sp)

/**
 * 1 行目: 題・中央のプリセットのボタン（一覧）・「閉じる」（FILE の画面と同じ形）。並びは SettingsTopLayout.HEAD、
 * 中央のボタンの置き場所は SettingsTopLayout.presetButton（行の中央。詰まるときは左へ寄せ、入らなければ名前を … で省く）
 */
@Composable
private fun HeadRow(s: NavSettings, onSelect: (TravelMode) -> Unit, onClose: () -> Unit) {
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
                    }
                }
                SettingsTopLayout.HeadPart.CLOSE -> HudButton(stringResource(R.string.close), onClose, small = true)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val gap = 8.dp.toPx()
        val w = c.maxWidth
        val titleM = ms[head.indexOf(SettingsTopLayout.HeadPart.TITLE)]
        val presetM = ms[head.indexOf(SettingsTopLayout.HeadPart.PRESET)]
        val closeM = ms[head.indexOf(SettingsTopLayout.HeadPart.CLOSE)]
        val close = closeM.measure(loose)
        val title = titleM.measure(loose.copy(maxWidth = (w - close.width).coerceAtLeast(0)))
        val closeLeft = (w - close.width).toFloat()
        val place = SettingsTopLayout.presetButton(w.toFloat(), title.width.toFloat(), presetM.maxIntrinsicWidth(loose.maxHeight).toFloat(), closeLeft, gap)
        val preset = presetM.measure(loose.copy(maxWidth = place.width.roundToInt()))
        val h = maxOf(title.height, preset.height, close.height)
        layout(w, h) {
            title.place(0, (h - title.height) / 2)
            preset.place(place.left.roundToInt(), (h - preset.height) / 2)
            close.place(w - close.width, (h - close.height) / 2)
        }
    }
}

/** 1 行目の中央のボタン: プリセットの色の太い枠と文字、名前の右に「▼」（名前が入らなければ … で省く。▼ は残す） */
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
 * 2 行目・3 行目: 名前（幅 nameW の欄）・「：」・状態（「初期値のまま」か「変えた所 N」。プリセットは黄色の反転、共通は黄色の枠）・
 * note（カスタムの元）と、右の端のボタン。1 行に入らなければボタンを次の行の右の端へ（SettingsTopLayout.statusWraps）
 */
@Composable
private fun StatusLine(name: String, nameColor: Color, nameW: Dp, changed: Int, outline: Boolean, note: String?, buttons: @Composable () -> Unit) {
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = StatusNameStyle.copy(color = nameColor), maxLines = 1, modifier = Modifier.width(nameW))
                Text(stringResource(R.string.band_sep), style = StatusNameStyle, maxLines = 1)
                if (changed > 0) {
                    ChangedText(stringResource(R.string.band_changed, changed), outline = outline)
                } else {
                    Text(stringResource(R.string.band_unchanged), style = StatusNameStyle, maxLines = 1)
                }
                note?.let {
                    Text(
                        it, style = HudText.noteSmall.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp).weight(1f, fill = false),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val w = c.maxWidth
        val gap = 8.dp.toPx()
        val right = ms[1].measure(loose)
        val wraps = SettingsTopLayout.statusWraps(w.toFloat(), ms[0].maxIntrinsicWidth(loose.maxHeight).toFloat(), right.width.toFloat(), gap)
        if (wraps) {
            val left = ms[0].measure(loose)
            val lineGap = 4.dp.roundToPx()
            layout(w, left.height + lineGap + right.height) {
                left.place(0, 0)
                right.place(w - right.width, left.height + lineGap)
            }
        } else {
            val left = ms[0].measure(loose.copy(maxWidth = (w - gap.roundToInt() - right.width).coerceAtLeast(0)))
            val h = maxOf(left.height, right.height)
            layout(w, h) {
                left.place(0, (h - left.height) / 2)
                right.place(w - right.width, (h - right.height) / 2)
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
    /** 設定を初期値に戻す（全部のプリセットと共通の値） */
    data object ResetAll : PresetDialog
}

/** 確かめの枠のボタンを押したとき: 設定を変えて閉じる（Apply）か、次の確かめへ（Ask） */
internal sealed interface PresetAction {
    data class Apply(val f: (NavSettings) -> NavSettings) : PresetAction
    data class Ask(val dialog: PresetDialog) : PresetAction
    /** 設定を初期値に戻す（NavViewModel.resetSettings） */
    data object ResetAll : PresetAction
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
        PresetDialog.ResetAll -> ConfirmDialog(
            stringResource(R.string.reset_settings), stringResource(R.string.dialog_reset_all), stringResource(R.string.band_reset),
            onConfirm = { onAction(PresetAction.ResetAll) }, onDismiss = onDismiss,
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
