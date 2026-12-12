package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.view.SelectionText
import androidx.compose.foundation.layout.FlowRow
import io.github.eightbrows.navhud.core.view.WpOps
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.PickMode
import io.github.eightbrows.navhud.core.io.PickerSource
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.io.ScanItem
import io.github.eightbrows.navhud.core.io.SessionZip
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.TrackWpPairs
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.view.HudFormat
import io.github.eightbrows.navhud.core.view.LoadSummary
import io.github.eightbrows.navhud.core.view.PreviewShow
import io.github.eightbrows.navhud.core.view.TrackPreview
import java.time.ZoneId

private val Title get() = TextStyle(fontSize = 18.sp, color = HudColors.Scale)
private val Name get() = TextStyle(fontSize = 15.sp, color = HudColors.Scale)
private val Small get() = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, color = HudColors.ScaleDim)
private val Mono get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = HudColors.ScaleDim)

/** 軌跡と WP を選ぶ画面の操作（20261209-D07） */
class PickerActions(
    val onTab: (PickerTab) -> Unit,
    /** プレビューの左のボタン（20261211-D01）: 出すものを 軌跡＋WP → 軌跡のみ → WP のみ に替える */
    val onPreviewShow: () -> Unit = {},
    val onSource: (PickerTab, PickerSource) -> Unit,
    val onSelectTrack: (TrackKey, String) -> Unit,
    val onRemoveTrack: (TrackKey) -> Unit,
    val onOtherTrack: () -> Unit,
    val onSelectWp: (WpChoice, String?) -> Unit,
    val onRemoveWp: (String) -> Unit,
    val onOtherWp: () -> Unit,
    val onChooseFolder: (FolderRole) -> Unit,
    val onScan: (FolderRole) -> Unit,
    val onSelectFavorite: (FavoriteRow) -> Unit,
    val onAskRemoveFavorite: (FavoriteKey) -> Unit,
    val onAskFavoritesFolder: () -> Unit,
    val onStar: () -> Unit,
    /** お気に入りのフォルダを選ぶ画面を出す（appDirReady なら Documents/NavHUD で、そうでなければ Documents で開く。20261210-D01） */
    val onChooseFavoritesFolder: (appDirReady: Boolean) -> Unit,
    val onRemoveFavorite: (FavoriteKey, Boolean) -> Unit,
    val onDialogDismiss: () -> Unit,
    val onLoad: () -> Unit,
    /** 選び方のモード（20261212-D03。履歴優先 / 選択優先） */
    val onMode: (PickMode) -> Unit = {},
    val onClearTrack: () -> Unit,
    val onDismiss: () -> Unit,
    /**
     * WP タブのいちばん上の「WP の操作」（20261211-D02。前は WP ボタン列の左端の「WP」から）: 一覧・編集（WP設定の画面を開く）・貼り付け・
     * 読み込み・書き出し・クリア（確認を出す）。core の WpOps
     */
    val onWpOp: (WpOps.Op) -> Unit = {},
)

/** 「WP の操作」の行に出す今の WP リスト（20261211-D02）: WP の数・リストの名前・書き出していない変更・知らせ */
data class WpOpsUi(val count: Int = 0, val listName: String? = null, val dirty: Boolean = false, val message: UiText? = null)

