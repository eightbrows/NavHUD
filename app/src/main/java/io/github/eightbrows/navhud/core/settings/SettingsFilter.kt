package io.github.eightbrows.navhud.core.settings

/**
 * 設定画面の絞り込み（20261212-D09）。目次の下に、タグ（#見え方・#WP・#高度・#予測）と状態（変えた項目・試験・廃止予定・新しい項目）の
 * ボタンを並べる。目次の欄のボタンと絞り込みのボタンは、どれか 1 つだけを選ぶ（SettingsView）。最後に選んだものを覚える。
 * 絞り込みを選ぶと、合う項目だけを、もとの欄の名前の小見出しの下にまとめて出す（欄の並びは目次と同じ・欄の中の分けも今と同じ）。
 * 囲みの中は合う項目だけ。出す項目は選んだとき（画面を開いたときも）に決め（snapshot）、値を変えても選び直すまで変えない
 */
enum class SettingsTag(val key: String) { LOOK("look"), WP("wp"), ALT("alt"), PREDICT("predict") }

/** 状態の絞り込み */
enum class SettingsState(val key: String) {
    /** 今の設定で初期値から変えている項目（共通の値と今のプリセットの値。「初期値から変えた」の印と同じ決まり） */
    CHANGED("changed"),

    /** 小見出し「試験」の下の項目と、名前に（廃止予定）が付いた項目 */
    EXPERIMENTAL("experimental"),

    /** NEW の印が付く項目（入った版が前に使っていた版より新しい） */
    NEW("new"),
}

/** 設定画面で選んでいるもの: 目次の欄・タグ・状態のどれか 1 つ */
sealed interface SettingsView {
    /** 保存の名前（欄は前と同じ key。タグは「#」、状態は「@」を頭に付ける） */
    val key: String

    data class Section(val id: SettingsSectionId) : SettingsView {
        override val key: String get() = id.key
    }

    data class Tag(val tag: SettingsTag) : SettingsView {
        override val key: String get() = "#" + tag.key
    }

    data class State(val state: SettingsState) : SettingsView {
        override val key: String get() = "@" + state.key
    }
}

object SettingsFilter {

    /** 目次の下の絞り込みのボタンの並び（1 行目がタグ、2 行目が状態） */
    val TAG_BUTTONS: List<SettingsView.Tag> = SettingsTag.entries.map { SettingsView.Tag(it) }
    val STATE_BUTTONS: List<SettingsView.State> = SettingsState.entries.map { SettingsView.State(it) }

    // ---- タグ（設定の表 SettingsTable の行ごとに決める。1 つの項目にいくつでも付く。使う人はタグを作れない）----

    /** タグごとの項目（並びは設定画面のとおりでなくてよい。出すときは SECTIONS の並び） */
    val TAG_ITEMS: Map<SettingsTag, Set<SettingKey>> get() = SettingsTable.TAG_ITEMS

    // ---- 試験・廃止予定 ----

    /** 名前に（廃止予定）が付いた項目（予測の線の囲み。囲みの中の項目も） */
    val DEPRECATED: Set<SettingKey> = setOf(SettingKey.PREDICT_GROUP) + SettingsOutline.PREDICT_ITEMS

    /** 小見出し「試験」の下の項目（囲みの中も）と、廃止予定の項目 */
    val EXPERIMENTAL: Set<SettingKey> by lazy {
        SettingsOutline.SECTIONS.flatMap { s -> s.experimental.flatMap { listOf(it) + SettingsOutline.boxItems(it) } }.toSet() + DEPRECATED
    }

    // ---- 入った版（NEW の印）----

    /**
     * 項目が入った版。20261212-R05 より後に入った項目だけを書く（前からある項目は書かない = なし）。
     * 前に使っていた版より新しい版に入った項目に NEW を付ける（VersionMemory.isNew）
     */
    val INTRODUCED: Map<SettingKey, String> by lazy { SettingsTable.INTRODUCED + OTHER_INTRODUCED }

