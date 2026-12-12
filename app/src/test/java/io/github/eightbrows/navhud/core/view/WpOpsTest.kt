package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.ui.NavViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WP の操作（20261211-D02。20261212-D06 に整理した）: 読み込みは FILE の画面の WP タブの一覧から選んで「読み込む」だけ。
 * ほかの操作は WP設定の画面にまとめ（インポートはない）、WP タブのいちばん下の「WP の一覧・編集…」から開く。前の「WP の操作」の行と古いファイルの画面はない
 */
class WpOpsTest {

    @Test
    fun wpSettingsButtons() {
        // 上の行: 追加・貼り付け・書き出し・WP エディタ・逆順・時刻の一括調整・クリア（インポートはない）
        assertEquals(
            listOf(WpOps.Op.ADD, WpOps.Op.PASTE, WpOps.Op.EXPORT, WpOps.Op.EDITOR, WpOps.Op.REVERSE, WpOps.Op.ADJUST_TIMES, WpOps.Op.CLEAR),
            WpOps.BUTTONS,
        )
        assertTrue(WpOps.Op.entries.none { it.name.contains("IMPORT") || it.name == "LIST" })
        // 一覧の編集（編集・削除・並べ替え・有効 / 無効）も WP設定の画面
        assertEquals(
            setOf(WpOps.Op.EDIT, WpOps.Op.DELETE, WpOps.Op.MOVE, WpOps.Op.ENABLE),
            WpOps.Op.entries.toSet() - WpOps.BUTTONS.toSet(),
        )
    }

    @Test
    fun enabledLikeBefore() {
        // WP がない・リストも覚えていない: 書き出し・逆順・時刻の一括調整・クリアは押せない。追加・貼り付け・WP エディタはいつも
        for (op in listOf(WpOps.Op.EXPORT, WpOps.Op.REVERSE, WpOps.Op.ADJUST_TIMES, WpOps.Op.CLEAR)) assertFalse("$op", WpOps.enabled(op, 0, false, false))
        for (op in listOf(WpOps.Op.ADD, WpOps.Op.PASTE, WpOps.Op.EDITOR)) assertTrue("$op", WpOps.enabled(op, 0, false, false))
        // 前回のリストを覚えているだけでもクリアは押せる（書き出しは WP が要る）
        assertTrue(WpOps.enabled(WpOps.Op.CLEAR, 0, false, true))
        assertFalse(WpOps.enabled(WpOps.Op.EXPORT, 0, false, true))
        // 逆順は 2 つから、時刻の一括調整は目標時刻の入った WP があるとき
        assertFalse(WpOps.enabled(WpOps.Op.REVERSE, 1, false, false))
        assertTrue(WpOps.enabled(WpOps.Op.REVERSE, 2, false, false))
        assertFalse(WpOps.enabled(WpOps.Op.ADJUST_TIMES, 3, false, false))
        assertTrue(WpOps.enabled(WpOps.Op.ADJUST_TIMES, 3, true, false))
    }

    /** 古いファイルの画面（FileSheet）・WP のインポート・「WP の操作」の行の文字がない */
    @Test
    fun oldFileScreenIsGone() {
        assertTrue(runCatching { Class.forName("io.github.eightbrows.navhud.ui.FileSheetKt") }.isFailure)
        assertTrue(NavViewModel::class.java.methods.none { it.name in setOf("openFileSheet", "importWaypoints", "openRecent", "getFileSheet") })
        val strings = R.string::class.java.fields.map { it.name }.toSet()
        for (n in listOf("wp_import", "wp_ops_title", "wp_ops_import", "wp_ops_export", "wp_ops_list", "sheet_recent", "sheet_choose")) assertFalse(n, n in strings)
        // 新しい文字
        // 20261212-D08: 「軌跡なし」の行はなくし、中央のブロックの ✕ に
        for (n in listOf("wp_list_edit", "picker_clear_track", "wp_dirty_band")) assertTrue(n, n in strings)
    }

    @Test
    fun noWpButtonAndFileInBothSources() {
        // WP ボタン列は WP1, WP2… だけ（左端の「WP」はない）
        assertTrue(WpStripLayout.items(0).isEmpty())
        assertEquals((0 until 5).map { WpStripLayout.Item.Wp(it) }, WpStripLayout.items(5))
        // 左の列の FILE は LIVE・REPLAY とも
        for (k in SourceKind.entries) assertTrue("$k", MainLayout.TrackControl.FILE in MainLayout.trackControls(k))
    }

    /** 20261212-D01: 「WP の一覧・編集…」から開いた WP設定の画面から戻ると FILE の画面の WP タブ。ほかの所から開いたときは今のまま地図 */
    @Test
    fun backFromTheList() {
        assertEquals(WpOps.Back.PICKER_WPS, WpOps.backFrom(WpOps.ListFrom.PICKER))
        assertEquals(WpOps.Back.MAP, WpOps.backFrom(WpOps.ListFrom.OTHER))
    }
}
