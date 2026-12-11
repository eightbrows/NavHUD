package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.GroundInk
import io.github.eightbrows.navhud.core.nav.NavState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 高度の表示（試験。20261210-D03）の画面の位置。Android に依存しない。見た目だけ。
 * テープは画面の右端（20261211-D01 から。幅 10dp（20261211-D02。D01 は 20dp）。前は右の操作列のすぐ内側で幅 50dp）。高さは数値の欄の下端から
 * 右の操作列の上の端の少し上まで（20261212-D01 から。操作列はテープのすぐ下の右端。前は下の重ねた表示（WP ボタン列など）の上端まで）。
 * 中央の高さが今の高度で、上が高い（px/m = テープの高さ ÷ 目盛りの幅）。
 * 目盛りのラベルはテープ（と V/S のバー）の左に右寄せで書き、操作列のボタン（avoid）にかかるラベルは書かない。
 * 地表面と海面は「▶AGL 80」「▶MSL 20」の印でテープの左から指す（20261212-D01）。
 */
object AltTapeBuilder {

    /**
     * 描くもの。全体が OFF・高度がない（高度がない記録・まだ位置がない）・テープを置く高さがないときは null。
     * NO FIX（stale）は、テープ（目盛りの線と中央の枠「---」）だけを灰色で描く（目盛りのラベル・V/S のバー・矢印・印・地表面・海面は出さない）
     */
    fun build(
        state: NavState, rect: HudRect, reserved: HudInsets, numberBands: List<ClosedFloatingPointRange<Float>>, m: HudMetrics,
        avoid: List<HudRect> = emptyList(),
    ): AltTapeDraw? {
        val c = state.settings.altTape
        val ts = state.altTape ?: return null
        if (!c.on) return null
        val alt = state.altM ?: return null
        val d = m.density
        val frame = frame(rect, reserved, numberBands, d) ?: return null
        val stale = state.noFix
        val cy = (frame.top + frame.bottom) / 2
        val k = frame.height / ts.spanM
        fun y(v: Double) = (cy - (v - alt) * k).toFloat()
        val vsMps = if (stale) null else state.verticalSpeedMpm?.let { it / 60.0 }

        // 中央の枠（テープが ON のとき）: 今の高度（整数 m。四捨五入）、NO FIX は「---」。幅は BOX_WIDTH（テープより左は地図の上に張り出す）
        val valueHh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_VALUE_SP, m) / 2 + Tuning.ALT_TAPE_BOX_PAD_DP * d
        val box = if (!c.tape) null else AltBox(
            HudRect(frame.right - Tuning.ALT_TAPE_BOX_WIDTH_DP * d, cy - valueHh, frame.right, cy + valueHh),
            if (stale) "---" else Math.round(alt).toString(),
        )
        val labelRight = labelRight(frame, d)
        val ticks0 = if (!c.tape) emptyList() else ticks(alt, ts.spanM, frame, ::y, if (stale) null else box, labelRight, avoid, m)

        // V/S のバー: テープのすぐ左（目盛りのラベルとの間）。0 の線（中央の高さ）から、上りは上・下りは下へ（振れ幅で端まで）
        val vsBar = if (!c.vsBar || vsMps == null) null else {
            val r = Tuning.ALT_TAPE_VS_BAR_GAP_DP * d
            val ratio = AltTape.vsBarRatio(vsMps, c.vsFullMps)
            AltVsBar(frame.left - r - Tuning.ALT_TAPE_VS_BAR_DP * d, frame.left - r, cy, (cy - ratio * frame.height / 2).toFloat(), vsMps >= 0)
        }

        // 矢印: 中央の枠（テープが OFF なら中央の高さ）から、矢印の秒数後の高度まで（テープの端で止める）。短すぎれば描かない
        val arrow = if (!c.arrow || vsMps == null) null else {
            val tip = AltTape.arrowTipM(alt, vsMps, c.arrowSec)!!
            val toY = y(tip).coerceIn(frame.top, frame.bottom)
            val edge = box?.let { (it.rect.bottom - it.rect.top) / 2 } ?: 0f
            val fromY = if (toY < cy) cy - edge else cy + edge
            val len = if (toY < cy) fromY - toY else toY - fromY
            if (len < Tuning.ALT_TAPE_ARROW_MIN_DP * d) null else AltArrow(frame.left + Tuning.ALT_TAPE_ARROW_X_DP * d, fromY, toY)
        }

