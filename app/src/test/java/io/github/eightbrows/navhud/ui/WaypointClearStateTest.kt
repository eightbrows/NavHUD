package io.github.eightbrows.navhud.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP リストをクリアしたあとの画面の状態（20261102-D01）: リストを読み込んでいないとき（起動時の「リストなし」）と同じ。 */
class WaypointClearStateTest {

    @Test
    fun clearedStateIsTheSameAsNoList() {
        val loaded = WaypointUiState(
            listName = "wp_profile.csv", dirty = true, hasSavedList = true,
            message = UiText(1),
        )
        val msg = UiText(2)
        val cleared = loaded.cleared(msg)
        // リストなしで起動したとき（20261212-D04 から起動のときのダイアログはない）と同じ。メッセージ（クリアしました）だけ違う
        assertEquals(WaypointUiState(message = msg), cleared)
        assertNull(cleared.listName)
        assertFalse(cleared.dirty)
        // 前回のリストはない（次の起動で開かない）
        assertFalse(cleared.hasSavedList)
    }

    /** WP ボタン列はいつも出す（20261108-D02）: 出す・出さないの状態を持たない */
    @Test
    fun wpStripHasNoOnOff() {
        assertTrue(WaypointUiState::class.java.declaredFields.none { it.name == "showButtons" })
        assertTrue(NavViewModel::class.java.declaredMethods.none { it.name == "toggleWaypointButtons" })
    }
}
