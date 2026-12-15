package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.copyToCustom
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.resetCustom
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.SettingsTopLayout.HeadPart
import io.github.eightbrows.navhud.core.view.SettingsTopLayout.StatusChip
import io.github.eightbrows.navhud.core.view.SettingsTopLayout.StatusColumn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 設定画面の上の固定の部分（20261215-D01）: 1 行目は 題（左の端）・プリセットのボタン（中央）・「閉じる」（右の端）。
 * プリセットのボタンは名前が切れずに入る幅で、題・「閉じる」とすき間をあけて入らないときだけ縮める（名前を … で省く）。
 * その下は 2 つの列の札（「初期値」か「変えた所 N」、カスタムなら元の名前）。札はどれも同じ高さで 44dp 以上
 */
class SettingsTopLayoutTest {

    private fun str(dir: String, name: String) =
        Regex("""<string name="$name">([^<]*)</string>""").find(File("src/main/res/$dir/strings.xml").readText())?.groupValues?.get(1)

    @Test
    fun partsAndColumns() {
        assertEquals(listOf(HeadPart.TITLE, HeadPart.PRESET, HeadPart.CLOSE), SettingsTopLayout.HEAD)
        assertEquals(listOf(StatusColumn.PRESET, StatusColumn.COMMON), SettingsTopLayout.STATUS_COLUMNS)
        // 札の文字（「初期値のまま」は「初期値」に短くした）と元の名前（「今の」は付けない）
        assertEquals("初期値", str("values-ja", "band_unchanged"))
        assertEquals("変えた所 %1\$d", str("values-ja", "band_changed"))
        assertEquals("（%1\$s）", str("values-ja", "band_origin"))
        assertEquals("(%1\$s)", str("values", "band_origin"))
        // 「：」をそろえる決まり・前の元の書き方はなくした
        for (dir in listOf("values-ja", "values")) for (gone in listOf("band_sep", "band_origin_default", "band_origin_copied", "band_now")) {
            assertEquals("$dir $gone", null, str(dir, gone))
        }
        // 「凡例」は目次の見出しの行に残る
        assertEquals("凡例", str("values-ja", "settings_legend"))
    }

    /** 凡例のダイアログの文と、長押しの確かめの文（D03 のまま） */
    @Test
    fun legendAndResetTexts() {
        assertEquals("変更はすぐ画面に反映され、保存されます。", str("values-ja", "settings_note"))
        assertEquals("変えた所を長押しすると、初期値に戻せます。", str("values-ja", "settings_reset_hint"))
        assertTrue(str("values", "settings_reset_hint")!!.startsWith("Long-press"))
        for (dir in listOf("values-ja", "values")) {
            assertTrue(dir, str(dir, "dialog_reset_common")!!.contains("%1\$d"))
            assertTrue(dir, str(dir, "dialog_reset_common_language") != null)
            assertEquals(dir, null, str(dir, "reset_settings"))
            assertEquals(dir, null, str(dir, "dialog_reset_all"))
        }
    }

    @Test
    fun headRow() {
        // 幅 336（360dp の画面から左右の余白 12dp）、題 36・「閉じる」54・すき間 8: 中央に置けるのは 336 − 2 × (54 + 8) = 212 まで
        val w = 336f
        val gap = 8f
        fun places(preset: Float, width: Float = w) = SettingsTopLayout.headPlaces(width, 36f, preset, 54f, gap)
        val car = places(72f)
        assertEquals(SettingsTopLayout.Place(0f, 36f), car[0])
        assertEquals(SettingsTopLayout.Place((336f - 72f) / 2, 72f), car[1])
        assertEquals(SettingsTopLayout.Place(336f - 54f, 54f), car[2])
        // 「カスタム3 ▼」（≈ 102）も切れずに入る（D03 の 4 等分では「カス… ▼」だった）
        assertEquals(102f, places(102f)[1].width, 1e-3f)
        assertEquals(168f, places(102f)[1].left + places(102f)[1].width / 2, 1e-3f)
        // 省かずに置ける行の幅の下限: 102 + 2 × 62 = 226。これより狭いと縮める
        assertEquals(226f, SettingsTopLayout.fullWidth(36f, 102f, 54f, gap), 1e-3f)
        assertEquals(102f, places(102f, 226f)[1].width, 1e-3f)
        assertEquals(98f, places(102f, 222f)[1].width, 1e-3f)
    }

