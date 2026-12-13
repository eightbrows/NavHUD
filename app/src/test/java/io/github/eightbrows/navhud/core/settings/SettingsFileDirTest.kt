package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 設定ファイルを書けなかったときの知らせ: 同じ置き場所（アプリの起動の中で 1 つ）で、初めて失敗したときの 1 回だけ */
class SettingsFileDirTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(id: String) = StoredSettingsFile(id, SettingsFileDoc(name = id, shortName = "S", comment = "", values = mapOf("travelMode" to "CAR")))

    /** 書けない置き場所: フォルダのはずの所がファイル（フォルダを作れず、中に書けない） */
    private fun brokenDir(): File = File(tmp.newFile("not_a_dir"), "settings_files")

    @Test
    fun tellsOnceWhenWritingFails() {
        val dir = SettingsFileDir(brokenDir())
        var told = 0
        dir.onWriteFailed = { told++ }
        dir.write(file("f1"))
        assertEquals(1, told)
        // 続けて失敗しても、くり返さない
        dir.write(file("f2"))
        dir.write(file("f1"))
        assertEquals(1, told)
    }

    @Test
    fun tellsWhenTheListenerComesLater() {
        // 知らせの出し先ができる前に失敗した（起動のときの形式 1 の書き直しなど）: 出し先を渡したときに 1 回
        val dir = SettingsFileDir(brokenDir())
        dir.write(file("f1"))
        var told = 0
        dir.onWriteFailed = { told++ }
        assertEquals(1, told)
        dir.write(file("f2"))
        assertEquals(1, told)
    }

    @Test
    fun saysNothingWhenWritingWorks() {
        val root = tmp.newFolder("ok")
        val dir = SettingsFileDir(root)
        var told = 0
        dir.onWriteFailed = { told++ }
        dir.write(file("f1"))
        assertEquals(0, told)
        assertTrue(File(root, "f1.json").isFile)
    }
}
