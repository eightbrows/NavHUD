package io.github.eightbrows.navhud.core.view

/**
 * 設定画面の上の固定の部分（20261214-D02）の並び。Android に依存しない。
 *
 * 1 行目: 左に題「設定」・中央に選んでいるプリセットのボタン（「自動車 ▼」。押すとプリセットの一覧）・右に「閉じる」。
 * 2 行目: 選んでいるプリセットの状態（「自動車：初期値のまま」）・右の端に「凡例」。
 * 3 行目: 共通の値の状態（「共通：変えた所 2」）・右の端に「初期値に戻す」（カスタムは「コピーする…」「初期値に戻す…」）。
 * 2 行目と 3 行目の「：」の位置はそろえる（名前の欄の幅は 2 つの名前の長い方）。
 * 2 行目・3 行目の文字とボタンが 1 行に入らないとき（カスタムの「コピーする…」「初期値に戻す…」・長い名前・英語）は、
 * ボタンを次の行の右の端に置く（statusWraps。文字を切らない）
 */
object SettingsTopLayout {

    /** 1 行目の部品（左から） */
    enum class HeadPart { TITLE, PRESET, CLOSE }

    val HEAD: List<HeadPart> = HeadPart.entries

    /** 2 行目・3 行目の部品（左から。右の端はボタン） */
    enum class StatusRow { PRESET, COMMON }

    val STATUS_ROWS: List<StatusRow> = StatusRow.entries

    /** 1 行目の中央のボタンの置き場所: 左の端と幅（どれも同じ単位） */
    data class Place(val left: Float, val width: Float) {
        val right get() = left + width
    }

    /**
     * 1 行目の中央のボタンの置き場所。行の幅 width（題の左の端が 0）、題の右の端 titleRight、ボタンの幅 buttonW、「閉じる」の左の端 closeLeft、
     * 部品のすき間 gap。ボタンは行の中央に置く。右の「閉じる」とのすき間が取れないとき（詰まるとき）は左へ寄せる。
     * 題とのすき間までしか寄せず、それでも入らないときは、ボタンの幅を題と「閉じる」の間に縮める（文字は描く側が … で省く）
     */
    fun presetButton(width: Float, titleRight: Float, buttonW: Float, closeLeft: Float, gap: Float): Place {
        val minLeft = titleRight + gap
        val room = (closeLeft - gap - minLeft).coerceAtLeast(0f)
        val w = minOf(buttonW, room)
        val centered = (width - w) / 2
        val left = centered.coerceIn(minLeft, minLeft + room - w)
        return Place(left, w)
    }

    /**
     * 2 行目・3 行目で、ボタンを次の行へ送るか: 文字の幅 textW と、すき間 gap と、右の端のボタンの幅 buttonsW が、行の幅 width に入らなければ true
     */
    fun statusWraps(width: Float, textW: Float, buttonsW: Float, gap: Float): Boolean = textW + gap + buttonsW > width
}
