package io.github.eightbrows.navhud.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.GroundInk
import io.github.eightbrows.navhud.core.view.AltMarkArrow
import io.github.eightbrows.navhud.core.view.AltMarkKind
import io.github.eightbrows.navhud.core.view.AltTapeBuilder
import io.github.eightbrows.navhud.core.view.AltTapeDraw
import io.github.eightbrows.navhud.core.view.AltTapeLayer
import io.github.eightbrows.navhud.core.view.AltTickKind
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.Ink
import io.github.eightbrows.navhud.core.view.LineDash
import io.github.eightbrows.navhud.core.view.MapLabel
import io.github.eightbrows.navhud.core.view.MapMark
import io.github.eightbrows.navhud.core.view.MarkShape
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.Polyline
import io.github.eightbrows.navhud.core.view.PredictRingKind
import io.github.eightbrows.navhud.core.view.Segment
import io.github.eightbrows.navhud.core.view.TrackPlane
import io.github.eightbrows.navhud.core.view.WpMark

/*
 * HUD を描く順番と描き方（色・太さ・点線・文字）。座標は core（HudSceneBuilder）で計算済みのものを使う。
 * 描く先は HudPainter（画面でも、テストの書き出しでも同じ順に描く）
 */

/**
 * HUD の全部: 地図のもの（drawScene）→ 高度の表示（いちばん上）。
 * @param ringSp 距離環の数字の大きさ [sp]、predictSp 予測の距離環の文字の大きさ [sp]
 */
fun HudPainter.drawHud(
    scene: HudScene, density: Float, buttonAlpha: Float, ringSp: Float, predictSp: Float, altFillPct: Int,
    /** 線の描き方と道筋の作り置き（画面ごとに 1 つ。渡さなければ毎回作る） */
    cache: HudDrawCache = HudDrawCache(),
) {
    val st = cache.styles(density)
    drawScene(scene, st, cache, buttonAlpha, HudTextStyle(ringSp), HudTextStyle(predictSp))
    scene.altTape?.let { t -> drawAltTape(t, st, altFillPct) }
}

/**
 * 線の描き方（太さ・端・角・点線）の作り置き。画面の密度が同じなら同じものを使う（描く先は、作ったものを覚えて使い回す）
 */
class HudStyles(val density: Float) {
    private val strokes = HashMap<StrokeKey, HudStroke>()

    private data class StrokeKey(val width: Float, val cap: StrokeCap, val join: StrokeJoin, val dash: HudDash?)

    /** 線の描き方。同じ値なら同じもの（点線は下の作り置きを渡す） */
    fun stroke(width: Float, cap: StrokeCap = StrokeCap.Butt, join: StrokeJoin = StrokeJoin.Miter, dash: HudDash? = null): HudStroke =
        strokes.getOrPut(StrokeKey(width, cap, join, dash)) { HudStroke(width, cap, join, dash) }

    private fun dash(on: Float, off: Float) = HudDash(floatArrayOf(on * density, off * density))

    val thin = Tuning.LINE_THIN_DP * density
    val bold = Tuning.LINE_BOLD_DP * density

    /** 無効な WP の線と印の破線・次の WP への線の長い破線 */
    val dashed = dash(Tuning.DASH_ON_DP, Tuning.DASH_OFF_DP)
    val longDash = dash(Tuning.ACTIVE_DASH_ON_DP, Tuning.ACTIVE_DASH_OFF_DP)

    /** 地図の WP どうしをつなぐ線（まだ到達していない WP の間）の細かい破線と太さ */
    val wpLineDash = dash(Tuning.WP_LINE_DASH_ON_DP, Tuning.WP_LINE_DASH_OFF_DP)
    val wpLine = Tuning.WP_LINE_DP * density

    /** 背景地図の線の種類（実線と、滑走路の延長線の短い破線は入れない） */
    val mapDashes: Map<LineDash, HudDash> = mapOf(
        LineDash.DOT to dash(Tuning.BASEMAP_PREF_DASH_ON_DP, Tuning.BASEMAP_PREF_DASH_OFF_DP),
        LineDash.FINE_DOT to dash(Tuning.BASEMAP_FINE_DOT_ON_DP, Tuning.BASEMAP_FINE_DOT_OFF_DP),
        LineDash.DASH to dash(Tuning.BASEMAP_DASH_ON_DP, Tuning.BASEMAP_DASH_OFF_DP),
        LineDash.LONG_DASH to dash(Tuning.BASEMAP_LONG_DASH_ON_DP, Tuning.BASEMAP_LONG_DASH_OFF_DP),
    )
    val runwayExtDash = dash(Tuning.BASEMAP_RUNWAY_EXT_DASH_DP, Tuning.BASEMAP_RUNWAY_EXT_DASH_DP)
    val wpRingDash = HudDash(Tuning.WP_RING_DASH_DP.map { it * density }.toFloatArray())
    val predictRingDash = dash(Tuning.PREDICT_RING_DASH_ON_DP, Tuning.PREDICT_RING_DASH_OFF_DP)
    val keepRingDots = HudDash(floatArrayOf(0.01f, (Tuning.PREDICT_KEEP_RING_LINE_DP + Tuning.PREDICT_KEEP_RING_DOT_GAP_DP) * density))

