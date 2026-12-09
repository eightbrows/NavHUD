package io.github.eightbrows.navhud.core.view

/**
 * 設定ファイルの一覧と違いの画面のボタンの並び（20261209-D06）。Android に依存しない
 */
object SettingsFilesLayout {

    /** 一覧の各行の操作 */
    enum class RowAction { SWITCH, DIFF, EXPORT, DUPLICATE, DELETE }

    /**
     * 一覧の各行の操作（左から）: 「切り替える」「違いを見る」「書き出す」「複製」「削除」。自端末の設定の行には削除なし。
     * 書き出す・複製の相手はその行の設定ファイル（今使っているものに限らない）。20261209-D05 の「編集」は外した
     */
    fun rowActions(isMine: Boolean): List<RowAction> =
        RowAction.entries.filter { !(isMine && it == RowAction.DELETE) }

    /** 違いの画面のボタン */
    enum class DiffButton { ADD_TO_LIST, CANCEL, CLOSE }

    /**
     * 違いの画面のボタン（左から）: 読み込む前は「一覧に追加」（前の「足す」）と「やめる」の 2 つ（「足して切り替える」は外した）。
     * 一覧の「違いを見る」は「閉じる」だけ
     */
    fun diffButtons(importing: Boolean): List<DiffButton> =
        if (importing) listOf(DiffButton.ADD_TO_LIST, DiffButton.CANCEL) else listOf(DiffButton.CLOSE)
}
