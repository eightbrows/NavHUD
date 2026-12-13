package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingsCodec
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
}
