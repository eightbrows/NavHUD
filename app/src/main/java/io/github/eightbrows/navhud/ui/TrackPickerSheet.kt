package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.TrackWpPairs
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.view.LoadSummary
import java.time.ZoneId

private val Title get() = TextStyle(fontSize = 18.sp, color = HudColors.Scale)
private val Heading get() = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = HudColors.ScaleDim)
private val Name get() = TextStyle(fontSize = 15.sp, color = HudColors.Scale)
private val Small get() = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, color = HudColors.ScaleDim)

/**
 * 軌跡と WP を選ぶ画面（20261209-D06。FILE で開く。前のファイルの画面（軌跡）を置き換えた）: 下からせり上がる面に、
 * 上の一覧（軌跡ファイル: 履歴と「ファイルを選んで追加…」）、下の一覧（WP ファイル: 「WPを変えない」「WPなし」・履歴・「ファイルを選んで追加…」）、
 * いちばん下に「読み込む」。軌跡の行は 1 行目にファイル名と日時（軌跡の最初の点の時刻。分からない前の版の行は最後に開いた日時）、
 * 2 行目にセッションのコメント（長い分は「…」。なければ出さない）。WP の行は 1 行目にファイル名、2 行目に WP の数。
 * 開けない行はグレーで「開けません」（選べない。✕ では消せる）。見出しの下に、読み込み中の軌跡とクリア（今までのファイルの画面と同じ）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackPickerSheet(
    picker: TrackPickerUi,
    dot: Color,
    current: SheetCurrentFile?,
    currentWpName: String?,
    zone: ZoneId,
    onSelectTrack: (TrackKey) -> Unit,
    onRemoveTrack: (TrackKey) -> Unit,
    onAddTrack: () -> Unit,
    onSelectWp: (WpChoice) -> Unit,
    onRemoveWp: (String) -> Unit,
    onAddWp: () -> Unit,
    onLoad: () -> Unit,
    onClearTrack: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = HudColors.Background,
        contentColor = HudColors.Scale,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(36.dp, 4.dp).background(HudColors.WpDisabled, RoundedCornerShape(2.dp))) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).navigationBarsPadding()) {
            // 見出し
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(14.dp).background(dot, CircleShape))
                Text(stringResource(R.string.picker_title), style = Title, modifier = Modifier.weight(1f))
                HudButton(stringResource(R.string.close), onDismiss, small = true)
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 読み込み中の軌跡（クリアはここ）
                if (current != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.picker_loaded, current.name), style = Small,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        HudButton(stringResource(R.string.sheet_clear), onClearTrack, small = true)
                    }
                }
                // 上の一覧: 軌跡ファイル
                Text(stringResource(R.string.picker_tracks), style = Heading, modifier = Modifier.padding(top = 4.dp))
                for (r in picker.tracks) {
                    val ok = r.openable != false
                    PickRow(
                        selected = picker.track == r.key,
                        enabled = ok,
                        line1 = r.name,
                        line1Right = LoadSummary.openedAt(r.startMs ?: r.openedAtMs, zone),
                        line2 = if (ok) TrackWpPairs.commentPreview(r.comment) else stringResource(R.string.sheet_cannot_open),
                        onClick = { onSelectTrack(r.key) },
                        onRemove = { onRemoveTrack(r.key) },
                    )
                }
                AddRow(onAddTrack)

                // 下の一覧: WP ファイル
                Text(stringResource(R.string.picker_wps), style = Heading, modifier = Modifier.padding(top = 8.dp))
                PickRow(
                    selected = picker.wp == WpChoice.Keep,
                    enabled = true,
                    line1 = stringResource(R.string.picker_keep),
                    line1Right = stringResource(R.string.picker_keep_now, currentWpName ?: stringResource(R.string.sheet_none)),
                    line2 = if (picker.wpMissing) stringResource(R.string.picker_wp_missing) else null,
                    line2Color = HudColors.Caution,
                    onClick = { onSelectWp(WpChoice.Keep) },
                )
                PickRow(
                    selected = picker.wp == WpChoice.None,
                    enabled = true,
                    line1 = stringResource(R.string.picker_none),
                    onClick = { onSelectWp(WpChoice.None) },
                )
                for (r in picker.wps) {
                    val ok = r.openable != false
                    PickRow(
                        selected = picker.wp == WpChoice.File(r.uri),
                        enabled = ok,
                        line1 = r.name,
                        line2 = when {
                            !ok -> stringResource(R.string.sheet_cannot_open)
                            r.count != null -> stringResource(R.string.sheet_wp_summary, r.count.toString())
                            else -> null
                        },
                        onClick = { onSelectWp(WpChoice.File(r.uri)) },
                        onRemove = { onRemoveWp(r.uri) },
                    )
                }
                AddRow(onAddWp)
            }
            // 読み込む（軌跡を選んでいるときだけ押せる）
            HudButton(stringResource(R.string.picker_load), onLoad, enabled = picker.track != null, fill = true)
        }
    }
}

/**
 * 選べる 1 行: 左に選んでいる印（● / ○）、1 行目（右に小さく line1Right）、2 行目（なければ出さない）。
 * 選んでいる行は太い枠。onRemove があれば右に ✕（履歴から消す）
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
                    Text(it, style = Small.copy(color = if (enabled) line2Color else HudColors.WpDisabled), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (onRemove != null) {
            val desc = stringResource(R.string.sheet_remove)
            Box(
                Modifier
                    .size(44.dp)
                    .clickable(onClick = onRemove)
                    .semantics { contentDescription = desc },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", style = Name.copy(color = HudColors.ScaleDim))
            }
        }
    }
}

/** 「ファイルを選んで追加…」の行 */
@Composable
private fun AddRow(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.WpDisabled, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(stringResource(R.string.picker_add), style = Name)
    }
}
