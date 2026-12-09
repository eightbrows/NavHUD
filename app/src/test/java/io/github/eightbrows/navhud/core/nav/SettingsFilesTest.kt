package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.io.MiniJson
import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileError
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 設定ファイル（20261209-D04。SPEC §5.7）: 書き出しと読み込みの形、読めない項目、自分の設定を変えない決まり、数の上限、名前とコメント */
class SettingsFilesTest {

    /** 覚えるだけの置き場所。saveMine を呼んだ回数も数える */
    private class FakeBackend(var mine: NavSettings = NavSettings()) : SettingsLibraryBackend {
        var saveMineCalls = 0
        val stored = LinkedHashMap<String, StoredSettingsFile>()
        private var n = 0
        override fun loadMine() = mine
        override fun saveMine(s: NavSettings) { saveMineCalls++; mine = SettingsCodec.decode(SettingsCodec.encode(s)) }
        override fun saveTravelMode(m: TravelMode) { mine = mine.selectTravelMode(m) }
        override var mineComment: String = ""
        override var activeId: String? = null
        override fun files() = stored.values.toList()
        override fun writeFile(f: StoredSettingsFile) { stored[f.id] = f }
        override fun deleteFile(id: String) { stored.remove(id) }
        override fun newId() = "f%03d".format(++n)
    }

    /** 自動車・歩行・カスタム 1・共通の値を初期値から変えた設定 */
    private fun changed(): NavSettings = NavSettings(displayMode = DisplayMode.NORTH_UP, keepScreenOn = false)
        .editReach { it.copy(reachRadiusM = 200.0, predictRings = true, mapItems = it.mapItems + (MapItem.RAILWAY to MapRange.UPTO_50KM)) }
        .selectTravelMode(TravelMode.WALK).editReach { it.copy(predictLine = true, etaFactor = 0.5) }
        .selectTravelMode(TravelMode.CUSTOM1).editReach { it.copy(reachRadiusM = 50.0) }
        .selectTravelMode(TravelMode.CAR)
        .storeActive()

    private val source = SettingsFileSource("20261209-D04", "2026-12-09T13:05:00+09:00", "CAR", "Google", "Pixel 8", "15")

    private fun json(doc: SettingsFileDoc) = SettingsFileJson.write(doc)
    private fun read(text: String) = SettingsFileJson.read(text.toByteArray(Charsets.UTF_8))
    private fun ok(text: String) = (read(text) as SettingsFileRead.Ok).doc

    @Test
    fun exportThenImportGivesTheSameValues() {
        val s = changed()
        val doc = SettingsFileDoc("山の設定", "1 行目\n2 行目 \"引用\" \\ タブ\t", SettingsLibrary.valuesOf(s), source)
        val back = ok(json(doc))
        assertEquals(doc, back)
        // 値から作った設定は元と同じ（移動のプリセットの選択は読む側のまま）
        val again = SettingsLibrary.settingsOf(back.values, TravelMode.CAR)
        assertEquals(SettingsCodec.fullValues(s), SettingsCodec.fullValues(again))
        assertTrue(SettingsCodec.diff(s, again).isEmpty())
        // 読めない項目はない
        assertTrue(SettingsCodec.importIssues(back.values).isEmpty())
        // BOM 付きでも読める
        assertEquals(doc, ok(0xFEFF.toChar() + json(doc)))
    }

    @Test
    fun exportHasNoPositionOrRecords() {
        val doc = SettingsFileDoc("a", "", SettingsLibrary.valuesOf(changed()), source)
        @Suppress("UNCHECKED_CAST")
        val root = MiniJson.parse(json(doc)) as Map<String, Any?>
        // いちばん外: 種類・形式の番号・名前・コメント・アプリの版・書き出した日時・使っていたプリセット・端末・設定だけ
        assertEquals(
            setOf("kind", "fileFormat", "name", "comment", "appVersion", "exportedAt", "travelMode", "device", "settings"),
            root.keys,
        )
        assertEquals(setOf("manufacturer", "model", "androidVersion"), (root["device"] as Map<*, *>).keys)
        // 設定: 設定の保存の名前だけ（INPUT・スクロール位置・閉じた欄・前回の位置・最近のファイル・WP や記録のファイルは入らない）
        val keys = (root["settings"] as Map<*, *>).keys.map { it as String }
        assertTrue(keys.all { SettingsCodec.isSettingsKey(it) })
        for (bad in listOf("input", "settingsScrollY", "settingsClosedSections", "lastLat", "lastLon", "mineComment", "activeSettingsFile", "travelMode")) {
            assertFalse(bad, bad in keys)
        }
        assertFalse(keys.any { it.contains("uri", true) || it.contains("recent", true) || it.contains("path", true) })
        // 初期値から変えた所だけ（変えていない設定は settingsFormat とカスタムの元だけ）
        val plain = (MiniJson.parse(json(SettingsFileDoc("b", "", SettingsLibrary.valuesOf(NavSettings())))) as Map<*, *>)["settings"] as Map<*, *>
        assertEquals(setOf("settingsFormat", "custom1.base", "custom2.base", "custom3.base"), plain.keys)
    }

