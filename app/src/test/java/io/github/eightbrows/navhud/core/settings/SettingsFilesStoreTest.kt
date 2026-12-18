package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * 設定ファイルの置き場所と一覧（SettingsFileDir と SettingsLibrary）を、前の版（20261213-D02）が書いたファイルと保存で確かめる。
 * 見本は src/test/resources/settings_d02（設定ファイル 10 個・使っている設定ファイル・自端末の設定の保存）。
 * 設定の係（ui の SettingsController）が呼ぶ順に呼び、ファイルを読んだ回数も数える
 */
class SettingsFilesStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** 見本（前の版が書いたもの）を一時フォルダに写す */
    private fun d02(): File {
        val src = listOf(File(FIXTURE), File("app/$FIXTURE")).first { it.isDirectory }
        val dir = tmp.newFolder("d02")
        src.copyRecursively(dir)
        return dir
    }

    private fun lines(f: File): Map<String, String> =
        f.readLines(Charsets.UTF_8).filter { it.isNotEmpty() }.associate { it.substringBefore('\t') to it.substringAfter('\t') }

    /** フォルダの設定ファイルと、覚えるだけの自端末の設定。全部のファイルを読んだ回数と、読んだファイルの数を数える */
    private class Backend(root: File, val dir: SettingsFileDir = SettingsFileDir(File(root, "settings_files"))) : SettingsLibraryBackend {
        /** 自端末の設定の保存（SettingsStore と同じく SettingsCodec.encode の形） */
        var mine: Map<String, String> = emptyMap()
        var listCalls = 0
        var filesRead = 0
        override fun loadMine(): NavSettings = SettingsCodec.decode(mine)
        override fun saveMine(s: NavSettings) { mine = SettingsCodec.encode(s) }
        override fun saveTravelMode(m: TravelMode) { mine = mine + ("travelMode" to m.name) }
        override var mineComment: String = ""
        override var mineShortName: String? = null
        override var mineCounts: Map<String, Int> = emptyMap()
        override var activeId: String? = null
        override fun files(): List<StoredSettingsFile> = dir.list().also { listCalls++; filesRead += it.size }
        override fun writeFile(f: StoredSettingsFile) = dir.write(f)
        override fun deleteFile(id: String) = dir.delete(id)
        private var t = 1_800_000_000_000L
        override fun newId(): String = dir.newId(t++)
    }

    private fun open(root: File): Pair<Backend, SettingsLibrary> {
        val b = Backend(root)
        b.mine = lines(File(root, "mine.txt"))
        val extra = lines(File(root, "mine_extra.txt"))
        b.mineComment = extra.getValue("mineComment").replace("\\n", "\n")
        b.mineShortName = extra.getValue("mineShortName")
        b.mineCounts = ChangeCounts.decode(extra.getValue("mineChangeCounts"))
        b.activeId = File(root, "active.txt").readText().trim()
        return b to SettingsLibrary(b)
    }

    private fun bytesOf(root: File): Map<String, ByteArray> =
        File(root, "settings_files").listFiles()!!.sortedBy { it.name }.associate { it.name to it.readBytes() }

    private fun assertSameFiles(before: Map<String, ByteArray>, after: Map<String, ByteArray>) {
        assertEquals(before.keys, after.keys)
        for ((name, b) in before) assertArrayEquals(name, b, after.getValue(name))
    }

    @Test
    fun readsTheD02FilesAndWritesThemBackByteForByte() {
        val root = d02()
        val before = bytesOf(root)
        assertEquals(10, before.size)
        val (b, lib) = open(root)
        val mineBefore = b.mine
        // 書き直す前に読んだ値（予測の距離環は前の並びの保存として並べ直して読む。20261217-D01）
        val readBefore = before.keys.associateWith { n -> lib.settingsOf(n.removeSuffix(".json"), TravelMode.CAR) }
        val rows = lib.summary().rows
        assertEquals(11, rows.size)
        for (row in rows.filter { !it.isMine }) {
            lib.switchTo(row.id, TravelMode.CAR)
            // 設定画面で値を変えずに保存し、名前・識別名・コメントを同じ文字で入れ直し、回数を足さずに閉じる
            lib.save(lib.settingsOf(row.id, TravelMode.CAR))
            lib.rename(row.id, row.name)
            lib.setShortName(row.id, row.shortName)
            lib.setComment(row.id, row.comment)
            lib.addCounts(emptyList())
        }
        lib.switchTo(SettingsLibrary.MINE, TravelMode.CAR)
        lib.save(lib.settingsOf(SettingsLibrary.MINE, TravelMode.CAR))
        // 20261216-D10: なくした予測の線の値（walk.predictLine。見本の 3 つのファイルにある）は、書き直したときに消える。
        // 20261216-D11: 元が自動車のカスタムの 3 つ（予測の距離環 ON・文字 120%・WP の環 中点中心。見本の 2 つのファイルにある）は
        // 初期値と同じになり、書き直したときに消える（読んだ値は同じ）。
        // 20261217-D01: 予測の距離環の並びの印と、並べ直した枠のうち新しい初期値と違う枠が増える。
        // ほかの行は変えない（行の末尾のカンマは、最後の行が変わるので比べない）
        val gone = listOf(
            "    \"walk.predictLine\": \"true\",\n",
            "    \"custom1.predictRings\": \"true\",\n",
            "    \"custom1.predictTextPct\": \"120\",\n",
            "    \"custom1.wpRing\": \"MID\",\n",
            // 20261217-D01: 航空機の手動の幅 200 m が初期値と同じになった（見本の 2 つのファイル）
            "    \"air.altTapeSpanM\": \"200\",\n",
        )
        val ringLine = Regex("""^\s*"([a-z0-9]+\.predictRing\d+(On|Min)|predictRingOrder)":.*$""")
        fun lines(t: String) = t.lines().filter { !ringLine.matches(it) }.map { it.trimEnd().removeSuffix(",") }
        val after = bytesOf(root)
        assertEquals(before.keys, after.keys)
        for ((n, bytes) in before) {
            val text = String(after.getValue(n), Charsets.UTF_8)
            assertEquals(n, lines(gone.fold(String(bytes, Charsets.UTF_8)) { t, l -> t.replace(l, "") }), lines(text))
            // 並びの印がある
            assertTrue(n, text.contains("\"predictRingOrder\": \"2\""))
            // 書き直したファイルを読んだ値は、書き直す前に読んだ値と同じ
            assertEquals(n, readBefore.getValue(n), lib.settingsOf(n.removeSuffix(".json"), TravelMode.CAR))
            assertEquals(n, readBefore.getValue(n), SettingsLibrary(b).settingsOf(n.removeSuffix(".json"), TravelMode.CAR))
        }
        // 書き直しても、custom1 の値は前と同じ
        for (id in listOf("f1797000004000", "f1797000007000")) {
            val c1 = lib.settingsOf(id, TravelMode.CAR).presetOf(TravelMode.CUSTOM1)
            assertTrue(c1.predictRings)
            assertEquals(120, c1.predictTextPct)
            assertEquals(io.github.eightbrows.navhud.core.nav.WpRingMode.MID, c1.wpRing)
        }
        // 自端末の設定も、読んだ値は同じ（並びの印と並べ直した枠が増える）
        assertEquals(SettingsCodec.decode(mineBefore), SettingsCodec.decode(b.mine))
        assertEquals(SettingsCodec.RING_ORDER, b.mine[SettingsCodec.KEY_RING_ORDER])
        // 読み直しても同じ
        assertEquals(rows.map { it.copy(active = it.isMine) }, SettingsLibrary(b).rows(""))
    }

    @Test
    fun theListShowsAllFilesAndTheActiveOne() {
        val (b, lib) = open(d02())
        val s = lib.summary()
        assertEquals("f1797000006000", s.activeId)
        assertEquals("回数", s.activeName)
        assertEquals("回数", s.activeShortName)
        assertTrue(s.full)
        assertEquals(mapOf("A" to 2, "KEEP_SCREEN_ON" to 1), s.counts)
        assertEquals(listOf("", "自端末の設定のコピー", "歩き", "空", "カスタム", "初期値のまま", "回数"), s.rows.take(7).map { it.name })
        assertEquals(listOf(true, false), s.rows.take(2).map { it.isMine })
        assertEquals(listOf("f1797000006000"), s.rows.filter { it.active }.map { it.id })
        // 自端末の設定の行: 識別名とコメントは保存のもの
        assertEquals("私", s.rows[0].shortName)
        assertEquals("自端末\nの説明", s.rows[0].comment)
        // 使っている設定ファイルの値で動く（移動のプリセットの選択は自端末の保存のもの）
        val active = lib.loadActive()
        assertFalse(active.keepScreenOn)
        assertEquals(TravelMode.CAR, active.travelMode)
        // 使っている設定ファイルがなくなっていたら、自端末の設定
        b.activeId = "f0"
        assertNull(SettingsLibrary(b).summary().activeId)
    }

    @Test
    fun duplicateStopsWhenFullAndWritesTheSameJsonAsBefore() {
        val root = d02()
        val (b, lib) = open(root)
        assertEquals(SettingsLibrary.AddResult.Full, lib.duplicate("f1797000002000", { "${it}のコピー" }, "自端末の設定", "自端末"))
        assertEquals(10, bytesOf(root).size)
        // 消すと複製できる。中身は元と同じ（名前だけ「のコピー」。書き出しの情報は入れない）
        lib.delete("f1797000010000", TravelMode.CAR)
        val added = lib.duplicate("f1797000003000", { "${it}のコピー" }, "自端末の設定", "自端末") as SettingsLibrary.AddResult.Added
        assertEquals("空のコピー", added.name)
        val src = lib.file("f1797000003000")!!.doc
        val copy = lib.file(added.id)!!.doc
        // 値は今の版の形で書き直す（20261217-D01 から予測の距離環の並びの印と並べ直した枠が増える）。読んだ値は同じ
        assertEquals(src.copy(name = "空のコピー", source = copy.source, values = copy.values), copy)
        assertEquals(SettingsLibrary.settingsOf(src.values, TravelMode.CAR), SettingsLibrary.settingsOf(copy.values, TravelMode.CAR))
        assertEquals(SettingsCodec.RING_ORDER, copy.values[SettingsCodec.KEY_RING_ORDER])
        assertEquals(SettingsFileJson.write(copy), File(root, "settings_files/${added.id}.json").readText())
        assertTrue(lib.summary().full)
        assertEquals(b.files().size, 10)
    }

    @Test
    fun switchingAndDeletingNeverChangeTheDeviceSettings() {
        val (b, lib) = open(d02())
        val mine = b.mine
        val walk = lib.switchTo("f1797000002000", TravelMode.WALK)
        assertEquals(TravelMode.WALK, walk.travelMode)
        assertEquals("f1797000002000", lib.activeId)
        // 使っている設定ファイルの値を変えると、その設定ファイルに書く（自端末の設定は移動のプリセットの選択だけ）
        lib.save(walk.copy(keepScreenOn = false))
        assertFalse(lib.settingsOf("f1797000002000", TravelMode.WALK).keepScreenOn)
        assertEquals(mine + ("travelMode" to "WALK"), b.mine)
        // 使っている設定ファイルを消すと、自端末の設定に戻る
        val back = lib.delete("f1797000002000", TravelMode.WALK)!!
        assertEquals(SettingsCodec.decode(mine).selectTravelMode(TravelMode.WALK), back)
        assertNull(lib.activeId)
        assertNull(lib.file("f1797000002000"))
        // 使っていないものを消しても設定は変わらない。自端末の設定は消せない
        assertNull(lib.delete("f1797000003000", TravelMode.CAR))
        assertNull(lib.delete(SettingsLibrary.MINE, TravelMode.CAR))
        assertEquals(9, lib.summary().rows.size)
    }

    @Test
    fun namesAndCountsGoToTheActiveFile() {
        val root = d02()
        val (b, lib) = open(root)
        lib.rename("f1797000006000", "回数2")
        assertTrue(lib.setShortName("f1797000006000", "回2"))
        assertFalse(lib.setShortName("f1797000006000", "長すぎる名前"))
        lib.setComment("f1797000006000", "a\r\nb")
        lib.addCounts(listOf("A", "B"))
        val doc = lib.file("f1797000006000")!!.doc
        assertEquals(listOf("回数2", "回2", "a\nb"), listOf(doc.name, doc.shortName, doc.comment))
        assertEquals(mapOf("A" to 3, "KEEP_SCREEN_ON" to 1, "B" to 1), lib.counts())
        assertEquals(SettingsFileJson.write(doc), File(root, "settings_files/f1797000006000.json").readText())
        // 自端末の設定に切り替えると、識別名・コメント・回数は自端末の覚えに
        lib.switchTo(SettingsLibrary.MINE, TravelMode.CAR)
        lib.setComment(SettingsLibrary.MINE, "c")
        lib.addCounts(listOf("UI_COLOR"))
        lib.resetCounts()
        assertEquals("c", b.mineComment)
        assertEquals(emptyMap<String, Int>(), b.mineCounts)
        assertEquals(mapOf("A" to 3, "KEEP_SCREEN_ON" to 1, "B" to 1), lib.file("f1797000006000")!!.doc.counts)
    }

    @Test
    fun oldFormatFilesAreRewrittenOnce() {
        val root = tmp.newFolder("old")
        val dir = File(root, "settings_files").apply { mkdirs() }
        File(dir, "f1.json").writeText("""{"kind":"NavHUD-settings","fileFormat":1,"name":"山道（峠）","comment":"c","settings":{"keepScreenOn":"false"}}""")
        File(dir, "f2.json").writeText("not json")
        val list = SettingsFileDir(dir).list()
        assertEquals(listOf("f1"), list.map { it.id })
        assertEquals("山道（峠", list[0].doc.shortName)
        assertEquals(SettingsFileJson.write(list[0].doc), File(dir, "f1.json").readText())
        // 読めないファイルはそのまま。その名前の id は使わない
        assertEquals("not json", File(dir, "f2.json").readText())
        assertEquals("f3", SettingsFileDir(dir).newId(2))
    }

    /**
     * 設定の係（SettingsController）が、操作ごとにする呼び出し（同じ順）。一覧の欄を出し直すのは summary
     */
    private class Controller(val lib: SettingsLibrary) {
        fun start() { lib.loadActive(); lib.migrateMineShortName(); lib.summary() }
        fun changeValue(s: NavSettings) = lib.save(s)
        fun closeSettings() { lib.addCounts(listOf("UI_COLOR")); lib.summary() }
        fun typeName(n: String) { lib.activeId?.let { lib.rename(it, n) }; lib.summary() }
        fun typeShortName(n: String) { lib.setShortName(lib.activeId ?: SettingsLibrary.MINE, n); lib.summary() }
        fun typeComment(c: String) { lib.setComment(lib.activeId ?: SettingsLibrary.MINE, c); lib.summary() }
        fun openList() = lib.summary()
        fun switchTo(id: String) { lib.switchTo(id, TravelMode.CAR); lib.summary() }
        fun duplicate(id: String) { val r = lib.duplicate(id, { "$it copy" }, "Mine", "MINE"); lib.summary(); if (r is SettingsLibrary.AddResult.Added) lib.file(r.id) }
        fun delete(id: String) { lib.delete(id, TravelMode.CAR); lib.summary() }
    }

    /** 操作ごとの、全部のファイルを読んだ回数と、読んだファイルの数（ほかの設定ファイル 10 個・その 1 つを使っている） */
    private fun readsPerStep(): List<Triple<String, Int, Int>> {
        val (b, lib) = open(d02())
        val c = Controller(lib)
        val out = ArrayList<Triple<String, Int, Int>>()
        fun step(name: String, f: () -> Unit) {
            val l = b.listCalls
            val r = b.filesRead
            f()
            out += Triple(name, b.listCalls - l, b.filesRead - r)
        }
        step("start") { c.start() }
        val next = lib.loadActive().copy(keepScreenOn = true)
        step("changeValue") { c.changeValue(next) }
        step("closeSettings") { c.closeSettings() }
        step("typeName") { c.typeName("回数x") }
        step("typeShortName") { c.typeShortName("回x") }
        step("typeComment") { c.typeComment("x") }
        step("openList") { c.openList() }
        step("switchTo") { c.switchTo("f1797000002000") }
        step("delete") { c.delete("f1797000010000") }
        step("duplicate") { c.duplicate("f1797000003000") }
        return out
    }

    @Test
    fun readsPerStepWithTenFiles() {
        val steps = readsPerStep()
        steps.forEach { (n, l, r) -> println("reads\t$n\t$l\t$r") }
        // 起動のときに 1 回読むだけで、あとは読み直さない
        assertEquals(listOf("start" to 1), steps.filter { it.second > 0 }.map { it.first to it.second })
    }

    private companion object {
        const val FIXTURE = "src/test/resources/settings_d02"
    }
}
