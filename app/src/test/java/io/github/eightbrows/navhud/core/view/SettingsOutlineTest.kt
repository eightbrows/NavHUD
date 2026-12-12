package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.SettingsCodec
import io.github.eightbrows.navhud.core.nav.resetAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 設定画面の作り直し（20261104-D02）: セクションと項目の並び、選んだ欄だけを出すこと（20261212-D07。前は閉じたセクションの覚え）、縮尺の段のマス、地図・ランドマークの表の選び方。
 * 画面（SettingsScreen）はこの並びのとおりに描く
 */
class SettingsOutlineTest {

    private val sections = SettingsOutline.SECTIONS

    /** 20261212-D07: 14 の欄（A〜N）の並び（D06 から並べ直した）。目次は同じ並び（セクションの enum の並びとも同じ） */
    @Test
    fun fourteenSectionsInOrder() {
        assertEquals(
            listOf(
                SettingsSectionId.FILES, SettingsSectionId.NUMBERS, SettingsSectionId.RANGE, SettingsSectionId.MAP, SettingsSectionId.LANDMARKS,
                SettingsSectionId.WP, SettingsSectionId.REACH, SettingsSectionId.PREDICT, SettingsSectionId.ALT, SettingsSectionId.TRACK,
                SettingsSectionId.LOOK, SettingsSectionId.POSITION_HEADING, SettingsSectionId.OTHER, SettingsSectionId.INFO,
            ),
            sections.map { it.id },
        )
        assertEquals("ABCDEFGHIJKLMN", sections.joinToString("") { SettingsOutline.letter(it.id).toString() })
        assertEquals('B', SettingsOutline.letter(SettingsSectionId.NUMBERS))
        assertEquals('L', SettingsOutline.letter(SettingsSectionId.POSITION_HEADING))
        assertEquals(SettingsSectionId.entries.toList(), sections.map { it.id })
        assertEquals(listOf(SettingKey.SETTINGS_FILE), sections.single { it.id == SettingsSectionId.FILES }.plain)
    }

