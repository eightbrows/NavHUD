package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.AltTape
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.PredictRings
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.sound.WpSoundSilence
import io.github.eightbrows.navhud.core.sound.WpSoundSlot
import kotlin.math.abs

/**
 * 設定の表。設定の値 1 つを 1 行に書く: 保存の名前・設定画面の項目・値の取り方と入れ方・読み方・書き方・
 * 絞り込みのタグ・入った版（NEW の印）。保存の読み書き（SettingsCodec）・変えた所の数（PresetFields）・絞り込みと変えた印（SettingsFilter）・
 * 設定ファイルの違いの画面の項目名（ui の SettingsFilesUi）は、この表から作る。Android に依存しない。
 *
 * 設定を 1 つ足すときは: 値（NavSettings か PresetValues に初期値つきで）・この表の 1 行・設定画面の項目（SettingKey と SettingsOutline の欄、
 * ui の SettingsItems の部品と SettingTitles の名前）・文字（strings.xml）。
 *
 * 表に入れないもの（それぞれの所に書く）:
 * - 地図の項目の表・ランドマークの表（mapItems・landmarkItems）: 保存は 1 つの名前に、初期値と違う行だけを「名前:縮尺」でつなぐので、
 *   1 つの値 = 1 つの名前の形にならない。読み書きは SettingsCodec、変えた所の数は PresetFields（行ごと）
 * - 移動のプリセットの選択（travelMode）・カスタムの元（customN.base）・コピーしたか（customN.copied）: 値ではなくプリセットの組み立て
 * - 方位を止める / 戻す速度の 2 つの組み合わせ（戻す速度は止める速度より 2 km/h 以上大きい）: 行は表にあり、2 つを読んだあとに直す（SettingsCodec.readPreset）
 * - 前の版の名前の読み替え（colorTheme・距離環の明るさの段・前の形の全体の値など）: 読み方の中と SettingsCodec に書く
 * - 設定の値でない項目（表示言語・開発者モード・ボタン・表示）の NEW の印: SettingsFilter.OTHER_INTRODUCED
 */
class SettingField<S, T>(
    /** 保存の名前（プリセットの値は頭の car. などを付けない。前の版の保存を読むので変えない） */
    val name: String,
    /** 設定画面の項目（null は設定画面にない値: 表示モード） */
    val key: SettingKey?,
    private val get: (S) -> T,
    private val set: (S, T) -> S,
    /** 読み方（k は頭を付けた保存の名前、def は保存がない・読めない・範囲の外のときの値） */
    private val read: SettingsReader.(k: String, def: T) -> T,
    /** 書き方（保存の文字） */
    private val write: (T) -> String = { it.toString() },
    /** 絞り込みのタグ */
    val tags: Set<SettingsTag> = emptySet(),
    /** 入った版（NEW の印。20261212-R05 より後に入った項目だけ） */
    val since: String? = null,
    /** 設定画面の「初期値から変えた」の比べ方（null は ==。変えた所の数は == で数える） */
    private val sameOnScreen: ((T, T) -> Boolean)? = null,
) {
    /** 値 */
    fun valueOf(s: S): Any? = get(s)

    /** 保存の文字 */
    fun encode(s: S): String = write(get(s))

    /** 保存の文字を読んで s に入れる（保存がない・読めないときは def の値） */
    fun readInto(r: SettingsReader, k: String, s: S, def: S): S = set(s, r.read(k, get(def)))

    /** 設定画面の「初期値から変えた」で同じとみなすか */
    fun sameForScreen(a: S, b: S): Boolean = sameOnScreen?.invoke(get(a), get(b)) ?: (get(a) == get(b))
}

/** 保存の文字のマップを読む道具（読めない値は def） */
class SettingsReader(private val m: Map<String, String?>) {
    fun str(k: String) = m[k]?.trim()
    fun f(k: String, def: Float) = str(k)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: def
    fun dbl(k: String, def: Double) = str(k)?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: def
    fun int(k: String, def: Int) = str(k)?.toIntOrNull() ?: def
    fun bool(k: String, def: Boolean) = str(k)?.toBooleanStrictOrNull() ?: def
    fun <E : Enum<E>> enum(k: String, values: Array<E>, def: E) = values.firstOrNull { it.name == str(k) } ?: def
    fun <K> table(k: String, key: (String) -> K?): Map<K, MapRange> = str(k)?.split(',')?.mapNotNull { e ->
        val (n, v) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        val item = key(n.trim()) ?: return@mapNotNull null
        val range = MapRange.fromSavedName(v.trim()) ?: return@mapNotNull null
        item to range
    }.orEmpty().toMap()

    /** 選べる値（choices）にあればその値、なければ def */
    fun <T> pick(v: T, choices: Iterable<T>, def: T): T = if (v in choices) v else def
}

/** 範囲内ならその値、範囲外なら def */
internal fun <T : Comparable<T>> T.inOr(range: ClosedRange<T>, def: T): T = if (this in range) this else def

object SettingsTable {

    private val LOOK = setOf(SettingsTag.LOOK)
    private val WP = setOf(SettingsTag.WP)
    private val ALT = setOf(SettingsTag.ALT)
    private val PREDICT = setOf(SettingsTag.PREDICT)

    /** 20261216-D03 に入った設定（裏に回ったあとも位置を取る時間・通った跡の色） */
    private const val SINCE_D03 = "20261216-D03"

    /** 20261216-D04 に入った設定（読み込んだ軌跡の太さ・通った跡の太さ） */
    private const val SINCE_D04 = "20261216-D04"

    /** 20261217-D01 に入った設定（速いときに自動縮尺の広域の上限を広域側にする: 広域を広げる速さ・広げるまでの時間） */
    private const val SINCE_1217_D01 = "20261217-D01"

    /** 20261218-D01 に入った設定（同じく、広げる段数・戻すまでの時間） */
    private const val SINCE_1218_D01 = "20261218-D01"

