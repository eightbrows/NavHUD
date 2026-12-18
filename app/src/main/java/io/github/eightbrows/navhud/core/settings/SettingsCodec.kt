package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRing
import io.github.eightbrows.navhud.core.nav.PredictRings

/**
 * NavSettings ⇔ 文字列のマップ（SharedPreferences に保存するため）。Android に依存しない。
 * 読めない値・ない値は初期値にする（アプリの更新で項目が増減しても落ちない）。
 *
 * 20261121-D03 から（保存の形 2）: 初期値から変えた所だけを保存する。
 * - 共通の値: アプリの初期値と違う所だけ（名前は前と同じ）
 * - 自動車・歩行: 「car.」「walk.」を頭に付けて、それぞれの初期値と違う所だけ
 * - カスタム1〜3: 「custom1.」などを頭に付けて、元（customN.base。自動車か歩行）・コピーしたか（customN.copied）と、元の初期値と違う所だけ
 * - 地図の項目の表・ランドマークの表は、初期値と違う行だけ（「名前:縮尺」をカンマでつなぐ）
 * - 保存の形（settingsFormat）と移動のプリセット（travelMode）はいつも書く
 * 変えていない項目は保存しないので、アプリの初期値が変わったら新しい初期値になる。
 *
 * 前の形（settingsFormat がない。20261121-D02 まで）は、前と同じに見えるように読み替える（decode の legacy）。
 */
object SettingsCodec {

    /** 保存の形（20261121-D03 から 2。前の版にはこの名前がない） */
    const val KEY_FORMAT = "settingsFormat"
    const val FORMAT = "2"

    /**
     * 予測の距離環の 10 本の枠の並びの印（20261217-D01）。保存・設定ファイルにいつも書く（"2" = 分の小さい順の新しい並び）。
     * これがない前の保存・設定ファイルは、20261216-D11 までの並び（PredictRings.OLD_ORDER_*）で 10 本の分と ON / OFF を組み立ててから、
     * ON の分だけを新しい初期値の 10 本に移して読む（PredictRings.fromOldOrder。20261218-D01 から。描く環の分は前と同じ）。
     * 保存し直すと、新しい初期値と違う枠だけを書く。印のある保存（20261217-D01 が書き直したものも）はそのまま読む。
     * 何も保存していない（新しく入れた端末）ときは新しい並び
     */
    const val KEY_RING_ORDER = "predictRingOrder"
    const val RING_ORDER = "2"

    /**
     * もう使わない保存の名前（読まない。保存のときに消す）。rateWindowSec: RATE の窓（20261104-D03 で RATE を V/S にして、設定をなくした）
     */
    val OBSOLETE_KEYS: Set<String> = setOf(
        "rateWindowSec",
        // 20261119-D03: 方位を止める / 戻す速度を到達判定のプリセットの値にした。前の全体の値は使わずに消す
        OLD_KEY_HOLD_ENTER, OLD_KEY_HOLD_EXIT,
        // 20261119-D02 の一度だけの移し替えの印（移し替えは 20261119-D03 で外した）
        "holdDefaultsMigrated",
        // 20261121-D01: コンパスを外したので、方位の求め方（HYBRID / GPS / COMPASS）は読まずに消す（方位の出し方は移動のプリセットの値）
        OLD_KEY_SOURCE_MODE,
        // 20261121-D01: 方位精度の上限を移動のプリセットの値にした。前の全体の値は読まずに消す（自動車は 20°）
        OLD_KEY_MAX_BEARING_ACC,
        // 20261212-D06: 設定「前回の WP リストを自動で開く」をなくした（起動のときはいつも前回の WP リストを開く）。読まずに消す
        OLD_KEY_AUTO_OPEN_LAST,
        // 20261216-D09: 標高プロファイルをなくした。前の形（20261121-D02 まで）の全体の値は読まずに消す
        OLD_FIELD_PROFILE_SIZE,
    )

    /** 20261212-D06 でなくした「前回の WP リストを自動で開く」。設定ファイルにあっても読めない項目には数えない（読み飛ばす） */
    const val OLD_KEY_AUTO_OPEN_LAST = "autoOpenLastList"

