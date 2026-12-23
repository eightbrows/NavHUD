package io.github.eightbrows.navhud.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.replay.AutoPauseNotice
import io.github.eightbrows.navhud.core.replay.ReplaySpeed
import io.github.eightbrows.navhud.core.replay.SeekDrag
import io.github.eightbrows.navhud.core.replay.SeekPress
import io.github.eightbrows.navhud.core.replay.SeekSteps
import io.github.eightbrows.navhud.core.view.MainLayout
import io.github.eightbrows.navhud.core.view.RebuildCounts
import kotlinx.coroutines.delay

/**
 * 左の列（軌跡の操作。数値の欄の下。縮尺の操作列とは逆の左側）。並びは core の MainLayout.trackControls:
 * LIVE は ⇄ LIVE だけ。REPLAY は上から ⇄ REPLAY、FILE（ファイルの画面を開く）、縦の再生位置のスライダー（残りの高さいっぱい。
 * 下が始まり、上が終わり。指を離したときにシークする。長押しからはコマ送り）、再生 / 一時停止（▶ / ❚❚、終わりは END）、
 * 倍速の ＋ / ×N / −（×1 / ×2 / ×5 / ×10 / ×30。端ではグレー）。よく押す倍速のボタンを、指に近い一番下に置く。
 * 不透明度はボタンの不透明度（設定。右の操作列と同じ）。
 */
