package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import io.github.eightbrows.navhud.core.io.StoredSettingsFile
import io.github.eightbrows.navhud.core.view.SettingKey
import io.github.eightbrows.navhud.core.view.SettingsOutline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 設定を変えた回数（20261212-D07）: 設定画面を閉じるときに、その画面で項目の操作をして開いたときと値が変わっている項目に 1 を足す。
 * 設定ファイルごと（自端末の設定も）に持ち、書き出し・読み込み・複製で写す。開発者モードで項目の名前の横に出す
 */
class ChangeCountsTest {

    /** 設定画面を 1 回開いて閉じる（VM の updateSettingItem・updateSettings と同じく、変えたあと storeActive する） */
    private class Screen(var s: NavSettings) {
        val session = SettingsSession(s)

        /** 項目の操作（数える） */
        fun item(k: SettingKey, f: (NavSettings) -> NavSettings) = item(k.name, f)
        fun item(name: String, f: (NavSettings) -> NavSettings) {
            val before = s
            s = f(s).storeActive()
            session.record(name, before, s)
        }

        /** 項目の操作でない変更（プリセットの切り替え・初期値に戻す。数えない） */
        fun other(f: (NavSettings) -> NavSettings) { s = f(s).storeActive() }

        fun close(): Set<String> = session.finish(s)
    }

    @Test
    fun oneForEachChangedItemPerScreen() {
        val sc = Screen(NavSettings())
        // 何度変えても 1
        sc.item(SettingKey.BUTTON_OPACITY) { it.copy(buttonOpacityPct = 40) }
        sc.item(SettingKey.BUTTON_OPACITY) { it.copy(buttonOpacityPct = 60) }
        sc.item(SettingKey.BUTTON_OPACITY) { it.copy(buttonOpacityPct = 20) }
        sc.item(SettingKey.ARRIVAL_RADIUS) { it.editReach { p -> p.copy(reachRadiusM = 50.0) } }
        assertEquals(setOf("BUTTON_OPACITY", "ARRIVAL_RADIUS"), sc.close())
        val counts = ChangeCounts.add(ChangeCounts.add(emptyMap(), sc.close()), sc.close())
        assertEquals(mapOf("BUTTON_OPACITY" to 2, "ARRIVAL_RADIUS" to 2), counts)
    }

    @Test
    fun revertedOrUntouchedItemsAreNotCounted() {
        val start = NavSettings(buttonOpacityPct = 60)
        val sc = Screen(start)
        // 変えて元に戻した
        sc.item(SettingKey.BUTTON_OPACITY) { it.copy(buttonOpacityPct = 20) }
        sc.item(SettingKey.BUTTON_OPACITY) { it.copy(buttonOpacityPct = 60) }
        // 押したが値が変わらない（いちばん上の値でさらに ＋ など）
        sc.item(SettingKey.NUMBERS_OPACITY) { it }
        assertTrue(sc.close().isEmpty())
    }

    @Test
    fun presetSwitchAndResetAreNotCounted() {
        val sc = Screen(NavSettings())
        // プリセットの切り替えでは値（今の値）が変わっても数えない
        sc.other { it.selectTravelMode(TravelMode.WALK) }
        sc.other { it.selectTravelMode(TravelMode.CAR) }
        assertTrue(sc.close().isEmpty())
        // 初期値に戻すも数えない（項目で変えた値を、初期値に戻すで開いたときの値に戻した → 数えない）
        val sc2 = Screen(NavSettings())
        sc2.item(SettingKey.UI_COLOR) { it.copy(uiTheme = ColorTheme.AMBER) }
        sc2.other { it.resetAll() }
        assertTrue(sc2.close().isEmpty())
        // 変えた値で開いて、初期値に戻すだけ → 値は変わったが項目の操作でないので数えない
        val sc3 = Screen(NavSettings(uiTheme = ColorTheme.AMBER))
        sc3.other { it.resetAll() }
        assertTrue(sc3.close().isEmpty())
    }