    /**
     * 20261216-D10 でなくした予測の線（プリセットの値）: オン / オフ・反応の速さ・曲がり方をならす時間・曲がりが弱まる時間・予測する秒数
     * （保存の名前は predictLengthSec）。保存・設定ファイルにあっても読まずに飛ばし、読めない項目にも数えない。端末の保存からは読み込みのときに消す
     */
    val OLD_PREDICT_LINE_FIELDS: Set<String> = setOf("predictLine", "predictResponse", "predictTurnSmoothSec", "predictTurnDecaySec", "predictLengthSec")

    /**
     * もう使わないプリセットの値の名前（頭 car. / walk. / custom1〜3. のあと。読まない。読み込みのときに消す）。
     * 20261208-D01: 平均した方位線を外したので、平均した方位線・平均する秒数を変えていた保存は捨てる（変えた所の数にも入らない）
     */
    val OBSOLETE_PRESET_FIELDS: Set<String> = setOf("avgHeadingLine", "avgHeadingSec", OLD_FIELD_WP_RING, OLD_FIELD_WP_CENTER_RING, OLD_FIELD_PROFILE_SIZE) + OLD_PREDICT_LINE_FIELDS

    /**
     * 20261211-D02 で WP の環（wpRing）にまとめた前の 2 つ（次の WP の環・WP 中心の環）。読み込みのときに wpRing へ移してから消す
     * （SettingsStore.load）。設定ファイルにあっても読めない項目には数えない
     */
    const val OLD_FIELD_WP_RING = "predictWpRing"
    const val OLD_FIELD_WP_CENTER_RING = "predictWpCenterRing"

    /**
     * 20261216-D09 でなくした標高プロファイルの大きさ（プリセットの値。前の形では全体の値）。保存・設定ファイルにあっても読まずに飛ばし、
     * 読めない項目にも数えない。端末の保存からは読み込みのときに消す（SettingsStore.load）
     */
    const val OLD_FIELD_PROFILE_SIZE = "profileSize"

    /** 読まずに消す保存の名前か（OBSOLETE_KEYS と、全部のプリセットの OBSOLETE_PRESET_FIELDS） */
    fun isObsoleteKey(k: String): Boolean =
        k in OBSOLETE_KEYS || PRESET_PREFIXES.any { pre -> k.startsWith(pre) && k.removePrefix(pre) in OBSOLETE_PRESET_FIELDS }

    /** プリセットの頭（カスタムは 1〜3） */
    private const val CAR = "car."
    private const val WALK = "walk."
    /** 航空機（20261212-D08） */
    private const val AIR = "air."
    private fun customPrefix(i: Int) = "custom${i + 1}."
    private val PRESET_PREFIXES = listOf(CAR, WALK, AIR) + (0..2).map(::customPrefix)

    // ---- 書く ----

    /** 共通の値（全部。並びは設定の表 SettingsTable.COMMON）。保存のときは初期値と違う所だけを書く */
    private fun encodeCommon(s: NavSettings): Map<String, String> = SettingsTable.COMMON.associate { it.name to it.encode(s) }

    /** プリセットの値（表のほかの全部。並びは設定の表 SettingsTable.PRESET）。名前は頭を付けずに */
    private fun encodePreset(p: PresetValues): Map<String, String> = SettingsTable.PRESET.associate { it.name to it.encode(p) }

    /** プリセットの値のうち、base（初期値）と違う所だけ（頭 pre を付けて） */
    private fun encodePresetDiff(pre: String, p: PresetValues, base: PresetValues): Map<String, String> {
        val now = encodePreset(p)
        val def = encodePreset(base)
        val out = now.filter { (k, v) -> def[k] != v }.mapKeys { pre + it.key }.toMutableMap()
        // 表: 初期値と違う行だけ（「名前:縮尺」をカンマでつなぐ。例 MOTORWAY:UPTO_50KM）
        val maps = MapItem.entries.filter { (p.mapItems[it] ?: MapRange.OFF) != (base.mapItems[it] ?: MapRange.OFF) }
        if (maps.isNotEmpty()) out[pre + KEY_MAP_ITEMS] = maps.joinToString(",") { "${it.name}:${(p.mapItems[it] ?: MapRange.OFF).name}" }
        val lms = LandmarkItem.entries.filter { (p.landmarks[it] ?: MapRange.OFF) != (base.landmarks[it] ?: MapRange.OFF) }
        if (lms.isNotEmpty()) out[pre + KEY_LANDMARK_ITEMS] = lms.joinToString(",") { "${it.name}:${(p.landmarks[it] ?: MapRange.OFF).name}" }
        return out
    }

