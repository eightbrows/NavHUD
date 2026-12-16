package io.github.eightbrows.navhud.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.record.RecMenu
import io.github.eightbrows.navhud.core.record.RecState
import io.github.eightbrows.navhud.core.record.TrackRecording
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.view.MainLayout
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.TopBarFit
import io.github.eightbrows.navhud.core.view.TopBarValues
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 上部バー: 「プリセット ｜ 識別名 ｜ 記録 ｜（まん中）｜ ARC ｜ ⚙」（記録のボタンは 20261216-D04。20261216-D05 から 3 番目。
 * 時間は、並べて入るときだけ出す）。
 * まん中には位置の状態（いつも。緑の FIX・黄の WEAK・赤の NO FIX。枠の幅は 3 つとも NO FIX の幅）。
 * ボタンは全部同じ見た目（高さ Tuning.TOP_BAR_BUTTON_HEIGHT_DP・角・枠・文字の大きさ）。状態の枠も同じ高さ。
 * 状態の枠は左（プリセット・識別名）と右（ARC・⚙）の間で右に寄せる（core の MainLayout.statusStart）。
 * ⚙ の幅はほかのボタンと同じ決まりで出した幅の 1.5 倍（高さはそのまま）。
 * 入りきらないときに縮めるのはプリセット・状態・表示モードの文字だけ（識別名と ⚙ は縮めない。core の MainLayout.topBarWidths）。
 * プリセットを押すと移動のプリセットの一覧、その右の設定ファイルのボタン（識別名）を押すと設定ファイルの一覧を出す。
 * どちらも選ぶとすぐ切り替わる（REPLAY・PAN・NO FIX でも押せる）。
 * NavState は丸ごと受け取らず、使う値（core の TopBarValues: 位置の状態と設定）だけを受け取る（20261216-D06。時刻だけが進む tick では組み直さない）
 */
