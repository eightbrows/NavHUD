package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.view.SettingsTopLayout.HeadPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 設定画面の上の固定の部分（20261214-D02。20261214-D03 から 1 行目は 4 等分）: 1 行目は 題・プリセットのボタン・「凡例」・「閉じる」を
 * 4 等分の升目に 1 つずつ。どの部品も自分の升目の中にあり、となりと重ならない。入らないプリセットのボタンは升目に縮める（名前を … で省く）。
 * 2 行目・3 行目は状態の文字だけ
 */
class SettingsTopLayoutTest {

    private fun str(dir: String, name: String) =
        Regex("""<string name="$name">([^<]*)</string>""").find(File("src/main/res/$dir/strings.xml").readText())?.groupValues?.get(1)

    @Test
    fun partsAndRows() {
        assertEquals(listOf(HeadPart.TITLE, HeadPart.PRESET, HeadPart.LEGEND, HeadPart.CLOSE), SettingsTopLayout.HEAD)
        assertEquals(listOf(SettingsTopLayout.StatusRow.PRESET, SettingsTopLayout.StatusRow.COMMON), SettingsTopLayout.STATUS_ROWS)
        // 「：」の文字（日本語は全角、英語は「: 」）
        assertEquals("：", str("values-ja", "band_sep"))
        assertEquals(": ", str("values", "band_sep"))
        assertEquals(null, str("values-ja", "band_now"))
    }

    /** 凡例のダイアログの文（D02 で移した文と、D03 で足した戻し方）と、長押しの確かめの文。「設定を初期値に戻す」はなくした */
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
    fun fourEqualCells() {
        // 幅 336（360dp の画面から左右の余白 12dp）: 升目 84。すき間 8 なので、部品の幅は 76 まで
        val w = 336f
        val gap = 8f
        val title = SettingsTopLayout.headPlace(w, HeadPart.TITLE, 36f, gap)
        assertEquals(0f, title.left, 1e-3f)
        // 「自動車 ▼」（≈ 72）は入るので縮めない。升目（84〜168）の中央
        val car = SettingsTopLayout.headPlace(w, HeadPart.PRESET, 72f, gap)
        assertEquals(72f, car.width, 1e-3f)
        assertEquals(84f + 6f, car.left, 1e-3f)
        // 「凡例」「閉じる」も升目の中央（168〜252・252〜336）
        val legend = SettingsTopLayout.headPlace(w, HeadPart.LEGEND, 44f, gap)
        assertEquals(168f + 20f, legend.left, 1e-3f)
        val close = SettingsTopLayout.headPlace(w, HeadPart.CLOSE, 54f, gap)
        assertEquals(252f + 15f, close.left, 1e-3f)
        // 「カスタム3 ▼」（≈ 92）は入らないので、升目からすき間を引いた 76 に縮める（名前は描く側が … で省き、▼ は残す）
        val c3 = SettingsTopLayout.headPlace(w, HeadPart.PRESET, 92f, gap)
        assertEquals(76f, c3.width, 1e-3f)
        assertEquals(84f + 4f, c3.left, 1e-3f)
    }

    @Test
    fun partsStayInTheirCellsAndNeverOverlap() {
        val gap = 8f
        var shrunk = 0
        for (w in 160..720 step 4) for (want in 10..300 step 7) {
            val width = w.toFloat()
            val cell = width / 4
            val places = SettingsTopLayout.HEAD.map { it to SettingsTopLayout.headPlace(width, it, want.toFloat(), gap) }
            places.forEachIndexed { i, (part, p) ->
                val what = "w=$w want=$want $part $p"
                assertTrue(what, p.left >= cell * i - 1e-3f && p.right <= cell * (i + 1) + 1e-3f)
                assertTrue(what, p.width <= want + 1e-3f && p.width >= 0f)
                if (want <= cell - gap) assertEquals(what, want.toFloat(), p.width, 1e-3f) else {
                    assertEquals(what, cell - gap, p.width, 1e-3f)
                    shrunk++
                }
                // となりとは gap 以上離れる
                if (i > 0) assertTrue(what, p.left - places[i - 1].second.right >= gap - 1e-3f)
            }
            // 「閉じる」は右の端からはみ出さない
            assertTrue(places.last().second.right <= width + 1e-3f)
        }
        assertTrue(shrunk > 0)
    }
}
