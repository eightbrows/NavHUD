package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.view.MainLayout.TrackControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import io.github.eightbrows.navhud.core.Tuning
import org.junit.Test

/** メイン画面のボタンの置き場所（20261108-D02）: 上部バー・左の列・地図の操作を受け付けない所・WP ボタン列。 */
class MainLayoutTest {

    companion object {
        /** 移動のプリセットの名前（values-ja・values の strings.xml と同じ） */
        val JA = listOf("自動車", "歩行", "カスタム1", "カスタム2", "カスタム3")
        val EN = listOf("Car", "Walk", "Custom 1", "Custom 2", "Custom 3")

        /** ボタンの内側の左右の余白 10dp × 0.6、枠と丸めの分 3dp（MainScreen と同じ見積もり） */
        const val PAD = 10f * 0.6f * 2 + 3f

        /** 13sp の文字の幅の見積もり [dp]: 半角（等幅）は 0.6em、日本語の文字は 1em */
        fun w(s: String): Float = s.sumOf { (if (it.code < 0x2000) 0.6 else 1.0) * 13.0 }.toFloat()
    }

    // ---- 上部バー ----

    @Test
    fun topBarIsPresetNoFixDisplayAndSettings() {
        // 左に今のプリセット（20261121-D05）・設定ファイルの識別名（20261209-D05）・（まん中）NO FIX・表示モード・⚙。
        // 20261121-D01 でコンパスを外し、左の HDG ○○ をなくした。WP・⇄・FILE も上部バーにない
        assertEquals(listOf("自動車", "自分", "NO FIX", "ARC", "⚙"), MainLayout.topBarLabels(DisplayMode.ARC, "自動車", "自分"))
        assertEquals(listOf("Walk", "Mine", "NO FIX", "N-UP", "⚙"), MainLayout.topBarLabels(DisplayMode.NORTH_UP, "Walk", "Mine"))
        for (d in DisplayMode.entries) {
            val labels = MainLayout.topBarLabels(d, "Car", "Mine")
            assertTrue(labels.none { it == "WP" || it.startsWith("⇄") || it == "FILE" || it.startsWith("HDG") })
        }
        assertEquals("N-UP", MainLayout.LONGEST_DISPLAY)
        // 倍率の見積もりは、いちばん幅の大きいプリセットの名前で
        assertEquals("カスタム1", MainLayout.longestBy(JA, ::w))
        assertEquals("Custom 1", MainLayout.longestBy(EN, ::w))
    }

    /**
     * 幅 360dp の画面（日本語・英語）: いちばん長いプリセットの名前と全角 4 文字の識別名（20261209-D05）でも文字を縮めずに入り、
     * NO FIX は左のプリセット・識別名と右のボタンにかからない（20261121-D05）。左が長いときは、まん中から右へ寄る
     */
    @Test
    fun topBarFitsIn360dpWithoutShrinking() {
        for (names in listOf(JA, EN)) {
            for (preset in names) for (short in listOf("全角四字", "自分", "Mine", "ABCD")) {
                val longest = MainLayout.longestBy(names, ::w)
                val widestShort = MainLayout.longestBy(listOf(MainLayout.SHORT_NAME_REFERENCE, short), ::w)
                // 倍率はいちばん長い名前で見積もる（MainScreen と同じ）
                val labels = MainLayout.topBarLabels(DisplayMode.NORTH_UP, longest, widestShort)
                val textDp = labels.sumOf { w(it).toDouble() }.toFloat()
                val fixedDp = labels.size * PAD + 2f * 2 + 4f * (labels.size - 1) + 8f * 2
                assertEquals(preset, 1f, TopBarFit.textScale(360f, textDp, fixedDp), 0f)
                // 置き方: 左右の余白 8dp を除いた 344dp の中で
                val barW = 360f - 8f * 2
                val left = w(preset) + PAD + 4f + w(short) + PAD
                val right = w(MainLayout.LONGEST_DISPLAY) + PAD + 4f + w(MainLayout.SETTINGS_LABEL) + PAD
                val center = w(MainLayout.NO_FIX_LABEL) + PAD + 2f * 2
                val x = MainLayout.centerStart(barW, left, barW - right, center, 4f)
                // 左右にかからない。左右に余裕があれば上部バーのまん中
                assertTrue("$preset $short", x >= left + 4f - 0.01f)
                assertTrue("$preset $short", x + center <= barW - right - 4f + 0.01f)
                if (left + 4f <= (barW - center) / 2) assertEquals(barW / 2, x + center / 2, 0.01f)
            }
        }
    }