    /** 20261219-D01 に入った設定（巡航時の広域拡張の ON / OFF・コマ送りに入る長押しの時間・コマ送りの秒数） */
    private const val SINCE_1219_D01 = "20261219-D01"

    /** 20261223-D03 に入った設定（止めた後も点けておく時間） */
    private const val SINCE_1223_D03 = "20261223-D03"

    /** 20261223-D05 に入った設定（画面の明るさ 1・2） */
    private const val SINCE_1223_D05 = "20261223-D05"

    /** 20261223-D06 に入った設定（WP の音） */
    private const val SINCE_1223_D06 = "20261223-D06"

    /** 20261223-D08 に入った設定（WP の音の無音の調整） */
    private const val SINCE_1223_D08 = "20261223-D08"

    // ---- 行を作る道具（値の形ごと）----

    private fun <S, E : Enum<E>> enumRow(
        name: String, key: SettingKey?, values: Array<E>, get: (S) -> E, set: (S, E) -> S, tags: Set<SettingsTag> = emptySet(),
    ) = SettingField(name, key, get, set, read = { k, d -> enum(k, values, d) }, write = { it.name }, tags = tags)

    private fun <S> boolRow(name: String, key: SettingKey?, get: (S) -> Boolean, set: (S, Boolean) -> S, tags: Set<SettingsTag> = emptySet()) =
        SettingField(name, key, get, set, read = { k, d -> bool(k, d) }, tags = tags)

    /** 選べる値の % を、いちばん近い値（真ん中なら大きい方）に読む（20〜100 の外は初期値。NavSettings.readPct） */
    private fun pctRow(
        name: String, key: SettingKey, get: (NavSettings) -> Int, set: (NavSettings, Int) -> NavSettings, tags: Set<SettingsTag> = LOOK, since: String? = null,
    ) = SettingField(name, key, get, set, read = { k, d -> str(k)?.toIntOrNull()?.let(NavSettings::readPct) ?: d }, tags = tags, since = since)

    /** 画面の明るさ 1・2 [%]（0 は端末に合わせる。選べる値のほかは初期値） */
    private fun brightnessRow(name: String, key: SettingKey, get: (NavSettings) -> Int, set: (NavSettings, Int) -> NavSettings) =
        SettingField(
            name, key, get, set, read = { k, d -> pick(int(k, d), NavSettings.SCREEN_BRIGHTNESS_CHOICES_PCT, d) }, tags = LOOK, since = SINCE_1223_D05,
        )

    /** WP の音の ON / OFF */
    private fun soundRow(name: String, key: SettingKey, get: (NavSettings) -> Boolean, set: (NavSettings, Boolean) -> NavSettings) =
        SettingField(name, key, get, set, read = { k, d -> bool(k, d) }, tags = WP, since = SINCE_1223_D06)

    /** WP の音の枠 i（1〜）。1 つの枠を「ON:1000:VOICE_1000」の形で書くので、保存に残るのは変えた枠だけ */
    private fun soundSlotRow(i: Int) = SettingField<NavSettings, WpSoundSlot>(
        "$SOUND_SLOT_PREFIX$i", SettingsOutline.SOUND_SLOT_ITEMS[i - 1], { it.wpSoundSlots[i - 1] },
        { s, v -> s.copy(wpSoundSlots = s.wpSoundSlots.mapIndexed { j, slot -> if (j == i - 1) v else slot }) },
        read = { k, d -> WpSoundSlot.decode(str(k)) ?: d }, write = { it.encode() }, tags = WP, since = SINCE_1223_D06,
    )

    /** WP の音の無音の長さ [ms]（選べる値のほかは初期値） */
    private fun soundSilenceRow(name: String, key: SettingKey, get: (NavSettings) -> Int, set: (NavSettings, Int) -> NavSettings) =
        SettingField(name, key, get, set, read = { k, d -> pick(int(k, d), WpSoundSilence.CHOICES_MS, d) }, tags = WP, since = SINCE_1223_D08)

    /** WP の音の枠の保存の名前の頭（うしろに枠の番号。違いの画面が値の書き方を決めるのにも使う）。前の名前は SettingsCodec.OLD_SOUND_SLOT_KEYS */
    const val SOUND_SLOT_PREFIX = "wpSoundRow"

    /** 地図の線・ランドマークの段（1〜6。外は初期値） */
    private fun levelRow(name: String, key: SettingKey, get: (NavSettings) -> Int, set: (NavSettings, Int) -> NavSettings) =
        SettingField(name, key, get, set, read = { k, d -> int(k, d).takeIf { it in NavSettings.MAP_LINE_LEVELS } ?: d }, tags = LOOK)

    /** 高度の表示の部品（AltTapeConfig の 1 つ） */
    private fun altBool(name: String, key: SettingKey, get: (AltTapeConfig) -> Boolean, set: (AltTapeConfig, Boolean) -> AltTapeConfig, tags: Set<SettingsTag> = ALT) =
        boolRow<PresetValues>(name, key, { get(it.altTape) }, { p, v -> p.copy(altTape = set(p.altTape, v)) }, tags)

    private fun altInt(name: String, key: SettingKey, choices: List<Int>, get: (AltTapeConfig) -> Int, set: (AltTapeConfig, Int) -> AltTapeConfig) =
        SettingField<PresetValues, Int>(
            name, key, { get(it.altTape) }, { p, v -> p.copy(altTape = set(p.altTape, v)) }, read = { k, d -> pick(int(k, d), choices, d) }, tags = ALT,
        )

    /** 広げるまでの時間・戻すまでの時間（5〜60 秒の 5 秒刻み。ほかの値は初期値） */
    private fun widenSecRow(name: String, key: SettingKey, get: (PresetValues) -> Int, set: (PresetValues, Int) -> PresetValues, since: String) =
        SettingField(
            name, key, get, set,
            read = { k, d -> int(k, d).takeIf { it in NavSettings.AUTO_WIDEN_SEC_RANGE && it % NavSettings.AUTO_WIDEN_SEC_STEP == 0 } ?: d }, since = since,
        )

