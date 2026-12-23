package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.settings.SettingsOutline

/** いま描いている項目の、設定を変えた回数の文字（「×3」。null は出さない） */
internal val LocalCountLabel = compositionLocalOf<String?> { null }

/** 項目の名前の横の「NEW」（入った版が前に使っていた版より新しい項目） */
internal val LocalNewMark = compositionLocalOf { false }

/**
 * 共通の値の項目を描いている間 true。変えた値の強調を、プリセットの値の黄色の反転ではなく、黄色の枠と黄色の文字にする
 */
internal val LocalCommonValue = staticCompositionLocalOf { false }

/**
 * 変えた値の強調の文字: プリセットの値は黄色の地に黒の太字、共通の値（outline）は黄色の枠に黄色の太字（地は塗らない）
 */
@Composable
internal fun ChangedText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = HudText.mono14.copy(fontSize = 13.sp), outline: Boolean = LocalCommonValue.current,
) {
    val shape = RoundedCornerShape(3.dp)
    Text(
        text,
        style = style.copy(color = if (outline) HudColors.Changed else Color.Black, fontWeight = FontWeight.Bold),
        modifier = (if (outline) modifier.border(1.5.dp, HudColors.Changed, shape) else modifier.background(HudColors.Changed, shape))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 使っていないときの薄さ（押せるまま） */
private const val DIMMED_ALPHA = 0.45f

/**
 * 左に色の線のある囲み（GPS の向き・位置から求める向き・予測の距離環・予測の線・高度の表示）: 題名と中の項目。
 * tag があれば題名の前に色の枠の札。used が false なら全体を薄くして「使わない」と出す（変えることはできる）
 */
@Composable
internal fun LineBox(title: String, color: Color, tag: String? = null, used: Boolean = true, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (used) 1f else DIMMED_ALPHA)
            .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tag?.let {
                Text(
                    it,
                    style = HudText.mono14.copy(fontSize = 11.sp, color = color, fontWeight = FontWeight.Bold),
                    modifier = Modifier.border(1.dp, color, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
                )
            }
            Text(title, style = HudText.label.copy(fontWeight = FontWeight.Bold))
            if (!used) Text(stringResource(R.string.box_not_used), style = HudText.noteSmall.copy(fontSize = 12.sp))
        }
        content()
    }
}

/** 囲みの中の項目: dimmed なら薄くする（押せる） */
@Composable
internal fun Dimmable(dimmed: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().alpha(if (dimmed) DIMMED_ALPHA else 1f)) { content() }
}

/** セクションの中の小見出し（「細かい調整」・権限・情報・データの出典）。右に細い線。たたまない */
@Composable
internal fun SubHeading(text: String, first: Boolean = false, color: Color = HudColors.ScaleDim) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, style = HudText.mono15.copy(fontSize = 13.sp, color = color))
        Box(Modifier.weight(1f).height(1.dp).background(HudColors.WpReached))
    }
}

/** 「細かい調整」の小さな見出し（プリセットの値・共通の値の中） */
@Composable
internal fun MiniHeading(text: String) {
    Text(text, style = HudText.noteSmall.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
}

/**
 * 項目の名前の行: 名前と「（初期値：…）」を 1 行に並べる（幅が足りないときだけ、初期値を次の行に送る）。
 * defaultText は初期値の値の文字（null なら初期値を書かない）。
 */
@Composable
internal fun NameLine(text: String, defaultText: String?, enabled: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = if (enabled) HudText.label else HudText.label.copy(color = HudColors.WpReached), modifier = Modifier.align(Alignment.CenterVertically))
        // 設定を変えた回数（開発者モードのとき。「×3」）
        LocalCountLabel.current?.let { Text(it, style = HudText.count, modifier = Modifier.align(Alignment.CenterVertically)) }
        // 新しい項目
        if (LocalNewMark.current) NewMark(Modifier.align(Alignment.CenterVertically))
        defaultText?.let { Text(stringResource(R.string.default_value, it), style = HudText.noteSmall, modifier = Modifier.align(Alignment.CenterVertically)) }
    }
}