    /** 幅の足りない画面（280dp）: TopBarFit で文字を全部同じ倍率で縮め、縮めた幅で NO FIX はまだ左右にかからない */
    @Test
    fun topBarShrinksOnNarrowScreens() {
        val labels = MainLayout.topBarLabels(DisplayMode.NORTH_UP, MainLayout.longestBy(JA, ::w), MainLayout.SHORT_NAME_REFERENCE)
        val textDp = labels.sumOf { w(it).toDouble() }.toFloat()
        val fixedDp = labels.size * PAD + 2f * 2 + 4f * (labels.size - 1) + 8f * 2
        val avail = 280f
        val s = TopBarFit.textScale(avail, textDp, fixedDp)
        assertTrue(s < 1f && s >= TopBarFit.MIN_SCALE)
        val barW = avail - 8f * 2
        val left = w(labels[0]) * s + PAD + 4f + w(labels[1]) * s + PAD
        val right = w(MainLayout.LONGEST_DISPLAY) * s + PAD + 4f + w(MainLayout.SETTINGS_LABEL) * s + PAD
        val center = w(MainLayout.NO_FIX_LABEL) * s + PAD + 2f * 2
        val x = MainLayout.centerStart(barW, left, barW - right, center, 4f)
        assertTrue(x >= left + 4f - 0.01f)
        assertTrue(x + center <= barW - right - 4f + 0.01f)
    }

    @Test
    fun noFixMovesBetweenTheButtonsWhenTheMiddleIsTaken() {
        // まん中に置くと左のボタンにかかる → 左のボタンの右（すき間 4）から
        assertEquals(124f, MainLayout.centerStart(barW = 300f, leftEnd = 120f, rightStart = 260f, itemW = 70f, gap = 4f), 0f)
        // 右のボタンにかかる → 右のボタンの左に寄せる
        assertEquals(106f, MainLayout.centerStart(barW = 300f, leftEnd = 40f, rightStart = 180f, itemW = 70f, gap = 4f), 0f)
        // 間が足りない（縮めても入らない画面）→ 間のまん中
        assertEquals(100f, MainLayout.centerStart(barW = 300f, leftEnd = 120f, rightStart = 150f, itemW = 70f, gap = 4f), 0f)
    }

    // ---- 左の列（軌跡の操作） ----

    @Test
    fun trackColumnOrder() {
        // 20261211-D02: LIVE でも FILE を出す（WP の操作を FILE の WP タブに移したので）。前は ⇄ だけ
        assertEquals(listOf(TrackControl.SOURCE, TrackControl.FILE), MainLayout.trackControls(SourceKind.LIVE))
        assertEquals(
            listOf(
                TrackControl.SOURCE, TrackControl.FILE, TrackControl.SEEK, TrackControl.PLAY,
                TrackControl.FASTER, TrackControl.SPEED, TrackControl.SLOWER,
            ),
            MainLayout.trackControls(SourceKind.REPLAY),
        )
        // スライダーで残りの高さを使うのは REPLAY だけ（WP ボタン列の上まで）
        assertFalse(MainLayout.trackColumnFillsHeight(SourceKind.LIVE))
        assertTrue(MainLayout.trackColumnFillsHeight(SourceKind.REPLAY))
        // FILE は ⇄ のすぐ下、再生の操作は前のまま（スライダー・▶・＋・×N・−）
        val r = MainLayout.trackControls(SourceKind.REPLAY)
        assertEquals(r.indexOf(TrackControl.SOURCE) + 1, r.indexOf(TrackControl.FILE))
    }

    // ---- 地図の操作を受け付けない所 ----

    @Test
    fun mapGesturesAreNotAcceptedOnTheColumns() {
        // 幅 720px・数値の下端 280px・WP ボタン列の上端 1150px。左の列 x 16〜136、右の操作列 x 600〜720・y 560〜920
        val side = HudRect(600f, 560f, 720f, 920f)
        // REPLAY: 左の列は WP ボタン列の上まで
        val replay = MainLayout.gestures(720f, 280f, 1150f, HudRect(16f, 280f, 136f, 1150f), side)
        assertFalse(replay.accepts(70f, 300f)) // ⇄
        assertFalse(replay.accepts(70f, 600f)) // スライダー
        assertFalse(replay.accepts(70f, 1140f)) // −
        assertFalse(replay.accepts(650f, 700f)) // 右の操作列
        assertTrue(replay.accepts(360f, 700f)) // 地図のまん中
        assertTrue(replay.accepts(140f, 700f)) // 左の列のすぐ右
        assertTrue(replay.accepts(650f, 1000f)) // 右の操作列の下
        // 上部バー・数値の欄・WP ボタン列の上では、地図の操作はしない
        assertFalse(replay.accepts(360f, 100f))
        assertFalse(replay.accepts(360f, 1200f))
        // LIVE: 左の列は ⇄ だけ（数値の下の 1 つ）。その下は地図
        val live = MainLayout.gestures(720f, 280f, 1150f, HudRect(16f, 280f, 136f, 380f), side)
        assertFalse(live.accepts(70f, 330f))
        assertTrue(live.accepts(70f, 600f))
    }

