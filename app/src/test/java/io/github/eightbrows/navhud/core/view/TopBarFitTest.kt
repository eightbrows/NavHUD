package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.settings.DisplayMode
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
                    val labels = MainLayoutTest.topBarLabels(DisplayMode.NORTH_UP, MainLayout.longestBy(names, MainLayoutTest::w), MainLayout.SHORT_NAME_REFERENCE)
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
                    val labels = MainLayoutTest.topBarLabels(DisplayMode.NORTH_UP, MainLayout.longestBy(names, MainLayoutTest::w), widestShort)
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

    /**
     * 20261209-D06: ⚙ の幅を 1.5 倍にし、まん中に位置の状態（いつも。枠は NO FIX の幅）。幅 360dp の縦で、日本語・英語のいちばん長い
     * プリセットの名前と全角 4 文字の識別名でも縮めずに入る（入らないときに縮めるのはプリセット・状態・表示モードの文字だけで、
     * 識別名と ⚙ は縮めない）
     */
    @Test
    fun widerGearFitsIn360dpPortrait() {
        assertEquals(1.5f, io.github.eightbrows.navhud.core.Tuning.TOP_BAR_SETTINGS_WIDTH_SCALE, 0f)
        for (names in listOf(MainLayoutTest.JA, MainLayoutTest.EN)) {
            val widths = MainLayout.topBarWidths(
                presetDp = MainLayoutTest.w(MainLayout.longestBy(names, MainLayoutTest::w)),
                shortDp = MainLayoutTest.w(MainLayout.SHORT_NAME_REFERENCE),
                statusDp = MainLayoutTest.w(MainLayout.NO_FIX_LABEL),
                displayDp = MainLayoutTest.w(MainLayout.LONGEST_DISPLAY),
                gearDp = MainLayoutTest.w(MainLayout.SETTINGS_LABEL),
                buttonPadDp = MainLayoutTest.PAD,
            )
            assertEquals(1f, TopBarFit.textScale(360f, widths.scaledTextDp, widths.fixedDp), 0f)
            assertTrue("${widths.totalDp()}", widths.totalDp() <= 360f)
            // ⚙ はほかのボタンと同じ決まりの幅の 1.5 倍
            val gear = MainLayout.gearWidthDp(MainLayoutTest.w(MainLayout.SETTINGS_LABEL), MainLayoutTest.PAD)
            assertEquals((MainLayoutTest.w("⚙") + MainLayoutTest.PAD) * 1.5f, gear, 1e-3f)
        }
    }

    /** 幅が足りない画面: 縮めるのはプリセット・状態・表示モードの文字だけ。識別名と ⚙ の幅は変わらない（fixedDp に入っている） */
    @Test
    fun shortNameAndGearAreNeverShrunk() {
        fun widths(short: String) = MainLayout.topBarWidths(
            presetDp = MainLayoutTest.w("カスタム1"), shortDp = MainLayoutTest.w(short), statusDp = MainLayoutTest.w("NO FIX"),
            displayDp = MainLayoutTest.w("N-UP"), gearDp = MainLayoutTest.w("⚙"), buttonPadDp = MainLayoutTest.PAD,
        )
        val w = widths("全角四字")
        // 縮める文字はプリセット・状態・表示モードの文字の和だけ
        assertEquals(MainLayoutTest.w("カスタム1") + MainLayoutTest.w("NO FIX") + MainLayoutTest.w("N-UP"), w.scaledTextDp, 1e-3f)
        // 識別名の文字を長くすると、縮めない幅が同じだけ増える
        assertEquals(MainLayoutTest.w("全角四字") - MainLayoutTest.w("AB"), w.fixedDp - widths("AB").fixedDp, 1e-3f)
        // 幅 300dp: 縮むが、縮めた全体は 300dp に収まる（倍率の下限より上のとき）
        val s = TopBarFit.textScale(300f, w.scaledTextDp, w.fixedDp)
        assertTrue(s < 1f && s > TopBarFit.MIN_SCALE)
        assertEquals(300f, w.totalDp(s), 1e-3f)
    }

    /**
     * 20261216-D04: 記録のボタン。記号の幅は縮める文字に、余白と枠・すき間は縮めない幅に入る。時間は、並べて入るときだけ出す
     */
    @Test
    fun recordButtonTimeOnlyWhenItFits() {
        fun widths(recDp: Float) = MainLayout.topBarWidths(
            presetDp = MainLayoutTest.w("カスタム1"), shortDp = MainLayoutTest.w("全角四字"), statusDp = MainLayoutTest.w("NO FIX"),
            displayDp = MainLayoutTest.w("N-UP"), gearDp = MainLayoutTest.w("⚙"), buttonPadDp = MainLayoutTest.PAD, recDp = recDp,
        )
        val none = widths(0f)
        val rec = widths(MainLayoutTest.w("●"))
        assertEquals(none.scaledTextDp + MainLayoutTest.w("●"), rec.scaledTextDp, 1e-3f)
        assertEquals(none.fixedDp + MainLayoutTest.PAD + io.github.eightbrows.navhud.core.Tuning.TOP_BAR_GAP_DP, rec.fixedDp, 1e-3f)
        // 時間は、画面で測った幅で並べて入るときだけ（すき間は 3 つ）
        assertTrue(MainLayout.recTimeFits(360f, 100f, 60f, 60f, 100f, 6f))
        assertTrue(MainLayout.recTimeFits(338f, 100f, 60f, 60f, 100f, 6f))
        assertTrue(!MainLayout.recTimeFits(337f, 100f, 60f, 60f, 100f, 6f))
    }
}

/** 倍率 scale のときの上部バーの全部の幅 */
private fun MainLayout.TopBarWidths.totalDp(scale: Float = 1f) = scaledTextDp * scale + fixedDp
