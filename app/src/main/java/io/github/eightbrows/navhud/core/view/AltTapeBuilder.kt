package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.AglNegative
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
 * 地表面・次の WP の標高・海面は「80 AGL ▶」「410 WP ▶」「SEA ▶」の印でテープの左から指し、中央の枠の近くなら枠の外へ押し出す（20261212-D03。
 * 20261212-D04 から端に止めた印は ▲（上の端）・▼（下の端）。20261212-D10 から数字が左・名前が右（前は「AGL 80 ▶」））。
 * 目盛りの数字と印の文字の大きさは設定（altLabelPct・altMarkPct。20261212-D10。中央の枠の数字には効かない）で、重ならないための高さもそれに合わせる。
 * 予測の矢印はテープの左の外側（V/S のバーの左。20261212-D10）。描く順は AltTapeLayer（矢印 → 印）。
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
        // 目盛りのラベル・印の文字の大きさ（20261212-D10 から設定。どちらも中央の枠には効かない）
        val labelSp = Tuning.ALT_TAPE_LABEL_SP * state.settings.altLabelPct / 100f
        val markSp = Tuning.ALT_TAPE_EDGE_SP * state.settings.altMarkPct / 100f
        val labelRight = labelRight(frame, d, c.arrow)
        val ticks0 = if (!c.tape) emptyList() else ticks(alt, ts.spanM, frame, ::y, if (stale) null else box, labelRight, avoid, labelSp, m)

        // V/S のバー: テープのすぐ左（目盛りのラベルとの間）。0 の線（中央の高さ）から、上りは上・下りは下へ（振れ幅で端まで）
        val vsBar = if (!c.vsBar || vsMps == null) null else {
            val r = Tuning.ALT_TAPE_VS_BAR_GAP_DP * d
            val ratio = AltTape.vsBarRatio(vsMps, c.vsFullMps)
            AltVsBar(frame.left - r - Tuning.ALT_TAPE_VS_BAR_DP * d, frame.left - r, cy, (cy - ratio * frame.height / 2).toFloat(), vsMps >= 0)
        }

        // 矢印: 中央の枠（テープが OFF なら中央の高さ）から、矢印の秒数後の高度まで（テープの端で止める）。短すぎれば描かない。
        // 20261212-D10 からテープの左の外側（V/S のバーの左）
        val arrow = if (!c.arrow || vsMps == null) null else {
            val tip = AltTape.arrowTipM(alt, vsMps, c.arrowSec)!!
            val toY = y(tip).coerceIn(frame.top, frame.bottom)
            val edge = box?.let { (it.rect.bottom - it.rect.top) / 2 } ?: 0f
            val fromY = if (toY < cy) cy - edge else cy + edge
            val len = if (toY < cy) fromY - toY else toY - fromY
            if (len < Tuning.ALT_TAPE_ARROW_MIN_DP * d) null else AltArrow(frame.left - Tuning.ALT_TAPE_ARROW_X_DP * d, fromY, toY)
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

        // 地表面・海面・次の WP の標高の印（20261212-D02。20261212-D10 から「数字 名前 ▶」で、海面は数字なしの「SEA ▶」）:
        // 「80 AGL ▶」「SEA ▶」「410 WP ▶」を三角がテープの左の縁に接するように書き、▶ でその高さを指す。テープの外なら端に止める
        // （WP は上の外なら上の端・下の外なら下の端、AGL は下の端、SEA は下の外なら下の端・上の外（0 m 未満にいる）なら上の端）。
        // 指す高さが中央の枠の近く（枠の上下の範囲 + 文字の高さの半分）なら枠の外へ押し出し、上なら枠のすぐ上、下か同じならすぐ下（▶ のまま）。
        // 同じ側に 2 つ以上あれば今の高度に近い順に枠から外へ 1 行ずつ。重なるときは SEA を AGL のすぐ下、WP は空いている行へ 1 行ずつずらす
        // （下の端では下から SEA・AGL・WP）。20261212-D04 から三角は、指す高さがテープの範囲の中なら ▶、上の端を越えたら ▲、下の端を越えたら ▼
        // （端に止めた印。押し出した印は範囲の中なので ▶）。
        // 20261212-D10: 1 行の高さ lh は印の文字の大きさに合わせる。100% より大きいときは、大きくなった分（上下の半分ずつ）だけ印の置ける範囲の端を
        // テープの中へ寄せて、端の印が数値の欄・右の操作列へ 100% のときより張り出さないようにする（目盛りのラベルの端と同じ考え方）
        val lh = HudSceneBuilder.lineHeight(markSp, m)
        val endPad = ((lh - HudSceneBuilder.lineHeight(Tuning.ALT_TAPE_EDGE_SP, m)) / 2).coerceAtLeast(0f)
        val endTop = frame.top + endPad
        val endBottom = frame.bottom - endPad
        val near = valueHh + lh / 2  // 中央の高さからこの距離より近い印は押し出す（文字が中央の枠にかからないように）
        class Want(val kind: AltEdgeKind, val value: Int?, val ink: GroundInk, val y: Float, val dir: Push?, val awayM: Double, val arrow: AltMarkArrow = AltMarkArrow.RIGHT)
        // 指す高さ（端に止める前）から三角
        fun arrowOf(yRaw: Float) = if (yRaw < frame.top) AltMarkArrow.UP else if (yRaw > frame.bottom) AltMarkArrow.DOWN else AltMarkArrow.RIGHT
        val wants = mutableListOf<Want>()
        // AGL: 設定「AGL のマイナス」に従う（数値の欄と同じ値）。マイナスなら「0 にする」は 0 で枠のすぐ下、「出す」はマイナスのまま枠のすぐ上
        // （dir は押し出す向き: UP は枠のすぐ上、DOWN はすぐ下、null は押し出さない）
        if (groundY != null && agl != null) {
            val r = Math.round(agl)
            when {
                r < 0 && state.settings.aglNegative == AglNegative.ZERO -> wants += Want(AltEdgeKind.AGL, 0, groundInk, cy, Push.DOWN, 0.0)
                r < 0 -> wants += Want(AltEdgeKind.AGL, r.toInt(), groundInk, cy, Push.UP, -agl)
                else -> {
                    val yg = y(groundM!!)
                    wants += Want(AltEdgeKind.AGL, r.toInt(), groundInk, yg.coerceIn(endTop, endBottom), if (abs(yg - cy) < near) Push.DOWN else null, agl, arrowOf(yg))
                }
            }
        }
        // SEA: 海面（標高 0 m）。数字は付けない（海面までの高さは中央の枠の高度と同じ）
        if (c.sea && !stale) {
            val ys = y(0.0)
            wants += Want(AltEdgeKind.SEA, null, GroundInk.NORMAL, ys.coerceIn(endTop, endBottom),
                if (abs(ys - cy) >= near) null else if (alt < 0) Push.UP else Push.DOWN, abs(alt), arrowOf(ys))
        }
        // WP: 次の WP の標高。テープの中ならマゼンタの三角（テープの右の縁から左向き）も前と同じく描く
        val wpElev = ts.wpElevM
        var wpMark: Float? = null
        if (c.wpMark && !stale && wpElev != null) {
            val yw = y(wpElev)
            if (yw >= frame.top && yw <= frame.bottom) wpMark = yw
            wants += Want(AltEdgeKind.WP, Math.round(wpElev).toInt(), GroundInk.NORMAL, yw.coerceIn(endTop, endBottom),
                if (abs(yw - cy) >= near) null else if (wpElev > alt) Push.UP else Push.DOWN, abs(wpElev - alt), arrowOf(yw))
        }
        val placed = mutableListOf<AltEdge>()
        fun mark(w: Want, yy: Float, pushed: Boolean) = AltEdge(w.kind, w.value, w.ink, frame.left, yy, pushed = pushed, arrow = if (pushed) AltMarkArrow.RIGHT else w.arrow)
        // 押し出す印: 今の高度に近い順に、枠のすぐ上（下）から外へ 1 行ずつ
        for (dir in Push.entries) {
            wants.filter { it.dir == dir }.sortedBy { it.awayM }.forEachIndexed { i, w ->
                val yy = if (dir == Push.UP) cy - near - i * lh else cy + near + i * lh
                placed += mark(w, yy, true)
            }
        }
        // 置ける高さ: テープの上下の端の間で、中央の枠の近くでなく、ほかの印と 1 行以上離れている
        fun free(yy: Float, except: AltEdge? = null) = yy >= endTop - 0.01f && yy <= endBottom + 0.01f && abs(yy - cy) >= near - 0.01f &&
            placed.none { it !== except && abs(it.y - yy) < lh - 0.01f }
        // 重なるときのずらし方: 1 行ずつ、まず中央の枠から離れる向き（端に止めたものはテープの中の向き）、次に逆の向き
        fun resolve(y0: Float): Float {
            if (free(y0)) return y0
            val first = if (y0 >= endBottom - 0.01f) -1f else if (y0 <= endTop + 0.01f) 1f else if (y0 > cy) 1f else -1f
            for (k in 1..MAX_SHIFT_LINES) for (s in floatArrayOf(first, -first)) {
                val yy = y0 + s * k * lh
                if (free(yy)) return yy
            }
            return y0
        }
        val aglW = wants.firstOrNull { it.kind == AltEdgeKind.AGL && it.dir == null }
        val aglE = aglW?.let { mark(it, resolve(it.y), false) }?.also { placed += it }
        wants.firstOrNull { it.kind == AltEdgeKind.SEA && it.dir == null }?.let { w ->
            var yy = w.y
            // SEA が AGL と重なるときは AGL のすぐ下（下の端より下になるなら、SEA を下の端・AGL をその 1 行上に）
            if (aglE != null && abs(yy - aglE.y) < lh) {
                yy = aglE.y + lh
                if (yy > endBottom + 0.01f) {
                    yy = endBottom
                    placed[placed.indexOf(aglE)] = aglE.copy(y = endBottom - lh)
                }
                if (!free(yy)) yy = resolve(yy)
            } else yy = resolve(yy)
            placed += mark(w, yy, false)
        }
        wants.firstOrNull { it.kind == AltEdgeKind.WP && it.dir == null }?.let { w -> placed += mark(w, resolve(w.y), false) }
        val marks = placed.toList()

        // 20261211-D02: 端の文字の左の端は、同じ高さにあるボタン（avoid）の右の端まで（minLeft。文字がそれより長いときは、画面の側が
        // 文字を小さくして収める）。20261212-D01 からテープは操作列の上で止まるので、ふつうはかからない
        fun minLeft(e: AltEdge): Float? = avoid
            .filter { it.top < e.y + lh / 2 && it.bottom > e.y - lh / 2 && it.right <= e.right && it.right > frame.left - Tuning.ALT_TAPE_BOX_WIDTH_DP * 2 * d }
            .maxOfOrNull { it.right + Tuning.ALT_TAPE_VS_BAR_GAP_DP * d }
        val edges = marks.map { it.copy(minLeft = minLeft(it)) }
        // 印（押し出した印も）と同じ行の目盛りのラベルは書かない（印の文字と重ねない）
        val labelHh = HudSceneBuilder.lineHeight(labelSp, m) / 2
        val ticks = if (marks.isEmpty()) ticks0 else ticks0.map { k ->
            if (k.label != null && marks.any { abs(it.y - k.labelY) < lh / 2 + labelHh }) k.copy(label = null) else k
        }
        return AltTapeDraw(frame, stale, c.tape, ticks, box, vsBar, arrow, wpMark, ground, sea, edges, labelRight, labelSp, markSp)
    }

    /**
     * 高度の表示の全体が ON か（ON なら画面外の矢印・文字の枠の右の縁をテープの左にする）。20261212-D01 から右の操作列は ON でも右端
     * （D01〜D02 はここで操作列を中央の枠の左へ動かした）
     */
    fun isOn(state: NavState): Boolean = state.settings.altTape.on

    /**
     * 目盛りのラベルの右の端 [px]: V/S のバーの左。矢印の部品が ON なら矢印（矢じり）の左（20261212-D10。矢印と数字を重ねない。
     * 矢印が出ていないときも同じ所に置き、数字が左右に動かないようにする）
     */
    fun labelRight(frame: HudRect, density: Float, arrow: Boolean): Float {
        val bar = Tuning.ALT_TAPE_VS_BAR_GAP_DP + Tuning.ALT_TAPE_VS_BAR_DP
        val left = if (arrow) maxOf(bar, Tuning.ALT_TAPE_ARROW_X_DP + Tuning.ALT_TAPE_ARROW_HEAD_DP * ARROW_HEAD_HALF) else bar
        return frame.left - (left + Tuning.ALT_TAPE_LABEL_GAP_DP) * density
    }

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
        alt: Double, span: Int, frame: HudRect, y: (Double) -> Float, box: AltBox?, labelRight: Float, avoid: List<HudRect>,
        labelSp: Float, m: HudMetrics,
    ): List<AltTick> {
        val step = labelStepM(span)
        val minor = minorStepM(step)
        val lo = ceil((alt - span / 2.0) / minor).toLong()
        val hi = floor((alt + span / 2.0) / minor).toLong()
        val labelHh = HudSceneBuilder.lineHeight(labelSp, m) / 2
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
            val hw = HudSceneBuilder.textBlockBox(listOf(text), P(0f, 0f), labelSp, m).hw
            val lr = HudRect(labelRight - 2 * hw, ly - labelHh, labelRight, ly + labelHh)
            val label = if (!major || box == null) null
            else text.takeIf {
                abs(ly - (box.rect.top + box.rect.bottom) / 2) > (box.rect.bottom - box.rect.top) / 2 + labelHh &&
                    avoid.none { a -> a.left < lr.right && lr.left < a.right && a.top < lr.bottom && lr.top < a.bottom }
            }
            out += AltTick(yy.coerceIn(frame.top, frame.bottom), major, label, ly)
        }
        // 20261212-D10: 文字を大きくして、端でテープの中へずらしたラベルが隣のラベルにかかるときは、中央から遠い方を書かない
        val cy = (frame.top + frame.bottom) / 2
        val kept = mutableListOf<AltTick>()
        for (t in out.filter { it.label != null }.sortedBy { abs(it.labelY - cy) }) if (kept.none { abs(it.labelY - t.labelY) < 2 * labelHh }) kept += t
        return out.map { t -> if (t.label != null && kept.none { it === t }) t.copy(label = null) else t }
    }

    /** テープを置く高さの下限 [dp]（これより低い画面では出さない） */
    private const val MIN_HEIGHT_DP = 80f

    /** 矢じりの横の半分の幅（矢じりの大きさに対する割合。画面の描き方と同じ） */
    const val ARROW_HEAD_HALF = 0.6f

    /**
     * 印の文字の部品（20261212-D10）: 左から 数字 → 名前 → 三角（「80 AGL ▶」「410 WP ▲」「-29 AGL ▶」）。海面は数字なしの「SEA ▼」など。
     * 三角は AltEdge.arrow（範囲の中 ▶・上の端を越えた ▲・下の端を越えた ▼）。日本語・英語とも同じ書き方（前は「AGL 80 ▶」）
     */
    fun markParts(e: AltEdge): AltMarkParts = AltMarkParts(e.value?.toString(), e.kind.name, e.arrow.glyph)

    /** 印の文字を 1 行にしたもの（「80 AGL ▶」） */
    fun markText(e: AltEdge): String = markParts(e).let { listOfNotNull(it.number, it.name, it.arrow).joinToString(" ") }

    /**
     * 印の部品の置き場所（20261212-D10）: 三角の右の縁がテープの左の縁 right、名前はその左の決まった幅の列（nameW は AGL・SEA・WP のいちばん長い幅）の
     * 左寄せ、数字は名前の列のすぐ左に右寄せ。数字の桁数・名前の長さによらず、三角・名前の始まり・数字の右の縁が縦にそろう。
     * arrowW は三角 3 種のいちばん長い幅、spaceW は空白 1 つの幅
     */
    fun markColumns(right: Float, nameW: Float, arrowW: Float, spaceW: Float): AltMarkColumns {
        val nameLeft = right - arrowW - spaceW - nameW
        return AltMarkColumns(numberRight = nameLeft - spaceW, nameLeft = nameLeft, arrowRight = right)
    }

    /** 重なる印をずらす行の数の上限 */
    private const val MAX_SHIFT_LINES = 12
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
    /** 目盛りのラベル・印の文字の大きさ [sp]（20261212-D10。設定の % を掛けたあと） */
    val labelSp: Float = Tuning.ALT_TAPE_LABEL_SP,
    val markSp: Float = Tuning.ALT_TAPE_EDGE_SP,
)