        // 海面（標高 0 m から下を青の塗り）。テープより下なら塗らない
        val sea = if (!c.sea || stale) null else {
            val ys = y(0.0)
            if (ys > frame.bottom) null else AltSurface(ys.takeIf { it >= frame.top }, ys.coerceAtLeast(frame.top), GroundInk.NORMAL)
        }
        // 地表面（足元の地面の標高 = 高度 − AGL から下を茶色の半透明の塗り。20261211-D02。前は斜線）。AGL がマイナスなら中央の高さで止める
        val agl = state.aglM
        val groundM = ts.groundM
        val groundInk = if (groundM == null || agl == null) GroundInk.NORMAL else AltTape.groundInk(c, alt, agl, vsMps)
        val groundY: Float? = if (!c.ground || stale || groundM == null || agl == null) null else if (agl < 0) cy else y(groundM)
        val ground = groundY?.takeIf { it <= frame.bottom }?.let { AltSurface(it.takeIf { y -> y >= frame.top }, it.coerceAtLeast(frame.top), groundInk) }

        // 地表面と海面の印（20261212-D01。前の「▼ 地表 320」「AGL 930」「▼ 海面」の代わり）:「▶AGL 80」（地上高。地表面の線の色）と
        // 「▶MSL 20」（海抜 = 今の高度。海面の青）をテープの左に書き、▶ でその高さを指す。テープの外なら下の端（上の外なら上の端）に止める。
        // 2 つが重なるときは MSL を下にずらす（下の端より下になるなら、MSL を下の端に置き AGL をその上に）
        val lh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_EDGE_SP, m)
        var aglY = if (agl == null) null else groundY?.coerceIn(frame.top, frame.bottom)
        var mslY = if (!c.sea || stale) null else y(0.0).coerceIn(frame.top, frame.bottom)
        if (aglY != null && mslY != null && abs(mslY - aglY) < lh) {
            mslY = aglY + lh
            if (mslY > frame.bottom) {
                mslY = frame.bottom
                aglY = frame.bottom - lh
            }
        }
        // 印の右の端: テープの左の縁。中央の枠の高さにかかるときは中央の枠の左の縁
        fun markRight(yy: Float): Float = box?.rect?.takeIf { yy + lh / 2 > it.top && yy - lh / 2 < it.bottom }?.left ?: frame.left
        val marks = listOfNotNull(
            aglY?.let { AltEdge(AltEdgeKind.AGL, Math.round(agl!!).toInt(), groundInk, markRight(it), it) },
            mslY?.let { AltEdge(AltEdgeKind.MSL, Math.round(alt).toInt(), GroundInk.NORMAL, markRight(it), it) },
        )
        fun hitsMark(yy: Float) = marks.any { abs(it.y - yy) < lh }

        // 次の WP の標高: テープの中ならマゼンタの三角（テープの右の縁から左向き）、外なら上か下の端に「▲ WP 410」「▼ WP 380」
        // （端に止めた AGL / MSL の印と重なるなら、テープの中の方へずらす）
        val wpElev = ts.wpElevM
        var wpMark: Float? = null
        val wpEdges = mutableListOf<AltEdge>()
        val right = frame.right - Tuning.ALT_TAPE_ARROW_MIN_DP * d / 2  // 文字の右の端（テープの右の縁の少し内側。文字は左へ伸びる）
        if (c.wpMark && !stale && wpElev != null) {
            val yw = y(wpElev)
            val v = Math.round(wpElev).toInt()
            when {
                yw < frame.top -> {
                    var ye = frame.top + lh / 2
                    while (hitsMark(ye) && ye < cy) ye += lh
                    wpEdges += AltEdge(AltEdgeKind.WP_UP, v, GroundInk.NORMAL, right, ye)
                }
                yw > frame.bottom -> {
                    var ye = frame.bottom - lh / 2
                    while (hitsMark(ye) && ye > cy) ye -= lh
                    wpEdges += AltEdge(AltEdgeKind.WP_DOWN, v, GroundInk.NORMAL, right, ye)
                }
                else -> wpMark = yw
            }
        }
        // 20261211-D02: 端の文字の左の端は、同じ高さにあるボタン（avoid）の右の端まで（minLeft。文字がそれより長いときは、画面の側が
        // 文字を小さくして収める）。20261212-D01 からテープは操作列の上で止まるので、ふつうはかからない
        fun minLeft(e: AltEdge): Float? = avoid
            .filter { it.top < e.y + lh / 2 && it.bottom > e.y - lh / 2 && it.right <= e.right && it.right > frame.left - Tuning.ALT_TAPE_BOX_WIDTH_DP * 2 * d }
            .maxOfOrNull { it.right + Tuning.ALT_TAPE_VS_BAR_GAP_DP * d }
        val edges = (wpEdges + marks).map { it.copy(minLeft = minLeft(it)) }
        // 印と同じ高さの目盛りのラベルは書かない（印の文字と重ねない）
        val labelHh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_LABEL_SP, m) / 2
        val ticks = if (marks.isEmpty()) ticks0 else ticks0.map { k ->
            if (k.label != null && marks.any { abs(it.y - k.labelY) < lh / 2 + labelHh }) k.copy(label = null) else k
        }
        return AltTapeDraw(frame, stale, c.tape, ticks, box, vsBar, arrow, wpMark, ground, sea, edges, labelRight)
    }

    /**
     * 高度の表示の全体が ON か（ON なら画面外の矢印・文字の枠の右の縁をテープの左にする）。20261212-D01 から右の操作列は ON でも右端
     * （D01〜D02 はここで操作列を中央の枠の左へ動かした）
     */
    fun isOn(state: NavState): Boolean = state.settings.altTape.on

    /** 目盛りのラベルの右の端 [px]: V/S のバーの左（バーとすき間の分だけテープの左） */
    fun labelRight(frame: HudRect, density: Float): Float =
        frame.left - (Tuning.ALT_TAPE_VS_BAR_GAP_DP + Tuning.ALT_TAPE_VS_BAR_DP + Tuning.ALT_TAPE_LABEL_GAP_DP) * density

    /**
     * WP の名前・矢印の文字・予測の距離環の文字を置かない所: テープと V/S のバー（上から下まで）、中央の枠。
     * 目盛りのラベル・端の文字は入れない（地図の上の文字と重なってよい）
     */
    fun keepOut(t: AltTapeDraw, density: Float): List<HudRect> = listOfNotNull(
        HudRect(t.frame.left - (Tuning.ALT_TAPE_VS_BAR_GAP_DP + Tuning.ALT_TAPE_VS_BAR_DP) * density, t.frame.top, t.frame.right, t.frame.bottom),
        t.box?.rect,
    )

    /**
     * テープの枠: 画面の右端（すき間 EDGE_GAP）、数値の欄の下端から、右の操作列の上の端（reserved.rightSpan の上。20261212-D01）の
     * END_GAP 上まで。操作列がない（reserved.right が 0 か rightSpan がない）ときは下の重ねた表示の上まで。高さが足りなければ null
     */
    fun frame(rect: HudRect, reserved: HudInsets, numberBands: List<ClosedFloatingPointRange<Float>>, density: Float): HudRect? {
        val right = rect.right - Tuning.ALT_TAPE_EDGE_GAP_DP * density
        val left = right - Tuning.ALT_TAPE_WIDTH_DP * density
        val top = maxOf(numberBands.maxOfOrNull { it.endInclusive } ?: rect.top, rect.top + reserved.top) + Tuning.ALT_TAPE_END_GAP_DP * density
        val columnTop = reserved.rightSpan?.start?.takeIf { reserved.right > 0f } ?: Float.MAX_VALUE
        val bottom = minOf(rect.bottom - reserved.bottom, columnTop) - Tuning.ALT_TAPE_END_GAP_DP * density
        if (bottom - top < MIN_HEIGHT_DP * density || left < rect.left) return null
        return HudRect(left, top, right, bottom)
    }

    /**
     * ラベルの刻み [m]: 目盛りの幅 ÷ 3 以上の、いちばん小さい切りのいい値（1・2・5 × 10 の累乗）。テープの中のラベルのある目盛りは 2〜3 本になる
     * （中央の枠に重なるラベルは書かないので、ラベルの文字は中央の枠と合わせて 2〜3 個）
     * （幅 20 m → 10 m、50 → 20、100 → 50、200 → 100、500 → 200、1000 → 500、2000 → 1000、5000 → 2000）
     */
    fun labelStepM(spanM: Int): Int {
        val want = spanM / 3.0
        var p = 10.0.pow(floor(log10(want)))
        while (true) {
            for (f in intArrayOf(1, 2, 5)) if (f * p >= want - 1e-9) return (f * p).roundToLong().toInt().coerceAtLeast(1)
            p *= 10
        }
    }

    /** 細かい目盛りの刻み [m]: ラベルの刻みの 1/5（刻みが 2 の付く値なら 1/4） */
    fun minorStepM(labelStep: Int): Int {
        val lead = labelStep / 10.0.pow(floor(log10(labelStep.toDouble()))).roundToLong()
        return (if (lead == 2L) labelStep / 4 else labelStep / 5).coerceAtLeast(1)
    }

    private fun ticks(
        alt: Double, span: Int, frame: HudRect, y: (Double) -> Float, box: AltBox?, labelRight: Float, avoid: List<HudRect>, m: HudMetrics,
    ): List<AltTick> {
        val step = labelStepM(span)
        val minor = minorStepM(step)
        val lo = ceil((alt - span / 2.0) / minor).toLong()
        val hi = floor((alt + span / 2.0) / minor).toLong()
        val labelHh = HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_LABEL_SP, m) / 2
        val out = mutableListOf<AltTick>()
        for (i in lo..hi) {
            val v = i * minor
            val yy = y(v.toDouble())
            if (yy < frame.top - 0.5f || yy > frame.bottom + 0.5f) continue
            val major = v % step == 0L
            // ラベルは中央の枠（NO FIX は出さない = box が null）と重ならない所だけ。テープの上下の端の目盛りのラベルは、テープの中へずらして書く。
            // ラベルはテープの左に右寄せ。操作列のボタン（avoid）にかかるラベルは書かない（20261211-D01）
            val ly = yy.coerceIn(frame.top + labelHh, frame.bottom - labelHh)
            val text = v.toString()
            val hw = HudSceneBuilder.textBlockBox(listOf(text), P(0f, 0f), Tuning.ALT_TAPE_LABEL_SP, m).hw
            val lr = HudRect(labelRight - 2 * hw, ly - labelHh, labelRight, ly + labelHh)
            val label = if (!major || box == null) null
            else text.takeIf {
                abs(ly - (box.rect.top + box.rect.bottom) / 2) > (box.rect.bottom - box.rect.top) / 2 + labelHh &&
                    avoid.none { a -> a.left < lr.right && lr.left < a.right && a.top < lr.bottom && lr.top < a.bottom }
            }
            out += AltTick(yy.coerceIn(frame.top, frame.bottom), major, label, ly)
        }
        return out
    }

    /** テープを置く高さの下限 [dp]（これより低い画面では出さない） */
    private const val MIN_HEIGHT_DP = 80f
}