    /** HUD の文字の黒のふち */
    val textOutline = HudTextDraw.Outline(Tuning.TEXT_OUTLINE_DP * density)
}

/**
 * HUD を描くときの作り置き（画面ごとに 1 つ）: 線の描き方（HudStyles）と、背景地図・軌跡の道筋。
 * core の覚え（HudSceneCache）が前の背景地図・軌跡をそのまま返したとき（同じ一覧）は、前に作った道筋を使う
 */
class HudDrawCache {
    private var styles: HudStyles? = null
    private val keys = arrayOfNulls<Any>(SLOTS)
    private val values = arrayOfNulls<Any>(SLOTS)

    fun styles(density: Float): HudStyles = styles?.takeIf { it.density == density } ?: HudStyles(density).also {
        styles = it
        keys.fill(null)
        values.fill(null)
    }

    /** 置き場 slot の道筋: 元の一覧 key が前と同じもの（===）なら前に作ったもの */
    @Suppress("UNCHECKED_CAST")
    internal fun <T> paths(slot: Int, key: Any, make: () -> T): T {
        if (keys[slot] === key) return values[slot] as T
        return make().also {
            keys[slot] = key
            values[slot] = it
        }
    }

    internal companion object {
        const val MAP_LINES = 0
        const val MAP_AREAS = 1
        const val MAP_MARKS = 2
        const val TRAILS = 3
        const val TRACK_PLANE = 4
        const val SLOTS = 5
    }
}

private val LabelStyle = HudTextStyle(Tuning.LABEL_SP)

/** WP の文字: 地図上の名前・方位 / 画面外の矢印の距離・名前・方位 */
private val WpLabelStyle = HudTextStyle(Tuning.WP_LABEL_SP)
private val WpArrowLabelStyle = HudTextStyle(Tuning.WP_ARROW_LABEL_SP)

/** 高度の表示の文字: 目盛りのラベル・中央の枠の高度（太字）・印 */
private val AltValueStyle = HudTextStyle(Tuning.ALT_TAPE_VALUE_SP, bold = true)

/** 空港の略号の文字 */
private val MapCodeStyle = HudTextStyle(Tuning.BASEMAP_AIRPORT_CODE_SP)

/**
 * 飛行機の記号（上から見た形。機首が上）の右半分の点。記号の半分の大きさを 1 とした位置（下が +）。
 * 機首 → 胴体 → 主翼 → 胴体 → 水平尾翼 → 尾の中央。左半分は左右を入れ替えて逆の順にたどる
 */
private val PLANE_RIGHT_HALF = floatArrayOf(
    0f, -1.5f, 0.22f, -1.2f, 0.22f, -0.35f, 1.5f, 0.25f, 1.5f, 0.55f, 0.22f, 0.2f,
    0.22f, 0.9f, 0.65f, 1.2f, 0.65f, 1.45f, 0f, 1.3f,
)

/** 飛行機の記号の輪郭（右半分 → 左半分）の x, y の並び。描くたびに作らないよう、前もって作っておく */
private val PLANE_OUTLINE: FloatArray = run {
    val n = PLANE_RIGHT_HALF.size / 2
    val left = (n - 2 downTo 1).flatMap { listOf(-PLANE_RIGHT_HALF[2 * it], PLANE_RIGHT_HALF[2 * it + 1]) }
    PLANE_RIGHT_HALF + left.toFloatArray()
}

/**
 * 白抜きの飛行機（軍用の空港）の右半分の点。輪郭だけを描くので、細い所が線で埋まらないよう、胴体・翼・尾を太くした形
 * （胴体の幅 0.72、翼の付け根の幅 0.8。PLANE_RIGHT_HALF は 0.44・0.6）
 */
private val FAT_PLANE_RIGHT_HALF = floatArrayOf(
    0f, -1.5f, 0.36f, -1.1f, 0.36f, -0.45f, 1.5f, 0.2f, 1.5f, 0.65f, 0.36f, 0.35f,
    0.36f, 0.85f, 0.75f, 1.15f, 0.75f, 1.5f, 0f, 1.38f,
)

/** 白抜きの飛行機の輪郭の x, y の並び */
private val FAT_PLANE_OUTLINE: FloatArray = run {
    val n = FAT_PLANE_RIGHT_HALF.size / 2
    val left = (n - 2 downTo 1).flatMap { listOf(-FAT_PLANE_RIGHT_HALF[2 * it], FAT_PLANE_RIGHT_HALF[2 * it + 1]) }
    FAT_PLANE_RIGHT_HALF + left.toFloatArray()
}