    /** 設定の表にない項目（設定の値でない項目）の入った版 */
    private val OTHER_INTRODUCED: Map<SettingKey, String> = mapOf(
        // 20261212-D07: 開発者モード・回数を 0 に戻す
        SettingKey.DEV_MODE to "20261212-D07",
        SettingKey.DEV_RESET_COUNTS to "20261212-D07",
        // 20261212-D09: 開発者モードの版の表示
        SettingKey.DEV_VERSIONS to "20261212-D09",
    )

    /** NEW の印が付く項目（prevUsed は前に使っていた版。null は初めて入れたので付けない） */
    fun newItems(prevUsed: String?): Set<SettingKey> = INTRODUCED.filter { (_, v) -> AppVersions.isNew(v, prevUsed) }.keys

    /** NEW の項目がある欄（目次の欄のボタンの印）。出さない項目（開発者モードが OFF の「回数を 0 に戻す」など）は数えない */
    fun newSections(newItems: Set<SettingKey>, devMode: Boolean): Set<SettingsSectionId> =
        SettingsOutline.SECTIONS.filter { s -> s.allItems.any { it in newItems && SettingsOutline.shownItem(it, devMode) } }.map { it.id }.toSet()

    // ---- 変えた項目（設定画面の「初期値から変えた」の印と同じ決まり）----

    /** プリセットの値の項目と PresetFields の名前（地図・ランドマークの表は行のどれか、予測の距離環の枠は ON / OFF か分） */
    val PRESET_FIELDS: Map<SettingKey, List<String>> by lazy {
        val names = PresetFields.ALL.map { it.first }
        SettingsTable.PRESET.filter { it.key != null }.groupBy({ it.key!! }, { it.name }) + mapOf(
            SettingKey.MAP_TABLE to names.filter { it.startsWith("mapItems.") },
            SettingKey.LANDMARK_TABLE to names.filter { it.startsWith("landmarks.") },
        )
    }

    /** 「変えた項目」で見る項目（値のある項目の全部。囲み・設定ファイル・権限・情報・開発用のボタンと表示は入らない） */
    val VALUE_ITEMS: Set<SettingKey> by lazy {
        SettingsTable.COMMON.mapNotNull { it.key }.toSet() + PRESET_FIELDS.keys + SettingKey.APP_LANGUAGE + SettingKey.DEV_MODE
    }

    private val PRESET_GETTERS: Map<String, (PresetValues) -> Any?> by lazy { PresetFields.ALL.toMap() }

    /**
     * 今の設定で初期値から変えている項目（共通の値はアプリの初期値、プリセットの値は今のプリセットの元の初期値と比べる。
     * 表示言語は「端末に合わせる」、開発者モードは OFF が初期値）。比べ方は設定の表の行ごと（進み具合の係数は選べる値に直して比べる。設定画面と同じ）
     */
    fun changedItems(s: NavSettings, language: LanguageMode, devMode: Boolean): Set<SettingKey> {
        val common = NavSettings()
        // 選んでいるプリセットの値（画面の印と同じ）
        val now = s.activePreset
        val def = s.defaultPresetOf(s.travelMode)
        val out = mutableSetOf<SettingKey>()
        for (f in SettingsTable.COMMON) if (f.key != null && !f.sameForScreen(s, common)) out += f.key
        for (f in SettingsTable.PRESET) if (f.key != null && !f.sameForScreen(now, def)) out += f.key
        // 表は行のどれか 1 つでも違えば変えた項目
        for (k in listOf(SettingKey.MAP_TABLE, SettingKey.LANDMARK_TABLE)) {
            if (PRESET_FIELDS.getValue(k).any { name -> PRESET_GETTERS.getValue(name).let { get -> get(now) != get(def) } }) out += k
        }
        if (language != LanguageMode.SYSTEM) out += SettingKey.APP_LANGUAGE
        if (devMode) out += SettingKey.DEV_MODE
        return out
    }

