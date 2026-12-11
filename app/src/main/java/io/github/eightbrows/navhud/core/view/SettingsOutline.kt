package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.RangeAuto
import kotlin.math.abs

/**
 * 設定画面のセクション（20261104-D02。20261121-D03 で並べ直し、到達の判定の欄を足し、移動のプリセットの欄をなくした）。
 * この並びで目次と本文を作る。key は閉じたセクションを覚えるときの名前（保存に使うので、前からの名前は変えない）。
 */
enum class SettingsSectionId(val key: String) {
    /**
     * 設定ファイル（20261209-D04。今の設定ファイルのまとまり。値ではないので小見出しなし）。
     * 20261209-D05 からいちばん上（前は「その他」と「権限」の間）。初めは閉じている（CLOSED_BY_DEFAULT）
     */
    FILES("files"),
    POSITION_HEADING("position"),
    /** 到達の判定（20261121-D03。前は WP の欄の細かい調整、20261121-D02 は移動のプリセットの欄） */
    REACH("reach"),
    RANGE("range"),
    MAP("map"),
    LANDMARKS("landmarks"),
    DISPLAY("display"),
    WP("wp"),
    RINGS_TRACK("ringsTrack"),
    OTHER("other"),
    INFO("info"),
}

/** 設定画面の項目（1 行、または表や欄のまとまり）。画面はこの並びのとおりに描く */
enum class SettingKey {
    // 測位と方位: プリセットの値（方位の出し方と、GPS の向き・位置から求める向きの 2 つの囲み。20261121-D03）
    HEADING_METHOD, GPS_BOX, TRK_BOX,
    HOLD_ENTER, HOLD_EXIT, MAX_GPS_BEARING_ACC, TRACK_DISTANCE,
    // 予測の線（試験の表示。20261208-D01。プリセットの値。方位の囲みのあとの、小見出し「予測の線（試験）」のまとまり）。
    // 20261122-D03 の平均した方位線（AVG_LINE・AVG_SEC）は外した
    PREDICT_GROUP, PREDICT_LINE, PREDICT_RESPONSE, PREDICT_TURN_SMOOTH, PREDICT_TURN_DECAY, PREDICT_AHEAD,
    // （PREDICT_AHEAD は 20261209-D01 で「線の長さ」から「予測する秒数」に替えた。前は PREDICT_LENGTH）
    // 測位と方位: 共通の値
    AGL_NEGATIVE, MAX_GPS_ACC, NO_FIX_TIMEOUT, ALT_OFFSET,

    // 到達の判定（プリセットの値）
    ARRIVAL_RADIUS, SIDE_PASS, SIDE_PASS_MAX, SIDE_PASS_DEPART, SIDE_PASS_MIN_SPEED, PASS_DETECTION, PASS_MAX, PASS_DEPART, PASS_HOLD,

    // 縮尺（プリセットの値。地図を動かしたあと戻るまでは共通）
    RANGE_STEPS, INITIAL_RANGE, AUTO_ON_START, AUTO_MIN, AUTO_MAX,
    ZOOM_IN_DELAY, HOLD_AFTER_WP, ZOOM_IN_RATIO, PAN_RETURN,

    // 地図（表はプリセットの値、背景地図・線の太さ・明るさは共通）
    MAP_TABLE, BASE_MAP, MAP_LINE_WIDTH, MAP_LINE_BRIGHTNESS,

    // ランドマーク（表はプリセットの値、明るさは共通）
    LANDMARK_TABLE, LANDMARK_BRIGHTNESS,

    // 画面（標高プロファイル・GS の平均・ETA の平均速度はプリセットの値。20261105-D01: 表示モードは設定画面からなくした）
    PROFILE, GS_AVERAGE, ETA_AVERAGE, ETA_FACTOR,
    UI_COLOR, MAP_COLOR, BUTTON_OPACITY, NUMBERS_OPACITY, OWNSHIP_POSITION,

    // WP（共通の値だけ）
    AUTO_OPEN_LAST, WP_BUTTONS, HUD_WP_COUNT,

