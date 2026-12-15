package io.github.eightbrows.navhud.core.view

/**
 * 設定画面の上の固定の部分（20261214-D02。20261214-D03 から 1 行目を 4 等分）の並び。Android に依存しない。
 *
 * 1 行目: 行の幅を 4 等分した升目に、左から 題「設定」・選んでいるプリセットのボタン（「自動車 ▼」。押すとプリセットの一覧）・
 *   「凡例」・「閉じる」を 1 つずつ置く（headPlace）。
 * 2 行目: 選んでいるプリセットの状態（「自動車：初期値のまま」「自動車：変えた所 1」。カスタムなら元も）だけ。
 * 3 行目: 共通の値の状態（「共通：変えた所 2」）だけ。
 * 2 行目と 3 行目の「：」の位置はそろえる（名前の欄の幅は 2 つの名前の長い方）。右の端のボタンは置かない（20261214-D03）ので、
 * どのプリセットでも 3 行。初期値に戻すのは「変えた所 N」の長押し、カスタムへのコピーはプリセットの一覧のいちばん下
 */
object SettingsTopLayout {

    /** 1 行目の部品（左の升目から） */
    enum class HeadPart { TITLE, PRESET, LEGEND, CLOSE }

    val HEAD: List<HeadPart> = HeadPart.entries

    /** 2 行目・3 行目（状態の文字だけ） */
    enum class StatusRow { PRESET, COMMON }

    val STATUS_ROWS: List<StatusRow> = StatusRow.entries

    /** 1 行目の部品の置き場所: 左の端と幅（どれも同じ単位） */
    data class Place(val left: Float, val width: Float) {
        val right get() = left + width
    }

    /**
     * 1 行目の部品 part の置き場所。行の幅 width を HEAD の数で等分した升目に置く。部品の幅は、ほしい幅 wanted と、
     * 升目から すき間 gap を引いた幅の小さい方（入らなければ縮める。プリセットの名前は描く側が … で省き、▼ は残す）。
     * 題は升目の左の端に、ほかは升目の中央に置く。どの部品も自分の升目の中にあり、となりとは gap 以上離れる
     */
    fun headPlace(width: Float, part: HeadPart, wanted: Float, gap: Float): Place {
        val cell = width / HEAD.size
        val cellLeft = cell * HEAD.indexOf(part)
        val w = minOf(wanted, cell - gap).coerceAtLeast(0f)
        val left = if (part == HeadPart.TITLE) cellLeft else cellLeft + (cell - w) / 2
        return Place(left, w)
    }
}
