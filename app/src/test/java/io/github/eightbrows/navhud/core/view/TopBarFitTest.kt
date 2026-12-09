package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.DisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 上部バーの文字の倍率（20261025-D09）: 入るときは縮めない。入らないときだけ全部同じ倍率で小さくする。 */
class TopBarFitTest {

    @Test
    fun noShrinkWhenItFits() {
        assertEquals(1f, TopBarFit.textScale(availDp = 360f, textDp = 200f, fixedDp = 100f), 0f)
        // ちょうど入る
        assertEquals(1f, TopBarFit.textScale(availDp = 300f, textDp = 200f, fixedDp = 100f), 0f)
        // 文字がない
        assertEquals(1f, TopBarFit.textScale(availDp = 10f, textDp = 0f, fixedDp = 100f), 0f)
    }

    @Test
    fun shrinksTextOnlyWhenItDoesNotFit() {
        // 余白・枠・すき間（100）は縮めない。文字の 260 を 360 − 100 = 260 に → 1、240 に → 240 / 260
        val s = TopBarFit.textScale(availDp = 340f, textDp = 260f, fixedDp = 100f)
        assertEquals(240f / 260f, s, 1e-6f)
        // 縮めた文字と決まった幅で、ちょうど使える幅
        assertEquals(340f, 260f * s + 100f, 1e-3f)
    }

    @Test
    fun neverBelowTheMinimum() {
        assertEquals(TopBarFit.MIN_SCALE, TopBarFit.textScale(availDp = 150f, textDp = 260f, fixedDp = 100f), 0f)
        assertEquals(TopBarFit.MIN_SCALE, TopBarFit.textScale(availDp = 50f, textDp = 260f, fixedDp = 100f), 0f)
    }

    /**
     * 20261121-D05: 上部バーの左に今のプリセットの名前。倍率はいちばん幅の大きい名前で決めるので、
     * どのプリセットを選んでいても同じ倍率（切り替えてもボタンの大きさが変わらない）。幅が足りない画面では全部同じ倍率で縮める
     */
    @Test
    fun presetNameDoesNotChangeTheScale() {
        for (names in listOf(MainLayoutTest.JA, MainLayoutTest.EN)) {
            for (avail in listOf(360f, 230f)) {
                val scales = names.map { _ ->
                    val labels = MainLayout.topBarLabels(DisplayMode.NORTH_UP, MainLayout.longestBy(names, MainLayoutTest::w), MainLayout.SHORT_NAME_REFERENCE)
                    val textDp = labels.sumOf { MainLayoutTest.w(it).toDouble() }.toFloat()
                    val fixedDp = labels.size * MainLayoutTest.PAD + 2f * 2 + 4f * (labels.size - 1) + 8f * 2
                    TopBarFit.textScale(avail, textDp, fixedDp)
                }.toSet()
                assertEquals(1, scales.size)
                if (avail == 360f) assertEquals(1f, scales.single(), 0f) else assertTrue(scales.single() < 1f)
            }
        }
    }

    /**
     * 20261209-D05: 上部バーに設定ファイルの識別名のボタンを足した。幅 360dp の縦（幅 360dp）と横（幅 640dp・ナビゲーションバーの分を
     * 引いた 592dp）で、日本語・英語のいちばん長いプリセットの名前と全角 4 文字の識別名でも縮めずに入る。
     * 識別名を切り替えても倍率は変わらない（全角 4 文字で見積もる）
     */
    @Test
    fun shortNameButtonFitsIn360dpPortraitAndLandscape() {
        for (names in listOf(MainLayoutTest.JA, MainLayoutTest.EN)) {
            for (avail in listOf(360f, 592f, 640f)) {
                val scales = listOf("全角四字", "自分", "Mine", "AB", "ABCD", "峠").map { short ->
                    val widestShort = MainLayout.longestBy(listOf(MainLayout.SHORT_NAME_REFERENCE, short), MainLayoutTest::w)
                    val labels = MainLayout.topBarLabels(DisplayMode.NORTH_UP, MainLayout.longestBy(names, MainLayoutTest::w), widestShort)
                    val textDp = labels.sumOf { MainLayoutTest.w(it).toDouble() }.toFloat()
                    val fixedDp = labels.size * MainLayoutTest.PAD + 2f * 2 + 4f * (labels.size - 1) + 8f * 2
                    // 入る（全部の幅が使える幅以下）
                    assertTrue("$avail $short", textDp + fixedDp <= avail)
                    TopBarFit.textScale(avail, textDp, fixedDp)
                }.toSet()
                assertEquals(setOf(1f), scales)
            }
        }
        // 全角 4 文字がいちばん幅が大きい（半角 4 文字より大きい）ので、見積もりは全角 4 文字
        assertEquals(MainLayout.SHORT_NAME_REFERENCE, MainLayout.longestBy(listOf(MainLayout.SHORT_NAME_REFERENCE, "WWWW"), MainLayoutTest::w))
    }
}
