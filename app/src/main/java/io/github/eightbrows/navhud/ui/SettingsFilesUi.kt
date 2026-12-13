package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.SettingsCodec
import io.github.eightbrows.navhud.core.nav.SettingsLibrary
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.view.SettingsFilesLayout

/**
 * 設定ファイルの画面の状態（SPEC §5.7・§6.9）。rows の先頭は自端末の設定（設定ファイル名は画面の言語で出すので空）。
 * activeId が null なら自端末の設定を使っている。activeShortName は今の識別名（自端末の設定で覚えていなければ空 = 画面の言語の「自分」）。
 * message は一覧とまとまりに出す知らせ（足した・いっぱい・読めない・保存した / できなかった）
 */
data class SettingsFilesUi(
    val rows: List<SettingsLibrary.Row> = emptyList(),
    val activeId: String? = null,
    val activeName: String? = null,
    val activeShortName: String = "",
    val activeComment: String = "",
    val full: Boolean = false,
    val message: UiText? = null,
    /** 今使っている設定ファイルの、設定を変えた回数（開発者モードのとき項目の名前の横に出す） */
    val counts: Map<String, Int> = emptyMap(),
)

/**
 * 設定画面から呼ぶ設定ファイルの操作
 */
data class SettingsFileActions(
    val onRename: (String) -> Unit = {},
    /** 識別名（空・5 文字以上は保存しないので false） */
    val onShortName: (String) -> Boolean = { true },
    val onComment: (String) -> Unit = {},
    val onOpenList: () -> Unit = {},
)

/** 違いの画面（読み込む前・一覧の「違いを見る」）。importing なら「一覧に追加」「やめる」、そうでなければ「閉じる」だけ */
data class SettingsDiffUi(
    val name: String,
    val shortName: String,
    val comment: String,
    val source: SettingsFileSource,
    val rows: List<SettingsCodec.DiffRow>,
    val issues: List<SettingsCodec.ImportIssue>,
    val importing: Boolean,
)

/** 編集の画面（複製したあと・一覧の「編集」）: 設定ファイル名（自端末の設定はなし）・識別名・コメント */
data class SettingsFileEditUi(val id: String, val name: String, val shortName: String, val comment: String, val isMine: Boolean)

/** 設定ファイル名（自端末の設定は画面の言語の「自端末の設定」） */
@Composable
internal fun fileName(row: SettingsLibrary.Row): String = if (row.isMine) stringResource(R.string.files_mine) else row.name

/** 識別名（自端末の設定で覚えていなければ画面の言語の「自端末」） */
@Composable
internal fun fileShortName(row: SettingsLibrary.Row): String = if (row.isMine) mineShortOr(row.shortName) else row.shortName

/** 自端末の設定の識別名（空なら画面の言語の「自端末」） */
@Composable
internal fun mineShortOr(saved: String): String = saved.ifEmpty { stringResource(R.string.files_mine_short) }

/** 識別名の欄: 4 文字まで（全角・半角とも 1 文字。5 文字目は入らない）。空にすると赤い注意を出す（保存しない） */
@Composable
private fun ShortNameField(value: String, onValue: (String) -> Unit) {
    val empty = SettingsFileNames.checkShortName(value) != SettingsFileNames.ShortNameCheck.OK
    FieldBox(error = empty) {
        InputField(value, { onValue(SettingsFileNames.typedShortName(it)) }, HudText.mono13.copy(fontSize = 15.sp), singleLine = true)
    }
    Text(
        stringResource(if (empty) R.string.files_short_empty else R.string.files_short_note, SettingsFileNames.SHORT_MAX),
        style = HudText.note.copy(color = if (empty) HudColors.Warning else HudColors.ScaleDim),
    )
}

/** 「○○の設定を使用中」の帯（ほかの設定ファイルを使っているとき、設定画面のいちばん上） */
@Composable
internal fun SettingsFileUsingBand(name: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(HudColors.Predict)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(stringResource(R.string.files_using_band, name), style = HudText.label.copy(color = HudColors.Background, fontWeight = FontWeight.Bold))
    }
}