/**
 * 軌跡と WP を選ぶ画面（20261209-D06。FILE で開く。20261209-D07 に作り直した）: 上から
 * 見出し（読み込み中の軌跡とクリア）、プレビュー（北が上。軌跡・始まり・終わり・WP・縮尺の線）、1 行の情報（距離・時間・WP の数）、
 * 中央のブロック（20261212-D03。上の行に選び方のモードの切り替えと「読み込む」、下の行に今の選択の 2 行と右に ☆ / ★）、
 * タブ（お気に入り・軌跡・WP）、タブの中の一覧（20261212-D03 から、いちばん下の「読み込む」はない）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackPickerSheet(
    picker: TrackPickerUi,
    dot: Color,
    current: SheetCurrentFile?,
    currentWpName: String?,
    zone: ZoneId,
    actions: PickerActions,
    wpOps: WpOpsUi = WpOpsUi(),
) {
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 一覧をなぞっても閉じない（閉じるのは「閉じる」と戻る）
        sheetGesturesEnabled = false,
        containerColor = HudColors.Background,
        contentColor = HudColors.Scale,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(36.dp, 4.dp).background(HudColors.WpDisabled, RoundedCornerShape(2.dp))) },
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.96f).padding(horizontal = 16.dp).padding(bottom = 12.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 見出し
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(14.dp).background(dot, CircleShape))
                Text(stringResource(R.string.picker_title), style = Title, modifier = Modifier.weight(1f))
                HudButton(stringResource(R.string.close), actions.onDismiss, small = true)
            }
            // 読み込み中の軌跡（クリアはここ）
            if (current != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.picker_loaded, current.name), style = Small,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    HudButton(stringResource(R.string.sheet_clear), actions.onClearTrack, small = true)
                }
            }
            // 20261211-D01: プレビューの左に、出すもの（軌跡＋WP・軌跡のみ・WP のみ）を替える縦長のボタン（プレビューと同じ高さ）
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewShowButton(picker.previewShow, actions.onPreviewShow)
                Box(Modifier.weight(1f)) { PreviewCanvas(picker.preview, picker.previewShow) }
            }
            Text(previewInfo(picker), style = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SelectionBox(picker, currentWpName, actions)
            Tabs(picker.tab, actions.onTab)
            when (picker.tab) {
                PickerTab.FAVORITES -> FavoritesList(picker, actions, Modifier.weight(1f))
                PickerTab.TRACKS -> TrackList(picker, zone, actions, Modifier.weight(1f))
                PickerTab.WPS -> WpList(picker, currentWpName, zone, actions, wpOps, Modifier.weight(1f))
            }
            picker.message?.let { Text(it.asString(), style = Small.copy(color = HudColors.Caution)) }
        }
    }
    when (val d = picker.dialog) {
        is PickerDialog.FavoritesFolder -> AlertDialog(
            onDismissRequest = actions.onDialogDismiss,
            title = { Text(stringResource(R.string.fav_folder_title)) },
            text = {
                // 20261210-D01: 保存フォルダを先に作れたら NavHUD で開く手順、作れなければ「新しいフォルダ」で作る手順。Documents から移すときは前に一言
                val steps = stringResource(if (d.appDirReady) R.string.fav_folder_text else R.string.fav_folder_text_make)
                val text = if (d.move) stringResource(R.string.fav_folder_move) + "\n\n" + steps else steps
                Text(text, modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { actions.onChooseFavoritesFolder(d.appDirReady) }) { Text(stringResource(R.string.fav_folder_choose)) } },
            dismissButton = { TextButton(onClick = actions.onDialogDismiss) { Text(stringResource(R.string.fav_remove_cancel)) } },
        )
        is PickerDialog.RemoveFavorite -> AlertDialog(
            onDismissRequest = actions.onDialogDismiss,
            title = { Text(stringResource(R.string.fav_remove_title)) },
            text = { Text(stringResource(R.string.fav_remove_text, favoriteLabel(d.key))) },
            confirmButton = { TextButton(onClick = { actions.onRemoveFavorite(d.key, true) }) { Text(stringResource(R.string.fav_remove_delete)) } },
            dismissButton = {
                Row {
                    TextButton(onClick = actions.onDialogDismiss) { Text(stringResource(R.string.fav_remove_cancel)) }
                    TextButton(onClick = { actions.onRemoveFavorite(d.key, false) }) { Text(stringResource(R.string.fav_remove_keep)) }
                }
            },
        )
        null -> Unit
    }
}

/** 確かめに出す組の名前: 「軌跡 ＋ WP」 */
@Composable
private fun favoriteLabel(k: FavoriteKey): String =
    k.track + "  " + (k.wp?.let { stringResource(R.string.picker_fav_wp, it) } ?: stringResource(R.string.picker_fav_nowp))

/**
 * 1 行の情報: 軌跡の距離・時間（最初と最後の点の差）・WP の数。軌跡がないときは WP の数だけ。
 * 20261211-D01 から出している方だけ（軌跡のみ: 距離・時間、WP のみ: WP の数。core の TrackPreview.line）
 */
