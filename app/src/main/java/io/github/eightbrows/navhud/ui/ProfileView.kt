package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.settings.ProfileSize
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.ProfileBuilder
import io.github.eightbrows.navhud.core.view.ProfileKey
import io.github.eightbrows.navhud.core.view.ProfileMetrics
import io.github.eightbrows.navhud.core.view.RebuildCounts

private val AxisStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.PROFILE_TEXT_SP.sp)
private val NameStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = Tuning.PROFILE_TEXT_SP.sp)

/**
 * 標高プロファイル（§6.6）。座標は core（ProfileBuilder）で計算済みのものを描くだけ。
 * 20261216-D06 から、NavState のうち使う値（core の ProfileKey）だけを受け取り、それが変わったときだけ作り直す（時刻だけが進む tick では作り直さない）
 */
@Composable
fun ProfileView(key: ProfileKey, modifier: Modifier = Modifier) {
    // 組み直しの回数（開発者モードのログ。20261216-D06）
    SideEffect { RebuildCounts.profile.incrementAndGet() }
    val density = LocalDensity.current.density
    val metrics = remember(density) { ProfileMetrics().scaled(density) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // 中・大では WP の名前も描く（小は高さが足りない）
    val showNames = key.profileSize == ProfileSize.MEDIUM || key.profileSize == ProfileSize.LARGE
    val scene = remember(key, size, metrics, showNames) {
        if (size == IntSize.Zero) null
        else ProfileBuilder.build(key.toState(), HudRect(0f, 0f, size.width.toFloat(), size.height.toFloat()), metrics, showNames)
    }
    // 破線の形は大きさが同じなら作り置く（20261216-D06。描くたびに作らない）
    val dash = remember(metrics) {
        PathEffect.dashPathEffect(floatArrayOf(Tuning.PROFILE_DASH_ON_DP * density, Tuning.PROFILE_DASH_OFF_DP * density))
    }
    val tm = rememberTextMeasurer()
    Canvas(modifier.clipToBounds().onSizeChanged { size = it }) {
        // 地図の上に重ねるので半透明の地
        drawRect(HudColors.Background.copy(alpha = Tuning.OVERLAY_ALPHA))
        val sc = scene ?: return@Canvas
        for (s in sc.segments) {
            drawLine(
                HudColors.of(s.ink), Offset(s.a.x, s.a.y), Offset(s.b.x, s.b.y),
                strokeWidth = Tuning.PROFILE_LINE_DP * density,
                pathEffect = if (s.dashed) dash else null,
            )
        }
        for (p in sc.points) {
            val c = HudColors.of(p.ink)
            drawCircle(c, radius = Tuning.PROFILE_POINT_RADIUS_DP * density, center = Offset(p.at.x, p.at.y))
            p.name?.let { drawLabel(tm, it, P(p.at.x, p.at.y - Tuning.PROFILE_NAME_OFFSET_DP * density), c, NameStyle) }
        }
        for (l in sc.labels) drawLabel(tm, l.text, l.at, HudColors.of(l.ink), AxisStyle)
    }
}
