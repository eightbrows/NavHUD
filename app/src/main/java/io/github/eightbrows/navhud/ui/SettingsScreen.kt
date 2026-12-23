package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.settings.ColorTheme
import io.github.eightbrows.navhud.core.settings.ConfirmKind
import io.github.eightbrows.navhud.core.settings.HeadingMethod
import io.github.eightbrows.navhud.core.settings.LanguageMode
import io.github.eightbrows.navhud.core.settings.LaunchVersions
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsFilter
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.settings.SettingsSectionDef
import io.github.eightbrows.navhud.core.settings.SettingsSectionId
import io.github.eightbrows.navhud.core.settings.SettingsSelection
import io.github.eightbrows.navhud.core.settings.SettingsView
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.commonChangedCount
import io.github.eightbrows.navhud.core.settings.commonResetConfirm
import io.github.eightbrows.navhud.core.settings.defaultsForDisplay
import io.github.eightbrows.navhud.core.settings.presetResetConfirm
import io.github.eightbrows.navhud.core.settings.resetCommon
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.source.PermissionStatus
import kotlinx.coroutines.launch

/**
 * 設定画面。NavSettings のすべての値を変えられる。変えたらすぐ画面に反映し、保存する。
 *
 * 上に止まるのは設定ファイルの帯と、上の固定の部分（SettingsTop: 題・プリセットの一覧のボタン・「閉じる」の 1 行と、プリセットと
 * 共通の状態の 2 つの札）。その下はスクロールし、目次（見出しの行の右の端に「凡例」）・絞り込みのボタンと、
 * 選んだ欄（か、絞り込みに合う項目）だけを出す。並びと中身の項目は core の SettingsOutline・SettingsFilter、1 つの項目の描き方は SettingsItems。
 * どの項目にも「（初期値：…）」を出し、初期値から変えた値は強調する（印の説明は「凡例」のダイアログ）。
 * 初期値に戻すのは、上の「変えた所 N」の札の長押し（プリセット・共通の値）
 */