    /**
     * 20261212-D06: 欄の構成。どの欄も 共通の値（common・commonGroups・commonFine）→ プリセットの値（preset・presetFine）→ 試験（experimental）。
     * ないまとまりは空（小見出しを出さない）
     */
    @Test
    fun itemsOfEachSection() {
        fun sec(id: SettingsSectionId) = sections.single { it.id == id }
        // B 測位と方位: 共通は細かい調整の 2 つ、プリセットは方位の出し方と 2 つの囲み
        with(sec(SettingsSectionId.POSITION_HEADING)) {
            assertTrue(common.isEmpty())
            assertEquals(listOf(SettingKey.MAX_GPS_ACC, SettingKey.NO_FIX_TIMEOUT), commonFine)
            assertEquals(listOf(SettingKey.HEADING_METHOD, SettingKey.GPS_BOX, SettingKey.TRK_BOX), preset)
            assertTrue(experimental.isEmpty())
            assertTrue(hasCommon)
        }
        assertEquals(listOf(SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT, SettingKey.MAX_GPS_BEARING_ACC), SettingsOutline.boxItems(SettingKey.GPS_BOX))
        assertEquals(listOf(SettingKey.TRACK_DISTANCE), SettingsOutline.boxItems(SettingKey.TRK_BOX))
        // C 到達の判定は前と同じ
        with(sec(SettingsSectionId.REACH)) {
            assertEquals(
                listOf(
                    SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART, SettingKey.SIDE_PASS_MIN_SPEED,
                    SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART, SettingKey.PASS_HOLD,
                ),
                preset,
            )
            assertFalse(hasCommon)
        }
        // D 縮尺: 共通（地図を動かしたあと戻るまで）が先
        with(sec(SettingsSectionId.RANGE)) {
            assertEquals(listOf(SettingKey.PAN_RETURN), common)
            assertEquals(listOf(SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN, SettingKey.AUTO_MAX), preset)
            assertEquals(listOf(SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP, SettingKey.ZOOM_IN_RATIO), presetFine)
        }
        // E 地図・F ランドマーク（線の太さ・明るさは L へ）
        with(sec(SettingsSectionId.MAP)) {
            assertEquals(listOf(SettingKey.BASE_MAP), common)
            assertEquals(listOf(SettingKey.MAP_TABLE), preset)
        }
        with(sec(SettingsSectionId.LANDMARKS)) {
            assertFalse(hasCommon)
            assertEquals(listOf(SettingKey.LANDMARK_TABLE), preset)
        }
        // G 高度の表示: 共通は AGL のマイナス・標高オフセット、プリセットは高度の表示の囲み（試験ではない）
        with(sec(SettingsSectionId.ALT)) {
            // 20261212-D07 から塗りの濃さ
            assertEquals(listOf(SettingKey.AGL_NEGATIVE, SettingKey.ALT_OFFSET, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE), common)
            assertEquals(listOf(SettingKey.ALT_TAPE_GROUP), preset)
            assertTrue(experimental.isEmpty())
        }
        // H 予測: プリセットは予測の距離環の囲み、試験は予測の線の囲み
        with(sec(SettingsSectionId.PREDICT)) {
            assertFalse(hasCommon)
            assertEquals(listOf(SettingKey.PREDICT_RINGS_GROUP), preset)
            assertEquals(listOf(SettingKey.PREDICT_GROUP), experimental)
        }
        assertEquals(
            listOf(SettingKey.PREDICT_LINE, SettingKey.PREDICT_RESPONSE, SettingKey.PREDICT_TURN_SMOOTH, SettingKey.PREDICT_TURN_DECAY, SettingKey.PREDICT_AHEAD),
            SettingsOutline.boxItems(SettingKey.PREDICT_GROUP),
        )
        assertEquals(SettingsOutline.PREDICT_ITEMS.drop(1), SettingsOutline.PREDICT_DETAIL_ITEMS)
        assertEquals(
            listOf(
                SettingKey.PREDICT_RINGS, SettingKey.PREDICT_RING_STYLE, SettingKey.PREDICT_TEXT_SIZE, SettingKey.PREDICT_KEEP_RING,
                SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
                SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10,
            ),
            SettingsOutline.boxItems(SettingKey.PREDICT_RINGS_GROUP),
        )
        assertEquals(SettingsOutline.PREDICT_RINGS_ITEMS.drop(1), SettingsOutline.PREDICT_RINGS_DETAIL_ITEMS)
        assertEquals(SettingsOutline.PREDICT_RINGS_ITEMS.drop(4), SettingsOutline.PREDICT_RING_SLOT_ITEMS)
        // I WP: 共通は WP ボタン列に見せる数・HUD に描く数（前回の WP リストを自動で開くはない）、プリセットは WP の環
        with(sec(SettingsSectionId.WP)) {
            assertEquals(listOf(SettingKey.WP_BUTTONS, SettingKey.HUD_WP_COUNT), common)
            assertEquals(listOf(SettingKey.WP_RING), preset)
        }
        // J 軌跡
        with(sec(SettingsSectionId.TRACK)) {
            assertFalse(hasCommon)
            assertEquals(listOf(SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH), preset)
        }
        // K 数値の表示
        with(sec(SettingsSectionId.NUMBERS)) {
            assertEquals(listOf(SettingKey.OWNSHIP_POSITION), common)
            assertEquals(listOf(SettingKey.PROFILE, SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE, SettingKey.ETA_FACTOR), preset)
        }
        // L 見え方: 共通の値だけを 4 つの小さな見出しで
        with(sec(SettingsSectionId.LOOK)) {
            assertTrue(common.isEmpty())
            assertTrue(preset.isEmpty())
            assertEquals(
                listOf(
                    SettingsGroup(SettingsGroupId.COLOR, listOf(SettingKey.UI_COLOR, SettingKey.MAP_COLOR, SettingKey.TRACK_COLOR)),
                    SettingsGroup(SettingsGroupId.OPACITY, listOf(SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY)),
                    SettingsGroup(
                        SettingsGroupId.BRIGHTNESS,
                        listOf(SettingKey.MAP_LINE_BRIGHTNESS, SettingKey.LANDMARK_BRIGHTNESS, SettingKey.RING_BRIGHTNESS, SettingKey.TRACK_BRIGHTNESS),
                    ),
                    SettingsGroup(SettingsGroupId.SIZE, listOf(SettingKey.MAP_LINE_WIDTH, SettingKey.RING_LABEL_SIZE)),
                ),
                commonGroups,
            )
            assertEquals(SettingsGroupId.entries.toList(), commonGroups.map { it.id })
        }
        // M その他・N 権限…は前のまま
        // 20261212-D07 から開発者モードと「回数を 0 に戻す」（ON のときだけ出す）。20261212-D09 から版の表示（ON のときだけ）
        assertEquals(
            listOf(SettingKey.KEEP_SCREEN_ON, SettingKey.APP_LANGUAGE, SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS, SettingKey.DEV_VERSIONS),
            sec(SettingsSectionId.OTHER).common,
        )
        assertEquals(listOf(SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES), sec(SettingsSectionId.INFO).plain)
        // 試験があるのは予測だけ。commonGroups があるのは見え方だけ
        assertEquals(listOf(SettingsSectionId.PREDICT), sections.filter { it.experimental.isNotEmpty() }.map { it.id })
        assertEquals(listOf(SettingsSectionId.LOOK), sections.filter { it.commonGroups.isNotEmpty() }.map { it.id })
        // 共通の値の項目はどれも共通の値（プリセットの値の項目と重ならない）
        val presetSet = sections.flatMap { it.presetItems }.toSet()
        assertTrue(sections.flatMap { it.commonItems }.none { it in presetSet })
    }

