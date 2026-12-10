package io.github.eightbrows.navhud.core.view

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 円のうち画面の枠にかかる所だけを折れ線にする（20261210-D02。WP 中心の環に使う）。Android に依存しない。
 * 中心が画面のずっと外で半径がとても大きい円でも、画面にかかる弧だけを点にする（中心・半径は Double で計算し、点は画面の中なので Float にする）。
 * 円と枠が交わらない（円が枠の外にある・枠がまるごと円の中にある）ときは空。枠の中に円がまるごと入るときは、閉じた 1 本の折れ線。
 */
object CircleClip {

    /**
     * @param cx 中心の x [px]（画面の外でもよい）
     * @param cy 中心の y [px]
     * @param r 半径 [px]（MIN_RADIUS_PX 未満は描かない）
     * @return 弧ごとの折れ線（点は枠の中。弧の両端は枠の縁の上）
     */
    fun polylines(cx: Double, cy: Double, r: Double, rect: HudRect): List<List<P>> {
        if (!(r >= MIN_RADIUS_PX) || !cx.isFinite() || !cy.isFinite() || !r.isFinite()) return emptyList()
        val l = rect.left.toDouble()
        val t = rect.top.toDouble()
        val rt = rect.right.toDouble()
        val b = rect.bottom.toDouble()
        if (!(rt > l) || !(b > t)) return emptyList()
        // 枠の中でいちばん近い点が円の外 → 交わらない。いちばん遠い角が円の中 → 枠がまるごと円の中
        val near = hypot(cx.coerceIn(l, rt) - cx, cy.coerceIn(t, b) - cy)
        val far = max(max(hypot(l - cx, t - cy), hypot(rt - cx, t - cy)), max(hypot(l - cx, b - cy), hypot(rt - cx, b - cy)))
        if (near > r || far < r) return emptyList()
        // 円が枠の縁と交わる角度（x = cx + r cos a、y = cy + r sin a）
        val cuts = mutableListOf<Double>()
        fun vertical(x: Double) {
            val dx = x - cx
            if (abs(dx) > r) return
            val dy = sqrt(r * r - dx * dx)
            for (y in doubleArrayOf(cy - dy, cy + dy)) if (y in t..b) cuts += norm(atan2(y - cy, dx))
        }
        fun horizontal(y: Double) {
            val dy = y - cy
            if (abs(dy) > r) return
            val dx = sqrt(r * r - dy * dy)
            for (x in doubleArrayOf(cx - dx, cx + dx)) if (x in l..rt) cuts += norm(atan2(dy, x - cx))
        }
        vertical(l)
        vertical(rt)
        horizontal(t)
        horizontal(b)
        fun inside(a: Double): Boolean {
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            return x >= l - EDGE_TOL_PX && x <= rt + EDGE_TOL_PX && y >= t - EDGE_TOL_PX && y <= b + EDGE_TOL_PX
        }
        // 交わりがなければ、円はまるごと枠の中（near ≤ r ≤ far で交わらないのはこのときだけ）
        if (cuts.isEmpty()) return if (inside(0.0)) listOf(sample(cx, cy, r, 0.0, 2 * PI, rect)) else emptyList()
        val a = cuts.sorted()
        val out = mutableListOf<List<P>>()
        for (i in a.indices) {
            val from = a[i]
            val to = if (i == a.lastIndex) a[0] + 2 * PI else a[i + 1]
            if (to - from < MIN_ARC_RAD) continue
            if (!inside((from + to) / 2)) continue
            out += sample(cx, cy, r, from, to, rect)
        }
        return out
    }

    /** from から to [rad] の弧の点（弧と弦の離れが MAX_SAG_PX 以下・1 区間は MAX_STEP_RAD 以下）。点は枠の中に収める（丸めの分だけ） */
    private fun sample(cx: Double, cy: Double, r: Double, from: Double, to: Double, rect: HudRect): List<P> {
        // 弧と弦の離れ ≈ r × dθ² / 8
        val step = min(MAX_STEP_RAD, sqrt(8 * MAX_SAG_PX / r))
        val n = kotlin.math.ceil((to - from) / step).toInt().coerceAtLeast(1)
        return (0..n).map { k ->
            val a = from + (to - from) * k / n
            P(
                (cx + r * cos(a)).toFloat().coerceIn(rect.left, rect.right),
                (cy + r * sin(a)).toFloat().coerceIn(rect.top, rect.bottom),
            )
        }
    }

    private fun norm(a: Double): Double = if (a < 0) a + 2 * PI else a

    /** これより小さい円は描かない [px]（自機が WP のほぼ上） */
    const val MIN_RADIUS_PX = 1.0

    /** 弧と弦の離れの上限 [px] */
    private const val MAX_SAG_PX = 0.25

    /** 1 区間の角度の上限 [rad]（2°） */
    private const val MAX_STEP_RAD = PI / 90

    /** これより短い弧（縁に接するだけ）は描かない [rad] */
    private const val MIN_ARC_RAD = 1e-9

    /** 枠の中かを見るときのゆとり [px] */
    private const val EDGE_TOL_PX = 0.5
}