/**
 * 描く順（先のものが奥。20261212-D10）: テープ（地・塗り・目盛りの線・枠）→ 目盛りのラベル → WP の三角 → V/S のバー → 矢印 → 中央の枠 → 印。
 * 画面の側はこの並びのとおりに描く。印は矢印より前
 */
enum class AltTapeLayer { TAPE, LABELS, WP_MARK, VS_BAR, ARROW, BOX, MARKS }

/** 印の部品: 数字（海面は null）・名前・三角（20261212-D10） */
data class AltMarkParts(val number: String?, val name: String, val arrow: String)

/** 印の部品の置き場所 [px]: 数字の右の縁・名前の左の縁・三角の右の縁（20261212-D10） */
data class AltMarkColumns(val numberRight: Float, val nameLeft: Float, val arrowRight: Float)

/** 目盛り 1 本: 高さ・ラベルのある目盛りか・ラベル（中央の枠に重なる・NO FIX は null）・ラベルの中心の高さ（テープの端ではテープの中へずらす） */
data class AltTick(val y: Float, val major: Boolean, val label: String?, val labelY: Float = y)

/** 中央の枠と、その中の文字（今の高度。NO FIX は「---」） */
data class AltBox(val rect: HudRect, val text: String)

/** V/S のバー: 左右・0 の線の高さ・先の高さ。up は上り（緑）か、下り（黄） */
data class AltVsBar(val left: Float, val right: Float, val zeroY: Float, val endY: Float, val up: Boolean)

