package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.markText
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.AglNegative
import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.SettingsFilter
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.SettingsSectionId
import io.github.eightbrows.navhud.core.settings.SettingsTag
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.tagsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 高度のテープの文字の大きさ（目盛り・印）・テープの外の矢印・印の書き方（数字 → 名前 → 三角）（20261212-D10） */
class AltTapeTextTest {

    private val m = HudMetrics()
    private val rect = HudRect(0f, 0f, 720f, 1280f)
    private val f = Fix(timeMs = 1_800_000_000_000L, lat = TestGeo.lat(0.0), lon = TestGeo.lon(0.0), speedMps = 10f, bearingDeg = 90f, horizAccM = 4f, mslAltM = 500.0)
    private val sizes = NavSettings.ALT_TEXT_CHOICES_PCT

    private fun state(
        alt: Double, agl: Double? = null, wp: Double? = null, span: Int = 500, vsMps: Double = 0.0, label: Int = 130, mark: Int = 100,
        neg: AglNegative = AglNegative.ZERO, cfg: (AltTapeConfig) -> AltTapeConfig = { it },
    ) = NavState(
        fix = f, noFix = false, rangeM = 1000.0, altM = alt, aglM = agl, verticalSpeedMpm = vsMps * 60,
        settings = NavSettings(altLabelPct = label, altMarkPct = mark, aglNegative = neg).editPreset { it.copy(altTape = cfg(TestSettings.ALT_TAPE_CAR_BEFORE_D11.copy(on = true))) },
        altTape = AltTapeState(span, agl?.let { alt - it }, wp),
    )

    private fun draw(st: NavState, reserved: HudInsets = HudInsets()) = HudSceneBuilder.build(st, rect, m, reserved, emptyList()).altTape!!
    private fun lh(sp: Float) = HudSceneBuilder.lineHeight(sp, m)
    private fun AltTapeDraw.mark(k: AltMarkKind) = marks.single { it.kind == k }

    // ---- 設定 ----

    @Test
    fun settingsDefaultsChoicesAndSaving() {
        val d = NavSettings()
        assertEquals(130, d.altLabelPct)
        assertEquals(100, d.altMarkPct)
        assertEquals(listOf(80, 90, 100, 110, 120, 130, 140, 150), sizes)
        assertEquals(NavSettings.PREDICT_TEXT_CHOICES_PCT, sizes)
        // 保存: 変えた所だけ。初期値なら書かない
        val s = d.copy(altLabelPct = 150, altMarkPct = 80)
        val enc = SettingsCodec.encode(s)
        assertEquals("150", enc["altLabelPct"])
        assertEquals("80", enc["altMarkPct"])
        assertEquals(s, SettingsCodec.decode(enc))
        assertNull(SettingsCodec.encode(d)["altLabelPct"])
        assertNull(SettingsCodec.encode(d)["altMarkPct"])
        assertEquals(setOf("altLabelPct", "altMarkPct"), SettingsCodec.commonChanges(s).toSet())
        // 前の版の保存（値なし）・選べない値は初期値
        val old = SettingsCodec.decode(mapOf("settingsFormat" to "2"))
        assertEquals(130 to 100, old.altLabelPct to old.altMarkPct)
        val bad = SettingsCodec.decode(mapOf("settingsFormat" to "2", "altLabelPct" to "125", "altMarkPct" to "x"))
        assertEquals(130 to 100, bad.altLabelPct to bad.altMarkPct)
    }

    @Test
    fun settingsTagsVersionAndPlace() {
        for (k in listOf(SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE)) {
            assertEquals(setOf(SettingsTag.LOOK, SettingsTag.ALT), SettingsFilter.tagsOf(k))
            assertEquals("20261212-D10", SettingsFilter.INTRODUCED[k])
            assertTrue(k in SettingsOutline.SECTIONS.single { it.id == SettingsSectionId.ALT }.common)
            assertTrue(k in SettingsFilter.newItems("20261212-D09"))
            assertFalse(k in SettingsFilter.newItems("20261212-D10"))
        }
        assertEquals(setOf(SettingKey.ALT_LABEL_SIZE), SettingsFilter.changedItems(NavSettings(altLabelPct = 100), LanguageMode.SYSTEM, false))
        assertEquals(setOf(SettingKey.ALT_MARK_SIZE), SettingsFilter.changedItems(NavSettings(altMarkPct = 110), LanguageMode.SYSTEM, false))
    }