    // ---- 絞り込みの中身 ----

    /** 1 つの項目が絞り込みに合うか（囲みそのものは合わない。囲みは中の項目で決める） */
    fun matches(view: SettingsView, k: SettingKey, changed: Set<SettingKey>, newItems: Set<SettingKey>): Boolean = when (view) {
        is SettingsView.Section -> true
        is SettingsView.Tag -> k in TAG_ITEMS.getValue(view.tag)
        is SettingsView.State -> when (view.state) {
            SettingsState.CHANGED -> k in changed
            SettingsState.EXPERIMENTAL -> k in EXPERIMENTAL && k !in SettingsOutline.BOXES
            SettingsState.NEW -> k in newItems
        }
    }

    /**
     * 絞り込みで出す項目（選んだとき・画面を開いたときに 1 回だけ決める）。囲みは、中の項目が 1 つでも合えば入れる。
     * 出さない項目（開発者モードが OFF の「回数を 0 に戻す」など）は入れない
     */
    fun snapshot(view: SettingsView, changed: Set<SettingKey>, newItems: Set<SettingKey>, devMode: Boolean): Set<SettingKey> {
        val leaves = SettingsOutline.SECTIONS.flatMap { it.allItems }
            .filter { it !in SettingsOutline.BOXES && SettingsOutline.shownItem(it, devMode) && matches(view, it, changed, newItems) }
            .toSet()
        val boxes = SettingsOutline.BOXES.filter { b -> SettingsOutline.boxItems(b).any { it in leaves } }
        return leaves + boxes
    }

    /**
     * 絞り込みで出す欄（目次の並び）。欄の中の分け（共通の値・小さな見出し・細かい調整・プリセットの値・試験）は今と同じで、
     * 合う項目だけを残す。合う項目のない欄は出さない（全部ないときは空 = 「当てはまる項目はありません」）
     */
    fun sections(shown: Set<SettingKey>): List<SettingsSectionDef> = SettingsOutline.SECTIONS.map { s ->
        fun f(l: List<SettingKey>) = l.filter { it in shown }
        s.copy(
            common = f(s.common),
            commonGroups = s.commonGroups.map { it.copy(items = f(it.items)) }.filter { it.items.isNotEmpty() },
            commonFine = f(s.commonFine),
            preset = f(s.preset),
            presetFine = f(s.presetFine),
            experimental = f(s.experimental),
            plain = f(s.plain),
        )
    }.filter { it.allItems.isNotEmpty() }

    // ---- 最後に選んだものの覚え（20261212-D07 の「最後に選んだ欄」を広げた。保存の名前は前と同じ settingsSection）----

    /** 保存の文字から読む（覚えがない・知らない名前なら SettingsOutline.DEFAULT_SECTION の欄） */
    fun decode(s: String?): SettingsView {
        val t = s?.trim().orEmpty()
        SettingsTag.entries.firstOrNull { "#" + it.key == t }?.let { return SettingsView.Tag(it) }
        SettingsState.entries.firstOrNull { "@" + it.key == t }?.let { return SettingsView.State(it) }
        return SettingsView.Section(SettingsOutline.decodeSection(s))
    }

    fun encode(v: SettingsView): String = v.key
}

/**
 * 設定画面で選んでいるものと、絞り込みで出す項目（20261212-D09）。出す項目は選んだとき（作ったときも）に compute で決め、
 * 値を変えても select で選び直すまで変えない（変えた項目が急に消えないように）
 */
class SettingsSelection(initial: SettingsView, private val compute: (SettingsView) -> Set<SettingKey>) {
    var view: SettingsView = initial
        private set

    /** 絞り込みで出す項目（欄を選んでいるときは使わない） */
    var shown: Set<SettingKey> = compute(initial)
        private set

    /** 目次の欄か絞り込みを選ぶ（同じものを選び直しても、出す項目を決め直す） */
    fun select(v: SettingsView) {
        view = v
        shown = compute(v)
    }
}
