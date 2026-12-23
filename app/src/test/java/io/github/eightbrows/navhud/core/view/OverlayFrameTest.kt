package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.EarlierScreen
import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地図に表示を重ねたときの枠: 矢印と文字の枠（TargetFrame）、矢印を出す条件、数値の表示・ボタン類に重なる WP の名前。
 * 寸法はエミュレータで測った値（LIVE）: 描画の枠 720×1239 px、上 211 px（上部バー 68 px・数値 143 px）、
 * 右の操作列 102 px（回避枠の縦中央 y 470..776）、下 204 px（WP 列 68 px・プロファイル・ナビゲーションバー）。描画の寸法は密度 1。
 */
class OverlayFrameTest {

    private val rect = EarlierScreen.RECT
    private val reserved = EarlierScreen.LIVE
    private val m = HudMetrics()
    private val lat0 = TestGeo.LAT0
    private val lon0 = TestGeo.LON0

    // 数値の表示（上部バーの下 68..211 px）と、ボタン類（上部バー・操作列・WP 列）
    private val bands = listOf(68f..211f)
    private val buttons = listOf(
        HudRect(0f, 0f, 720f, 68f),
        HudRect(618f, 470f, 720f, 776f),
        HudRect(0f, 1035f, 720f, 1103f),
    )

    private fun state(wps: List<Waypoint>, next: Int, rangeM: Double, mode: DisplayMode = DisplayMode.ARC) =
        stateAt(wps, next, mode, rangeM = rangeM)

    private fun build(s: NavState) = HudSceneBuilder.build(s, rect, m, reserved, bands, buttons)

    @Test
    fun targetFrameHasANotchOnlyBesideTheColumn() {
        val f = HudSceneBuilder.targetFrame(rect, reserved)
        // 上は数値の下端、左・下は描画の枠
        assertEquals(HudRect(0f, 211f, 720f, 1239f), f.outer)
        // 操作列の高さの範囲（470..776）では右は 618 まで、それより上・下では画面の右端まで
        assertFalse(f.contains(P(650f, 600f)))
        assertTrue(f.contains(P(600f, 600f)))
        assertTrue(f.contains(P(650f, 300f)))
        assertTrue(f.contains(P(650f, 1100f)))
        // 数値の下は枠の外
        assertFalse(f.contains(P(300f, 150f)))
    }

    @Test
    fun arrowAndTextFramesStillAvoidTheButtonColumns() {
        // 今の画面の REPLAY: 左の列の右端 136、右の操作列の左端 600（y 744..1104）
        val r = MeasuredScreen.RECT
        val m2 = HudMetrics().scaled(MeasuredScreen.DENSITY)
        val notch = HudRect(600f, 744f, 720f, 1104f)
        assertEquals(TargetFrame(HudRect(136f, 252f, 720f, 1232f), notch), HudSceneBuilder.targetFrame(r, MeasuredScreen.REPLAY))
        assertEquals(TargetFrame(HudRect(136f, 252f, 720f, 1104f), notch), HudSceneBuilder.textFrame(r, MeasuredScreen.REPLAY))
        assertEquals(HudRect(180f, 296f, 676f, 1060f), HudSceneBuilder.arrowFrame(r, MeasuredScreen.REPLAY, m2).outer)
        // 西 140m・東 140m の WP（R1 100m。North Up で x 119・601）は、自動縮尺では「入る」が、左の列の裏・右の操作列の裏なので矢印も出す
        val s = NavSettings(displayMode = DisplayMode.NORTH_UP)
        val vp = HudViewport(r, m2, MeasuredScreen.REPLAY)
        // 右の操作列は自機（y 678）より下なので、東は少し南へ
        for ((e, n) in listOf(-140.0 to 0.0, 143.0 to -60.0)) {
            assertTrue(vp.fits(200.0, EN(e, n), 0.0, s))
            val st = stateAt(listOf(Waypoint("A", TestGeo.lat(n), TestGeo.lon(e))), 0, DisplayMode.NORTH_UP, rangeM = 200.0)
            assertEquals(1, HudSceneBuilder.build(st, r, m2, MeasuredScreen.REPLAY, listOf(MeasuredScreen.NUMBER_BAND)).arrows.size)
        }
    }

