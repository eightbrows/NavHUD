package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.view.RangeButtonFace
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.SideValues

/**
 * 右の操作列（右下の WP ボタン列のすぐ上）。頻繁に押すので大きめ（52dp 角）。ボタンの地は少し透ける黒（Tuning.SIDE_BUTTON_BG_ALPHA）。上から −（広域へ）/ 縮尺の表示（自機から1つ目の距離環の距離。
 * タップで AUTO の ON / OFF）/ ＋（詳細へ）。PAN 中は縮尺の表示が「PAN」になり、＋ の左に「現在地」（現在地の表示に戻る）。
 * ボタンは列の右寄せで、「現在地」が出ても − / 縮尺 / ＋ は動かない（core の MainLayout.sideButtons と同じ置き方）。
 */
@Composable
internal fun SideColumn(
    values: SideValues,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggleAutoRange: () -> Unit,
    onEndPan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 組み直しの回数（開発者モードのログ。20261216-D06）
    SideEffect { RebuildCounts.side.incrementAndGet() }
    Column(
        modifier.padding(vertical = SidePaddingV, horizontal = (SideColumnWidth - SideButtonSize) / 2),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(SideButtonGap),
    ) {
        val a = values.buttonOpacityPct / 100f
        SideButton("−", onZoomOut, fontSize = 22.sp, alpha = a, backdrop = true)
        RangeButton(values.face, onToggleAutoRange, alpha = a)
        Row(horizontalArrangement = Arrangement.spacedBy(SideButtonGap)) {
            if (values.panning) SideButton(stringResource(R.string.side_here), onEndPan, color = HudColors.Caution, inverted = true, alpha = a, backdrop = true)
            SideButton("＋", onZoomIn, fontSize = 22.sp, alpha = a, backdrop = true)
        }
    }
}

/**
 * 縮尺のボタン（操作列の真ん中、§6.1）: 運転席からセンターコンソールの画面で読めるよう、中は R1 の距離（例「500m」）だけを
 * 太く大きく出す（ボタンの幅に収まる大きさ。上限 Tuning.RANGE_BUTTON_MAX_SP）。タップで AUTO の ON / OFF。
 * AUTO は塗りつぶし（ボタンの不透明度そのまま）に黒の文字とボタンの色の縁取り、手動は枠だけ（文字に黒の縁取り）。
 * PAN 中は黄色で「PAN」と距離（§6.10）。
 */
@Composable
private fun RangeButton(face: RangeButtonFace, onClick: () -> Unit, alpha: Float) {
    // 印はボタンに重ねるだけで、ボタンの大きさ・文字・押す所は変えない（印を押してもボタンを押したことになる）
    Box(Modifier.width(SideButtonSize).height(SideButtonSize)) {
        RangeButtonBody(face, onClick, alpha)
        face.mark?.let { RangeWidenMark(it, alpha, Modifier.align(Alignment.TopEnd)) }
    }
}

/**
 * 縮尺のボタンの右上の ▲（20261218-D01）: 自動縮尺の広域の上限を広域側にしている間だけ。2 段からは段数を添える。
 * AUTO のボタンは UI の色で塗ってあるので、黒い地に UI の色で書き、右上の隅から少し外へ出す
 */
@Composable
private fun RangeWidenMark(text: String, alpha: Float, modifier: Modifier) {
    val c = HudColors.Scale
    val shape = RoundedCornerShape(3.dp)
    val size = Tuning.RANGE_WIDEN_MARK_SP.sp
    Text(
        text,
        modifier
            .offset(x = Tuning.RANGE_WIDEN_MARK_OUT_X_DP.dp, y = -Tuning.RANGE_WIDEN_MARK_OUT_Y_DP.dp)
            .alpha(alpha)
            .background(HudColors.Background, shape)
            .border(1.dp, c, shape)
            .padding(horizontal = Tuning.RANGE_WIDEN_MARK_PAD_DP.dp),
        style = HudText.mono13.copy(color = c, fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * 1.2f),
        maxLines = 1,
    )
}

