package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.eightbrows.navhud.R

/**
 * ダイアログの形（題・中身・する・やめる）。どの画面のダイアログもこれを使う。
 * confirm は「する」のボタン（null なら出さない）、dismiss は「やめる」の側のボタン（右の端が「する」のすぐ左。null なら出さない）。
 * やめるボタンの文字は共通の「やめる」（英語は Cancel）
 */
@Composable
internal fun HudDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: (@Composable () -> Unit)?,
    dismiss: (@Composable RowScope.() -> Unit)? = { DialogButton(stringResource(R.string.quit), onDismiss) },
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            MediaVolumeKeys()
            content()
        },
        confirmButton = confirm ?: {},
        dismissButton = dismiss?.let { d -> { Row(content = d) } },
    )
}

/** 文だけの確かめ: 「する」を押すと onConfirm。閉じるのは呼ぶ側（onConfirm・onDismiss の中） */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    HudDialog(title, onDismiss, confirm = { DialogButton(confirmText, onConfirm) }) { Text(text) }
}

/** ダイアログのボタン（文字だけ） */
@Composable
internal fun DialogButton(text: String, onClick: () -> Unit, enabled: Boolean = true, color: Color = Color.Unspecified) {
    TextButton(onClick = onClick, enabled = enabled) { Text(text, color = color) }
}
