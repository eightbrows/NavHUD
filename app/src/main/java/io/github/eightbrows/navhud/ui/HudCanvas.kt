package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.GroundInk
import io.github.eightbrows.navhud.core.view.AltEdgeKind
import io.github.eightbrows.navhud.core.view.AltMarkArrow
import io.github.eightbrows.navhud.core.view.AltTapeDraw
import io.github.eightbrows.navhud.core.view.AltTapeLayer
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.LineDash
import io.github.eightbrows.navhud.core.view.MapLabel
import io.github.eightbrows.navhud.core.view.MapMark
import io.github.eightbrows.navhud.core.view.MarkShape
import io.github.eightbrows.navhud.core.view.PredictRingKind
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.Ink
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.Polyline
import io.github.eightbrows.navhud.core.view.PinchSteps
import io.github.eightbrows.navhud.core.view.TouchPoint
import io.github.eightbrows.navhud.core.view.TwoFingerTap
import io.github.eightbrows.navhud.core.view.Segment
import io.github.eightbrows.navhud.core.view.WpMark
import io.github.eightbrows.navhud.core.view.AltTapeBuilder
import java.util.Locale
import kotlin.math.roundToInt

/** HUD の図。座標は core（HudSceneBuilder）で計算済みのものを描くだけ。 */
@Composable
fun HudCanvas(
    state: NavState,
    modifier: Modifier = Modifier,
    reserved: HudInsets = HudInsets(),
    onViewport: (HudViewport) -> Unit = {},
    onPan: (Float, Float) -> Unit = { _, _ -> },
    /** ピンチ: 縮尺を変える段の数（正: 詳細へ = ＋、負: 広域へ = −） */
    onPinch: (Int) -> Unit = {},
    /** 数値の表示の上下の範囲 [px]。WP の名前・矢印の文字を重ねない */
    numberBands: List<ClosedFloatingPointRange<Float>> = emptyList(),
    /** ボタン類（上部バー・操作列・WP ボタン列・再生の操作列）の矩形 [px]。WP の名前・矢印の文字を重ねない */
    buttonBoxes: List<HudRect> = emptyList(),
    /** 背景地図（§8）。null なら描かない */
    baseMap: BaseMap? = null,
    /** 地図のダブルタップ（20261023-D02）: タップした所 [px]。そこを基準に 1段詳細にする */
    onDoubleTap: (Float, Float) -> Unit = { _, _ -> },
    /** 地図の 2 本指のタップ（20261024-D09。core の TwoFingerTap で見分ける）: − と同じ */
    onTwoFingerTap: () -> Unit = {},
    /**
     * 地図の操作（ドラッグの PAN・ピンチ・ダブルタップ・2 本指のタップ）を受け付ける所 [px]（20261024-D01）。上部バーと数値の欄より下、
     * WP ボタン列より上、再生の操作列より右。ここの外は地図の操作を受け付けず、重ねたボタンが受け取る。null は全体
     */
    gestureArea: HudRect? = null,
    /** gestureArea の中でも、地図の操作を始めない所 [px]（右の操作列。ボタンの間のすき間で地図が動かないように） */
    gestureBlocked: List<HudRect> = emptyList(),
    /** 左の列（軌跡の操作）の矩形 [px]（20261211-D01）。距離環に分の文字はここにかかるものを書かない */
    trackColumn: HudRect? = null,
    /** 右の操作列のボタンの矩形 [px]（20261212-D01）。距離環の数字は、ここにかかるものを書かない */
    sideButtons: List<HudRect> = emptyList(),
) {
    val density = LocalDensity.current.density
    val metrics = remember(density) { HudMetrics().scaled(density) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // 描画の枠と重ねた表示の大きさを AUTO 縮尺の判定に渡す（矢印と AUTO の枠に次の WP が収まる最小の段）
    LaunchedEffect(size, metrics, reserved) {
        if (size != IntSize.Zero) {
            onViewport(HudViewport(HudRect(0f, 0f, size.width.toFloat(), size.height.toFloat()), metrics, reserved))
        }
    }
    // 次の WP の文字のいちばん上の行（ETA の残り時間の分。20261209-D04）:「16分」「16 min」
    val wpMinutesFmt = stringResource(R.string.wp_eta_minutes)
    val scene = remember(state, size, metrics, reserved, numberBands, buttonBoxes, baseMap, wpMinutesFmt, trackColumn, sideButtons) {
        if (size == IntSize.Zero) null
        else HudSceneBuilder.build(state, HudRect(0f, 0f, size.width.toFloat(), size.height.toFloat()), metrics, reserved, numberBands, buttonBoxes, baseMap, wpMinutesFmt, trackColumn, sideButtons)
    }
    val textMeasurer = rememberTextMeasurer()
    // 予測の距離環の文字（20261209-D01）:「30分」「30 min」。20261209-D03 から 1 本残す環「約30分」（次の WP の環は 20261209-D04 から文字なし）
    val ringMinFmt = stringResource(R.string.predict_ring_label)
    val keepMinFmt = stringResource(R.string.predict_keep_ring_label)
    val panHandler by rememberUpdatedState(onPan)
    val pinchHandler by rememberUpdatedState(onPinch)
    val doubleTapHandler by rememberUpdatedState(onDoubleTap)
    val twoFingerTapHandler by rememberUpdatedState(onTwoFingerTap)
    // 今のタッチ（最初の指を置いてから全部離すまで）で指が2本以上になったか。なったら、そのタッチの間はドラッグで PAN しない
    val touch = remember { TouchState() }
    val blockedNow by rememberUpdatedState(gestureBlocked)
    Box(modifier.clipToBounds().onSizeChanged { size = it }) {
        Canvas(Modifier.fillMaxSize()) {
            scene?.let {
                drawScene(
                    it, textMeasurer, density, state.settings.buttonOpacityPct / 100f, ringLabelStyle(state.settings.ringLabelScalePct),
                    predictLabelStyle(HudSceneBuilder.predictSp(state.settings)),
                ) { kind, m ->
                    String.format(
                        Locale.US,
                        when (kind) {
                            PredictRingKind.SET -> ringMinFmt
                            PredictRingKind.KEEP -> keepMinFmt
                        },
                        m,
                    )
                }
                // 高度の表示（試験。20261210-D03）: 地図のものより上（いちばん上）
                it.altTape?.let { t -> drawAltTape(t, textMeasurer, density, state.settings.altFillPct) }
            }
        }
        // 地図の操作を受け付ける所（20261024-D01）: 描画の枠の全体ではなく、この枠だけに指の操作を付ける。
        // 上部バー・数値の欄・WP ボタン列などの上には地図の操作の部品がないので、そこのボタンは Android の標準の広さ（48dp）で押せる
        val area = gestureArea ?: HudRect(0f, 0f, size.width.toFloat(), size.height.toFloat())
        if (area.width > 0f && area.height > 0f) {
            val left = area.left
            val top = area.top
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(with(LocalDensity.current) { area.width.toDp() }, with(LocalDensity.current) { area.height.toDp() })
                    .gestures(touch, { blockedNow.any { b -> b.contains(P(it.x + left, it.y + top)) } }, pinchHandler, panHandler, { twoFingerTapHandler() }) { x, y -> doubleTapHandler(x + left, y + top) },
            )
        }
    }
}