@Composable
private fun previewInfo(p: TrackPickerUi): String {
    val pv = p.preview
    if (pv.loading) return stringResource(R.string.picker_info_loading)
    val line = TrackPreview.line(p.previewShow, pv.track, p.track != null, pv.wpCount)
    val parts = mutableListOf<String>()
    line.distanceM?.let { parts += HudFormat.distance(it) }
    line.durationMs?.let { parts += TrackPreview.duration(it) }
    if (line.trackMissing) parts += stringResource(if (pv.sessionUnknown) R.string.picker_info_session else R.string.picker_info_failed)
    line.wpCount?.let { parts += stringResource(R.string.picker_info_wps, it.toString()) }
    return parts.joinToString(" · ").ifEmpty { stringResource(R.string.picker_info_empty) }
}

/** プレビューに出すものを替える縦長のボタン（20261211-D01）: 今出しているもの（「軌跡＋WP」「軌跡」「WP」）を書く */
@Composable
private fun PreviewShowButton(show: PreviewShow, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .width(Tuning.PREVIEW_SHOW_BUTTON_WIDTH_DP.dp)
            .height(Tuning.PREVIEW_HEIGHT_DP.dp)
            .clip(shape)
            .border(1.dp, HudColors.Scale, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val text = stringResource(
            when (show) {
                PreviewShow.BOTH -> R.string.picker_show_both
                PreviewShow.TRACK -> R.string.picker_show_track
                PreviewShow.WP -> R.string.picker_show_wp
            },
        )
        Text(text, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, color = HudColors.Scale, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
    }
}

/**
 * プレビュー（20261209-D07。見た目だけ）: 黒い背景に北が上で、軌跡の線（白。始まりは緑の ●、終わりは赤の ■）、WP の点（マゼンタ・番号つき。
 * 順に点線でつなぐ）、右下に縮尺の線。縦横の比を保って、軌跡と WP の全部が入るようにする
 */
@Composable
private fun PreviewCanvas(pv: PreviewUi, show: PreviewShow) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 9.sp, color = HudColors.PreviewWp, fontWeight = FontWeight.Bold)
    val scaleLabel = TextStyle(fontSize = 9.sp, color = HudColors.PreviewTrack)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(Tuning.PREVIEW_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(HudColors.Background)
            .border(1.dp, HudColors.WpDisabled, RoundedCornerShape(6.dp)),
    ) {
        // 20261211-D01: 出しているものだけを描き、それが全部入るように縮める
        val (track, wps) = TrackPreview.shown(show, pv.track?.points.orEmpty(), pv.wps)
        val pad = 12.dp.toPx()
        val frame = TrackPreview.fit(track + wps, size.width, size.height, pad) ?: return@Canvas
        fun at(lat: Double, lon: Double) = Offset(frame.x(lat, lon), frame.y(lat, lon))
        // WP を順に点線で
        if (wps.size >= 2) {
            val path = Path()
            wps.forEachIndexed { i, w -> at(w.lat, w.lon).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            drawPath(path, HudColors.PreviewWp, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
        }
        // 軌跡
        if (track.size >= 2) {
            val path = Path()
            track.forEachIndexed { i, q -> at(q.lat, q.lon).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            drawPath(path, HudColors.PreviewTrack, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // WP の点と番号
        wps.forEachIndexed { i, w ->
            val c = at(w.lat, w.lon)
            drawCircle(HudColors.PreviewWp, 3.dp.toPx(), c)
            drawText(measurer, (i + 1).toString(), Offset(c.x + 4.dp.toPx(), c.y - 12.dp.toPx()), label)
        }
        // 始まり・終わり
        if (track.isNotEmpty()) {
            val s = at(track.first().lat, track.first().lon)
            val e = at(track.last().lat, track.last().lon)
            val h = 3.5.dp.toPx()
            drawRect(HudColors.PreviewEnd, Offset(e.x - h, e.y - h), Size(2 * h, 2 * h))
            drawCircle(HudColors.PreviewStart, 4.dp.toPx(), s)
        }
        // 縮尺の線（右下）
        TrackPreview.scaleBar(frame.scale, size.width * 0.25f)?.let { bar ->
            val right = size.width - 8.dp.toPx()
            val y = size.height - 6.dp.toPx()
            val tick = 3.dp.toPx()
            val sw = 1.dp.toPx()
            drawLine(HudColors.PreviewTrack, Offset(right - bar.px, y), Offset(right, y), sw)
            drawLine(HudColors.PreviewTrack, Offset(right - bar.px, y), Offset(right - bar.px, y - tick), sw)
            drawLine(HudColors.PreviewTrack, Offset(right, y), Offset(right, y - tick), sw)
            val m = measurer.measure(bar.label, scaleLabel)
            drawText(m, topLeft = Offset(right - m.size.width, y - tick - m.size.height))
        }
    }
}

/**
 * 中央のブロック（20261212-D03）: 上の行に選び方のモード「履歴優先」「選択優先」（枠線のボタン。選んでいる方をシアン。間は狭く）と、
 * 右の端に「読み込む」（20261212-D04。D03 は 12dp 空けてすぐ右）（シアンの地の塗りのボタン。少し広め。押せないのは前と同じく軌跡を選んでいないとき）。
 * 下の行に今の選択の 2 行（軌跡：… ／ WP：…。ファイル名だけを折り返して全部。履歴優先で組から選んだ WP は「（前回の組）」）と、右に ☆ / ★
 */
@Composable
private fun SelectionBox(p: TrackPickerUi, currentWpName: String?, actions: PickerActions) {
    Column(Modifier.fillMaxWidth().border(1.dp, HudColors.WpDisabled, RoundedCornerShape(6.dp))) {
        Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ModeButton(stringResource(R.string.picker_mode_history), p.mode == PickMode.HISTORY) { actions.onMode(PickMode.HISTORY) }
            Box(Modifier.width(Tuning.PICKER_MODE_GAP_DP.dp))
            ModeButton(stringResource(R.string.picker_mode_selection), p.mode == PickMode.SELECTION) { actions.onMode(PickMode.SELECTION) }
            // 20261212-D04: 「読み込む」は右の端（間は少なくとも Tuning.PICKER_LOAD_GAP_DP）
            Box(Modifier.width(Tuning.PICKER_LOAD_GAP_DP.dp))
            Box(Modifier.weight(1f))
            LoadButton(stringResource(R.string.picker_load), enabled = p.track != null, onClick = actions.onLoad)
        }
        SelectionLines(p, currentWpName, actions.onStar)
    }
}

/** 選び方のモードの切り替え（枠線のボタン。選んでいる方は枠と文字をシアン、選んでいない方はグレーの枠） */
@Composable
private fun ModeButton(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    val c = if (selected) HudColors.PickerAccent else HudColors.WpDisabled
    Box(
        Modifier.heightIn(min = 36.dp).border(if (selected) 2.dp else 1.dp, c, shape).clip(shape)
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Name.copy(color = if (selected) HudColors.PickerAccent else HudColors.ScaleDim, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal), maxLines = 1)
    }
}

/** 「読み込む」（シアンの地の塗りのボタン。押せないときはグレーの枠だけ） */
@Composable
private fun LoadButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.heightIn(min = 36.dp)
            .then(if (enabled) Modifier.background(HudColors.PickerAccent, shape) else Modifier.border(1.dp, HudColors.WpReached, shape))
            .clip(shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = Tuning.PICKER_LOAD_PAD_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Name.copy(color = if (enabled) HudColors.Background else HudColors.WpReached, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** 中央のブロックの下の行: 今の選択の 2 行と、右に ☆ / ★ */
@Composable
private fun SelectionLines(p: TrackPickerUi, currentWpName: String?, onStar: () -> Unit) {
    val none = stringResource(R.string.picker_sel_none)
    val wpText = when (val w = p.wp) {
        WpChoice.Keep -> stringResource(R.string.picker_keep) + stringResource(R.string.picker_keep_now, currentWpName ?: stringResource(R.string.sheet_none))
        WpChoice.None -> stringResource(R.string.picker_none)
        is WpChoice.File -> p.wpName ?: w.uri.substringAfterLast("%2F").substringAfterLast('/')
    } + (if (p.wpFromPair && p.mode == PickMode.HISTORY) stringResource(R.string.picker_from_pair) else "")
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // 20261211-D02: ファイル名だけ（日付は出さない）。長い名前は省かずに折り返して全部出す（core の SelectionText）
            Text(SelectionText.track(stringResource(R.string.picker_sel_track, p.trackName ?: none)), style = Name, softWrap = true)
            Text(SelectionText.wp(stringResource(R.string.picker_sel_wp, wpText)), style = Name, softWrap = true)
            if (p.wpMissing) Text(stringResource(R.string.picker_wp_missing), style = Small.copy(color = HudColors.Caution), maxLines = 1)
        }
        val desc = stringResource(if (p.starred) R.string.picker_star_remove else R.string.picker_star_add)
        val enabled = p.track != null && !p.favBusy
        Box(
            Modifier
                .size(52.dp)
                .clickable(enabled = enabled, onClick = onStar)
                .semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (p.starred) "★" else "☆",
                style = TextStyle(fontSize = 26.sp, color = if (!enabled) HudColors.WpReached else if (p.starred) HudColors.Caution else HudColors.Scale),
            )
        }
    }
}

/** タブ「お気に入り」「軌跡」「WP」 */
@Composable
private fun Tabs(tab: PickerTab, onTab: (PickerTab) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((t, label) in listOf(
            PickerTab.FAVORITES to R.string.picker_tab_favorites,
            PickerTab.TRACKS to R.string.picker_tab_tracks,
            PickerTab.WPS to R.string.picker_tab_wps,
        )) {
            val on = t == tab
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) HudColors.Scale else HudColors.Background)
                    .border(1.dp, if (on) HudColors.Scale else HudColors.WpDisabled, RoundedCornerShape(6.dp))
                    .clickable { onTab(t) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    style = Name.copy(color = if (on) HudColors.Background else HudColors.Scale, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                )
            }
        }
    }
}