    @Test
    fun unknownItemsAndOutOfRangeValues() {
        val values = SettingsLibrary.valuesOf(changed()) + mapOf(
            "car.futureThing" to "1",
            "brandNewCommon" to "x",
            "custom9.reachRadiusM" to "30.0",
            // 範囲の外: 到達の半径は決まった値だけ → 初期値
            "walk.reachRadiusM" to "12345",
            // 表: 知らない行・読めない縮尺
            "car.mapItems" to "RAILWAY:UPTO_50KM,SPACEPORT:UPTO_5KM,MOTORWAY:FAR",
        )
        val issues = SettingsCodec.importIssues(values).associateBy { it.key }
        assertNull(issues.getValue("car.futureThing").used)
        assertNull(issues.getValue("brandNewCommon").used)
        assertNull(issues.getValue("custom9.reachRadiusM").used)
        assertNull(issues.getValue("car.mapItems.SPACEPORT").used)
        assertEquals(ReachProfile.WALK.reachRadiusM.toString(), issues.getValue("walk.reachRadiusM").used)
        assertEquals("FAR", issues.getValue("car.mapItems.MOTORWAY").value)
        assertEquals((ReachProfile.CAR.mapItems[MapItem.MOTORWAY] ?: MapRange.OFF).name, issues.getValue("car.mapItems.MOTORWAY").used)
        // 読める値は読めない項目に入らない
        assertFalse("car.mapItems.RAILWAY" in issues)
        assertFalse("car.reachRadiusM" in issues)
        assertEquals(issues.keys.toString(), 6, issues.size)
        // 読むと: 知らない項目は読み飛ばし、範囲の外は初期値。読めた値はそのまま
        val s = SettingsLibrary.settingsOf(values, TravelMode.CAR)
        assertEquals(ReachProfile.WALK.reachRadiusM, s.walkProfile.reachRadiusM, 0.0)
        assertEquals(200.0, s.carProfile.reachRadiusM, 0.0)
        assertEquals(MapRange.UPTO_50KM, s.carProfile.mapItems[MapItem.RAILWAY])
        // 数は数として比べる（"200" と "200.0" は同じ）・縮尺の段は並びによらない
        assertTrue(SettingsCodec.importIssues(mapOf("car.reachRadiusM" to "200", "car.rangeStepsKm" to "5,0.5")).isEmpty())
        // 数・true / false の JSON の値も文字として読む
        val doc = ok("""{"kind":"NavHUD-settings","fileFormat":1,"name":"n","comment":"","settings":{"car.reachRadiusM":200,"car.predictRings":true}}""")
        assertEquals(mapOf("car.reachRadiusM" to "200", "car.predictRings" to "true"), doc.values)
        assertTrue(SettingsCodec.importIssues(doc.values).isEmpty())
    }

    @Test
    fun brokenOrTooLargeFilesAreRejected() {
        fun err(text: String) = (read(text) as SettingsFileRead.Error).reason
        assertEquals(SettingsFileError.NOT_JSON, err("{ \"kind\": "))
        assertEquals(SettingsFileError.NOT_JSON, err("not json"))
        assertEquals(SettingsFileError.NOT_JSON, err("[1, 2]"))
        assertEquals(SettingsFileError.NOT_JSON, (SettingsFileJson.read(byteArrayOf(0xC3.toByte(), 0x28)) as SettingsFileRead.Error).reason)
        assertEquals(SettingsFileError.UNKNOWN_FORMAT, err("""{"kind":"Other","fileFormat":1,"settings":{}}"""))
        assertEquals(SettingsFileError.UNKNOWN_FORMAT, err("""{"kind":"NavHUD-settings","fileFormat":2,"settings":{}}"""))
        assertEquals(SettingsFileError.UNKNOWN_FORMAT, err("""{"kind":"NavHUD-settings","fileFormat":1}"""))
        // 大きすぎる: 上限を 1 バイト超える
        val big = ByteArray(SettingsFileJson.MAX_BYTES + 1) { ' '.code.toByte() }
        assertEquals(SettingsFileError.TOO_LARGE, (SettingsFileJson.read(big) as SettingsFileRead.Error).reason)
        // 上限ちょうどなら読む（空白で埋めた JSON）
        val head = """{"kind":"NavHUD-settings","fileFormat":1,"name":"n","comment":"","settings":{}}"""
        val exact = (head + " ".repeat(SettingsFileJson.MAX_BYTES - head.length)).toByteArray()
        assertTrue(SettingsFileJson.read(exact) is SettingsFileRead.Ok)
    }

