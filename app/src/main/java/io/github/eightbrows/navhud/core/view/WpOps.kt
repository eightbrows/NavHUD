package io.github.eightbrows.navhud.core.view

/**
 * WP の操作（20261211-D02。20261212-D06 に整理した）: WP を読み込むのは FILE の画面（「軌跡と WP」）の WP タブの一覧から選んで「読み込む」だけ。
 * そのほかの操作（追加・貼り付け・書き出し・クリア・WP エディタ・逆順・時刻の一括調整・一覧の編集）は WP設定の画面にまとめ、
 * WP タブのいちばん下の「WP の一覧・編集…」から開く（D02〜D04 の WP タブのいちばん上の「WP の操作」の行と、WP設定の画面の「インポート」はなくした）。
 */
object WpOps {

    /** WP設定の画面でできる操作（20261212-D06。上の行のボタンと、一覧の行の操作） */
    enum class Op { ADD, PASTE, EXPORT, EDITOR, REVERSE, ADJUST_TIMES, CLEAR, EDIT, DELETE, MOVE, ENABLE }

    /** WP設定の画面の上の行のボタン（左から。インポートはない） */
    val BUTTONS: List<Op> = listOf(Op.ADD, Op.PASTE, Op.EXPORT, Op.EDITOR, Op.REVERSE, Op.ADJUST_TIMES, Op.CLEAR)

    /**
     * 押せるか（前と同じ決まり）: 書き出しは WP が 1 つ以上、逆順は 2 つ以上、時刻の一括調整は目標時刻の入った WP があるとき、
     * クリアは WP があるか前回のリストを覚えているとき。ほかはいつも
     */
    fun enabled(op: Op, wpCount: Int, hasTargetTime: Boolean, hasList: Boolean): Boolean = when (op) {
        Op.EXPORT -> wpCount > 0
        Op.REVERSE -> wpCount >= 2
        Op.ADJUST_TIMES -> hasTargetTime
        Op.CLEAR -> wpCount > 0 || hasList
        else -> true
    }

    /** WP設定の画面をどこから開いたか（20261212-D01）: FILE の WP タブの「WP の一覧・編集…」（PICKER）か、ほかの所（OTHER） */
    enum class ListFrom { PICKER, OTHER }

    /** WP設定の画面から戻る先 */
    enum class Back {
        /** 地図（メイン画面） */
        MAP,
        /** FILE の画面（軌跡と WP を選ぶ画面）の WP タブ */
        PICKER_WPS,
    }

    /**
     * WP設定の画面から戻る先（20261212-D01）: 「WP の一覧・編集…」から開いたなら FILE の画面の WP タブ（D02 は地図）。
     * ほかの所から開いたなら今のまま地図
     */
    fun backFrom(from: ListFrom): Back = if (from == ListFrom.PICKER) Back.PICKER_WPS else Back.MAP
}