    /** 予測の距離環の枠 i（1〜）の ON / OFF と分（枠がないプリセットは null で、読まない） */
    private fun slotRows(i: Int): List<SettingField<PresetValues, *>> {
        val key = SettingsOutline.PREDICT_RING_SLOT_ITEMS[i - 1]
        return listOf(
            SettingField<PresetValues, Boolean?>(
                "predictRing${i}On", key, { it.predictRingSlots.getOrNull(i - 1)?.on },
                { p, v -> if (v == null) p else p.copy(predictRingSlots = p.predictRingSlots.mapIndexed { j, r -> if (j == i - 1) r.copy(on = v) else r }) },
                read = { k, d -> d?.let { bool(k, it) } }, tags = PREDICT,
            ),
            SettingField<PresetValues, Int?>(
                "predictRing${i}Min", key, { it.predictRingSlots.getOrNull(i - 1)?.min },
                { p, v -> if (v == null) p else p.copy(predictRingSlots = p.predictRingSlots.mapIndexed { j, r -> if (j == i - 1) r.copy(min = v) else r }) },
                read = { k, d -> d?.let { pick(int(k, it), PredictRings.MIN_CHOICES, it) } }, tags = PREDICT,
            ),
        )
    }

    /**
     * 共通の値（並びは保存・違いの画面の順）。
     */
    val COMMON: List<SettingField<NavSettings, *>> = listOf(
        // 選べる値にない数は、一番近い値に読み替える（数でなければ初期値）
        SettingField<NavSettings, Float>(
            "maxGpsAccM", SettingKey.MAX_GPS_ACC, { it.maxGpsAccM }, { s, v -> s.copy(maxGpsAccM = v) },
            read = { k, d -> NavSettings.nearestFloat(NavSettings.MAX_GPS_ACC_CHOICES_M, f(k, d)) },
        ),
        SettingField<NavSettings, Int>(
            "noFixTimeoutSec", SettingKey.NO_FIX_TIMEOUT, { it.noFixTimeoutSec }, { s, v -> s.copy(noFixTimeoutSec = v) },
            read = { k, d -> NavSettings.nearestInt(NavSettings.NO_FIX_TIMEOUT_CHOICES_SEC, int(k, d)) },
        ),
        // 画面を離れた後の位置取得の秒数: 選べる値（0 / 300 / 600 / 1800 / -1 の無制限）はそのまま、
        // なくした 1 分・2 分（60 / 120）は 5 分、ほかは初期値
        SettingField<NavSettings, Int>(
            "backgroundGpsSec", SettingKey.BACKGROUND_GPS, { it.backgroundGpsSec }, { s, v -> s.copy(backgroundGpsSec = v) },
            read = { k, d -> NavSettings.readBackgroundGpsSec(str(k)?.toIntOrNull(), d) }, since = SINCE_D03,
        ),
        SettingField<NavSettings, Double>(
            "altOffsetM", SettingKey.ALT_OFFSET, { it.altOffsetM }, { s, v -> s.copy(altOffsetM = v) },
            read = { k, d -> dbl(k, d).inOr(NavSettings.ALT_OFFSET_M_RANGE, d) }, tags = ALT,
        ),
        // 地上高の負の値: 保存がない（前の版）・読めない名前なら初期値の ZERO（0 にする）
        enumRow("aglNegative", SettingKey.AGL_NEGATIVE, AglNegative.entries.toTypedArray(), { it.aglNegative }, { s, v -> s.copy(aglNegative = v) }, ALT),
        // 表示モード（設定画面にはない。地図のボタンで切り替える）
        enumRow("displayMode", null, DisplayMode.entries.toTypedArray(), { it.displayMode }, { s, v -> s.copy(displayMode = v) }),
        SettingField<NavSettings, Int>(
            "wpButtonsMax", SettingKey.WP_BUTTONS, { it.wpButtonsMax }, { s, v -> s.copy(wpButtonsMax = v) },
            read = { k, d -> int(k, d).coerceIn(NavSettings.WP_BUTTONS_MAX_RANGE) }, tags = WP,
        ),
        SettingField<NavSettings, Int>(
            "hudWpCount", SettingKey.HUD_WP_COUNT, { it.hudWpCount }, { s, v -> s.copy(hudWpCount = v) },
            read = { k, d -> int(k, d).coerceIn(NavSettings.HUD_WP_COUNT_RANGE) }, tags = WP,
        ),
        // 色: 古い版の「色テーマ」（1つ。colorTheme）が保存されていれば、UI・地図の両方の初期値として引き継ぐ
        SettingField<NavSettings, ColorTheme>(
            "uiTheme", SettingKey.UI_COLOR, { it.uiTheme }, { s, v -> s.copy(uiTheme = v) },
            read = { k, d -> enum(k, ColorTheme.entries.toTypedArray(), enum(OLD_KEY_COLOR_THEME, ColorTheme.entries.toTypedArray(), d)) },
            write = { it.name }, tags = LOOK,
        ),
        SettingField<NavSettings, ColorTheme>(
            "mapTheme", SettingKey.MAP_COLOR, { it.mapTheme }, { s, v -> s.copy(mapTheme = v) },
            read = { k, d -> enum(k, ColorTheme.entries.toTypedArray(), enum(OLD_KEY_COLOR_THEME, ColorTheme.entries.toTypedArray(), d)) },
            write = { it.name }, tags = LOOK,
        ),
        enumRow("ownshipPosition", SettingKey.OWNSHIP_POSITION, OwnshipPosition.entries.toTypedArray(), { it.ownshipPosition }, { s, v -> s.copy(ownshipPosition = v) }),
        SettingField<NavSettings, Int>(
            "panReturnSec", SettingKey.PAN_RETURN, { it.panReturnSec }, { s, v -> s.copy(panReturnSec = v) },
            read = { k, d -> int(k, d).coerceIn(NavSettings.PAN_RETURN_SEC_RANGE) },
        ),
        boolRow("keepScreenOn", SettingKey.KEEP_SCREEN_ON, { it.keepScreenOn }, { s, v -> s.copy(keepScreenOn = v) }),
        SettingField<NavSettings, Int>(
            "keepScreenAfterMin", SettingKey.KEEP_SCREEN_AFTER, { it.keepScreenAfterMin }, { s, v -> s.copy(keepScreenAfterMin = v) },
            read = { k, d -> pick(int(k, d), NavSettings.KEEP_SCREEN_AFTER_CHOICES_MIN, d) }, since = SINCE_1223_D03,
        ),
        brightnessRow("screenBrightness1Pct", SettingKey.SCREEN_BRIGHTNESS_1, { it.screenBrightness1Pct }, { s, v -> s.copy(screenBrightness1Pct = v) }),
        brightnessRow("screenBrightness2Pct", SettingKey.SCREEN_BRIGHTNESS_2, { it.screenBrightness2Pct }, { s, v -> s.copy(screenBrightness2Pct = v) }),
        boolRow("baseMap", SettingKey.BASE_MAP, { it.baseMap }, { s, v -> s.copy(baseMap = v) }),
        levelRow("landmarkBrightnessLevel", SettingKey.LANDMARK_BRIGHTNESS, { it.landmarkBrightness }, { s, v -> s.copy(landmarkBrightness = v) }),
        // 線の太さ・明るさの段（1〜6）。前の mapLineWidth・mapLineBrightness は 3 段のころの値なので読まない（名前を変えてある）
        levelRow("mapLineWidthLevel", SettingKey.MAP_LINE_WIDTH, { it.mapLineWidth }, { s, v -> s.copy(mapLineWidth = v) }),
        levelRow("mapLineBrightnessLevel", SettingKey.MAP_LINE_BRIGHTNESS, { it.mapLineBrightness }, { s, v -> s.copy(mapLineBrightness = v) }),
        // 不透明度: 選べる値は 20 / 40 / 60 / 80 / 100。前の値（20〜100）は一番近い値（真ん中なら大きい方）に読む
        pctRow("buttonOpacityPct", SettingKey.BUTTON_OPACITY, { it.buttonOpacityPct }, { s, v -> s.copy(buttonOpacityPct = v) }),
        pctRow("numbersOpacityPct", SettingKey.NUMBERS_OPACITY, { it.numbersOpacityPct }, { s, v -> s.copy(numbersOpacityPct = v) }),
        // 高度のテープの塗りの濃さ [%]
        pctRow("altFillPct", SettingKey.ALT_FILL, { it.altFillPct }, { s, v -> s.copy(altFillPct = v) }, LOOK + ALT, since = "20261212-D07"),
        // 高度のテープの目盛り・印の文字の大きさ [%]
        SettingField<NavSettings, Int>(
            "altLabelPct", SettingKey.ALT_LABEL_SIZE, { it.altLabelPct }, { s, v -> s.copy(altLabelPct = v) },
            read = { k, d -> pick(int(k, d), NavSettings.ALT_TEXT_CHOICES_PCT, d) }, tags = LOOK + ALT, since = "20261212-D10",
        ),
        SettingField<NavSettings, Int>(
            "altMarkPct", SettingKey.ALT_MARK_SIZE, { it.altMarkPct }, { s, v -> s.copy(altMarkPct = v) },
            read = { k, d -> pick(int(k, d), NavSettings.ALT_TEXT_CHOICES_PCT, d) }, tags = LOOK + ALT, since = "20261212-D10",
        ),
        // 軌跡の欄の共通の値（保存の名前は変えない）。
        // 色は 2 つとも同じ一覧（TrackColor）。保存がない（前の版）・読めない名前なら初期値
        enumRow("trackColor", SettingKey.TRACK_COLOR, TrackColor.entries.toTypedArray(), { it.trackColor }, { s, v -> s.copy(trackColor = v) }, LOOK),
        pctRow("trackBrightnessPct", SettingKey.TRACK_BRIGHTNESS, { it.trackBrightnessPct }, { s, v -> s.copy(trackBrightnessPct = v) }),
        // 太さ: 保存がなければ前の「軌跡の線の太さ」（3 本に効いていた）を、読み込んだ軌跡と通った跡の両方に読む
        SettingField<NavSettings, Int>(
            "trackLineWidthPct", SettingKey.TRACK_WIDTH, { it.trackWidthPct }, { s, v -> s.copy(trackWidthPct = v) },
            read = { k, d -> pick(int(k, int(OLD_KEY_TRACK_WIDTH, d)), NavSettings.TRACK_WIDTH_CHOICES_PCT, d) }, tags = LOOK, since = SINCE_D04,
        ),
        // 通った跡の色: 前の保存の CURRENT（今の色）は地図の色（薄い）に読む
        SettingField<NavSettings, TrackColor>(
            "trailColor", SettingKey.TRAIL_COLOR, { it.trailColor }, { s, v -> s.copy(trailColor = v) },
            read = { k, d -> if (str(k) == OLD_TRAIL_CURRENT) TrackColor.MAP else enum(k, TrackColor.entries.toTypedArray(), d) },
            write = { it.name }, tags = LOOK, since = SINCE_D03,
        ),
        SettingField<NavSettings, Int>(
            "trailWidthPct", SettingKey.TRAIL_WIDTH, { it.trailWidthPct }, { s, v -> s.copy(trailWidthPct = v) },
            read = { k, d -> pick(int(k, int(OLD_KEY_TRACK_WIDTH, d)), NavSettings.TRACK_WIDTH_CHOICES_PCT, d) }, tags = LOOK, since = SINCE_D04,
        ),
        // 再生の欄: シークバーのコマ送りに入る長押しの時間 [ms]・コマ送りの秒数（指を 8dp 動かすごと）
        SettingField<NavSettings, Int>(
            "seekStepPressMs", SettingKey.SEEK_STEP_PRESS, { it.seekStepPressMs }, { s, v -> s.copy(seekStepPressMs = v) },
            read = { k, d -> pick(int(k, d), NavSettings.SEEK_STEP_PRESS_CHOICES_MS, d) }, since = SINCE_1219_D01,
        ),
        SettingField<NavSettings, Int>(
            "seekStepSec", SettingKey.SEEK_STEP_SEC, { it.seekStepSec }, { s, v -> s.copy(seekStepSec = v) },
            read = { k, d -> pick(int(k, d), NavSettings.SEEK_STEP_CHOICES_SEC, d) }, since = SINCE_1219_D01,
        ),
        // 距離環の数字の大きさ: 選べる値（100〜200 の 25 刻み）にない数は一番近い段に読み替える（前の版の 250 は 200）
        SettingField<NavSettings, Int>(
            "ringLabelScalePct", SettingKey.RING_LABEL_SIZE, { it.ringLabelScalePct }, { s, v -> s.copy(ringLabelScalePct = v) },
            read = { k, d -> str(k)?.toIntOrNull()?.let(NavSettings::nearestRingLabelScalePct) ?: d }, tags = LOOK,
        ),
        // 距離環の明るさ [%]: 今の % → 前の段（ringLineBrightnessLevel）→ その前の段（ringBrightnessLevel）→ 初期値の順に探す
        SettingField<NavSettings, Int>(
            "ringLineBrightnessPct", SettingKey.RING_BRIGHTNESS, { it.ringBrightnessPct }, { s, v -> s.copy(ringBrightnessPct = v) },
            read = { k, d ->
                str(k)?.toIntOrNull()?.let(NavSettings::readPct)
                    ?: str("ringLineBrightnessLevel")?.toIntOrNull()?.let { NavSettings.ringBrightnessPctFromLevel(it, Tuning.RING_BRIGHTNESS_D02_FACTORS) }
                    ?: str("ringBrightnessLevel")?.toIntOrNull()?.let { NavSettings.ringBrightnessPctFromLevel(it, Tuning.RING_BRIGHTNESS_D01_FACTORS) }
                    ?: d
            },
            tags = LOOK,
        ),
        // 音の欄
        soundRow("wpSound", SettingKey.WP_SOUND, { it.wpSound }, { s, v -> s.copy(wpSound = v) }),
        SettingField<NavSettings, Int>(
            "wpSoundVolumePct", SettingKey.SOUND_VOLUME, { it.wpSoundVolumePct }, { s, v -> s.copy(wpSoundVolumePct = v) },
            read = { k, d -> pick(int(k, d), NavSettings.WP_SOUND_VOLUME_CHOICES_PCT, d) }, tags = WP, since = SINCE_1223_D06,
        ),
        soundRow("wpSoundDuck", SettingKey.SOUND_DUCK, { it.wpSoundDuck }, { s, v -> s.copy(wpSoundDuck = v) }),
        soundRow("wpSoundBackground", SettingKey.SOUND_BACKGROUND, { it.wpSoundBackground }, { s, v -> s.copy(wpSoundBackground = v) }),
    ) + SettingsOutline.SOUND_SLOT_ITEMS.indices.map { soundSlotRow(it + 1) } + listOf(
        soundSilenceRow("wpSoundLeadBluetoothMs", SettingKey.SOUND_LEAD_BLUETOOTH, { it.wpSoundLeadBluetoothMs }, { s, v -> s.copy(wpSoundLeadBluetoothMs = v) }),
        soundSilenceRow("wpSoundLeadSpeakerMs", SettingKey.SOUND_LEAD_SPEAKER, { it.wpSoundLeadSpeakerMs }, { s, v -> s.copy(wpSoundLeadSpeakerMs = v) }),
        soundSilenceRow("wpSoundTailMs", SettingKey.SOUND_TAIL, { it.wpSoundTailMs }, { s, v -> s.copy(wpSoundTailMs = v) }),
    )