/** タブの中の「フォルダ」「履歴」の切り替え。フォルダのときは右に「スキャン」（フォルダを選んであるとき） */
@Composable
private fun SourceSwitch(tab: PickerTab, source: PickerSource, folder: FolderUi, role: FolderRole, actions: PickerActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        for ((s, label) in listOf(PickerSource.FOLDER to R.string.picker_src_folder, PickerSource.HISTORY to R.string.picker_src_history)) {
            val on = s == source
            Text(
                (if (on) "● " else "○ ") + stringResource(label),
                style = Name.copy(color = if (on) HudColors.Scale else HudColors.ScaleDim, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                modifier = Modifier.clickable { actions.onSource(tab, s) }.padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
        Box(Modifier.weight(1f))
        if (source == PickerSource.FOLDER && folder.chosen) {
            HudButton(stringResource(R.string.picker_scan), { actions.onScan(role) }, enabled = !folder.scanning, small = true)
        }
    }
}

/**
 * フォルダの見出し: 「フォルダ名 ▸」（押すと選び直す）と「件数・スキャン 日時」（「スキャン」は「フォルダ」「履歴」の切り替えの右）。
 * フォルダを選んでいなければ説明と「フォルダを選ぶ」だけ。読めなければその旨と「フォルダを選ぶ」
 */
private fun LazyListScope.folderHeader(f: FolderUi, role: FolderRole, zone: ZoneId, actions: PickerActions) {
    item(key = "folder-head") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!f.chosen) {
                Text(stringResource(if (role == FolderRole.WP) R.string.picker_folder_none_wp else R.string.picker_folder_none_track), style = Small)
                HudButton(stringResource(R.string.picker_choose_folder), { actions.onChooseFolder(role) }, small = true)
                return@Column
            }
            // 「フォルダ名 ▸」（押すと選び直す）と、右に「件数・スキャン 日時」
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "📁 " + (f.name ?: "…") + " ▸", style = Name.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).clickable { actions.onChooseFolder(role) }.padding(vertical = 4.dp),
                )
                if (!f.scanning && !f.lost && f.scan != null) {
                    Text(
                        stringResource(R.string.picker_scan_info, f.scan.fileCount.toString(), LoadSummary.openedAt(f.scan.scannedAtMs, zone)),
                        style = Small, maxLines = 1,
                    )
                }
            }
            when {
                f.scanning -> Text(stringResource(R.string.picker_scanning), style = Small)
                f.lost -> {
                    Text(stringResource(R.string.picker_folder_lost), style = Small.copy(color = HudColors.Caution))
                    HudButton(stringResource(R.string.picker_choose_folder), { actions.onChooseFolder(role) }, small = true)
                }
                f.scan == null -> Text(stringResource(R.string.picker_not_scanned), style = Small)
                else -> Unit
            }
        }
    }
    if (f.chosen && !f.lost && !f.scanning && f.scan != null && f.scan.items.isEmpty()) {
        item(key = "folder-empty") { Text(stringResource(R.string.picker_folder_empty), style = Small, modifier = Modifier.padding(vertical = 4.dp)) }
    }
}