/**
 * 地図の操作（PAN・ピンチ・ダブルタップ・2 本指のタップ）。blocked(最初の指の位置) が true のタッチは、地図の操作にしない（全部消費して、下の 2 つにも渡さない）。
 * 位置はこの部品の中の座標
 */
private fun Modifier.gestures(
    touch: TouchState,
    blocked: (Offset) -> Boolean,
    pinchHandler: (Int) -> Unit,
    panHandler: (Float, Float) -> Unit,
    twoFingerTapHandler: () -> Unit,
    doubleTapHandler: (Float, Float) -> Unit,
): Modifier = this
    // 2本指のピンチで縮尺を1段ずつ変える（§6.12。段の数は core の PinchSteps）。下のドラッグより先に（Initial で）見て、
    // 指が2本以上の間はその動きを消費する。1本に戻っても、指を全部離すまでドラッグ（PAN）はしない。
    // 指が1本だけのタッチでは何も消費しないので、1本指の操作は今まで通り。
    // 2 本指のタップ（20261024-D09）: 同じタッチの指の動きを TwoFingerTap に渡し、指を全部離したときにタップだったら − と同じにする
    .pointerInput(Unit) {
        awaitEachGesture {
            touch.pinched = false
            val pinch = PinchSteps()
            val tap = TwoFingerTap(viewConfiguration.touchSlop)
            var first = true
            var skip = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                // 地図の操作を始めない所（右の操作列のすき間など）で置いた指のタッチは、離すまで全部消費する
                if (first) {
                    skip = event.changes.firstOrNull { it.pressed }?.let { blocked(it.position) } ?: false
                    first = false
                }
                if (skip) {
                    event.changes.forEach { it.consume() }
                    continue
                }
                tap.onEvent(event.changes.maxOf { it.uptimeMillis }, event.changes.map { TouchPoint(it.id.value, it.position.x, it.position.y, it.pressed) })
                val down = event.changes.filter { it.pressed }
                if (down.size >= 2) {
                    touch.pinched = true
                    // 開き具合: 指の重心から各指までの平均の距離（置いたばかりの指も、今の位置で数える）
                    val steps = pinch.update(PinchSteps.span(down.map { P(it.position.x, it.position.y) }))
                    if (steps != 0) {
                        tap.onPinchStep()
                        pinchHandler(steps)
                    }
                    event.changes.forEach { it.consume() }
                } else {
                    pinch.reset()
                }
            } while (event.changes.any { it.pressed })
            if (!skip && tap.isTap) twoFingerTapHandler()
        }
    }
    // ドラッグで地図を平行移動（PAN）。指の動きの量 [px] をそのまま渡す
    .pointerInput(Unit) {
        detectDragGestures { change, drag ->
            change.consume()
            if (!touch.pinched) panHandler(drag.x, drag.y)
        }
    }
    // ダブルタップ（20261023-D02）: 1本指で 2 回タップ。ドラッグ（PAN）・ピンチで指が動いた・2本になったタッチは、
    // 上の 2 つがその動きを消費するので、タップにならない（途中で取り消される）。1 回のタップには何も割り当てていない
    .pointerInput(Unit) {
        detectTapGestures(onDoubleTap = { if (!touch.pinched) doubleTapHandler(it.x, it.y) })
    }