/** 飛行機の記号の幅（翼の端から端まで）。PLANE_RIGHT_HALF の単位で 3（-1.5〜1.5） */
private const val PLANE_SPAN = 3f

/** 正三角形の高さ ÷ 底辺 */
private const val TRIANGLE_HEIGHT = 0.866f

/**
 * 背景地図の空港の敷地: 輪を 1 つの道筋にまとめ、半透明で 1 回で塗る（重なっても濃くならない。穴は偶奇の規則で抜ける）。
 * 色はランドマークの明るさの段（brightness）を HudColors.landmark で掛ける
 */
private fun HudPainter.drawMapAreas(areas: List<Polyline>, cache: HudDrawCache) {
    val groups = cache.paths(HudDrawCache.MAP_AREAS, areas) {
        val out = ArrayList<Pair<Polyline, HudPath>>()
        var i0 = 0
        while (i0 < areas.size) {
            val first = areas[i0]
            val path = HudPath(evenOdd = true)
            var i = i0
            while (i < areas.size && areas[i].ink == first.ink && areas[i].brightness == first.brightness) {
                path.addPolyline(areas[i].points, close = true)
                i++
            }
            out += first to path
            i0 = i
        }
        out
    }
    for ((first, path) in groups) drawPath(path, HudColors.landmark(first.ink, first.brightness))
}

/**
 * 背景地図の滑走路と延長線: 滑走路は実線（端は切りっぱなし）、延長線は短い破線。色はランドマークの明るさの段（brightness）を掛ける。
 * 数が少ない（全国で 132 本）ので、1 本ずつ描く
 */
private fun HudPainter.drawMapRunways(lines: List<Polyline>, st: HudStyles) {
    for (l in lines) {
        val a = l.points.first()
        val b = l.points.last()
        drawLine(a.x, a.y, b.x, b.y, HudColors.landmark(l.ink, l.brightness), st.stroke(l.widthDp * st.density, StrokeCap.Butt, dash = if (l.dash == LineDash.SHORT_DASH) st.runwayExtDash else null))
    }
}

/** 空港の略号の文字: 記号の右上に、黒のふち（HUD の文字と同じ Tuning.TEXT_OUTLINE_DP）を付けて描く */
private fun HudPainter.drawMapLabels(labels: List<MapLabel>, st: HudStyles) {
    val outline = st.textOutline
    for (l in labels) {
        val layout = measure(l.text, MapCodeStyle)
        val off = l.offsetDp * st.density
        val left = l.at.x + off
        val top = l.at.y - off - layout.height
        drawText(layout, left, top, HudColors.Background, outline)
        // 塗りは Fill を明示する（省くと、前の呼び出しの線の描き方が残って、文字が太い線になる）
        drawText(layout, left, top, HudColors.landmark(l.ink, l.brightness), HudTextDraw.Fill)
    }
}

/**
 * 背景地図の点（§8。ランドマークの記号。名前は描かない）: 空港の飛行機・山頂の三角。
 * 背景の線の上でも形が分かるよう、先に黒のふち（太い線）を描いてから塗る。
 * 空港は民間・軍用で分ける: 民間（大）は塗りつぶしにまわりの丸い輪、民間（小）は塗りつぶし、
 * 軍用は白抜き（内側を背景の黒で塗り、輪郭だけ色の線。外側に黒のふち）。
 * 色は線の明るさの段によらず、ランドマークの明るさの段（brightness）だけで変わる。同じ色・形・明るさが続く記号を 1 つの道筋にまとめて 1 回で描く
 * （記号ごとに物を作らない。記号が多いときに遅くなるため）
 */
