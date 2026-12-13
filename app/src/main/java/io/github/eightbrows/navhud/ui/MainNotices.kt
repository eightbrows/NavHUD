package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.MainLayout
import kotlin.math.roundToInt

/**
 * WP ボタン列のすぐ上の知らせ: 左の列の右から画面の右端までの幅に出し、長い文は折り返す。
 * その幅で右の操作列（− / 縮尺 / ＋）の高さまで届くときは、右の操作列の左までの幅にする（core の MainLayout.noticeRight）。
 * 上から 案内（黄色）、ひとこと（UI の色）。
 */
@Composable
internal fun NoticeArea(boxes: List<Pair<String, Color>>, left: Float, width: Float, bottom: Float, sideRect: HudRect) {
    val density = LocalDensity.current
    val tm = rememberTextMeasurer()
    val m = with(density) { Tuning.NOTICE_MARGIN_H_DP.dp.toPx() }
    val padH = with(density) { (NoticePadH + 1.dp).toPx() * 2 }
    val padV = with(density) { (NoticePadV + 1.dp).toPx() * 2 }
    val gap = with(density) { Tuning.NOTICE_GAP_DP.dp.toPx() }
    val bottomPx = bottom - with(density) { Tuning.NOTICE_MARGIN_BOTTOM_DP.dp.toPx() }
    val l = left + m
    // 文を測るのは、文・置き場所・文字の大きさが変わったときだけ
    val r = remember(boxes, l, width, bottomPx, sideRect, density) {
        MainLayout.noticeRight(l, width - m, bottomPx, sideRect.copy(left = sideRect.left - m)) { wPx ->
            val inner = (wPx - padH).roundToInt().coerceAtLeast(1)
            boxes.sumOf { (t, _) -> tm.measure(t, NoticeStyle, constraints = Constraints(maxWidth = inner)).size.height.toDouble() + padV }.toFloat() +
                gap * (boxes.size - 1)
        }
    }
    Box(
        Modifier
            .offset { IntOffset(l.roundToInt(), 0) }
            .width(with(density) { (r - l).coerceAtLeast(0f).toDp() })
            .height(with(density) { bottomPx.coerceAtLeast(0f).toDp() }),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Tuning.NOTICE_GAP_DP.dp)) {
            boxes.forEach { (t, c) -> NoticeBox(t, c) }
        }
    }
}

/**
 * WP ボタン列のすぐ上の知らせ: 黒の地に細い枠と文字（色は color）。読み込んだ結果などのひとことは UI の色、
 * NO FIX のときの案内は黄色。長い文は折り返す
 */
@Composable
private fun NoticeBox(text: String, color: Color) {
    Text(
        text,
        style = NoticeStyle.copy(color = color),
        modifier = Modifier
            .background(HudColors.Background.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .padding(horizontal = NoticePadH, vertical = NoticePadV),
    )
}

/** 知らせの文字と、枠の内側の余白（左右・上下） */
private val NoticeStyle get() = HudText.caption.copy(fontSize = 13.sp, textAlign = TextAlign.Center)

private val NoticePadH = 10.dp

private val NoticePadV = 6.dp

/** NO FIX のときの案内（WP ボタン列のすぐ上に出す）。 */
@Composable
internal fun noFixHint(state: NavState, replay: ReplayUiState, live: LiveUiState): String? =
    if (state.sourceKind == SourceKind.LIVE) {
        when {
            live.permission == LocationPermission.UNKNOWN -> stringResource(R.string.hint_waiting_permission)
            !live.gpsEnabled -> stringResource(R.string.hint_gps_off)
            state.fix == null -> stringResource(R.string.hint_acquiring_gps)
            else -> null
        }
    } else {
        when {
            replay.loading -> stringResource(R.string.loading)
            replay.message != null -> replay.message.asString()
            replay.fileName == null -> stringResource(R.string.hint_choose_track)
            else -> null
        }
    }

/** 位置情報の権限が拒否されたときの案内（§6.8）。リプレイは使える。 */
@Composable
internal fun PermissionBox(
    permission: LocationPermission,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onUseReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .background(HudColors.Background)
            .border(2.dp, HudColors.Caution)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.perm_title), style = HudText.mono15.copy(color = HudColors.Caution, fontWeight = FontWeight.Bold, fontSize = 17.sp))
        Text(
            if (permission == LocationPermission.APPROXIMATE_ONLY) {
                stringResource(R.string.perm_approximate)
            } else {
                stringResource(R.string.perm_denied)
            },
            style = HudText.caption.copy(color = HudColors.Scale, fontSize = 13.sp),
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton(stringResource(R.string.perm_allow), onRequest)
            HudButton(stringResource(R.string.perm_open_settings), onOpenSettings)
        }
        HudButton(stringResource(R.string.perm_switch_replay), onUseReplay)
    }
}