/** 1回のタッチの間の状態（ピンチとドラッグで共有） */
private class TouchState {
    var pinched = false
}

private val LabelStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.LABEL_SP.sp)

/** WP の文字: 地図上の名前・方位 / 画面外の矢印の距離・名前・方位 */
private val WpLabelStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.WP_LABEL_SP.sp)
private val WpArrowLabelStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.WP_ARROW_LABEL_SP.sp)

/** 距離環の数字: Tuning.RING_LABEL_SP に設定の大きさ（ringLabelScalePct）を掛ける */
private fun ringLabelStyle(scalePct: Int) = TextStyle(fontFamily = FontFamily.Monospace, fontSize = (Tuning.RING_LABEL_SP * scalePct / 100f).sp)

/** 予測の距離環の文字の形（20261210-D01）: 大きさは HudSceneBuilder.predictSp [sp]（文字の位置の見積もりと同じ値） */
private fun predictLabelStyle(sp: Float) = TextStyle(fontFamily = FontFamily.Monospace, fontSize = sp.sp)

/** 高度の表示の文字（20261210-D03）: 目盛りのラベル・中央の枠の高度（太字）・端の文字 */
private val AltLabelStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.ALT_TAPE_LABEL_SP.sp)
private val AltValueStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.ALT_TAPE_VALUE_SP.sp, fontWeight = FontWeight.Bold)
private val AltEdgeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.ALT_TAPE_EDGE_SP.sp, fontWeight = FontWeight.Bold)

private fun P.o() = Offset(x, y)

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
 * 白抜きの飛行機（軍用の空港。20261024-D01）の右半分の点。輪郭だけを描くので、細い所が線で埋まらないよう、胴体・翼・尾を太くした形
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
 * 背景地図の空港の敷地（20261022-D01）: 輪を 1 つの Path にまとめ、半透明で 1 回で塗る（重なっても濃くならない。穴は偶奇の規則で抜ける）。
 * 色はランドマークの明るさの段（brightness）を HudColors.landmark で掛ける
 */
private fun DrawScope.drawMapAreas(areas: List<Polyline>) {
    var i0 = 0
    while (i0 < areas.size) {
        val first = areas[i0]
        val path = Path().apply { fillType = PathFillType.EvenOdd }
        var i = i0
        while (i < areas.size && areas[i].ink == first.ink && areas[i].brightness == first.brightness) {
            val pts = areas[i].points
            path.moveTo(pts[0].x, pts[0].y)
            for (k in 1 until pts.size) path.lineTo(pts[k].x, pts[k].y)
            path.close()
            i++
        }
        drawPath(path, HudColors.landmark(first.ink, first.brightness))
        i0 = i
    }
}

/**
 * 背景地図の滑走路と延長線（20261024-D04）: 滑走路は実線（端は切りっぱなし）、延長線は短い破線。色はランドマークの明るさの段（brightness）を掛ける。
 * 数が少ない（全国で 132 本）ので、1 本ずつ描く
 */
private fun DrawScope.drawMapRunways(lines: List<Polyline>, density: Float) {
    if (lines.isEmpty()) return
    val dash = PathEffect.dashPathEffect(floatArrayOf(Tuning.BASEMAP_RUNWAY_EXT_DASH_DP * density, Tuning.BASEMAP_RUNWAY_EXT_DASH_DP * density))
    for (l in lines) {
        val a = l.points.first()
        val b = l.points.last()
        drawLine(
            HudColors.landmark(l.ink, l.brightness), Offset(a.x, a.y), Offset(b.x, b.y),
            strokeWidth = l.widthDp * density, cap = StrokeCap.Butt, pathEffect = if (l.dash == LineDash.SHORT_DASH) dash else null,
        )
    }
}

/** 空港の略号の文字（20261022-D01）: 記号の右上に、黒のふち（HUD の文字と同じ Tuning.TEXT_OUTLINE_DP）を付けて描く */
private fun DrawScope.drawMapLabels(labels: List<MapLabel>, tm: TextMeasurer, density: Float) {
    if (labels.isEmpty()) return
    val outline = Stroke(Tuning.TEXT_OUTLINE_DP * density, join = StrokeJoin.Round)
    for (l in labels) {
        val layout = tm.measure(l.text, MapCodeStyle)
        val off = l.offsetDp * density
        val topLeft = Offset(l.at.x + off, l.at.y - off - layout.size.height)
        drawText(layout, color = HudColors.Background, topLeft = topLeft, drawStyle = outline)
        // 塗りは Fill を明示する（省くと、前の呼び出しの線の描き方が残って、文字が太い線になる）
        drawText(layout, color = HudColors.landmark(l.ink, l.brightness), topLeft = topLeft, drawStyle = Fill)
    }
}

/** 空港の略号の文字 */
private val MapCodeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.BASEMAP_AIRPORT_CODE_SP.sp)