@Composable
fun SettingsScreen(
    settings: NavSettings,
    /** 今の表示言語の選択 */
    language: LanguageMode,
    /** 権限の今の状態（画面に戻ってきたときに読み直したもの） */
    permissions: List<PermissionStatus>,
    /** バージョン（appVersionName） */
    versionName: String,
    /** 項目の操作でない変更（プリセットの帯・確かめ。設定を変えた回数に数えない） */
    onChange: ((NavSettings) -> NavSettings) -> Unit,
    onLanguage: (LanguageMode) -> Unit,
    /** 端末の、このアプリの設定画面を開く */
    onOpenAppSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 項目の操作での変更（設定を変えた回数に数える）。文字は数える項目の名前（SettingKey の名前。表は「MAP_TABLE.MOTORWAY」のように行ごと） */
    onItemChange: (String, (NavSettings) -> NavSettings) -> Unit = { _, f -> onChange(f) },
    /** 前に最後に選んだもの（目次の欄・タグ・状態のどれか） */
    initialView: SettingsView = SettingsView.Section(SettingsOutline.DEFAULT_SECTION),
    /** 目次の欄か絞り込みを選んだ（保存する） */
    onView: (SettingsView) -> Unit = {},
    /** 版の覚え: 前に使っていた版より新しい版に入った項目に NEW */
    versions: LaunchVersions = LaunchVersions(null, null),
    /** 開発者モード。ON なら項目の名前の横に今の設定ファイルの回数と、その他の欄に開発者の項目を出す */
    devMode: Boolean = false,
    onDevMode: (Boolean) -> Unit = {},
    /** 「回数を 0 に戻す」（確かめのあと） */
    onResetCounts: () -> Unit = {},
    /** 音の欄の試し聞き */
    onPreviewSound: (WpSound) -> Unit = {},
    files: SettingsFilesUi = SettingsFilesUi(),
    fileActions: SettingsFileActions = SettingsFileActions(),
) {
    val s = settings
    // NEW の項目
    val newItems = remember(versions) { SettingsFilter.newItems(versions.prevUsed) }
    // 目次で選んだ欄か絞り込み（どれか 1 つ）と、絞り込みで出す項目
    // （選んだとき・開いたときに今の値で決め、値を変えても選び直すまで変えない。core の SettingsSelection）
    val latest by rememberUpdatedState(Triple(settings, language, devMode))
    val selection = remember {
        SettingsSelection(initialView) { v ->
            val (st, lang, dev) = latest
            SettingsFilter.snapshot(v, SettingsFilter.changedItems(st, lang, dev), newItems, dev)
        }
    }
    var view by remember { mutableStateOf(selection.view) }
    var shownKeys by remember { mutableStateOf(selection.shown) }
    var dialog by remember { mutableStateOf<PresetDialog?>(null) }
    var confirmResetCounts by remember { mutableStateOf(false) }
    var legend by remember { mutableStateOf(false) }

    // 初期値と色の一覧は、設定（と画面の言語）が変わったときだけ作る
    val defaults = remember(s) { s.defaultsForDisplay() }
    val white = stringResource(R.string.color_white)
    val green = stringResource(R.string.color_green)
    val amber = stringResource(R.string.color_amber)
    val colors = remember(white, green, amber) { listOf(white to ColorTheme.WHITE, green to ColorTheme.GREEN, amber to ColorTheme.AMBER) }
    val env = SettingsEnv(
        s, defaults, language, permissions, versionName, versions, devMode, files, fileActions,
        colors = colors,
        onItemChange = onItemChange,
        onLanguage = onLanguage,
        onDevMode = onDevMode,
        onAskResetCounts = { confirmResetCounts = true },
        onOpenAppSettings = onOpenAppSettings,
        onPreviewSound = onPreviewSound,
    )
    // 囲みの中で出す項目（欄を選んでいるときは全部）
    val body = SettingsBody(env, newItems) { k -> view is SettingsView.Section || k in shownKeys }

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val toToc: () -> Unit = { scope.launch { scroll.animateScrollTo(0) } }
    Box(modifier.fillMaxSize().background(HudColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            // ほかの設定ファイルを使っているときの帯と、上の固定の部分（スクロールしても見える）。
            // 「閉じる」は前の「← 戻る」と同じ（端末の戻る操作でも閉じる）
            files.activeName?.let { SettingsFileUsingBand(it) }
            SettingsTop(
                s,
                language,
                onSelect = { m -> onChange { it.selectTravelMode(m) } },
                onResetPreset = {
                    when (s.presetResetConfirm()) {
                        ConfirmKind.RESET_PRESET -> dialog = PresetDialog.ResetFixed(s.travelMode, s.changedCount(s.travelMode))
                        ConfirmKind.RESET_CUSTOM -> dialog = PresetDialog.ResetCustom(s.travelMode)
                        else -> {}
                    }
                },
                onResetCommon = {
                    if (s.commonResetConfirm(language) == ConfirmKind.RESET_COMMON) {
                        dialog = PresetDialog.ResetCommon(s.commonChangedCount(language), language != LanguageMode.SYSTEM)
                    }
                },
                onCopy = { dialog = PresetDialog.Copy(s.travelMode) },
                onClose = onBack,
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 目次の欄のボタンと、その下の絞り込みのボタン。どれか 1 つだけを選ぶ
                val select: (SettingsView) -> Unit = { v ->
                    if (v != view) onView(v)
                    // 絞り込みは選び直すたびに出す項目を決め直す
                    selection.select(v)
                    view = selection.view
                    shownKeys = selection.shown
                }
                val sections = SettingsOutline.SECTIONS
                val newSections = SettingsFilter.newSections(newItems, devMode)
                Toc(
                    titles = sections.map { sectionTitle(it.id) },
                    selected = sections.indexOfFirst { (view as? SettingsView.Section)?.id == it.id },
                    marks = sections.map { it.id in newSections },
                    onJump = { i -> select(SettingsView.Section(sections[i].id)) },
                    onLegend = { legend = true },
                )
                FilterButtons(view, onSelect = select)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (val v = view) {
                        is SettingsView.Section -> for (sec in SettingsOutline.shown(v.id)) {
                            Section(
                                sectionTitle(sec.id),
                                subtitle = if (sec.id == SettingsSectionId.FILES) filesSubtitle(files) else null,
                                subtitleColor = if (files.activeId == null) HudColors.Scale else HudColors.Predict,
                                onToc = toToc,
                            ) {
                                // 「自動縮尺」は画面の AUTO のこと
                                if (sec.id == SettingsSectionId.RANGE) Text(stringResource(R.string.range_auto_meaning), style = HudText.noteSmall)
                                body.SectionItems(sec)
                            }
                        }
                        // 絞り込み: 合う項目だけを、もとの欄の名前の小見出しの下にまとめる（欄の並びは目次と同じ）
                        else -> {
                            val secs = SettingsFilter.sections(shownKeys)
                            val n = shownKeys.count { it !in SettingsOutline.BOXES }
                            Section(filterTitle(v), subtitle = stringResource(R.string.filter_count, n), onToc = toToc) {
                                if (secs.isEmpty()) Text(stringResource(R.string.filter_none), style = HudText.label)
                                for (sec in secs) {
                                    FilterSectionHeading(sectionTitle(sec.id))
                                    body.SectionItems(sec)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (legend) {
        val close = { legend = false }
        HudDialog(stringResource(R.string.settings_legend), close, confirm = { DialogButton(stringResource(R.string.close), close) }, dismiss = null) { MarkLegend() }
    }
    if (confirmResetCounts) {
        ConfirmDialog(
            stringResource(R.string.dev_reset_counts), stringResource(R.string.dev_reset_counts_confirm), stringResource(R.string.dev_reset_counts_ok),
            onConfirm = { confirmResetCounts = false; onResetCounts() },
            onDismiss = { confirmResetCounts = false },
        )
    }
    dialog?.let { d ->
        PresetDialogBox(d, s, onDismiss = { dialog = null }) { next ->
            when (next) {
                is PresetAction.Apply -> { onChange(next.f); dialog = null }
                is PresetAction.ResetCommon -> {
                    onChange { it.resetCommon() }
                    if (language != LanguageMode.SYSTEM) onLanguage(LanguageMode.SYSTEM)
                    dialog = null
                }
                is PresetAction.Ask -> dialog = next.dialog
            }
        }
    }
}

/** 「設定ファイル」の欄の見出しの 2 行目: 今の設定ファイルの識別名と設定ファイル名（「自端末 ／ 自端末の設定」） */
@Composable
private fun filesSubtitle(files: SettingsFilesUi): String = stringResource(
    R.string.sec_files_head,
    if (files.activeId == null) mineShortOr(files.activeShortName) else files.activeShortName,
    files.activeName ?: stringResource(R.string.files_mine),
)

/** 欄の中身（共通の値 → プリセットの値 → 試験）と囲みを描く。inner は囲みの中の項目を出すか */
private class SettingsBody(private val env: SettingsEnv, private val newItems: Set<SettingKey>, private val inner: (SettingKey) -> Boolean) {

    /** 1 つの欄の中身。ないまとまりの小見出しは出さない */
    @Composable
    fun SectionItems(sec: SettingsSectionDef) {
        if (sec.hasCommon) {
            SubHeading(stringResource(R.string.settings_common_values), first = true)
            CompositionLocalProvider(LocalCommonValue provides true) {
                for (k in sec.common) Item(k)
                for (g in sec.commonGroups) {
                    MiniHeading(groupTitle(g.id))
                    groupNote(g.id)?.let { Text(it, style = HudText.noteSmall) }
                    for (k in g.items) Item(k)
                }
                Fine(sec.commonFine)
            }
        }
        // 絞り込みでは細かい調整だけが残ることがある
        val hasPreset = sec.preset.isNotEmpty() || sec.presetFine.isNotEmpty()
        if (hasPreset) {
            val mode = env.s.travelMode
            SubHeading(stringResource(R.string.settings_preset_values, presetName(mode)), first = !sec.hasCommon, color = presetColor(mode))
            for (k in sec.preset) Item(k)
            Fine(sec.presetFine)
        }
        if (sec.experimental.isNotEmpty()) {
            SubHeading(stringResource(R.string.settings_experimental), first = !sec.hasCommon && !hasPreset)
            for (k in sec.experimental) Item(k)
        }
        for (k in sec.plain) Item(k)
    }

    /** 細かい調整 */
    @Composable
    private fun Fine(keys: List<SettingKey>) {
        if (keys.isEmpty()) return
        MiniHeading(stringResource(R.string.settings_fine))
        for (k in keys) Item(k)
    }

    /** 1 つの項目か囲み */
    @Composable
    private fun Item(k: SettingKey) {
        val s = env.s
        when (k) {
            // 方位の出し方で使わない側は薄くして「使わない」
            SettingKey.GPS_BOX -> LineBox(stringResource(R.string.box_gps), HudColors.HeadingGps, "GPS", used = s.activePreset.headingMethod != HeadingMethod.TRACK_ONLY) {
                for (k2 in SettingsOutline.GPS_BOX_ITEMS.filter(inner)) Single(k2)
            }
            SettingKey.TRK_BOX -> LineBox(stringResource(R.string.box_trk), HudColors.HeadingTrack, "TRK", used = s.activePreset.headingMethod != HeadingMethod.GPS) {
                for (k2 in SettingsOutline.TRK_BOX_ITEMS.filter(inner)) Single(k2)
            }
            // 全体のスイッチが OFF のときは、ほかの項目を薄くする
            SettingKey.PREDICT_RINGS_GROUP -> LineBox(stringResource(R.string.predict_rings_box), HudColors.Predict) {
                for (k2 in SettingsOutline.PREDICT_RINGS_ITEMS.filter(inner)) {
                    Dimmable(SettingsOutline.predictRingsDimmed(k2, s.activePreset.predictRings, s.activePreset.predictRingStyle == PredictRingStyle.ON_RANGE)) { Single(k2) }
                }
            }
            SettingKey.AUTO_WIDEN_GROUP -> LineBox(stringResource(R.string.auto_widen), HudColors.Scale) {
                for (k2 in SettingsOutline.AUTO_WIDEN_ITEMS.filter(inner)) Dimmable(SettingsOutline.autoWidenDimmed(k2, s.activePreset.autoWiden)) { Single(k2) }
            }
            SettingKey.ALT_TAPE_GROUP -> LineBox(stringResource(R.string.alt_tape_box), HudColors.AltTape) {
                for (k2 in SettingsOutline.ALT_TAPE_ITEMS.filter(inner)) Dimmable(SettingsOutline.altTapeDimmed(k2, s.activePreset.altTape)) { Single(k2) }
            }
            // 音の欄: 「WP の音」が OFF のときは、ほかの項目を薄くする
            in SettingsOutline.SOUND_DETAIL_ITEMS -> Dimmable(SettingsOutline.soundDimmed(k, s.wpSound)) { Single(k) }
            else -> Single(k)
        }
    }

    /** 1 つの項目（名前の横に、回数と NEW） */
    @Composable
    private fun Single(k: SettingKey) {
        if (!SettingsOutline.shownItem(k, env.devMode)) return
        CompositionLocalProvider(LocalCountLabel provides env.countLabel(k.name), LocalNewMark provides (k in newItems)) {
            ItemScope(env, k).SettingItem()
        }
    }
}

/**
 * 目次: セクションの見出しを、選択肢と同じ形のボタンで並べる（折り返す）。押すと、その欄だけを出して見出しまでスクロールする。
 * 選んでいる欄のボタンは選択肢と同じく水色の枠。見出し「目次」の行の右の端に「凡例」
 */
@Composable
private fun Toc(titles: List<String>, selected: Int, marks: List<Boolean>, onJump: (Int) -> Unit, onLegend: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_toc), style = HudText.noteSmall, modifier = Modifier.weight(1f))
            HudButton(stringResource(R.string.settings_legend), onLegend, small = true)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val mixed = mixedScripts(titles)
            // NEW の項目がある欄は、ボタンの中に小さな「NEW」
            titles.forEachIndexed { i, t -> Chip(t, on = i == selected, cjkHeight = mixed, badge = marks.getOrElse(i) { false }) { onJump(i) } }
        }
    }
}

/**
 * 絞り込みのボタン（目次の下。目次と同じくスクロールの中）: 「絞り込み」の見出しの下に、タグ（#見え方・#WP・#高度・#予測）・
 * 状態（変えた項目・新しい項目）の順に全部並べる（折り返しは画面の幅に任せる）。
 * 目次の欄のボタンと合わせて、どれか 1 つだけを選ぶ
 */
@Composable
private fun FilterButtons(view: SettingsView, onSelect: (SettingsView) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_filter), style = HudText.noteSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (b in SettingsFilter.TAG_BUTTONS + SettingsFilter.STATE_BUTTONS) Chip(filterTitle(b), on = view == b, cjkHeight = true) { onSelect(b) }
        }
    }
}