/** 軌跡の行の 2 行目: 日時とセッションのコメント（長い分は「…」） */
private fun trackLine2(timeMs: Long?, comment: String?, zone: ZoneId): String? =
    listOfNotNull(timeMs?.let { LoadSummary.openedAt(it, zone) }, TrackWpPairs.commentPreview(comment)).joinToString("  ").ifEmpty { null }

@Composable
private fun TrackList(p: TrackPickerUi, zone: ZoneId, actions: PickerActions, modifier: Modifier) {
    val cannot = stringResource(R.string.sheet_cannot_open)
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "switch") { SourceSwitch(PickerTab.TRACKS, p.trackSource, p.trackFolder, FolderRole.TRACK, actions) }
        if (p.trackSource == PickerSource.FOLDER) {
            folderHeader(p.trackFolder, FolderRole.TRACK, zone, actions)
            if (!p.trackFolder.lost) {
                items(p.trackFolder.scan?.items.orEmpty(), key = { "f:" + it.uri + "|" + it.entry }) { r: ScanItem ->
                    val key = TrackKey(r.uri, r.entry)
                    PickRow(
                        selected = p.track == key, enabled = true,
                        line1 = r.name, line2 = trackLine2(r.timeMs ?: r.modifiedMs, r.comment, zone),
                        onClick = { actions.onSelectTrack(key, r.name) },
                    )
                }
            }
        } else {
            items(p.tracks, key = { "h:" + it.uri + "|" + it.entry }) { r ->
                val ok = r.openable != false
                PickRow(
                    selected = p.track == r.key, enabled = ok,
                    line1 = r.name,
                    line2 = if (ok) trackLine2(r.startMs ?: r.openedAtMs, r.comment, zone) else cannot,
                    onClick = { actions.onSelectTrack(r.key, r.name) },
                    onRemove = { actions.onRemoveTrack(r.key) },
                )
            }
        }
        item(key = "other") { OtherRow(actions.onOtherTrack) }
    }
}