    /** 目盛り・印の文字の大きさだけが変わり、中央の枠（今の高度）は変わらない */
    @Test
    fun sizesDoNotTouchTheCenterBox() {
        val base = draw(state(500.0, 80.0, 560.0))
        assertEquals(Tuning.ALT_TAPE_LABEL_SP * 1.3f, base.labelSp, 0.001f)
        assertEquals(Tuning.ALT_TAPE_MARK_SP, base.markSp, 0.001f)
        for (l in sizes) for (k in sizes) {
            val d = draw(state(500.0, 80.0, 560.0, label = l, mark = k))
            assertEquals(Tuning.ALT_TAPE_LABEL_SP * l / 100f, d.labelSp, 0.001f)
            assertEquals(Tuning.ALT_TAPE_MARK_SP * k / 100f, d.markSp, 0.001f)
            assertEquals(base.box, d.box)
            assertEquals(base.frame, d.frame)
            assertEquals(base.ticks.map { it.y }, d.ticks.map { it.y })
            assertEquals(base.arrow, d.arrow)
            assertEquals(base.vsBar, d.vsBar)
            assertEquals(base.wpMark, d.wpMark)
        }
    }

    // ---- 印の文字 ----

    @Test
    fun markTextIsNumberNameArrow() {
        val d = draw(state(500.0, 80.0, 410.0))
        assertEquals("80 AGL ▶", AltTapeBuilder.markText(d.mark(AltMarkKind.AGL)))
        assertEquals("410 WP ▶", AltTapeBuilder.markText(d.mark(AltMarkKind.WP)))
        assertEquals(AltMarkParts("80", "AGL", "▶"), AltTapeBuilder.markParts(d.mark(AltMarkKind.AGL)))
        // 数字のない SEA（下の端を越えたので ▼。高度 100 ならテープの中で ▶）
        assertEquals("SEA ▼", AltTapeBuilder.markText(d.mark(AltMarkKind.SEA)))
        val sea = draw(state(100.0)).mark(AltMarkKind.SEA)
        assertEquals("SEA ▶", AltTapeBuilder.markText(sea))
        assertNull(AltTapeBuilder.markParts(sea).number)
        // マイナス
        assertEquals("-29 AGL ▶", AltTapeBuilder.markText(draw(state(500.0, -29.0, neg = AglNegative.SHOW)).mark(AltMarkKind.AGL)))
        assertEquals("-12 WP ▶", AltTapeBuilder.markText(draw(state(100.0, wp = -12.0)).mark(AltMarkKind.WP)))
        // 端を越えた三角
        assertEquals("1410 WP ▲", AltTapeBuilder.markText(draw(state(500.0, wp = 1410.0)).mark(AltMarkKind.WP)))
    }

    /** 三角の右の縁はテープの左の縁、名前の始まりと数字の右の縁は決まった所（数字の桁数・名前の長さによらない） */
    @Test
    fun markColumnsLineUp() {
        val w = 7f  // 等幅の 1 文字
        val k = AltTapeBuilder.markColumns(right = 700f, nameW = 3 * w, arrowW = 9f, spaceW = w)
        assertEquals(700f, k.arrowRight, 0f)
        assertEquals(700f - 9f - w - 3 * w, k.nameLeft, 0.001f)
        assertEquals(k.nameLeft - w, k.numberRight, 0.001f)
        // 名前（3 文字まで）は三角にかからない
        for (kind in AltMarkKind.entries) assertTrue(k.nameLeft + kind.name.length * w <= k.arrowRight - 9f)
        // 印はどれも同じ右の縁（テープの左の縁）から置く
        val d = draw(state(500.0, 80.0, 1410.0))
        assertTrue(d.marks.all { it.right == d.frame.left })
    }

