package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.tagsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 設定の絞り込み: タグ・状態・囲みの中・合わないとき・選び直すまで変わらない・最後の選びの覚え */
class SettingsFilterTest {

    private val none = emptySet<SettingKey>()
    private fun snap(v: SettingsView, changed: Set<SettingKey> = none, new: Set<SettingKey> = none, dev: Boolean = false) =
        SettingsFilter.snapshot(v, changed, new, dev)
    private fun tag(t: SettingsTag) = SettingsView.Tag(t)
    private fun state(s: SettingsState) = SettingsView.State(s)
    private fun sec(id: SettingsSectionId) = SettingsOutline.SECTIONS.first { it.id == id }

    @Test
    fun buttonsAndTagRules() {
        assertEquals(listOf(SettingsTag.LOOK, SettingsTag.WP, SettingsTag.ALT, SettingsTag.PREDICT), SettingsFilter.TAG_BUTTONS.map { it.tag })
        // 絞り込みに「試験・廃止予定」はない
        assertEquals(listOf(SettingsState.CHANGED, SettingsState.NEW), SettingsFilter.STATE_BUTTONS.map { it.state })
        val all = SettingsOutline.SECTIONS.flatMap { it.allItems }.toSet()
        for ((t, items) in SettingsFilter.TAG_ITEMS) {
            assertTrue("$t", items.isNotEmpty())
            // タグは設定画面にある項目にだけ付く（囲みそのものには付けない）
            assertTrue("$t ${items - all}", all.containsAll(items))
            assertTrue("$t", items.none { it in SettingsOutline.BOXES })
        }
        val look = SettingsFilter.TAG_ITEMS.getValue(SettingsTag.LOOK)
        // 見え方: 見え方の欄の全部と、ほかの欄の見た目の項目（予測の距離環の文字の大きさ・塗りの濃さ）
        assertTrue(look.containsAll(sec(SettingsSectionId.LOOK).allItems))
        assertTrue(SettingKey.PREDICT_TEXT_SIZE in look && SettingKey.ALT_FILL in look)
        // WP: WP の欄・到達の判定の欄の全部・WP の環・WP の標高の印
        val wp = SettingsFilter.TAG_ITEMS.getValue(SettingsTag.WP)
        assertTrue(wp.containsAll(sec(SettingsSectionId.WP).allItems) && wp.containsAll(sec(SettingsSectionId.REACH).allItems))
        assertTrue(SettingKey.ALT_TAPE_WP in wp)
        // 高度: 高度の表示の欄の全部（囲みの中も）
        val alt = SettingsFilter.TAG_ITEMS.getValue(SettingsTag.ALT)
        assertTrue(alt.containsAll(sec(SettingsSectionId.ALT).allItems.filter { it !in SettingsOutline.BOXES }))
        // 予測: 予測の欄の全部と進み具合の係数
        val pre = SettingsFilter.TAG_ITEMS.getValue(SettingsTag.PREDICT)
        assertTrue(pre.containsAll(sec(SettingsSectionId.PREDICT).allItems.filter { it !in SettingsOutline.BOXES }))
        assertTrue(SettingKey.ETA_FACTOR in pre)
        // 1 つの項目にいくつでも付く
        assertEquals(setOf(SettingsTag.LOOK, SettingsTag.ALT), SettingsFilter.tagsOf(SettingKey.ALT_FILL))
        assertEquals(setOf(SettingsTag.WP, SettingsTag.ALT), SettingsFilter.tagsOf(SettingKey.ALT_TAPE_WP))
        assertEquals(emptySet<SettingsTag>(), SettingsFilter.tagsOf(SettingKey.KEEP_SCREEN_ON))
    }

    @Test
    fun tagShowsMatchingItemsUnderTheirSections() {
        val shown = snap(tag(SettingsTag.LOOK))
        val secs = SettingsFilter.sections(shown)
        // 欄の並びは目次と同じ。見え方のほか、予測（文字の大きさ）・高度の表示（塗りの濃さ・目盛りと印の文字の大きさ）・
        // 軌跡（読み込んだ軌跡の色・明るさ・太さと、通った跡の色・太さ。5 つ）
        assertEquals(listOf(SettingsSectionId.PREDICT, SettingsSectionId.ALT, SettingsSectionId.TRACK, SettingsSectionId.LOOK), secs.map { it.id })
        assertEquals(
            listOf(SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_COLOR, SettingKey.TRAIL_WIDTH),
            secs.first { it.id == SettingsSectionId.TRACK }.common,
        )
        // 見え方の欄の分け（色・不透明度・明るさ・大きさと太さ）は今と同じ
        val look = secs.first { it.id == SettingsSectionId.LOOK }
        assertEquals(sec(SettingsSectionId.LOOK).commonGroups, look.commonGroups)
        // 高度の表示は共通の値の塗りの濃さ・文字の大きさ 2 つだけ（囲みは出さない）
        val alt = secs.first { it.id == SettingsSectionId.ALT }
        assertEquals(listOf(SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE), alt.common)
        assertEquals(none.toList(), alt.preset)
        // #WP: 数値の表示（標高プロファイル・ETA）・縮尺（細かい調整の WP のあと）・WP・到達の判定・高度の表示（WP の標高の印）・音（WP の音）
        val w = SettingsFilter.sections(snap(tag(SettingsTag.WP)))
        assertEquals(
            listOf(SettingsSectionId.NUMBERS, SettingsSectionId.RANGE, SettingsSectionId.WP, SettingsSectionId.REACH, SettingsSectionId.ALT, SettingsSectionId.SOUND),
            w.map { it.id },
        )
        val range = w.first { it.id == SettingsSectionId.RANGE }
        assertEquals(none.toList(), range.preset)
        assertEquals(listOf(SettingKey.HOLD_AFTER_WP), range.presetFine)
    }