/**
 * 「WP の操作」の行（20261211-D02）: 見出しと今のリスト（名前・書き出していない変更）、ボタン（一覧・編集・貼り付け・読み込み・書き出し・クリア）、
 * 知らせ（貼り付けの結果など）。押せるかは WP設定の画面と同じ（core の WpOps.enabled）
 */
@Composable
private fun WpOpsRow(ui: WpOpsUi, onOp: (WpOps.Op) -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, HudColors.WpDisabled, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.wp_ops_title), style = Name)
            Text(
                stringResource(
                    R.string.wp_list_label,
                    ui.listName ?: stringResource(R.string.wp_list_none),
                    if (ui.dirty) stringResource(R.string.wp_list_dirty) else "",
                ),
                style = Small.copy(color = if (ui.dirty) HudColors.Caution else HudColors.ScaleDim),
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (op in WpOps.ROW) {
                val label = when (op) {
                    WpOps.Op.LIST -> R.string.wp_ops_list
                    WpOps.Op.PASTE -> R.string.wp_paste
                    WpOps.Op.IMPORT -> R.string.wp_ops_import
                    WpOps.Op.EXPORT -> R.string.wp_ops_export
                    WpOps.Op.CLEAR -> R.string.wp_clear
                }
                HudButton(stringResource(label), { onOp(op) }, enabled = WpOps.enabled(op, ui.count, ui.listName != null), small = true)
            }
        }
        ui.message?.let { Text(it.asString(), style = Small.copy(color = HudColors.Caution)) }
    }
}

