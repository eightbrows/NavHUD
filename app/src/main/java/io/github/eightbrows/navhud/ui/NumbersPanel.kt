package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.view.HudFormat
import io.github.eightbrows.navhud.core.view.NumberField
import io.github.eightbrows.navhud.core.view.NumberLayout
import io.github.eightbrows.navhud.core.view.NumberRows
import io.github.eightbrows.navhud.core.view.RebuildCounts
import java.time.ZoneId

/**
 * 数値の表示（上部バーの下、4行。左の列 = 時刻と WP、右 = 自機の値）。見出しは値の左に小さく並べる。箱なしで、文字に黒の縁取り。
 * 1行目: TIME ｜ LAT/LON、2行目: ETA ｜ GS・HDG、3行目: TGT ｜ ALT・V/S、4行目: DDL ｜ AGL。
 * 次の WP の名前・方位・距離は地図上の WP の文字で見る。
 * 幅は欄ごとのいちばん長くなる値（NumberRows.SAMPLES）を先に取り、左の列は全部の行で同じ幅（core の NumberLayout）。
 * 幅が足りない画面では、全部の行の文字を同じ倍率で縮める。
 * 不透明度は設定（numbersOpacityPct）。TIME はいつも UI の色。警告の表示（締切超過の DDL、CAL / MAG の付いた HDG、
 * 負のまま出す設定の負の AGL）は常に 100%。
 * タップで画面の明るさ 1 と 2 を切り替え（onTap）、長押しで全点灯（onLongPress）。欄の外まで動いた指はタップにしない（ボタンと同じ）。
 * 上下の余白は受け取らない: 上部バーのボタンの押せる範囲（48dp）が、上の余白まで広がっているため
 */
@Composable
internal fun NumbersPanel(state: NavState, zone: ZoneId, valueColor: Color, onTap: () -> Unit, onLongPress: () -> Unit) {
    // 組み直しの回数（開発者モードのログ）
    SideEffect { RebuildCounts.numbers.incrementAndGet() }
    val alpha = state.settings.numbersOpacityPct / 100f
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Tuning.NUMBERS_PADDING_V_DP.dp)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.brightness_toggle),
                onLongClickLabel = stringResource(R.string.brightness_full),
                onLongClick = onLongPress,
                onClick = onTap,
            )
            .padding(horizontal = 10.dp),
    ) {
        val gap = Tuning.NUMBERS_CELL_GAP_DP
        // 欄ごとの要る幅 [dp]（見出し + すき間 + 値 + 小さな文字。丸めの分を少し足す）
        val needs = remember(density) {
            NumberRows.ROWS.map { row ->
                row.map { f ->
                    val s = NumberRows.SAMPLES.getValue(f)
                    val px = tm.measure(s.caption, HudText.caption).size.width + tm.measure(s.value, HudText.mono15).size.width +
                        (if (s.small.isEmpty()) 0 else tm.measure(s.small, HudText.caption).size.width)
                    with(density) { px.toDp().value } + Tuning.NUMBERS_CAPTION_PAD_DP + 1f
                }
            }
        }
        val fit = NumberLayout.fit(needs, with(density) { constraints.maxWidth.toDp().value }, gap)
        Column(verticalArrangement = Arrangement.spacedBy(Tuning.NUMBERS_ROW_GAP_DP.dp)) {
            NumberRows.ROWS.forEachIndexed { i, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                    row.forEachIndexed { j, field ->
                        NumberFieldCell(state, zone, field, valueColor, alpha, Modifier.width(fit.widths[i][j].dp), fit.scale)
                    }
                }
            }
        }
    }
}

/** 数値の欄 1 つ（見出し・値・色・不透明度・タップ）。幅は modifier、文字の倍率は textScale */
@Composable
private fun NumberFieldCell(
    state: NavState,
    zone: ZoneId,
    field: NumberField,
    valueColor: Color,
    alpha: Float,
    modifier: Modifier,
    textScale: Float,
) {
    val n = Modifier.alpha(alpha)
    val c = field.caption
    when (field) {
        // TIME はいつも UI の色（NO FIX でもグレーにしない）
        NumberField.TIME -> NumberCell(c, AnnotatedString(HudFormat.time(state.nowMs, zone)), HudColors.Scale, modifier.then(n), textScale)
        NumberField.ETA -> NumberCell(c, AnnotatedString(HudFormat.time(state.etaMs, zone)), valueColor, modifier.then(n), textScale)
        NumberField.TGT -> NumberCell(c, AnnotatedString(HudFormat.countdown(state.targetCountdownSec)), valueColor, modifier.then(n), textScale)
        // 締切を過ぎたら警告なので 100%
        NumberField.DDL -> {
            val d = state.deadlineCountdownSec
            val over = d != null && d < 0
            NumberCell(c, AnnotatedString(HudFormat.countdown(d)), if (over) HudColors.Warning else valueColor, if (over) modifier else modifier.then(n), textScale)
        }
        NumberField.LAT_LON -> NumberCell(c, AnnotatedString(HudFormat.latLon(state.fix?.lat, state.fix?.lon)), valueColor, modifier.then(n), textScale)
        NumberField.GS -> NumberCell(c, AnnotatedString(HudFormat.speedKmh(state.groundSpeedMps)), valueColor, modifier.then(n), textScale)
        NumberField.HDG -> {
            // 値の横に実際のソース（小さく。GPS / HLD / TRK）
            val src = headingSourceLabel(state)
            val small = SpanStyle(fontSize = HudText.caption.fontSize * textScale)
            val value = buildAnnotatedString {
                append(HudFormat.bearing(state.heading.deg))
                // 付記の色: GPS / HLD は水色、TRK は橙（設定画面の囲みの札と同じ）
                val srcColor = if (state.heading.src == HeadingSrc.TRACK) HudColors.HeadingTrack else HudColors.HeadingGps
                if (src.isNotEmpty()) withStyle(small.copy(color = srcColor)) { append(" $src") }
            }
            NumberCell(c, value, valueColor, modifier.then(n), textScale)
        }
        NumberField.ALT -> NumberCell(c, AnnotatedString(HudFormat.altitude(state.altM)), valueColor, modifier.then(n), textScale)
        // 地上高: 設定「地上高の負の値」が「負のまま出す」で 0 未満なら、DDL を過ぎたときと同じ警告の色・100%
        NumberField.AGL -> {
            val agl = HudFormat.agl(state.aglM, state.settings.aglNegative)
            NumberCell(c, AnnotatedString(agl.text), if (agl.warning) HudColors.Warning else valueColor, if (agl.warning) modifier else modifier.then(n), textScale)
        }
        // V/S
        NumberField.VS -> NumberCell(c, AnnotatedString(HudFormat.verticalSpeed(state.verticalSpeedMpm)), valueColor, modifier.then(n), textScale)
    }
}

/**
 * 数値のセル: 見出しを値の左に小さく並べる。幅は modifier で決める。textScale は文字の倍率（入りきらない画面だけ 1 未満。全部の行で同じ）。
 */
@Composable
private fun NumberCell(caption: String, value: AnnotatedString, color: Color, modifier: Modifier, textScale: Float = 1f) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        OutlinedText(
            AnnotatedString(caption),
            HudText.caption.copy(fontSize = HudText.caption.fontSize * textScale),
            Modifier.padding(end = Tuning.NUMBERS_CAPTION_PAD_DP.dp, bottom = 2.dp),
        )
        OutlinedText(value, HudText.mono15.copy(color = color, fontSize = HudText.mono15.fontSize * textScale))
    }
}