    /** プリセットの値の項目は、プリセットの値の数え方（PresetFields）と合う（表は行ごと、止める / 戻す速度は 2 つ） */
    @Test
    fun presetItemsMatchThePresetFields() {
        val items = sections.flatMap { it.presetItems }.toSet()
        assertEquals(
            setOf(
                SettingKey.HEADING_METHOD, SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT, SettingKey.MAX_GPS_BEARING_ACC, SettingKey.TRACK_DISTANCE,
                SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART, SettingKey.SIDE_PASS_MIN_SPEED,
                SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART, SettingKey.PASS_HOLD,
                SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN, SettingKey.AUTO_MAX,
                SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP, SettingKey.ZOOM_IN_RATIO,
                SettingKey.MAP_TABLE, SettingKey.LANDMARK_TABLE, SettingKey.PROFILE, SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE,
                SettingKey.ETA_FACTOR,
                SettingKey.PREDICT_LINE, SettingKey.PREDICT_RESPONSE, SettingKey.PREDICT_TURN_SMOOTH, SettingKey.PREDICT_TURN_DECAY, SettingKey.PREDICT_AHEAD,
                SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH,
                SettingKey.PREDICT_RINGS, SettingKey.PREDICT_RING_STYLE, SettingKey.PREDICT_TEXT_SIZE, SettingKey.PREDICT_KEEP_RING, SettingKey.WP_RING,
                SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
                SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10,
            ) + SettingsOutline.ALT_TAPE_ITEMS,
            items,
        )
        // 数え方: 表の行（11 + 11）を 1 つずつ、ほかは 1 項目 1 つ（止める / 戻す速度は 2 つ、予測の距離環の枠は ON / OFF と分の 2 つ × 10 本）
        assertEquals(items.size - 2 + 11 + 11 + 10, io.github.eightbrows.navhud.core.nav.PresetFields.ALL.size)
        assertEquals(11, SettingsOutline.MAP_TABLE_ROWS.size)
        assertEquals(11, SettingsOutline.LANDMARK_TABLE_ROWS.size)
    }

    @Test
    fun everyItemAppearsExactlyOnce() {
        val all = sections.flatMap { it.allItems }
        assertEquals(all.size, all.toSet().size)
        assertEquals(SettingKey.entries.toSet(), all.toSet())
        // INPUT（LIVE / REPLAY）は設定画面にない（上部バーで切り替える）
        assertFalse(SettingKey.entries.any { it.name.contains("INPUT") })
    }

    @Test
    fun displayModeIsOnlyOnTheTopBar() {
        // 20261105-D01: 表示モード（ARC / North Up）は設定画面にない。前のモードを覚える決まりと、設定を初期値に戻すと ARC になる決まりは今のまま
        assertFalse(SettingKey.entries.any { it.name.contains("DISPLAY_MODE") })
        val nu = NavSettings(displayMode = DisplayMode.NORTH_UP)
        assertEquals(DisplayMode.NORTH_UP, SettingsCodec.decode(SettingsCodec.encode(nu)).displayMode)
        assertEquals(DisplayMode.ARC, nu.resetAll().displayMode)
        assertEquals(DisplayMode.ARC, NavSettings().displayMode)
    }

    /** 20261212-D07: 目次で選んだ欄だけを出す（開く・閉じる・全て開く・全て閉じる・閉じた欄の覚えはない） */
    @Test
    fun onlyTheSelectedSectionIsShown() {
        for (id in SettingsSectionId.entries) {
            assertEquals(listOf(id), SettingsOutline.shown(id).map { it.id })
        }
        // 開く・閉じるの仕組みがない（前の関数・初めは閉じている欄の決まり・文字）
        val names = SettingsOutline::class.java.declaredMethods.map { it.name }.toSet()
        for (n in listOf("decodeClosed", "encodeClosed", "toggle", "openForJump", "openAll", "closeAll", "getCLOSED_BY_DEFAULT")) assertFalse(n, n in names)
        val strings = io.github.eightbrows.navhud.R.string::class.java.fields.map { it.name }.toSet()
        assertFalse("settings_open_all" in strings)
        assertFalse("settings_close_all" in strings)
    }