    /**
     * プリセットの値（地図の項目の表・ランドマークの表のほか。並びは保存・違いの画面の順）。
     * 読めない・選べない・範囲の外の値は、そのプリセットの初期値（元の初期値）
     */
    val PRESET: List<SettingField<PresetValues, *>> = listOf(
        SettingField<PresetValues, Double>(
            "reachRadiusM", SettingKey.ARRIVAL_RADIUS, { it.reachRadiusM }, { p, v -> p.copy(reachRadiusM = v) },
            read = { k, d -> pick(dbl(k, d), NavSettings.REACH_RADIUS_CHOICES_M, d) }, tags = WP,
        ),
        boolRow("sidePass", SettingKey.SIDE_PASS, { it.sidePass }, { p, v -> p.copy(sidePass = v) }, WP),
        SettingField<PresetValues, Double>(
            "sidePassMaxM", SettingKey.SIDE_PASS_MAX, { it.sidePassMaxM }, { p, v -> p.copy(sidePassMaxM = v) },
            read = { k, d -> dbl(k, d).inOr(NavSettings.SIDE_PASS_MAX_M_RANGE, d) }, tags = WP,
        ),
        SettingField<PresetValues, Double>(
            "sidePassDepartM", SettingKey.SIDE_PASS_DEPART, { it.sidePassDepartM }, { p, v -> p.copy(sidePassDepartM = v) },
            read = { k, d -> dbl(k, d).inOr(NavSettings.SIDE_PASS_DEPART_M_RANGE, d) }, tags = WP,
        ),
        boolRow("passDetection", SettingKey.PASS_DETECTION, { it.passDetection }, { p, v -> p.copy(passDetection = v) }, WP),
        SettingField<PresetValues, Double>(
            "passMaxApproachM", SettingKey.PASS_MAX, { it.passMaxApproachM }, { p, v -> p.copy(passMaxApproachM = v) },
            read = { k, d -> dbl(k, d).inOr(NavSettings.PASS_MAX_APPROACH_M_RANGE, d) }, tags = WP,
        ),
        SettingField<PresetValues, Double>(
            "passDepartM", SettingKey.PASS_DEPART, { it.passDepartM }, { p, v -> p.copy(passDepartM = v) },
            read = { k, d -> dbl(k, d).inOr(NavSettings.PASS_DEPART_M_RANGE, d) }, tags = WP,
        ),
        SettingField<PresetValues, Int>(
            "passHoldSec", SettingKey.PASS_HOLD, { it.passHoldSec }, { p, v -> p.copy(passHoldSec = v) },
            read = { k, d -> int(k, d).inOr(NavSettings.PASS_HOLD_SEC_RANGE, d) }, tags = WP,
        ),
        SettingField<PresetValues, Int>(
            "sidePassMinKmh", SettingKey.SIDE_PASS_MIN_SPEED, { it.sidePassMinKmh }, { p, v -> p.copy(sidePassMinKmh = v) },
            read = { k, d -> int(k, d).inOr(NavSettings.SIDE_PASS_MIN_SPEED_KMH_RANGE, d) }, tags = WP,
        ),
        // 方位を止める / 戻す速度: 2 つを読んだあと、組み合わせを直す（SettingsCodec.readPreset。NavSettings.holdSpeedsKmh）
        SettingField<PresetValues, Int>(
            "holdEnterKmh", SettingKey.HOLD_ENTER, { it.holdEnterKmh }, { p, v -> p.copy(holdEnterKmh = v) }, read = { k, d -> int(k, d) },
        ),
        SettingField<PresetValues, Int>(
            "holdExitKmh", SettingKey.HOLD_EXIT, { it.holdExitKmh }, { p, v -> p.copy(holdExitKmh = v) }, read = { k, d -> int(k, d) },
        ),
        enumRow("headingMethod", SettingKey.HEADING_METHOD, HeadingMethod.entries.toTypedArray(), { it.headingMethod }, { p, v -> p.copy(headingMethod = v) }),
        SettingField<PresetValues, Float>(
            "maxBearingAccDeg", SettingKey.MAX_GPS_BEARING_ACC, { it.maxBearingAccDeg }, { p, v -> p.copy(maxBearingAccDeg = v) },
            read = { k, d -> f(k, d).inOr(NavSettings.MAX_GPS_BEARING_ACC_DEG_RANGE, d) },
        ),
        SettingField<PresetValues, Int>(
            "gsAverageSec", SettingKey.GS_AVERAGE, { it.gsAverageSec }, { p, v -> p.copy(gsAverageSec = v) },
            read = { k, d -> pick(int(k, d), NavSettings.GS_AVERAGE_CHOICES_SEC, d) },
        ),
        SettingField<PresetValues, Int>(
            "etaAverageSec", SettingKey.ETA_AVERAGE, { it.etaAverageSec }, { p, v -> p.copy(etaAverageSec = v) },
            read = { k, d -> pick(int(k, d), NavSettings.ETA_AVERAGE_CHOICES_SEC, d) }, tags = WP + PREDICT,
        ),
        // 進み具合の係数: 0.3〜1.0 の 0.05 刻みにない値はそのプリセットの初期値。設定画面は選べる値に直して比べる
        SettingField<PresetValues, Double>(
            "etaFactor", SettingKey.ETA_FACTOR, { it.etaFactor }, { p, v -> p.copy(etaFactor = v) },
            read = { k, d -> NavSettings.etaFactorChoice(dbl(k, d)) ?: d }, tags = WP + PREDICT,
            sameOnScreen = { a, b -> NavSettings.etaFactorChoice(a) == NavSettings.etaFactorChoice(b) },
        ),
        SettingField<PresetValues, Int>(
            "trackDistanceM", SettingKey.TRACK_DISTANCE, { it.trackDistanceM }, { p, v -> p.copy(trackDistanceM = v) },
            read = { k, d -> int(k, d).inOr(NavSettings.TRACK_DISTANCE_M_RANGE, d) },
        ),
        // 予測の距離環・画面に 1 本残す環・形と文字の大きさ
        boolRow("predictRings", SettingKey.PREDICT_RINGS, { it.predictRings }, { p, v -> p.copy(predictRings = v) }, PREDICT),
        boolRow("predictKeepRing", SettingKey.PREDICT_KEEP_RING, { it.predictKeepRing }, { p, v -> p.copy(predictKeepRing = v) }, PREDICT),
        enumRow(
            "predictRingStyle", SettingKey.PREDICT_RING_STYLE, PredictRingStyle.entries.toTypedArray(), { it.predictRingStyle },
            { p, v -> p.copy(predictRingStyle = v) }, PREDICT,
        ),
        SettingField<PresetValues, Int>(
            "predictTextPct", SettingKey.PREDICT_TEXT_SIZE, { it.predictTextPct }, { p, v -> p.copy(predictTextPct = v) },
            read = { k, d -> pick(int(k, d), NavSettings.PREDICT_TEXT_CHOICES_PCT, d) }, tags = LOOK + PREDICT,
        ),
        // WP の環: 保存がなければ前の 2 つ（次の WP の環・WP 中心の環）から移す（WpRingMode.fromOld）
        SettingField<PresetValues, WpRingMode>(
            "wpRing", SettingKey.WP_RING, { it.wpRing }, { p, v -> p.copy(wpRing = v) },
            read = { k, d ->
                val pre = k.removeSuffix("wpRing")
                if (str(k) != null) enum(k, WpRingMode.entries.toTypedArray(), d)
                else WpRingMode.fromOld(
                    str("$pre${SettingsCodec.OLD_FIELD_WP_RING}")?.toBooleanStrictOrNull(),
                    str("$pre${SettingsCodec.OLD_FIELD_WP_CENTER_RING}")?.toBooleanStrictOrNull(),
                ) ?: d
            },
            write = { it.name }, tags = WP,
        ),
        // 高度の表示: 全体・部品 7 つ・目盛り（自動 / 手動・最小の幅・自動の秒数・手動の幅）・矢印の秒数・振れ幅・警告の高さ
        altBool("altTape", SettingKey.ALT_TAPE, { it.on }, { c, v -> c.copy(on = v) }),
        altBool("altTapeTape", SettingKey.ALT_TAPE_TAPE, { it.tape }, { c, v -> c.copy(tape = v) }),
        altBool("altTapeVsBar", SettingKey.ALT_TAPE_VS_BAR, { it.vsBar }, { c, v -> c.copy(vsBar = v) }),
        altBool("altTapeArrow", SettingKey.ALT_TAPE_ARROW, { it.arrow }, { c, v -> c.copy(arrow = v) }),
        altBool("altTapeWp", SettingKey.ALT_TAPE_WP, { it.wpMark }, { c, v -> c.copy(wpMark = v) }, ALT + WP),
        altBool("altTapeGround", SettingKey.ALT_TAPE_GROUND, { it.ground }, { c, v -> c.copy(ground = v) }),
        altBool("altTapeSea", SettingKey.ALT_TAPE_SEA, { it.sea }, { c, v -> c.copy(sea = v) }),
        altBool("altTapeWarn", SettingKey.ALT_TAPE_WARN, { it.warn }, { c, v -> c.copy(warn = v) }),
        altBool("altTapeAuto", SettingKey.ALT_TAPE_SCALE, { it.auto }, { c, v -> c.copy(auto = v) }),
        altInt("altTapeMinSpanM", SettingKey.ALT_TAPE_MIN_SPAN, AltTape.SPAN_CHOICES_M, { it.minSpanM }, { c, v -> c.copy(minSpanM = v) }),
        altInt("altTapeAutoSec", SettingKey.ALT_TAPE_AUTO_SEC, AltTape.AUTO_SEC_CHOICES, { it.autoSec }, { c, v -> c.copy(autoSec = v) }),
        // 手動の幅は 10 m から（10 m より小さい値は 10 m として読む）
        SettingField<PresetValues, Int>(
            "altTapeSpanM", SettingKey.ALT_TAPE_SPAN, { it.altTape.spanM }, { p, v -> p.copy(altTape = p.altTape.copy(spanM = v)) },
            read = { k, d -> AltTape.readManualSpanM(int(k, d), d) }, tags = ALT,
        ),
        altInt("altTapeArrowSec", SettingKey.ALT_TAPE_ARROW_SEC, AltTape.ARROW_SEC_CHOICES, { it.arrowSec }, { c, v -> c.copy(arrowSec = v) }),
        SettingField<PresetValues, Double>(
            "altTapeVsFullMps", SettingKey.ALT_TAPE_VS_FULL, { it.altTape.vsFullMps }, { p, v -> p.copy(altTape = p.altTape.copy(vsFullMps = v)) },
            read = { k, d -> pick(dbl(k, d), AltTape.VS_FULL_CHOICES_MPS, d) }, tags = ALT,
        ),
        altInt("altTapeWarnM", SettingKey.ALT_TAPE_WARN_M, AltTape.WARN_CHOICES_M, { it.warnM }, { c, v -> c.copy(warnM = v) }),
    ) +
        // 予測の距離環の 10 本の枠: 枠ごとに ON / OFF と分
        (1..PredictRings.SLOTS).flatMap(::slotRows) +
        listOf(
            // 軌跡の点の間隔・なめらかさ
            SettingField<PresetValues, Int>(
                "trackStepM", SettingKey.TRACK_STEP, { it.trackStepM }, { p, v -> p.copy(trackStepM = v) },
                read = { k, d -> pick(int(k, d), NavSettings.TRACK_STEP_CHOICES_M, d) },
            ),
            SettingField<PresetValues, Int>(
                "trackSmoothM", SettingKey.TRACK_SMOOTH, { it.trackSmoothM }, { p, v -> p.copy(trackSmoothM = v) },
                read = { k, d -> pick(int(k, d), NavSettings.TRACK_SMOOTH_CHOICES_M, d) },
            ),
            // 使う縮尺: 段の一覧にある値だけ（重なりを除いて並べる）。1 つもなければ初期値
            SettingField<PresetValues, List<Double>>(
                "rangeStepsKm", SettingKey.RANGE_STEPS, { it.rangeStepsKm }, { p, v -> p.copy(rangeStepsKm = v) },
                read = { k, d ->
                    str(k)?.split(',')?.mapNotNull { it.trim().toDoubleOrNull() }?.filter { it in RangeAuto.ALL_STEPS_KM }?.distinct()?.sorted()
                        ?.takeIf { it.isNotEmpty() } ?: d
                },
                write = { it.joinToString(",") },
            ),
            // 起動時の縮尺: 段の一覧にない値は初期値（使う段にない段は、設定画面ではいちばん近い段に見える）
            SettingField<PresetValues, Double>(
                "initialRangeKm", SettingKey.INITIAL_RANGE, { it.initialRangeKm }, { p, v -> p.copy(initialRangeKm = v) },
                read = { k, d -> pick(dbl(k, d), RangeAuto.ALL_STEPS_KM, d) },
            ),
            boolRow("autoRange", SettingKey.AUTO_ON_START, { it.autoRange }, { p, v -> p.copy(autoRange = v) }),
            SettingField<PresetValues, Int>(
                "autoRangeZoomInDelaySec", SettingKey.ZOOM_IN_DELAY, { it.autoRangeZoomInDelaySec }, { p, v -> p.copy(autoRangeZoomInDelaySec = v) },
                read = { k, d -> int(k, d).inOr(NavSettings.AUTO_RANGE_ZOOM_IN_DELAY_SEC_RANGE, d) },
            ),
            // AUTO の詳細の限度・広域の限度: 段の一覧にない値は初期値（使う段への寄せは RangeAuto.limitsKm）
            SettingField<PresetValues, Double>(
                "autoMinRangeKm", SettingKey.AUTO_MIN, { it.autoMinRangeKm }, { p, v -> p.copy(autoMinRangeKm = v) },
                read = { k, d -> pick(dbl(k, d), RangeAuto.ALL_STEPS_KM, d) },
            ),
            SettingField<PresetValues, Double>(
                "autoMaxRangeKm", SettingKey.AUTO_MAX, { it.autoMaxRangeKm }, { p, v -> p.copy(autoMaxRangeKm = v) },
                read = { k, d -> pick(dbl(k, d), RangeAuto.ALL_STEPS_KM, d) },
            ),
            // 巡航時の広域拡張の ON / OFF: 保存がなければ、前の版の「広域を広げる速さ」が 0（OFF）なら OFF、ほかは初期値（ON）。
            // 速さの 0 は選べない値になったので、下の行で初期値の速さに読む
            SettingField<PresetValues, Boolean>(
                KEY_AUTO_WIDEN, SettingKey.AUTO_WIDEN, { it.autoWiden }, { p, v -> p.copy(autoWiden = v) },
                read = { k, d -> bool(k, d && !autoWidenSpeedOff(str(k.removeSuffix(KEY_AUTO_WIDEN) + KEY_AUTO_WIDEN_KMH))) }, since = SINCE_1219_D01,
            ),
            // 巡航時の広域拡張の値: 広域を広げる速さ・広げる段数（1〜3）・広げるまでの時間・
            // 戻すまでの時間（5〜60 秒の 5 秒刻み）。選べない値・保存にない値は、そのプリセットの初期値
            SettingField<PresetValues, Int>(
                KEY_AUTO_WIDEN_KMH, SettingKey.AUTO_WIDEN_SPEED, { it.autoWidenKmh }, { p, v -> p.copy(autoWidenKmh = v) },
                read = { k, d -> pick(int(k, d), NavSettings.AUTO_WIDEN_KMH_CHOICES, d) }, since = SINCE_1217_D01,
            ),
            SettingField<PresetValues, Int>(
                "autoWidenSteps", SettingKey.AUTO_WIDEN_STEPS, { it.autoWidenSteps }, { p, v -> p.copy(autoWidenSteps = v) },
                read = { k, d -> pick(int(k, d), NavSettings.AUTO_WIDEN_STEPS_CHOICES, d) }, since = SINCE_1218_D01,
            ),
            widenSecRow("autoWidenSec", SettingKey.AUTO_WIDEN_SEC, { it.autoWidenSec }, { p, v -> p.copy(autoWidenSec = v) }, SINCE_1217_D01),
            widenSecRow("autoWidenBackSec", SettingKey.AUTO_WIDEN_BACK_SEC, { it.autoWidenBackSec }, { p, v -> p.copy(autoWidenBackSec = v) }, SINCE_1218_D01),
            SettingField<PresetValues, Int>(
                "autoHoldAfterWpSec", SettingKey.HOLD_AFTER_WP, { it.autoHoldAfterWpSec }, { p, v -> p.copy(autoHoldAfterWpSec = v) },
                read = { k, d -> NavSettings.nearestInt(NavSettings.AUTO_HOLD_AFTER_WP_CHOICES_SEC, int(k, d)) }, tags = WP,
            ),
            // 倍率（前の版の autoZoomInDistRatio は 1 つ詳細側の段の R1 が基準で意味が違うので、別の名前）:
            // 1.0〜2.0 の 0.1 刻み。上限を超えていた値（前の版の 3.0 まで）は 2.0 として読む
            SettingField<PresetValues, Double>(
                KEY_ZOOM_IN_RATIO, SettingKey.ZOOM_IN_RATIO, { it.autoZoomInDistRatio }, { p, v -> p.copy(autoZoomInDistRatio = v) },
                read = { k, d -> NavSettings.nearestZoomInDistRatio(dbl(k, d)) },
                sameOnScreen = { a, b -> abs(a - b) <= 1e-9 },
            ),
        )