    @Test
    fun boxesShowOnlyMatchingInnerItems() {
        // #見え方: 予測の距離環の囲みは出すが、中は文字の大きさだけ（全体の ON / OFF は出さない）
        val shown = snap(tag(SettingsTag.LOOK))
        assertTrue(SettingKey.PREDICT_RINGS_GROUP in shown)
        assertTrue(SettingKey.PREDICT_TEXT_SIZE in shown)
        assertFalse(SettingKey.PREDICT_RINGS in shown)
        assertEquals(listOf(SettingKey.PREDICT_TEXT_SIZE), SettingsOutline.PREDICT_RINGS_ITEMS.filter { it in shown })
        // #WP: 高度の表示の囲みの中は WP の標高だけ
        val w = snap(tag(SettingsTag.WP))
        assertEquals(listOf(SettingKey.ALT_TAPE_WP), SettingsOutline.ALT_TAPE_ITEMS.filter { it in w })
        assertTrue(SettingKey.ALT_TAPE_GROUP in w)
        // 合う項目のない囲みは出さない
        assertFalse(SettingKey.GPS_BOX in w)
        // 囲みの ON / OFF で薄くする決まりは今と同じ（全体が OFF なら中は薄い）
        assertTrue(SettingsOutline.predictRingsDimmed(SettingKey.PREDICT_TEXT_SIZE, ringsOn = false, onRange = false))
    }