    @Test
    fun presetValuesAreOneCountPerItem() {
        // 自動車と歩行の両方で到達の半径を変えても、項目ごとに 1（どのプリセットで変えたかは分けない）
        val sc = Screen(NavSettings())
        sc.item(SettingKey.ARRIVAL_RADIUS) { it.editReach { p -> p.copy(reachRadiusM = 50.0) } }
        sc.other { it.selectTravelMode(TravelMode.WALK) }
        sc.item(SettingKey.ARRIVAL_RADIUS) { it.editReach { p -> p.copy(reachRadiusM = 40.0) } }
        assertEquals(setOf("ARRIVAL_RADIUS"), sc.close())
        // 表は行ごと（地図の表の高速道路）
        val sc2 = Screen(NavSettings())
        sc2.item("MAP_TABLE.MOTORWAY") { it.withMapRange(MapItem.MOTORWAY, MapRange.UPTO_10KM) }
        assertEquals(setOf("MAP_TABLE.MOTORWAY"), sc2.close())
    }

    @Test
    fun savedTextAndLabel() {
        val c = mapOf("UI_COLOR" to 3, "ARRIVAL_RADIUS" to 1)
        assertEquals("ARRIVAL_RADIUS:1,UI_COLOR:3", ChangeCounts.encode(c))
        assertEquals(c, ChangeCounts.decode(ChangeCounts.encode(c)))
        assertEquals(mapOf("A" to 2), ChangeCounts.decode(" A:2 ,B:0,C:x,,D"))
        assertEquals("", ChangeCounts.encode(emptyMap()))
        assertEquals(emptyMap<String, Int>(), ChangeCounts.decode(null))
        assertEquals("×3", ChangeCounts.label(3))
        assertNull(ChangeCounts.label(0))
    }

    // ---- 設定ファイルごと・書き出し・読み込み・複製 ----

    private class Backend : SettingsLibraryBackend {
        var mine = NavSettings()
        val stored = LinkedHashMap<String, StoredSettingsFile>()
        private var n = 0
        override fun loadMine() = mine
        override fun saveMine(s: NavSettings) { mine = s }
        override fun saveTravelMode(m: TravelMode) { mine = mine.selectTravelMode(m) }
        override var mineComment: String = ""
        override var mineShortName: String? = null
        override var mineCounts: Map<String, Int> = emptyMap()
        override var activeId: String? = null
        override fun files() = stored.values.toList()
        override fun writeFile(f: StoredSettingsFile) { stored[f.id] = f }
        override fun deleteFile(id: String) { stored.remove(id) }
        override fun newId() = "f%03d".format(++n)
    }

    @Test
    fun countsBelongToTheActiveSettingsFile() {
        val b = Backend()
        val lib = SettingsLibrary(b)
        lib.addCounts(listOf("UI_COLOR"))
        lib.addCounts(listOf("UI_COLOR", "PAN_RETURN"))
        assertEquals(mapOf("UI_COLOR" to 2, "PAN_RETURN" to 1), b.mineCounts)
        // 複製すると数も写す
        val id = (lib.duplicate(SettingsLibrary.MINE, { "$it copy" }, "Mine", "MINE") as SettingsLibrary.AddResult.Added).id
        assertEquals(b.mineCounts, lib.file(id)!!.doc.counts)
        // 切り替えると、その設定ファイルの数に足す（自端末の設定の数は変えない）
        lib.switchTo(id, TravelMode.CAR)
        lib.addCounts(listOf("UI_COLOR"))
        assertEquals(3, lib.counts()["UI_COLOR"])
        assertEquals(2, b.mineCounts["UI_COLOR"])
        // 値を書いても数は残る
        lib.save(NavSettings(uiTheme = ColorTheme.AMBER))
        assertEquals(3, lib.file(id)!!.doc.counts["UI_COLOR"])
        // 回数を 0 に戻すのは今の設定ファイルだけ
        lib.resetCounts()
        assertTrue(lib.counts().isEmpty())
        assertEquals(2, b.mineCounts["UI_COLOR"])
        assertEquals(ColorTheme.AMBER, lib.loadActive().uiTheme)
    }

