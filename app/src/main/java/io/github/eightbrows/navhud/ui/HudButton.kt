package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.core.Tuning

@Composable
internal fun HudButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    small: Boolean = false,
    inverted: Boolean = false,
    fill: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /**
     * 長押しを受けて何もしない（開発者モードが OFF の ⚙）。onLongClick が null のときだけ見る。
     * false なら長押しは押したのと同じ（Compose の決まり）
     */
    swallowLongClick: Boolean = false,
    /** 地図に重ねるボタン（上部バー）ならボタンの不透明度（設定）。null は設定画面などのボタン（不透明度は変えない） */
    overlayAlpha: Float? = null,
    /** 内側の左右の余白の倍率（上部バーは Tuning.TOP_BAR_BUTTON_PAD_SCALE） */
    padScale: Float = 1f,
    /** 文字の倍率（上部バーが入りきらないときだけ 1 より小さい。TopBarFit） */
    textScale: Float = 1f,
    /** 決まった高さ（上部バーは Tuning.TOP_BAR_BUTTON_HEIGHT_DP でそろえる）。null は文字の高さと余白から */
    height: Dp? = null,
    /** 決まった幅（上部バーの ⚙）。null は文字の幅と余白から */
    width: Dp? = null,
) {
    val color = if (enabled) HudColors.Scale else HudColors.WpReached
    val shape = RoundedCornerShape(4.dp)
    Box(
        (if (fill) Modifier.fillMaxWidth() else Modifier)
            .then(if (height != null) Modifier.height(height) else Modifier)
            .then(if (width != null) Modifier.width(width) else Modifier)
            .then(
                if (overlayAlpha != null) {
                    Modifier.overlayButton(color, inverted, overlayAlpha, shape)
                } else {
                    // 背景は塗らない。状態を示す反転のときだけ塗る
                    Modifier.border(1.dp, color, shape).then(if (inverted) Modifier.background(color, shape) else Modifier)
                },
            )
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick ?: if (swallowLongClick) ({}) else null,
                hapticFeedbackEnabled = onLongClick != null,
            )
            .padding(horizontal = hudButtonPadH(small) * padScale, vertical = if (small) 3.dp else 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = hudButtonStyle(small, textScale)
        when {
            overlayAlpha != null -> OverlayButtonText(text, color, inverted, overlayAlpha, style)
            inverted -> Text(text, style = style.copy(color = HudColors.Background))
            else -> OutlinedText(AnnotatedString(text), style.copy(color = color))
        }
    }
}

/** HudButton の内側の左右の余白（倍率 1 のとき） */
internal fun hudButtonPadH(small: Boolean) = if (small) 8.dp else 10.dp

/** HudButton の文字（textScale は上部バーが入りきらないときの倍率） */
internal fun hudButtonStyle(small: Boolean, textScale: Float = 1f) =
    HudText.mono13.copy(fontSize = (if (small) 12.sp else 13.sp) * textScale)

internal fun Modifier.overlayButton(color: Color, inverted: Boolean, alpha: Float, shape: Shape, fillAlpha: Float = Tuning.BUTTON_ON_FILL_ALPHA): Modifier =
    border(1.dp, color.copy(alpha = color.alpha * alpha), shape)
        .then(if (inverted) Modifier.background(color.copy(alpha = color.alpha * alpha * fillAlpha), shape) else Modifier)

/**
 * 地図に重ねるボタンの文字。ふだんは黒の縁取りを付けた文字。ON（反転）は黒の文字に、塗りが薄くても読めるよう
 * ボタンの色の細い縁取り（Tuning.BUTTON_ON_TEXT_OUTLINE_DP）。全体をボタンの不透明度で薄くする。
 */
@Composable
internal fun OverlayButtonText(
    text: String,
    color: Color,
    inverted: Boolean,
    alpha: Float,
    style: TextStyle,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
) {
    val m = Modifier.alpha(alpha)
    if (inverted) {
        OutlinedText(
            AnnotatedString(text), style.copy(color = HudColors.Background), m, maxLines, textAlign,
            outlineColor = color, outlineWidth = Tuning.BUTTON_ON_TEXT_OUTLINE_DP.dp,
        )
    } else {
        OutlinedText(AnnotatedString(text), style.copy(color = color), m, maxLines, textAlign)
    }
}

/**
 * 数値の表示（上部バーの下の4行）とボタンの文字。地図の上に箱なしで重ねるので、黒の縁取りを下に描いて線や環の上でも読めるようにする。
 * 縁取りの太さは Tuning.TEXT_OUTLINE_DP。入りきらなければ … で省く。
 */
@Composable
internal fun OutlinedText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
    outlineColor: Color = Color.Black,
    outlineWidth: Dp = Tuning.TEXT_OUTLINE_DP.dp,
) {
    val w = with(LocalDensity.current) { outlineWidth.toPx() }
    // 縁取りの層は文字の色を指定しない（部分ごとの色も外して縁取りの色にする）
    val plain = AnnotatedString(
        text.text,
        text.spanStyles.map { AnnotatedString.Range(it.item.copy(color = Color.Unspecified), it.start, it.end) },
    )
    Box(modifier) {
        Text(
            plain,
            style = style.copy(color = outlineColor, drawStyle = Stroke(width = w, join = StrokeJoin.Round)),
            maxLines = maxLines,
            textAlign = textAlign,
            overflow = TextOverflow.Ellipsis,
        )
        Text(text, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = textAlign)
    }
}