    /**
     * 保存する文字のマップ（初期値から変えた所だけ。保存の形と移動のプリセットはいつも）。
     * @param d 比べる初期値（ふだんはアプリの初期値。テストで差し替える）
     */
    fun encode(s: NavSettings, d: SettingsDefaults = SettingsDefaults.CURRENT): Map<String, String> {
        val out = linkedMapOf(KEY_FORMAT to FORMAT, "travelMode" to s.travelMode.name, KEY_RING_ORDER to RING_ORDER)
        val defCommon = encodeCommon(d.common)
        encodeCommon(s).forEach { (k, v) -> if (defCommon[k] != v) out[k] = v }
        val st = s
        out += encodePresetDiff(CAR, st.carPreset, d.car)
        out += encodePresetDiff(WALK, st.walkPreset, d.walk)
        out += encodePresetDiff(AIR, st.airPreset, d.air)
        for (i in 0..2) {
            val base = st.customBase.getOrNull(i) ?: TravelMode.CAR
            val pre = customPrefix(i)
            out[pre + "base"] = base.name
            if (st.customCopied.getOrNull(i) == true) out[pre + "copied"] = "true"
            out += encodePresetDiff(pre, st.customPresets.getOrNull(i) ?: d.of(base), d.of(base))
        }
        return out
    }

    /**
     * 共通の値のうち、初期値 d.common から変えた所の保存の名前（帯の「共通 変えた所 3」。20261121-D04）。
     * 表示言語は NavSettings の外なので入らない
     */
    fun commonChanges(s: NavSettings, d: SettingsDefaults = SettingsDefaults.CURRENT): List<String> {
        val def = encodeCommon(d.common)
        return encodeCommon(s).filter { (k, v) -> def[k] != v }.keys.toList()
    }

    /**
     * この保存の名前が設定のものか（保存のときに、変えた所でなくなった名前を消すため。SettingsStore.save）。
     * 設定以外の名前（INPUT・スクロール位置・閉じた欄・前回の位置・表示言語）は false
     */
    fun isSettingsKey(k: String): Boolean =
        k in SETTINGS_KEYS || k in OBSOLETE_KEYS || PRESET_PREFIXES.any { k.startsWith(it) }

    // ---- 読む ----

    /** 設定の項目のキー（今の版と前の版の全体の名前）。前の版の設定かどうかの見分けと、保存のときの片付けに使う */
    private val SETTINGS_KEYS: Set<String> by lazy {
        encodeCommon(NavSettings()).keys + encodePreset(PresetValues.CAR).keys + KEY_MAP_ITEMS + KEY_LANDMARK_ITEMS +
            KEY_FORMAT + "travelMode" + KEY_RING_ORDER + SettingsTable.OLD_KEY_COLOR_THEME + SettingsTable.OLD_KEY_TRACK_WIDTH + OLD_KEY_ZOOM_IN_RATIO + OLD_KEY_HOLD_ENTER + OLD_KEY_HOLD_EXIT + OLD_KEY_SOURCE_MODE + OLD_KEY_MAX_BEARING_ACC +
            "landmarks" + "mapLineWidth" + "mapLineBrightness" + "ringBrightnessLevel" + "ringLineBrightnessLevel" + OLD_FIELD_PROFILE_SIZE
    }

    /** 20261119-D03 までの全体の方位を止める / 戻す速度（m/s）。読まない（前の版の設定かどうかの見分けにだけ使う） */
    private const val OLD_KEY_HOLD_ENTER = "holdEnterSpeedMps"
    private const val OLD_KEY_HOLD_EXIT = "holdExitSpeedMps"