@Composable
internal fun TrackColumn(
    state: NavState,
    replay: ReplayUiState,
    onToggleSourceKind: () -> Unit,
    onPickTrack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    onSeek: (Long) -> Unit,
    /** スライダーのコマ送りを始めた（true）・終えた（false） */
    onSeekSteps: (Boolean) -> Unit,
    /** REPLAY の自動停止の知らせ。知らせている間、再生ボタンが控えめに点滅する */
    autoPause: AutoPauseNotice?,
    autoPauseSince: Long?,
    modifier: Modifier = Modifier,
) {
    // 組み直しの回数（開発者モードのログ）
    SideEffect { RebuildCounts.track.incrementAndGet() }
    val start = replay.startMs
    val end = replay.endMs
    val a = state.settings.buttonOpacityPct / 100f
    val trackH = Tuning.TRACK_BUTTON_HEIGHT_DP.dp
    val speedH = Tuning.REPLAY_SPEED_BUTTON_HEIGHT_DP.dp
    Column(
        modifier.padding(vertical = SidePaddingV),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SideButtonGap),
    ) {
        for (c in MainLayout.trackControls(state.sourceKind)) when (c) {
            // タップで LIVE ⇔ REPLAY（2 行: ⇄ と今の入力）
            MainLayout.TrackControl.SOURCE -> {
                val kind = if (state.sourceKind == SourceKind.LIVE) "LIVE" else "REPLAY"
                SideButton("⇄\n$kind", onToggleSourceKind, height = trackH, alpha = a)
            }
            // ファイルの画面（軌跡）を開く
            MainLayout.TrackControl.FILE -> SideButton("FILE", onPickTrack, height = trackH, alpha = a)
            // 再生位置のスライダー: FILE のすぐ下から、再生のボタンのすぐ上まで
            MainLayout.TrackControl.SEEK -> if (start != null && end != null && end > start) {
                VerticalSeekBar(
                    range = start..end,
                    nowMs = (state.nowMs ?: start).coerceIn(start, end),
                    onSeek = onSeek,
                    onSteps = onSeekSteps,
                    pressMs = state.settings.seekStepPressMs.toLong(),
                    stepMs = state.settings.seekStepSec * 1000L,
                    alpha = a,
                    modifier = Modifier.weight(1f).width(SideButtonSize),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            MainLayout.TrackControl.PLAY -> {
                val play = when {
                    replay.finished -> "END"
                    state.playing -> "❚❚"
                    else -> "▶"
                }
                PlayButton(play, onTogglePlay, enabled = replay.ready && !replay.finished, alpha = a, autoPause, autoPauseSince)
            }
            // 倍速（一番下）: ＋ で1段速く、− で1段遅く。×N は表示だけ
            MainLayout.TrackControl.FASTER ->
                SideButton("＋", onFaster, enabled = ReplaySpeed.faster(replay.speed) != null, height = speedH, fontSize = 20.sp, alpha = a)
            MainLayout.TrackControl.SPEED -> OutlinedText(AnnotatedString("×${replay.speed}"), HudText.mono15.copy(fontSize = 14.sp), Modifier.alpha(a))
            MainLayout.TrackControl.SLOWER ->
                SideButton("−", onSlower, enabled = ReplaySpeed.slower(replay.speed) != null, height = speedH, fontSize = 20.sp, alpha = a)
        }
    }
}

/**
 * 縦の再生位置のスライダー: 下が始まり（0）、上が終わり（1）。つまみを上へ動かすと先へ進む。触った所へすぐ動き、
 * 指を離したら onRelease（最後に動かした所でシークする。core の SeekDrag）。幅いっぱいが触れる範囲（線は細く、つまみは大きめ）。
 * 指を動かしている間は、このスライダーを描き直すだけ: 指の位置は描くときに読むので、左の列もほかの部品も組み直さない。
 *
 * 長押し（pressMs。設定「コマ送りに入る長押しの時間」。待つ間に指が大きく動いたらふつうのドラッグ）してから動かすと、コマ送り（core の SeekSteps）:
 * 8dp で stepMs（設定「コマ送りの秒数」）ずつ、コマが変わるたびに onSeek。つまみの近くを長押ししたら今の時刻から、離れた所なら触った所の時刻から始める。
 * その間はつまみと棒の色を変え（HudColors.SeekStep）、onSteps(true)〜onSteps(false) で知らせる（再生中なら時計を止めておく）
 */
@Composable
private fun VerticalSeekBar(
    range: LongRange,
    nowMs: Long,
    onSeek: (Long) -> Unit,
    onSteps: (Boolean) -> Unit,
    pressMs: Long,
    stepMs: Long,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val seek = remember { SeekDrag() }
    // 指が動いた回数。描くときに読む（描き直すだけ）
    var moved by remember { mutableIntStateOf(0) }
    val drag: (Float) -> Unit = { f ->
        seek.move(f)
        moved++
    }
    // コマ送りの間か。描くときに読む（つまみと棒の色）
    var stepping by remember { mutableStateOf(false) }
    val latestRange by rememberUpdatedState(range)
    val latestNow by rememberUpdatedState(nowMs)
    val seekTo by rememberUpdatedState(onSeek)
    val steps by rememberUpdatedState(onSteps)
    val latestPressMs by rememberUpdatedState(pressMs)
    val latestStepMs by rememberUpdatedState(stepMs)
    val nowFraction = (nowMs - range.first).toFloat() / (range.last - range.first)
    val fraction = seek.shown(nowFraction)
    val density = LocalDensity.current
    val thumbR = with(density) { (Tuning.REPLAY_SEEK_THUMB_DP / 2).dp.toPx() }
    val track = with(density) { Tuning.REPLAY_SEEK_TRACK_DP.dp.toPx() }
    val maxExclusion = with(density) { Tuning.SEEK_GESTURE_EXCLUSION_MAX_DP.dp.toPx() }
    val slop = with(density) { Tuning.SEEK_STEP_SLOP_DP.dp.toPx() }
    val grab = with(density) { Tuning.SEEK_STEP_GRAB_DP.dp.toPx() }
    val stepPx = with(density) { Tuning.SEEK_STEP_DP.dp.toPx() }
    val on = HudColors.Scale
    val off = HudColors.WpReached
    Canvas(
        modifier
            // 自分の層: 指が動いて描き直すのは、このスライダーだけ
            .graphicsLayer()
            // 「戻る」ジェスチャーを止める: スライダーの範囲だけ。Android が受け付けるのは片側の縦 200dp までなので、
            // 長いときはつまみを中心に 200dp（core の MainLayout.seekExclusion）
            .systemGestureExclusion { c ->
                val h = c.size.height.toFloat()
                val y = thumbR + (h - thumbR * 2) * (1f - fraction.coerceIn(0f, 1f))
                val band = MainLayout.seekExclusion(0f, h, y, maxExclusion)
                androidx.compose.ui.geometry.Rect(0f, band.start, c.size.width.toFloat(), band.endInclusive)
            }
            .pointerInput(Unit) {
            // つまみの中心が動く範囲（上下につまみの半径の余白）で、y → 0〜1（下が 0）
            fun fracAt(y: Float): Float {
                val span = (size.height - thumbR * 2).coerceAtLeast(1f)
                return (1f - (y - thumbR) / span).coerceIn(0f, 1f)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                // 触ったときの、つまみの中心（触るとつまみは指の所へ動くので、先に覚える）
                val thumbY = latestRange.let { r -> thumbR + (size.height - thumbR * 2) * (1f - (latestNow - r.first).toFloat() / (r.last - r.first)) }
                drag(fracAt(down.position.y))
                // ふつうのドラッグか長押しか（core の SeekPress）
                val press = SeekPress(down.uptimeMillis, down.position.x, down.position.y, slop, latestPressMs)
                // 長押しと決めたときに届いていた、今の指の位置
                var y = down.position.y
                // 時間が来た。すぐには決めず、画面の処理が詰まっていて届いていない指の動きがないか、もう一度だけ待つ
                var confirming = false
                while (press.kind != SeekPress.Kind.STEPS) {
                    val e = if (press.kind == SeekPress.Kind.DRAG) awaitPointerEvent() else {
                        val left = press.deadlineMs - SystemClock.uptimeMillis()
                        val late = left <= 0
                        val wait = if (!late) left else if (confirming) 0L else Tuning.SEEK_STEP_CONFIRM_MS
                        confirming = late
                        if (wait > 0) withTimeoutOrNull(wait) { awaitPointerEvent() } else null
                    }
                    if (e == null) {
                        if (confirming) press.still()
                        continue
                    }
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    c.consume()
                    y = c.position.y
                    for (h in c.historical) press.move(h.uptimeMillis, h.position.x, h.position.y)
                    press.move(c.uptimeMillis, c.position.x, c.position.y)
                    if (press.kind != SeekPress.Kind.STEPS) drag(fracAt(y))
                }
                val r = latestRange
                if (press.kind != SeekPress.Kind.STEPS) {
                    seek.release(r.first, r.last)?.let(seekTo)
                    moved++
                    return@awaitEachGesture
                }
                // コマ送り（指を離すまで）
                steps(true)
                stepping = true
                try {
                    val touched = seek.release(r.first, r.last) ?: latestNow
                    val s = SeekSteps(r.first, r.last, SeekSteps.baseMs(down.position.y, thumbY, grab, latestNow, touched), latestNow, press.y, stepPx, latestStepMs)
                    s.move(y)
                    drag(s.fraction)
                    while (true) {
                        s.due(SystemClock.uptimeMillis())?.let(seekTo)
                        val wait = s.waitMs(SystemClock.uptimeMillis())
                        val e = (if (wait == null) awaitPointerEvent() else withTimeoutOrNull(wait) { awaitPointerEvent() }) ?: continue
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        if (s.move(c.position.y)) drag(s.fraction)
                    }
                    s.release()?.let(seekTo)
                } finally {
                    seek.clear()
                    stepping = false
                    moved++
                    steps(false)
                }
            }
        },
    ) {
        // 指の位置（動かしている間）か今の再生位置。moved を読むので、指が動くと描き直す
        val f = moved.let { seek.shown(nowFraction) }
        val x = size.width / 2
        val top = thumbR
        val bottom = size.height - thumbR
        val y = bottom - (bottom - top) * f.coerceIn(0f, 1f)
        // 線: 終わりまでの残りは暗いグレー、始まりから今までは UI の色。つまみは UI の色の丸。コマ送りの間は、棒もつまみも水色
        val done = if (stepping) HudColors.SeekStep else on.copy(alpha = on.alpha * alpha)
        drawLine(if (stepping) done else off.copy(alpha = off.alpha * alpha), Offset(x, top), Offset(x, bottom), strokeWidth = track, cap = StrokeCap.Round)
        drawLine(done, Offset(x, y), Offset(x, bottom), strokeWidth = track, cap = StrokeCap.Round)
        drawCircle(done, radius = thumbR, center = Offset(x, y))
    }
}

/**
 * 再生ボタン。再生中に画面が裏に回って一時停止になったとき、前に戻ってから一定の時間、控えめに点滅する
 * （core の AutoPauseNotice。数秒に 1 回、短く塗る）。光る・消えるの時計はこのボタンの中だけで数え、ここだけを描き直す（HUD は描き直さない）
 */
@Composable
private fun PlayButton(text: String, onClick: () -> Unit, enabled: Boolean, alpha: Float, notice: AutoPauseNotice?, since: Long?) {
    var lit by remember { mutableStateOf(false) }
    val updating = LocalScreenUpdating.current
    LaunchedEffect(notice, since, updating) {
        if (!updating) return@LaunchedEffect
        lit = false
        if (notice == null || since == null) return@LaunchedEffect
        while (true) {
            val now = SystemClock.elapsedRealtime()
            lit = notice.lit(now)
            delay(notice.nextChangeInMs(now) ?: break)
        }
        lit = false
    }
    SideButton(text, onClick, enabled = enabled, fontSize = 16.sp, alpha = alpha, flash = lit)
}
