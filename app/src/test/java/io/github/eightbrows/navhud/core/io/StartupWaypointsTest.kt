package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.ui.NavViewModel
import io.github.eightbrows.navhud.ui.WaypointUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起動のときの WP リスト（20261212-D04）: 「前回のリスト / リストを選ぶ / リストなし」のダイアログは出さない。
 * 設定「前回の WP リストを自動で開く」が ON で前回のリストがあれば開き、そうでなければリストなしで始める（前と同じ）
 */
class StartupWaypointsTest {

    @Test
    fun opensThePreviousListOnlyWhenOnAndRemembered() {
        assertTrue(StartupWaypoints.openPrevious(autoOpenLastList = true, hasSavedList = true))
        assertFalse(StartupWaypoints.openPrevious(autoOpenLastList = true, hasSavedList = false))
        assertFalse(StartupWaypoints.openPrevious(autoOpenLastList = false, hasSavedList = true))
        assertFalse(StartupWaypoints.openPrevious(autoOpenLastList = false, hasSavedList = false))
    }

    @Test
    fun thereIsNoStartupDialog() {
        // ダイアログを出すかの状態・ダイアログの選び方の操作・ダイアログの文字がない
        assertTrue(WaypointUiState::class.java.declaredFields.none { it.name == "startupPending" })
        assertTrue(NavViewModel::class.java.declaredMethods.none { it.name == "startWithoutList" })
        assertTrue(NavViewModel::class.java.methods.none { it.name == "openPreviousList" })
        assertTrue(R.string::class.java.fields.none { it.name.startsWith("startup_") })
    }
}
