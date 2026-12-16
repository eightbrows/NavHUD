package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.WpStripLayout
import io.github.eightbrows.navhud.core.view.WpStripLayout.Face
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 20261216-D10: 次の WP の見分け。地図では次の WP だけ塗ったひし形 ◆（大きさはほかの WP の ◇ と同じで、同じ縁の線も描く）。
 * WP ボタン列では次の WP をマゼンタで塗り、文字は黒（WpStripLayout.face）
 */
class NextWpMarkTest {

    private val d = MeasuredScreen.DENSITY
    private val m = HudMetrics().scaled(d)

    /** 描いたひし形（4 つの頂点のパス）: 塗りか、中心 */
    private data class Diamond(val fill: Boolean, val cx: Float, val cy: Float, val r: Float, val color: String)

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
        if (ok) Diamond(fill, cx, cy, r, parts[1]) else null
    }

    @Test
    fun onlyTheNextWaypointIsAFilledDiamondOfTheSameSize() {
        val wps = listOf(wpAt("A", 120.0, 40.0), wpAt("B", 300.0, -80.0), wpAt("C", 450.0, 60.0), wpAt("D", 2_600.0, -900.0))
        // 250 m（縮尺 R1 250 m）と 5 km、ARC と North Up
        for (mode in DisplayMode.entries) for (rangeM in listOf(500.0, 10_000.0)) for (next in listOf(0, 1)) {
            val st = stateAt(wps, next = next, mode = mode, rangeM = rangeM)
            val scene = HudSceneBuilder.build(st, MeasuredScreen.RECT, m, MeasuredScreen.LIVE)
            val ops = ArrayList<String>()
            HudDrawRecorder(d) { ops += it }.drawHud(scene, d, 1f, 11f, 11f, 50, HudDrawCache())
            val ds = diamonds(ops)
            val what = "$mode $rangeM next=$next"
            val nextAt = scene.nextWpMarks.single().at
            val filled = ds.filter { it.fill }
            assertEquals(what, 1, filled.size)
            val f = filled.single()
            assertTrue(what, abs(f.cx - nextAt.x) < 0.01f && abs(f.cy - nextAt.y) < 0.01f)
            // 塗りの上に同じ大きさの縁の線（ほかの WP の ◇ と同じ）
            val outline = ds.filter { !it.fill && abs(it.cx - f.cx) < 0.01f && abs(it.cy - f.cy) < 0.01f }
            assertEquals(what, 1, outline.size)
            assertEquals(what, f.r, outline.single().r, 0.01f)
            assertEquals(what, f.color, outline.single().color)
            // ほかの WP は塗らない ◇（大きさは同じ）
            val others = scene.wpMarks.filter { !it.next }
            assertTrue(what, others.isNotEmpty())
            for (o in others) {
                val at = ds.filter { abs(it.cx - o.at.x) < 0.01f && abs(it.cy - o.at.y) < 0.01f }
                assertTrue(what, at.isNotEmpty() && at.none { it.fill })
                assertEquals(what, f.r, at.first().r, 0.01f)
            }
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
}