/** 絞り込みの枠の中の、もとの欄の名前の小見出し（下に線） */
@Composable
private fun FilterSectionHeading(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, style = HudText.mono15.copy(fontWeight = FontWeight.Bold))
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Scale))
    }
}

/**
 * セクションの枠（全体を線で囲む）。見出しの右に「▲ 目次」（押すと、いちばん上の目次に戻る）。
 */
@Composable
private fun Section(
    title: String,
    onToc: () -> Unit,
    modifier: Modifier = Modifier,
    /** 見出しの 2 行目（「設定ファイル」の欄の、今の設定ファイル） */
    subtitle: String? = null,
    subtitleColor: Color = HudColors.Scale,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, HudColors.WpReached, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).heightIn(min = 36.dp), verticalArrangement = Arrangement.Center) {
                Text(title, style = HudText.mono15)
                subtitle?.let { Text(it, style = HudText.mono15.copy(fontSize = 14.sp, color = subtitleColor)) }
            }
            Chip(stringResource(R.string.back_to_toc), on = false, compact = true, onClick = onToc)
        }
        content()
    }
}

/**
 * 印の説明（凡例。「塗り・灰色のマス ＝ 初期値」「水色の枠・水色の丸 ＝ 選んでいる値」など 4 行）。「凡例」のダイアログの中だけ。
 * 見本はボタン・表のマスと同じ描き方の小さな形。いちばん上に「変更はすぐ画面に反映され、保存されます。」と、
 * その下に「変えた所を長押しすると、初期値に戻せます。」
 */