    // 距離環と軌跡
    RING_BRIGHTNESS, RING_LABEL_SIZE, TRACK_COLOR, TRACK_BRIGHTNESS,
    // 予測の距離環（20261209-D01。プリセットの値。距離環と軌跡の欄の、シアンの線の囲み「予測の距離環」）: 全体の ON / OFF と 5 本の枠
    PREDICT_RINGS_GROUP, PREDICT_RINGS, PREDICT_RING_STYLE, PREDICT_TEXT_SIZE, PREDICT_KEEP_RING, PREDICT_WP_RING, PREDICT_WP_CENTER_RING,
    // 高度の表示（試験。20261210-D03）: 囲み・全体・部品 7 つ・目盛り（自動 / 手動）・最小の幅・自動の秒数・手動の幅・矢印の秒数・振れ幅・警告の高さ
    ALT_TAPE_GROUP, ALT_TAPE, ALT_TAPE_TAPE, ALT_TAPE_VS_BAR, ALT_TAPE_ARROW, ALT_TAPE_WP, ALT_TAPE_GROUND, ALT_TAPE_SEA, ALT_TAPE_WARN,
    ALT_TAPE_SCALE, ALT_TAPE_MIN_SPAN, ALT_TAPE_AUTO_SEC, ALT_TAPE_SPAN, ALT_TAPE_ARROW_SEC, ALT_TAPE_VS_FULL, ALT_TAPE_WARN_M,
    PREDICT_RING_1, PREDICT_RING_2, PREDICT_RING_3, PREDICT_RING_4, PREDICT_RING_5,
    PREDICT_RING_6, PREDICT_RING_7, PREDICT_RING_8, PREDICT_RING_9, PREDICT_RING_10,
    // 軌跡の点の間隔（20261122-D03）・軌跡のなめらかさ（20261122-D04）。プリセットの値
    TRACK_STEP, TRACK_SMOOTH,

    // その他
    KEEP_SCREEN_ON, APP_LANGUAGE,

    // 設定ファイル（20261209-D04）: 今の設定ファイルの名前・コメント・書き出す・複製する・一覧と読み込み
    SETTINGS_FILE,

    // 権限・情報・データの出典（中身は 20261104-D01 までと同じ）
    PERMISSIONS, ABOUT, SOURCES,
}

/**
 * セクションの中身（20261121-D03）: 上に今のプリセットの値（preset。小見出し「自動車の値」など）、下に共通の値（common。小見出し「共通の値」）。
 * それぞれの「細かい調整」（presetFine・commonFine）は、その下に小さな見出しで続ける。値でない項目（権限・情報）は plain（小見出しなし）。
 * 片方しかないセクションは、その小見出しだけ
 */
data class SettingsSectionDef(
    val id: SettingsSectionId,
    val preset: List<SettingKey> = emptyList(),
    val presetFine: List<SettingKey> = emptyList(),
    val common: List<SettingKey> = emptyList(),
    val commonFine: List<SettingKey> = emptyList(),
    val plain: List<SettingKey> = emptyList(),
) {
    /** この欄の全部の項目（並びのとおり。囲みの中の項目も入れる） */
    val allItems: List<SettingKey>
        get() = (preset + presetFine + common + commonFine + plain).flatMap { k -> listOf(k) + SettingsOutline.boxItems(k) }

    /** プリセットの値の項目（囲みの中の項目も入れる） */
    val presetItems: List<SettingKey> get() = (preset + presetFine).flatMap { k -> listOf(k) + SettingsOutline.boxItems(k) }.filter { it !in SettingsOutline.BOXES }
}

object SettingsOutline {

    /** 測位と方位の囲み（20261121-D03）: GPS の向き（止める / 戻す速度・方位精度の上限）と、位置から求める向き（向きを求める距離） */
    val GPS_BOX_ITEMS = listOf(SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT, SettingKey.MAX_GPS_BEARING_ACC)
    val TRK_BOX_ITEMS = listOf(SettingKey.TRACK_DISTANCE)

    /** 予測の線のまとまり（20261208-D01）: オン / オフと、オフのとき薄くする 4 つ（反応の速さ・曲がり方をならす時間・曲がりが弱まる時間・予測する秒数） */
    val PREDICT_DETAIL_ITEMS = listOf(SettingKey.PREDICT_RESPONSE, SettingKey.PREDICT_TURN_SMOOTH, SettingKey.PREDICT_TURN_DECAY, SettingKey.PREDICT_AHEAD)
    val PREDICT_ITEMS = listOf(SettingKey.PREDICT_LINE) + PREDICT_DETAIL_ITEMS