private fun HudPainter.drawMapMarks(marks: List<MapMark>, st: HudStyles, cache: HudDrawCache) {
    val density = st.density
    // 同じ色・形・明るさが続く記号ごとに、記号の道筋と民間（大）の丸い輪の道筋
    val groups = cache.paths(HudDrawCache.MAP_MARKS, marks) {
        val out = ArrayList<Triple<MapMark, HudPath, HudPath>>()
        var i0 = 0
        while (i0 < marks.size) {
            val first = marks[i0]
            val path = HudPath()
            val rings = HudPath()
            var i = i0
            while (i < marks.size) {
                val m = marks[i]
                if (m.ink != first.ink || m.shape != first.shape || m.brightness != first.brightness) break
                i++
                val x = m.at.x
                val y = m.at.y
                when (m.shape) {
                    MarkShape.PLANE, MarkShape.PLANE_RING, MarkShape.PLANE_HOLLOW -> {
                        val r = m.sizeDp / PLANE_SPAN * density
                        val o = if (m.shape == MarkShape.PLANE_HOLLOW) FAT_PLANE_OUTLINE else PLANE_OUTLINE
                        path.moveTo(x + o[0] * r, y + o[1] * r)
                        for (k in 2 until o.size step 2) path.lineTo(x + o[k] * r, y + o[k + 1] * r)
                        path.close()
                        if (m.shape == MarkShape.PLANE_RING) {
                            val rr = Tuning.BASEMAP_AIRPORT_RING_RADIUS_DP * density
                            rings.addOval(x - rr, y - rr, x + rr, y + rr)
                        }
                    }
                    MarkShape.TRIANGLE -> {
                        // 頂点が上。at は高さの真ん中
                        val half = m.sizeDp / 2 * density
                        val h = m.sizeDp * TRIANGLE_HEIGHT * density
                        path.moveTo(x, y - h / 2)
                        path.lineTo(x + half, y + h / 2)
                        path.lineTo(x - half, y + h / 2)
                        path.close()
                    }
                }
            }
            out += Triple(first, path, rings)
            i0 = i
        }
        out
    }
    for ((first, path, rings) in groups) {
        val color = HudColors.landmark(first.ink, first.brightness)
        val outline = when (first.shape) {
            MarkShape.TRIANGLE -> Tuning.BASEMAP_PEAK_OUTLINE_DP
            else -> Tuning.BASEMAP_AIRPORT_OUTLINE_DP
        } * density
        when (first.shape) {
            MarkShape.PLANE_HOLLOW -> {
                // 白抜き: 輪郭の線（幅 line）の外側に黒のふち、内側は背景の黒で塗る（下の線が透けて形が崩れないように）
                val line = Tuning.BASEMAP_AIRPORT_HOLLOW_LINE_DP * density
                drawPath(path, HudColors.Background, st.stroke(line + outline * 2, join = StrokeJoin.Round))
                drawPath(path, HudColors.Background)
                drawPath(path, color, st.stroke(line, join = StrokeJoin.Round))
            }
            else -> {
                if (first.shape == MarkShape.PLANE_RING) {
                    val ringLine = Tuning.BASEMAP_AIRPORT_RING_LINE_DP * density
                    drawPath(rings, HudColors.Background, st.stroke(ringLine + outline * 2))
                    drawPath(rings, color, st.stroke(ringLine))
                }
                drawPath(path, HudColors.Background, st.stroke(outline * 2, join = StrokeJoin.Round))
                drawPath(path, color)
            }
        }
    }
}

/**
 * 軌跡の道筋。TrackPlane.View は平面の道筋（px。東 = +x、北 = −y。描くときに平行移動と回転で画面に置く）:
 * 全部の点（tail なし）は平面ごとに 1 回だけ作る（縮尺・画面の大きさ・軌跡・基準点が変わるまで同じもの）。再生済みの部分は、点の数と tail が変わるたびに作る
 */