/**
 * 高度の表示（20261210-D03）の描くもの [px]。frame はテープの枠。tape はテープの部品（背景・枠・目盛り・中央の枠）を描くか。
 * stale は NO FIX（テープを灰色に）。wpMark は次の WP の標高の三角の高さ（テープの中のときだけ）。edges は端の文字（文字は描く側で作る）。
 * labelRight は目盛りのラベルの右の端（20261211-D01 からテープの左に書く）
 */
data class AltTapeDraw(
    val frame: HudRect,
    val stale: Boolean,
    val tape: Boolean,
    val ticks: List<AltTick>,
    val box: AltBox?,
    val vsBar: AltVsBar?,
    val arrow: AltArrow?,
    val wpMark: Float?,
    val ground: AltSurface?,
    val sea: AltSurface?,
    val edges: List<AltEdge>,
    val labelRight: Float = frame.left,
)

/** 目盛り 1 本: 高さ・ラベルのある目盛りか・ラベル（中央の枠に重なる・NO FIX は null）・ラベルの中心の高さ（テープの端ではテープの中へずらす） */
data class AltTick(val y: Float, val major: Boolean, val label: String?, val labelY: Float = y)

/** 中央の枠と、その中の文字（今の高度。NO FIX は「---」） */
data class AltBox(val rect: HudRect, val text: String)

