package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

// ---- 移動のプリセットの帯と確かめの枠----

/**
 * 移動のプリセットの帯（設定画面のいちばん上。スクロールしても見える）。
 * 1 行目: プリセットのボタン（変えた所があれば小さな「•」。選んでいるボタンの枠はプリセットの色）。
 * 2 行目: 色の点・「今：自動車」・カスタムなら元・「変えた所 3」（黄色の反転）か「初期値のまま」。
 * 3 行目: 自動車・歩行は「初期値に戻す」（変えた所がないときは押せない）、カスタムは「コピーする…」「初期値に戻す…」
 */
@Composable
internal fun PresetBand(s: NavSettings, language: LanguageMode, onSelect: (TravelMode) -> Unit, onReset: () -> Unit, onResetCustom: () -> Unit, onCopy: () -> Unit) {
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
            Text(stringResource(R.string.band_now, presetName(mode)), style = HudText.label, modifier = Modifier.align(Alignment.CenterVertically))
            if (custom) {
                val base = presetName(s.baseOf(mode))
                val copied = s.customCopied.getOrNull(mode.customIndex!!) == true
                Text(
                    stringResource(if (copied) R.string.band_origin_copied else R.string.band_origin_default, base),
                    style = HudText.noteSmall.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
        // 変えた所の数: 「歩行 変えた所 2 ｜ 共通 変えた所 3」。プリセットは黄色の反転、共通は黄色の枠。0 なら「初期値のまま」
        val common = s.commonChangedCount(language)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(presetName(mode), style = HudText.noteSmall.copy(fontSize = 12.sp, color = HudColors.Scale), modifier = Modifier.align(Alignment.CenterVertically))
            if (count > 0) {
                ChangedText(stringResource(R.string.band_changed, count), Modifier.align(Alignment.CenterVertically))
            } else {
                Text(stringResource(R.string.band_unchanged), style = HudText.noteSmall.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
            }
            Text("｜", style = HudText.noteSmall.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
            Text(stringResource(R.string.band_common), style = HudText.noteSmall.copy(fontSize = 12.sp, color = HudColors.Scale), modifier = Modifier.align(Alignment.CenterVertically))
            if (common > 0) {
                ChangedText(stringResource(R.string.band_changed, common), Modifier.align(Alignment.CenterVertically), outline = true)
            } else {
                Text(stringResource(R.string.band_unchanged), style = HudText.noteSmall.copy(fontSize = 12.sp), modifier = Modifier.align(Alignment.CenterVertically))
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
        Text(text, style = HudText.mono14.copy(fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal))
        if (changed) Text("•", style = HudText.mono14.copy(fontSize = 12.sp, color = HudColors.Changed, fontWeight = FontWeight.Bold))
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