    /** 20261119-D03 までの方位の求め方と、全体の方位精度の上限。読まない（前の版の設定かどうかの見分けにだけ使う） */
    private const val OLD_KEY_SOURCE_MODE = "sourceMode"
    private const val OLD_KEY_MAX_BEARING_ACC = "maxGpsBearingAccDeg"

    /** 前の版の倍率（1つ詳細側の段の R1 が基準）。意味が違うので読まない（初期値にする） */
    private const val OLD_KEY_ZOOM_IN_RATIO = "autoZoomInDistRatio"

    /** 地図の項目の表・ランドマークの表（20261022-D01 で項目を作り直し、ランドマークの名前を landmarkItems にした） */
    private const val KEY_MAP_ITEMS = "mapItems"
    private const val KEY_LANDMARK_ITEMS = "landmarkItems"

    /**
     * 20261121-D02 まで全体の値だった、縮尺・地図の表・ランドマークの表の名前（前の形の読み替えで全部のプリセットに入れる）。
     * 標高プロファイル（profileSize）も全体の値だったが、20261216-D09 でなくしたので読まない
     */
    private val LEGACY_GLOBAL_PROFILE_KEYS = setOf(
        "rangeStepsKm", "initialRangeKm", "autoRange", "autoRangeZoomInDelaySec", "autoMinRangeKm", "autoMaxRangeKm", "autoHoldAfterWpSec",
        SettingsTable.KEY_ZOOM_IN_RATIO, KEY_MAP_ITEMS, KEY_LANDMARK_ITEMS,
    )