    @Test
    fun presetIsCentredAndNeverTouchesTheOthers() {
        val gap = 8f
        var shrunk = 0
        for (w in 160..720 step 4) for (title in listOf(30f, 36f, 48f)) for (close in listOf(44f, 54f, 70f)) for (want in 10..300 step 7) {
            val width = w.toFloat()
            val (t, p, c) = SettingsTopLayout.headPlaces(width, title, want.toFloat(), close, gap)
            val what = "w=$w title=$title close=$close want=$want $p"
            assertEquals(what, 0f, t.left, 1e-3f)
            assertEquals(what, width, c.right, 1e-3f)
            // 中央・ほしい幅まで・となりとは gap 以上
            assertEquals(what, width / 2, p.left + p.width / 2, 1e-3f)
            assertTrue(what, p.width <= want + 1e-3f && p.width >= 0f)
            if (p.width > 0f) assertTrue(what, p.left - t.right >= gap - 1e-3f && c.left - p.right >= gap - 1e-3f)
            // 下限の幅以上なら縮めない
            if (width >= SettingsTopLayout.fullWidth(title, want.toFloat(), close, gap)) assertEquals(what, want.toFloat(), p.width, 1e-3f) else shrunk++
        }
        assertTrue(shrunk > 0)
    }

    @Test
    fun chipsAreTallEnough() {
        // 2 行の文字と上下の余白が入る高さ。44dp より低くしない（密度 2 なら 88px）
        assertEquals(88f, SettingsTopLayout.chipHeight(34f, 28f, 8f, 88f), 1e-3f)
        assertEquals(98f, SettingsTopLayout.chipHeight(46f, 36f, 8f, 88f), 1e-3f)
        assertEquals(44f, SettingsTopLayout.CHIP_MIN_HEIGHT_DP, 0f)
    }

    @Test
    fun chips() {
        val car = NavSettings()
        assertEquals(StatusChip(0, null), SettingsTopLayout.statusChip(car, StatusColumn.PRESET))
        assertEquals(StatusChip(0, null), SettingsTopLayout.statusChip(car, StatusColumn.COMMON))
        assertFalse(SettingsTopLayout.statusChip(car, StatusColumn.PRESET).resettable)
        val changed = car.editPreset { it.copy(reachRadiusM = it.reachRadiusM + 5, trackDistanceM = it.trackDistanceM + 5) }
            .copy(altLabelPct = 150)
        assertEquals(StatusChip(2, null), SettingsTopLayout.statusChip(changed, StatusColumn.PRESET))
        assertTrue(SettingsTopLayout.statusChip(changed, StatusColumn.PRESET).resettable)
        assertEquals(StatusChip(1, null), SettingsTopLayout.statusChip(changed, StatusColumn.COMMON))
        // 表示言語も共通の変えた所に数える
        assertEquals(StatusChip(2, null), SettingsTopLayout.statusChip(changed, StatusColumn.COMMON, LanguageMode.ENGLISH))
        // カスタム: 2 行目に元。初期値のままでも元を出す
        val c3 = NavSettings().resetCustom(TravelMode.CUSTOM3, TravelMode.AIR).selectTravelMode(TravelMode.CUSTOM3)
        assertEquals(StatusChip(0, TravelMode.AIR), SettingsTopLayout.statusChip(c3, StatusColumn.PRESET))
        // 「今の航空機」をコピー: 元は航空機で、写した値は航空機の初期値と比べて変えた所に数える
        val air = NavSettings().selectTravelMode(TravelMode.AIR).editPreset { it.copy(reachRadiusM = it.reachRadiusM + 50, trackDistanceM = it.trackDistanceM + 5) }
        val copied = air.copyToCustom(TravelMode.CUSTOM3, TravelMode.AIR).selectTravelMode(TravelMode.CUSTOM3)
        assertEquals(StatusChip(2, TravelMode.AIR), SettingsTopLayout.statusChip(copied, StatusColumn.PRESET))
    }
}
