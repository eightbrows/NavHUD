package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.WpStripLayout
import io.github.eightbrows.navhud.core.view.WpStripLayout.Face
import io.github.eightbrows.navhud.core.view.WpStripLayout.Fill
import io.github.eightbrows.navhud.core.view.WpStripLayout.Look
import io.github.eightbrows.navhud.core.view.WpStripLayout.TextLook
import io.github.eightbrows.navhud.core.view.WpStripValues

/**
 * 横並びの WP ボタン列（§6.4。いつも出す）。左から WP1, WP2…（左右にスクロール。core の WpStripLayout.items）。
 * WP の操作は FILE の WP タブ。WP リストがないときは空の列（高さは同じ）。
 * ボタンの幅は「見せる数」で決まる。次の WP が変わったら、それが中央に来るよう自動でスクロールする。
 * タップ = 到達済みの切替（到達済みは色反転、無効 WP はグレーで押せない）。長押し = その WP を地図の中心に（PAN）。
 * 次の WP は濃いマゼンタで不透明に塗り、枠はマゼンタ、文字は白の太字（20261216-D11。見た目の決まりは core の WpStripLayout.look）。
 * 文字はどのボタンも Tuning.WP_STRIP_TEXT_SP（20261216-D11 に 12sp の 1.15 倍。列とボタンの高さは同じ）。
 */
@Composable
internal fun WpStrip(
    values: WpStripValues,
    onToggleReached: (Int) -> Unit,
    onPanTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 組み直しの回数（開発者モードのログ。20261216-D06）
    SideEffect { RebuildCounts.wpStrip.incrementAndGet() }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(WpStripHeight)
            .padding(horizontal = 6.dp, vertical = Tuning.WP_STRIP_PADDING_V_DP.dp),
    ) {
        val visible = values.wpButtonsMax.coerceAtLeast(1)
        val listWidth = maxWidth
        val itemWidth = (listWidth - WpButtonGap * (visible - 1)) / visible
        val scroll = rememberScrollState()
        val density = LocalDensity.current
        val stepPx = with(density) { (itemWidth + WpButtonGap).toPx() }
        val viewPx = with(density) { listWidth.toPx() }
        val next = values.nextWpIndex
        LaunchedEffect(next, visible, values.waypoints.size, viewPx) {
            // 次の WP を左から2番目へ（1番目は1つ前の WP。次の WP が最初なら左詰め）
            val first = WpStripLayout.firstIndex(next) ?: return@LaunchedEffect
            scroll.animateScrollTo((first * stepPx).toInt().coerceIn(0, scroll.maxValue))
        }
        val a = values.buttonOpacityPct / 100f
        val items = WpStripLayout.items(values.waypoints.size)
        Row(horizontalArrangement = Arrangement.spacedBy(WpButtonGap)) {
            // WP リストがなければ空の列
            if (items.isNotEmpty()) Row(
                Modifier.width(listWidth).horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(WpButtonGap),
            ) {
                for (item in items) {
                    val i = item.index
                    val wp = values.waypoints[i]
                    val face = WpStripLayout.face(i, next, wp.enabled, wp.reached)
                    val color = when (face) {
                        Face.DISABLED -> HudColors.WpDisabled
                        Face.NEXT -> HudColors.Active
                        Face.REACHED, Face.ENABLED -> HudColors.Wp
                    }
                    WpStripButton(
                        wp.name, itemWidth, color,
                        look = WpStripLayout.look(face),
                        enabled = wp.enabled,
                        alpha = a,
                        onTap = { onToggleReached(i) },
                        onLongPress = { onPanTo(i) },
                    )
                }
                // 最後のほうでも次の WP を2番目に置けるよう、右端に空きを足す
                val slots = WpStripLayout.trailingSlots(visible)
                if (slots > 0) Spacer(Modifier.width((itemWidth + WpButtonGap) * slots - WpButtonGap))
            }
        }
    }
}

@Composable
private fun WpStripButton(
    text: String,
    width: Dp,
    /** 枠（と COLOR の文字・BUTTON の塗り）の色 */
    color: Color,
    look: Look,
    enabled: Boolean,
    /** ボタンの不透明度（設定） */
    alpha: Float,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .width(width)
            .fillMaxHeight()
            .then(
                when (look.fill) {
                    // 次の WP: 塗りはボタンの不透明度によらず不透明。枠はボタンの不透明度に従う
                    Fill.OPAQUE -> Modifier
                        .background(HudColors.WpNextFill, shape)
                        .border(1.dp, color.copy(alpha = color.alpha * alpha), shape)
                    Fill.BUTTON -> Modifier.overlayButton(color, inverted = true, alpha, shape)
                    Fill.NONE -> Modifier.overlayButton(color, inverted = false, alpha, shape)
                },
            )
            .pointerInput(enabled, onTap, onLongPress) {
                detectTapGestures(
                    onTap = { if (enabled) onTap() },
                    onLongPress = onLongPress?.let { f -> { f() } },
                )
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = HudText.mono13.copy(fontSize = Tuning.WP_STRIP_TEXT_SP.sp)
        when (look.text) {
            // 白の太字（黒の縁取り）。ボタンの不透明度に従う
            TextLook.WHITE_BOLD -> OutlinedText(AnnotatedString(text), style.copy(color = Color.White, fontWeight = FontWeight.Bold), Modifier.alpha(alpha))
            TextLook.DARK -> OverlayButtonText(text, color, inverted = true, alpha, style)
            TextLook.COLOR -> OverlayButtonText(text, color, inverted = false, alpha, style)
        }
    }
}

/** 横並びの WP ボタン列の高さ */
private val WpStripHeight = Tuning.WP_STRIP_HEIGHT_DP.dp

private val WpButtonGap = Tuning.WP_BUTTON_GAP_DP.dp