@Composable
internal fun TopBar(
    values: TopBarValues,
    fixBlink: FixBlink,
    onToggleDisplay: () -> Unit,
    onOpenSettings: () -> Unit,
    /** ⚙ の長押し（開発者モードのときだけ。null なら長押しでは何も起きない） */
    onOpenDebug: (() -> Unit)?,
    onSelectTravelMode: (TravelMode) -> Unit,
    files: SettingsFilesUi,
    onSwitchFile: (String) -> Unit,
    rec: RecButtonUi,
) {
    // 組み直しの回数（開発者モードのログ。20261216-D06）
    SideEffect { RebuildCounts.topBar.incrementAndGet() }
    val mode = MainLayout.displayLabel(values.settings.displayMode)
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    // 今の移動のプリセット。倍率の見積もりは、いちばん幅の大きい名前で（切り替えても大きさを変えない）
    val travel = values.settings.travelMode
    val presetNames = TravelMode.entries.map { presetName(it) }
    val preset = presetNames[travel.ordinal]
    // 今の設定ファイルの識別名（自端末の設定で覚えていなければ「自端末」）
    val mineActive = files.activeId == null
    val shortName = if (mineActive) mineShortOr(files.activeShortName) else files.activeShortName
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 入りきらないときだけ、文字を全部同じ倍率で小さくする（余白・枠・すき間は縮めない）。
        // NO FIX があるものとし、表示モードとプリセットはいちばん長い文字で見積もる（NO FIX・表示モード・プリセットが変わっても大きさを変えない）。
        // 識別名は全角 4 文字と今の識別名の幅の大きい方で見積もる
        // ボタン 1 つの文字のほかの幅 [dp]: 内側の左右の余白と枠（左右 1dp）、丸めの分 1dp
        val buttonPadDp = hudButtonPadH(false).value * Tuning.TOP_BAR_BUTTON_PAD_SCALE * 2 + 3f
        // 文字を測るのは、名前・画面の幅・文字の大きさが変わったときだけ（0.2 秒ごとの位置の更新では測り直さない）
        val maxWidthPx = constraints.maxWidth
        val (gearW, scale) = remember(presetNames, shortName, density, maxWidthPx) {
            fun textDp(t: String) = with(density) { tm.measure(t, hudButtonStyle(false)).size.width.toDp().value }
            val gearDp = textDp(MainLayout.SETTINGS_LABEL)
            val widest = MainLayout.longestBy(presetNames) { textDp(it) }
            val widestShort = MainLayout.longestBy(listOf(MainLayout.SHORT_NAME_REFERENCE, shortName)) { textDp(it) }
            val widths = MainLayout.topBarWidths(
                presetDp = textDp(widest), shortDp = textDp(widestShort), statusDp = textDp(MainLayout.NO_FIX_LABEL),
                displayDp = textDp(MainLayout.LONGEST_DISPLAY), gearDp = gearDp, buttonPadDp = buttonPadDp,
                recDp = textDp(REC_ICON_REFERENCE),
            )
            MainLayout.gearWidthDp(gearDp, buttonPadDp).dp to
                TopBarFit.textScale(with(density) { maxWidthPx.toDp().value }, widths.scaledTextDp, widths.fixedDp)
        }
        val pad = Tuning.TOP_BAR_BUTTON_PAD_SCALE
        val h = Tuning.TOP_BAR_BUTTON_HEIGHT_DP.dp
        val gap = Tuning.TOP_BAR_GAP_DP.dp
        // ボタンの不透明度（設定）
        val a = values.settings.buttonOpacityPct / 100f
        // 記録の時間は 1 秒ごとに直す（記録中だけ）
        var recNow by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
        LaunchedEffect(rec.state) {
            while (true) {
                val n = SystemClock.elapsedRealtime()
                recNow = n
                delay(rec.recording.nextChangeInMs(n) ?: break)
            }
        }
        var recMenu by remember { mutableStateOf(false) }
        val recElapsed = rec.recording.elapsedMs(recNow)
        // 空いている所は地図に渡さない（上部バーの下で地図の操作を受け付ける）
        Layout(
            content = {
                // 左: 今の移動のプリセット（押すと一覧）と設定ファイルの識別名
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                    var presetMenu by remember { mutableStateOf(false) }
                    Box {
                        TopBadge(preset, presetColor(travel), scale, h, pad, a) { presetMenu = true }
                        DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                            MenuTitle(stringResource(R.string.topbar_preset_title))
                            for (m in TravelMode.entries) {
                                MenuRow(presetNames[m.ordinal], presetColor(m), current = m == travel) {
                                    presetMenu = false
                                    if (m != travel) onSelectTravelMode(m)
                                }
                            }
                        }
                    }
                    var fileMenu by remember { mutableStateOf(false) }
                    Box {
                        // 自端末の設定は UI の色、ほかの設定ファイルは「使用中」の帯と同じシアン。識別名は縮めない
                        TopBadge(shortName, if (mineActive) HudColors.Scale else HudColors.Predict, 1f, h, pad, a) { fileMenu = true }
                        DropdownMenu(expanded = fileMenu, onDismissRequest = { fileMenu = false }) {
                            MenuTitle(stringResource(R.string.topbar_files_title))
                            for (row in files.rows) {
                                MenuRow(
                                    "${fileShortName(row)}  ${fileName(row)}",
                                    if (row.isMine) HudColors.Scale else HudColors.Predict,
                                    current = row.active,
                                ) {
                                    fileMenu = false
                                    if (!row.active) onSwitchFile(row.id)
                                }
                            }
                        }
                    }
                }
                // まん中: 位置の状態
                Box { FixStatusBadge(values.fixStatus, fixBlink, scale, h, pad) }
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                    HudButton(mode, onToggleDisplay, overlayAlpha = a, padScale = pad, textScale = scale, height = h)
                    // 設定画面。長押しで開発用画面
                    // ⚙ は 1.5 倍の幅。文字は縮めない
                    HudButton(MainLayout.SETTINGS_LABEL, onOpenSettings, onLongClick = onOpenDebug, swallowLongClick = true, overlayAlpha = a, padScale = pad, height = h, width = gearW)
                }
                // 軌跡の記録（20261216-D04。D05 から識別名の右）: 時間つきと記号だけの 2 つを測り、時間つきが入れば時間つきを置く
                // （置かない方は描かない）。押すといつも一覧を出す。一覧は、置いたボタンの下に出す（大きさ 0 の所に付ける）
                val onRec = { recMenu = true }
                RecBadge(rec, recElapsed, withTime = true, scale, h, pad, a, onRec)
                RecBadge(rec, recElapsed, withTime = false, scale, h, pad, a, onRec)
                Box { RecMenuList(rec, recMenu) { recMenu = false } }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Tuning.TOP_BAR_PADDING_H_DP.dp, vertical = 6.dp),
        ) { measurables, constraints ->
            val barW = constraints.maxWidth
            val gapPx = gap.toPx()
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            // 右の表示モードと ⚙・記録のボタンの幅を先に取る（⚙ は押しつぶされない）
            val right = measurables[2].measure(loose)
            val recTime = measurables[3].measure(loose)
            val recMark = measurables[4].measure(loose)
            val menuAnchor = measurables[5].measure(loose)
            val gapI = gapPx.roundToInt()
            val left = measurables[0].measure(loose.copy(maxWidth = (barW - right.width - recMark.width - gapI * 2).coerceAtLeast(0)))
            val center = measurables[1].measure(loose)
            val withTime = MainLayout.recTimeFits(barW.toFloat(), left.width.toFloat(), center.width.toFloat(), recTime.width.toFloat(), right.width.toFloat(), gapPx)
            val rec = if (withTime) recTime else recMark
            val height = maxOf(left.height, right.height, center.height, rec.height)
            layout(barW, height) {
                left.place(0, (height - left.height) / 2)
                right.place(barW - right.width, (height - right.height) / 2)
                // 記録のボタンは識別名の右（3 番目）。位置の状態は、記録のボタンと表示モードの間で右に寄せる
                val recX = left.width + gapI
                rec.place(recX, (height - rec.height) / 2)
                menuAnchor.place(recX, (height + rec.height) / 2)
                val x = MainLayout.statusStart((recX + rec.width).toFloat(), (barW - right.width).toFloat(), center.width.toFloat(), gapPx)
                center.place(x.roundToInt(), (height - center.height) / 2)
            }
        }
    }
}

