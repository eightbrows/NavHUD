package io.github.eightbrows.navhud.core.view

/** 横並びの WP ボタン列（§6.4）の並べ方。Android に依存しない。 */
object WpStripLayout {

    /** 列のボタン: WP の番号（20261211-D02 から左端の「WP」はない。その操作は FILE の WP タブ。WpOps） */
    sealed interface Item {
        data class Wp(val index: Int) : Item
    }

    /**
     * 列に並べるボタン（20261108-D02）: 列はいつも出す（オンオフはない。高さも同じ）。左から WP1, WP2…。
     * 20261211-D02 から左端の「WP」（WP設定の画面を開く）はなくした。WP リストがない（0 件）ときは空の列
     */
    fun items(waypointCount: Int): List<Item.Wp> = (0 until waypointCount.coerceAtLeast(0)).map { Item.Wp(it) }

    /**
     * 左端に来るボタンの番号。次の WP が左から2番目に来るようにする（1番目は1つ前の WP）。
     * 次の WP がリストの最初なら 0（左詰め）。次の WP がなければ null（動かさない）。
     */
    fun firstIndex(next: Int?): Int? = next?.let { (it - 1).coerceAtLeast(0) }

    /**
     * 右端に足す空き（ボタン何個分か）。リストの最後のほうでも、次の WP を2番目のまま置けるようにする
     * （右側は空いてよい）。visible は一度に見せる数。
     */
    fun trailingSlots(visible: Int): Int = (visible - 2).coerceAtLeast(0)

    /**
     * ボタンの種類（20261216-D10）。見た目は look、色は ui の HudColors で決める:
     * - NEXT: 次の WP
     * - REACHED: 到達済み
     * - DISABLED: 無効（押せない）
     * - ENABLED: そのほかの有効な WP
     */
    enum class Face { NEXT, REACHED, DISABLED, ENABLED }

    fun face(index: Int, next: Int?, enabled: Boolean, reached: Boolean): Face = when {
        !enabled -> Face.DISABLED
        reached -> Face.REACHED
        index == next -> Face.NEXT
        else -> Face.ENABLED
    }

    /** ボタンの塗り: なし / ボタンの色をボタンの不透明度 × Tuning.BUTTON_ON_FILL_ALPHA で / 不透明（ボタンの不透明度によらない） */
    enum class Fill { NONE, BUTTON, OPAQUE }

    /** ボタンの文字: ボタンの色（黒の縁取り）/ 黒（ボタンの色の縁取り。反転）/ 白の太字（黒の縁取り） */
    enum class TextLook { COLOR, DARK, WHITE_BOLD }

    /** ボタンの見た目（枠はどれもボタンの色で、ボタンの不透明度に従う。文字もボタンの不透明度に従う） */
    data class Look(val fill: Fill, val text: TextLook)

    /**
     * 種類ごとの見た目（20261216-D11）:
     * - NEXT: 濃いマゼンタ（HudColors.WpNextFill）で不透明に塗り、枠はマゼンタ（HudColors.Active）、文字は白の太字
     *   （D10 はマゼンタの塗りと黒の文字）
     * - REACHED: UI の色の反転の塗り（前と同じ）
     * - DISABLED: グレーの枠と文字、ENABLED: UI の色の枠と文字（前と同じ）
     */
    fun look(face: Face): Look = when (face) {
        Face.NEXT -> Look(Fill.OPAQUE, TextLook.WHITE_BOLD)
        Face.REACHED -> Look(Fill.BUTTON, TextLook.DARK)
        Face.DISABLED, Face.ENABLED -> Look(Fill.NONE, TextLook.COLOR)
    }
}