/** 項目の名前の行（名前と初期値）と、その下の補足文 */
@Composable
internal fun Label(text: String, note: String? = null, enabled: Boolean = true, defaultText: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        NameLine(text, defaultText, enabled)
        note?.let { Text(it, style = HudText.noteSmall) }
    }
}

/** 小さな「NEW」 */
@Composable
internal fun NewMark(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.new_mark), style = HudText.newMark, modifier = modifier)
}

@Composable
internal fun <T> Choice(
    label: String,
    options: List<Pair<String, T>>,
    selected: T?,
    note: String? = null,
    enabled: Boolean = true,
    /** 初期値（選ぶ項目）。そのボタンを塗り、名前の行に「（初期値：…）」と書く。null なら塗らない */
    default: T? = null,
    /** 名前の行の初期値の文字（null なら default のボタンの文字） */
    defaultText: String? = null,
    /** 初期値から変えた値（選んでいるボタンを黄色の反転） */
    changed: Boolean = false,
    onSelect: (T) -> Unit,
) {
    val mixed = mixedScripts(options.map { it.first })
    val defText = defaultText ?: options.firstOrNull { it.second == default }?.first
    val buttons: @Composable () -> Unit = {
        // ボタンが 2 行以上になるときも、各行を右端にそろえる
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((text, value) in options) {
                Chip(text, value == selected, enabled, isDefault = default != null && value == default, cjkHeight = mixed, changed = changed) { onSelect(value) }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // 名前は左、ボタンの列は右端。収まらないときは名前を上の行（左）に、ボタンの列をその下の行（右端）に置く
        NameAndButtons(name = { NameLine(label, defText, enabled) }, buttons = buttons)
        note?.let { Text(it, style = HudText.noteSmall) }
    }
}

/**
 * 名前とボタンの列: 1 行に収まれば同じ行に置き、ボタンの列を右端に揃える。
 * 収まらなければ、ボタンの列を名前の下の行の右端に置く。
 */
@Composable
internal fun NameAndButtons(name: @Composable () -> Unit, buttons: @Composable () -> Unit) {
    Layout(content = { Box { name() }; Box { buttons() } }) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val rowGap = 4.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val n = measurables[0].measure(loose)
        val b = measurables[1].measure(loose)
        val width = constraints.maxWidth
        if (n.width + gap + b.width <= width) {
            val h = maxOf(n.height, b.height)
            layout(width, h) {
                n.placeRelative(0, (h - n.height) / 2)
                b.placeRelative(width - b.width, (h - b.height) / 2)
            }
        } else {
            layout(width, n.height + rowGap + b.height) {
                n.placeRelative(0, 0)
                b.placeRelative(width - b.width, n.height + rowGap)
            }
        }
    }
}

/**
 * 選ぶボタン。
 * - isDefault（初期値）: テーマの色で塗る（反転表示）
 * - on（今選んでいる）: 水色の太い枠と、右上の水色の点
 * - 初期値を選んでいるとき: 塗り＋水色の太い枠＋点
 * 押せないとき（自動車の固定値・背景地図が OFF）は、塗りと文字をグレー、水色を暗い水色にする
 */
