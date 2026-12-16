package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.WpStripLayout
import io.github.eightbrows.navhud.core.view.WpStripLayout.Face
import io.github.eightbrows.navhud.core.view.WpStripLayout.Fill
import io.github.eightbrows.navhud.core.view.WpStripLayout.Look
import io.github.eightbrows.navhud.core.view.WpStripLayout.TextLook
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 次の WP の見分け（20261216-D10・D11）。地図では次の WP の印は塗らない ◇ で、ほかの WP の 1.4 倍の大きさ（線の太さは同じ。
 * D10 の塗った ◆ はやめた）。WP ボタン列では次の WP を濃いマゼンタで不透明に塗り、枠はマゼンタ、文字は白の太字（WpStripLayout.look）
 */
class NextWpMarkTest {

    private val d = MeasuredScreen.DENSITY
    private val m = HudMetrics().scaled(d)

    /** 描いたひし形（4 つの頂点のパス）: 塗りか、中心・半径・色・線の太さ */
    private data class Diamond(val fill: Boolean, val cx: Float, val cy: Float, val r: Float, val color: String, val width: String)

    private fun diamonds(ops: List<String>): List<Diamond> = ops.filter { it.startsWith("PATH ") }.mapNotNull { op ->
        val parts = op.split(' ')
        val fill = parts[2] == "fill"
        val pts = Regex("""[ML](-?[0-9.]+),(-?[0-9.]+)""").findAll(op).map { it.groupValues[1].toFloat() to it.groupValues[2].toFloat() }.toList()
        if (pts.size != 4 || !op.trimEnd().endsWith("Z")) return@mapNotNull null
        val (top, right, bottom, left) = pts
        // ひし形: 上・右・下・左の順で、中心からの距離が同じ
        val cx = top.first
        val cy = right.second
        val r = bottom.second - cy
        val ok = abs(bottom.first - cx) < 0.01f && abs(left.second - cy) < 0.01f && abs((cy - top.second) - r) < 0.01f &&
            abs((right.first - cx) - r) < 0.01f && abs((cx - left.first) - r) < 0.01f && r > 0f
        if (ok) Diamond(fill, cx, cy, r, parts[1], parts[2]) else null
    }

    @Test
    fun theNextWaypointIsALargerOutlinedDiamond() {
        val wps = listOf(wpAt("A", 120.0, 40.0), wpAt("B", 300.0, -80.0), wpAt("C", 450.0, 60.0), wpAt("D", 2_600.0, -900.0))
        // 250 m（縮尺 R1 250 m）と 5 km、ARC と North Up
        for (mode in DisplayMode.entries) for (rangeM in listOf(500.0, 10_000.0)) for (next in listOf(0, 1)) {
            val st = stateAt(wps, next = next, mode = mode, rangeM = rangeM)
            val scene = HudSceneBuilder.build(st, MeasuredScreen.RECT, m, MeasuredScreen.LIVE)
            val ops = ArrayList<String>()
            HudDrawRecorder(d) { ops += it }.drawHud(scene, d, 1f, 11f, 11f, 50, HudDrawCache())
            val ds = diamonds(ops)
            val what = "$mode $rangeM next=$next"
            // 塗ったひし形はない（D10 の ◆ はやめた）
            assertTrue(what, ds.none { it.fill })
            val nextMark = scene.nextWpMarks.single()
            val n = ds.filter { abs(it.cx - nextMark.at.x) < 0.01f && abs(it.cy - nextMark.at.y) < 0.01f }
            assertEquals(what, 1, n.size)
            // 次の WP は半径 8.4dp（6dp の 1.4 倍）
            assertEquals(what, Tuning.WP_NEXT_MARK_DP * d, n.single().r, 0.01f)
            assertEquals(8.4f, Tuning.WP_NEXT_MARK_DP, 1e-4f)
            // ほかの WP は今までの大きさ（6dp）で、線の太さは次の WP と同じ
            val others = scene.wpMarks.filter { !it.next }
            assertTrue(what, others.isNotEmpty())
            for (o in others) {
                val at = ds.filter { abs(it.cx - o.at.x) < 0.01f && abs(it.cy - o.at.y) < 0.01f }
                assertEquals(what, 1, at.size)
                assertEquals(what, Tuning.WP_MARK_DP * d, at.single().r, 0.01f)
                assertEquals(what, n.single().width, at.single().width)
            }
            // 次の WP の文字（距離・名前・方位）は大きくなった ◇ に重ならない: 印にいちばん近い行の中心が、
            // 印の線の外の端（半径 + 太い線の半分）から、文字の半分の高さ（WP_LABEL_SP の半分）より離れている
            val at = nextMark.nameAt!!
            val k = nextMark.lines.size
            val nearest = (0 until k).map { at.y - (k - 1) * nextMark.linePx / 2 + it * nextMark.linePx }.minBy { abs(it - nextMark.at.y) }
            val clear = (Tuning.WP_NEXT_MARK_DP + Tuning.LINE_BOLD_DP / 2 + Tuning.WP_LABEL_SP / 2) * d
            assertTrue("$what ${abs(nearest - nextMark.at.y)} $clear", abs(nearest - nextMark.at.y) > clear)
        }
    }

    @Test
    fun stripFaceOfEachWaypoint() {
        // 次の WP は塗る。ほかの有効な WP・無効・到達済みは前のまま
        assertEquals(Face.NEXT, WpStripLayout.face(index = 2, next = 2, enabled = true, reached = false))
        assertEquals(Face.ENABLED, WpStripLayout.face(index = 3, next = 2, enabled = true, reached = false))
        assertEquals(Face.DISABLED, WpStripLayout.face(index = 3, next = 2, enabled = false, reached = false))
        assertEquals(Face.REACHED, WpStripLayout.face(index = 1, next = 2, enabled = true, reached = true))
        // 次の WP がない（全部到達・WP なし）ときは塗るボタンはない
        assertEquals(listOf(Face.REACHED, Face.REACHED, Face.ENABLED), (0..2).map { WpStripLayout.face(it, null, enabled = true, reached = it < 2) })
        // 無効は、到達済みの印があってもグレー
        assertEquals(Face.DISABLED, WpStripLayout.face(index = 0, next = 0, enabled = false, reached = true))
    }

    @Test
    fun nextButtonIsOpaqueWithWhiteBoldText() {
        // 20261216-D11: 次の WP は不透明の塗り（ボタンの不透明度によらない）・白の太字。ほかは前のまま
        assertEquals(Look(Fill.OPAQUE, TextLook.WHITE_BOLD), WpStripLayout.look(Face.NEXT))
        assertEquals(Look(Fill.BUTTON, TextLook.DARK), WpStripLayout.look(Face.REACHED))
        assertEquals(Look(Fill.NONE, TextLook.COLOR), WpStripLayout.look(Face.ENABLED))
        assertEquals(Look(Fill.NONE, TextLook.COLOR), WpStripLayout.look(Face.DISABLED))
        // 塗りは濃いマゼンタ（不透明）、枠はマゼンタ
        assertEquals(0xFFA3007FL, HudColors.WpNextFill.value.toLong().ushr(32) and 0xFFFFFFFFL)
        assertEquals(1f, HudColors.WpNextFill.alpha)
        assertEquals(0xFFFF4FD8L, HudColors.Active.value.toLong().ushr(32) and 0xFFFFFFFFL)
        // 文字は全部のボタンで 12sp の 1.15 倍
        assertEquals(13.8f, Tuning.WP_STRIP_TEXT_SP, 1e-4f)
    }
}