    /**
     * 保存の文字のマップを読む。
     * @param d 比べる初期値（ふだんはアプリの初期値。テストで差し替えて、変えていない項目が新しい初期値になることを確かめる）
     */
    fun decode(m: Map<String, String?>, d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings = decode(m, d, reorder = true)

    /**
     * 予測の距離環の枠が前の並び（20261216-D11 まで）の保存か（20261217-D01）。並びの印がなく、保存の形 2 か、前の形の設定の名前があるとき。
     * 何も保存していない（新しく入れた端末）ときは false
     */
    fun oldRingOrder(m: Map<String, String?>): Boolean =
        m[KEY_RING_ORDER]?.trim() != RING_ORDER &&
            (m[KEY_FORMAT]?.trim() == FORMAT || m.keys.any { it in SETTINGS_KEYS || PRESET_PREFIXES.any { p -> it.startsWith(p) } })

    /** そのプリセットの元の、前の並びの 10 本（20261216-D11 までの初期値） */
    private fun oldOrder(base: TravelMode): List<PredictRing> = when (base) {
        TravelMode.WALK -> PredictRings.OLD_ORDER_WALK
        TravelMode.AIR -> PredictRings.OLD_ORDER_AIR
        else -> PredictRings.OLD_ORDER_CAR
    }

    /**
     * @param reorder 前の並びの保存を、新しい並びに移すか（読めない項目を探すときは移さずに、保存の枠のまま比べる）
     */
    private fun decode(m: Map<String, String?>, d: SettingsDefaults, reorder: Boolean): NavSettings {
        val r = SettingsReader(m)
        val common = readCommon(r, d.common)
        val format2 = r.str(KEY_FORMAT) == FORMAT
        val savedMode = r.str("travelMode")
        // 予測の距離環（20261217-D01）: 前の並びの保存は、読む元（書いていない枠の値）を前の並びの初期値にし、読んだあと新しい並びに移す
        val old = oldRingOrder(m)
        val ring = RingOrder(old, reorder)
        val s = if (format2) {
            val travelMode = TravelMode.entries.firstOrNull { it.name == savedMode } ?: TravelMode.CAR
            val bases = (0..2).map { i -> r.enum(customPrefix(i) + "base", TravelMode.FIXED.toTypedArray(), TravelMode.CAR) }
            common.copy(
                travelMode = travelMode,
                carPreset = ring.after(readPreset(r, CAR, ring.base(d.car, TravelMode.CAR)), d.car),
                walkPreset = ring.after(readPreset(r, WALK, ring.base(d.walk, TravelMode.WALK)), d.walk),
                // 航空機（20261212-D08）: 前の版の保存・設定ファイルには「air.」がないので初期値
                airPreset = ring.after(readPreset(r, AIR, ring.base(d.air, TravelMode.AIR)), d.air),
                customBase = bases,
                customCopied = (0..2).map { i -> r.bool(customPrefix(i) + "copied", false) },
                customPresets = (0..2).map { i -> ring.after(readPreset(r, customPrefix(i), ring.base(d.of(bases[i]), bases[i])), d.of(bases[i])) },
            )
        } else {
            decodeLegacy(r, m, common, d, savedMode, ring)
        }
        return s.selectTravelMode(s.travelMode)
    }

    /** 予測の距離環の枠の読み替え（20261217-D01）。old: 前の並びの保存、reorder: 読んだあと新しい並びに移す */
    private class RingOrder(val old: Boolean, val reorder: Boolean) {
        /** 読む元: 前の並びの保存なら、そのプリセットの元の前の並びの 10 本 */
        fun base(p: PresetValues, mode: TravelMode): PresetValues = if (old) p.copy(predictRingSlots = SettingsCodec.oldOrder(mode)) else p

        /** 読んだあと: 前の並びの保存なら、ON の分を新しい初期値 def の 10 本に移す（PredictRings.fromOldOrder） */
        fun after(p: PresetValues, def: PresetValues): PresetValues =
            if (old && reorder) p.copy(predictRingSlots = PredictRings.fromOldOrder(p.predictRingSlots, def.predictRingSlots)) else p
    }

    /**
     * 前の形（20261121-D02 まで）の読み替え。前と同じに見えるようにする:
     * - 全体の値だった縮尺・地図の表・ランドマークの表は、自動車・歩行・カスタム1〜3 の全部に入れる（初期値と違えば変えた所）
     * - カスタム1〜3 は「元：自動車の初期値」とし、保存の値で初期値と違う所が変えた所になる
     * - 自動車・歩行は前は変えられなかったので、上の全体の値のほかは初期値
     * - 移動のプリセットの項目がない設定（D06 より前）は、保存してあった到達判定の値をカスタム1 に移す（前からの決まり）
     */
    private fun decodeLegacy(r: SettingsReader, m: Map<String, String?>, common: NavSettings, d: SettingsDefaults, savedMode: String?, ring: RingOrder): NavSettings {
        val travelMode = when {
            savedMode == "CUSTOM" -> TravelMode.CUSTOM1
            savedMode != null -> TravelMode.entries.firstOrNull { it.name == savedMode } ?: TravelMode.CAR
            m.keys.none { it in SETTINGS_KEYS } -> TravelMode.CAR
            else -> TravelMode.CUSTOM1
        }
        fun global(p: PresetValues) = readPreset(r, "", p, only = LEGACY_GLOBAL_PROFILE_KEYS)
        // 移動のプリセットの項目がない前の版: カスタム1 には保存してあった値（全体の名前で保存されていた到達判定の値）
        val car = ring.base(d.car, TravelMode.CAR)
        val flat = readPreset(r, "", car)
        val noSlots = travelMode == TravelMode.CUSTOM1 && m.keys.none { it.startsWith("custom") }
        return common.copy(
            travelMode = travelMode,
            carPreset = ring.after(global(car), d.car),
            walkPreset = ring.after(global(ring.base(d.walk, TravelMode.WALK)), d.walk),
            // 航空機は前の形のころはなかったので初期値（全体の値も入れない）
            airPreset = ring.after(ring.base(d.air, TravelMode.AIR), d.air),
            customBase = List(3) { TravelMode.CAR },
            customCopied = List(3) { false },
            customPresets = (0..2).map { i -> ring.after(readPreset(r, customPrefix(i), if (i == 0 && noSlots) flat else global(car)), d.car) },
        )
    }

    /** 共通の値を読む（保存がない・読めない・範囲外の値は def の値。読み方は設定の表 SettingsTable.COMMON） */
    private fun readCommon(r: SettingsReader, def: NavSettings): NavSettings =
        SettingsTable.COMMON.fold(def) { s, f -> f.readInto(r, f.name, s, def) }

    /**
     * プリセットの値を読む（キーの頭 pre）。保存がない・読めない・範囲外の値は base の値。表は base の表に、保存してある行を重ねる。
     * @param only null でなければ、この名前だけを読む（前の形の全体の値の読み替え）
     */
    private fun readPreset(r: SettingsReader, pre: String, base: PresetValues, only: Set<String>? = null): PresetValues {
        fun has(k: String) = only == null || k in only
        var p = SettingsTable.PRESET.filter { has(it.name) }.fold(base) { acc, f -> f.readInto(r, pre + f.name, acc, base) }
        // 方位を止める / 戻す速度: 戻す速度は止める速度より 2 km/h 以上大きい（NavSettings.holdSpeedsKmh）
        if (has("holdEnterKmh")) {
            val (enter, exit) = NavSettings.holdSpeedsKmh(p.holdEnterKmh, p.holdExitKmh)
            p = p.copy(holdEnterKmh = enter, holdExitKmh = exit)
        }
        // 表: 「名前:縮尺」。保存にない行・読めない名前や縮尺は base の値（20261018-D04 より前の保存の形は読まない）。
        // ランドマーク: 前の mapItems の AIRPORT・PEAK、前の landmarks は引き継がない
        if (has(KEY_MAP_ITEMS)) p = p.copy(mapItems = base.mapItems + r.table("$pre$KEY_MAP_ITEMS") { n -> MapItem.entries.firstOrNull { it.name == n } })
        if (has(KEY_LANDMARK_ITEMS)) {
            p = p.copy(landmarks = base.landmarks + r.table("$pre$KEY_LANDMARK_ITEMS") { n -> LandmarkItem.entries.firstOrNull { it.name == n } })
        }
        return p
    }

    // ---- 設定ファイル（20261209-D04）: 違いの画面と、読み込むときの確かめ ----

    /** プリセットの頭と、そのプリセット（違いの画面の分け方。自動車・歩行・カスタム1〜3 の順） */
    private val PRESET_GROUPS: List<Pair<String, TravelMode>> =
        listOf(CAR to TravelMode.CAR, WALK to TravelMode.WALK, AIR to TravelMode.AIR) + (0..2).map { customPrefix(it) to TravelMode.CUSTOMS[it] }

    /**
     * 全部の値（初期値と同じ値も）。名前は保存と同じ（プリセットの値は頭 car. など）。カスタムは元（base）とコピーしたか（copied）も。
     * 地図の項目の表・ランドマークの表は行ごとに「car.mapItems.MOTORWAY」の名前にする。移動のプリセットの選択（travelMode）は入れない
     */
    fun fullValues(s: NavSettings): Map<String, String> {
        val st = s
        val out = LinkedHashMap<String, String>()
        out += encodeCommon(st)
        for ((pre, mode) in PRESET_GROUPS) {
            val p = st.presetOf(mode)
            mode.customIndex?.let { i ->
                out[pre + "base"] = (st.customBase.getOrNull(i) ?: TravelMode.CAR).name
                out[pre + "copied"] = (st.customCopied.getOrNull(i) == true).toString()
            }
            encodePreset(p).forEach { (k, v) -> out[pre + k] = v }
            MapItem.entries.forEach { out["$pre$KEY_MAP_ITEMS.${it.name}"] = (p.mapItems[it] ?: MapRange.OFF).name }
            LandmarkItem.entries.forEach { out["$pre$KEY_LANDMARK_ITEMS.${it.name}"] = (p.landmarks[it] ?: MapRange.OFF).name }
        }
        return out
    }

    /**
     * 違いの画面の 1 行（20261209-D04）。group: プリセット（null は共通の値）、field: 頭を取った名前（表は「mapItems.MOTORWAY」）、
     * mine: 自分の設定の値、other: 比べる設定の値（どちらも保存の文字）
     */
    data class DiffRow(val group: TravelMode?, val field: String, val mine: String, val other: String)

    /** 頭（car. など）を取った名前と、そのプリセット（共通の値は null） */
    fun splitKey(key: String): Pair<TravelMode?, String> {
        val g = PRESET_GROUPS.firstOrNull { key.startsWith(it.first) } ?: return null to key
        return g.second to key.removePrefix(g.first)
    }

    /** mine と other の違い（プリセット・共通の値ごと、保存の名前の並びの順）。移動のプリセットの選択は比べない */
    fun diff(mine: NavSettings, other: NavSettings): List<DiffRow> {
        val a = fullValues(mine)
        val b = fullValues(other)
        return a.keys.filter { a[it] != b[it] }.map { k ->
            val (g, f) = splitKey(k)
            DiffRow(g, f, a.getValue(k), b[k].orEmpty())
        }
    }

    /**
     * 読み込むときに読めなかった項目（20261209-D04）。used が null なら知らない項目（今の版にない名前・外した項目。読み飛ばす）、
     * そうでなければ範囲の外・選べない値で、used がそのかわりに使う値（初期値。選べる値に寄せる項目はいちばん近い値）
     */
    data class ImportIssue(val key: String, val value: String, val used: String?)

    /**
     * 設定ファイルの値（保存の形 2 の名前と文字）を読むとき、読めない項目を探す。settingsFormat・travelMode は見ない。
     * 表は行ごと（「car.mapItems.MOTORWAY」の名前で）に見る
     */
    fun importIssues(m: Map<String, String>): List<ImportIssue> {
        // 予測の距離環の枠は、前の並びのファイルでも新しい並びに移さずに、ファイルの枠のまま比べる（20261217-D01）
        val full = fullValues(decode(m + (KEY_FORMAT to FORMAT), SettingsDefaults.CURRENT, reorder = false))
        val out = mutableListOf<ImportIssue>()
        for ((k, v) in m) {
            if (k == KEY_FORMAT || k == "travelMode" || k == KEY_RING_ORDER) continue
            val pre = PRESET_PREFIXES.firstOrNull { k.startsWith(it) }
            val f = pre?.let { k.removePrefix(it) }
            if (pre != null && (f == KEY_MAP_ITEMS || f == KEY_LANDMARK_ITEMS)) {
                for (e in v.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
                    val parts = e.split(':').map { it.trim() }
                    val rowKey = "$pre$f.${parts[0]}"
                    val used = full[rowKey]
                    val value = parts.getOrNull(1) ?: e
                    when {
                        used == null -> out += ImportIssue(rowKey, value, null)
                        parts.size != 2 || MapRange.fromSavedName(value)?.name != used -> out += ImportIssue(rowKey, value, used)
                    }
                }
                continue
            }
            // 20261211-D02: 前の次の WP の環・WP 中心の環は wpRing に移して読む
            if (f == OLD_FIELD_WP_RING || f == OLD_FIELD_WP_CENTER_RING) continue
            // 20261212-D06: なくした「前回の WP リストを自動で開く」は読み飛ばす
            if (k == OLD_KEY_AUTO_OPEN_LAST) continue
            // 20261216-D09: なくした標高プロファイルは読み飛ばす
            if (f == OLD_FIELD_PROFILE_SIZE || k == OLD_FIELD_PROFILE_SIZE) continue
            // 20261216-D10: なくした予測の線も読み飛ばす
            if (f in OLD_PREDICT_LINE_FIELDS) continue
            // 20261219-D01: 前の「広域を広げる速さ」の OFF（0）は、巡航時の広域拡張の OFF に移して読む
            if (f == SettingsTable.KEY_AUTO_WIDEN_KMH && SettingsTable.autoWidenSpeedOff(v) && "$pre${SettingsTable.KEY_AUTO_WIDEN}" !in m) continue
            val used = full[k]
            if (used == null) out += ImportIssue(k, v, null) else if (!sameValue(v, used)) out += ImportIssue(k, v, used)
        }
        return out
    }

    /** 読んだ値が、そのまま使われたか（数は数として比べる。縮尺の段の並びは並べ替えて比べる） */
    private fun sameValue(v: String, used: String): Boolean {
        val t = v.trim()
        if (t == used) return true
        val a = t.toDoubleOrNull()
        val b = used.toDoubleOrNull()
        if (a != null && b != null) return a == b
        if (',' in t || ',' in used) {
            val x = t.split(',').map { it.trim().toDoubleOrNull() }
            val y = used.split(',').map { it.trim().toDoubleOrNull() }
            return null !in x && x.filterNotNull().distinct().sorted() == y.filterNotNull()
        }
        return false
    }
}