/**
 * 「今の設定ファイル」のまとまり（設定画面の「設定ファイル」の欄）: 設定ファイル名・識別名・コメントと、「設定ファイル一覧・操作」。
 * 変えたらすぐ保存する。知らせ（保存した・できなかったなど）はボタンの下
 */
@Composable
internal fun SettingsFileBlock(files: SettingsFilesUi, actions: SettingsFileActions) {
    val mine = files.activeId == null
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.files_current), style = HudText.mono13Dim)
        Text(stringResource(R.string.files_block_note), style = HudText.note)
        var name by remember(files.activeId) { mutableStateOf(files.activeName.orEmpty()) }
        // 自端末の設定で覚えていなければ、画面の言語の「自端末」を入れて出す（触らなければ保存しない）
        val mineDefault = stringResource(R.string.files_mine_short)
        var short by remember(files.activeId) { mutableStateOf(if (mine) files.activeShortName.ifEmpty { mineDefault } else files.activeShortName) }
        var comment by remember(files.activeId) { mutableStateOf(files.activeComment) }
        SettingsFileFields(
            mine,
            name, { name = it; actions.onRename(it) },
            short, { short = it; actions.onShortName(it) },
            comment, { comment = it; actions.onComment(it) },
            mineNote = stringResource(R.string.files_name_mine_note),
        )
        HudButton(stringResource(R.string.files_list), actions.onOpenList)
        files.message?.let { Text(it.asString(), style = HudText.label.copy(color = HudColors.Predict)) }
    }
}

/**
 * 設定ファイル名・識別名・コメントの入力欄（今の設定ファイルのまとまりと編集の画面）。自端末の設定の名前は変えられない。
 * 長さの上限と改行の扱いはここで決め、どうするか（すぐ保存するか、「保存」まで待つか）は呼ぶ側
 */
@Composable
private fun SettingsFileFields(
    isMine: Boolean,
    name: String, onName: (String) -> Unit,
    shortName: String, onShortName: (String) -> Unit,
    comment: String, onComment: (String) -> Unit,
    /** 自端末の設定の名前の下の補足文 */
    mineNote: String? = null,
    nameError: Boolean = false,
) {
    Text(stringResource(R.string.files_name), style = HudText.label)
    if (isMine) {
        Text(stringResource(R.string.files_mine), style = HudText.mono13.copy(fontSize = 15.sp))
        mineNote?.let { Text(it, style = HudText.note) }
    } else {
        FieldBox(error = nameError) {
            InputField(name, { onName(it.replace("\n", "").take(SettingsFileNames.NAME_MAX)) }, HudText.mono13.copy(fontSize = 15.sp), singleLine = true)
        }
    }
    Text(stringResource(R.string.files_short), style = HudText.label)
    ShortNameField(shortName, onShortName)
    Text(stringResource(R.string.files_comment), style = HudText.label)
    FieldBox {
        InputField(comment, { onComment(it.take(SettingsFileNames.COMMENT_MAX)) }, HudText.mono13, Modifier.heightIn(min = 56.dp))
    }
    Text(stringResource(R.string.files_comment_note, comment.length, SettingsFileNames.COMMENT_MAX), style = HudText.note)
}

/** 1 つの入力欄（文字だけ。枠は FieldBox） */
@Composable
private fun InputField(value: String, onValue: (String) -> Unit, style: TextStyle, modifier: Modifier = Modifier, singleLine: Boolean = false) {
    BasicTextField(
        value, onValue, singleLine = singleLine, textStyle = style, cursorBrush = SolidColor(HudColors.Scale),
        modifier = Modifier.fillMaxWidth().then(modifier),
    )
}

@Composable
private fun FieldBox(error: Boolean = false, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .border(1.dp, if (error) HudColors.Warning else HudColors.ScaleDim, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) { content() }
}

