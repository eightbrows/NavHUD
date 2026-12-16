package io.github.eightbrows.navhud.ui

import android.os.SystemClock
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.view.HudDrawPace
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudSceneCache
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.PinchSteps
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.ShownKeys
import io.github.eightbrows.navhud.core.view.TouchPoint
import io.github.eightbrows.navhud.core.view.TwoFingerTap
import kotlinx.coroutines.delay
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
    /** 地図のダブルタップ: タップした所 [px]。そこを基準に 1段詳細にする */
    onDoubleTap: (Float, Float) -> Unit = { _, _ -> },
    /** 地図の 2 本指のタップ（core の TwoFingerTap で見分ける）: − と同じ */
    onTwoFingerTap: () -> Unit = {},
    /**
     * 地図の操作（ドラッグの PAN・ピンチ・ダブルタップ・2 本指のタップ）を受け付ける所 [px]。上部バーと数値の欄より下、
     * WP ボタン列より上、再生の操作列より右。ここの外は地図の操作を受け付けず、重ねたボタンが受け取る。null は全体
     */
    gestureArea: HudRect? = null,
    /** gestureArea の中でも、地図の操作を始めない所 [px]（右の操作列。ボタンの間のすき間で地図が動かないように） */
    gestureBlocked: List<HudRect> = emptyList(),
    /** 左の列（軌跡の操作）の矩形 [px]。距離環に分の文字はここにかかるものを書かない */
    trackColumn: HudRect? = null,
    /** 右の操作列のボタンの矩形 [px]。距離環の数字は、ここにかかるものを書かない */
    sideButtons: List<HudRect> = emptyList(),
    /** 速い再生（REPLAY を ×2 以上で再生中）。HUD を描き直す回数を 1 秒に Tuning.FAST_REPLAY_DRAWS_PER_SEC 回までにする（core の HudDrawPace） */
    fastReplay: Boolean = false,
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
    // 次の WP の文字のいちばん上の行（ETA の残り時間の分）:「16分」「16 min」
    val wpMinutesFmt = stringResource(R.string.wp_eta_minutes)
    // 予測の距離環の文字:「30分」「30 min」。1 本残す環は「約30分」（次の WP の環は文字なし）
    val ringMinFmt = stringResource(R.string.predict_ring_label)
    val keepMinFmt = stringResource(R.string.predict_keep_ring_label)
    // 前に作った背景地図と軌跡（位置・向き・縮尺・PAN・画面の大きさ・地図の設定が同じなら使う）
    val sceneCache = remember { HudSceneCache() }
    // 線の描き方と、背景地図・軌跡の道筋の作り置き
    val drawCache = remember { HudDrawCache() }
    // 速い再生では、HUD に出す NavState を 1 秒に 5 回までにする（20261216-D07）。計算は全部の点で行い、ここは出す値を選ぶだけ。
    // 前に出してから間隔がたっていなければ前の値のまま描き直さず、間隔がたったら（新しい値が来なくても）最新の値にする
    val pace = remember { HudDrawPace<NavState>() }
    var paceTick by remember { mutableIntStateOf(0) }
    // paceTick を読む（待ったあとに 1 足して、ここをもう一度通す）
    val now = paceTick.let { SystemClock.uptimeMillis() }
    val shown = pace.pick(state, fastReplay, now)
    val wait = pace.waitMs(state, now)
    LaunchedEffect(state, wait > 0) {
        if (wait > 0) {
            delay(wait)
            paceTick++
        }
    }
    // HUD に使う値（core の ShownKeys.hud。時刻を除き、次の WP の文字は分で見る）が同じなら、前の HudScene を使う（描き直さない）
    val hudKey = ShownKeys.hud(shown)
    val scene = remember(hudKey, size, metrics, reserved, numberBands, buttonBoxes, baseMap, wpMinutesFmt, ringMinFmt, keepMinFmt, trackColumn, sideButtons) {
        if (size == IntSize.Zero) null
        else HudSceneBuilder.build(
            shown, HudRect(0f, 0f, size.width.toFloat(), size.height.toFloat()), metrics, reserved, numberBands, buttonBoxes, baseMap, wpMinutesFmt,
            trackColumn, sideButtons, cache = sceneCache, ringMinutesFormat = ringMinFmt, keepRingFormat = keepMinFmt,
        )
    }
    // 文字の形の覚え: HUD は 1 枚に数十の文字（距離環の数字・方位の目盛り・WP・地図の名前）を描くので、
    // 初めの 8 では毎回作り直しになる。1 枚の文字が入る数にする
    val textMeasurer = rememberTextMeasurer(cacheSize = Tuning.HUD_TEXT_CACHE)
    val panHandler by rememberUpdatedState(onPan)
    val pinchHandler by rememberUpdatedState(onPinch)
    val doubleTapHandler by rememberUpdatedState(onDoubleTap)
    val twoFingerTapHandler by rememberUpdatedState(onTwoFingerTap)
    // 今のタッチ（最初の指を置いてから全部離すまで）で指が2本以上になったか。なったら、そのタッチの間はドラッグで PAN しない
    val touch = remember { TouchState() }
    val blockedNow by rememberUpdatedState(gestureBlocked)
    // 描く中身: HudScene と設定だけから作る（NavState 全体は見ない）。どれも同じなら同じものを使うので、時刻だけが変わっても描き直さない。
    // HUD は自分の層（clipToBounds）に描くので、ほかの部品（数値の欄など）を描き直しても、ここは描き直さない
    val settings = shown.settings
    val onDraw: DrawScope.() -> Unit = remember(scene, settings, density, textMeasurer, drawCache) {
        {
            scene?.let {
                RebuildCounts.draw.incrementAndGet()
                ComposeHudPainter(this, textMeasurer).drawHud(
                    it, density, settings.buttonOpacityPct / 100f, HudSceneBuilder.ringSp(settings),
                    HudSceneBuilder.predictSp(settings), settings.altFillPct, drawCache,
                )
            }
        }
    }
    Box(modifier.clipToBounds().onSizeChanged { size = it }) {
        // HUD は描き終わった絵として持つ（20261216-D08。Offscreen の層）。HUD を描き直さない間は、ほかの部品（シークバーなど）が
        // 描き直されても、その絵を重ねるだけで、線や文字を描き直さない
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen), onDraw)
        // 地図の操作を受け付ける所: 描画の枠の全体ではなく、この枠だけに指の操作を付ける。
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
    // 2 本指のタップ: 同じタッチの指の動きを TwoFingerTap に渡し、指を全部離したときにタップだったら − と同じにする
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
    // ダブルタップ: 1本指で 2 回タップ。ドラッグ（PAN）・ピンチで指が動いた・2本になったタッチは、
    // 上の 2 つがその動きを消費するので、タップにならない（途中で取り消される）。1 回のタップには何も割り当てていない
    .pointerInput(Unit) {
        detectTapGestures(onDoubleTap = { if (!touch.pinched) doubleTapHandler(it.x, it.y) })
    }