    /** 20261212-D07: 最後に選んだ欄を覚える。初めて（覚えがない）は数値の表示。知らない名前（前の版の閉じた欄の文字など）も数値の表示 */
    @Test
    fun lastSelectedSectionIsRemembered() {
        assertEquals(SettingsSectionId.NUMBERS, SettingsOutline.DEFAULT_SECTION)
        assertEquals(SettingsSectionId.NUMBERS, SettingsOutline.decodeSection(null))
        assertEquals(SettingsSectionId.NUMBERS, SettingsOutline.decodeSection(""))
        assertEquals(SettingsSectionId.NUMBERS, SettingsOutline.decodeSection("travelPreset"))
        assertEquals(SettingsSectionId.NUMBERS, SettingsOutline.decodeSection("+files,position,map"))
        for (id in SettingsSectionId.entries) assertEquals(id, SettingsOutline.decodeSection(SettingsOutline.encodeSection(id)))
        assertEquals(SettingsSectionId.ALT, SettingsOutline.decodeSection(" alt "))
        // 保存の名前は変えない（名前を変えた欄も前の名前）
        assertEquals(
            listOf("files", "display", "range", "map", "landmarks", "wp", "reach", "predict", "alt", "ringsTrack", "look", "position", "other", "info"),
            SettingsSectionId.entries.map { it.key },
        )
        // 設定の保存（NavSettings）とは別: 設定を初期値に戻しても変わらない（SettingsCodec の保存の名前に入っていない）
        assertFalse(SettingsCodec.encode(NavSettings()).keys.any { it.contains("ection") || it.contains("losed") || it.contains("croll") })
    }

    @Test
    fun rangeGridKeepsTheColumns() {
        assertEquals(6, SettingsOutline.RANGE_GRID_COLUMNS)
        val all = RangeAuto.ALL_STEPS_KM
        assertEquals(12, all.size)
        // 使用する縮尺: 12 段が全部のマスに入る（上の行 R1 25〜1k、下の行 2.5k〜100k）
        val slots = SettingsOutline.rangeGridSlots(all)
        assertEquals(all, slots)
        assertEquals(listOf("25", "50", "100", "250", "500", "1k"), slots.take(6).map { HudFormat.ringLabel(it!! * 1000 / 2) })
        assertEquals(listOf("2.5k", "5k", "10k", "25k", "50k", "100k"), slots.drop(6).map { HudFormat.ringLabel(it!! * 1000 / 2) })
        // 自動縮尺での広域の上限（初期値）: 詳細の下限 R1 50 から上なので、左上の R1 25 のマスだけ空く
        val d = NavSettings()
        val (lo, _) = RangeAuto.limitsKm(d.rangeStepsKm, d.autoMinRangeKm, d.autoMaxRangeKm)
        val wide = SettingsOutline.rangeGridSlots(d.rangeStepsKm.filter { it >= lo })
        assertEquals(12, wide.size)
        assertEquals(null, wide[0])
        assertEquals(all.drop(1), wide.drop(1))
        // 使う段を減らすと、その段のマスが空く（ほかのマスの列は動かない）
        val few = SettingsOutline.rangeGridSlots(listOf(0.5, 5.0, 50.0))
        assertEquals(listOf(null, null, null, 0.5, null, null, 5.0, null, null, 50.0, null, null), few)
    }

    @Test
    fun rangeStepToggleKeepsAtLeastOne() {
        assertEquals(listOf(0.5, 1.0), SettingsOutline.toggleRangeStep(listOf(0.5), 1.0))
        assertEquals(listOf(0.1, 0.5), SettingsOutline.toggleRangeStep(listOf(0.5), 0.1))
        assertEquals(listOf(0.5), SettingsOutline.toggleRangeStep(listOf(0.5, 1.0), 1.0))
        // 最後の 1 つは外せない
        assertEquals(listOf(0.5), SettingsOutline.toggleRangeStep(listOf(0.5), 0.5))
    }

    @Test
    fun tablesHaveElevenRowsAndSixColumns() {
        assertEquals(listOf(MapRange.OFF, MapRange.UPTO_5KM, MapRange.UPTO_10KM, MapRange.UPTO_25KM, MapRange.UPTO_50KM, MapRange.UPTO_100KM), SettingsOutline.TABLE_COLUMNS)
        assertEquals(11, SettingsOutline.MAP_TABLE_ROWS.size)
        assertEquals(11, SettingsOutline.LANDMARK_TABLE_ROWS.size)
        // 地図の表は全部の線の項目（空港・山頂はランドマークの表）。ランドマークの表は全部のランドマークの項目
        assertEquals(MapItem.entries.toSet(), SettingsOutline.MAP_TABLE_ROWS.toSet())
        assertEquals(LandmarkItem.entries.toList(), SettingsOutline.LANDMARK_TABLE_ROWS)
        assertEquals(MapItem.COASTLINE, SettingsOutline.MAP_TABLE_ROWS.first())
        assertEquals(MapItem.FERRY, SettingsOutline.MAP_TABLE_ROWS.last())
    }

