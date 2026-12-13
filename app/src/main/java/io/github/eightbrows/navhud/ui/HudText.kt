package io.github.eightbrows.navhud.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 画面の文字の見た目（大きさ・色）。どの画面もここの形を使い、少しだけ変えるときは copy で変える。
 * 色はテーマで変わるので、使うたびに作る。mono は等幅（数字・英字がそろう）、ほかは端末のふつうの字体。
 * 地図の Canvas に描く文字（HudCanvas・ProfileView・プレビュー）は、描く所で決める
 */
internal object HudText {
    private fun mono(size: TextUnit) = TextStyle(fontFamily = FontFamily.Monospace, fontSize = size, color = HudColors.Scale)

    /** 画面・シートの題 */
    val title get() = TextStyle(fontSize = 18.sp, color = HudColors.Scale)

    /** 一覧の行の名前 */
    val name get() = TextStyle(fontSize = 15.sp, color = HudColors.Scale)

    /** 設定の項目の名前・本文 */
    val label get() = TextStyle(fontSize = 14.sp, color = HudColors.Scale)

    /** 補足の文（薄い色） */
    val note get() = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, color = HudColors.ScaleDim)

    /** 補足の文で、行の間を詰めないもの（zip のセッションの一覧） */
    val noteLoose get() = TextStyle(fontSize = 12.sp, color = HudColors.ScaleDim)

    /** 設定画面の補足の文（小さめ） */
    val noteSmall get() = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, color = HudColors.ScaleDim)

    val mono15 get() = mono(15.sp)
    val mono14 get() = mono(14.sp)
    val mono13 get() = mono(13.sp)
    val mono13Dim get() = mono13.copy(color = HudColors.ScaleDim)
    val mono12Dim get() = mono(12.sp).copy(color = HudColors.ScaleDim)

    /** メイン画面の数値の見出し（GS・ALT など） */
    val caption get() = mono(11.sp).copy(color = HudColors.Caption)

    /** 項目の名前の横の、設定を変えた回数（「×3」） */
    val count get() = mono(11.sp).copy(color = HudColors.Predict)

    /** 「NEW」（新しい項目の名前の横・目次の欄のボタンの中） */
    val newMark get() = mono(10.sp).copy(color = HudColors.SettingsNew, fontWeight = FontWeight.Bold)

    /** 開発用の画面（テーマによらない色） */
    val debug = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = HudColors.DebugText)
}
