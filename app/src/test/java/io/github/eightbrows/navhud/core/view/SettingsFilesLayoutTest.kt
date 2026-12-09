package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.view.SettingsFilesLayout.DiffButton
import io.github.eightbrows.navhud.core.view.SettingsFilesLayout.RowAction
import org.junit.Assert.assertEquals
import org.junit.Test

/** 設定ファイルの一覧の各行の操作と、違いの画面のボタン（20261209-D06） */
class SettingsFilesLayoutTest {

    @Test
    fun rowActions() {
        // 「切り替える」「違いを見る」「書き出す」「複製」「削除」（「編集」はない）
        assertEquals(listOf(RowAction.SWITCH, RowAction.DIFF, RowAction.EXPORT, RowAction.DUPLICATE, RowAction.DELETE), SettingsFilesLayout.rowActions(isMine = false))
        // 自端末の設定の行には削除なし（書き出す・複製はある）
        assertEquals(listOf(RowAction.SWITCH, RowAction.DIFF, RowAction.EXPORT, RowAction.DUPLICATE), SettingsFilesLayout.rowActions(isMine = true))
    }

    @Test
    fun diffButtons() {
        // 読み込む前: 「一覧に追加」と「やめる」の 2 つ（「足して切り替える」はない）
        assertEquals(listOf(DiffButton.ADD_TO_LIST, DiffButton.CANCEL), SettingsFilesLayout.diffButtons(importing = true))
        // 一覧の「違いを見る」: 「閉じる」だけ
        assertEquals(listOf(DiffButton.CLOSE), SettingsFilesLayout.diffButtons(importing = false))
    }
}