    @Test
    fun rayHitsTheColumnEdgeOrTheScreenEdge() {
        val f = HudSceneBuilder.targetFrame(rect, reserved)
        // 操作列の高さから真右 → 操作列の左端
        val right = f.rayHit(P(360f, 600f), 90.0)
        assertEquals(618f, right.x, 1e-3f)
        assertEquals(600f, right.y, 1e-3f)
        // 自機の高さ（1011）は操作列より下 → 画面の右端
        assertEquals(720f, f.rayHit(P(360f, 1011f), 90.0).x, 1e-3f)
        // 右下 45° → 操作列の範囲（〜776）の下を通るので、画面の右端（または下端）まで届く
        assertTrue(f.rayHit(P(360f, 600f), 135.0).x > 618f)
        // 真上 → 数値の下端
        assertEquals(211f, f.rayHit(P(360f, 600f), 0.0).y, 1e-3f)
    }

    @Test
    fun nextWaypointUnderTheNumbersGetsAnArrowAndNoName() {
        // 縮尺 200m（1 m = 1.8 px）。自機は (360, 1011)（WP 列の上端 1035 から 24）。
        // 北 400m の WP は y = 291 … 数値（〜211）の下端より下で見えている → 印だけ
        val visible = build(state(listOf(wpAt("A", 400.0)), 0, 200.0))
        assertTrue(visible.arrows.isEmpty())
        assertEquals(1, visible.wpMarks.size)
        // 北 450m は y = 201（数値の下）→ 矢印を出す。印も描くが、名前は数値の表示に重なるので出さない
        val hidden = build(state(listOf(wpAt("A", 450.0)), 0, 200.0))
        assertEquals(1, hidden.arrows.size)
        assertEquals(211f + m.edgeInset, hidden.arrows.single().at.y, 1e-3f)
        assertNull(hidden.wpMarks.single().nameAt)
    }

    @Test
    fun nextWaypointUnderTheColumnGetsAnArrow() {
        // 東 155.6m・北 228.3m の WP は (640, 600) … 操作列の下 → 矢印を出す（印も描く、名前は操作列に重なるので出さない）
        val s = build(state(listOf(wpAt("C", 228.3, 155.6)), 0, 200.0))
        assertEquals(1, s.arrows.size)
        assertTrue(s.arrows.single().at.x <= 618f - m.edgeInset + 1e-3f)
        assertNull(s.wpMarks.single().nameAt)
    }

    @Test
    fun nextWaypointNearTheLeftEdgeIsOnlyAMark() {
        // 西 190m（x = 18、画面の縁から 22 以内だが見えている）→ 印だけで矢印なし
        val s = build(state(listOf(wpAt("W", 0.0, -190.0)), 0, 200.0))
        assertTrue(s.arrows.isEmpty())
        assertEquals(1, s.wpMarks.size)
    }

    @Test
    fun nextWaypointUnderTheBottomOverlaysIsOnlyAMark() {
        // 南 60m（y = 1119、プロファイルの下。矢印の枠の中）→ 下に重ねた表示の下も見えている扱いで、矢印は出さない。
        // 次の WP の文字（印の上 y = 1101）は WP 列に重なるが、消さずに WP 列の上（見える範囲）に寄せて出す
        // （ほかの WP の名前は出さない）
        val s = build(state(listOf(wpAt("S", -60.0)), 0, 200.0))
        assertTrue(s.arrows.isEmpty())
        val mark = s.wpMarks.single()
        val box = HudSceneBuilder.wpTextBox(mark.lines, mark.nameAt!!, m)
        assertEquals(rect.bottom - reserved.bottom, box.c.y + box.hh, 1e-2f)
        // ボタン類を渡さなければ名前を出す
        val plain = HudSceneBuilder.build(state(listOf(wpAt("S", -60.0)), 0, 200.0), rect, m, reserved, bands)
        assertNotNull(plain.wpMarks.single().nameAt)
    }

    @Test
    fun namesOverTheNumbersAndButtonsAreHidden() {
        // 到達済みの WP（北 450m、印は y = 201、名前は y = 183 … 数値の範囲）: 印は描くが名前は出さない
        val wps = listOf(wpAt("R", 450.0, reached = true), wpAt("N", 300.0))
        val s = build(state(wps, 1, 200.0))
        assertNull(s.wpMarks.single { it.name == "R" }.nameAt)
        // 数値の範囲を渡さなければ名前を出す
        val plain = HudSceneBuilder.build(state(wps, 1, 200.0), rect, m, reserved)
        assertNotNull(plain.wpMarks.single { it.name == "R" }.nameAt)
        // 操作列に重なる名前（到達済みの WP を (640, 600) に）も出さない
        val col = listOf(wpAt("R", 228.3, 155.6, reached = true), wpAt("N", 300.0))
        assertNull(build(state(col, 1, 200.0)).wpMarks.single { it.name == "R" }.nameAt)
        assertNotNull(HudSceneBuilder.build(state(col, 1, 200.0), rect, m, reserved, bands).wpMarks.single { it.name == "R" }.nameAt)
    }

