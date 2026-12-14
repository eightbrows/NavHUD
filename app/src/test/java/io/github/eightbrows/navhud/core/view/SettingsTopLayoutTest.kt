package io.github.eightbrows.navhud.core.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 設定画面の上の固定の部分（20261214-D02）: 1 行目は 題・中央のプリセットのボタン・「閉じる」。中央のボタンは、詰まるときは左へ寄せ、
 * 題とも「閉じる」とも重ならない。2 行目はプリセットの状態と「凡例」、3 行目は共通の状態と「初期値に戻す」
 */
class SettingsTopLayoutTest {

    @Test
    fun partsAndRows() {
        assertEquals(listOf(SettingsTopLayout.HeadPart.TITLE, SettingsTopLayout.HeadPart.PRESET, SettingsTopLayout.HeadPart.CLOSE), SettingsTopLayout.HEAD)
        assertEquals(listOf(SettingsTopLayout.StatusRow.PRESET, SettingsTopLayout.StatusRow.COMMON), SettingsTopLayout.STATUS_ROWS)
        // 「：」の文字（日本語は全角、英語は「: 」）。「変更はすぐ画面に反映され、保存されます。」は凡例のダイアログへ移した（文はそのまま）
        fun str(dir: String, name: String) = Regex("""<string name="$name">([^<]*)</string>""").find(File("src/main/res/$dir/strings.xml").readText())?.groupValues?.get(1)
        assertEquals("：", str("values-ja", "band_sep"))
        assertEquals(": ", str("values", "band_sep"))
        assertEquals("変更はすぐ画面に反映され、保存されます。", str("values-ja", "settings_note"))
        assertEquals(null, str("values-ja", "band_now"))
    }

    @Test
    fun presetButtonIsCenteredWhenThereIsRoom() {
        // 幅 336（360dp の画面から左右の余白 12dp）、題「設定」36、「閉じる」54、すき間 8
        val p = SettingsTopLayout.presetButton(336f, 36f, 110f, 336f - 54f, 8f)
        assertEquals(113f, p.left, 1e-3f)
        assertEquals(110f, p.width, 1e-3f)
    }

    @Test
    fun crowdedButtonMovesLeftAndNeverOverlaps() {
        val gap = 8f
        var moved = 0
        var shrunk = 0
        for (w in 200..520 step 4) for (title in listOf(36f, 60f, 90f)) for (close in listOf(54f, 70f, 90f)) for (bw in 40..260 step 5) {
            val width = w.toFloat()
            val closeLeft = width - close
            val p = SettingsTopLayout.presetButton(width, title, bw.toFloat(), closeLeft, gap)
            val what = "w=$w title=$title close=$close bw=$bw $p"
            // 題と「閉じる」の間に入る（すき間 gap）
            assertTrue(what, p.left >= title + gap - 1e-3f)
            assertTrue(what, p.right <= closeLeft - gap + 1e-3f || p.width == 0f)
            assertTrue(what, p.width <= bw + 1e-3f)
            val room = closeLeft - gap - (title + gap)
            if (bw <= room) {
                // 入るなら縮めない。中央に置けるなら中央、「閉じる」にかかるなら左へ寄せる（「閉じる」のすき間ぴったり）
                assertEquals(what, bw.toFloat(), p.width, 1e-3f)
                val centered = (width - bw) / 2
                when {
                    centered + bw <= closeLeft - gap && centered >= title + gap -> assertEquals(what, centered, p.left, 1e-3f)
                    centered + bw > closeLeft - gap -> {
                        assertTrue(what, p.left < centered)
                        assertEquals(what, closeLeft - gap, p.right, 1e-3f)
                        moved++
                    }
                }
            } else {
                // 入らなければ題と「閉じる」の間いっぱい（名前は … で省く）
                assertEquals(what, maxOf(0f, room), p.width, 1e-3f)
                shrunk++
            }
        }
        assertTrue(moved > 0 && shrunk > 0)
    }

    @Test
    fun longNamesOnANarrowScreen() {
        // 幅 300dp の画面（左右の余白 12dp で 276）でも「カスタム3 ▼」（13sp の太字・左右 10dp の余白・枠 ≈ 105dp）は題・「閉じる」と重ならない
        val p = SettingsTopLayout.presetButton(276f, 36f, 105f, 276f - 54f, 8f)
        assertEquals(105f, p.width, 1e-3f)
        assertTrue(p.left >= 44f && p.right <= 276f - 54f - 8f)
        // 中央（85.5〜190.5）は「閉じる」（222）の 8 の手前に入るので中央のまま
        assertEquals((276f - 105f) / 2, p.left, 1e-3f)
        // 幅 220 なら中央（57.5〜162.5）では「閉じる」のすき間（158）にかかるので左へ寄せる
        val q = SettingsTopLayout.presetButton(220f, 36f, 105f, 220f - 54f, 8f)
        assertEquals(220f - 54f - 8f, q.right, 1e-3f)
        assertTrue(q.left < (220f - 105f) / 2 && q.left >= 44f)
    }

    @Test
    fun statusButtonsGoToTheNextLineWhenTheyDoNotFit() {
        // 幅 336（360dp の画面）: 「共通：初期値のまま」（名前の欄はカスタム3 の幅 ≈ 153）と「コピーする…」「初期値に戻す…」（≈ 196）は入らない
        assertTrue(SettingsTopLayout.statusWraps(336f, 153f, 196f, 8f))
        // 自動車の「初期値に戻す」だけ（≈ 92）なら 1 行
        assertTrue(!SettingsTopLayout.statusWraps(336f, 153f, 92f, 8f))
        // ちょうど入る幅は 1 行
        assertTrue(!SettingsTopLayout.statusWraps(300f, 200f, 92f, 8f))
        assertTrue(SettingsTopLayout.statusWraps(300f, 200.5f, 92f, 8f))
    }
}