@Composable
private fun WpList(p: TrackPickerUi, currentWpName: String?, zone: ZoneId, actions: PickerActions, wpOps: WpOpsUi, modifier: Modifier) {
    val cannot = stringResource(R.string.sheet_cannot_open)
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 20261211-D02: いちばん上に「WP の操作」（前は WP ボタン列の左端の「WP」から開いた WP設定の画面の操作）
        item(key = "ops") { WpOpsRow(wpOps, actions.onWpOp) }
        item(key = "switch") { SourceSwitch(PickerTab.WPS, p.wpSource, p.wpFolder, FolderRole.WP, actions) }
        // いちばん上はいつも「WPを変えない（今：…）」「WPなし」
        item(key = "keep") {
            PickRow(
                selected = p.wp == WpChoice.Keep, enabled = true,
                line1 = stringResource(R.string.picker_keep),
                line1Right = stringResource(R.string.picker_keep_now, currentWpName ?: stringResource(R.string.sheet_none)),
                line2 = if (p.wpMissing) stringResource(R.string.picker_wp_missing) else null,
                line2Color = HudColors.Caution,
                onClick = { actions.onSelectWp(WpChoice.Keep, null) },
            )
        }
        item(key = "none") {
            PickRow(selected = p.wp == WpChoice.None, enabled = true, line1 = stringResource(R.string.picker_none), onClick = { actions.onSelectWp(WpChoice.None, null) })
        }
        if (p.wpSource == PickerSource.FOLDER) {
            folderHeader(p.wpFolder, FolderRole.WP, zone, actions)
            if (!p.wpFolder.lost) {
                items(p.wpFolder.scan?.items.orEmpty(), key = { "f:" + it.uri }) { r: ScanItem ->
                    PickRow(
                        selected = p.wp == WpChoice.File(r.uri), enabled = true,
                        line1 = r.name, line2 = r.count?.let { stringResource(R.string.sheet_wp_summary, it.toString()) },
                        onClick = { actions.onSelectWp(WpChoice.File(r.uri), r.name) },
                    )
                }
            }
        } else {
            items(p.wps, key = { "h:" + it.uri }) { r ->
                val ok = r.openable != false
                PickRow(
                    selected = p.wp == WpChoice.File(r.uri), enabled = ok,
                    line1 = r.name,
                    line2 = when {
                        !ok -> cannot
                        r.count != null -> stringResource(R.string.sheet_wp_summary, r.count.toString())
                        else -> null
                    },
                    onClick = { actions.onSelectWp(WpChoice.File(r.uri), r.name) },
                    onRemove = { actions.onRemoveWp(r.uri) },
                )
            }
        }
        item(key = "other") { OtherRow(actions.onOtherWp) }
    }
}