@Composable
internal fun Chip(
    text: String, on: Boolean, enabled: Boolean = true, compact: Boolean = false, isDefault: Boolean = false,
    /** 日本語の字体の文字のボタンと同じ並びにあるとき true: 英字だけのボタンも、日本語の字体の文字と同じ高さにする */
    cjkHeight: Boolean = false,
    /** 親の幅いっぱいにする（縮尺の段のマス。文字は真ん中） */
    fillWidth: Boolean = false,
    /** 初期値から変えた値の項目（選んでいるボタンを黄色の地に黒の太字） */
    changed: Boolean = false,
    /** 文字のあとに小さな「NEW」（目次の欄のボタン） */
    badge: Boolean = false,
    onClick: () -> Unit,
) {
    val hi = changed && on
    // 共通の値: 黄色の枠と黄色の文字（地は塗らない）。プリセットの値: 黄色の地に黒の太字
    val outline = hi && LocalCommonValue.current
    val shape = RoundedCornerShape(4.dp)
    val c = if (enabled) HudColors.Scale else HudColors.WpReached
    val mark = if (enabled) HudColors.SettingsSelected else HudColors.SettingsSelectedDim
    val frame = when {
        on -> mark
        isDefault -> c
        else -> HudColors.WpDisabled
    }
    Box(if (fillWidth) Modifier.fillMaxWidth() else Modifier) {
        Box(
            (if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .border(if (on) SelectedFrame else 1.dp, if (outline) HudColors.Changed else frame, shape)
                .background(if (hi && !outline) HudColors.Changed else if (isDefault) defaultFill(c) else HudColors.Background, shape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            val style = HudText.mono14.copy(
                color = if (outline) HudColors.Changed else if (hi) Color.Black else if (isDefault) HudColors.Background else c,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = if (hi) FontWeight.Bold else FontWeight.Normal,
            )
            // 日本語の画面では、英字だけのボタン（OFF・WP など）が、「〜5k」「小」など日本語の字体の文字を含むボタンより低く、上に寄っていた
            // （日本語の字体のほうが行が高い）。日本語の字体の行と同じ高さ・同じベースラインに置いて揃える（英語の並びは英字だけなので変わらない）
            if (badge) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(text, style = style)
                    NewMark()
                }
            } else if (cjkHeight && !hasCjk(text)) CjkLineText(text, style) else Text(text, style = style)
        }
        if (on) SelectedDot(mark, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp))
    }
}

/**
 * 英字だけの文字を、日本語の字体の文字を含む行と同じ高さ・同じベースラインで描く。
 * 見えない「〜」（日本語の字体で描かれる）を測って、その行の高さとベースラインに合わせる（「〜」は描かない。幅は文字の幅のまま）
 */
@Composable
internal fun CjkLineText(text: String, style: TextStyle) {
    Layout(content = { Text("〜", style = style); Text(text, style = style) }) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val ref = measurables[0].measure(loose)
        val t = measurables[1].measure(loose)
        val top = (ref[FirstBaseline] - t[FirstBaseline]).coerceAtLeast(0)
        layout(t.width, maxOf(ref.height, top + t.height)) { t.placeRelative(0, top) }
    }
}

/** 日本語の字体で描く文字（かな・漢字・全角の記号など。U+3000 から）を含むか */
internal fun hasCjk(s: String): Boolean = s.any { it >= '　' }

/** 選択肢の並びに、日本語の字体の文字を含むものと含まないものが混ざっているか */
internal fun mixedScripts(texts: List<String>): Boolean = texts.any(::hasCjk) && !texts.all(::hasCjk)

/** 選んでいる値の印の点（水色。塗ったボタンの上でも見えるよう、背景の色のふちを付ける） */
@Composable
internal fun SelectedDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .background(HudColors.Background, CircleShape)
            .padding(1.5.dp)
            .background(color, CircleShape),
    )
}

/** 選んでいるボタンの水色の枠の太さ（仮） */
internal val SelectedFrame = 2.5.dp

/**
 * 初期値のボタンの塗り: テーマの色の明るさに Tuning.SETTINGS_DEFAULT_FILL_FACTOR を掛けた色（少し暗くして、
 * 選んでいる値の水色の枠と見分けやすく、文字（黒）も読めるように）
 */
internal fun defaultFill(c: Color): Color {
    val k = Tuning.SETTINGS_DEFAULT_FILL_FACTOR
    return Color(red = c.red * k, green = c.green * k, blue = c.blue * k, alpha = c.alpha)
}

/** − 値 ＋ で変える項目 */
@Composable
internal fun Stepper(
    label: String, value: String, note: String? = null, defaultText: String? = null, enabled: Boolean = true,
    /** 初期値から変えた値か */
    changed: Boolean = false,
    onStep: (Int) -> Unit,
) {
    SettingRow(label, note, enabled, defaultText, gap = 6.dp) { StepButtons(value, 64.dp, enabled, changed, onStep) }
}

