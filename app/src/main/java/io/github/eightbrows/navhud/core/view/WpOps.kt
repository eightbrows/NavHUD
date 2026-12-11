package io.github.eightbrows.navhud.core.view

/**
 * WP の操作（20261211-D02）: 前は WP ボタン列の左端の「WP」（WP設定の画面を開く）から行っていた操作を、FILE の画面（「軌跡と WP」）の WP タブの
 * いちばん上の行「WP の操作」に移した。「WP」のボタンはなくした（WP ボタン列の WP1, WP2… は今のまま）。
 * 行のボタンは、よく使う 4 つ（貼り付け・読み込み・書き出し・クリア）と、残りの全部ができる WP設定の画面を開く「一覧・編集」。
 */
object WpOps {

    /** 「WP の操作」の行のボタン（左から） */
    enum class Op {
        /** WP設定の画面（一覧・編集）を開く。追加・編集・削除・並べ替え・有効 / 無効・逆順・時刻の調整・WP エディタもここから */
        LIST,
        /** クリップボードの座標を貼り付ける */
        PASTE,
        /** ファイル（CSV・GPX）を選んで読み込む */
        IMPORT,
        /** 今の WP リストを書き出す */
        EXPORT,
        /** WP リストを外す（確認を出す。前回のリストの覚えも消す） */
        CLEAR,
    }

    /** 行の並び */
    val ROW: List<Op> = Op.entries.toList()

    /** 押せるか（WP設定の画面と同じ決まり）: 書き出しは WP が 1 つ以上、クリアは WP があるか前回のリストを覚えているとき。ほかはいつも */
    fun enabled(op: Op, wpCount: Int, hasList: Boolean): Boolean = when (op) {
        Op.EXPORT -> wpCount > 0
        Op.CLEAR -> wpCount > 0 || hasList
        else -> true
    }

    /** 前（20261211-D01 まで）の WP設定の画面の操作。どれも FILE の画面から行える（where） */
    enum class Former {
        ADD, EDIT, DELETE, MOVE, ENABLE, PASTE, IMPORT, EXPORT, EDITOR, REVERSE, ADJUST_TIMES, CLEAR,
    }

    /** 前の操作を、FILE の WP タブのどのボタンから行うか（行に直接あるものはそのボタン、ほかは「一覧・編集」の画面の中） */
    fun where(f: Former): Op = when (f) {
        Former.PASTE -> Op.PASTE
        Former.IMPORT -> Op.IMPORT
        Former.EXPORT -> Op.EXPORT
        Former.CLEAR -> Op.CLEAR
        else -> Op.LIST
    }
}