@Composable
private fun FavoritesList(p: TrackPickerUi, actions: PickerActions, modifier: Modifier) {
    val f = p.favorites
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            !f.chosen -> item(key = "none") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.picker_fav_no_folder), style = Small)
                    Text(stringResource(R.string.picker_fav_empty), style = Small)
                    HudButton(stringResource(R.string.picker_choose_folder), actions.onAskFavoritesFolder, small = true)
                }
            }
            f.lost -> item(key = "lost") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.picker_fav_lost), style = Small.copy(color = HudColors.Caution))
                    HudButton(stringResource(R.string.picker_choose_folder), actions.onAskFavoritesFolder, small = true)
                }
            }
            f.move -> item(key = "move") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.picker_fav_move), style = Small.copy(color = HudColors.Caution))
                    HudButton(stringResource(R.string.picker_choose_folder), actions.onAskFavoritesFolder, small = true)
                }
            }
            f.bad -> item(key = "bad") { Text(stringResource(R.string.picker_fav_bad), style = Small.copy(color = HudColors.Caution)) }
            f.loading -> item(key = "loading") { Text(stringResource(R.string.picker_info_loading), style = Small) }
            f.rows.isEmpty() -> item(key = "empty") { Text(stringResource(R.string.picker_fav_empty), style = Small, modifier = Modifier.padding(top = 4.dp)) }
        }
        items(f.rows, key = { "v:" + it.fav.key.toString() }) { r ->
            val t = r.trackUri
            val selected = !r.missing && t != null && p.track == TrackKey(t, r.fav.session) &&
                p.wp == (r.wpUri?.let(WpChoice::File) ?: WpChoice.None)
            val wpLine = r.fav.wp?.let { stringResource(R.string.picker_fav_wp, it) } ?: stringResource(R.string.picker_fav_nowp)
            PickRow(
                selected = selected, enabled = !r.missing,
                line1 = r.fav.track,
                line1Right = SessionZip.sessionTimeLabel(r.fav.session),
                line2 = if (r.missing) wpLine + "  " + stringResource(R.string.picker_fav_missing) else wpLine,
                onClick = { actions.onSelectFavorite(r) },
                menu = if (f.lost || f.move) null else ({ actions.onAskRemoveFavorite(r.fav.key) }),
            )
        }
    }
}

/**
 * 選べる 1 行: 左に選んでいる印（● / ○）、1 行目（右に小さく line1Right）、2 行目（なければ出さない）。
 * 選んでいる行は太い枠。onRemove があれば右に ✕（履歴から消す）、menu があれば右に ⋮（「削除」だけのメニュー）
 */
@Composable
private fun PickRow(
    selected: Boolean,
    enabled: Boolean,
    line1: String,
    line1Right: String? = null,
    line2: String? = null,
    line2Color: Color = HudColors.ScaleDim,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    menu: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(6.dp)
    val c = if (enabled) HudColors.Scale else HudColors.WpReached
    Row(
        Modifier
            .fillMaxWidth()
            .border(if (selected) 2.dp else 1.dp, if (selected) HudColors.Scale else HudColors.WpDisabled, shape)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(if (selected) "●" else "○", style = Name.copy(color = c, fontWeight = FontWeight.Bold))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(line1, style = Name.copy(color = c), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    line1Right?.let { Text(it, style = Small.copy(color = if (enabled) HudColors.ScaleDim else HudColors.WpReached), maxLines = 1) }
                }
                line2?.let {
                    Text(it, style = Small.copy(color = if (enabled) line2Color else HudColors.WpReached), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (onRemove != null) {
            val desc = stringResource(R.string.sheet_remove)
            Box(
                Modifier.size(44.dp).clickable(onClick = onRemove).semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", style = Name.copy(color = HudColors.ScaleDim))
            }
        }
        if (menu != null) {
            var open by remember { mutableStateOf(false) }
            val desc = stringResource(R.string.picker_fav_menu)
            Box(
                Modifier.size(44.dp).clickable { open = true }.semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                Text("⋮", style = Name.copy(color = HudColors.ScaleDim, fontWeight = FontWeight.Bold))
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.picker_fav_delete)) }, onClick = { open = false; menu() })
                }
            }
        }
    }
}

/**
 * 一覧の最後の「ほかの場所から選ぶ…」（今までのファイルの選び方）。20261212-D03 から一覧の行と見分けがつくように、最後の行との間に区切りの線を入れ、
 * シアンの枠線・フォルダのアイコン・中央寄せの文字のボタンにした（軌跡・WP のタブのフォルダ・履歴とも同じ）
 */
@Composable
private fun OtherRow(onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.WpDisabled))
        val shape = RoundedCornerShape(6.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .border(1.5.dp, HudColors.PickerAccent, shape)
                .clip(shape)
                .clickable(onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("📁", style = Name, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.picker_other), style = Name.copy(color = HudColors.PickerAccent))
        }
    }
}