@Composable
private fun MarkLegend() {
    val shape = RoundedCornerShape(3.dp)
    val note = HudText.noteSmall.copy(fontSize = 14.sp, lineHeight = 18.sp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.settings_note), style = note.copy(color = HudColors.Scale))
        Text(stringResource(R.string.settings_reset_hint), style = note.copy(color = HudColors.Scale))
        for (m in SettingsOutline.LEGEND) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (m) {
                SettingsOutline.LegendMark.DEFAULT -> {
                    Box(Modifier.size(18.dp, 12.dp).background(defaultFill(HudColors.Scale), shape))
                    Box(Modifier.size(14.dp).background(HudColors.SettingsDefaultCell, shape))
                    Text(stringResource(R.string.settings_mark_default), style = note)
                }
                SettingsOutline.LegendMark.SELECTED -> {
                    Box {
                        Box(Modifier.padding(top = 3.dp, end = 3.dp).size(18.dp, 12.dp).border(2.dp, HudColors.SettingsSelected, shape))
                        SelectedDot(HudColors.SettingsSelected, Modifier.align(Alignment.TopEnd))
                    }
                    Box(Modifier.size(12.dp).border(2.dp, HudColors.SettingsSelected, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(5.dp).background(HudColors.SettingsSelected, CircleShape))
                    }
                    Text(stringResource(R.string.settings_mark_selected), style = note)
                }
                SettingsOutline.LegendMark.CHANGED_PRESET -> {
                    Box(Modifier.size(18.dp, 12.dp).background(HudColors.Changed, shape))
                    Text(stringResource(R.string.settings_mark_changed), style = note)
                }
                // 共通の値で変えた値は黄色の枠
                SettingsOutline.LegendMark.CHANGED_COMMON -> {
                    Box(Modifier.size(18.dp, 12.dp).border(1.5.dp, HudColors.Changed, shape))
                    Text(stringResource(R.string.settings_mark_changed_common), style = note)
                }
            }
        }
    }
}
