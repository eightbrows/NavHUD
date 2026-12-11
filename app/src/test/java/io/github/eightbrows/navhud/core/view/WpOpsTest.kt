package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261211-D02: WP の操作を、WP ボタン列の左端の「WP」から FILE の画面の WP タブ（いちばん上の「WP の操作」）に移した。
 * 前の操作がどれも FILE から行えること、押せる決まりが WP設定の画面と同じこと、「WP」のボタンがないこと、LIVE でも FILE があること
 */
class WpOpsTest {

    @Test
    fun rowOrder() {
        assertEquals(listOf(WpOps.Op.LIST, WpOps.Op.PASTE, WpOps.Op.IMPORT, WpOps.Op.EXPORT, WpOps.Op.CLEAR), WpOps.ROW)
    }

    @Test
    fun everyFormerOperationIsReachableFromFile() {
        // 前の WP設定の画面の 12 の操作は、どれも行のボタンか、行の「一覧・編集」（WP設定の画面）から
        assertEquals(12, WpOps.Former.entries.size)
        for (f in WpOps.Former.entries) assertTrue("$f", WpOps.where(f) in WpOps.ROW)
        // よく使う 4 つは行に直接
        assertEquals(WpOps.Op.PASTE, WpOps.where(WpOps.Former.PASTE))
        assertEquals(WpOps.Op.IMPORT, WpOps.where(WpOps.Former.IMPORT))
        assertEquals(WpOps.Op.EXPORT, WpOps.where(WpOps.Former.EXPORT))
        assertEquals(WpOps.Op.CLEAR, WpOps.where(WpOps.Former.CLEAR))
        // 残りは WP設定の画面（一覧・編集）
        for (f in listOf(
            WpOps.Former.ADD, WpOps.Former.EDIT, WpOps.Former.DELETE, WpOps.Former.MOVE, WpOps.Former.ENABLE,
            WpOps.Former.EDITOR, WpOps.Former.REVERSE, WpOps.Former.ADJUST_TIMES,
        )) assertEquals("$f", WpOps.Op.LIST, WpOps.where(f))
    }

    @Test
    fun enabledLikeTheWpSettingsScreen() {
        // WP がない・リストも覚えていない: 書き出し・クリアは押せない。一覧・貼り付け・読み込みはいつも
        assertFalse(WpOps.enabled(WpOps.Op.EXPORT, 0, false))
        assertFalse(WpOps.enabled(WpOps.Op.CLEAR, 0, false))
        for (op in listOf(WpOps.Op.LIST, WpOps.Op.PASTE, WpOps.Op.IMPORT)) assertTrue(WpOps.enabled(op, 0, false))
        // 前回のリストを覚えているだけでもクリアは押せる（書き出しは WP が要る）
        assertTrue(WpOps.enabled(WpOps.Op.CLEAR, 0, true))
        assertFalse(WpOps.enabled(WpOps.Op.EXPORT, 0, true))
        // WP があれば全部
        assertTrue(WpOps.ROW.all { WpOps.enabled(it, 3, false) })
    }

    @Test
    fun noWpButtonAndFileInBothSources() {
        // WP ボタン列は WP1, WP2… だけ（左端の「WP」はない）
        assertTrue(WpStripLayout.items(0).isEmpty())
        assertEquals((0 until 5).map { WpStripLayout.Item.Wp(it) }, WpStripLayout.items(5))
        // 左の列の FILE は LIVE・REPLAY とも
        for (k in SourceKind.entries) assertTrue("$k", MainLayout.TrackControl.FILE in MainLayout.trackControls(k))
    }

    /** 20261212-D01: 「一覧・編集」から開いた WP設定の画面から戻ると FILE の画面の WP タブ。ほかの所から開いたときは今のまま地図 */
    @Test
    fun backFromTheList() {
        assertEquals(WpOps.Back.PICKER_WPS, WpOps.backFrom(WpOps.ListFrom.PICKER))
        assertEquals(WpOps.Back.MAP, WpOps.backFrom(WpOps.ListFrom.OTHER))
    }
}