/**
 * 上部バーの記録のボタンに渡すもの（20261216-D04）。recording は記録の決まり（時間を読む）、state はその状態（変わったときだけ変わる）、
 * live は LIVE か（REPLAY では一覧に「LIVE の時だけ記録できます」を出す）。onMenu は一覧で選んだとき
 */
class RecButtonUi(
    val state: RecState,
    val recording: TrackRecording,
    val live: Boolean,
    val onMenu: (RecMenu) -> Unit,
)

/** 記録のボタンの印の幅の見積もりに使う文字（印は文字の大きさに合わせて描く。幅は全角 1 文字ほど） */
private const val REC_ICON_REFERENCE = "■"

/**
 * 記録のボタン（20261216-D04。D05 から印を描く）: 記録していなければ暗い灰色の四角と「--:--」、記録中は赤の丸と時間、
 * 一時停止中は黄の太い縦線 2 本と時間（記録を始めてからの時間。一時停止の間は数えない。1 時間未満は「12:34」、1 時間からは「1:02:34」）。
 * 印は絵文字ではなく、文字の色で描く。withTime が false なら印だけ（時間が入らない狭い画面）。REPLAY でも同じ所に出す
 */
@Composable
private fun RecBadge(
    rec: RecButtonUi, elapsedMs: Long, withTime: Boolean, textScale: Float, height: Dp, padScale: Float, alpha: Float, onClick: () -> Unit,
) {
    val color = when (rec.state) {
        RecState.IDLE -> HudColors.RecIdle
        RecState.RECORDING -> HudColors.Warning
        RecState.PAUSED -> HudColors.Caution
    }
    val shape = RoundedCornerShape(4.dp)
    val style = hudButtonStyle(false, textScale)
    val iconDp = with(LocalDensity.current) { (style.fontSize * Tuning.REC_ICON_SCALE).toDp() }
    Row(
        Modifier
            .height(height)
            .overlayButton(color, false, alpha, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = hudButtonPadH(false) * padScale),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tuning.REC_ICON_GAP_DP.dp),
    ) {
        RecIcon(rec.state, color.copy(alpha = color.alpha * alpha), Modifier.size(iconDp))
        if (withTime) OverlayButtonText(TrackRecording.timeText(rec.state, elapsedMs), color, false, alpha, style)
    }
}