    // ---- 重ならない ----

    /**
     * 大きさの組み合わせ（20261213-D01 から、いちばん小さい・初期値・いちばん大きいの 3 × 3。前は 4 × 8）で:
     * 印どうし・印と中央の枠・印と目盛りの数字・目盛りの数字どうし・数字と枠が重ならない
     */
    @Test
    fun nothingOverlapsAtAnySize() {
        // 操作列と数値の欄のある画面（テープの高さ 300 px ほど）と、画面いっぱい
        for (reserved in listOf(HudInsets(), HudInsets(top = 300f, right = 60f, bottom = 200f, rightSpan = 620f..1080f))) {
            for (l in listOf(80, 130, 150)) for (k in listOf(80, 100, 150)) for (span in listOf(100, 500, 2000)) {
                for (alt in listOf(0.0, 3.0, 45.0, 410.0, 1250.0)) for (agl in listOf(null, 0.0, 2.0, 25.0, 300.0)) for (wp in listOf(alt - 60, alt - 1, alt + 1, alt + 30, alt + 900)) {
                    val d = draw(state(alt, agl, wp, span, label = l, mark = k), reserved)
                    val h = lh(d.markSp)
                    val lhh = lh(d.labelSp) / 2
                    val at = "label $l mark $k span $span alt $alt agl $agl wp $wp"
                    for (i in d.marks.indices) for (j in i + 1 until d.marks.size) assertTrue(at, abs(d.marks[i].y - d.marks[j].y) >= h - 0.02f)
                    val box = d.box!!.rect
                    for (e in d.marks) assertTrue(at, e.y + h / 2 <= box.top + 0.02f || e.y - h / 2 >= box.bottom - 0.02f)
                    // 間の数字（20261214-D01）は小さい文字の高さで見る
                    fun hh(t: AltTick) = if (t.kind == AltTickKind.MID) lh(d.labelSp * Tuning.ALT_TAPE_MID_LABEL_SCALE) / 2 else lhh
                    val labels = d.ticks.filter { it.label != null }
                    for (t in labels) {
                        assertTrue(at, d.marks.none { abs(it.y - t.labelY) < h / 2 + hh(t) - 0.02f })
                        assertTrue(at, t.labelY + hh(t) <= box.top + 0.02f || t.labelY - hh(t) >= box.bottom - 0.02f)
                        assertTrue(at, labels.none { it !== t && abs(it.labelY - t.labelY) < hh(it) + hh(t) - 0.02f })
                    }
                }
            }
        }
    }

    /** 押し出す所と 1 行の高さは印の文字の大きさに合わせる。端の印は、大きくした分だけテープの中へ（100% のときより外へ張り出さない） */
    @Test
    fun pushAndShiftFollowTheMarkSize() {
        val lh100 = lh(Tuning.ALT_TAPE_MARK_SP)
        for (k in sizes) {
            val h = lh(Tuning.ALT_TAPE_MARK_SP * k / 100f)
            // 枠のすぐ下に WP（1 m 下）・その 1 行下に AGL（3 m 下）
            val near = draw(state(410.0, 3.0, 409.0, mark = k))
            val box = near.box!!.rect
            assertEquals(box.bottom + h / 2, near.mark(AltMarkKind.WP).y, 0.02f)
            assertEquals(near.mark(AltMarkKind.WP).y + h, near.mark(AltMarkKind.AGL).y, 0.02f)
            assertTrue(near.mark(AltMarkKind.WP).pushed && near.mark(AltMarkKind.WP).arrow == AltMarkArrow.RIGHT)
            // 下の端: 下から SEA・AGL・WP を 1 行ずつ。外の縁は 100% のときより外へ出ない
            val low = draw(state(1250.0, 930.0, 300.0, span = 100, mark = k))
            val sea = low.mark(AltMarkKind.SEA)
            val pad = ((h - lh100) / 2).coerceAtLeast(0f)
            assertEquals(low.frame.bottom - pad, sea.y, 0.02f)
            assertTrue(sea.y + h / 2 <= low.frame.bottom + lh100 / 2 + 0.02f)
            assertEquals(sea.y - h, low.mark(AltMarkKind.AGL).y, 0.02f)
            assertEquals(sea.y - 2 * h, low.mark(AltMarkKind.WP).y, 0.02f)
            assertTrue(low.marks.all { it.arrow == AltMarkArrow.DOWN })
            val up = draw(state(300.0, wp = 1410.0, span = 100, mark = k)).mark(AltMarkKind.WP)
            assertEquals(low.frame.top + pad, up.y, 0.02f)
        }
    }