    // ---- 読み込みの知らせ ----

    @Test
    fun noticeAvoidsTheTrackColumnAndTheRangeButtons() {
        val side = HudRect(600f, 560f, 720f, 920f)
        // 1 行（高さ 60）なら、右の操作列より下に収まる → 画面の右端まで
        assertEquals(704f, MainLayout.noticeRight(left = 152f, width = 704f, bottom = 1134f, sideColumn = side) { 60f }, 0f)
        // 長くて折り返し、右の操作列の高さまで届く → 右の操作列の左まで
        assertEquals(600f, MainLayout.noticeRight(left = 152f, width = 704f, bottom = 1134f, sideColumn = side) { 300f }, 0f)
        // 折り返しの幅は「左の列の右から右端まで」で見積もる
        var asked = 0f
        MainLayout.noticeRight(left = 152f, width = 704f, bottom = 1134f, sideColumn = side) { asked = it; 10f }
        assertEquals(552f, asked, 0f)
    }

    // ---- WP ボタン列 ----

    @Test
    fun wpStripIsAlwaysShown() {
        // 20261211-D02: 左端の「WP」はなくした（WP の操作は FILE の WP タブ）。WP リストがないときは空の列
        assertEquals(emptyList<WpStripLayout.Item>(), WpStripLayout.items(0))
        assertEquals(
            listOf(WpStripLayout.Item.Wp(0), WpStripLayout.Item.Wp(1), WpStripLayout.Item.Wp(2)),
            WpStripLayout.items(3),
        )
    }

    // ---- 20261209-D06 ----

    /**
     * 左の列の左端: ナビゲーションバー（tappableElement）と切り欠き（displayCutout）の左の大きい方 + 8dp。
     * 「戻る」ジェスチャーの範囲は使わない（ジェスチャーの端末でも 3 ボタンの端末と同じく左端から 8dp）
     */
    @Test
    fun trackColumnLeftIgnoresTheBackGestureArea() {
        val m = io.github.eightbrows.navhud.core.Tuning.REPLAY_COLUMN_EDGE_MARGIN_DP
        assertEquals(8f, m, 0f)
        // ジェスチャー（縦）: 「戻る」の範囲は左 30dp だが、tappableElement・displayCutout は 0 → 8dp（前は 30 + 8 = 38dp）
        assertEquals(8f, MainLayout.trackColumnLeft(tappableLeft = 0f, cutoutLeft = 0f, margin = m), 0f)
        // 3 ボタン（縦）: ナビゲーションバーは下 → 8dp
        assertEquals(8f, MainLayout.trackColumnLeft(0f, 0f, m), 0f)
        // 3 ボタン（横で左にナビゲーションバー 48dp）
        assertEquals(56f, MainLayout.trackColumnLeft(48f, 0f, m), 0f)
        // 切り欠きが左 48dp（ジェスチャー・3 ボタンとも）
        assertEquals(56f, MainLayout.trackColumnLeft(0f, 48f, m), 0f)
        // 両方あれば大きい方
        assertEquals(88f, MainLayout.trackColumnLeft(48f, 80f, m), 0f)
        assertEquals(88f, MainLayout.trackColumnLeft(80f, 48f, m), 0f)
    }

    /** スライダーで「戻る」を止める範囲: 200dp 以下なら全部、長ければつまみを中心に 200dp（スライダーの中に収める） */
    @Test
    fun seekExclusionStaysWithin200dp() {
        assertEquals(200f, io.github.eightbrows.navhud.core.Tuning.SEEK_GESTURE_EXCLUSION_MAX_DP, 0f)
        assertEquals(0f..150f, MainLayout.seekExclusion(0f, 150f, 40f, 200f))
        assertEquals(0f..200f, MainLayout.seekExclusion(0f, 200f, 40f, 200f))
        // 長いスライダー（400dp）: つまみが中ほど → つまみを中心に
        assertEquals(100f..300f, MainLayout.seekExclusion(0f, 400f, 200f, 200f))
        // つまみが端 → スライダーの中に収める
        assertEquals(0f..200f, MainLayout.seekExclusion(0f, 400f, 13f, 200f))
        assertEquals(200f..400f, MainLayout.seekExclusion(0f, 400f, 387f, 200f))
        for (y in listOf(0f, 50f, 199f, 333f, 400f)) {
            val r = MainLayout.seekExclusion(0f, 400f, y, 200f)
            assertEquals(200f, r.endInclusive - r.start, 1e-3f)
            assertTrue(y.coerceIn(100f, 300f) in r)
        }
    }