/**
 * 背景地図の点（§8。ランドマークの記号。名前は描かない）: 空港の飛行機・山頂の三角（20261022-D01 で丸をなくした）。
 * 背景の線の上でも形が分かるよう、先に黒のふち（太い線）を描いてから塗る（20261021-D01）。
 * 空港は 20261024-D01 で民間・軍用に分けた: 民間（大）は塗りつぶしにまわりの丸い輪、民間（小）は塗りつぶし、
 * 軍用は白抜き（内側を背景の黒で塗り、輪郭だけ色の線。外側に黒のふち）。
 * 色は線の明るさの段によらず、ランドマークの明るさの段（brightness）だけで変わる。同じ色・形・明るさが続く記号を 1 つの Path にまとめて 1 回で描く
 * （記号ごとに物を作らない。記号が多いときに遅くなるため）
 */
private fun DrawScope.drawMapMarks(marks: List<MapMark>, density: Float) {
    var i0 = 0
    while (i0 < marks.size) {
        val first = marks[i0]
        val path = Path()
        // 民間（大）の丸い輪
        val rings = Path()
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
                        rings.addOval(Rect(x - rr, y - rr, x + rr, y + rr))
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
        val color = HudColors.landmark(first.ink, first.brightness)
        val outline = when (first.shape) {
            MarkShape.TRIANGLE -> Tuning.BASEMAP_PEAK_OUTLINE_DP
            else -> Tuning.BASEMAP_AIRPORT_OUTLINE_DP
        } * density
        when (first.shape) {
            MarkShape.PLANE_HOLLOW -> {
                // 白抜き: 輪郭の線（幅 line）の外側に黒のふち、内側は背景の黒で塗る（下の線が透けて形が崩れないように）
                val line = Tuning.BASEMAP_AIRPORT_HOLLOW_LINE_DP * density
                drawPath(path, HudColors.Background, style = Stroke(line + outline * 2, join = StrokeJoin.Round))
                drawPath(path, HudColors.Background)
                drawPath(path, color, style = Stroke(line, join = StrokeJoin.Round))
            }
            else -> {
                if (first.shape == MarkShape.PLANE_RING) {
                    val ringLine = Tuning.BASEMAP_AIRPORT_RING_LINE_DP * density
                    drawPath(rings, HudColors.Background, style = Stroke(ringLine + outline * 2))
                    drawPath(rings, color, style = Stroke(ringLine))
                }
                drawPath(path, HudColors.Background, style = Stroke(outline * 2, join = StrokeJoin.Round))
                drawPath(path, color)
            }
        }
        i0 = i
    }
}

