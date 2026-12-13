package io.github.eightbrows.navhud.ui

import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * ON / OFF のスイッチの色。ふだんは白〜グレー（マゼンタは「次の WP」専用なので使わない）。
 * changed（設定の初期値から変えた値）は黄色の地に黒のつまみ、outline（共通の値）なら地を塗らず黄色の枠とつまみ
 */
@Composable
internal fun hudSwitchColors(changed: Boolean = false, outline: Boolean = false): SwitchColors {
    if (!changed) {
        return SwitchDefaults.colors(
            checkedThumbColor = HudColors.Background,
            checkedTrackColor = HudColors.Scale,
            checkedBorderColor = HudColors.Scale,
            uncheckedThumbColor = HudColors.ScaleDim,
            uncheckedTrackColor = HudColors.Background,
            uncheckedBorderColor = HudColors.WpDisabled,
        )
    }
    val thumb = if (outline) HudColors.Changed else Color.Black
    val track = if (outline) HudColors.Background else HudColors.Changed
    return SwitchDefaults.colors(
        checkedThumbColor = thumb,
        checkedTrackColor = track,
        checkedBorderColor = HudColors.Changed,
        uncheckedThumbColor = thumb,
        uncheckedTrackColor = track,
        uncheckedBorderColor = HudColors.Changed,
    )
}