/** 縮尺のボタンの本体（枠・塗り・文字・押す所） */
@Composable
private fun RangeButtonBody(face: RangeButtonFace, onClick: () -> Unit, alpha: Float) {
    if (face.pan) {
        SideButton(face.text, onClick, color = HudColors.Caution, alpha = alpha, backdrop = true)
        return
    }
    val label = face.text
    val auto = face.filled
    val c = HudColors.Scale
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = HudText.mono13.copy(fontWeight = FontWeight.Bold, fontSize = Tuning.RANGE_BUTTON_MAX_SP.sp)
    // ボタンの幅（左右の余白を除く）に収まる大きさ
    // 文字を測るのは、縮尺の文字が変わったときだけ
    val fontSize = remember(label, density) {
        with(density) {
            val avail = (SideButtonSize - Tuning.RANGE_BUTTON_TEXT_PAD_DP.dp * 2).toPx()
            val w = tm.measure(label, base).size.width.coerceAtLeast(1)
            (Tuning.RANGE_BUTTON_MAX_SP * minOf(1f, avail / w)).sp
        }
    }
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .width(SideButtonSize)
            .height(SideButtonSize)
            .sideBackdrop(alpha, shape)
            .border(1.dp, c.copy(alpha = c.alpha * alpha), shape)
            .then(if (auto) Modifier.background(c.copy(alpha = c.alpha * alpha), shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        OverlayButtonText(label, c, inverted = auto, alpha = alpha, style = base.copy(fontSize = fontSize, lineHeight = fontSize * 1.1f))
    }
}

@Composable
internal fun SideButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    inverted: Boolean = false,
    color: Color = HudColors.Scale,
    height: Dp = SideButtonSize,
    width: Dp = SideButtonSize,
    fontSize: TextUnit = 12.sp,
    /** ボタンの不透明度（設定）。押せないとき（グレー）も同じ */
    alpha: Float = 1f,
    /** 地を少し透ける黒で塗る（右の操作列） */
    backdrop: Boolean = false,
    /** 光っている（REPLAY の自動停止の知らせ。20261216-D03）: 地を文字の色で薄く塗る（ON の反転より薄い） */
    flash: Boolean = false,
) {
    val c = if (enabled) color else HudColors.WpReached
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .width(width)
            .height(height)
            .then(if (backdrop) Modifier.sideBackdrop(alpha, shape) else Modifier)
            .then(if (flash) Modifier.background(c.copy(alpha = alpha * Tuning.REPLAY_AUTO_PAUSE_FLASH_ALPHA), shape) else Modifier)
            .overlayButton(c, inverted, alpha, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val style = HudText.mono13.copy(fontSize = fontSize, lineHeight = fontSize * 1.15f)
        OverlayButtonText(text, c, inverted, alpha, style, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/**
 * 地図に重ねるボタンの枠と塗り（§6.1）。背景は塗らず枠だけ。ON（反転）は塗るが、塗りの不透明度は
 * ボタンの不透明度 × Tuning.BUTTON_ON_FILL_ALPHA（裏の地図の線が透けて見える）。枠もボタンの不透明度で薄くする。
 */
private fun Modifier.sideBackdrop(alpha: Float, shape: Shape): Modifier =
    background(HudColors.Background.copy(alpha = alpha * Tuning.SIDE_BUTTON_BG_ALPHA), shape)

/** 右の操作列の幅（ボタン 52dp ＋ 余白） */
internal val SideColumnWidth = Tuning.SIDE_COLUMN_WIDTH_DP.dp

internal val SideButtonSize = Tuning.SIDE_BUTTON_DP.dp

internal val SideButtonGap = Tuning.SIDE_BUTTON_GAP_DP.dp

internal val SidePaddingV = Tuning.SIDE_COLUMN_PADDING_V_DP.dp

/** 操作列の 3 行（− / 縮尺 / 現在地と ＋）の高さ（上下の余白を含む。PAN でも同じ） */
internal val SideGroupHeight = SideButtonSize * 3 + SideButtonGap * 2 + SidePaddingV * 2