    // ---- 矢印 ----

    /** 矢印はテープの左の外側（V/S のバーの左）の縦の線。目盛りの数字は矢印の左。印より奥に描く */
    @Test
    fun arrowIsOutsideTheTapeAndBehindTheMarks() {
        val half = Tuning.ALT_TAPE_ARROW_HEAD_DP * AltTapeBuilder.ARROW_HEAD_HALF
        for (vs in listOf(4.0, -4.0)) {
            val d = draw(state(500.0, 80.0, 560.0, vsMps = vs))
            val a = d.arrow!!
            assertTrue(a.x + half < d.vsBar!!.left && d.vsBar.right < d.frame.left)
            assertTrue(d.labelRight < a.x - half)
            // 中央の枠の縁から、10 秒あとの高度まで（40 m ÷ 500 m × 高さ）
            val box = d.box!!.rect
            assertEquals(if (vs > 0) box.top else box.bottom, a.fromY, 0.01f)
            assertEquals(d.frame.centerY - (vs * 10 * d.frame.height / 500).toFloat(), a.toY, 0.02f)
            assertTrue(a.x > box.left && a.x < box.right)
        }
        // テープの端で止める
        val up = draw(state(500.0, vsMps = 100.0))
        assertEquals(up.frame.top, up.arrow!!.toY, 0.01f)
        // 数字は、矢印が出ていない（V/S 0）ときも同じ所。部品が OFF なら V/S のバーのすぐ左
        assertEquals(up.labelRight, draw(state(500.0)).labelRight, 0f)
        assertNull(draw(state(500.0)).arrow)
        assertTrue(draw(state(500.0, cfg = { it.copy(arrow = false) })).labelRight > up.labelRight)
        // 描く順: 矢印 → 中央の枠 → 印
        val order = AltTapeLayer.entries
        assertTrue(order.indexOf(AltTapeLayer.ARROW) < order.indexOf(AltTapeLayer.MARKS))
        assertTrue(order.indexOf(AltTapeLayer.ARROW) < order.indexOf(AltTapeLayer.BOX))
        assertEquals(AltTapeLayer.MARKS, order.last())
        // 印と矢印が重なる所があってもよい（印は消さない）
        assertNotNull(draw(state(500.0, 20.0, vsMps = -4.0)).mark(AltMarkKind.AGL))
    }

    /** 地図の文字を置かない所（テープと V/S のバー・中央の枠）は、文字の大きさ・矢印によらず前と同じ（テープのほかは変えない） */
    @Test
    fun keepOutIsUnchanged() {
        val a = AltTapeBuilder.keepOut(draw(state(500.0, 80.0, 560.0, vsMps = 4.0)), 1f)
        val b = AltTapeBuilder.keepOut(draw(state(500.0, 80.0, 560.0, label = 150, mark = 150, cfg = { it.copy(arrow = false) })), 1f)
        assertEquals(a, b)
        val frame = draw(state(500.0)).frame
        assertEquals(frame.left - Tuning.ALT_TAPE_VS_BAR_GAP_DP - Tuning.ALT_TAPE_VS_BAR_DP, a[0].left, 0.01f)
    }
}
