package io.github.eightbrows.navhud.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

/**
 * テスト用の HudPainter: 描いたものを順に 1 行ずつ書き出す（色・太さ・点線・道筋・文字・位置）。
 * 文字の大きさは測れないので、決まった式の目安（等幅: 1 文字 = 大きさ × 0.6、全角は 2 文字分。高さ = 大きさ × 1.17。どちらも密度を掛けて丸める）にする。
 * 同じ HudScene からは、いつも同じ書き出しになる。out に渡した行を、呼ぶ側がまとめる（ハッシュにする・ファイルに書く）
 */
class HudDrawRecorder(private val density: Float, private val out: (String) -> Unit) : HudPainter {
    var count = 0
        private set

    private fun emit(s: String) {
        count++
        out(s)
    }

    private fun c(color: Color) = color.value.toString(16)

    private fun st(s: HudStroke?): String =
        if (s == null) "fill" else "w=${s.width} cap=${s.cap} join=${s.join} dash=${s.dash?.intervals?.joinToString(",") ?: "-"}"

    private fun p(path: HudPath): String {
        val b = StringBuilder(if (path.evenOdd) "eo" else "nz")
        path.forEach { op, v, i ->
            when (op) {
                HudPath.MOVE -> b.append(" M").append(v[i]).append(',').append(v[i + 1])
                HudPath.LINE -> b.append(" L").append(v[i]).append(',').append(v[i + 1])
                HudPath.CLOSE -> b.append(" Z")
                HudPath.OVAL -> b.append(" O").append(v[i]).append(',').append(v[i + 1]).append(',').append(v[i + 2]).append(',').append(v[i + 3])
            }
        }
        return b.toString()
    }

    override fun fillAll(color: Color) = emit("FILL ${c(color)}")

    override fun drawRect(left: Float, top: Float, width: Float, height: Float, color: Color, stroke: HudStroke?) =
        emit("RECT $left $top $width $height ${c(color)} ${st(stroke)}")

    override fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, color: Color, stroke: HudStroke) =
        emit("LINE $x0 $y0 $x1 $y1 ${c(color)} ${st(stroke)}")

    override fun drawPath(path: HudPath, color: Color, stroke: HudStroke?) = emit("PATH ${c(color)} ${st(stroke)} ${p(path)}")

    override fun drawArc(left: Float, top: Float, width: Float, height: Float, startDeg: Float, sweepDeg: Float, color: Color, stroke: HudStroke) =
        emit("ARC $left $top $width $height $startDeg $sweepDeg ${c(color)} ${st(stroke)}")

    override fun drawCircle(cx: Float, cy: Float, radius: Float, color: Color, stroke: HudStroke?) =
        emit("CIRCLE $cx $cy $radius ${c(color)} ${st(stroke)}")

    /** 測った文字の種類（文字と見た目。画面の文字の形の覚えに入る数） */
    val measured = HashSet<Pair<String, HudTextStyle>>()

    override fun measure(text: String, style: HudTextStyle): HudTextLayout {
        measured += text to style
        val units = text.sumOf { ch -> if (ch.code >= 0x2E80) 2.0 else 1.0 }
        return HudTextLayout(text, style, (units * style.sp * 0.6 * density).roundToInt(), (style.sp * 1.17 * density).roundToInt())
    }

    override fun drawText(layout: HudTextLayout, left: Float, top: Float, color: Color, draw: HudTextDraw?) =
        emit("TEXT \"${layout.text}\" sp=${layout.style.sp} bold=${layout.style.bold} style=${c(layout.style.color)} $left $top ${c(color)} $draw")

    override fun clip(left: Float, top: Float, right: Float, bottom: Float, block: () -> Unit) {
        emit("CLIP $left $top $right $bottom {")
        block()
        emit("}")
    }

    override fun rotate(degrees: Float, px: Float, py: Float, block: () -> Unit) {
        emit("ROTATE $degrees $px $py {")
        block()
        emit("}")
    }

    override fun transform(dx: Float, dy: Float, degrees: Float, block: () -> Unit) {
        emit("TRANSFORM $dx $dy $degrees {")
        block()
        emit("}")
    }
}