/**
 * 記録の印（20261216-D05）: 記録していない = 四角、記録中 = 丸、一時停止中 = 太い縦線 2 本（線の太さは印の幅の 0.3、間は 0.4 で、
 * 線の太さ以上空ける）
 */
@Composable
private fun RecIcon(state: RecState, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (state) {
            RecState.IDLE -> drawRect(color, topLeft = Offset(w * 0.1f, h * 0.1f), size = Size(w * 0.8f, h * 0.8f))
            RecState.RECORDING -> drawCircle(color, radius = minOf(w, h) * 0.45f, center = center)
            RecState.PAUSED -> {
                val bar = w * Tuning.REC_PAUSE_BAR
                val gap = w * Tuning.REC_PAUSE_GAP
                val x0 = (w - bar * 2 - gap) / 2
                drawRect(color, topLeft = Offset(x0, h * 0.05f), size = Size(bar, h * 0.9f))
                drawRect(color, topLeft = Offset(x0 + bar + gap, h * 0.05f), size = Size(bar, h * 0.9f))
            }
        }
    }
}

/**
 * 記録のボタンを押したときの一覧: 記録していない = 記録を開始（REPLAY では「LIVE の時だけ記録できます」の知らせだけ）、
 * 記録中 = 一時停止・停止して保存・やめる、一時停止中 = 再開・停止して保存・やめる
 */
@Composable
private fun RecMenuList(rec: RecButtonUi, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuTitle(stringResource(R.string.rec_menu_title))
        for (m in rec.recording.menu(rec.live)) {
            if (m == RecMenu.LIVE_ONLY) {
                // 知らせの行（押せない）
                MenuTitle(stringResource(R.string.rec_live_only))
                continue
            }
            val (label, c) = when (m) {
                RecMenu.START -> stringResource(R.string.rec_start) to HudColors.Warning
                RecMenu.PAUSE -> stringResource(R.string.rec_pause) to HudColors.Caution
                RecMenu.RESUME -> stringResource(R.string.rec_resume) to HudColors.Warning
                RecMenu.STOP_SAVE -> stringResource(R.string.rec_stop_save) to HudColors.Scale
                else -> stringResource(R.string.quit) to HudColors.ScaleDim
            }
            MenuRow(label, c, current = null) {
                onDismiss()
                rec.onMenu(m)
            }
        }
    }
}

/**
 * 上部バーの左の、今の移動のプリセットと設定ファイルの識別名: ARC・⚙ と同じ高さの枠。
 * プリセットは枠と文字をプリセットの色（設定画面の帯と同じ）、識別名は自端末の設定なら UI の色・ほかの設定ファイルならシアン。
 * 押すと一覧を出す。不透明度はボタンと同じ（設定）
 */
@Composable
private fun TopBadge(text: String, color: Color, textScale: Float, height: Dp, padScale: Float, alpha: Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .height(height)
            .overlayButton(color, false, alpha, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = hudButtonPadH(false) * padScale),
        contentAlignment = Alignment.Center,
    ) {
        OverlayButtonText(text, color, false, alpha, hudButtonStyle(false, textScale))
    }
}