    @Test
    fun mineIsNeverRewritten() {
        val mine0 = changed()
        val b = FakeBackend(mine0)
        val lib = SettingsLibrary(b)
        val mineValues = SettingsCodec.fullValues(b.loadMine())
        fun assertMine(what: String) {
            assertEquals(what, mineValues, SettingsCodec.fullValues(b.loadMine()))
            assertEquals(what, 0, b.saveMineCalls)
        }
        // 読み込み（足すだけ）
        val added = lib.add(SettingsFileDoc("他", "c", SettingsLibrary.valuesOf(NavSettings())), "自分の設定") as SettingsLibrary.AddResult.Added
        assertMine("足す")
        // 切り替え（すぐその設定。移動のプリセットはそのまま）
        val walk = lib.switchTo(added.id, TravelMode.WALK)
        assertEquals(TravelMode.WALK, walk.travelMode)
        assertEquals(added.id, lib.activeId)
        assertFalse(lib.isMineActive)
        assertMine("切り替え")
        // ほかの設定ファイルを使っている間に設定画面で変えた所は、その設定ファイルに書く
        lib.save(walk.editReach { it.copy(reachRadiusM = 500.0) })
        assertEquals("500.0", lib.file(added.id)!!.doc.values["walk.reachRadiusM"])
        assertMine("使用中の設定ファイルを変える")
        // 移動のプリセットの選択だけは自分の設定の所に書く（設定ファイルで切り替えない）
        assertEquals(TravelMode.WALK, b.mine.travelMode)
        b.mine = b.mine.selectTravelMode(TravelMode.CAR)
        // 複製（自分の設定も・ほかも）・名前・コメント・削除
        lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定")
        lib.duplicate(added.id, { "${it}のコピー" }, "自分の設定")
        lib.rename(added.id, "別名")
        lib.setComment(added.id, "新しいコメント")
        lib.rename(SettingsLibrary.MINE, "変えられない")
        assertMine("複製・名前・コメント")
        // 自分の設定のコメントは変えられる（値は変わらない）
        lib.setComment(SettingsLibrary.MINE, "自分のコメント")
        assertEquals("自分のコメント", b.mineComment)
        assertMine("自分の設定のコメント")
        // 使用中の設定ファイルを消すと自分の設定に戻る
        val back = lib.delete(added.id, TravelMode.CAR)
        assertNotNull(back)
        assertTrue(lib.isMineActive)
        assertEquals(mineValues, SettingsCodec.fullValues(back!!))
        // 自分の設定は消せない
        assertNull(lib.delete(SettingsLibrary.MINE, TravelMode.CAR))
        assertEquals(SettingsLibrary.MINE, lib.rows("自分の設定").first().id)
        assertMine("削除")
        // 自分の設定を使っているときだけ、設定画面の変更は自分の設定に書く
        lib.save(back.copy(keepScreenOn = true))
        assertEquals(1, b.saveMineCalls)
    }

    @Test
    fun atMostTenOtherFiles() {
        val b = FakeBackend()
        val lib = SettingsLibrary(b)
        repeat(SettingsFileNames.MAX_FILES) { i ->
            assertTrue(lib.add(SettingsFileDoc("f$i", "", emptyMap()), "自分の設定") is SettingsLibrary.AddResult.Added)
        }
        assertTrue(lib.isFull)
        assertEquals(SettingsLibrary.AddResult.Full, lib.add(SettingsFileDoc("x", "", emptyMap()), "自分の設定"))
        assertEquals(SettingsLibrary.AddResult.Full, lib.duplicate(SettingsLibrary.MINE, { "$it copy" }, "自分の設定"))
        assertEquals(SettingsFileNames.MAX_FILES, b.stored.size)
        // 1 つ消すと、また足せる
        lib.delete(b.stored.keys.first(), TravelMode.CAR)
        assertTrue(lib.add(SettingsFileDoc("x", "", emptyMap()), "自分の設定") is SettingsLibrary.AddResult.Added)
    }