/** V/S のバー: 左右・0 の線の高さ・先の高さ。up は上り（緑）か、下り（黄） */
data class AltVsBar(val left: Float, val right: Float, val zeroY: Float, val endY: Float, val up: Boolean)

/** 矢印（シアン）: x・始まり（中央の枠の縁）・先 */
data class AltArrow(val x: Float, val fromY: Float, val toY: Float)

/** 地表面・海面: 境目の線の高さ（テープの上より上なら null）、塗る所の上の端（ここからテープの下まで）、地表面の線の色 */
data class AltSurface(val lineY: Float?, val fillTop: Float, val ink: GroundInk)

/** 端の文字と印の種類: ▲ WP・▼ WP（テープの上下の端）・▶AGL（地表面の高さ）・▶MSL（海面の高さ）。20261212-D01 から前の ▼ 地表・AGL・▼ 海面はない */
enum class AltEdgeKind { WP_UP, WP_DOWN, AGL, MSL }

/**
 * 端の文字・印（right は文字の右の端、y は中心の高さ（AGL / MSL の印は指す高さ）。value は m の整数（AGL は地上高、MSL は今の高度）。
 * AGL は地表面の線の色）
 */
data class AltEdge(val kind: AltEdgeKind, val value: Int?, val ink: GroundInk, val right: Float = 0f, val y: Float = 0f, val minLeft: Float? = null)