    @Test
    fun exportAndImportCarryTheCounts() {
        val b = Backend()
        val lib = SettingsLibrary(b)
        b.mineCounts = mapOf("UI_COLOR" to 3, "MAP_TABLE.MOTORWAY" to 1)
        val doc = lib.exportDoc(SettingsLibrary.MINE, "Mine", "MINE", SettingsFileSource(appVersion = "20261212-D07"))!!
        assertEquals(b.mineCounts, doc.counts)
        val text = SettingsFileJson.write(doc)
        assertTrue(text.contains("\"changeCounts\""))
        val back = (SettingsFileJson.read(text.toByteArray()) as SettingsFileRead.Ok).doc
        assertEquals(b.mineCounts, back.counts)
        // 回数は値ではない（settings に入らない・違いの画面・読めない項目に出ない）
        assertFalse(back.values.keys.any { it.contains("UI_COLOR") || it.contains("changeCounts") })
        assertTrue(SettingsCodec.importIssues(back.values).isEmpty())
        assertTrue(SettingsCodec.diff(NavSettings(), SettingsLibrary.settingsOf(back.values, TravelMode.CAR)).isEmpty())
        // 読み込んで一覧に足すと数も入る
        val id = (lib.add(back, "Mine") as SettingsLibrary.AddResult.Added).id
        assertEquals(b.mineCounts, lib.file(id)!!.doc.counts)
    }

    @Test
    fun formatTwoFilesWithoutCountsStillRead() {
        // 形式の番号は 2 のまま（回数は足しただけ）。前の版の書き出し（回数なし）も読め、回数は 0
        assertEquals(2L, SettingsFileJson.FILE_FORMAT)
        val old = """{ "kind": "NavHUD-settings", "fileFormat": 2, "name": "前", "shortName": "前", "comment": "",
            "settings": { "settingsFormat": "2", "panReturnSec": "45" } }"""
        val doc = (SettingsFileJson.read(old.toByteArray()) as SettingsFileRead.Ok).doc
        assertTrue(doc.counts.isEmpty())
        assertEquals("45", doc.values["panReturnSec"])
        // 回数がないときは書き出しに changeCounts を書かない。0 以下・数でないものは読み飛ばす
        assertFalse(SettingsFileJson.write(SettingsFileDoc("a", "a", "", emptyMap())).contains("changeCounts"))
        val odd = """{ "kind": "NavHUD-settings", "fileFormat": 2, "name": "a", "shortName": "a", "comment": "",
            "changeCounts": { "A": 2, "B": 0, "C": "x", "D": -1 }, "settings": { } }"""
        assertEquals(mapOf("A" to 2), (SettingsFileJson.read(odd.toByteArray()) as SettingsFileRead.Ok).doc.counts)
    }

    // ---- 開発者モード ----

    @Test
    fun developerMode() {
        // ON のときだけ回数を出す（0 は出さない）
        assertEquals("×3", SettingsOutline.countLabel(true, 3))
        assertNull(SettingsOutline.countLabel(true, 0))
        assertNull(SettingsOutline.countLabel(false, 3))
        // 「回数を 0 に戻す」は ON のときだけ。ほかの項目はいつも
        assertTrue(SettingsOutline.shownItem(SettingKey.DEV_RESET_COUNTS, true))
        assertFalse(SettingsOutline.shownItem(SettingKey.DEV_RESET_COUNTS, false))
        assertTrue(SettingsOutline.shownItem(SettingKey.DEV_MODE, false))
        // ⚙ の長押しは ON のときだけ開発用の画面
        assertTrue(SettingsOutline.debugOnLongPress(true))
        assertFalse(SettingsOutline.debugOnLongPress(false))
        // 端末の設定: 設定の値（設定ファイル）に入らない
        assertFalse(SettingsCodec.fullValues(NavSettings()).keys.any { it.contains("developer", ignoreCase = true) || it.contains("changeCount", ignoreCase = true) })
        assertTrue(NavSettings::class.java.declaredFields.none { it.name.contains("dev", ignoreCase = true) })
    }
}
