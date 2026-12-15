package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.baseOf
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.commonChangedCount
import io.github.eightbrows.navhud.core.settings.customIndex

/**
 * 設定画面の上の固定の部分（20261214-D02。20261215-D01 から 1 行目は 3 つ、その下は 2 つの札）の並び。Android に依存しない。
 *
 * 1 行目: 題「設定」（左の端）・選んでいるプリセットのボタン（「自動車 ▼」。行の中央。押すとプリセットの一覧）・「閉じる」（右の端）（headPlaces）。
 *   プリセットのボタンは名前が切れずに入る幅にし、題・「閉じる」とすき間をあけて入らないときだけ名前を … で省く（▼ は残す）。
 *   「凡例」は 1 行目に置かない（スクロールの側の「目次」の見出しの行の右の端）。
 * その下: 2 つの列を並べる。左はプリセットの名前（プリセットの色）とその下の札、右は「共通」とその下の札（statusChip）。
 *   札の文字は「初期値」か「変えた所 N」（黄色の枠）。カスタムなら札の 2 行目に元のプリセットの名前（「（航空機）」）。
 *   札の高さは 2 行の文字が入る高さで、どの札も同じ（chipHeight。長押ししやすいように CHIP_MIN_HEIGHT_DP 以上）。
 *   「変えた所 N」の札は全体の長押しで初期値に戻す確かめ（「初期値」の札は長押ししても何もしない）
 */
object SettingsTopLayout {

    /** 1 行目の部品（左から） */
    enum class HeadPart { TITLE, PRESET, CLOSE }

    val HEAD: List<HeadPart> = HeadPart.entries

    /** 札の列（左から） */
    enum class StatusColumn { PRESET, COMMON }

    val STATUS_COLUMNS: List<StatusColumn> = StatusColumn.entries

    /** 1 行目の部品の置き場所: 左の端と幅（どれも同じ単位） */
    data class Place(val left: Float, val width: Float) {
        val right get() = left + width
    }

    /**
     * 1 行目の部品の置き場所（HEAD の順）。題は左の端、「閉じる」は右の端（どちらもほしい幅のまま）、プリセットのボタンは行の中央。
     * プリセットのボタンの幅は、ほしい幅 presetW と、題・「閉じる」の長い方から gap 以上離れて中央に置ける幅の小さい方
     * （入らなければ縮め、描く側が名前を … で省く）
     */
    fun headPlaces(width: Float, titleW: Float, presetW: Float, closeW: Float, gap: Float): List<Place> {
        val side = maxOf(titleW, closeW) + gap
        val w = minOf(presetW, width - 2 * side).coerceAtLeast(0f)
        return HEAD.map {
            when (it) {
                HeadPart.TITLE -> Place(0f, titleW)
                HeadPart.PRESET -> Place((width - w) / 2, w)
                HeadPart.CLOSE -> Place(width - closeW, closeW)
            }
        }
    }

    /** プリセットのボタンを省かずに置ける行の幅の下限（これより狭い行では名前を … で省く） */
    fun fullWidth(titleW: Float, presetW: Float, closeW: Float, gap: Float): Float = presetW + 2 * (maxOf(titleW, closeW) + gap)

    /** 札の高さの下限 [dp]（長押ししやすいように） */
    const val CHIP_MIN_HEIGHT_DP = 44f

    /** 札の高さ: 2 行の文字（1 行目 line1・2 行目 line2 の高さ）と上下の余白 pad が入る高さ。minH より低くしない（どの札も同じ高さ） */
    fun chipHeight(line1: Float, line2: Float, pad: Float, minH: Float): Float = maxOf(line1 + line2 + 2 * pad, minH)

    /**
     * 札の中身: changed は変えた所の数（0 は「初期値」）、origin は 2 行目に出す元のプリセット（カスタムのときだけ。ほかは null）。
     * 長押しで初期値に戻せるのは変えた所があるときだけ
     */
    data class StatusChip(val changed: Int, val origin: TravelMode?) {
        val resettable: Boolean get() = changed > 0
    }

    /** 列 col の札（プリセットは選んでいるプリセット、共通は共通の値と表示言語） */
    fun statusChip(s: NavSettings, col: StatusColumn, language: LanguageMode = LanguageMode.SYSTEM): StatusChip = when (col) {
        StatusColumn.PRESET -> StatusChip(s.changedCount(s.travelMode), s.travelMode.takeIf { it.customIndex != null }?.let(s::baseOf))
        StatusColumn.COMMON -> StatusChip(s.commonChangedCount(language), null)
    }
}
