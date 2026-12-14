package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class HudSceneBuilderTest {

    private val rect = HudRect(0f, 0f, 720f, 900f)
    private val m = HudMetrics()
    private val lat0 = TestGeo.LAT0
    private val lon0 = TestGeo.LON0

    private fun state(
        headingDeg: Float? = 0f,
        wps: List<Waypoint> = emptyList(),
        next: Int? = null,
        mode: DisplayMode = DisplayMode.ARC,
        noFix: Boolean = false,
    ) = stateAt(wps, next, mode, headingDeg, noFix = noFix)

    private fun build(s: NavState) = HudSceneBuilder.build(s, rect, m)

    private fun assertP(expected: P, actual: P, tol: Float = 1e-3f) {
        assertEquals("x", expected.x, actual.x, tol)
        assertEquals("y", expected.y, actual.y, tol)
    }

    @Test
    fun arcOwnShipAtBottomCenterAndRingsTouchEdges() {
        val scene = build(state())
        assertEquals(P(360f, 900f - m.arcOriginFromBottom), scene.ownShip!!.at)
        assertEquals(0f, scene.ownShip.angleDeg)
        // 2km の距離環の半径 = 画面幅の半分
        assertTrue(scene.arcs.any { kotlin.math.abs(it.radius - 360f) < 1e-3 })
        // 全周の環（後ろ側も。下に重ねた表示の下も地図として見えるため）
        assertTrue(scene.arcs.all { it.startDeg == 0f && it.sweepDeg == 360f })
    }

    @Test
    fun arcCompassLabelsSitOnFrameEdge() {
        // 機首 000: N は上端の中央、E は右端、W は左端、S（後方）は下端の中央（WP 列などの下にかかってよい）
        val labels = build(state(headingDeg = 0f)).labels.associateBy { it.text }
        val gap = m.tickMajor + m.labelGap
        assertP(P(360f, gap), labels.getValue("N").at)
        assertP(P(720f - gap, 876f), labels.getValue("E").at)
        assertP(P(gap, 876f), labels.getValue("W").at)
        assertP(P(360f, 900f - gap), labels.getValue("S").at)
    }

    @Test
    fun arcCompassLabelsRotateWithHeading() {
        // 機首 090: E が上端の中央、N は左端、S は右端、W は下端
        val labels = build(state(headingDeg = 90f)).labels.associateBy { it.text }
        val gap = m.tickMajor + m.labelGap
        assertEquals(360f, labels.getValue("E").at.x, 1e-3f)
        assertEquals(gap, labels.getValue("E").at.y, 1e-3f)
        assertEquals(gap, labels.getValue("N").at.x, 1e-3f)
        assertEquals(720f - gap, labels.getValue("S").at.x, 1e-3f)
        assertEquals(900f - gap, labels.getValue("W").at.y, 1e-3f)
    }

    @Test
    fun arcTicksAreOnTheFrameNotOnARing() {
        // 目盛りの外側の端はすべて表示枠の縁にある（同心円に沿わない）
        val o = P(360f, 876f)
        val ticks = build(state(headingDeg = 30f)).segments.filter { it.ink == Ink.SCALE }
        assertEquals(36, ticks.size) // 1周分（自機の後ろ側も）を 10° ごと
        for (t in ticks) {
            val e = 1e-2f
            val onEdge = abs(t.a.x) < e || abs(t.a.x - 720f) < e || abs(t.a.y) < e || abs(t.a.y - 900f) < e
            assertTrue("tick $t", onEdge)
        }
        val dists = ticks.map { hypot(it.a.x - o.x, it.a.y - o.y) }.toSet()
        assertTrue(dists.size > 5)
    }

    @Test
    fun bearingLinesEvery30Degrees() {
        val lines = build(state(headingDeg = 0f)).segments.filter { it.ink == Ink.BEARING_LINE }
        assertEquals(12, lines.size) // 1周分を 30° ごと（後ろ側も）
        assertTrue(lines.all { it.a == P(360f, 876f) })
    }

    @Test
    fun northWaypointBecomesLeftEdgeArrowWhenHeadingEast() {
        // 機首 090 で北 5km の WP → 左端の矢印
        val scene = build(state(headingDeg = 90f, wps = listOf(wpAt("WP1", 5_000.0)), next = 0))
        assertTrue(scene.wpMarks.isEmpty())
        val arrow = scene.arrows.single()
        // 自機（360, 876）から真左の線が縁に当たる点（三角は描かないので、方位目盛りの「N」があってもずらさない）
        assertP(P(m.edgeInset, 876f), arrow.at)
        assertEquals(Ink.ACTIVE, arrow.ink)
        // 3行: 距離・名前・方位（自機から WP への方位。北 = 000°）
        assertEquals(listOf("", "5.00 km", "WP1", "000°"), arrow.lines)
        // 文字は矢印より内側
        assertTrue(arrow.textAt.x > arrow.at.x)
    }

    @Test
    fun nearbyWaypointIsDrawnOnScreen() {
        // 機首 000 で北 1km → 自機の真上、1km 環の上
        val scene = build(state(headingDeg = 0f, wps = listOf(wpAt("WP1", 1_000.0)), next = 0))
        val mark = scene.wpMarks.single()
        assertEquals(360f, mark.at.x, 0.5f)
        assertEquals(876f - 180f, mark.at.y, 0.5f)
        assertEquals(Ink.ACTIVE, mark.ink)
        assertTrue(scene.arrows.isEmpty())
        // 自機から次の WP への線（マゼンタ）
        val active = scene.segments.single { it.ink == Ink.ACTIVE }
        assertEquals(P(360f, 876f), active.a)
        assertEquals(mark.at, active.b)
    }

    @Test
    fun routeStyles() {
        val wps = listOf(
            wpAt("A", 300.0, reached = true),
            wpAt("B", 600.0),
            wpAt("C", 900.0, enabled = false),
            wpAt("D", 1_200.0),
        )
        val scene = build(state(wps = wps, next = 1))
        val route = scene.segments.filter { it.ink in setOf(Ink.WP, Ink.WP_DISABLED, Ink.WP_REACHED) }
        assertEquals(3, route.size)
        assertEquals(Ink.WP_REACHED, route[0].ink) // A → B（A は直前に到達した WP なので薄く）
        assertEquals(Ink.WP_DISABLED, route[1].ink)
        assertTrue(route[1].dashed)
        assertEquals(Ink.WP_DISABLED, route[2].ink)
        val inks = scene.wpMarks.associate { it.name to it.ink }
        assertEquals(Ink.WP_REACHED, inks["A"])
        assertEquals(Ink.ACTIVE, inks["B"])
        assertEquals(Ink.WP_DISABLED, inks["C"])
        assertEquals(Ink.WP, inks["D"])
        assertTrue(scene.wpMarks.single { it.name == "C" }.dashed)
        // 到達済みへの区間は実線（細かい破線にしない）
        assertFalse(route[0].dashed || route[0].fineDash)
    }

    /** 20261214-D01: まだ到達していない WP どうしの線は、WP の色の細かい破線（無効 WP の破線・次の WP への長い破線とは別） */
    @Test
    fun routeBetweenUnreachedWaypointsIsFineDashed() {
        val wps = listOf(wpAt("A", 300.0), wpAt("B", 600.0), wpAt("C", 900.0))
        val scene = build(state(wps = wps, next = 0))
        val route = scene.segments.filter { it.ink == Ink.WP }
        assertEquals(2, route.size)
        assertTrue(route.all { it.fineDash && !it.dashed && !it.bold && !it.longDash })
        // 自機から次の WP への線は前のまま（太い長い破線）
        val toNext = scene.segments.single { it.ink == Ink.ACTIVE }
        assertTrue(toNext.bold && toNext.longDash && !toNext.fineDash)
    }

    @Test
    fun offScreenArrowsOnlyForEnabledUnreached() {
        val wps = listOf(
            wpAt("A", 20_000.0, reached = true),
            wpAt("B", 20_000.0, enabled = false),
            wpAt("C", -20_000.0),
        )
        val scene = build(state(headingDeg = 0f, wps = wps, next = 2))
        val arrow = scene.arrows.single()
        assertEquals("C", arrow.lines[2])
        // 真後ろ → 下端
        assertP(P(360f, 900f - m.edgeInset), arrow.at)
    }

    @Test
    fun northUpCompassCardOnTheRingOutsideTheScale() {
        val scene = build(state(headingDeg = 45f, mode = DisplayMode.NORTH_UP))
        val o = P(360f, 450f)
        assertEquals(o, scene.ownShip!!.at)
        assertEquals(45f, scene.ownShip.angleDeg)
        // 縮尺の距離環の半径 = min(画面の幅の半分 360, 高さの半分 450) − 余白。方位サークルはその1つ外側（3km = 528 px）
        val outer = 360f - m.northUpEdgeMargin
        val card = outer * 1.5f
        // 全周の距離環（1km, 2km）。縮尺（2km = 352 px）の外も、描画の枠の四隅（576 px）に届くまで同じ間隔で描く（3km）
        assertEquals(3, scene.arcs.size)
        assertTrue(scene.arcs.all { it.sweepDeg == 360f })
        assertTrue(scene.arcs.any { abs(it.radius - outer) < 1e-3f })
        assertEquals(outer * 1.5f, scene.arcs.maxOf { it.radius }, 1e-3f)
        // 目盛りは 36 本、すべて方位サークルの内側（円から内側へ 長い目盛り 16 / 短い目盛り 8）。画面からはみ出す分は切れてよい
        val ticks = scene.segments.filter { it.ink == Ink.SCALE }
        assertEquals(36, ticks.size)
        for (t in ticks) {
            assertEquals(card, hypot(t.a.x - o.x, t.a.y - o.y), 1e-2f)
            assertTrue(hypot(t.b.x - o.x, t.b.y - o.y) in (card - m.tickMajor - 1e-2f)..(card - m.tickMinor + 1e-2f))
        }
        // N は真上、長い目盛りの内側（y = 450 − 528 + 28 = −50 で画面の外）
        val n = scene.labels.single { it.text == "N" }
        assertEquals(360f, n.at.x, 1e-3f)
        assertEquals(450f - card + m.tickMajor + m.labelGap, n.at.y, 1e-2f)
        // ラバーラインは描画の枠の端まで（機首 045 → 右端 (720, 90)）。機首方位の三角は縮尺の距離環の上のまま
        val rubber = scene.segments.single { it.ink == Ink.OWNSHIP }
        assertP(P(720f, 90f), rubber.b, 1e-2f)
        assertEquals(outer, hypot(scene.pointers.single().tip.x - o.x, scene.pointers.single().tip.y - o.y), 1e-2f)
    }

    @Test
    fun noHeadingUsesNorthUpInArcAndRoundOwnShip() {
        val scene = build(state(headingDeg = null))
        assertNull(scene.ownShip!!.angleDeg)
        assertEquals(360f, scene.labels.single { it.text == "N" }.at.x, 1e-3f)
        // ラバーラインは引かない
        assertTrue(scene.segments.none { it.ink == Ink.OWNSHIP })
    }

    @Test
    fun noFixMakesPositionDependentPartsGray() {
        val scene = build(state(wps = listOf(wpAt("WP1", 1_000.0)), next = 0, noFix = true))
        assertEquals(Ink.STALE, scene.ownShip!!.ink)
        assertEquals(Ink.STALE, scene.wpMarks.single().ink)
        assertTrue(scene.segments.none { it.ink == Ink.ACTIVE || it.ink == Ink.OWNSHIP })
        // 目盛りはそのまま
        assertTrue(scene.segments.any { it.ink == Ink.SCALE })
    }

    @Test
    fun arrowsStayInsideReservedBands() {
        // 左にボタン列（84px）、下にリプレイ操作（46px）がある
        val reserved = HudInsets(left = 84f, bottom = 46f)
        fun arrow(w: Waypoint) = HudSceneBuilder.build(state(headingDeg = 90f, wps = listOf(w), next = 0), rect, m, reserved).arrows.single()
        // 機首 090 で北 → 左端。ボタン列の内側
        assertEquals(84f + m.edgeInset, arrow(wpAt("N", 5_000.0)).at.x, 1e-3f)
        // 機首 090 で南 → 右端（下の帯は関係ない）
        assertEquals(720f - m.edgeInset, arrow(wpAt("S", -5_000.0)).at.x, 1e-3f)
        // 真後ろ → 下端。矢印の枠の下端は下に重ねた表示の上端（900 − 46 = 854）。自機（854 − 24）のすぐ下だが、
        // 文字は自機の記号に重ねない
        val behind = HudSceneBuilder.build(state(headingDeg = 0f, wps = listOf(wpAt("B", -5_000.0)), next = 0), rect, m, reserved)
        val b = behind.arrows.single()
        assertP(P(360f, 854f - m.edgeInset), b.at)
        assertFalse(HudSceneBuilder.Box(behind.ownShip!!.at, m.ownShipClear, m.ownShipClear).overlaps(HudSceneBuilder.arrowTextBox(b.lines, b.textAt, m)))
    }

    @Test
    fun arrowTextIsInsideAndDoesNotOverlap() {
        // ほぼ同じ方向の画面外の WP 3つ: 矢印は次の WP（AAA）の分だけ
        val wps = listOf(wpAt("AAA", 5_000.0, 5_000.0), wpAt("BBB", 6_000.0, 6_100.0), wpAt("CCC", 7_000.0, 7_000.0))
        val arrows = build(state(headingDeg = 0f, wps = wps, next = 0)).arrows
        assertEquals(1, arrows.size)
        assertEquals("AAA", arrows.single().lines[2])
        val frame = rect.inset(m.edgeInset)
        for (a in arrows) {
            // 文字の塊（3行）は枠の内側
            val b = HudSceneBuilder.arrowTextBox(a.lines, a.textAt, m)
            assertTrue(a.text, b.c.x - b.hw >= frame.left - 1e-3f && b.c.x + b.hw <= frame.right + 1e-3f)
            assertTrue(a.text, b.c.y - b.hh >= frame.top - 1e-3f && b.c.y + b.hh <= frame.bottom + 1e-3f)
            // 文字は矢印より自機側（自機は下にある）
            assertTrue(a.text, a.textAt.y > a.at.y)
        }
        for (i in arrows.indices) for (j in i + 1 until arrows.size) {
            val a = arrows[i]
            val b = arrows[j]
            assertFalse("${a.text} / ${b.text}", HudSceneBuilder.arrowTextBox(a.lines, a.textAt, m).overlaps(HudSceneBuilder.arrowTextBox(b.lines, b.textAt, m)))
        }
    }

    @Test
    fun visibleWaypointsAreNextNPlusLastReached() {
        val r = { n: String -> wpAt(n, 100.0, reached = true) }
        val u = { n: String -> wpAt(n, 100.0) }
        val wps = listOf(r("A"), r("B"), u("C"), u("D"), u("E"), u("F"))
        assertEquals(listOf(1, 2, 3, 4), HudSceneBuilder.visibleWaypoints(wps, 2, 3))
        assertEquals(listOf(1, 2), HudSceneBuilder.visibleWaypoints(wps, 2, 1))
        // 端を越えない
        assertEquals(listOf(1, 2, 3, 4, 5), HudSceneBuilder.visibleWaypoints(wps, 2, 10))
        // まだどれも到達していない
        assertEquals(listOf(0, 1, 2), HudSceneBuilder.visibleWaypoints(wps.map { it.copy(reached = false) }, 0, 3))
        // 全部到達したら、最後に到達した WP だけ
        assertEquals(listOf(5), HudSceneBuilder.visibleWaypoints(wps.map { it.copy(reached = true) }, null, 3))
        // 直前の WP が無効なら、その前の到達済みを探す
        val withDisabled = listOf(r("A"), wpAt("B", 100.0, enabled = false), u("C"))
        assertEquals(listOf(0, 2), HudSceneBuilder.visibleWaypoints(withDisabled, 2, 1))
        // 数えるのは目標（有効かつ未到達）だけ。間の無効 WP は数えずに描き、最後の目標の後ろの無効 WP は描かない
        val gap = listOf(u("C"), wpAt("X", 100.0, enabled = false), u("D"), wpAt("Y", 100.0, enabled = false), u("E"))
        assertEquals(listOf(0, 1, 2), HudSceneBuilder.visibleWaypoints(gap, 0, 2))
        assertEquals(listOf(0), HudSceneBuilder.visibleWaypoints(gap, 0, 1))
    }

    @Test
    fun sceneDrawsOnlyVisibleWaypoints() {
        val wps = listOf(
            wpAt("A", 100.0, reached = true), wpAt("B", 200.0, reached = true),
            wpAt("C", 300.0), wpAt("D", 400.0), wpAt("E", 500.0), wpAt("F", 600.0),
        )
        val s = state(wps = wps, next = 2).let { it.copy(settings = it.settings.copy(hudWpCount = 3)) }
        val scene = build(s)
        assertEquals(listOf("B", "C", "D", "E"), scene.wpMarks.map { it.name })
        assertEquals(Ink.WP_REACHED, scene.wpMarks.first().ink)
        // 線も描く範囲だけ（B→C, C→D, D→E）
        assertEquals(3, scene.segments.count { it.ink in setOf(Ink.WP, Ink.WP_REACHED, Ink.WP_DISABLED) })
    }

    @Test
    fun noFixNoWaypoints() {
        val s = state(wps = listOf(wpAt("WP1", 1_000.0)), next = 0).copy(fix = null)
        val scene = build(s)
        assertTrue(scene.wpMarks.isEmpty())
        assertTrue(scene.arrows.isEmpty())
    }

    @Test
    fun ringLabelsAreSmallAndUseK() {
        // 2km 縮尺: 1km ごとの距離環。文字は 1k / 2k で、方位目盛りより小さく薄い
        val rings = build(state()).labels.filter { it.small }
        assertTrue(rings.map { it.text }.containsAll(listOf("1k", "2k")))
        assertTrue(rings.all { it.ink == Ink.RING_LABEL })
        assertTrue(build(state()).labels.filter { !it.small }.all { it.ink == Ink.SCALE })
    }

    @Test
    fun waypointNameAvoidsOwnShip() {
        val own = P(360f, 900f - m.arcOriginFromBottom)
        val ownBox = HudSceneBuilder.Box(own, m.ownShipClear, m.ownShipClear)
        // 離れた WP: 名前は印の上
        assertEquals(P(360f, 100f - m.wpNameOffset), HudSceneBuilder.placeWpLines(listOf("A"), P(360f, 100f), ownBox, m))
        // 自機のすぐ下の WP: 上に置くと自機に重なるので下
        val below = P(360f, own.y + 20f)
        assertEquals(P(360f, below.y + m.wpNameOffset), HudSceneBuilder.placeWpLines(listOf("A"), below, ownBox, m))
        // 自機とほぼ同じ位置（到達直後の WP）: 名前は描かない
        assertNull(HudSceneBuilder.placeWpLines(listOf("峠の入口"), P(own.x + 2f, own.y + 3f), ownBox, m))

        // シーン全体: 到達済みの WP が自機の 10m 後ろにあっても、名前は自機に重ならない
        val scene = build(state(wps = listOf(wpAt("峠の入口", -10.0, reached = true), wpAt("B", 5_000.0)), next = 1))
        val mark = scene.wpMarks.single { it.name == "峠の入口" }
        assertNull(mark.nameAt)
    }

    @Test
    fun arrowTextAvoidsCompassLabelsAndOwnShip() {
        // 西・東・後方・真上に遠い WP を1つずつ次の WP にする（画面外の矢印は次の WP の分だけ）:
        // 文字は方位目盛りの文字（W など）・自機・上部の三角と重ならない
        val wps = listOf(
            wpAt("ダム", 200.0, -9_000.0),
            wpAt("道の駅", -9_000.0, 300.0),
            wpAt("終点", -3_000.0, -20_000.0),
            wpAt("東", -100.0, 9_000.0),
            // 真上の遠い WP: 文字は上部の三角（機首方位の印）にも重ならない
            wpAt("北", 30_000.0, 800.0),
        )
        for (mode in DisplayMode.entries) for (next in wps.indices) {
            val scene = build(state(wps = wps, next = next, mode = mode))
            assertEquals(1, scene.arrows.size)
            // 距離環の数字（small）は避けなくてよい（§6.1）
            val obstacles = scene.labels.filter { !it.small }.map { l ->
                HudSceneBuilder.Box(l.at, HudSceneBuilder.textHalfWidth(l.text, m) * 13f / 11f + 2f, m.compassLabelHalf)
            } + HudSceneBuilder.Box(scene.ownShip!!.at, m.ownShipClear, m.ownShipClear) +
                // 上部の三角（機首方位の印）
                scene.pointers.map { HudSceneBuilder.Box(P(it.tip.x, it.tip.y + it.sizePx / 2), it.sizePx * 0.7f, it.sizePx * 0.7f) }
            val texts = scene.arrows.map { HudSceneBuilder.arrowTextBox(it.lines, it.textAt, m) }
            for ((i, t) in texts.withIndex()) {
                assertTrue("$mode ${scene.arrows[i].text}", obstacles.none { it.overlaps(t) })
                assertTrue("$mode ${scene.arrows[i].text}", texts.filterIndexed { j, _ -> j != i }.none { it.overlaps(t) })
            }
        }
    }

    @Test
    fun arcDrawsFullWidthAndAvoidsOverlays() {
        // 地図 720×690、右の操作列 102 px、下の WP ボタン列 81.6 px → 回避枠は x 0..618、y 0..608.4
        val r = HudRect(0f, 0f, 720f, 690f)
        val reserved = HudInsets(right = 102f, bottom = 81.6f)
        // 東 20km の遠い WP（画面外の矢印）
        val scene = HudSceneBuilder.build(state(headingDeg = 0f, wps = listOf(wpAt("E", 0.0, 20_000.0)), next = 0), r, m, reserved)
        // 自機は画面の横中央、回避枠の下端（WP ボタン列の上端）から 24
        val own = P(360f, 608.4f - m.arcOriginFromBottom)
        assertP(own, scene.ownShip!!.at)
        // 基準の距離環（2km）は画面の左右端に接する
        assertTrue(scene.arcs.any { abs(it.radius - 360f) < 1e-3 })
        // 方位目盛りは、上端は回避枠（情報帯の下端）、左右は画面の縁（右は操作列の下に入ってよい）
        val labels = scene.labels.associateBy { it.text }
        val gap = m.tickMajor + m.labelGap
        assertP(P(360f, gap), labels.getValue("N").at)
        assertP(P(720f - gap, own.y), labels.getValue("E").at)
        // 画面外の矢印は回避枠の内側（操作列の左）
        assertEquals(618f - m.edgeInset, scene.arrows.single().at.x, 1e-3f)
        // 高め: 84
        val high = state(headingDeg = 0f).let { it.copy(settings = it.settings.copy(ownshipPosition = io.github.eightbrows.navhud.core.settings.OwnshipPosition.HIGH)) }
        assertEquals(608.4f - m.arcOriginFromBottomHigh, HudSceneBuilder.build(high, r, m, reserved).ownShip!!.at.y, 1e-3f)
        // さらに高め: 144（60 ずつ）
        val higher = state(headingDeg = 0f).let { it.copy(settings = it.settings.copy(ownshipPosition = io.github.eightbrows.navhud.core.settings.OwnshipPosition.HIGHER)) }
        assertEquals(60f, m.arcOriginFromBottomHigher - m.arcOriginFromBottomHigh, 1e-3f)
        assertEquals(608.4f - m.arcOriginFromBottomHigher, HudSceneBuilder.build(higher, r, m, reserved).ownShip!!.at.y, 1e-3f)
    }

    @Test
    fun higherOwnshipStopsBelowTheTopMarker() {
        // 自機の記号（半高 ownShipClear）は上部の方位マーカー（三角。先端から下へ pointerSize）にかからない
        val higher = io.github.eightbrows.navhud.core.settings.OwnshipPosition.HIGHER
        val tip = HudSceneBuilder.arcMarkerTipY(0f, m)
        val highest = tip + m.pointerSize + m.ownShipClear
        // 回避枠が十分に高ければ、段のとおり（下端から 144）
        assertEquals(500f - 144f, HudSceneBuilder.arcOriginY(higher, HudRect(0f, 0f, 720f, 500f), m), 1e-3f)
        // 回避枠が低くてマーカーにかかるなら、かからない一番高い位置
        val low = HudRect(0f, 0f, 720f, highest + 100f)
        assertEquals(highest, HudSceneBuilder.arcOriginY(higher, low, m), 1e-3f)
        // シーン全体でも: 自機の記号の上端がマーカーの下端より下
        val s = state(headingDeg = 0f).let { it.copy(settings = it.settings.copy(ownshipPosition = higher)) }
        val scene = HudSceneBuilder.build(s, HudRect(0f, 0f, 720f, highest + 100f), m)
        val marker = scene.pointers.single()
        assertTrue(scene.ownShip!!.at.y - m.ownShipClear >= marker.tip.y + marker.sizePx - 1e-3f)
        // とても低い回避枠でも、標準（下端から 24）より下にはしない
        val tiny = HudRect(0f, 0f, 720f, 60f)
        assertEquals(60f - m.arcOriginFromBottom, HudSceneBuilder.arcOriginY(higher, tiny, m), 1e-3f)
        assertEquals(60f - m.arcOriginFromBottom, HudSceneBuilder.arcOriginY(io.github.eightbrows.navhud.core.settings.OwnshipPosition.STANDARD, tiny, m), 1e-3f)
    }

    @Test
    fun northUpIsCenteredOnScreenHorizontally() {
        // 回避枠は x 0..618、y 0..608.4。中心は横が画面の中央（360）、縦が回避枠の中央（304.2）
        // 方位サークル（縮尺）の半径 = min(画面の幅の半分 360, 回避枠の高さの半分 304.2) − 余白。右の操作列は見ない
        val r = HudRect(0f, 0f, 720f, 690f)
        val scene = HudSceneBuilder.build(state(mode = DisplayMode.NORTH_UP), r, m, HudInsets(right = 102f, bottom = 81.6f))
        assertP(P(360f, 304.2f), scene.ownShip!!.at)
        assertTrue(scene.arcs.any { abs(it.radius - (304.2f - m.northUpEdgeMargin)) < 1e-2 })
    }

    @Test
    fun panMovesTheViewAndFixesTheUpDirection() {
        // North Up・2km: PAN の中心は自機の北 1km。表示枠の中心 (360, 450) に置き、自機は 1km 南（1 m = 352 / 2000 = 0.176 px）
        val center = io.github.eightbrows.navhud.core.nav.PanView(TestGeo.lat(1_000.0), lon0, 0.0)
        val s = state(headingDeg = 0f, mode = DisplayMode.NORTH_UP, wps = listOf(wpAt("A", 1_500.0)), next = 0).copy(pan = center)
        val scene = build(s)
        val own = scene.ownShip!!.at
        assertP(P(360f, 450f + 176f), own, 0.2f)
        // WP（北 1.5km）は中心の 500 m 北
        assertP(P(360f, 450f - 88f), scene.wpMarks.single().at, 0.2f)
        // 自機から次の WP への線は自機から
        assertP(own, scene.segments.single { it.ink == Ink.ACTIVE }.a)
        // 距離環は自機を中心に全周。方位目盛りは表示枠の縁（中心から見た方向）。ラバーライン・三角はなし
        assertTrue(scene.arcs.all { it.center == own && it.sweepDeg == 360f })
        val gap = m.tickMajor + m.labelGap
        assertP(P(360f, gap), scene.labels.single { it.text == "N" }.at)
        assertTrue(scene.pointers.isEmpty())

        // ARC で東向きに固定した PAN: 機首が 180 になっても、自機の記号は PAN の上（090）から見て 90° 右
        val arcPan = state(headingDeg = 180f, wps = listOf(wpAt("A", 1_500.0)), next = 0)
            .copy(pan = io.github.eightbrows.navhud.core.nav.PanView(lat0, lon0, 90.0))
        val arcScene = build(arcPan)
        assertEquals(90f, arcScene.ownShip!!.angleDeg!!, 1e-3f)
        assertP(P(360f, 450f), arcScene.ownShip.at, 0.2f)
        // 北の WP は画面の左
        assertTrue(arcScene.wpMarks.single().at.x < 360f)
    }

    @Test
    fun panWithoutFixDrawsNoOwnShip() {
        val s = state().copy(fix = null, pan = io.github.eightbrows.navhud.core.nav.PanView(lat0, lon0, 0.0))
        assertNull(build(s).ownShip)
    }

    @Test
    fun ringLabelsSitAtFourPlacesOnEachRing() {
        // 距離環の数字（§6.1）: 各距離環の、中心から見て画面の左上・右上・左下・右下（315°・45°・225°・135°）。
        // 外なら距離環に沿って画面の中へ（RingLabelPlacement）。
        // 角度は画面が基準で、ARC（機首 030）・North Up・PAN で同じ。文字が画面からはみ出さない枠（文字の半分だけ内側）で決める
        val pan = io.github.eightbrows.navhud.core.nav.PanView(TestGeo.lat(-2_400.0), TestGeo.lon(2_400.0), 0.0)
        for (s in listOf(
            state(headingDeg = 30f),
            state(mode = DisplayMode.NORTH_UP),
            state(headingDeg = 0f, mode = DisplayMode.NORTH_UP).copy(pan = pan),
        )) {
            val scene = build(s)
            val c = scene.arcs.first().center
            val sp = Tuning.RING_LABEL_SP * s.settings.ringLabelScalePct / 100f
            val expected = scene.arcs.map { it.radius }.sorted().flatMap { r ->
                val text = scene.labels.firstOrNull { it.small && abs(HudGeometry.dist(it.at, c) - r) < 0.5f }?.text ?: return@flatMap emptyList()
                val box = HudSceneBuilder.textBlockBox(listOf(text), P(0f, 0f), sp, m)
                RingLabelPlacement.anchors(c, r, HudRect(rect.left + box.hw, rect.top + box.hh, rect.right - box.hw, rect.bottom - box.hh))
            }
            val actual = scene.labels.filter { it.small }.map { it.at }
            assertEquals(expected.size, actual.size)
            for ((e, a) in expected.zip(actual)) assertP(e, a, 1e-2f)
            // どれも距離環の上にあり、文字は画面からはみ出さない
            assertTrue(actual.isNotEmpty())
            assertTrue(scene.labels.filter { it.small }.all { l ->
                val b = HudSceneBuilder.textBlockBox(listOf(l.text), l.at, sp, m)
                b.c.x - b.hw >= -1e-2f && b.c.x + b.hw <= 720f + 1e-2f && b.c.y - b.hh >= -1e-2f && b.c.y + b.hh <= 900f + 1e-2f
            })
        }
        // 普段の ARC（機首 000）: 一番小さい距離環（180 px）の数字は自機の左上・右上 45°
        val own = P(360f, 876f)
        val first = build(state()).labels.filter { it.small }.take(4).map { it.at }
        val d = 180f * kotlin.math.sqrt(0.5f)
        assertP(P(own.x - d, own.y - d), first[0], 1e-2f)
        assertP(P(own.x + d, own.y - d), first[1], 1e-2f)
        // 後方（左下・右下）は画面の下の外なので、距離環に沿って画面の中へ: 自機のほぼ真横、画面の下端の近く
        assertEquals(180f, HudGeometry.dist(own, first[2]), 1e-2f)
        assertEquals(180f, HudGeometry.dist(own, first[3]), 1e-2f)
        assertTrue(first[2].x < own.x - 170f && first[2].y > own.y && first[2].y < 900f)
        assertTrue(first[3].x > own.x + 170f && first[3].y > own.y && first[3].y < 900f)
        // North Up（自機が画面の中ほど）: 一番小さい距離環は、前後左右の 45° の4か所にそのまま
        val nu = build(state(mode = DisplayMode.NORTH_UP))
        val nc = nu.arcs.first().center
        val nr = nu.arcs.minOf { it.radius }
        val nd = nr * kotlin.math.sqrt(0.5f)
        val four = nu.labels.filter { it.small }.take(4).map { it.at }
        assertP(P(nc.x - nd, nc.y - nd), four[0], 1e-2f)
        assertP(P(nc.x + nd, nc.y - nd), four[1], 1e-2f)
        assertP(P(nc.x - nd, nc.y + nd), four[2], 1e-2f)
        assertP(P(nc.x + nd, nc.y + nd), four[3], 1e-2f)
    }

    @Test
    fun reachedWaypointNameIsHiddenInsteadOfMovedBelow() {
        val own = P(360f, 900f - m.arcOriginFromBottom)
        val ownBox = HudSceneBuilder.Box(own, m.ownShipClear, m.ownShipClear)
        val below = P(360f, own.y + 20f)
        // 未到達の WP は下へ、到達済みは描かない
        assertEquals(P(360f, below.y + m.wpNameOffset), HudSceneBuilder.placeWpLines(listOf("A"), below, ownBox, m))
        assertNull(HudSceneBuilder.placeWpLines(listOf("A"), below, ownBox, m, allowBelow = false))
        // PAN 中も同じ: 到達済みの WP が自機のすぐ後ろ
        val pan = io.github.eightbrows.navhud.core.nav.PanView(TestGeo.lat(500.0), lon0, 0.0)
        val s = state(headingDeg = 0f, wps = listOf(wpAt("峠", -40.0, reached = true), wpAt("B", 3_000.0)), next = 1).copy(pan = pan)
        assertNull(build(s).wpMarks.single { it.name == "峠" }.nameAt)
    }

    @Test
    fun trailsForReplayAndLive() {
        // トラック: 南 1000 m から自機の北 1000 m まで、100 m・10 秒ごと。今の Fix は自機の位置（時刻 100 秒）
        val pts = (0..20).map { io.github.eightbrows.navhud.core.nav.TrackPoint(TestGeo.lat(it * 100.0 - 1_000.0), lon0, it * 10_000L) }
        val base = state(headingDeg = 0f).let { it.copy(fix = it.fix!!.copy(timeMs = 100_000L)) }
        val replay = build(base.copy(sourceKind = io.github.eightbrows.navhud.core.nav.SourceKind.REPLAY, replayTrack = pts))
        val (all, done) = replay.trails
        assertEquals(Ink.TRACK, all.ink)
        assertEquals(21, all.points.size)
        // 再生済みは 100 秒まで（11 点）＋自機の位置。太い線
        assertEquals(Ink.TRACK_DONE, done.ink)
        assertEquals(12, done.points.size)
        assertP(replay.ownShip!!.at, done.points.last())
        assertTrue(done.widthDp > all.widthDp)
        // 1 km 南の点は自機の真下 180 px（2km 縮尺、1 m = 0.18 px）
        assertP(P(360f, 876f + 180f), all.points.first(), 0.2f)
        // LIVE: 起動してからの軌跡 ＋ 自機の位置。REPLAY のトラックは描かない
        val live = build(base.copy(sourceKind = io.github.eightbrows.navhud.core.nav.SourceKind.LIVE, replayTrack = pts, liveTrail = pts.take(5)))
        assertEquals(1, live.trails.size)
        assertEquals(6, live.trails.single().points.size)
        // 軌跡がなければ描かない
        assertTrue(build(base.copy(sourceKind = io.github.eightbrows.navhud.core.nav.SourceKind.LIVE)).trails.isEmpty())
    }

    @Test
    fun edgePointStaysOnTheLineToTheNextWaypoint() {
        // 三角をやめたので、縁の点（文字の位置の基準）は方位目盛りの文字や方位マーカーがあってもずらさず、
        // いつも自機から次の WP への線（マゼンタ）の上にある
        val wps = listOf(wpAt("W", 0.0, -20_000.0), wpAt("NW", 20_000.0, -20_000.0), wpAt("N", 30_000.0, 300.0), wpAt("NE", 20_000.0, 20_000.0), wpAt("S", -20_000.0, 500.0))
        for (mode in DisplayMode.entries) for (next in wps.indices) {
            val scene = build(state(headingDeg = 0f, wps = wps, next = next, mode = mode))
            val arrow = scene.arrows.single()
            val line = scene.segments.single { it.ink == Ink.ACTIVE }
            // 線 a→b と点の距離（外積）が 0.5 px 未満
            val dx = line.b.x - line.a.x
            val dy = line.b.y - line.a.y
            val cross = abs(dx * (arrow.at.y - line.a.y) - dy * (arrow.at.x - line.a.x)) / hypot(dx, dy)
            assertTrue("$mode ${arrow.text} $cross", cross < 0.5f)
        }
    }

    @Test
    fun arrowTextAvoidsOnScreenWaypointNames() {
        // 前方シーク後の場面に近い配置（機首 030、縮尺 5km）。道の駅（2.55km・方位 078、画面内）とダム（15.1km・方位 070、画面外）
        fun at(bearing: Double, d: Double) = Math.toRadians(bearing).let { d * Math.cos(it) to d * Math.sin(it) }
        val (n1, e1) = at(78.0, 2_550.0)
        val (n2, e2) = at(70.0, 15_100.0)
        // 道の駅は到達済み（直前の WP として薄く描く）、次の WP はダム（画面外の矢印）
        val s = state(headingDeg = 30f, wps = listOf(wpAt("道の駅", n1, e1, reached = true), wpAt("ダム", n2, e2)), next = 1).copy(rangeM = 5_000.0)
        val scene = build(s)
        val mark = scene.wpMarks.single()
        val name = HudSceneBuilder.Box(mark.nameAt!!, HudSceneBuilder.textHalfWidth(mark.name, m) * 13f / 11f, m.arrowLabelLine / 2)
        val markBox = HudSceneBuilder.Box(mark.at, m.pointerSize * 0.6f, m.pointerSize * 0.6f)
        val arrow = scene.arrows.single()
        val text = HudSceneBuilder.Box(arrow.textAt, HudSceneBuilder.textHalfWidth(arrow.text, m), m.arrowLabelLine / 2)
        assertFalse(name.overlaps(text))
        assertFalse(markBox.overlaps(text))
    }

    @Test
    fun onlyTheNextWaypointGetsAnArrow() {
        // 次の WP（1km 先）は画面内、ほかの WP は画面外: 矢印は1つも出ない（ARC・North Up・PAN とも）
        val wps = listOf(wpAt("A", 1_000.0), wpAt("B", 30_000.0), wpAt("C", -30_000.0, 5_000.0))
        val pan = io.github.eightbrows.navhud.core.nav.PanView(TestGeo.lat(200.0), lon0, 0.0)
        for (s in listOf(
            state(wps = wps, next = 0),
            state(wps = wps, next = 0, mode = DisplayMode.NORTH_UP),
            state(wps = wps, next = 0).copy(pan = pan),
        )) {
            val scene = build(s)
            assertTrue(scene.arrows.isEmpty())
            // 画面外の WP も、線は引く（画面の端で切れる）
            assertTrue(scene.segments.any { it.ink == Ink.WP })
        }
        // 次の WP が画面外なら、その分の矢印だけ（B の分）
        val far = build(state(wps = wps.map { it.copy() }.let { listOf(it[0].copy(reached = true), it[1], it[2]) }, next = 1))
        assertEquals(1, far.arrows.size)
        assertEquals("B", far.arrows.single().lines[2])
        assertEquals(Ink.ACTIVE, far.arrows.single().ink)
    }

    @Test
    fun ringsReachTheCornersWithLabels() {
        // ARC・縮尺 1km（間隔 500 m、1 m = 0.36 px）: 自機 (360, 876) から一番遠い角（左上 / 右上、947 px）まで、全周に
        // 500 m ごとに描く → 500 m〜2.5 km の 5 本（3 km = 1080 px は角より外）
        val scene = build(state(headingDeg = 0f).copy(rangeM = 1_000.0))
        assertEquals(5, scene.arcs.size)
        assertTrue(scene.arcs.all { it.sweepDeg == 360f })
        // 数字は前方の左右と後方の左右。2.5 km（半径 900 px）の左上・右上の点は画面の外なので、距離環に沿って画面の中に寄せて付ける。
        // 後方: 500 m・1 km は前方と別の点（下端・左右の端との交点）に出る。1.5 km より外は、後方も前方と同じ点（左右の端との交点）に
        // 寄るので、1つにまとめる
        assertEquals(
            listOf("500", "500", "500", "500", "1k", "1k", "1k", "1k", "1.5k", "1.5k", "2k", "2k", "2.5k", "2.5k"),
            scene.labels.filter { it.small }.map { it.text },
        )
        // North Up・縮尺 1km（最外周 312 px、間隔 156 px）: 角（576 px）まで 3 本 → 500 m / 1k / 1.5k
        val nu = build(state(mode = DisplayMode.NORTH_UP).copy(rangeM = 1_000.0))
        assertEquals(3, nu.arcs.size)
        assertTrue(nu.labels.filter { it.small }.map { it.text }.containsAll(listOf("500", "1k")))
    }

    @Test
    fun nextWaypointLabelHasThreeLines() {
        // 次の WP（画面内、東 800m）: 距離・名前・方位の3行（矢印と同じ）。方位は自機から WP への方位（真北基準の3桁）。
        // ほかの WP は名前だけ
        val s = build(state(headingDeg = 0f, wps = listOf(wpAt("東", 0.0, 800.0), wpAt("北", 1_500.0)), next = 0))
        val east = s.wpMarks.single { it.name == "東" }
        val north = s.wpMarks.single { it.name == "北" }
        assertEquals(listOf("", "800 m", "東", "090°"), east.lines)
        assertEquals(listOf("北"), north.lines)
        // 1行の高さは WP の文字（Tuning.WP_LABEL_SP）の大きさ
        assertEquals(HudSceneBuilder.lineHeight(Tuning.WP_LABEL_SP, m), east.linePx, 1e-3f)
        // 4 行の塊（20261209-D04 から先頭は ETA の分。ETA がなければ空の行）は印の上: いちばん下の行（方位）の中心が印から wpNameOffset
        assertEquals(east.at.y - m.wpNameOffset - east.linePx * 1.5f, east.nameAt!!.y, 1e-3f)
        assertEquals(north.at.y - m.wpNameOffset, north.nameAt!!.y, 1e-3f)
        // 文字の大きさは前より +2 sp（名前 13 → 15、矢印 11 → 13）
        assertEquals(Tuning.LABEL_SP + 2, Tuning.WP_LABEL_SP, 0f)
        assertEquals(13f, Tuning.WP_ARROW_LABEL_SP, 0f)
    }

    @Test
    fun offScreenNextWaypointArrowHasThreeLines() {
        // 画面外の次の WP（南西 9km）: 矢印の文字は 距離・名前・方位 の3行
        val s = build(state(headingDeg = 0f, wps = listOf(wpAt("ダム", -6_000.0, -6_000.0)), next = 0))
        val a = s.arrows.single()
        assertEquals(listOf("", "8.49 km", "ダム", "225°"), a.lines)
        assertEquals(HudSceneBuilder.lineHeight(Tuning.WP_ARROW_LABEL_SP, m), a.linePx, 1e-3f)
        // 箱は3行分の高さ
        assertEquals(a.linePx * 4 / 2, HudSceneBuilder.arrowTextBox(a.lines, a.textAt, m).hh, 1e-3f)
    }

    @Test
    fun overlapCheckCoversTheBearingLine() {
        // 次の WP（北 1km）の3行の塊（距離・名前・方位）と、その少し北の WP の名前: 2 行分だけ北にあると、
        // 名前だけなら重ならないが、3行の塊とは重なる → 次の WP の文字を残し、北の WP の名前は出さない
        val line = HudSceneBuilder.lineHeight(Tuning.WP_LABEL_SP, m)
        val pxPerM = 360.0 / 2_000.0
        fun names(gapLines: Double): Map<String, P?> {
            val gapM = gapLines * line / pxPerM
            val s = build(state(headingDeg = 0f, wps = listOf(wpAt("A", 1_000.0), wpAt("B", 1_000.0 + gapM)), next = 0))
            return s.wpMarks.associate { it.name to it.nameAt }
        }
        val close = names(2.0)
        assertTrue(close["A"] != null)
        assertNull(close["B"])
        // 4.5 行分離れていれば、どちらも出す（20261209-D04 から次の WP は 4 行: いちばん上は ETA の分。ETA がなくても空の行で場所を取る）
        val apart = names(4.5)
        assertTrue(apart["A"] != null && apart["B"] != null)
        // 箱の高さは行数分
        assertEquals(line * 1.5f, HudSceneBuilder.wpTextBox(listOf("1.00 km", "A", "000°"), P(0f, 0f), m).hh, 1e-3f)
        assertEquals(line / 2, HudSceneBuilder.wpTextBox(listOf("B"), P(0f, 0f), m).hh, 1e-3f)
    }

    @Test
    fun nextWaypointLineIsLongDashedAndRubberLineIsSolid() {
        val s = build(state(headingDeg = 0f, wps = listOf(wpAt("A", 1_000.0, 300.0)), next = 0))
        val active = s.segments.single { it.ink == Ink.ACTIVE }
        assertTrue(active.longDash)
        assertFalse(active.dashed)
        // 自機の方位線（ラバーライン）は今のまま実線
        val rubber = s.segments.single { it.ink == Ink.OWNSHIP }
        assertFalse(rubber.longDash || rubber.dashed)
        // 長い破線のすき間は、無効 WP の破線より長い
        assertTrue(Tuning.ACTIVE_DASH_OFF_DP > Tuning.DASH_OFF_DP && Tuning.ACTIVE_DASH_ON_DP > Tuning.DASH_ON_DP)
    }

    /**
     * 20261212-D01: 右の操作列のボタン（− / 縮尺 / ＋・PAN 中の現在地）にかかる距離環の数字は書かない。かからない数字・ほかの文字はそのまま。
     * ボタンを渡さなければ前と同じ
     */
    @Test
    fun ringLabelsUnderTheSideButtonsAreNotWritten() {
        for (mode in listOf(DisplayMode.ARC, DisplayMode.NORTH_UP)) {
            val s = state(mode = mode)
            val all = build(s).labels
            val rings = all.filter { it.ink == Ink.RING_LABEL }
            assertTrue(rings.size >= 2)
            // 1 つの数字の真ん中に 52 px のボタン
            val target = rings.first()
            val button = HudRect(target.at.x - 26f, target.at.y - 26f, target.at.x + 26f, target.at.y + 26f)
            val hidden = HudSceneBuilder.build(s, rect, m, sideButtons = listOf(button)).labels
            assertFalse(hidden.any { it.ink == Ink.RING_LABEL && it.at == target.at && it.text == target.text })
            // ボタンにかからない数字・方位の文字は残る
            val box = { l: Label -> HudSceneBuilder.textBlockBox(listOf(l.text), l.at, Tuning.RING_LABEL_SP * s.settings.ringLabelScalePct / 100f, m) }
            val kept = rings.filter { l -> box(l).let { b -> b.c.x + b.hw <= button.left || b.c.x - b.hw >= button.right || b.c.y + b.hh <= button.top || b.c.y - b.hh >= button.bottom } }
            assertEquals(kept, hidden.filter { it.ink == Ink.RING_LABEL })
            assertEquals(all.filter { it.ink != Ink.RING_LABEL }, hidden.filter { it.ink != Ink.RING_LABEL })
            // どの数字にもかからないボタン・ボタンなしは前と同じ
            assertEquals(all, HudSceneBuilder.build(s, rect, m, sideButtons = listOf(HudRect(-100f, -100f, -50f, -50f))).labels)
            assertEquals(all, HudSceneBuilder.build(s, rect, m, sideButtons = emptyList()).labels)
        }
    }
}