/** 矢印（シアン）: x（テープの左の外側。20261212-D10）・始まり（中央の枠の縁）・先 */
data class AltArrow(val x: Float, val fromY: Float, val toY: Float)

/** 地表面・海面: 境目の線の高さ（テープの上より上なら null）、塗る所の上の端（ここからテープの下まで）、地表面の線の色 */
data class AltSurface(val lineY: Float?, val fillTop: Float, val ink: GroundInk)

/**
 * 印の種類（20261212-D02。20261212-D03 に海面を MSL（今の高度の数字）から SEA（数字なし）にした）: AGL（地表面の高さ）・SEA（海面の高さ）・
 * WP（次の WP の標高）
 */
enum class AltEdgeKind { AGL, SEA, WP }

/**
 * 印の三角（20261212-D04）: RIGHT ▶（指す高さがテープの範囲の中。中央の枠の近くから押し出した印も）・UP ▲（上の端を越えたので上の端に止めた）・
 * DOWN ▼（下の端を越えたので下の端に止めた）
 */
enum class AltMarkArrow(val glyph: String) { RIGHT("▶"), UP("▲"), DOWN("▼") }

/** 中央の枠の外へ押し出す向き（UP は枠のすぐ上、DOWN はすぐ下） */
private enum class Push { UP, DOWN }

/**
 * 印「数字 名前 ▶」（20261212-D10 から数字が左。right は三角の右の端（テープの左の縁）、y は文字の中心の高さ（▶ が指す高さ。テープの外なら端、
 * pushed なら中央の枠のすぐ上か下）。value は m の整数（AGL は地上高（設定「AGL のマイナス」に従う）、WP は WP の標高、SEA は null）。
 * AGL は地表面の線の色）
 */
data class AltEdge(
    val kind: AltEdgeKind, val value: Int?, val ink: GroundInk, val right: Float = 0f, val y: Float = 0f, val minLeft: Float? = null,
    val pushed: Boolean = false,
    /** 三角（20261212-D04） */
    val arrow: AltMarkArrow = AltMarkArrow.RIGHT,
)