    /** AUTO で詳細へ切り替える距離の倍率（今の段の R1 が基準） */
    const val KEY_ZOOM_IN_RATIO = "autoZoomInR1Ratio"

    /** 巡航時の広域拡張の ON / OFF と、広域を広げる速さ */
    const val KEY_AUTO_WIDEN = "autoWiden"
    const val KEY_AUTO_WIDEN_KMH = "autoWidenKmh"

    /** 前の版の「広域を広げる速さ」の保存の文字が OFF（0）か。OFF なら、巡航時の広域拡張を OFF・速さを初期値に読む */
    fun autoWidenSpeedOff(saved: String?): Boolean = saved?.trim()?.toIntOrNull() == 0

    /** 古い版の「色テーマ」（1 つ）。UI・地図の色の初期値として引き継ぐ */
    const val OLD_KEY_COLOR_THEME = "colorTheme"

    /** 20261216-D03 の「軌跡の線の太さ」（3 本に効いていた）。読み込んだ軌跡と通った跡の太さの両方の初期値として読む */
    const val OLD_KEY_TRACK_WIDTH = "trackWidthPct"

    /** 20261216-D03 の通った跡の色の「今の色」の保存値（地図の色（薄い）= TrackColor.MAP に読む） */
    private const val OLD_TRAIL_CURRENT = "CURRENT"

    /** 保存の名前（頭なし）→ 行（共通の値とプリセットの値。違いの画面の項目名に使う） */
    val BY_NAME: Map<String, SettingField<*, *>> by lazy { (COMMON + PRESET).associateBy { it.name } }

    /** 絞り込みのタグごとの項目 */
    val TAG_ITEMS: Map<SettingsTag, Set<SettingKey>> by lazy {
        SettingsTag.entries.associateWith { t -> (COMMON + PRESET).filter { t in it.tags }.mapNotNull { it.key }.toSet() }
    }

    /** 項目が入った版（表の値のもの） */
    val INTRODUCED: Map<SettingKey, String> by lazy {
        (COMMON + PRESET).mapNotNull { f -> f.key?.let { k -> f.since?.let { k to it } } }.toMap()
    }
}