    /** 位置の状態の枠（FIX / WEAK / NO FIX）は、左と右の間で右に寄せる（表示モードのすぐ左）。入らなければ間のまん中 */
    @Test
    fun statusIsRightAligned() {
        assertEquals("NO FIX", MainLayout.NO_FIX_LABEL)
        // 左 0..150、右 260..344、枠 50、すき間 4 → 260 − 4 − 50 = 206
        assertEquals(206f, MainLayout.statusStart(150f, 260f, 50f, 4f), 0f)
        // ちょうど
        assertEquals(154f, MainLayout.statusStart(150f, 208f, 50f, 4f), 0f)
        // 入らない: 間のまん中
        assertEquals((154f + 146f) / 2, MainLayout.statusStart(150f, 200f, 50f, 4f), 0f)
    }

    // ---- 高度の表示と右の操作列（20261211-D01） ----

    @Test
    fun altTapeAndSideColumnOn360dpPortrait() {
        // 360dp × 740dp の縦の画面（px = dp）: 上部バー 0〜36、数値の欄 36〜200、WP ボタン列から下 600〜740、左の列は左端から 8dp
        val w = 360f
        val rect = HudRect(0f, 0f, w, 740f)
        val reserved = HudInsets(top = 200f, right = Tuning.SIDE_COLUMN_WIDTH_DP, bottom = 140f)
        val bands = listOf(36f..200f)
        val group = Tuning.SIDE_BUTTON_DP * 3 + Tuning.SIDE_BUTTON_GAP_DP * 2 + Tuning.SIDE_COLUMN_PADDING_V_DP * 2
        // 20261211-D02 から右下（WP ボタン列のすぐ上）。PAN 中の「現在地」の分も入れて見る
        val span = MainLayout.sideColumnSpan(600f, group, Tuning.SIDE_BUTTON_DP + Tuning.SIDE_BUTTON_GAP_DP, pan = true)
        val sideTop = span.start
        val sideBottom = span.endInclusive
        val trackLeft = MainLayout.trackColumnLeft(0f, 0f, Tuning.REPLAY_COLUMN_EDGE_MARGIN_DP)
        val track = HudRect(trackLeft, 200f, trackLeft + Tuning.SIDE_COLUMN_WIDTH_DP, 600f)
        val topBar = HudRect(0f, 0f, w, 36f)
        val numbers = HudRect(0f, 36f, w, 200f)
        val strip = HudRect(0f, 600f, w, 740f)
        fun overlaps(a: HudRect, b: HudRect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

        // OFF: 操作列は右端（前と同じ）
        val off = MainLayout.sideColumn(w, Tuning.SIDE_COLUMN_WIDTH_DP, sideTop, sideBottom)
        assertEquals(w, off.right, 0f)

        // ON: テープは画面の右端、操作列は中央の枠の左（ボタンの大きさは同じ）
        val frame = AltTapeBuilder.frame(rect, reserved, bands, 1f)!!
        val on = MainLayout.sideColumn(w, Tuning.SIDE_COLUMN_WIDTH_DP, sideTop, sideBottom, AltTapeBuilder.columnShiftPx(1f))
        assertEquals(Tuning.SIDE_COLUMN_WIDTH_DP, on.width, 0f)
        assertEquals(w - Tuning.ALT_TAPE_EDGE_GAP_DP, frame.right, 0.01f)
        val box = HudRect(frame.right - Tuning.ALT_TAPE_BOX_WIDTH_DP, frame.centerY - 15f, frame.right, frame.centerY + 15f)
        val vsLeft = frame.left - Tuning.ALT_TAPE_VS_BAR_GAP_DP - Tuning.ALT_TAPE_VS_BAR_DP
        val tapeStrip = HudRect(vsLeft, frame.top, frame.right, frame.bottom)
        for (r in listOf(tapeStrip, box, on)) {
            for (other in listOf(topBar, numbers, strip, track)) assertFalse("$r $other", overlaps(r, other))
        }
        assertFalse(overlaps(on, box))
        assertFalse(overlaps(on, tapeStrip))
        assertTrue(on.left > track.right)
        // 4 桁までの目盛りのラベル（12sp の見積もり）は、操作列の高さでも操作列にかからない
        val hw = HudSceneBuilder.textBlockBox(listOf("1000"), P(0f, 0f), Tuning.ALT_TAPE_LABEL_SP, HudMetrics()).hw
        assertTrue(AltTapeBuilder.labelRight(frame, 1f) - 2 * hw > on.right)
    }

    /**
     * 20261211-D02: 右の操作列は右下（WP ボタン列のすぐ上）。並び・大きさは同じ。高度の表示の ON / OFF・PAN の有無・LIVE / REPLAY で、
     * WP ボタン列・左の列・数値の欄・上部バー・高度のテープ（テープと V/S のバー・中央の枠）と重ならない
     */
    @Test
    fun sideColumnAtTheBottomRight() {
        val w = 360f
        val rect = HudRect(0f, 0f, w, 740f)
        val stripTop = 600f
        val reserved = HudInsets(top = 200f, right = Tuning.SIDE_COLUMN_WIDTH_DP, bottom = 740f - stripTop)
        val bands = listOf(36f..200f)
        val group = Tuning.SIDE_BUTTON_DP * 3 + Tuning.SIDE_BUTTON_GAP_DP * 2 + Tuning.SIDE_COLUMN_PADDING_V_DP * 2
        val extra = Tuning.SIDE_BUTTON_DP + Tuning.SIDE_BUTTON_GAP_DP
        val topBar = HudRect(0f, 0f, w, 36f)
        val numbers = HudRect(0f, 36f, w, 200f)
        val strip = HudRect(0f, stripTop, w, 740f)
        val trackLeft = MainLayout.trackColumnLeft(0f, 0f, Tuning.REPLAY_COLUMN_EDGE_MARGIN_DP)
        // LIVE は ⇄ と FILE（2 つ）、REPLAY は WP ボタン列の上まで
        val liveTrack = HudRect(trackLeft, 200f, trackLeft + Tuning.SIDE_COLUMN_WIDTH_DP, 200f + 2 * Tuning.TRACK_BUTTON_HEIGHT_DP + Tuning.SIDE_BUTTON_GAP_DP + 2 * Tuning.SIDE_COLUMN_PADDING_V_DP)
        val replayTrack = HudRect(trackLeft, 200f, trackLeft + Tuning.SIDE_COLUMN_WIDTH_DP, stripTop)
        fun overlaps(a: HudRect, b: HudRect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        val frame = AltTapeBuilder.frame(rect, reserved, bands, 1f)!!
        val box = HudRect(frame.right - Tuning.ALT_TAPE_BOX_WIDTH_DP, frame.centerY - 15f, frame.right, frame.centerY + 15f)
        val tapeStrip = HudRect(frame.left - Tuning.ALT_TAPE_VS_BAR_GAP_DP - Tuning.ALT_TAPE_VS_BAR_DP, frame.top, frame.right, frame.bottom)
        for (pan in listOf(false, true)) for (tapeOn in listOf(false, true)) {
            val span = MainLayout.sideColumnSpan(stripTop, group, extra, pan)
            // 下の端は WP ボタン列の上端。上の端は組の高さ（PAN は「現在地」の分さらに上）
            assertEquals(stripTop, span.endInclusive, 0f)
            assertEquals(stripTop - group - if (pan) extra else 0f, span.start, 0.01f)
            val side = MainLayout.sideColumn(w, Tuning.SIDE_COLUMN_WIDTH_DP, span.start, span.endInclusive, if (tapeOn) AltTapeBuilder.columnShiftPx(1f) else 0f)
            assertEquals(Tuning.SIDE_COLUMN_WIDTH_DP, side.width, 0f)
            assertEquals(if (tapeOn) w - AltTapeBuilder.columnShiftPx(1f) else w, side.right, 0.01f)
            for (other in listOf(topBar, numbers, strip, liveTrack, replayTrack)) assertFalse("$pan $tapeOn $side $other", overlaps(side, other))
            if (tapeOn) {
                assertFalse(overlaps(side, tapeStrip))
                assertFalse(overlaps(side, box))
            }
            // ボタン（上下の余白の内側）は WP ボタン列から余白の分だけ離れる
            assertTrue(side.bottom - Tuning.SIDE_COLUMN_PADDING_V_DP < strip.top)
        }
        // テープは 20261211-D02 から幅 10dp
        assertEquals(10f, frame.width, 0.01f)
    }
}
