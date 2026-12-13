package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.io.MiniJson
import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileError
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import io.github.eightbrows.navhud.core.io.StoredSettingsFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 設定ファイル（20261209-D04。SPEC §5.7）: 書き出しと読み込みの形、読めない項目、自分の設定を変えない決まり、数の上限、設定ファイル名とコメント。
 * 20261209-D05: 識別名（4 文字・空は不可）・形式 2（前の形式は読み込まない）・複製で識別名を写す
 */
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
        override var mineShortName: String? = null
        override var mineCounts: Map<String, Int> = emptyMap()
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
        val doc = SettingsFileDoc("山の設定", "識別", "1 行目\n2 行目 \"引用\" \\ タブ\t", SettingsLibrary.valuesOf(s), source)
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
        val doc = SettingsFileDoc("a", "識別", "", SettingsLibrary.valuesOf(changed()), source)
        @Suppress("UNCHECKED_CAST")
        val root = MiniJson.parse(json(doc)) as Map<String, Any?>
        // いちばん外: 種類・形式の番号・名前・コメント・アプリの版・書き出した日時・使っていたプリセット・端末・設定だけ
        assertEquals(
            setOf("kind", "fileFormat", "name", "shortName", "comment", "appVersion", "exportedAt", "travelMode", "device", "settings"),
            root.keys,
        )
        assertEquals(setOf("manufacturer", "model", "androidVersion"), (root["device"] as Map<*, *>).keys)
        // 設定: 設定の保存の名前だけ（INPUT・スクロール位置・閉じた欄・前回の位置・最近のファイル・WP や記録のファイルは入らない）
        val keys = (root["settings"] as Map<*, *>).keys.map { it as String }
        assertTrue(keys.all { SettingsCodec.isSettingsKey(it) })
        for (bad in listOf("input", "settingsScrollY", "settingsClosedSections", "lastLat", "lastLon", "mineComment", "mineShortName", "activeSettingsFile", "travelMode")) {
            assertFalse(bad, bad in keys)
        }
        assertFalse(keys.any { it.contains("uri", true) || it.contains("recent", true) || it.contains("path", true) })
        // 初期値から変えた所だけ（変えていない設定は settingsFormat とカスタムの元だけ）
        val plain = (MiniJson.parse(json(SettingsFileDoc("b", "識別", "", SettingsLibrary.valuesOf(NavSettings())))) as Map<*, *>)["settings"] as Map<*, *>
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
        val doc = ok("""{"kind":"NavHUD-settings","fileFormat":2,"name":"n","shortName":"N","comment":"","settings":{"car.reachRadiusM":200,"car.predictRings":true}}""")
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
        assertEquals(SettingsFileError.UNKNOWN_FORMAT, err("""{"kind":"Other","fileFormat":2,"settings":{}}"""))
        assertEquals(SettingsFileError.OTHER_FORMAT, err("""{"kind":"NavHUD-settings","fileFormat":3,"shortName":"a","settings":{}}"""))
        assertEquals(SettingsFileError.UNKNOWN_FORMAT, err("""{"kind":"NavHUD-settings","fileFormat":2,"shortName":"a"}"""))
        // 大きすぎる: 上限を 1 バイト超える
        val big = ByteArray(SettingsFileJson.MAX_BYTES + 1) { ' '.code.toByte() }
        assertEquals(SettingsFileError.TOO_LARGE, (SettingsFileJson.read(big) as SettingsFileRead.Error).reason)
        // 上限ちょうどなら読む（空白で埋めた JSON）
        val head = """{"kind":"NavHUD-settings","fileFormat":2,"name":"n","shortName":"N","comment":"","settings":{}}"""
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
        val added = lib.add(SettingsFileDoc("他", "識別", "c", SettingsLibrary.valuesOf(NavSettings())), "自分の設定") as SettingsLibrary.AddResult.Added
        assertMine("足す")
        // 切り替え（すぐその設定。移動のプリセットはそのまま）
        val walk = lib.switchTo(added.id, TravelMode.WALK)
        assertEquals(TravelMode.WALK, walk.travelMode)
        assertEquals(added.id, lib.activeId)
        assertNotNull(lib.activeId)
        assertMine("切り替え")
        // ほかの設定ファイルを使っている間に設定画面で変えた所は、その設定ファイルに書く
        lib.save(walk.editReach { it.copy(reachRadiusM = 500.0) })
        assertEquals("500.0", lib.file(added.id)!!.doc.values["walk.reachRadiusM"])
        assertMine("使用中の設定ファイルを変える")
        // 移動のプリセットの選択だけは自分の設定の所に書く（設定ファイルで切り替えない）
        assertEquals(TravelMode.WALK, b.mine.travelMode)
        b.mine = b.mine.selectTravelMode(TravelMode.CAR)
        // 複製（自分の設定も・ほかも）・名前・コメント・削除
        lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定", "自分")
        lib.duplicate(added.id, { "${it}のコピー" }, "自分の設定", "自分")
        lib.rename(added.id, "別名")
        lib.setComment(added.id, "新しいコメント")
        lib.rename(SettingsLibrary.MINE, "変えられない")
        assertMine("複製・名前・コメント")
        // 自分の設定のコメントと識別名は変えられる（値は変わらない。20261209-D05）
        lib.setComment(SettingsLibrary.MINE, "自分のコメント")
        assertEquals("自分のコメント", b.mineComment)
        assertTrue(lib.setShortName(SettingsLibrary.MINE, "ME"))
        assertEquals("ME", b.mineShortName)
        assertFalse(lib.setShortName(SettingsLibrary.MINE, " "))
        assertEquals("ME", b.mineShortName)
        assertTrue(lib.setShortName(added.id, "峠"))
        assertMine("自分の設定のコメント・識別名")
        // 使用中の設定ファイルを消すと自分の設定に戻る
        val back = lib.delete(added.id, TravelMode.CAR)
        assertNotNull(back)
        assertNull(lib.activeId)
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
            assertTrue(lib.add(SettingsFileDoc("f$i", "識別", "", emptyMap()), "自分の設定") is SettingsLibrary.AddResult.Added)
        }
        assertTrue(lib.isFull)
        assertEquals(SettingsLibrary.AddResult.Full, lib.add(SettingsFileDoc("x", "識別", "", emptyMap()), "自分の設定"))
        assertEquals(SettingsLibrary.AddResult.Full, lib.duplicate(SettingsLibrary.MINE, { "$it copy" }, "自分の設定", "自分"))
        assertEquals(SettingsFileNames.MAX_FILES, b.stored.size)
        // 1 つ消すと、また足せる
        lib.delete(b.stored.keys.first(), TravelMode.CAR)
        assertTrue(lib.add(SettingsFileDoc("x", "識別", "", emptyMap()), "自分の設定") is SettingsLibrary.AddResult.Added)
    }

    @Test
    fun sameNamesGetANumber() {
        assertEquals("山", SettingsFileNames.unique("山", listOf("海")))
        assertEquals("山 (2)", SettingsFileNames.unique("山", listOf("山")))
        assertEquals("山 (3)", SettingsFileNames.unique("山", listOf("山", "山 (2)")))
        assertEquals("山 (2)", SettingsFileNames.unique("山", listOf("山", "山 (3)")))
        val lib = SettingsLibrary(FakeBackend())
        val names = (1..3).map { (lib.add(SettingsFileDoc("山", "識別", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name }
        assertEquals(listOf("山", "山 (2)", "山 (3)"), names)
        // 自分の設定と同じ名前も番号を付ける。複製は「○○のコピー」
        assertEquals("自分の設定 (2)", (lib.add(SettingsFileDoc("自分の設定", "識別", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name)
        assertEquals("自分の設定のコピー", (lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定", "自分") as SettingsLibrary.AddResult.Added).name)
        assertEquals("自分の設定のコピー (2)", (lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定", "自分") as SettingsLibrary.AddResult.Added).name)
        // 名前がない読み込み: 自分の設定の名前で（番号付き）
        assertEquals("自分の設定 (3)", (lib.add(SettingsFileDoc("  ", "識別", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).name)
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

    /**
     * 20261209-D06: 書き出すのは一覧の行の設定ファイル（今使っているものに限らない）。自端末の設定を使っている間にほかの設定ファイルを、
     * ほかの設定ファイルを使っている間に自端末の設定を書き出せる。どれも何も書き換えない
     */
    @Test
    fun exportDocIsTheFileOfTheRow() {
        val b = FakeBackend(changed())
        b.mineComment = "自端末のメモ"
        val lib = SettingsLibrary(b)
        val mineDoc = lib.exportDoc(SettingsLibrary.MINE, "自端末の設定", "自端末", source)!!
        assertEquals("自端末の設定", mineDoc.name)
        // 識別名は覚えていなければ「自端末」（画面の言語の初期値）
        assertEquals("自端末", mineDoc.shortName)
        assertEquals("自端末のメモ", mineDoc.comment)
        assertEquals(SettingsLibrary.valuesOf(changed()), mineDoc.values)
        val otherValues = SettingsLibrary.valuesOf(NavSettings().editReach { it.copy(reachRadiusM = 200.0) }.storeActive())
        val id = (lib.add(SettingsFileDoc("他", "識別", "他のメモ", otherValues), "自端末の設定") as SettingsLibrary.AddResult.Added).id
        // 自端末の設定を使ったまま、ほかの設定ファイルを書き出す
        assertNull(lib.activeId)
        val doc = lib.exportDoc(id, "自端末の設定", "自端末", source)!!
        assertEquals("他", doc.name)
        assertEquals("識別", doc.shortName)
        assertEquals("他のメモ", doc.comment)
        assertEquals(otherValues, doc.values)
        assertEquals(source, doc.source)
        assertEquals("他", lib.nameOf(id, "自端末の設定"))
        // ほかの設定ファイルを使っている間に、自端末の設定を書き出す（値は自端末の設定の保存の値）
        lib.switchTo(id, TravelMode.CAR)
        assertEquals(SettingsLibrary.valuesOf(changed()), lib.exportDoc(SettingsLibrary.MINE, "自端末の設定", "自端末", source)!!.values)
        assertEquals("自端末の設定", lib.nameOf(SettingsLibrary.MINE, "自端末の設定"))
        // ない設定ファイル
        assertNull(lib.exportDoc("nope", "自端末の設定", "自端末", source))
        assertNull(lib.nameOf("nope", "自端末の設定"))
        assertEquals(0, b.saveMineCalls)
    }

    /**
     * 20261209-D06: 自端末の設定の識別名の置き換え。保存してある識別名が前の初期値「自分」（英語の「Mine」）のままなら、覚えを消して
     * 今の初期値（画面の言語の「自端末」）にする。利用者が自分で変えていたら、そのまま。覚えていなければ何もしない
     */
    @Test
    fun mineShortNameMigratesFromJibunToJitanmatsu() {
        for (old in listOf("自分", "Mine")) {
            val b = FakeBackend()
            b.mineShortName = old
            val lib = SettingsLibrary(b)
            assertTrue(lib.migrateMineShortName())
            assertNull(b.mineShortName)
            assertEquals("自端末", lib.mineShortName("自端末"))
            assertEquals("", lib.rows("自端末の設定").first().shortName)
            // 2 回目は何もしない
            assertFalse(lib.migrateMineShortName())
        }
        for (mine in listOf("ME", "自分用", "私", "自端末")) {
            val b = FakeBackend()
            b.mineShortName = mine
            assertFalse(SettingsLibrary(b).migrateMineShortName())
            assertEquals(mine, b.mineShortName)
        }
        val b = FakeBackend()
        assertFalse(SettingsLibrary(b).migrateMineShortName())
        assertNull(b.mineShortName)
        assertEquals(0, b.saveMineCalls)
    }

    /** 識別名（20261209-D05）: 4 文字まで（全角・半角とも 1 文字。サロゲートの組も 1 文字）・空は不可・改行と前後の空白は取る */
    @Test
    fun shortNameRules() {
        val ok = SettingsFileNames.ShortNameCheck.OK
        assertEquals(ok, SettingsFileNames.checkShortName("自分"))
        assertEquals(ok, SettingsFileNames.checkShortName("ABCD"))
        assertEquals(ok, SettingsFileNames.checkShortName("全角四字"))
        assertEquals(ok, SettingsFileNames.checkShortName("峠2ab".take(4)))
        assertEquals(ok, SettingsFileNames.checkShortName("🚗🚗🚗🚗"))
        assertEquals(ok, SettingsFileNames.checkShortName(" 山 "))
        assertEquals(SettingsFileNames.ShortNameCheck.TOO_LONG, SettingsFileNames.checkShortName("ABCDE"))
        assertEquals(SettingsFileNames.ShortNameCheck.TOO_LONG, SettingsFileNames.checkShortName("全角五文字"))
        assertEquals(SettingsFileNames.ShortNameCheck.TOO_LONG, SettingsFileNames.checkShortName("🚗🚗🚗🚗🚗"))
        assertEquals(SettingsFileNames.ShortNameCheck.EMPTY, SettingsFileNames.checkShortName(""))
        assertEquals(SettingsFileNames.ShortNameCheck.EMPTY, SettingsFileNames.checkShortName("  \n "))
        assertEquals(SettingsFileNames.ShortNameCheck.EMPTY, SettingsFileNames.checkShortName("\u3000"))
        assertEquals("山", SettingsFileNames.cleanShortName(" 山\n"))
        // 入力の欄は 4 文字で切る（5 文字目は入らない）・改行は入らない
        assertEquals("全角四字", SettingsFileNames.typedShortName("全角四字五"))
        assertEquals("AB", SettingsFileNames.typedShortName("A\nB"))
        assertEquals("🚗🚗🚗🚗", SettingsFileNames.typedShortName("🚗🚗🚗🚗🚗"))
        // 前の形式の設定ファイル名から作る識別名: 空白を除いた初めの 4 文字
        assertEquals("山道（峠", SettingsFileNames.shortNameFromName("山道（峠）"))
        assertEquals("街なか", SettingsFileNames.shortNameFromName("街 なか"))
        assertEquals("FILE", SettingsFileNames.shortNameFromName(" "))
        // ライブラリ: 空・長すぎる識別名は保存しない
        val b = FakeBackend()
        val lib = SettingsLibrary(b)
        val id = (lib.add(SettingsFileDoc("山道", "山", "", emptyMap()), "自分の設定") as SettingsLibrary.AddResult.Added).id
        assertFalse(lib.setShortName(id, ""))
        assertFalse(lib.setShortName(id, "12345"))
        assertEquals("山", lib.file(id)!!.doc.shortName)
        assertTrue(lib.setShortName(id, "全角四字"))
        assertEquals("全角四字", lib.file(id)!!.doc.shortName)
        // 一覧の行に識別名（自分の設定は覚えていなければ空 = 画面の言語の「自分」）
        assertEquals(listOf("", "全角四字"), lib.rows("自分の設定").map { it.shortName })
        assertEquals("自分", lib.mineShortName("自分"))
    }

    /** 書き出しにはいつも識別名が入る（20261209-D05）。位置や記録は入らない（exportHasNoPositionOrRecords） */
    @Test
    fun exportAlwaysHasTheShortName() {
        val b = FakeBackend(changed())
        val lib = SettingsLibrary(b)
        val text = json(lib.exportDoc(SettingsLibrary.MINE, "自分の設定", "自分", source)!!)
        @Suppress("UNCHECKED_CAST")
        val root = MiniJson.parse(text) as Map<String, Any?>
        assertEquals("自分", root["shortName"])
        assertEquals(SettingsFileJson.FILE_FORMAT, root["fileFormat"])
        assertEquals(2L, SettingsFileJson.FILE_FORMAT)
        // 書き出したものを読み込める（識別名も同じ）
        assertEquals("自分", ok(text).shortName)
        b.mineShortName = "ME"
        assertEquals("ME", ok(json(lib.exportDoc(SettingsLibrary.MINE, "自分の設定", "自分", source)!!)).shortName)
    }

    /** 読み込み（20261209-D05）: 識別名がない・空・5 文字以上、前の形式（1）は「形式が違う」として理由を出して止める */
    @Test
    fun importRejectsMissingShortNameAndOldFormat() {
        fun err(text: String) = read(text) as SettingsFileRead.Error
        val body = ""","name":"n","comment":"","settings":{"car.reachRadiusM":"200.0"}}"""
        assertEquals(SettingsFileError.SHORT_NAME_MISSING, err("""{"kind":"NavHUD-settings","fileFormat":2""" + body).reason)
        assertEquals(SettingsFileError.SHORT_NAME_MISSING, err("""{"kind":"NavHUD-settings","fileFormat":2,"shortName":12""" + body).reason)
        assertEquals(SettingsFileError.SHORT_NAME_EMPTY, err("""{"kind":"NavHUD-settings","fileFormat":2,"shortName":"  """" + body).reason)
        assertEquals(SettingsFileError.SHORT_NAME_TOO_LONG, err("""{"kind":"NavHUD-settings","fileFormat":2,"shortName":"ABCDE"""" + body).reason)
        assertTrue(read("""{"kind":"NavHUD-settings","fileFormat":2,"shortName":"全角四字"""" + body) is SettingsFileRead.Ok)
        // 前の形式（20261209-D04 で書き出したファイル。識別名なし）は読み込まない。番号を知らせる
        val old = """{"kind":"NavHUD-settings","fileFormat":1""" + body
        val e = err(old)
        assertEquals(SettingsFileError.OTHER_FORMAT, e.reason)
        assertEquals(1L, e.format)
        // アプリの領域に残っている前の形式のファイルだけは読み替える（識別名は設定ファイル名の初めの 4 文字）
        val stored = (SettingsFileJson.readStored(("""{"kind":"NavHUD-settings","fileFormat":1,"name":"山道（峠）","comment":"c","settings":{}}""").toByteArray()) as SettingsFileRead.Ok).doc
        assertEquals("山道（峠", stored.shortName)
        assertEquals("山道（峠）", stored.name)
        // 形式 2 で識別名のないファイルは、アプリの領域のものでも読まない
        assertTrue(SettingsFileJson.readStored(("""{"kind":"NavHUD-settings","fileFormat":2""" + body).toByteArray()) is SettingsFileRead.Error)
    }

    /** 複製は識別名とコメントを写す（20261209-D05）。書き出したときの情報（版・端末）は写さない */
    @Test
    fun duplicateCopiesTheShortName() {
        val b = FakeBackend(changed())
        b.mineComment = "自分のメモ"
        val lib = SettingsLibrary(b)
        val id = (lib.add(SettingsFileDoc("山道", "峠", "メモ", SettingsLibrary.valuesOf(changed()), source), "自分の設定") as SettingsLibrary.AddResult.Added).id
        val copy = lib.duplicate(id, { "${it}のコピー" }, "自分の設定", "自分") as SettingsLibrary.AddResult.Added
        val c = lib.file(copy.id)!!.doc
        assertEquals("山道のコピー", c.name)
        assertEquals("峠", c.shortName)
        assertEquals("メモ", c.comment)
        assertEquals(lib.file(id)!!.doc.values, c.values)
        assertEquals(SettingsFileSource(), c.source)
        // 自分の設定の複製: 識別名は今の自分の設定の識別名（覚えていなければ「自分」）
        val m1 = lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定", "自分") as SettingsLibrary.AddResult.Added
        assertEquals("自分", lib.file(m1.id)!!.doc.shortName)
        assertEquals("自分のメモ", lib.file(m1.id)!!.doc.comment)
        b.mineShortName = "ME"
        val m2 = lib.duplicate(SettingsLibrary.MINE, { "${it}のコピー" }, "自分の設定", "自分") as SettingsLibrary.AddResult.Added
        assertEquals("ME", lib.file(m2.id)!!.doc.shortName)
        assertEquals(0, b.saveMineCalls)
    }
}