/** 上部バーの一覧の見出し（押せない）。設定画面のプリセットの一覧も同じ */
@Composable
internal fun MenuTitle(text: String) {
    Text(text, style = HudText.mono13.copy(fontSize = 12.sp, color = HudColors.ScaleDim), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

/**
 * 上部バーの一覧の 1 行: 今のものに「✓」（current が null の行は印の欄なし）。文字はその色（プリセットの色・設定ファイルの色）。
 * 設定画面のプリセットの一覧も同じ（changed なら名前の右に変えた所がある印「•」。20261214-D02）
 */
@Composable
internal fun MenuRow(text: String, color: Color, current: Boolean?, changed: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current != null) Text(if (current) "✓ " else "   ", style = HudText.mono13.copy(fontSize = 15.sp, color = color, fontWeight = FontWeight.Bold))
                Text(text, style = TextStyle(fontSize = 15.sp, color = color, fontWeight = if (current == true) FontWeight.Bold else FontWeight.Normal))
                if (changed) Text(" •", style = TextStyle(fontSize = 15.sp, color = HudColors.Changed, fontWeight = FontWeight.Bold))
            }
        },
        onClick = onClick,
    )
}

/**
 * 上部バーのまん中の位置の状態: 緑の FIX（HUD のほかの緑より暗い。目を引かない）・
 * 黄の WEAK・赤の NO FIX。枠の幅は 3 つとも NO FIX の幅（文字は枠のまん中）。FIX は細い枠と細い文字、WEAK・NO FIX は太い枠と太字。
 * 不透明度は 100%（NO FIX・WEAK は警告。FIX は色で暗くしてある）。見た目だけで、ほかの計算には使わない。
 * WEAK・NO FIX はその状態になってから 30 秒点滅し、NO FIX は反転（赤の地に黒の文字）
 */
@Composable
private fun FixStatusBadge(status: FixStatus, blink: FixBlink, textScale: Float, height: Dp, padScale: Float) {
    val shape = RoundedCornerShape(4.dp)
    val style = hudButtonStyle(false, textScale)
    val color = when (status) {
        FixStatus.FIX -> HudColors.FixOk
        FixStatus.WEAK -> HudColors.Caution
        FixStatus.NO_FIX -> HudColors.Warning
    }
    val strong = status != FixStatus.FIX
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    // 枠の幅は文字の大きさが変わったときだけ測る
    val w = remember(textScale, density) { with(density) { tm.measure(MainLayout.NO_FIX_LABEL, style.copy(fontWeight = FontWeight.Bold)).size.width.toDp() } }
    // WEAK・NO FIX になってから 30 秒は 0.5 秒ずつ点く・消える（core の FixBlink。時計は端末の経過時間）。
    // 消えている間も文字を出す（core の FixLook）: WEAK は明るい黄色 ⇔ 暗い黄色、NO FIX は反転 ⇔ 通常（暗い地に赤の文字）。
    // 30 秒たったら点いたまま
    // 状態が変わった時刻は NavViewModel が状態を出すときに覚える（ここでは同じ状態なので何もしない。念のため）
    blink.update(status, SystemClock.elapsedRealtime())
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(status) {
        while (true) {
            val n = SystemClock.elapsedRealtime()
            now = n
            delay(blink.nextChangeInMs(n) ?: break)
        }
    }
    val look = blink.look(status, now)
    val inverted = look.inverted
    Box(
        Modifier
            .height(height)
            .background(if (inverted) color else HudColors.Background, shape)
            .border(if (strong) Tuning.TOP_BAR_NO_FIX_BORDER_DP.dp else 1.dp, color, shape)
            .padding(horizontal = hudButtonPadH(false) * padScale)
            .width(w),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            status.label,
            style = style.copy(
                color = if (inverted) HudColors.Background else lerp(HudColors.Background, color, look.textLevel),
                fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

/**
 * HDG の値の横に付ける、実際に使っている方位ソース（GPS、GPS 方位を保持中は HLD、位置から求めた向きは TRK）。
 * 方位がなければ空。
 */
internal fun headingSourceLabel(state: NavState): String = when (state.heading.src) {
    HeadingSrc.GPS -> if (state.heading.held) "HLD" else "GPS"
    HeadingSrc.TRACK -> "TRK"
    HeadingSrc.NONE -> ""
}