private fun trailPath(t: Polyline, cache: HudDrawCache): HudPath {
    val v = t.points as? TrackPlane.View ?: return HudPath().apply { addPolyline(t.points) }
    val plane = v.plane
    fun planePath(count: Int, tail: Pair<Float, Float>?) = HudPath().apply {
        val k = plane.pxPerM
        for (i in 0 until count) {
            val x = (plane.es[i] * k).toFloat()
            val y = (-plane.ns[i] * k).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        tail?.let { (x, y) -> if (count == 0) moveTo(x, y) else lineTo(x, y) }
    }
    return if (v.count == plane.size && v.tail == null) cache.paths(HudDrawCache.TRACK_PLANE, plane) { planePath(plane.size, null) }
    else planePath(v.count, v.tailOnPlane())
}

private fun HudPainter.drawScene(
    scene: HudScene, st: HudStyles, cache: HudDrawCache, buttonAlpha: Float, ringStyle: HudTextStyle,
    /** 予測の距離環の文字（時間の環・1 本残す環・距離環に分）の形（距離環の数字 × 予測の距離環の文字の大きさ） */
    predictStyle: HudTextStyle,
) {
    val density = st.density
    val thin = st.thin
    val bold = st.bold

    fillAll(HudColors.Background)

    // 背景地図（いちばん下。距離環・方位の目盛り・軌跡・WP の線より下。§8）。線はレイヤの描く順に並んでいる。点は線の上
    // 線はレイヤの順に並んでいるので、同じ見た目（色・太さ・線の種類）が続く線を 1 つの道筋にまとめて 1 回で描く（線が多いときの描く手間を減らす）
    val lineGroups = cache.paths(HudDrawCache.MAP_LINES, scene.baseMap) {
        val out = ArrayList<Pair<Polyline, HudPath>>()
        var i0 = 0
        while (i0 < scene.baseMap.size) {
            val first = scene.baseMap[i0]
            val path = HudPath()
            var i = i0
            while (i < scene.baseMap.size) {
                val l = scene.baseMap[i]
                if (l.ink != first.ink || l.widthDp != first.widthDp || l.dash != first.dash || l.brightness != first.brightness) break
                path.addPolyline(l.points)
                i++
            }
            out += first to path
            i0 = i
        }
        out
    }
    for ((first, path) in lineGroups) {
        drawPath(path, HudColors.ofMap(first.ink, first.brightness), st.stroke(first.widthDp * density, join = StrokeJoin.Round, dash = st.mapDashes[first.dash]))
    }
    // ランドマーク（線の上）: 空港の敷地 → 記号 → 空港の略号
    drawMapAreas(scene.baseMapAreas, cache)
    // 滑走路と延長線: 敷地の上、記号の下
    drawMapRunways(scene.baseMapRunways, st)
    drawMapMarks(scene.baseMapMarks, st, cache)
    drawMapLabels(scene.baseMapLabels, st)

    for (a in scene.arcs) {
        // core の角度は「上が 0」、Canvas は「右が 0」
        drawArc(a.center.x - a.radius, a.center.y - a.radius, a.radius * 2, a.radius * 2, a.startDeg - 90f, a.sweepDeg, HudColors.ofMap(a.ink, a.brightness), st.stroke(thin))
    }
    // 軌跡（WP の線・印より下）。REPLAY の読み込んだ軌跡（TrackPlane.View）は、平面の道筋を平行移動と回転で画面に置く（20261216-D07）
    val trails = cache.paths(HudDrawCache.TRAILS, scene.trails) { scene.trails.map { t -> t to trailPath(t, cache) } }
    for ((t, path) in trails) {
        val color = HudColors.ofMap(t.ink)
        val stroke = st.stroke(t.widthDp * density, join = StrokeJoin.Round)
        val view = t.points as? TrackPlane.View
        if (view == null) drawPath(path, color, stroke)
        else transform(view.atX.toFloat(), view.atY.toFloat(), view.rotateDeg) { drawPath(path, color, stroke) }
    }
    fun segment(s: Segment) = drawLine(
        s.a.x, s.a.y, s.b.x, s.b.y, HudColors.ofMap(s.ink),
        st.stroke(
            when {
                s.bold -> bold
                s.fineDash -> st.wpLine
                else -> thin
            },
            dash = when {
                s.longDash -> st.longDash
                s.dashed -> st.dashed
                s.fineDash -> st.wpLineDash
                else -> null
            },
        ),
    )
    // WP の印（ひし形）と文字（名前。次の WP は 距離・名前・方位）。文字は core が決めた位置（null なら描かない）
    fun wpMark(w: WpMark) {
        val c = HudColors.ofMap(w.ink)
        val r = Tuning.WP_MARK_DP * density
        val path = HudPath().apply {
            moveTo(w.at.x, w.at.y - r)
            lineTo(w.at.x + r, w.at.y)
            lineTo(w.at.x, w.at.y + r)
            lineTo(w.at.x - r, w.at.y)
            close()
        }
        drawPath(path, c, st.stroke(bold, dash = if (w.dashed) st.dashed else null))
        w.nameAt?.let { drawLines(w.lines, it, w.linePx, c, WpLabelStyle) }
    }

    // 線: 方位目盛り・方位線・ラバーライン・WP を結ぶ線（次の WP への線は、あとで上に描く）
    for (s in scene.baseSegments) segment(s)
    // WP の環: WP の色（マゼンタ）の細い破線（1dp）。画面にかかる弧だけ（core が折れ線にした）。予測の距離環のすぐ下
    if (scene.wpRing.isNotEmpty()) {
        val stroke = st.stroke(Tuning.WP_RING_LINE_DP * density, dash = st.wpRingDash)
        for (arc in scene.wpRing) {
            if (arc.size < 2) continue
            drawPath(HudPath().apply { addPolyline(arc) }, HudColors.Active, stroke)
        }
    }
    // 予測の距離環: シアンの短い破線の円（1.5dp）と、「何分後」の文字（距離環の数字と同じ大きさ・シアン）。ラバーラインの上、予測の線の下
    // 画面に 1 本残す環はシアンの丸い点線（2dp）
    if (scene.predictRings.isNotEmpty()) {
        for (r in scene.predictRings) {
            val stroke = when (r.kind) {
                PredictRingKind.SET -> st.stroke(Tuning.PREDICT_RING_LINE_DP * density, dash = st.predictRingDash)
                PredictRingKind.KEEP -> st.stroke(Tuning.PREDICT_KEEP_RING_LINE_DP * density, cap = StrokeCap.Round, dash = st.keepRingDots)
            }
            drawCircle(r.center.x, r.center.y, r.radiusPx, HudColors.Predict, stroke)
        }
        for (r in scene.predictRings) {
            val at = r.labelAt ?: continue
            drawLabel(r.text, at, HudColors.Predict, predictStyle)
        }
    }
    // 距離環に分: 距離環と縦の線の交わりのすぐ右に、シアンの「2 min」
    for (d in scene.rangeMinutes) drawLabel(d.text, d.at, HudColors.Predict, predictStyle)
    // 予測の線（試験の表示）: ラバーラインの上に、シアンの折れ線（2dp・丸い角と端）と、何秒先かの目印の点（塗った丸）
    // 線は 4 つ目の距離環まで。画面の外の分は画面の縁で切る。先端にラバーラインと同じ形・大きさのシアンの三角印
    scene.predict?.let { pr ->
        clip(scene.rect.left, scene.rect.top, scene.rect.right, scene.rect.bottom) {
            if (pr.points.size >= 2) {
                drawPath(HudPath().apply { addPolyline(pr.points) }, HudColors.Predict, st.stroke(Tuning.PREDICT_LINE_DP * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            for (m in pr.marks) drawCircle(m.x, m.y, Tuning.PREDICT_MARK_DP * density, HudColors.Predict)
            pr.tip?.let { triangle(it.tip, it.angleDeg, it.sizePx, HudColors.Predict, st.stroke(bold)) }
        }
    }
    for (l in scene.labels) {
        // 距離環の数字は UI の色で、不透明度はボタンと同じ
        val c = HudColors.ofMap(l.ink).let { if (l.ink == Ink.RING_LABEL) it.copy(alpha = it.alpha * buttonAlpha) else it }
        drawLabel(l.text, l.at, c, if (l.small) ringStyle else LabelStyle)
    }

    // 次の WP 以外の WP の印と名前
    for (w in scene.otherWpMarks) wpMark(w)
    // 方位の三角（ARC の上部の方位マーカー、North Up の機首方位の三角）
    for (p in scene.pointers) triangle(p.tip, p.angleDeg, p.sizePx, HudColors.ofMap(p.ink), st.stroke(bold))
    // 次の WP の情報は、方位の三角・方位目盛りの文字・距離環の数字より上に描く（§6.1）:
    // 自機からの線 → 印と文字（距離・名前・方位）→ 画面外のときの文字（三角は描かない）
    for (s in scene.nextWpSegments) segment(s)
    for (w in scene.nextWpMarks) wpMark(w)
    for (a in scene.arrows) drawLines(a.lines, a.textAt, a.linePx, HudColors.ofMap(a.ink), WpArrowLabelStyle)

    // PAN のときの地図の中心の十字: 自機より下、ほかの全部より上
    scene.crosshair?.let { drawCrosshair(it, st) }

    val own = scene.ownShip ?: return
    val oc = HudColors.ofMap(own.ink)
    if (own.angleDeg == null) {
        drawCircle(own.at.x, own.at.y, Tuning.OWN_SHIP_CIRCLE_DP * density, oc, st.stroke(bold))
    } else {
        // 自機: 先端が機首方位を向く三角
        rotate(own.angleDeg, own.at.x, own.at.y) {
            val s = Tuning.OWN_SHIP_DP * density
            val path = HudPath().apply {
                moveTo(own.at.x, own.at.y - s * 1.3f)
                lineTo(own.at.x + s * 0.8f, own.at.y + s * 0.8f)
                lineTo(own.at.x, own.at.y + s * 0.3f)
                lineTo(own.at.x - s * 0.8f, own.at.y + s * 0.8f)
                close()
            }
            drawPath(path, oc, st.stroke(bold))
        }
    }
}

/**
 * PAN のときの地図の中心の十字。中心を Tuning.CROSSHAIR_GAP_DP だけあけた 4 本の細い線（腕の外の端は中心から
 * Tuning.CROSSHAIR_ARM_DP）。色は UI の色（テーマの基本色）、背景の線の上でも見えるよう、先に黒のふちを描く。
 * 自機（三角・丸）・WP の印（丸・ひし形）と違い、線だけで、中心が抜けている
 */
private fun HudPainter.drawCrosshair(at: P, st: HudStyles) {
    val density = st.density
    val gap = Tuning.CROSSHAIR_GAP_DP * density
    val arm = Tuning.CROSSHAIR_ARM_DP * density
    val path = HudPath().apply {
        moveTo(at.x - arm, at.y); lineTo(at.x - gap, at.y)
        moveTo(at.x + gap, at.y); lineTo(at.x + arm, at.y)
        moveTo(at.x, at.y - arm); lineTo(at.x, at.y - gap)
        moveTo(at.x, at.y + gap); lineTo(at.x, at.y + arm)
    }
    val w = Tuning.CROSSHAIR_LINE_DP * density
    drawPath(path, HudColors.Background, st.stroke(w + 2 * Tuning.CROSSHAIR_OUTLINE_DP * density, cap = StrokeCap.Round))
    drawPath(path, HudColors.Scale, st.stroke(w, cap = StrokeCap.Butt))
}

/** 先端 tip が angleDeg（上が 0、時計回り）を向く三角形の輪郭。 */
private fun HudPainter.triangle(tip: P, angleDeg: Float, size: Float, color: Color, stroke: HudStroke) {
    rotate(angleDeg, tip.x, tip.y) {
        val path = HudPath().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x + size * 0.6f, tip.y + size)
            lineTo(tip.x - size * 0.6f, tip.y + size)
            close()
        }
        drawPath(path, color, stroke)
    }
}

/** 複数行の文字の塊を、中心を at に合わせて描く（各行は横の中央ぞろえ、行の間隔は linePx）。 */
private fun HudPainter.drawLines(lines: List<String>, at: P, linePx: Float, color: Color, style: HudTextStyle) {
    val top = at.y - (lines.size - 1) * linePx / 2
    // 空の行（次の WP の分が出ていないとき）は描かない（行の位置だけ取る）
    lines.forEachIndexed { k, line -> if (line.isNotEmpty()) drawLabel(line, P(at.x, top + k * linePx), color, style) }
}

/** 文字の中心を at に合わせて描く。 */
private fun HudPainter.drawLabel(text: String, at: P, color: Color, style: HudTextStyle) {
    val layout = measure(text, style.copy(color = color))
    drawText(layout, at.x - layout.width / 2f, at.y - layout.height / 2f)
}

/**
 * 高度の表示: 地（半分透ける黒）→ 地表面の塗り → 海面（青の塗りと線）→ 地表面の線 → 目盛り → 枠 →
 * WP の標高の印 → V/S のバー → 矢印 → 中央の枠 → 目盛りのラベル → 印（core の AltTapeLayer）。NO FIX はテープを灰色で（目盛りの線と「---」だけ）
 */
private fun HudPainter.drawAltTape(t: AltTapeDraw, st: HudStyles, fillPct: Int) {
    val density = st.density
    val f = t.frame
    val ink = if (t.stale) HudColors.Stale else HudColors.AltTape
    val line = st.stroke(st.thin)
    val edgeLine = st.stroke(Tuning.ALT_TAPE_EDGE_LINE_DP * density)
    fun groundColor(g: GroundInk) = when (g) {
        GroundInk.NORMAL -> HudColors.AltGround
        GroundInk.CAUTION -> HudColors.Caution
        GroundInk.WARNING -> HudColors.Warning
    }
    // 描く順は core の AltTapeLayer（矢印 → 中央の枠 → 印。印は矢印より前）
    for (layer in AltTapeLayer.entries) when (layer) {
        AltTapeLayer.TAPE -> {
            if (t.tape) drawRect(f.left, f.top, f.width, f.height, HudColors.AltTapeBg)
            clip(f.left, f.top, f.right, f.bottom) {
                // 地表面の塗り → 海面（青の塗りは地表面の塗りの上。0 m より下の地面は海の色で見せる）→ 海面の線 → 地表面の線（いちばん上。黄・赤が見えるように）
                // 地表面から下は茶色の半透明の塗り。濃さは設定（不透明でも、目盛り・文字・印・V/S のバー・矢印はこのあとに描く）
                t.ground?.let { g -> drawRect(f.left, g.fillTop, f.width, f.bottom - g.fillTop, HudColors.altGroundFill(fillPct)) }
                t.sea?.let { sea ->
                    drawRect(f.left, sea.fillTop, f.width, f.bottom - sea.fillTop, HudColors.altSeaFill(fillPct))
                    sea.lineY?.let { drawLine(f.left, it, f.right, it, HudColors.AltSea, edgeLine) }
                }
                t.ground?.let { g -> g.lineY?.let { drawLine(f.left, it, f.right, it, groundColor(g.ink), edgeLine) } }
                // 目盛りの線: テープの左の縁から右へ（ラベルはテープの左）。主な目盛りはテープの幅いっぱいの少し太い線、
                // 間の目盛りは幅の 6 割、細かい目盛りは短い線（20261215-D01）
                if (t.tape) {
                    val majorLine = st.stroke(Tuning.ALT_TAPE_TICK_MAJOR_LINE_DP * density)
                    for (k in t.ticks) when (k.kind) {
                        AltTickKind.MAJOR -> drawLine(f.left, k.y, f.right, k.y, ink, majorLine)
                        AltTickKind.MID -> drawLine(f.left, k.y, f.left + f.width * Tuning.ALT_TAPE_TICK_MID_RATIO, k.y, ink, line)
                        AltTickKind.FINE -> drawLine(f.left, k.y, f.left + Tuning.ALT_TAPE_TICK_FINE_DP * density, k.y, ink, line)
                    }
                }
            }
            if (t.tape) drawRect(f.left, f.top, f.width, f.height, ink, line)
        }
        // 目盛りのラベル: テープ（と V/S のバー・矢印）の左に右寄せ（文字の大きさは設定）。間の数字は小さく薄く
        AltTapeLayer.LABELS -> if (t.tape) {
            for (k in t.ticks) k.label?.let { text ->
                val mid = k.kind == AltTickKind.MID
                val style = if (mid) HudTextStyle(t.labelSp * Tuning.ALT_TAPE_MID_LABEL_SCALE, color = ink.copy(alpha = ink.alpha * Tuning.ALT_TAPE_MID_LABEL_ALPHA))
                else HudTextStyle(t.labelSp, color = ink)
                val layout = measure(text, style)
                drawText(layout, t.labelRight - layout.width, k.labelY - layout.height / 2f)
            }
        }
        AltTapeLayer.WP_MARK ->
            t.wpMark?.let { y ->
                // 右の縁から左を向くマゼンタの三角
                val s = Tuning.ALT_TAPE_WP_MARK_DP * density
                val path = HudPath().apply { moveTo(f.right - s, y); lineTo(f.right, y - s * 0.6f); lineTo(f.right, y + s * 0.6f); close() }
                drawPath(path, HudColors.Active)
            }
        AltTapeLayer.VS_BAR ->
            t.vsBar?.let { b ->
                val top = minOf(b.zeroY, b.endY)
                drawRect(b.left, top, b.right - b.left, kotlin.math.abs(b.endY - b.zeroY), if (b.up) HudColors.AltTape else HudColors.Caution)
                drawLine(b.left - 2 * density, b.zeroY, b.right + 2 * density, b.zeroY, HudColors.AltTape, line)
            }
        // 矢印: テープの左の外側
        AltTapeLayer.ARROW ->
            t.arrow?.let { a ->
                val head = Tuning.ALT_TAPE_ARROW_HEAD_DP * density
                val half = head * AltTapeBuilder.ARROW_HEAD_HALF
                val dir = if (a.toY < a.fromY) 1f else -1f
                drawLine(a.x, a.fromY, a.x, a.toY + dir * head * 0.5f, HudColors.Predict, st.stroke(st.bold))
                val path = HudPath().apply { moveTo(a.x, a.toY); lineTo(a.x - half, a.toY + dir * head); lineTo(a.x + half, a.toY + dir * head); close() }
                drawPath(path, HudColors.Predict)
            }
        AltTapeLayer.BOX ->
            t.box?.let { b ->
                val r = b.rect
                drawRect(r.left, r.top, r.width, r.height, HudColors.Background)
                drawRect(r.left, r.top, r.width, r.height, ink, st.stroke(st.bold))
                val layout = measure(b.text, AltValueStyle.copy(color = ink))
                drawText(layout, r.right - Tuning.ALT_TAPE_BOX_TEXT_PAD_DP * density - layout.width, r.centerY - layout.height / 2f)
            }
        AltTapeLayer.MARKS -> drawAltMarks(t, st, ::groundColor)
    }
}

/**
 * 高度のテープの印（「80 AGL ▶」「410 WP ▶」「SEA ▶」）: 三角・名前・数字を別々に、core の markColumns の列に置く
 * （数字の桁数によらず、名前と三角が縦にそろう）。文字の大きさは設定（t.markSp）。どの部品も HUD のほかの文字と同じ細い黒の縁取り
 */
private fun HudPainter.drawAltMarks(t: AltTapeDraw, st: HudStyles, groundColor: (GroundInk) -> Color) {
    if (t.marks.isEmpty()) return
    val base = HudTextStyle(t.markSp, bold = true)
    fun width(s: String, style: HudTextStyle) = measure(s, style).width.toFloat()
    fun columns(style: HudTextStyle) = AltTapeBuilder.markColumns(
        t.frame.left, AltMarkKind.entries.maxOf { width(it.name, style) }, AltMarkArrow.entries.maxOf { width(it.glyph, style) }, width(" ", style),
    )
    val baseColumns = columns(base)
    for (e in t.marks) {
        val c = when (e.kind) {
            AltMarkKind.WP -> HudColors.Active
            AltMarkKind.SEA -> HudColors.AltSea
            AltMarkKind.AGL -> groundColor(e.ink)
        }
        val parts = AltTapeBuilder.markParts(e)
        // 同じ高さに右の操作列のボタンがあれば、その右の端（minLeft）までに収まるよう文字を小さくする
        // （テープは操作列の上で止まるので、ふつうはかからない）
        val full = e.right - (parts.number?.let { baseColumns.numberRight - width(it, base) } ?: baseColumns.nameLeft)
        val avail = e.minLeft?.let { e.right - it }
        val style = if (avail == null || full <= avail || avail <= 0f) base else base.copy(sp = base.sp * (avail / full))
        val k = if (style === base) baseColumns else columns(style)
        fun text(s: String, left: (Float) -> Float) {
            val layout = measure(s, style)
            val x = left(layout.width.toFloat())
            val y = e.y - layout.height / 2f
            drawText(layout, x, y, HudColors.Background, st.textOutline)
            // 塗りは Fill を明示する（省くと、前の呼び出しの線の描き方が残る）
            drawText(layout, x, y, c, HudTextDraw.Fill)
        }
        parts.number?.let { n -> text(n) { w -> k.numberRight - w } }
        text(parts.name) { k.nameLeft }
        text(parts.arrow) { w -> k.arrowRight - w }
    }
}