    /**
     * 予測の距離環の囲み（20261209-D01）: 全体の ON / OFF と、OFF のとき薄くする項目（20261209-D03 から: 画面に 1 本残す・次の WP の環・
     * 10 本の枠（1〜10 本目。この順が PredictRing の枠の番号。前は 5 本））。20261210-D01 から、その前に 形（時間の環 / 距離環に分）・文字の大きさ
     */
    val PREDICT_RING_SLOT_ITEMS = listOf(
        SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
        SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10,
    )
    val PREDICT_RINGS_DETAIL_ITEMS = listOf(
        SettingKey.PREDICT_RING_STYLE, SettingKey.PREDICT_TEXT_SIZE, SettingKey.PREDICT_KEEP_RING, SettingKey.PREDICT_WP_RING, SettingKey.PREDICT_WP_CENTER_RING,
    ) +
        PREDICT_RING_SLOT_ITEMS
    val PREDICT_RINGS_ITEMS = listOf(SettingKey.PREDICT_RINGS) + PREDICT_RINGS_DETAIL_ITEMS

    /**
     * 予測の距離環の囲みの中で薄く出す項目か（変えることはできる）。全体（predictRings）が OFF なら中の項目を薄くする。
     * 20261210-D02 から: WP 中心の環は全体によらず効くので薄くしない。形が「距離環に分」のときは 1〜10 本目を薄くする（時間の環を使わない）
     */
    fun predictRingsDimmed(k: SettingKey, ringsOn: Boolean, onRange: Boolean): Boolean = when (k) {
        SettingKey.PREDICT_RINGS, SettingKey.PREDICT_WP_CENTER_RING -> false
        in PREDICT_RING_SLOT_ITEMS -> !ringsOn || onRange
        else -> !ringsOn
    }

    /**
     * 高度の表示の囲み（試験。20261210-D03）: 全体の ON / OFF、部品の ON / OFF 7 つ、目盛り（自動 / 手動）と幅・秒数、矢印の秒数・振れ幅・警告の高さ
     */
    val ALT_TAPE_ITEMS = listOf(
        SettingKey.ALT_TAPE, SettingKey.ALT_TAPE_TAPE, SettingKey.ALT_TAPE_VS_BAR, SettingKey.ALT_TAPE_ARROW, SettingKey.ALT_TAPE_WP,
        SettingKey.ALT_TAPE_GROUND, SettingKey.ALT_TAPE_SEA, SettingKey.ALT_TAPE_WARN,
        SettingKey.ALT_TAPE_SCALE, SettingKey.ALT_TAPE_MIN_SPAN, SettingKey.ALT_TAPE_AUTO_SEC, SettingKey.ALT_TAPE_SPAN,
        SettingKey.ALT_TAPE_ARROW_SEC, SettingKey.ALT_TAPE_VS_FULL, SettingKey.ALT_TAPE_WARN_M,
    )

    /**
     * 高度の表示の囲みの中で薄く出す項目か（変えることはできる）: 全体が OFF なら全体のスイッチのほかを薄くする。
     * 全体が ON でも、使っていない値を薄くする: 目盛りが手動なら最小の幅・自動の秒数、自動なら手動の幅、矢印も地面に近づいたときの色も OFF なら矢印の秒数、
     * V/S のバーが OFF なら振れ幅、地面に近づいたときの色が OFF なら警告の高さ
     */
    fun altTapeDimmed(k: SettingKey, c: AltTapeConfig): Boolean = when (k) {
        SettingKey.ALT_TAPE -> false
        else -> !c.on || when (k) {
            SettingKey.ALT_TAPE_MIN_SPAN, SettingKey.ALT_TAPE_AUTO_SEC -> !c.auto
            SettingKey.ALT_TAPE_SPAN -> c.auto
            SettingKey.ALT_TAPE_ARROW_SEC -> !c.arrow && !c.warn
            SettingKey.ALT_TAPE_VS_FULL -> !c.vsBar
            SettingKey.ALT_TAPE_WARN_M -> !c.warn
            else -> false
        }
    }

    val BOXES = setOf(SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.PREDICT_GROUP, SettingKey.PREDICT_RINGS_GROUP, SettingKey.ALT_TAPE_GROUP)

    /** 囲みの中の項目（囲みでなければ空） */
    fun boxItems(k: SettingKey): List<SettingKey> = when (k) {
        SettingKey.GPS_BOX -> GPS_BOX_ITEMS
        SettingKey.TRK_BOX -> TRK_BOX_ITEMS
        SettingKey.PREDICT_GROUP -> PREDICT_ITEMS
        SettingKey.PREDICT_RINGS_GROUP -> PREDICT_RINGS_ITEMS
        SettingKey.ALT_TAPE_GROUP -> ALT_TAPE_ITEMS
        else -> emptyList()
    }