    @Test
    fun sameNamesGetANumber() {
        assertEquals("山", SettingsFileNames.unique("山", listOf("海")))
        assertEquals("山 (2)", SettingsFileNames.unique("山", listOf("山")))
        assertEquals("山 (3)", SettingsFileNames.unique("山", listOf("山", "山 (2)")))
        assertEquals("山 (2)", SettingsFileNames.unique("山", listOf("山", "山 (3)")))
        val lib = SettingsLibrary(FakeBackend())
        val names = (1..3).map { (lib.add(SettingsFileDoc("山", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name }
        assertEquals(listOf("山", "山 (2)", "山 (3)"), names)
        // 自分の設定と同じ名前も番号を付ける。複製は「○○のコピー」
        assertEquals("自分の設定 (2)", (lib.add(SettingsFileDoc("自分の設定", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name)
        assertEquals("自分の設定のコピー", (lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定") as SettingsLibrary.AddResult.Added).name)
        assertEquals("自分の設定のコピー (2)", (lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定") as SettingsLibrary.AddResult.Added).name)
        // 名前がない読み込み: 自分の設定の名前で（番号付き）
        assertEquals("自分の設定 (3)", (lib.add(SettingsFileDoc("  ", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name)
    }

    @Test
    fun commentPreview() {
        assertEquals("", SettingsFileNames.preview(""))
        assertEquals("短いコメント", SettingsFileNames.preview("短いコメント"))
        // 30 字ちょうどは省かない、31 字は 30 字と「…」
        val s30 = "あ".repeat(30)
        assertEquals(s30, SettingsFileNames.preview(s30))
        assertEquals(s30 + "…", SettingsFileNames.preview(s30 + "い"))
        // 2 行目から先に文字があれば「…」。空の行だけなら付けない
        assertEquals("1 行目…", SettingsFileNames.preview("1 行目\n2 行目"))
        assertEquals("1 行目", SettingsFileNames.preview("1 行目\n\n  "))
        // 絵文字（サロゲートの組）を分けない
        val emoji = "🚗".repeat(31)
        assertEquals("🚗".repeat(30) + "…", SettingsFileNames.preview(emoji))
        // コメントは 500 字まで・名前は 40 字まで（改行なし）
        assertEquals(SettingsFileNames.COMMENT_MAX, SettingsFileNames.cleanComment("x".repeat(600)).length)
        assertEquals("a b", SettingsFileNames.cleanName(" a\nb "))
        assertEquals(SettingsFileNames.NAME_MAX, SettingsFileNames.cleanName("y".repeat(60)).length)
    }

    @Test
    fun exportFileName() {
        val at = LocalDateTime.of(2026, 12, 9, 13, 5)
        assertEquals("NavHUD_settings_山の設定_20261209-1305.json", SettingsFileNames.exportFileName("山の設定", at))
        assertEquals("NavHUD_settings_a_b_c_20261209-1305.json", SettingsFileNames.exportFileName("a/b:c", at))
        assertEquals("NavHUD_settings_settings_20261209-1305.json", SettingsFileNames.exportFileName("///", at))
    }

    @Test
    fun diffIsGroupedByPresetAndCommon() {
        val mine = NavSettings()
        val other = changed()
        val rows = SettingsCodec.diff(mine, other)
        val byKey = rows.associateBy { (it.group?.name ?: "") + "/" + it.field }
        assertEquals(ReachProfile.CAR.reachRadiusM.toString(), byKey.getValue("CAR/reachRadiusM").mine)
        assertEquals("200.0", byKey.getValue("CAR/reachRadiusM").other)
        assertEquals("UPTO_50KM", byKey.getValue("CAR/mapItems.RAILWAY").other)
        assertEquals("true", byKey.getValue("WALK/predictLine").other)
        assertEquals("50.0", byKey.getValue("CUSTOM1/reachRadiusM").other)
        assertEquals("NORTH_UP", byKey.getValue("/displayMode").other)
        assertEquals("false", byKey.getValue("/keepScreenOn").other)
        // 移動のプリセットの選択は比べない
        assertTrue(SettingsCodec.diff(mine, mine.selectTravelMode(TravelMode.WALK)).isEmpty())
        // 並び: 自動車 → 歩行 → カスタム → 共通（画面で分けて出す）
        assertTrue(rows.none { it.group == null && it.field.contains('.') })
    }

    @Test
    fun exportDocIsTheFileInUse() {
        val b = FakeBackend(changed())
        b.mineComment = "自分のメモ"
        val lib = SettingsLibrary(b)
        val mineDoc = lib.exportDoc(b.loadMine(), "自分の設定", source)
        assertEquals("自分の設定", mineDoc.name)
        assertEquals("自分のメモ", mineDoc.comment)
        assertEquals(SettingsLibrary.valuesOf(changed()), mineDoc.values)
        val id = (lib.add(SettingsFileDoc("他", "他のメモ", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).id
        val s = lib.switchTo(id, TravelMode.CAR)
        val doc = lib.exportDoc(s, "自分の設定", source)
        assertEquals("他", doc.name)
        assertEquals("他のメモ", doc.comment)
        assertEquals(source, doc.source)
    }
}