    @Test
    fun centersAreTheScreenCenterHorizontally() {
        // North Up: 中心は (360, 回避枠の縦中央 (211 + 1035) / 2 = 623)。PAN も同じ点
        val nu = build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0, DisplayMode.NORTH_UP))
        assertEquals(P(360f, 623f), nu.ownShip!!.at)
        val pan = build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0).copy(pan = PanView(lat0, lon0, 0.0)))
        assertEquals(360f, pan.ownShip!!.at.x, 1e-3f)
        assertEquals(623f, pan.ownShip.at.y, 1e-3f)
    }

    @Test
    fun northUpScaleRingReachesTheScreenEdge() {
        // 縮尺の距離環の半径 = min(画面の幅の半分 360, 回避枠の高さの半分 412) − 8 = 352。操作列とは重なってよい
        val nu = build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0, DisplayMode.NORTH_UP))
        assertTrue(nu.arcs.any { kotlin.math.abs(it.radius - 352f) < 1e-2f })
        // 方位サークルは1つ外側の距離環（528 px）。E の文字はその内側（x = 360 + 528 − 目盛り − 間隔 = 860、画面の外で切れる）
        assertEquals(360f + 528f - m.tickMajor - m.labelGap, nu.labels.single { it.text == "E" }.at.x, 1e-2f)
    }

    @Test
    fun arcRubberLineReachesTheTopEdge() {
        // ラバーラインは自機 (360, 1011) から描画の枠の上端 (360, 0) まで（上部バー・数値の下も）。
        // 上部の三角は今のまま、回避枠の上端（211）から目盛り・文字の分だけ下
        val s = build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0))
        val rubber = s.segments.single { it.ink == Ink.OWNSHIP }
        assertEquals(P(360f, 1011f), rubber.a)
        assertEquals(P(360f, 0f), rubber.b)
        assertEquals(211f + m.tickMajor + m.labelGap * 2 + 4, s.pointers.single().tip.y, 1e-3f)
    }

    @Test
    fun northUpCompassLabelsOverTheNumbersAreHidden() {
        // 方位サークルは 528 px（縮尺 1km の 1.5 倍）。N の文字は y = 623 − 528 + 28 = 123、33 は (110, 190) … 数値の範囲（68..211）
        val s = build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0, DisplayMode.NORTH_UP))
        assertTrue(s.labels.none { it.text == "N" || it.text == "33" || it.text == "3" })
        // 目盛りの線は 36 本とも描く
        assertEquals(36, s.segments.count { it.ink == Ink.SCALE })
        // 数値・ボタン類を渡さなければ文字を出す
        val plain = HudSceneBuilder.build(state(listOf(wpAt("A", 100.0)), 0, 1_000.0, DisplayMode.NORTH_UP), rect, m, reserved)
        assertTrue(plain.labels.any { it.text == "N" })
        // S（y = 1123）は WP 列（〜1103）より下のプロファイルの範囲なので出す
        assertTrue(s.labels.any { it.text == "S" })
    }

    @Test
    fun overlappingNamesKeepOnlyTheNextWaypoint() {
        // 次の WP（北 300m）と、その先の WP（北 310m・東 5m）は 1km の段で 4 px ほどしか離れず、名前が重なる:
        // 次の WP の名前だけ出し、もう一方は印と線だけ
        val s = build(state(listOf(wpAt("NEXT", 300.0), wpAt("AFTER", 310.0, 5.0)), 0, 1_000.0))
        assertNotNull(s.wpMarks.single { it.name == "NEXT" }.nameAt)
        assertNull(s.wpMarks.single { it.name == "AFTER" }.nameAt)
        assertEquals(2, s.wpMarks.size)
        // 並びが逆（次の WP がルートの後ろ）でも、次の WP の名前を残す
        val r = build(state(listOf(wpAt("BEFORE", 310.0, 5.0, reached = true), wpAt("NEXT", 300.0)), 1, 1_000.0))
        assertNotNull(r.wpMarks.single { it.name == "NEXT" }.nameAt)
        assertNull(r.wpMarks.single { it.name == "BEFORE" }.nameAt)
    }
}
