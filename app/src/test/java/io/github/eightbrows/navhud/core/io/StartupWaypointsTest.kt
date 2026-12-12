package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SettingsCodec
import io.github.eightbrows.navhud.core.view.SettingKey
import io.github.eightbrows.navhud.ui.NavViewModel
import io.github.eightbrows.navhud.ui.WaypointUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起動のときの WP リスト（20261212-D04）: 「前回のリスト / リストを選ぶ / リストなし」のダイアログは出さない。
 * 20261212-D06 から設定「前回の WP リストを自動で開く」をなくし、軌跡と同じく、いつも前回のリストを開く（なければ WP なしで始める）
 */
class StartupWaypointsTest {

    @Test
    fun alwaysOpensThePreviousListWhenRemembered() {
        assertTrue(StartupWaypoints.openPrevious(hasSavedList = true))
        assertFalse(StartupWaypoints.openPrevious(hasSavedList = false))
    }

    /** 設定がなくなった: 設定の値・設定画面の項目・文字がない */
    @Test
    fun theSettingIsGone() {
        assertTrue(NavSettings::class.java.declaredFields.none { it.name == "autoOpenLastList" })
        assertTrue(SettingKey.entries.none { it.name == "AUTO_OPEN_LAST" })
        assertTrue(R.string::class.java.fields.none { it.name == "auto_open_last" })
        assertFalse("autoOpenLastList" in SettingsCodec.encode(NavSettings()))
    }

    /** 前の版の保存・設定ファイルに値が入っていても読み飛ばす（ほかの値は変わらない。保存からは消す。設定ファイルの読めない項目に数えない） */
    @Test
    fun oldSavedValueIsSkipped() {
        for (v in listOf("false", "true")) {
            val saved = SettingsCodec.encode(NavSettings(panReturnSec = 45)) + ("autoOpenLastList" to v)
            assertEquals(NavSettings(panReturnSec = 45), SettingsCodec.decode(saved))
            assertTrue(SettingsCodec.isObsoleteKey("autoOpenLastList"))
            assertTrue(SettingsCodec.importIssues(mapOf("autoOpenLastList" to v, "panReturnSec" to "45")).isEmpty())
        }
        // 書くときは書かない
        assertFalse(SettingsCodec.encode(SettingsCodec.decode(mapOf("settingsFormat" to "2", "autoOpenLastList" to "false"))).containsKey("autoOpenLastList"))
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