private fun DrawScope.drawScene(
    scene: HudScene, tm: TextMeasurer, density: Float, buttonAlpha: Float, ringStyle: TextStyle,
    /** 予測の距離環の文字（時間の環・1 本残す環・距離環に分）の形（20261210-D01。距離環の数字 × 予測の距離環の文字の大きさ） */
    predictStyle: TextStyle = ringStyle,
    /** 予測の距離環の文字（種類・何分後 → 「30分」「30 min」・「約30分」・「WP 42分」） */
    ringMinLabel: (PredictRingKind, Int) -> String = { _, m -> "$m min" },
) {
    val thin = Tuning.LINE_THIN_DP * density
    val bold = Tuning.LINE_BOLD_DP * density
    val dash = PathEffect.dashPathEffect(floatArrayOf(Tuning.DASH_ON_DP * density, Tuning.DASH_OFF_DP * density))
    val longDash = PathEffect.dashPathEffect(floatArrayOf(Tuning.ACTIVE_DASH_ON_DP * density, Tuning.ACTIVE_DASH_OFF_DP * density))

    drawRect(HudColors.Background)

    // 背景地図（いちばん下。距離環・方位の目盛り・軌跡・WP の線より下。§8）。線はレイヤの描く順に並んでいる。点は線の上
    val dashes = mapOf(
        LineDash.DOT to PathEffect.dashPathEffect(floatArrayOf(Tuning.BASEMAP_PREF_DASH_ON_DP * density, Tuning.BASEMAP_PREF_DASH_OFF_DP * density)),
        LineDash.FINE_DOT to PathEffect.dashPathEffect(floatArrayOf(Tuning.BASEMAP_FINE_DOT_ON_DP * density, Tuning.BASEMAP_FINE_DOT_OFF_DP * density)),
        LineDash.DASH to PathEffect.dashPathEffect(floatArrayOf(Tuning.BASEMAP_DASH_ON_DP * density, Tuning.BASEMAP_DASH_OFF_DP * density)),
        LineDash.LONG_DASH to PathEffect.dashPathEffect(floatArrayOf(Tuning.BASEMAP_LONG_DASH_ON_DP * density, Tuning.BASEMAP_LONG_DASH_OFF_DP * density)),
    )
    // 線はレイヤの順に並んでいるので、同じ見た目（色・太さ・線の種類）が続く線を 1 つの Path にまとめて 1 回で描く（線が多いときの描く手間を減らす）
    var i0 = 0
    while (i0 < scene.baseMap.size) {
        val first = scene.baseMap[i0]
        val path = Path()
        var i = i0
        while (i < scene.baseMap.size) {
            val l = scene.baseMap[i]
            if (l.ink != first.ink || l.widthDp != first.widthDp || l.dash != first.dash || l.brightness != first.brightness) break
            path.moveTo(l.points[0].x, l.points[0].y)
            for (k in 1 until l.points.size) path.lineTo(l.points[k].x, l.points[k].y)
            i++
        }
        drawPath(path, HudColors.ofMap(first.ink, first.brightness), style = Stroke(first.widthDp * density, join = StrokeJoin.Round, pathEffect = dashes[first.dash]))
        i0 = i
    }
    // ランドマーク（線の上）: 空港の敷地 → 記号 → 空港の略号（20261022-D01）
    drawMapAreas(scene.baseMapAreas)
    // 滑走路と延長線（20261024-D04）: 敷地の上、記号の下
    drawMapRunways(scene.baseMapRunways, density)
    drawMapMarks(scene.baseMapMarks, density)
    drawMapLabels(scene.baseMapLabels, tm, density)

    for (a in scene.arcs) {
        drawArc(
            color = HudColors.ofMap(a.ink, a.brightness),
            // core の角度は「上が 0」、Canvas は「右が 0」
            startAngle = a.startDeg - 90f,
            sweepAngle = a.sweepDeg,
            useCenter = false,
            topLeft = Offset(a.center.x - a.radius, a.center.y - a.radius),
            size = Size(a.radius * 2, a.radius * 2),
            style = Stroke(thin),
        )
    }
    // 軌跡（WP の線・印より下）
    for (t in scene.trails) {
        val path = Path().apply {
            moveTo(t.points[0].x, t.points[0].y)
            for (i in 1 until t.points.size) lineTo(t.points[i].x, t.points[i].y)
        }
        drawPath(path, HudColors.ofMap(t.ink), style = Stroke(t.widthDp * density, join = StrokeJoin.Round))
    }
    fun segment(s: Segment) = drawLine(
        color = HudColors.ofMap(s.ink),
        start = s.a.o(),
        end = s.b.o(),
        strokeWidth = if (s.bold) bold else thin,
        pathEffect = when {
            s.longDash -> longDash
            s.dashed -> dash
            else -> null
        },
    )
    // WP の印（ひし形）と文字（名前。次の WP は 距離・名前・方位）。文字は core が決めた位置（null なら描かない）
    fun wpMark(w: WpMark) {
        val c = HudColors.ofMap(w.ink)
        val r = Tuning.WP_MARK_DP * density
        val path = Path().apply {
            moveTo(w.at.x, w.at.y - r)
            lineTo(w.at.x + r, w.at.y)
            lineTo(w.at.x, w.at.y + r)
            lineTo(w.at.x - r, w.at.y)
            close()
        }
        drawPath(path, c, style = Stroke(bold, pathEffect = if (w.dashed) dash else null))
        w.nameAt?.let { drawLines(tm, w.lines, it, w.linePx, c, WpLabelStyle) }
    }

    // 線: 方位目盛り・方位線・ラバーライン・WP を結ぶ線（次の WP への線は、あとで上に描く）
    for (s in scene.baseSegments) segment(s)
    // WP の環（20261211-D02。前の WP 中心の環 20261210-D02 と同じ線）: WP の色（マゼンタ）の細い破線（1dp）。画面にかかる弧だけ（core が折れ線にした）。予測の距離環のすぐ下
    if (scene.wpRing.isNotEmpty()) {
        val centerDash = PathEffect.dashPathEffect(Tuning.WP_RING_DASH_DP.map { it * density }.toFloatArray())
        val stroke = Stroke(Tuning.WP_RING_LINE_DP * density, pathEffect = centerDash)
        for (arc in scene.wpRing) {
            if (arc.size < 2) continue
            val path = Path().apply {
                moveTo(arc[0].x, arc[0].y)
                for (i in 1 until arc.size) lineTo(arc[i].x, arc[i].y)
            }
            drawPath(path, HudColors.Active, style = stroke)
        }
    }
    // 予測の距離環（20261209-D01）: シアンの短い破線の円（1.5dp）と、「何分後」の文字（距離環の数字と同じ大きさ・シアン）。ラバーラインの上、予測の線の下
    // 20261209-D03: 画面に 1 本残す環はシアンの丸い点線（2dp）（次の WP の環は 20261211-D02 から WP の環）
    if (scene.predictRings.isNotEmpty()) {
        val ringDash = PathEffect.dashPathEffect(floatArrayOf(Tuning.PREDICT_RING_DASH_ON_DP * density, Tuning.PREDICT_RING_DASH_OFF_DP * density))
        val keepDots = PathEffect.dashPathEffect(floatArrayOf(0.01f, (Tuning.PREDICT_KEEP_RING_LINE_DP + Tuning.PREDICT_KEEP_RING_DOT_GAP_DP) * density))
        for (r in scene.predictRings) {
            val (color, stroke) = when (r.kind) {
                PredictRingKind.SET -> HudColors.Predict to Stroke(Tuning.PREDICT_RING_LINE_DP * density, pathEffect = ringDash)
                PredictRingKind.KEEP -> HudColors.Predict to Stroke(Tuning.PREDICT_KEEP_RING_LINE_DP * density, cap = StrokeCap.Round, pathEffect = keepDots)
            }
            drawCircle(color, radius = r.radiusPx, center = r.center.o(), style = stroke)
        }
        for (r in scene.predictRings) {
            val at = r.labelAt ?: continue
            drawLabel(tm, ringMinLabel(r.kind, r.minutes), at, HudColors.Predict, predictStyle)
        }
    }
    // 距離環に分（20261210-D01）: 距離環と縦の線の交わりのすぐ右に、シアンの「2 min」
    for (d in scene.rangeMinutes) drawLabel(tm, d.text, d.at, HudColors.Predict, predictStyle)
    // 予測の線（試験の表示。20261208-D01）: ラバーラインの上に、シアンの折れ線（2dp・丸い角と端）と、何秒先かの目印の点（塗った丸）
    // 20261209-D02: 線は 4 つ目の距離環まで。画面の外の分は画面の縁で切る。先端にラバーラインと同じ形・大きさのシアンの三角印
    scene.predict?.let { pr ->
        clipRect(scene.rect.left, scene.rect.top, scene.rect.right, scene.rect.bottom) {
            if (pr.points.size >= 2) {
                val path = Path().apply {
                    moveTo(pr.points[0].x, pr.points[0].y)
                    for (i in 1 until pr.points.size) lineTo(pr.points[i].x, pr.points[i].y)
                }
                drawPath(path, HudColors.Predict, style = Stroke(Tuning.PREDICT_LINE_DP * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            for (m in pr.marks) drawCircle(HudColors.Predict, radius = Tuning.PREDICT_MARK_DP * density, center = m.o())
            pr.tip?.let { triangle(it.tip, it.angleDeg, it.sizePx, HudColors.Predict, filled = false, stroke = bold) }
        }
    }
    for (l in scene.labels) {
        // 距離環の数字は UI の色で、不透明度はボタンと同じ
        val c = HudColors.ofMap(l.ink).let { if (l.ink == Ink.RING_LABEL) it.copy(alpha = it.alpha * buttonAlpha) else it }
        drawLabel(tm, l.text, l.at, c, if (l.small) ringStyle else LabelStyle)
    }

    // 次の WP 以外の WP の印と名前
    for (w in scene.otherWpMarks) wpMark(w)
    // 方位の三角（ARC の上部の方位マーカー、North Up の機首方位の三角）
    for (p in scene.pointers) triangle(p.tip, p.angleDeg, p.sizePx, HudColors.ofMap(p.ink), filled = false, stroke = bold)
    // 次の WP の情報は、方位の三角・方位目盛りの文字・距離環の数字より上に描く（§6.1）:
    // 自機からの線 → 印と文字（距離・名前・方位）→ 画面外のときの文字（三角は描かない）
    for (s in scene.nextWpSegments) segment(s)
    for (w in scene.nextWpMarks) wpMark(w)
    for (a in scene.arrows) drawLines(tm, a.lines, a.textAt, a.linePx, HudColors.ofMap(a.ink), WpArrowLabelStyle)

    // PAN のときの地図の中心の十字（20261023-D01）: 自機より下、ほかの全部より上
    scene.crosshair?.let { drawCrosshair(it, density) }

    val own = scene.ownShip ?: return
    val oc = HudColors.ofMap(own.ink)
    if (own.angleDeg == null) {
        drawCircle(oc, radius = Tuning.OWN_SHIP_CIRCLE_DP * density, center = own.at.o(), style = Stroke(bold))
    } else {
        // 自機: 先端が機首方位を向く三角
        rotate(own.angleDeg, pivot = own.at.o()) {
            val s = Tuning.OWN_SHIP_DP * density
            val path = Path().apply {
                moveTo(own.at.x, own.at.y - s * 1.3f)
                lineTo(own.at.x + s * 0.8f, own.at.y + s * 0.8f)
                lineTo(own.at.x, own.at.y + s * 0.3f)
                lineTo(own.at.x - s * 0.8f, own.at.y + s * 0.8f)
                close()
            }
            drawPath(path, oc, style = Stroke(bold))
        }
    }
}

/**
 * PAN のときの地図の中心の十字（20261023-D01）。中心を Tuning.CROSSHAIR_GAP_DP だけあけた 4 本の細い線（腕の外の端は中心から
 * Tuning.CROSSHAIR_ARM_DP）。色は UI の色（テーマの基本色）、背景の線の上でも見えるよう、先に黒のふちを描く。
 * 自機（三角・丸）・WP の印（丸・ひし形）と違い、線だけで、中心が抜けている
 */
private fun DrawScope.drawCrosshair(at: P, density: Float) {
    val gap = Tuning.CROSSHAIR_GAP_DP * density
    val arm = Tuning.CROSSHAIR_ARM_DP * density
    val path = Path().apply {
        moveTo(at.x - arm, at.y); lineTo(at.x - gap, at.y)
        moveTo(at.x + gap, at.y); lineTo(at.x + arm, at.y)
        moveTo(at.x, at.y - arm); lineTo(at.x, at.y - gap)
        moveTo(at.x, at.y + gap); lineTo(at.x, at.y + arm)
    }
    val w = Tuning.CROSSHAIR_LINE_DP * density
    drawPath(path, HudColors.Background, style = Stroke(w + 2 * Tuning.CROSSHAIR_OUTLINE_DP * density, cap = StrokeCap.Round))
    drawPath(path, HudColors.Scale, style = Stroke(w, cap = StrokeCap.Butt))
}

/** 先端 tip が angleDeg（上が 0、時計回り）を向く三角形。 */
private fun DrawScope.triangle(tip: P, angleDeg: Float, size: Float, color: Color, filled: Boolean = true, stroke: Float = 0f) {
    rotate(angleDeg, pivot = tip.o()) {
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x + size * 0.6f, tip.y + size)
            lineTo(tip.x - size * 0.6f, tip.y + size)
            close()
        }
        if (filled) drawPath(path, color) else drawPath(path, color, style = Stroke(stroke))
    }
}

/** 複数行の文字の塊を、中心を at に合わせて描く（各行は横の中央ぞろえ、行の間隔は linePx）。 */
private fun DrawScope.drawLines(tm: TextMeasurer, lines: List<String>, at: P, linePx: Float, color: Color, style: TextStyle) {
    val top = at.y - (lines.size - 1) * linePx / 2
    // 空の行（次の WP の分が出ていないとき。20261209-D04）は描かない（行の位置だけ取る）
    lines.forEachIndexed { k, line -> if (line.isNotEmpty()) drawLabel(tm, line, P(at.x, top + k * linePx), color, style) }
}

/** 文字の中心を at に合わせて描く。 */
internal fun DrawScope.drawLabel(tm: TextMeasurer, text: String, at: P, color: Color, style: TextStyle) {
    val layout = tm.measure(text, style.copy(color = color))
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
}

/**
 * 高度の表示（試験。20261210-D03）: 地（半分透ける黒）→ 地表面の塗り（20261211-D02 から。前は斜線）→ 海面（青の塗りと線）→ 地表面の線 → 目盛り → 枠 →
 * 目盛りのラベル → WP の標高の印 → V/S のバー → 矢印 → 中央の枠 → 印（core の AltTapeLayer。20261212-D10）。NO FIX はテープを灰色で（目盛りの線と「---」だけ）
 */
private fun DrawScope.drawAltTape(t: AltTapeDraw, tm: TextMeasurer, density: Float, fillPct: Int) {
    val f = t.frame
    val ink = if (t.stale) HudColors.Stale else HudColors.AltTape
    val line = Tuning.LINE_THIN_DP * density
    val edgeLine = Tuning.ALT_TAPE_EDGE_LINE_DP * density
    fun groundColor(g: GroundInk) = when (g) {
        GroundInk.NORMAL -> HudColors.AltGround
        GroundInk.CAUTION -> HudColors.Caution
        GroundInk.WARNING -> HudColors.Warning
    }
    // 描く順は core の AltTapeLayer（20261212-D10: 矢印 → 中央の枠 → 印。印は矢印より前）
    for (layer in AltTapeLayer.entries) when (layer) {
        AltTapeLayer.TAPE -> {
            if (t.tape) drawRect(HudColors.AltTapeBg, topLeft = Offset(f.left, f.top), size = Size(f.width, f.height))
            clipRect(f.left, f.top, f.right, f.bottom) {
                // 地表面の塗り → 海面（青の塗りは地表面の塗りの上。0 m より下の地面は海の色で見せる）→ 海面の線 → 地表面の線（いちばん上。黄・赤が見えるように）
                // 20261211-D02: 地表面から下は茶色の半透明の塗り（前は斜線）。20261212-D07 から濃さは設定（不透明でも、目盛り・文字・印・V/S のバー・矢印はこのあとに描く）
                t.ground?.let { g -> drawRect(HudColors.altGroundFill(fillPct), topLeft = Offset(f.left, g.fillTop), size = Size(f.width, f.bottom - g.fillTop)) }
                t.sea?.let { sea ->
                    drawRect(HudColors.altSeaFill(fillPct), topLeft = Offset(f.left, sea.fillTop), size = Size(f.width, f.bottom - sea.fillTop))
                    sea.lineY?.let { drawLine(HudColors.AltSea, Offset(f.left, it), Offset(f.right, it), edgeLine) }
                }
                t.ground?.let { g -> g.lineY?.let { drawLine(groundColor(g.ink), Offset(f.left, it), Offset(f.right, it), edgeLine) } }
                // 目盛りの線: テープの左の縁から右へ（20261211-D01。ラベルはテープの左）
                if (t.tape) {
                    for (k in t.ticks) {
                        val len = (if (k.major) Tuning.ALT_TAPE_TICK_MAJOR_DP else Tuning.ALT_TAPE_TICK_MINOR_DP) * density
                        drawLine(ink, Offset(f.left, k.y), Offset(f.left + len, k.y), line)
                    }
                }
            }
            if (t.tape) drawRect(ink, topLeft = Offset(f.left, f.top), size = Size(f.width, f.height), style = Stroke(line))
        }
        // 目盛りのラベル: テープ（と V/S のバー・矢印）の左に右寄せ（20261211-D01。文字の大きさは 20261212-D10 から設定）
        AltTapeLayer.LABELS -> if (t.tape) for (k in t.ticks) k.label?.let { text ->
            val layout = tm.measure(text, AltLabelStyle.copy(color = ink, fontSize = t.labelSp.sp))
            drawText(layout, topLeft = Offset(t.labelRight - layout.size.width, k.labelY - layout.size.height / 2f))
        }
        AltTapeLayer.WP_MARK ->
            t.wpMark?.let { y ->
                // 右の縁から左を向くマゼンタの三角
                val s = Tuning.ALT_TAPE_WP_MARK_DP * density
                val path = Path().apply { moveTo(f.right - s, y); lineTo(f.right, y - s * 0.6f); lineTo(f.right, y + s * 0.6f); close() }
                drawPath(path, HudColors.Active)
            }
        AltTapeLayer.VS_BAR ->
            t.vsBar?.let { b ->
                val top = minOf(b.zeroY, b.endY)
                drawRect(if (b.up) HudColors.AltTape else HudColors.Caution, topLeft = Offset(b.left, top), size = Size(b.right - b.left, kotlin.math.abs(b.endY - b.zeroY)))
                drawLine(HudColors.AltTape, Offset(b.left - 2 * density, b.zeroY), Offset(b.right + 2 * density, b.zeroY), line)
            }
        // 矢印: テープの左の外側（20261212-D10。前はテープの中）
        AltTapeLayer.ARROW ->
            t.arrow?.let { a ->
                val head = Tuning.ALT_TAPE_ARROW_HEAD_DP * density
                val half = head * AltTapeBuilder.ARROW_HEAD_HALF
                val dir = if (a.toY < a.fromY) 1f else -1f
                drawLine(HudColors.Predict, Offset(a.x, a.fromY), Offset(a.x, a.toY + dir * head * 0.5f), Tuning.LINE_BOLD_DP * density)
                val path = Path().apply { moveTo(a.x, a.toY); lineTo(a.x - half, a.toY + dir * head); lineTo(a.x + half, a.toY + dir * head); close() }
                drawPath(path, HudColors.Predict)
            }
        AltTapeLayer.BOX ->
            t.box?.let { b ->
                val r = b.rect
                drawRect(HudColors.Background, topLeft = Offset(r.left, r.top), size = Size(r.width, r.height))
                drawRect(ink, topLeft = Offset(r.left, r.top), size = Size(r.width, r.height), style = Stroke(Tuning.LINE_BOLD_DP * density))
                val layout = tm.measure(b.text, AltValueStyle.copy(color = ink))
                drawText(layout, topLeft = Offset(r.right - Tuning.ALT_TAPE_BOX_TEXT_PAD_DP * density - layout.size.width, r.centerY - layout.size.height / 2f))
            }
        AltTapeLayer.MARKS -> drawAltMarks(t, tm, density, ::groundColor)
    }
}

/**
 * 高度のテープの印（「80 AGL ▶」「410 WP ▶」「SEA ▶」。20261212-D10 から数字が左）: 三角・名前・数字を別々に、core の markColumns の列に置く
 * （数字の桁数によらず、名前と三角が縦にそろう）。文字の大きさは設定（t.markSp）。どの部品も HUD のほかの文字と同じ細い黒の縁取り（20261212-D04）
 */
private fun DrawScope.drawAltMarks(t: AltTapeDraw, tm: TextMeasurer, density: Float, groundColor: (GroundInk) -> Color) {
    if (t.edges.isEmpty()) return
    val base = AltEdgeStyle.copy(fontSize = t.markSp.sp)
    fun width(s: String, style: TextStyle) = tm.measure(s, style).size.width.toFloat()
    fun columns(style: TextStyle) = AltTapeBuilder.markColumns(
        t.frame.left, AltEdgeKind.entries.maxOf { width(it.name, style) }, AltMarkArrow.entries.maxOf { width(it.glyph, style) }, width(" ", style),
    )
    val baseColumns = columns(base)
    for (e in t.edges) {
        val c = when (e.kind) {
            AltEdgeKind.WP -> HudColors.Active
            AltEdgeKind.SEA -> HudColors.AltSea
            AltEdgeKind.AGL -> groundColor(e.ink)
        }
        val parts = AltTapeBuilder.markParts(e)
        // 同じ高さに右の操作列のボタンがあれば、その右の端（minLeft）までに収まるよう文字を小さくする（20261211-D02。
        // 20261212-D01 からテープは操作列の上で止まるので、ふつうはかからない）
        val full = e.right - (parts.number?.let { baseColumns.numberRight - width(it, base) } ?: baseColumns.nameLeft)
        val avail = e.minLeft?.let { e.right - it }
        val style = if (avail == null || full <= avail || avail <= 0f) base else base.copy(fontSize = base.fontSize * (avail / full))
        val k = if (style === base) baseColumns else columns(style)
        fun text(s: String, left: (Float) -> Float) {
            val layout = tm.measure(s, style)
            val at = Offset(left(layout.size.width.toFloat()), e.y - layout.size.height / 2f)
            drawText(layout, color = HudColors.Background, topLeft = at, drawStyle = Stroke(Tuning.TEXT_OUTLINE_DP * density, join = StrokeJoin.Round))
            // 塗りは Fill を明示する（省くと、前の呼び出しの線の描き方が残る）
            drawText(layout, color = c, topLeft = at, drawStyle = Fill)
        }
        parts.number?.let { n -> text(n) { w -> k.numberRight - w } }
        text(parts.name) { k.nameLeft }
        text(parts.arrow) { w -> k.arrowRight - w }
    }
}
