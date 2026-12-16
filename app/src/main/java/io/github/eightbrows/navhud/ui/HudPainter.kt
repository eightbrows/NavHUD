package io.github.eightbrows.navhud.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import io.github.eightbrows.navhud.core.view.P

/**
 * HUD を描く先。HudDraw（何をどの順に描くか）はこれだけを使うので、画面（ComposeHudPainter）と
 * テストの書き出し（描いたものを順に記録する置き換え）のどちらでも同じように動く。
 * 座標は px。色は HudColors の色。Android の機能には頼らない（テストで動かすため）
 */
interface HudPainter {
    /** 描く所の全体を塗る */
    fun fillAll(color: Color)

    /** 四角。stroke が null なら塗る */
    fun drawRect(left: Float, top: Float, width: Float, height: Float, color: Color, stroke: HudStroke? = null)

    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, color: Color, stroke: HudStroke)

    /** 道筋。stroke が null なら塗る */
    fun drawPath(path: HudPath, color: Color, stroke: HudStroke? = null)

    /** 円弧（角度は Canvas の向き: 右が 0、時計回り [度]）。中心へ結ばない */
    fun drawArc(left: Float, top: Float, width: Float, height: Float, startDeg: Float, sweepDeg: Float, color: Color, stroke: HudStroke)

    /** 円。stroke が null なら塗る */
    fun drawCircle(cx: Float, cy: Float, radius: Float, color: Color, stroke: HudStroke? = null)

    /** 文字の大きさを測る（描くときはこの結果を渡す） */
    fun measure(text: String, style: HudTextStyle): HudTextLayout

    /**
     * 測った文字を、左上を (left, top) にして描く。color が Unspecified なら測ったときの色。
     * draw が null なら前の描き方のまま（Compose の drawText と同じ。ふちを描いた文字は Fill を明示する）
     */
    fun drawText(layout: HudTextLayout, left: Float, top: Float, color: Color = Color.Unspecified, draw: HudTextDraw? = null)

    /** 四角の中だけに描く */
    fun clip(left: Float, top: Float, right: Float, bottom: Float, block: () -> Unit)

    /** (px, py) を中心に degrees 回して描く */
    fun rotate(degrees: Float, px: Float, py: Float, block: () -> Unit)

    /**
     * 原点を (dx, dy) に移し、そこを中心に degrees 回して描く（20261216-D07。REPLAY の軌跡の平面の道筋を、点を置き直さずに画面に置く）
     */
    fun transform(dx: Float, dy: Float, degrees: Float, block: () -> Unit)
}

/** 点線の形: 描く・あける長さ [px] の並び */
class HudDash(val intervals: FloatArray) {
    /** 描く先が作ったもの（Compose の PathEffect）。同じ形を使い回すときに作り直さない */
    internal var platform: Any? = null
}

/** 線の描き方: 太さ [px]・端・角・点線 */
class HudStroke(
    val width: Float,
    val cap: StrokeCap = StrokeCap.Butt,
    val join: StrokeJoin = StrokeJoin.Miter,
    val dash: HudDash? = null,
) {
    /** 描く先が作ったもの（Compose の Stroke） */
    internal var platform: Any? = null
}

/**
 * 道筋（折れ線・閉じた形・円）。描く前に全部作り、描いたあとは変えない（描く先が作ったものを使い回すため）。
 * evenOdd: 塗るときに重なりを偶奇で抜く（空港の敷地の穴）
 */
class HudPath(val evenOdd: Boolean = false) {
    private var ops = FloatArray(64)
    private var n = 0

    /** 描く先が作ったもの（Compose の Path） */
    internal var platform: Any? = null

    fun moveTo(x: Float, y: Float) = put(MOVE, x, y)

    fun lineTo(x: Float, y: Float) = put(LINE, x, y)

    fun close() = put(CLOSE)

    fun addOval(left: Float, top: Float, right: Float, bottom: Float) = put(OVAL, left, top, right, bottom)

    /** 点の並びを折れ線にする（最初の点へ移り、残りの点へ順に線を引く。close なら閉じる） */
    fun addPolyline(points: List<P>, close: Boolean = false) {
        moveTo(points[0].x, points[0].y)
        for (k in 1 until points.size) lineTo(points[k].x, points[k].y)
        if (close) close()
    }

    /** 道筋の中身を順に渡す（op は MOVE・LINE・CLOSE・OVAL。値は op ごとに 2・2・0・4 個） */
    fun forEach(f: (op: Int, v: FloatArray, at: Int) -> Unit) {
        var i = 0
        while (i < n) {
            val op = ops[i].toInt()
            f(op, ops, i + 1)
            i += 1 + SIZES[op]
        }
    }

    private fun put(op: Int, vararg v: Float) {
        if (n + 1 + v.size > ops.size) ops = ops.copyOf(maxOf(ops.size * 2, n + 1 + v.size))
        ops[n++] = op.toFloat()
        for (x in v) ops[n++] = x
    }

    companion object {
        const val MOVE = 0
        const val LINE = 1
        const val CLOSE = 2
        const val OVAL = 3
        private val SIZES = intArrayOf(2, 2, 0, 4)
    }
}

/** HUD の文字の形: 等幅の書体で、大きさ [sp]・太字・色（Unspecified なら描くときの色） */
data class HudTextStyle(val sp: Float, val bold: Boolean = false, val color: Color = Color.Unspecified)

/** 測った文字（幅・高さ [px]）。platform は描く先が作ったもの（Compose の TextLayoutResult） */
class HudTextLayout(val text: String, val style: HudTextStyle, val width: Int, val height: Int, internal val platform: Any? = null)

/** 文字の描き方: 塗る・ふち（太さ [px]。角は丸い） */
sealed interface HudTextDraw {
    data object Fill : HudTextDraw

    data class Outline(val width: Float) : HudTextDraw
}