/** 1回のタッチの間の状態（ピンチとドラッグで共有） */
private class TouchState {
    var pinched = false
}

/** 文字の中心を at に合わせて描く。 */
internal fun DrawScope.drawLabel(tm: TextMeasurer, text: String, at: P, color: Color, style: TextStyle) {
    val layout = tm.measure(text, style.copy(color = color))
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
}

/** HudPainter の画面の描く先: Compose の DrawScope に描く。文字は TextMeasurer で測る */
private class ComposeHudPainter(private val scope: DrawScope, private val tm: TextMeasurer) : HudPainter {
    private fun HudDash.effect(): PathEffect = (platform as PathEffect?) ?: PathEffect.dashPathEffect(intervals).also { platform = it }

    private fun HudStroke.style(): Stroke = (platform as Stroke?) ?: Stroke(width, cap = cap, join = join, pathEffect = dash?.effect()).also { platform = it }

    private fun HudPath.compose(): Path = (platform as Path?) ?: Path().also { p ->
        if (evenOdd) p.fillType = PathFillType.EvenOdd
        forEach { op, v, i ->
            when (op) {
                HudPath.MOVE -> p.moveTo(v[i], v[i + 1])
                HudPath.LINE -> p.lineTo(v[i], v[i + 1])
                HudPath.CLOSE -> p.close()
                HudPath.OVAL -> p.addOval(Rect(v[i], v[i + 1], v[i + 2], v[i + 3]))
            }
        }
        platform = p
    }

    override fun fillAll(color: Color) = scope.drawRect(color)

    override fun drawRect(left: Float, top: Float, width: Float, height: Float, color: Color, stroke: HudStroke?) =
        scope.drawRect(color, topLeft = Offset(left, top), size = Size(width, height), style = stroke?.style() ?: Fill)

    override fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, color: Color, stroke: HudStroke) =
        scope.drawLine(color, Offset(x0, y0), Offset(x1, y1), strokeWidth = stroke.width, cap = stroke.cap, pathEffect = stroke.dash?.effect())

    override fun drawPath(path: HudPath, color: Color, stroke: HudStroke?) = scope.drawPath(path.compose(), color, style = stroke?.style() ?: Fill)

    override fun drawArc(left: Float, top: Float, width: Float, height: Float, startDeg: Float, sweepDeg: Float, color: Color, stroke: HudStroke) =
        scope.drawArc(color, startDeg, sweepDeg, useCenter = false, topLeft = Offset(left, top), size = Size(width, height), style = stroke.style())

    override fun drawCircle(cx: Float, cy: Float, radius: Float, color: Color, stroke: HudStroke?) =
        scope.drawCircle(color, radius = radius, center = Offset(cx, cy), style = stroke?.style() ?: Fill)

    override fun measure(text: String, style: HudTextStyle): HudTextLayout {
        val layout = tm.measure(
            text,
            TextStyle(fontFamily = FontFamily.Monospace, fontSize = style.sp.sp, fontWeight = if (style.bold) FontWeight.Bold else null, color = style.color),
        )
        return HudTextLayout(text, style, layout.size.width, layout.size.height, layout)
    }

    override fun drawText(layout: HudTextLayout, left: Float, top: Float, color: Color, draw: HudTextDraw?) = scope.drawText(
        layout.platform as TextLayoutResult, color = color, topLeft = Offset(left, top),
        drawStyle = when (draw) {
            null -> null
            HudTextDraw.Fill -> Fill
            is HudTextDraw.Outline -> Stroke(draw.width, join = StrokeJoin.Round)
        },
    )

    override fun clip(left: Float, top: Float, right: Float, bottom: Float, block: () -> Unit) = scope.clipRect(left, top, right, bottom) { block() }

    override fun rotate(degrees: Float, px: Float, py: Float, block: () -> Unit) = scope.rotate(degrees, pivot = Offset(px, py)) { block() }

    override fun transform(dx: Float, dy: Float, degrees: Float, block: () -> Unit) =
        scope.withTransform({
            translate(dx, dy)
            rotate(degrees, pivot = Offset.Zero)
        }) { block() }
}