    val SECTIONS: List<SettingsSectionDef> = listOf(
        // 設定ファイル（20261209-D05 からいちばん上）
        SettingsSectionDef(SettingsSectionId.FILES, plain = listOf(SettingKey.SETTINGS_FILE)),
        SettingsSectionDef(
            SettingsSectionId.POSITION_HEADING,
            preset = listOf(SettingKey.HEADING_METHOD, SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.PREDICT_GROUP),
            common = listOf(SettingKey.AGL_NEGATIVE),
            commonFine = listOf(SettingKey.MAX_GPS_ACC, SettingKey.NO_FIX_TIMEOUT, SettingKey.ALT_OFFSET),
        ),
        // 到達の判定（並び・名前は 20261104-D01 までと同じ。20261119-D01 で真横通過の後ろに「判定を始める速さ」を足した）
        SettingsSectionDef(
            SettingsSectionId.REACH,
            preset = listOf(
                SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART, SettingKey.SIDE_PASS_MIN_SPEED,
                SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART, SettingKey.PASS_HOLD,
            ),
        ),
        SettingsSectionDef(
            SettingsSectionId.RANGE,
            preset = listOf(SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN, SettingKey.AUTO_MAX),
            presetFine = listOf(SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP, SettingKey.ZOOM_IN_RATIO),
            common = listOf(SettingKey.PAN_RETURN),
        ),
        SettingsSectionDef(
            SettingsSectionId.MAP,
            preset = listOf(SettingKey.MAP_TABLE),
            common = listOf(SettingKey.BASE_MAP, SettingKey.MAP_LINE_WIDTH, SettingKey.MAP_LINE_BRIGHTNESS),
        ),
        SettingsSectionDef(SettingsSectionId.LANDMARKS, preset = listOf(SettingKey.LANDMARK_TABLE), common = listOf(SettingKey.LANDMARK_BRIGHTNESS)),
        SettingsSectionDef(
            SettingsSectionId.DISPLAY,
            // 高度の表示（試験。20261210-D03）の囲みはプリセットの値のいちばん下
            preset = listOf(SettingKey.PROFILE, SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE, SettingKey.ETA_FACTOR, SettingKey.ALT_TAPE_GROUP),
            common = listOf(SettingKey.UI_COLOR, SettingKey.MAP_COLOR, SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY, SettingKey.OWNSHIP_POSITION),
        ),
        SettingsSectionDef(SettingsSectionId.WP, common = listOf(SettingKey.AUTO_OPEN_LAST, SettingKey.WP_BUTTONS, SettingKey.HUD_WP_COUNT)),
        SettingsSectionDef(
            SettingsSectionId.RINGS_TRACK,
            // 軌跡の点の間隔（20261122-D03）・軌跡のなめらかさ（20261122-D04）・予測の距離環（20261209-D01。先頭の囲み）はプリセットの値
            preset = listOf(SettingKey.PREDICT_RINGS_GROUP, SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH),
            common = listOf(SettingKey.RING_BRIGHTNESS, SettingKey.RING_LABEL_SIZE, SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS),
        ),
        SettingsSectionDef(SettingsSectionId.OTHER, common = listOf(SettingKey.KEEP_SCREEN_ON, SettingKey.APP_LANGUAGE)),
        SettingsSectionDef(SettingsSectionId.INFO, plain = listOf(SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES)),
    )

    /**
     * 使う縮尺の初期値の短い書き方（20261121-D03。「（初期値：全部）」「（初期値：25〜2.5k）」）: 全部の段なら null（「全部」と書く）、
     * そうでなければ いちばん詳細の段と いちばん広域の段の組 [km]
     */
    fun rangeStepsSpan(stepsKm: List<Double>): Pair<Double, Double>? =
        if (RangeAuto.ALL_STEPS_KM.all { a -> stepsKm.any { abs(it - a) < 1e-9 } }) null else stepsKm.min() to stepsKm.max()

    // ---- 閉じたセクションの覚え（スクロール位置と同じ、画面の状態。NavSettings の外なので「設定を初期値に戻す」では変わらない）----

    /** 初めは閉じているセクション（20261209-D05: 設定ファイル。開いたことを覚えるまでは閉じる） */
    val CLOSED_BY_DEFAULT: Set<SettingsSectionId> = setOf(SettingsSectionId.FILES)

    /**
     * 閉じたセクションを保存の文字にする（セクションの並びの順に key をカンマでつなぐ）。初めは閉じているセクション（CLOSED_BY_DEFAULT）を
     * 開いているときは「+key」と書く（20261209-D05。前の版の文字には「+」がないので、設定ファイルの欄は閉じて始まる）
     */
    fun encodeClosed(closed: Set<SettingsSectionId>): String =
        SettingsSectionId.entries.mapNotNull { id ->
            when {
                id in closed -> id.key
                id in CLOSED_BY_DEFAULT -> "+" + id.key
                else -> null
            }
        }.joinToString(",")

