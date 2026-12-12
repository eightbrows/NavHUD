package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.io.AppVersions
import io.github.eightbrows.navhud.core.nav.LanguageMode
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.PresetFields
import io.github.eightbrows.navhud.core.nav.ReachProfile
import io.github.eightbrows.navhud.core.nav.defaultProfileOf
import io.github.eightbrows.navhud.core.nav.reachProfile
import kotlin.math.abs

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

    // ---- タグ（コードの中で項目ごとに決める。1 つの項目にいくつでも付く。使う人はタグを作れない）----

    private val PREDICT_RINGS_ALL = SettingsOutline.PREDICT_RINGS_ITEMS
    private val ALT_TAPE_ALL = SettingsOutline.ALT_TAPE_ITEMS
    private val REACH_ALL = listOf(
        SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART, SettingKey.SIDE_PASS_MIN_SPEED,
        SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART, SettingKey.PASS_HOLD,
    )

    /** タグごとの項目（並びは設定画面のとおりでなくてよい。出すときは SECTIONS の並び） */
    val TAG_ITEMS: Map<SettingsTag, Set<SettingKey>> = mapOf(
        // 見え方: 色・明るさ・不透明度・大きさ・太さ（見え方の欄の全部と、ほかの欄の見た目の項目）
        SettingsTag.LOOK to setOf(
            SettingKey.UI_COLOR, SettingKey.MAP_COLOR, SettingKey.TRACK_COLOR,
            SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY,
            SettingKey.MAP_LINE_BRIGHTNESS, SettingKey.LANDMARK_BRIGHTNESS, SettingKey.RING_BRIGHTNESS, SettingKey.TRACK_BRIGHTNESS,
            SettingKey.MAP_LINE_WIDTH, SettingKey.RING_LABEL_SIZE,
            SettingKey.PREDICT_TEXT_SIZE, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE,
        ),
        // WP: WP の欄・WP の環・到達の判定・WP の標高の印・WP のあとの AUTO・WP の ETA（平均速度・係数）・次の WP までの標高プロファイル
        SettingsTag.WP to (
            setOf(SettingKey.WP_BUTTONS, SettingKey.HUD_WP_COUNT, SettingKey.WP_RING) + REACH_ALL +
                setOf(SettingKey.ALT_TAPE_WP, SettingKey.HOLD_AFTER_WP, SettingKey.ETA_AVERAGE, SettingKey.ETA_FACTOR, SettingKey.PROFILE)
            ),
        // 高度: 高度の表示の欄の全部（囲みの中も）と標高プロファイル
        SettingsTag.ALT to (
            setOf(SettingKey.AGL_NEGATIVE, SettingKey.ALT_OFFSET, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE, SettingKey.PROFILE) +
                ALT_TAPE_ALL
            ),
        // 予測: 予測の欄の全部（予測の距離環・予測の線）と、予測の距離環の速さに使う ETA の平均速度・進み具合の係数
        SettingsTag.PREDICT to (PREDICT_RINGS_ALL + SettingsOutline.PREDICT_ITEMS + setOf(SettingKey.ETA_AVERAGE, SettingKey.ETA_FACTOR)).toSet(),
    )

    /** 項目に付いたタグ */
    fun tagsOf(k: SettingKey): Set<SettingsTag> = TAG_ITEMS.filterValues { k in it }.keys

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
    val INTRODUCED: Map<SettingKey, String> = mapOf(
        // 20261212-D07: 高度のテープの塗りの濃さ・開発者モード・回数を 0 に戻す
        SettingKey.ALT_FILL to "20261212-D07",
        SettingKey.DEV_MODE to "20261212-D07",
        SettingKey.DEV_RESET_COUNTS to "20261212-D07",
        // 20261212-D09: 開発者モードの版の表示
        SettingKey.DEV_VERSIONS to "20261212-D09",
        // 20261212-D10: 高度のテープの目盛り・印の文字の大きさ
        SettingKey.ALT_LABEL_SIZE to "20261212-D10",
        SettingKey.ALT_MARK_SIZE to "20261212-D10",
    )

    /** NEW の印が付く項目（prevUsed は前に使っていた版。null は初めて入れたので付けない） */
    fun newItems(prevUsed: String?): Set<SettingKey> = INTRODUCED.filter { (_, v) -> AppVersions.isNew(v, prevUsed) }.keys

    /** NEW の項目がある欄（目次の欄のボタンの印）。出さない項目（開発者モードが OFF の「回数を 0 に戻す」など）は数えない */
    fun newSections(newItems: Set<SettingKey>, devMode: Boolean): Set<SettingsSectionId> =
        SettingsOutline.SECTIONS.filter { s -> s.allItems.any { it in newItems && SettingsOutline.shownItem(it, devMode) } }.map { it.id }.toSet()

    // ---- 変えた項目（設定画面の「初期値から変えた」の印と同じ決まり）----

    /** 共通の値の項目と NavSettings の値 */
    private val COMMON_VALUES: Map<SettingKey, (NavSettings) -> Any?> = mapOf(
        SettingKey.MAX_GPS_ACC to { it.maxGpsAccM },
        SettingKey.NO_FIX_TIMEOUT to { it.noFixTimeoutSec },
        SettingKey.ALT_OFFSET to { it.altOffsetM },
        SettingKey.AGL_NEGATIVE to { it.aglNegative },
        SettingKey.WP_BUTTONS to { it.wpButtonsMax },
        SettingKey.HUD_WP_COUNT to { it.hudWpCount },
        SettingKey.UI_COLOR to { it.uiTheme },
        SettingKey.MAP_COLOR to { it.mapTheme },
        SettingKey.OWNSHIP_POSITION to { it.ownshipPosition },
        SettingKey.PAN_RETURN to { it.panReturnSec },
        SettingKey.KEEP_SCREEN_ON to { it.keepScreenOn },
        SettingKey.BASE_MAP to { it.baseMap },
        SettingKey.LANDMARK_BRIGHTNESS to { it.landmarkBrightness },
        SettingKey.MAP_LINE_WIDTH to { it.mapLineWidth },
        SettingKey.MAP_LINE_BRIGHTNESS to { it.mapLineBrightness },
        SettingKey.BUTTON_OPACITY to { it.buttonOpacityPct },
        SettingKey.NUMBERS_OPACITY to { it.numbersOpacityPct },
        SettingKey.ALT_FILL to { it.altFillPct },
        SettingKey.ALT_LABEL_SIZE to { it.altLabelPct },
        SettingKey.ALT_MARK_SIZE to { it.altMarkPct },
        SettingKey.TRACK_COLOR to { it.trackColor },
        SettingKey.TRACK_BRIGHTNESS to { it.trackBrightnessPct },
        SettingKey.RING_LABEL_SIZE to { it.ringLabelScalePct },
        SettingKey.RING_BRIGHTNESS to { it.ringBrightnessPct },
    )

    /** プリセットの値の項目と PresetFields の名前（地図・ランドマークの表は行のどれか、予測の距離環の枠は ON / OFF か分） */
    val PRESET_FIELDS: Map<SettingKey, List<String>> by lazy {
        val names = PresetFields.ALL.map { it.first }
        mapOf(
            SettingKey.HEADING_METHOD to listOf("headingMethod"),
            SettingKey.HOLD_ENTER to listOf("holdEnterKmh"),
            SettingKey.HOLD_EXIT to listOf("holdExitKmh"),
            SettingKey.MAX_GPS_BEARING_ACC to listOf("maxBearingAccDeg"),
            SettingKey.TRACK_DISTANCE to listOf("trackDistanceM"),
            SettingKey.PREDICT_LINE to listOf("predictLine"),
            SettingKey.PREDICT_RESPONSE to listOf("predictResponse"),
            SettingKey.PREDICT_TURN_SMOOTH to listOf("predictTurnSmoothSec"),
            SettingKey.PREDICT_TURN_DECAY to listOf("predictTurnDecaySec"),
            SettingKey.PREDICT_AHEAD to listOf("predictLengthSec"),
            SettingKey.PREDICT_RINGS to listOf("predictRings"),
            SettingKey.PREDICT_KEEP_RING to listOf("predictKeepRing"),
            SettingKey.PREDICT_RING_STYLE to listOf("predictRingStyle"),
            SettingKey.PREDICT_TEXT_SIZE to listOf("predictTextPct"),
            SettingKey.WP_RING to listOf("wpRing"),
            SettingKey.ALT_TAPE to listOf("altTape"),
            SettingKey.ALT_TAPE_TAPE to listOf("altTapeTape"),
            SettingKey.ALT_TAPE_VS_BAR to listOf("altTapeVsBar"),
            SettingKey.ALT_TAPE_ARROW to listOf("altTapeArrow"),
            SettingKey.ALT_TAPE_WP to listOf("altTapeWp"),
            SettingKey.ALT_TAPE_GROUND to listOf("altTapeGround"),
            SettingKey.ALT_TAPE_SEA to listOf("altTapeSea"),
            SettingKey.ALT_TAPE_WARN to listOf("altTapeWarn"),
            SettingKey.ALT_TAPE_SCALE to listOf("altTapeAuto"),
            SettingKey.ALT_TAPE_MIN_SPAN to listOf("altTapeMinSpanM"),
            SettingKey.ALT_TAPE_AUTO_SEC to listOf("altTapeAutoSec"),
            SettingKey.ALT_TAPE_SPAN to listOf("altTapeSpanM"),
            SettingKey.ALT_TAPE_ARROW_SEC to listOf("altTapeArrowSec"),
            SettingKey.ALT_TAPE_VS_FULL to listOf("altTapeVsFullMps"),
            SettingKey.ALT_TAPE_WARN_M to listOf("altTapeWarnM"),
            SettingKey.TRACK_STEP to listOf("trackStepM"),
            SettingKey.TRACK_SMOOTH to listOf("trackSmoothM"),
            SettingKey.ARRIVAL_RADIUS to listOf("reachRadiusM"),
            SettingKey.SIDE_PASS to listOf("sidePass"),
            SettingKey.SIDE_PASS_MAX to listOf("sidePassMaxM"),
            SettingKey.SIDE_PASS_DEPART to listOf("sidePassDepartM"),
            SettingKey.SIDE_PASS_MIN_SPEED to listOf("sidePassMinKmh"),
            SettingKey.PASS_DETECTION to listOf("passDetection"),
            SettingKey.PASS_MAX to listOf("passMaxApproachM"),
            SettingKey.PASS_DEPART to listOf("passDepartM"),
            SettingKey.PASS_HOLD to listOf("passHoldSec"),
            SettingKey.RANGE_STEPS to listOf("rangeStepsKm"),
            SettingKey.INITIAL_RANGE to listOf("initialRangeKm"),
            SettingKey.AUTO_ON_START to listOf("autoRange"),
            SettingKey.AUTO_MIN to listOf("autoMinRangeKm"),
            SettingKey.AUTO_MAX to listOf("autoMaxRangeKm"),
            SettingKey.ZOOM_IN_DELAY to listOf("autoRangeZoomInDelaySec"),
            SettingKey.HOLD_AFTER_WP to listOf("autoHoldAfterWpSec"),
            SettingKey.ZOOM_IN_RATIO to listOf("autoZoomInDistRatio"),
            SettingKey.PROFILE to listOf("profileSize"),
            SettingKey.GS_AVERAGE to listOf("gsAverageSec"),
            SettingKey.ETA_AVERAGE to listOf("etaAverageSec"),
            SettingKey.ETA_FACTOR to listOf("etaFactor"),
            SettingKey.MAP_TABLE to names.filter { it.startsWith("mapItems.") },
            SettingKey.LANDMARK_TABLE to names.filter { it.startsWith("landmarks.") },
        ) + SettingsOutline.PREDICT_RING_SLOT_ITEMS.mapIndexed { i, k -> k to listOf("predictRing${i + 1}On", "predictRing${i + 1}Min") }
    }

    /** 「変えた項目」で見る項目（値のある項目の全部。囲み・設定ファイル・権限・情報・開発用のボタンと表示は入らない） */
    val VALUE_ITEMS: Set<SettingKey> by lazy { COMMON_VALUES.keys + PRESET_FIELDS.keys + SettingKey.APP_LANGUAGE + SettingKey.DEV_MODE }

    private val PRESET_GETTERS: Map<String, (ReachProfile) -> Any?> by lazy { PresetFields.ALL.toMap() }

    /**
     * 今の設定で初期値から変えている項目（共通の値はアプリの初期値、プリセットの値は今のプリセットの元の初期値と比べる。
     * 表示言語は「端末に合わせる」、開発者モードは OFF が初期値）。進み具合の係数は選べる値に直して比べる（設定画面と同じ）
     */
    fun changedItems(s: NavSettings, language: LanguageMode, devMode: Boolean): Set<SettingKey> {
        val common = NavSettings()
        // 今の値（画面の印と同じく、選んでいるプリセットの今の値）
        val now = s.reachProfile
        val def = s.defaultProfileOf(s.travelMode)
        val out = mutableSetOf<SettingKey>()
        for ((k, get) in COMMON_VALUES) if (get(s) != get(common)) out += k
        for ((k, fields) in PRESET_FIELDS) {
            val changed = when (k) {
                SettingKey.ETA_FACTOR -> NavSettings.etaFactorChoice(now.etaFactor) != NavSettings.etaFactorChoice(def.etaFactor)
                SettingKey.ZOOM_IN_RATIO -> abs(now.autoZoomInDistRatio - def.autoZoomInDistRatio) > 1e-9
                else -> fields.any { name ->
                    val get = PRESET_GETTERS.getValue(name)
                    get(now) != get(def)
                }
            }
            if (changed) out += k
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

    /** 囲みの中で出す項目か（欄を選んでいるときは全部） */
    fun innerShown(k: SettingKey): Boolean = view is SettingsView.Section || k in shown
}