    @Test
    fun stateFilters() {
        // 変えた項目: 共通の値（UI の色）と今のプリセットの値（到着半径・地図の表の行）
        val s = NavSettings().copy(uiTheme = ColorTheme.AMBER)
            .editPreset { it.copy(reachRadiusM = 100.0) }
            .withMapRange(MapItem.RAILWAY, MapRange.UPTO_5KM)
        val changed = SettingsFilter.changedItems(s, LanguageMode.SYSTEM, devMode = false)
        assertEquals(setOf(SettingKey.UI_COLOR, SettingKey.ARRIVAL_RADIUS, SettingKey.MAP_TABLE), changed)
        val secs = SettingsFilter.sections(snap(state(SettingsState.CHANGED), changed))
        assertEquals(listOf(SettingsSectionId.MAP, SettingsSectionId.REACH, SettingsSectionId.LOOK), secs.map { it.id })
        // ほかのプリセットで変えた値は入らない（今のプリセットだけ）
        assertEquals(setOf(SettingKey.UI_COLOR), SettingsFilter.changedItems(s.selectTravelMode(TravelMode.WALK), LanguageMode.SYSTEM, false))
        // 表示言語・開発者モードも、印と同じく変えた項目
        assertEquals(setOf(SettingKey.APP_LANGUAGE, SettingKey.DEV_MODE), SettingsFilter.changedItems(NavSettings(), LanguageMode.ENGLISH, true))
        // 名前に（廃止予定）が付いている項目はない（strings.xml）
        val deprecated = Regex("""<string name="([^"]+)">[^<]*廃止予定""").findAll(File("src/main/res/values-ja/strings.xml").readText()).map { it.groupValues[1] }.toList()
        assertEquals(emptyList<String>(), deprecated)
        // 新しい項目: NEW の項目だけ（開発者モードが OFF なら、開発者モードだけの項目は出さない）
        val new = SettingsFilter.newItems("20261212-R05")
        val alt3 = setOf(SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE)
        // 20261216-D03・D04 の 4 つ（通った跡の色・読み込んだ軌跡の太さ・通った跡の太さ・裏に回ったあとも位置を取る時間）
        // 20261217-D01・20261218-D01 の 4 つ（速いときに自動縮尺の広域の上限を広域側にする）
        val d1216 = setOf(SettingKey.TRAIL_COLOR, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_WIDTH, SettingKey.BACKGROUND_GPS) +
            setOf(SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_SEC, SettingKey.AUTO_WIDEN_BACK_SEC) +
            // 巡航時の広域拡張の ON / OFF（とその囲み）・コマ送りの 2 つ・止めた後も点けておく時間・画面の明るさ 1・2
            setOf(SettingKey.AUTO_WIDEN_GROUP, SettingKey.AUTO_WIDEN, SettingKey.SEEK_STEP_PRESS, SettingKey.SEEK_STEP_SEC, SettingKey.KEEP_SCREEN_AFTER) +
            setOf(SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2) +
            // 音の欄
            SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.SOUND }.allItems
        assertEquals(alt3 + d1216 + SettingKey.DEV_MODE, snap(state(SettingsState.NEW), new = new))
        assertEquals(alt3 + d1216 + setOf(SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS, SettingKey.DEV_VERSIONS), snap(state(SettingsState.NEW), new = new, dev = true))
    }

    @Test
    fun noMatchGivesNothing() {
        // 初期値のまま → 変えた項目はない。初めて入れた → 新しい項目はない
        val changed = SettingsFilter.changedItems(NavSettings(), LanguageMode.SYSTEM, false)
        assertEquals(none, changed)
        assertEquals(emptyList<SettingsSectionDef>(), SettingsFilter.sections(snap(state(SettingsState.CHANGED), changed)))
        assertEquals(emptyList<SettingsSectionDef>(), SettingsFilter.sections(snap(state(SettingsState.NEW), new = SettingsFilter.newItems(null))))
    }

    @Test
    fun changedCoversEveryValue() {
        // プリセットの値は全部どれかの項目に付く
        val covered = SettingsFilter.PRESET_FIELDS.values.flatten().toSet()
        assertEquals(PresetFields.ALL.map { it.first }.toSet(), covered)
        // 値のある項目は全部「変えた項目」で見る（囲み・設定ファイル・権限・情報・開発用のボタンと表示のほか）
        val all = SettingsOutline.SECTIONS.flatMap { it.allItems }.toSet()
        val notValues = SettingsOutline.BOXES + SettingsOutline.DEV_ONLY + setOf(SettingKey.SETTINGS_FILE, SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES)
        assertEquals(all - notValues, SettingsFilter.VALUE_ITEMS)
        // プリセットの値を 1 つずつ変えると、その項目だけが変えた項目になる（初期値と違う値を選ぶ）
        val s = NavSettings().editPreset { it.copy(trackStepM = 2, etaFactor = 0.9) }
        assertEquals(setOf(SettingKey.TRACK_STEP, SettingKey.ETA_FACTOR), SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false))
    }

    @Test
    fun shownItemsStayUntilSelectedAgain() {
        var settings = NavSettings().copy(uiTheme = ColorTheme.AMBER)
        val sel = SettingsSelection(state(SettingsState.CHANGED)) { v ->
            SettingsFilter.snapshot(v, SettingsFilter.changedItems(settings, LanguageMode.SYSTEM, false), none, false)
        }
        assertEquals(setOf(SettingKey.UI_COLOR), sel.shown)
        // 値を初期値に戻しても、出す項目は変わらない（急に消えない）。ほかの値を変えても増えない
        settings = NavSettings().copy(mapTheme = ColorTheme.AMBER)
        assertEquals(setOf(SettingKey.UI_COLOR), sel.shown)
        // 選び直すと決め直す
        sel.select(state(SettingsState.CHANGED))
        assertEquals(setOf(SettingKey.MAP_COLOR), sel.shown)
        // タグを選ぶと、囲みの中も合う項目だけ（欄を選んだときは画面の側で全部出す）
        sel.select(tag(SettingsTag.LOOK))
        assertFalse(SettingKey.PREDICT_RINGS in sel.shown)
        assertTrue(SettingKey.PREDICT_TEXT_SIZE in sel.shown)
    }

    @Test
    fun lastSelectionIsRemembered() {
        // 欄は前と同じ名前（前の保存をそのまま読む）
        assertEquals(SettingsView.Section(SettingsSectionId.NUMBERS), SettingsFilter.decode("display"))
        assertEquals(SettingsView.Section(SettingsSectionId.TRACK), SettingsFilter.decode("ringsTrack"))
        // 覚えがない・知らない名前は数値の表示
        assertEquals(SettingsView.Section(SettingsSectionId.NUMBERS), SettingsFilter.decode(null))
        assertEquals(SettingsView.Section(SettingsSectionId.NUMBERS), SettingsFilter.decode("#nothing"))
        // なくした絞り込み「試験・廃止予定」を選んだ覚えは、エラーにせず、初めて開いたときと同じ欄（数値の表示）
        assertEquals(SettingsView.Section(SettingsOutline.DEFAULT_SECTION), SettingsFilter.decode("@experimental"))
        assertEquals(SettingsView.Section(SettingsSectionId.NUMBERS), SettingsFilter.decode(" @experimental "))
        // 全部の選び方が行って戻る
        val all = SettingsSectionId.entries.map { SettingsView.Section(it) } + SettingsFilter.TAG_BUTTONS + SettingsFilter.STATE_BUTTONS
        assertEquals(16 + 4 + 2, all.size)
        for (v in all) assertEquals(v, SettingsFilter.decode(SettingsFilter.encode(v)))
        assertEquals(all.size, all.map { SettingsFilter.encode(it) }.toSet().size)
        assertEquals("#look", SettingsFilter.encode(tag(SettingsTag.LOOK)))
        assertEquals("@new", SettingsFilter.encode(state(SettingsState.NEW)))
    }
}