/**
 * 設定ファイルの一覧（画面いっぱいの枠）: 上に「読み込む…」と数、下に自端末の設定とほかの設定ファイル。
 * 各行は識別名・設定ファイル名・コメント（最初の 1 行の初めの 30 字。長い分は「…」）と、
 * 「切り替える」「違いを見る」「書き出す」「複製」「削除」（自端末の設定は削除なし）。
 * 書き出す・複製の相手はその行の設定ファイル（今使っているものに限らない）。
 * 複製したあとは編集の画面が出る。今使っている設定ファイルの名前などは設定画面のまとまりで変える
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsFilesDialog(
    files: SettingsFilesUi,
    onSwitch: (String) -> Unit,
    onDiff: (String) -> Unit,
    onExport: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf<SettingsLibrary.Row?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(HudColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HudButton(stringResource(R.string.back), onDismiss)
                Text(stringResource(R.string.files_list_title), style = HudText.title)
            }
            Text(stringResource(R.string.files_count, files.rows.size - 1, SettingsFileNames.MAX_FILES), style = HudText.note)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HudButton(stringResource(R.string.files_import), onImport)
                Text(stringResource(R.string.files_import_note), style = HudText.note, modifier = Modifier.weight(1f))
            }
            files.message?.let { Text(it.asString(), style = HudText.label.copy(color = HudColors.Predict)) }
            for (row in files.rows) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (row.active) HudColors.Predict else HudColors.WpReached, RoundedCornerShape(6.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShortNameChip(fileShortName(row), row.active)
                        Text(fileName(row), style = HudText.label.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f, fill = false))
                        if (row.active) {
                            Text(
                                stringResource(R.string.files_in_use),
                                style = HudText.note.copy(color = HudColors.Background, fontWeight = FontWeight.Bold),
                                modifier = Modifier.background(HudColors.Predict, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    // コメントの初め（30 字と「…」）。幅 360dp では 1 行に入らないので 2 行まで
                    Text(SettingsFileNames.preview(row.comment).ifEmpty { stringResource(R.string.files_no_comment) }, style = HudText.note, maxLines = 2)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // 並びは core の SettingsFilesLayout.rowActions（自端末の設定は削除なし）
                        for (a in SettingsFilesLayout.rowActions(row.isMine)) when (a) {
                            SettingsFilesLayout.RowAction.SWITCH -> HudButton(stringResource(R.string.files_switch), { onSwitch(row.id) }, enabled = !row.active, small = true)
                            SettingsFilesLayout.RowAction.DIFF -> HudButton(stringResource(R.string.files_diff), { onDiff(row.id) }, small = true)
                            SettingsFilesLayout.RowAction.EXPORT -> HudButton(stringResource(R.string.files_export), { onExport(row.id) }, small = true)
                            SettingsFilesLayout.RowAction.DUPLICATE -> HudButton(stringResource(R.string.files_dup_row), { onDuplicate(row.id) }, small = true)
                            SettingsFilesLayout.RowAction.DELETE -> HudButton(stringResource(R.string.delete), { confirmDelete = row }, small = true)
                        }
                    }
                }
            }
        }
    }
    confirmDelete?.let { row ->
        ConfirmDialog(
            stringResource(R.string.files_delete_title), stringResource(R.string.files_delete_confirm, row.name), stringResource(R.string.delete),
            onConfirm = { onDelete(row.id); confirmDelete = null },
            onDismiss = { confirmDelete = null },
        )
    }
}

/** 識別名の小さな枠（一覧・上部バーの一覧。使用中はシアン） */
@Composable
internal fun ShortNameChip(text: String, active: Boolean) {
    val c = if (active) HudColors.Predict else HudColors.Scale
    Text(
        text,
        style = HudText.mono13.copy(color = c, fontWeight = FontWeight.Bold),
        maxLines = 1,
        modifier = Modifier.border(1.dp, c, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 書き出す前の確かめ（ファイルに入る情報と、入らない情報）。「保存先を選ぶ…」で Android のファイル保存の画面を開く */
@Composable
internal fun SettingsExportConfirm(onSave: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(stringResource(R.string.files_export_title), stringResource(R.string.files_export_confirm), stringResource(R.string.files_export_save), onSave, onDismiss)
}

/**
 * 違いの画面: 先頭にファイルの名前・コメント（全文）・アプリの版・機種・Android の版・書き出した日時。その下に「自端末の設定」との違いを
 * プリセット（自動車・歩行・カスタム1〜3）と共通の値に分けて「項目名：自分の値 → 読み込む値」。読み込むときは、読めなかった項目を別に並べる
 */
@Composable
internal fun SettingsDiffDialog(diff: SettingsDiffUi, onAdd: () -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(HudColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(if (diff.importing) R.string.diff_title_import else R.string.diff_title_view), style = HudText.title)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoLine(stringResource(R.string.files_name), diff.name)
                InfoLine(stringResource(R.string.files_short), diff.shortName)
                InfoLine(stringResource(R.string.files_comment), diff.comment.ifEmpty { stringResource(R.string.files_no_comment) })
                val dash = stringResource(R.string.diff_unknown)
                InfoLine(stringResource(R.string.diff_app_version), diff.source.appVersion ?: dash)
                InfoLine(stringResource(R.string.diff_device), listOfNotNull(diff.source.manufacturer, diff.source.model).joinToString(" ").ifEmpty { dash })
                InfoLine(stringResource(R.string.diff_android), diff.source.androidVersion ?: dash)
                InfoLine(stringResource(R.string.diff_exported_at), diff.source.exportedAt ?: dash)
                Text(stringResource(if (diff.importing) R.string.diff_vs_mine else R.string.diff_vs_mine_view), style = HudText.mono13Dim.copy(color = HudColors.Scale))
                if (diff.rows.isEmpty()) Text(stringResource(R.string.diff_none), style = HudText.note)
                val groups = TravelMode.entries.toList<TravelMode?>() + null
                for (g in groups) {
                    val rows = diff.rows.filter { it.group == g }
                    if (rows.isEmpty()) continue
                    Text(if (g == null) stringResource(R.string.diff_common) else presetName(g), style = HudText.mono13Dim.copy(color = if (g == null) HudColors.Scale else presetColor(g)))
                    for (r in rows) {
                        Text("${fieldLabel(r.field)}：${valueText(r.field, r.mine)} → ${valueText(r.field, r.other)}", style = HudText.mono13)
                    }
                }
                if (diff.importing && diff.issues.isNotEmpty()) {
                    Text(stringResource(R.string.diff_issues), style = HudText.mono13Dim.copy(color = HudColors.Scale))
                    Text(stringResource(R.string.diff_issues_note), style = HudText.note)
                    for (i in diff.issues) {
                        val (g, f) = SettingsCodec.splitKey(i.key)
                        val where = if (g == null) "" else presetName(g) + " "
                        val used = i.used
                        val what = if (used == null) stringResource(R.string.diff_unknown_item) else stringResource(R.string.diff_out_of_range, valueText(f, used))
                        val label = if (used == null) f else fieldLabel(f)
                        Text("$where$label：${i.value}（$what）", style = HudText.mono13)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 読み込む前は「一覧に追加」と「やめる」の 2 つ（core の SettingsFilesLayout.diffButtons）
                for (b in SettingsFilesLayout.diffButtons(diff.importing)) when (b) {
                    SettingsFilesLayout.DiffButton.ADD_TO_LIST -> HudButton(stringResource(R.string.diff_add), onAdd)
                    SettingsFilesLayout.DiffButton.CANCEL -> HudButton(stringResource(R.string.quit), onClose)
                    SettingsFilesLayout.DiffButton.CLOSE -> HudButton(stringResource(R.string.close), onClose)
                }
            }
        }
    }
}

/**
 * 編集の画面（複製したあと）: 設定ファイル名・識別名・コメント。「保存」は名前があり識別名が 1〜4 文字のときだけ押せる。「キャンセル」は何も変えない
 */
@Composable
internal fun SettingsFileEditDialog(edit: SettingsFileEditUi, onSave: (SettingsFileEditUi) -> Unit, onDismiss: () -> Unit) {
    var name by remember(edit.id) { mutableStateOf(edit.name) }
    val mineDefault = stringResource(R.string.files_mine_short)
    var short by remember(edit.id) { mutableStateOf(if (edit.isMine) edit.shortName.ifEmpty { mineDefault } else edit.shortName) }
    var comment by remember(edit.id) { mutableStateOf(edit.comment) }
    val noName = SettingsFileNames.cleanName(name).isEmpty()
    val ok = SettingsFileNames.checkShortName(short) == SettingsFileNames.ShortNameCheck.OK && (edit.isMine || !noName)
    HudDialog(
        stringResource(R.string.files_edit_title), onDismiss,
        confirm = { DialogButton(stringResource(R.string.save), { onSave(edit.copy(name = name, shortName = short, comment = comment)) }, enabled = ok) },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsFileFields(edit.isMine, name, { name = it }, short, { short = it }, comment, { comment = it }, nameError = noName)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = HudText.note)
        Text(value, style = HudText.mono13)
    }
}

/** 違いの画面の項目名（保存の名前から設定画面の項目名に。知らない名前はそのまま） */
@Composable
private fun fieldLabel(field: String): String {
    if (field.startsWith("mapItems.")) {
        val item = MapItem.entries.firstOrNull { it.name == field.removePrefix("mapItems.") }
        return stringResource(R.string.diff_table_map, item?.let { stringResource(mapItemLabel(it)) } ?: field)
    }
    if (field.startsWith("landmarkItems.")) {
        val item = LandmarkItem.entries.firstOrNull { it.name == field.removePrefix("landmarkItems.") }
        return stringResource(R.string.diff_table_landmark, item?.let { stringResource(landmarkLabel(it)) } ?: field)
    }
    Regex("predictRing(\\d+)(On|Min)").matchEntire(field)?.let { m ->
        return stringResource(if (m.groupValues[2] == "On") R.string.diff_ring_on else R.string.diff_ring_min, m.groupValues[1].toInt())
    }
    val id = FIELD_LABELS[field] ?: return field
    return stringResource(id)
}

/** 違いの画面の値（ON / OFF・地図の表の列の名前・数の末尾の .0 を取る。ほかは保存の文字のまま） */
@Composable
private fun valueText(field: String, v: String): String = when {
    v == "true" -> "ON"
    v == "false" -> "OFF"
    field.startsWith("mapItems.") || field.startsWith("landmarkItems.") -> MapRange.fromSavedName(v)?.let { mapRangeLabel(it) } ?: v
    field == "base" -> TravelMode.entries.firstOrNull { it.name == v }?.let { presetName(it) } ?: v
    v.endsWith(".0") && v.removeSuffix(".0").toLongOrNull() != null -> v.removeSuffix(".0")
    else -> v
}

/** 保存の名前 → 設定画面の項目名（共通の値・プリセットの値） */
private val FIELD_LABELS: Map<String, Int> = mapOf(
    // 共通の値
    "maxGpsAccM" to R.string.max_gps_acc,
    "noFixTimeoutSec" to R.string.no_fix_timeout,
    "altOffsetM" to R.string.alt_offset,
    "aglNegative" to R.string.agl_negative,
    "displayMode" to R.string.diff_display_mode,
    "wpButtonsMax" to R.string.wp_buttons,
    "hudWpCount" to R.string.hud_wp_count,
    "uiTheme" to R.string.ui_color,
    "mapTheme" to R.string.map_color,
    "ownshipPosition" to R.string.ownship_position,
    "panReturnSec" to R.string.pan_return,
    "keepScreenOn" to R.string.keep_screen_on,
    "baseMap" to R.string.base_map,
    "landmarkBrightnessLevel" to R.string.landmark_brightness,
    "mapLineWidthLevel" to R.string.map_line_width,
    "mapLineBrightnessLevel" to R.string.map_line_brightness,
    "buttonOpacityPct" to R.string.button_opacity,
    "altFillPct" to R.string.alt_fill,
    "altLabelPct" to R.string.alt_label_size,
    "altMarkPct" to R.string.alt_mark_size,
    "numbersOpacityPct" to R.string.numbers_opacity,
    "trackColor" to R.string.track_color,
    "trackBrightnessPct" to R.string.track_brightness,
    "ringLabelScalePct" to R.string.ring_label_size,
    "ringLineBrightnessPct" to R.string.ring_brightness,
    // プリセットの値
    "base" to R.string.diff_custom_base,
    "copied" to R.string.diff_custom_copied,
    "reachRadiusM" to R.string.arrival_radius,
    "sidePass" to R.string.side_pass,
    "sidePassMaxM" to R.string.side_pass_max,
    "sidePassDepartM" to R.string.side_pass_depart,
    "passDetection" to R.string.pass_detection,
    "passMaxApproachM" to R.string.pass_max,
    "passDepartM" to R.string.pass_depart,
    "passHoldSec" to R.string.pass_hold,
    "sidePassMinKmh" to R.string.side_pass_min_speed,
    "holdEnterKmh" to R.string.hold_enter,
    "holdExitKmh" to R.string.hold_exit,
    "headingMethod" to R.string.heading_method,
    "maxBearingAccDeg" to R.string.max_gps_bearing_acc,
    "gsAverageSec" to R.string.gs_average,
    "etaAverageSec" to R.string.eta_average,
    "etaFactor" to R.string.eta_factor,
    "trackDistanceM" to R.string.track_distance,
    "predictLine" to R.string.predict_line,
    "predictResponse" to R.string.predict_response,
    "predictTurnSmoothSec" to R.string.predict_turn_smooth,
    "predictTurnDecaySec" to R.string.predict_turn_decay,
    "predictLengthSec" to R.string.predict_ahead,
    "predictRings" to R.string.predict_rings,
    "predictKeepRing" to R.string.predict_keep_ring,
    "predictRingStyle" to R.string.predict_ring_style,
    "predictTextPct" to R.string.predict_text_size,
    "wpRing" to R.string.wp_ring,
    "altTape" to R.string.alt_tape,
    "altTapeTape" to R.string.alt_tape_tape,
    "altTapeVsBar" to R.string.alt_tape_vs_bar,
    "altTapeArrow" to R.string.alt_tape_arrow,
    "altTapeWp" to R.string.alt_tape_wp,
    "altTapeGround" to R.string.alt_tape_ground_part,
    "altTapeSea" to R.string.alt_tape_sea_part,
    "altTapeWarn" to R.string.alt_tape_warn,
    "altTapeAuto" to R.string.alt_tape_scale,
    "altTapeMinSpanM" to R.string.alt_tape_min_span,
    "altTapeAutoSec" to R.string.alt_tape_auto_sec,
    "altTapeSpanM" to R.string.alt_tape_span,
    "altTapeArrowSec" to R.string.alt_tape_arrow_sec,
    "altTapeVsFullMps" to R.string.alt_tape_vs_full,
    "altTapeWarnM" to R.string.alt_tape_warn_m,
    "trackStepM" to R.string.track_step,
    "trackSmoothM" to R.string.track_smooth,
    "rangeStepsKm" to R.string.range_steps,
    "initialRangeKm" to R.string.initial_range,
    "autoRange" to R.string.auto_on_start,
    "autoRangeZoomInDelaySec" to R.string.zoom_in_delay,
    "autoMinRangeKm" to R.string.auto_min,
    "autoMaxRangeKm" to R.string.auto_max,
    "autoHoldAfterWpSec" to R.string.hold_after_wp,
    "autoZoomInR1Ratio" to R.string.zoom_in_ratio,
    "profileSize" to R.string.profile,
)