    @Test
    fun tableSelection() {
        // 1 行のマス: 今の値の列だけ水色の丸、初期値の列だけ灰色
        val row = SettingsOutline.tableRow(current = MapRange.UPTO_25KM, default = MapRange.UPTO_100KM)
        assertEquals(SettingsOutline.TABLE_COLUMNS, row.map { it.column })
        assertEquals(listOf(MapRange.UPTO_25KM), row.filter { it.selected }.map { it.column })
        assertEquals(listOf(MapRange.UPTO_100KM), row.filter { it.isDefault }.map { it.column })
        // 初期値を選んでいるときは、同じマスが両方
        val same = SettingsOutline.tableRow(MapRange.OFF, MapRange.OFF)
        assertTrue(same[0].selected && same[0].isDefault)
        assertEquals(1, same.count { it.selected || it.isDefault })

        // マスを押すと、その行の項目だけがその列の値になる（地図・ランドマークとも。保存の値は前と同じ）
        val d = NavSettings()
        for (item in SettingsOutline.MAP_TABLE_ROWS) for (col in SettingsOutline.TABLE_COLUMNS) {
            val s = d.withMapRange(item, col)
            val cells = SettingsOutline.tableRow(s.mapRangeOf(item), d.mapRangeOf(item))
            assertEquals("$item $col", listOf(col), cells.filter { it.selected }.map { it.column })
            for (other in SettingsOutline.MAP_TABLE_ROWS - item) assertEquals(d.mapRangeOf(other), s.mapRangeOf(other))
        }
        for (item in SettingsOutline.LANDMARK_TABLE_ROWS) for (col in SettingsOutline.TABLE_COLUMNS) {
            val s = d.withLandmarkRange(item, col)
            assertEquals(col, s.landmarkRangeOf(item))
            assertEquals(listOf(col), SettingsOutline.tableRow(s.landmarkRangeOf(item), d.landmarkRangeOf(item)).filter { it.selected }.map { it.column })
            for (other in SettingsOutline.LANDMARK_TABLE_ROWS - item) assertEquals(d.landmarkRangeOf(other), s.landmarkRangeOf(other))
        }
        // 初期値の灰色のマスは、どの行も 1 つだけ
        for (item in SettingsOutline.MAP_TABLE_ROWS) assertEquals(1, SettingsOutline.tableRow(d.mapRangeOf(item), d.mapRangeOf(item)).count { it.isDefault })
    }

    /** 20261212-D08: 目次で欄を選んでもスクロールしない・短い欄の下は空けない。見出しの行の右に「凡例」、印の説明の 4 行はダイアログの中だけ */
    @Test
    fun tocDoesNotScrollAndLegendIsADialog() {
        assertFalse(SettingsOutline.SCROLL_TO_SECTION)
        assertFalse(SettingsOutline.PAD_SHORT_SECTION)
        assertEquals(
            listOf(SettingsOutline.LegendMark.DEFAULT, SettingsOutline.LegendMark.SELECTED, SettingsOutline.LegendMark.CHANGED_PRESET, SettingsOutline.LegendMark.CHANGED_COMMON),
            SettingsOutline.LEGEND,
        )
        // 「凡例」は見出しの行のいちばん右
        assertEquals(SettingsOutline.HeaderPart.LEGEND, SettingsOutline.HEADER.last())
        assertEquals(listOf(SettingsOutline.HeaderPart.BACK, SettingsOutline.HeaderPart.TITLE), SettingsOutline.HEADER.dropLast(1))
        val strings = io.github.eightbrows.navhud.R.string::class.java.fields.map { it.name }.toSet()
        assertTrue("settings_legend" in strings && "settings_note" in strings)
        fun legend(dir: String) = Regex("""<string name="settings_legend">([^<]*)</string>""").find(java.io.File("src/main/res/$dir/strings.xml").readText())!!.groupValues[1]
        assertEquals("凡例", legend("values-ja"))
        assertEquals("Legend", legend("values"))
        // 選んだ欄だけを出す（前と同じ）
        for (id in SettingsSectionId.entries) assertEquals(listOf(id), SettingsOutline.shown(id).map { it.id })
    }
}