    /** 保存の文字から読む。覚えがなければ（初めて）CLOSED_BY_DEFAULT だけ閉じ、ほかは開く。知らない名前は読み飛ばす */
    fun decodeClosed(s: String?): Set<SettingsSectionId> {
        val keys = s.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return SettingsSectionId.entries.filter { id ->
            id.key in keys || (id in CLOSED_BY_DEFAULT && "+" + id.key !in keys)
        }.toSet()
    }

    /** 見出しを押したとき: 開いていれば閉じ、閉じていれば開く */
    fun toggle(closed: Set<SettingsSectionId>, id: SettingsSectionId): Set<SettingsSectionId> =
        if (id in closed) closed - id else closed + id

    /** 目次のボタンを押したとき: 閉じていれば開く（そのあとそのセクションへスクロールする） */
    fun openForJump(closed: Set<SettingsSectionId>, id: SettingsSectionId): Set<SettingsSectionId> = closed - id

    /** 「▼ 全て開く」 */
    fun openAll(): Set<SettingsSectionId> = emptySet()

    /** 「▲ 全て閉じる」 */
    fun closeAll(): Set<SettingsSectionId> = SettingsSectionId.entries.toSet()

    // ---- 縮尺の段のマス（使用する縮尺・起動時の縮尺・自動縮尺での広域の上限）----

    /** 1 行のマスの数。上の行が R1 25 / 50 / 100 / 250 / 500 / 1k、下の行が 2.5k / 5k / 10k / 25k / 50k / 100k */
    const val RANGE_GRID_COLUMNS = 6

    /**
     * 12 段のマス（RangeAuto.ALL_STEPS_KM の順）に、選べる段を置く。選べない段のマスは null（空けて、列を揃える。
     * 例: 自動縮尺での広域の上限は詳細の下限（初期値 R1 50）から上なので、左上の R1 25 のマスは空く）
     */
    fun rangeGridSlots(choicesKm: List<Double>): List<Double?> =
        RangeAuto.ALL_STEPS_KM.map { step -> choicesKm.firstOrNull { abs(it - step) < 1e-9 } }

    /** 使用する縮尺のマスを押したとき: 入っていれば外し、なければ入れる。1 つも残らなくなるときは変えない */
    fun toggleRangeStep(stepsKm: List<Double>, km: Double): List<Double> {
        val on = stepsKm.any { abs(it - km) < 1e-9 }
        val next = if (on) stepsKm.filter { abs(it - km) >= 1e-9 } else (stepsKm + km).sorted()
        return next.ifEmpty { stepsKm }
    }

    // ---- 地図・ランドマークの表（行が項目、列が OFF / 〜5k / 〜10k / 〜25k / 〜50k / 〜100k）----

    /** 表の列（左から）。列の見出しは表の上に 1 回だけ */
    val TABLE_COLUMNS: List<MapRange> = MapRange.entries.toList()

    /** 地図の表の行（上から）: 海岸線・境・道路・鉄道・水・フェリー（空港・山頂はランドマークの表） */
    val MAP_TABLE_ROWS: List<MapItem> = listOf(
        MapItem.COASTLINE, MapItem.PREF_BOUNDARY, MapItem.MUNI_BOUNDARY, MapItem.MOTORWAY, MapItem.OTHER_MOTORWAY, MapItem.NATIONAL_ROAD, MapItem.PREF_ROAD,
        MapItem.SHINKANSEN, MapItem.RAILWAY, MapItem.WATER, MapItem.FERRY,
    )

    /** ランドマークの表の行（上から）: 空港の民間・軍用の大小、敷地、略号、滑走路、延長線、山頂の高中低 */
    val LANDMARK_TABLE_ROWS: List<LandmarkItem> = LandmarkItem.entries.toList()

    /** 表の 1 マスの見た目: selected（水色の丸）は今の値、isDefault（灰色の塗り）は初期値 */
    data class TableCell(val column: MapRange, val selected: Boolean, val isDefault: Boolean)

    /** 1 行のマス（左から）。今の値の列だけ selected、初期値の列だけ isDefault */
    fun tableRow(current: MapRange, default: MapRange): List<TableCell> =
        TABLE_COLUMNS.map { TableCell(it, selected = it == current, isDefault = it == default) }
}