/** 項目の行: 左に名前と補足文、右に変えるための部品 */
@Composable
private fun SettingRow(label: String, note: String?, enabled: Boolean, defaultText: String?, gap: Dp = 0.dp, control: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        Box(Modifier.weight(1f)) { Label(label, note, enabled, defaultText) }
        control()
    }
}

/** − 値 ＋（値の幅は minWidth から。初期値から変えた値は強調する） */
@Composable
private fun StepButtons(value: String, minWidth: Dp, enabled: Boolean, changed: Boolean, onStep: (Int) -> Unit) {
    HudButton("−", { onStep(-1) }, enabled = enabled, small = true)
    Box(Modifier.widthIn(min = minWidth), contentAlignment = Alignment.Center) {
        if (changed) {
            ChangedText(value, style = HudText.mono14)
        } else {
            Text(value, style = if (enabled) HudText.mono14 else HudText.mono14.copy(color = HudColors.WpReached), textAlign = TextAlign.Center)
        }
    }
    HudButton("＋", { onStep(1) }, enabled = enabled, small = true)
}

/** ON / OFF の項目 */
@Composable
internal fun Toggle(
    label: String,
    on: Boolean,
    note: String? = null,
    enabled: Boolean = true,
    /** 初期値。名前の行に「（初期値：ON）」と書く。null なら書かない */
    default: Boolean? = null,
    /** 初期値から変えた値か */
    changed: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    SettingRow(label, note, enabled, default?.let { if (it) "ON" else "OFF" }) { SettingsSwitch(on, enabled, changed, onChange) }
}

@Composable
internal fun SettingsSwitch(on: Boolean, enabled: Boolean, changed: Boolean = false, onChange: (Boolean) -> Unit) {
    Switch(checked = on, onCheckedChange = onChange, enabled = enabled, colors = hudSwitchColors(changed, outline = LocalCommonValue.current))
}

/** 予測の距離環の 1 本の枠: 名前と初期値（「（初期値：ON・30 分）」）、右に ON / OFF のスイッチと、何分後かの − / ＋ */
@Composable
internal fun RingSlotRow(
    label: String, now: PredictRing, default: PredictRing, minutesText: @Composable (Int) -> String,
    onToggle: (Boolean) -> Unit, onStep: (Int) -> Unit,
) {
    val defaultText = stringResource(R.string.predict_ring_default, if (default.on) "ON" else "OFF", minutesText(default.min))
    SettingRow(label, null, true, defaultText, gap = 6.dp) {
        SettingsSwitch(now.on, true, now.on != default.on, onToggle)
        StepButtons(minutesText(now.min), 60.dp, enabled = true, changed = now.min != default.min, onStep = onStep)
    }
}

/** 縮尺の段のマスの幅（6 列。「2.5k」「100k」が入る幅） */
internal val RangeCellWidth = 46.dp

/**
 * 縮尺の段を選ぶ 6 列のマス: 名前は上の行の左、マスはその下の行に右寄せ。
 * 上の行が R1 25 / 50 / 100 / 250 / 500 / 1k、下の行が 2.5k / 5k / 10k / 25k / 50k / 100k。choicesKm にない段のマスは空ける（列を揃える）。
 * ボタンの見た目は選ぶボタンと同じ（初期値は塗り、選んでいる段は水色の枠と点）
 */
@Composable
internal fun RangeGrid(
    label: String, note: String?, choicesKm: List<Double>,
    isOn: (Double) -> Boolean, isDefault: (Double) -> Boolean,
    /** 名前の行の初期値の文字 */
    defaultText: String? = null,
    /** 初期値から変えた値（選んでいるマスを黄色の反転） */
    changed: Boolean = false,
    onTap: (Double) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(label, note, defaultText = defaultText)
        Column(Modifier.align(Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in SettingsOutline.rangeGridSlots(choicesKm).chunked(SettingsOutline.RANGE_GRID_COLUMNS)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (km in row) {
                        Box(Modifier.width(RangeCellWidth)) {
                            if (km != null) Chip(r1Label(km * 1000), isOn(km), compact = true, isDefault = isDefault(km), fillWidth = true, changed = changed) { onTap(km) }
                        }
                    }
                }
            }
        }
    }
}

/** 表のマスの幅と高さ（押しやすさのため高さは 36dp 以上） */
internal val TableCellWidth = 34.dp

internal val TableCellHeight = 36.dp

/**
 * 地図・ランドマークの「どの縮尺まで描くか」の表。行が項目、列が OFF / 〜5k / 〜10k / 〜25k / 〜50k / 〜100k
 * （列の見出しは表の上に 1 回だけ）。マスは丸のボタン: 今の値は水色の丸（中を塗る）、初期値のマスは灰色の塗り。
 * 項目の名前は左の残りの幅で折り返す。enabled が false（背景地図が OFF）のときは暗くして押せない（値は残る）
 */
@Composable
internal fun RangeTable(
    labels: List<String>,
    current: List<MapRange>,
    defaults: List<MapRange>,
    enabled: Boolean,
    /** 行ごとの設定を変えた回数の文字（開発者モードのとき「×3」。null は出さない） */
    counts: List<String?> = emptyList(),
    onSelect: (Int, MapRange) -> Unit,
) {
    val head = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = if (enabled) HudColors.ScaleDim else HudColors.WpReached)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f))
            for (c in SettingsOutline.TABLE_COLUMNS) {
                Box(Modifier.width(TableCellWidth), contentAlignment = Alignment.Center) {
                    Text(mapRangeLabel(c), style = head, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                }
            }
        }
        for (i in labels.indices) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Frame))
            Row(Modifier.fillMaxWidth().heightIn(min = TableCellHeight), verticalAlignment = Alignment.CenterVertically) {
                // 項目の名前と、その下に「（初期値：〜100k）」
                Column(Modifier.weight(1f).padding(end = 4.dp, top = 2.dp, bottom = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            labels[i],
                            style = HudText.label.copy(fontSize = 13.sp, lineHeight = 16.sp, color = if (enabled) HudColors.Scale else HudColors.WpReached),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        counts.getOrNull(i)?.let { Text(it, style = HudText.count) }
                    }
                    Text(stringResource(R.string.default_value, mapRangeLabel(defaults[i])), style = HudText.noteSmall.copy(fontSize = 10.sp, lineHeight = 12.sp))
                }
                val changed = current[i] != defaults[i]
                for (cell in SettingsOutline.tableRow(current[i], defaults[i])) {
                    RadioCell(cell.selected, cell.isDefault, enabled, changed = changed && cell.selected) { onSelect(i, cell.column) }
                }
            }
        }
    }
}

/** 表の 1 マス: 丸（今の値は水色の太い輪と中の点）。初期値のマスは灰色で塗る */
@Composable
internal fun RadioCell(selected: Boolean, isDefault: Boolean, enabled: Boolean, changed: Boolean = false, onClick: () -> Unit) {
    val mark = if (enabled) HudColors.SettingsSelected else HudColors.SettingsSelectedDim
    val ring = if (enabled) HudColors.WpDisabled else HudColors.WpReached
    Box(
        Modifier.size(TableCellWidth, TableCellHeight).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isDefault) {
            Box(
                Modifier
                    .size(TableCellWidth - 4.dp, TableCellHeight - 6.dp)
                    .background(if (enabled) HudColors.SettingsDefaultCell else HudColors.SettingsDefaultCellDim, RoundedCornerShape(4.dp)),
            )
        }
        // 初期値から変えた行の選んでいるマス: 黄色の地に黒の点（ほかの強調と同じ形）。
        // 共通の値なら黄色の枠に黄色の点（今は表は全部プリセットの値）
        if (changed && LocalCommonValue.current) {
            Box(Modifier.size(22.dp).border(2.dp, HudColors.Changed, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(9.dp).background(HudColors.Changed, CircleShape))
            }
        } else if (changed) {
            Box(Modifier.size(22.dp).background(HudColors.Changed, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(9.dp).background(Color.Black, CircleShape))
            }
        } else {
            Box(
                Modifier.size(18.dp).border(if (selected) 2.dp else 1.dp, if (selected) mark else ring, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Box(Modifier.size(8.dp).background(mark, CircleShape))
            }
        }
    }
}
