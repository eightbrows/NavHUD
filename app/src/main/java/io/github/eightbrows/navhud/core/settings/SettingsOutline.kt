package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.RangeAuto
import kotlin.math.abs

/**
 * 設定画面のセクション。
 * 欄は高度の表示・予測・見え方・軌跡（距離環を含む）・数値の表示などに分ける。
 * この並びで目次を作る。設定画面は目次で選んだ欄だけを出す。
 * key は最後に選んだ欄を覚えるときの名前（保存に使うので変えない。名前を変えた欄も前の key のまま）
 */
enum class SettingsSectionId(val key: String) {
    /** A 設定ファイル（今の設定ファイルのまとまり。値ではないので小見出しなし） */
    FILES("files"),
    /** B 数値の表示（key は「画面」のころのまま変えない）。初めて設定画面を開いたときの欄（DEFAULT_SECTION） */
    NUMBERS("display"),
    RANGE("range"),
    MAP("map"),
    LANDMARKS("landmarks"),
    WP("wp"),
    /** G 到達の判定 */
    REACH("reach"),
    /** H 予測（予測の距離環と、試験の予測の線（廃止予定）） */
    PREDICT("predict"),
    /** I 高度の表示 */
    ALT("alt"),
    /** J 軌跡（key は「距離環と軌跡」のころのまま変えない） */
    TRACK("ringsTrack"),
    /** 再生（シークバーのコマ送り。再生するのは読み込んだ軌跡なので、軌跡のすぐ後ろ） */
    REPLAY("replay"),
    /** K 見え方（色・不透明度・明るさ・大きさと太さの共通の値） */
    LOOK("look"),
    /** 音（WP の音。共通の値） */
    SOUND("sound"),
    /** L 測位と方位 */
    POSITION_HEADING("position"),
    OTHER("other"),
    INFO("info"),
}

/** 欄の中の小さな見出しのまとまり（見え方の欄の共通の値を分ける。SOUND_SLOTS・SOUND_SILENCE は音の欄の 10 枠と無音の調整） */
enum class SettingsGroupId { SCREEN, COLOR, OPACITY, BRIGHTNESS, SIZE, SOUND_SLOTS, SOUND_SILENCE }

/** 小さな見出しのまとまり（見出しと項目） */
data class SettingsGroup(val id: SettingsGroupId, val items: List<SettingKey>)

/** 設定画面の項目（1 行、または表や欄のまとまり）。画面はこの並びのとおりに描く */
enum class SettingKey {
    // 測位と方位: プリセットの値（方位の出し方と、GPS の向き・位置から求める向きの 2 つの囲み）
    HEADING_METHOD, GPS_BOX, TRK_BOX,
    HOLD_ENTER, HOLD_EXIT, MAX_GPS_BEARING_ACC, TRACK_DISTANCE,
    // 測位と方位: 共通の値（AGL_NEGATIVE・ALT_OFFSET は高度の表示の欄）
    AGL_NEGATIVE, MAX_GPS_ACC, NO_FIX_TIMEOUT, ALT_OFFSET,
    // 測位と方位: 共通の値。裏に回ったあとも位置を取る時間
    BACKGROUND_GPS,

    // 到達の判定（プリセットの値）
    ARRIVAL_RADIUS, SIDE_PASS, SIDE_PASS_MAX, SIDE_PASS_DEPART, SIDE_PASS_MIN_SPEED, PASS_DETECTION, PASS_MAX, PASS_DEPART, PASS_HOLD,

    // 縮尺（プリセットの値。地図を動かしたあと戻るまでは共通）
    RANGE_STEPS, INITIAL_RANGE, AUTO_ON_START, AUTO_MIN, AUTO_MAX,
    // 縮尺: 巡航時の広域拡張の囲みと ON / OFF（プリセットの値）・広域を広げる速さ・広げる段数・広げるまでの時間・戻すまでの時間
    AUTO_WIDEN_GROUP, AUTO_WIDEN, AUTO_WIDEN_SPEED, AUTO_WIDEN_STEPS, AUTO_WIDEN_SEC, AUTO_WIDEN_BACK_SEC,
    ZOOM_IN_DELAY, HOLD_AFTER_WP, ZOOM_IN_RATIO, PAN_RETURN,

    // 地図（表はプリセットの値、背景地図・線の太さ・明るさは共通）
    MAP_TABLE, BASE_MAP, MAP_LINE_WIDTH, MAP_LINE_BRIGHTNESS,

    // ランドマーク（表はプリセットの値、明るさは共通）
    LANDMARK_TABLE, LANDMARK_BRIGHTNESS,

    // 画面（GS の平均・ETA の平均速度はプリセットの値。表示モードは設定画面にない）
    GS_AVERAGE, ETA_AVERAGE, ETA_FACTOR,
    UI_COLOR, MAP_COLOR, BUTTON_OPACITY, NUMBERS_OPACITY, OWNSHIP_POSITION, SCREEN_BRIGHTNESS_1, SCREEN_BRIGHTNESS_2,

    // WP（共通の値）
    WP_BUTTONS, HUD_WP_COUNT,

    // 距離環と軌跡（TRACK_COLOR・TRACK_BRIGHTNESS は軌跡の欄）
    RING_BRIGHTNESS, RING_LABEL_SIZE, TRACK_COLOR, TRACK_BRIGHTNESS,
    // 予測の距離環（プリセットの値。距離環と軌跡の欄の、シアンの線の囲み「予測の距離環」）: 全体の ON / OFF と 5 本の枠
    PREDICT_RINGS_GROUP, PREDICT_RINGS, PREDICT_RING_STYLE, PREDICT_TEXT_SIZE, PREDICT_KEEP_RING,
    // WP の環（プリセットの値。予測の距離環の囲みのすぐ下。前の次の WP の環・WP 中心の環をまとめた）
    WP_RING,
    // 高度の表示: 囲み・全体・部品 7 つ・目盛り（自動 / 手動）・最小の幅・自動の秒数・手動の幅・矢印の秒数・振れ幅・警告の高さ
    ALT_TAPE_GROUP, ALT_TAPE, ALT_TAPE_TAPE, ALT_TAPE_VS_BAR, ALT_TAPE_ARROW, ALT_TAPE_WP, ALT_TAPE_GROUND, ALT_TAPE_SEA, ALT_TAPE_WARN,
    ALT_TAPE_SCALE, ALT_TAPE_MIN_SPAN, ALT_TAPE_AUTO_SEC, ALT_TAPE_SPAN, ALT_TAPE_ARROW_SEC, ALT_TAPE_VS_FULL, ALT_TAPE_WARN_M,
    PREDICT_RING_1, PREDICT_RING_2, PREDICT_RING_3, PREDICT_RING_4, PREDICT_RING_5,
    PREDICT_RING_6, PREDICT_RING_7, PREDICT_RING_8, PREDICT_RING_9, PREDICT_RING_10,
    // 軌跡の点の間隔・軌跡のなめらかさ。プリセットの値
    TRACK_STEP, TRACK_SMOOTH,
    // 軌跡の共通の値: 通った跡の色・軌跡の線の太さ（TRACK_WIDTH は読み込んだ軌跡の太さ、TRAIL_WIDTH は通った跡の太さ）
    TRAIL_COLOR, TRACK_WIDTH, TRAIL_WIDTH,

    // 再生（共通の値）: コマ送りに入る長押しの時間・コマ送りの秒数
    SEEK_STEP_PRESS, SEEK_STEP_SEC,

    // 音（共通の値）: WP の音の全体・音量・ほかの音を小さくする・画面を離れている間も・10 枠・無音の調整
    WP_SOUND, SOUND_VOLUME, SOUND_DUCK, SOUND_BACKGROUND,
    SOUND_SLOT_1, SOUND_SLOT_2, SOUND_SLOT_3, SOUND_SLOT_4, SOUND_SLOT_5,
    SOUND_SLOT_6, SOUND_SLOT_7, SOUND_SLOT_8, SOUND_SLOT_9, SOUND_SLOT_10,
    SOUND_LEAD_BLUETOOTH, SOUND_LEAD_SPEAKER, SOUND_TAIL,

    // その他（開発者モードと、ON のときの「回数を 0 に戻す」。端末の設定で、設定ファイルには入れない）
    // 開発者モードが ON のときの版の表示（前に使っていた版・最後に起動した版。見るだけ）
    KEEP_SCREEN_ON, KEEP_SCREEN_AFTER, APP_LANGUAGE, DEV_MODE, DEV_RESET_COUNTS, DEV_VERSIONS,

    // 高度の表示の共通の値: 高度のテープの塗りの濃さ。目盛りの文字の大きさ・印の文字の大きさ
    ALT_FILL, ALT_LABEL_SIZE, ALT_MARK_SIZE,

    // 設定ファイル: 今の設定ファイルの名前・コメント・書き出す・複製する・一覧と読み込み
    SETTINGS_FILE,

    // 権限・情報・データの出典
    PERMISSIONS, ABOUT, SOURCES,
}

/**
 * セクションの中身（並びは 共通 → プリセット → 試験）: 上に共通の値（common。小見出し「共通の値」。
 * 小さな見出しのまとまり commonGroups はそのあと）、次に今のプリセットの値（preset。小見出し「自動車の値」など）、
 * いちばん下に試験の表示（experimental。小見出し「試験」。プリセットの値）。
 * それぞれの「細かい調整」（commonFine・presetFine）は、そのまとまりの最後に小さな見出しで続ける。値でない項目（権限・情報）は plain（小見出しなし）。
 * ないまとまりの小見出しは出さない
 */
data class SettingsSectionDef(
    val id: SettingsSectionId,
    val common: List<SettingKey> = emptyList(),
    val commonGroups: List<SettingsGroup> = emptyList(),
    val commonFine: List<SettingKey> = emptyList(),
    val preset: List<SettingKey> = emptyList(),
    val presetFine: List<SettingKey> = emptyList(),
    val experimental: List<SettingKey> = emptyList(),
    val plain: List<SettingKey> = emptyList(),
) {
    /** 共通の値のまとまりがあるか（小見出し「共通の値」を出すか） */
    val hasCommon: Boolean get() = common.isNotEmpty() || commonGroups.isNotEmpty() || commonFine.isNotEmpty()

    /** 共通の値の項目（並びのとおり。囲みはない） */
    val commonItems: List<SettingKey> get() = common + commonGroups.flatMap { it.items } + commonFine

    /** この欄の全部の項目（並びのとおり。囲みの中の項目も入れる） */
    val allItems: List<SettingKey>
        get() = (commonItems + preset + presetFine + experimental + plain).flatMap { k -> listOf(k) + SettingsOutline.boxItems(k) }
}

object SettingsOutline {

    /** 測位と方位の囲み: GPS の向き（止める / 戻す速度・方位精度の上限）と、位置から求める向き（向きを求める距離） */
    val GPS_BOX_ITEMS = listOf(SettingKey.HOLD_ENTER, SettingKey.HOLD_EXIT, SettingKey.MAX_GPS_BEARING_ACC)
    val TRK_BOX_ITEMS = listOf(SettingKey.TRACK_DISTANCE)

    /**
     * 予測の距離環の囲み: 全体の ON / OFF と、OFF のとき薄くする項目（画面に 1 本残す・次の WP の環・
     * 10 本の枠（1〜10 本目。この順が PredictRing の枠の番号））。その前に 形（時間の環 / 距離環に分）・文字の大きさ
     */
    val PREDICT_RING_SLOT_ITEMS = listOf(
        SettingKey.PREDICT_RING_1, SettingKey.PREDICT_RING_2, SettingKey.PREDICT_RING_3, SettingKey.PREDICT_RING_4, SettingKey.PREDICT_RING_5,
        SettingKey.PREDICT_RING_6, SettingKey.PREDICT_RING_7, SettingKey.PREDICT_RING_8, SettingKey.PREDICT_RING_9, SettingKey.PREDICT_RING_10,
    )
    val PREDICT_RINGS_DETAIL_ITEMS = listOf(
        SettingKey.PREDICT_RING_STYLE, SettingKey.PREDICT_TEXT_SIZE, SettingKey.PREDICT_KEEP_RING,
    ) +
        PREDICT_RING_SLOT_ITEMS
    val PREDICT_RINGS_ITEMS = listOf(SettingKey.PREDICT_RINGS) + PREDICT_RINGS_DETAIL_ITEMS

    /**
     * 予測の距離環の囲みの中で薄く出す項目か（変えることはできる）。全体（predictRings）が OFF なら中の項目を薄くする。
     * 形が「距離環に分」のときは 1〜10 本目を薄くする（時間の環を使わない）。WP の環は囲みの外
     */
    fun predictRingsDimmed(k: SettingKey, ringsOn: Boolean, onRange: Boolean): Boolean = when (k) {
        SettingKey.PREDICT_RINGS -> false
        in PREDICT_RING_SLOT_ITEMS -> !ringsOn || onRange
        else -> !ringsOn
    }

    /**
     * 高度の表示の囲み（試験ではなく、高度の表示の欄のプリセットの値）: 全体の ON / OFF、部品の ON / OFF 7 つ、目盛り（自動 / 手動）と幅・秒数、矢印の秒数・振れ幅・警告の高さ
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

    /** 巡航時の広域拡張の囲み（縮尺の欄のプリセットの値）: ON / OFF と、広域を広げる速さ・広げる段数・広げるまでの時間・戻すまでの時間 */
    val AUTO_WIDEN_ITEMS = listOf(
        SettingKey.AUTO_WIDEN, SettingKey.AUTO_WIDEN_SPEED, SettingKey.AUTO_WIDEN_STEPS, SettingKey.AUTO_WIDEN_SEC, SettingKey.AUTO_WIDEN_BACK_SEC,
    )

    /** 巡航時の広域拡張の囲みの中で薄く出す項目か（変えることはできる）: OFF なら ON / OFF のほかを薄くする */
    fun autoWidenDimmed(k: SettingKey, on: Boolean): Boolean = k != SettingKey.AUTO_WIDEN && !on

    /** 音の欄の 10 枠（この順が WpSoundSlot の枠の番号）・無音の調整の 3 つと、全体（WP の音）が OFF のとき薄く出す項目 */
    val SOUND_SLOT_ITEMS = listOf(
        SettingKey.SOUND_SLOT_1, SettingKey.SOUND_SLOT_2, SettingKey.SOUND_SLOT_3, SettingKey.SOUND_SLOT_4, SettingKey.SOUND_SLOT_5,
        SettingKey.SOUND_SLOT_6, SettingKey.SOUND_SLOT_7, SettingKey.SOUND_SLOT_8, SettingKey.SOUND_SLOT_9, SettingKey.SOUND_SLOT_10,
    )
    val SOUND_SILENCE_ITEMS = listOf(SettingKey.SOUND_LEAD_BLUETOOTH, SettingKey.SOUND_LEAD_SPEAKER, SettingKey.SOUND_TAIL)
    val SOUND_DETAIL_ITEMS = setOf(SettingKey.SOUND_VOLUME, SettingKey.SOUND_DUCK, SettingKey.SOUND_BACKGROUND) + SOUND_SLOT_ITEMS + SOUND_SILENCE_ITEMS

    /** 音の欄で薄く出す項目か（変えることも試し聞きもできる）: 「WP の音」が OFF なら、ほかを薄くする */
    fun soundDimmed(k: SettingKey, on: Boolean): Boolean = !on && k in SOUND_DETAIL_ITEMS

    val BOXES = setOf(SettingKey.GPS_BOX, SettingKey.TRK_BOX, SettingKey.AUTO_WIDEN_GROUP, SettingKey.PREDICT_RINGS_GROUP, SettingKey.ALT_TAPE_GROUP)

    /** 囲みの中の項目（囲みでなければ空） */
    fun boxItems(k: SettingKey): List<SettingKey> = when (k) {
        SettingKey.GPS_BOX -> GPS_BOX_ITEMS
        SettingKey.TRK_BOX -> TRK_BOX_ITEMS
        SettingKey.AUTO_WIDEN_GROUP -> AUTO_WIDEN_ITEMS
        SettingKey.PREDICT_RINGS_GROUP -> PREDICT_RINGS_ITEMS
        SettingKey.ALT_TAPE_GROUP -> ALT_TAPE_ITEMS
        else -> emptyList()
    }

    /**
     * 欄と項目の並び。どの欄も 共通の値 → プリセットの値 → 試験 の順
     */
    val SECTIONS: List<SettingsSectionDef> = listOf(
        // A 設定ファイル（いちばん上）
        SettingsSectionDef(SettingsSectionId.FILES, plain = listOf(SettingKey.SETTINGS_FILE)),
        // B 数値の表示（前の画面）: 共通は ARC の自機の位置、プリセットは GS の平均・ETA の平均速度・進み具合の係数
        SettingsSectionDef(
            SettingsSectionId.NUMBERS,
            common = listOf(SettingKey.OWNSHIP_POSITION),
            preset = listOf(SettingKey.GS_AVERAGE, SettingKey.ETA_AVERAGE, SettingKey.ETA_FACTOR),
        ),
        // C 縮尺
        SettingsSectionDef(
            SettingsSectionId.RANGE,
            common = listOf(SettingKey.PAN_RETURN),
            preset = listOf(
                SettingKey.RANGE_STEPS, SettingKey.INITIAL_RANGE, SettingKey.AUTO_ON_START, SettingKey.AUTO_MIN, SettingKey.AUTO_MAX,
                SettingKey.AUTO_WIDEN_GROUP,
            ),
            presetFine = listOf(SettingKey.ZOOM_IN_DELAY, SettingKey.HOLD_AFTER_WP, SettingKey.ZOOM_IN_RATIO),
        ),
        // D 地図（線の太さ・明るさは見え方の欄）
        SettingsSectionDef(SettingsSectionId.MAP, common = listOf(SettingKey.BASE_MAP), preset = listOf(SettingKey.MAP_TABLE)),
        // E ランドマーク（明るさは見え方の欄）
        SettingsSectionDef(SettingsSectionId.LANDMARKS, preset = listOf(SettingKey.LANDMARK_TABLE)),
        // F WP: 共通は WP ボタン列に見せる数・HUD に描く数、プリセットは WP の環
        SettingsSectionDef(
            SettingsSectionId.WP,
            common = listOf(SettingKey.WP_BUTTONS, SettingKey.HUD_WP_COUNT),
            preset = listOf(SettingKey.WP_RING),
        ),
        // G 到達の判定
        SettingsSectionDef(
            SettingsSectionId.REACH,
            preset = listOf(
                SettingKey.ARRIVAL_RADIUS, SettingKey.SIDE_PASS, SettingKey.SIDE_PASS_MAX, SettingKey.SIDE_PASS_DEPART, SettingKey.SIDE_PASS_MIN_SPEED,
                SettingKey.PASS_DETECTION, SettingKey.PASS_MAX, SettingKey.PASS_DEPART, SettingKey.PASS_HOLD,
            ),
        ),
        // H 予測: プリセットは予測の距離環の囲み
        SettingsSectionDef(
            SettingsSectionId.PREDICT,
            preset = listOf(SettingKey.PREDICT_RINGS_GROUP),
        ),
        // I 高度の表示: 共通は AGL のマイナス・標高オフセット・塗りの濃さ、プリセットは高度の表示の囲み
        SettingsSectionDef(
            SettingsSectionId.ALT,
            common = listOf(SettingKey.AGL_NEGATIVE, SettingKey.ALT_OFFSET, SettingKey.ALT_FILL, SettingKey.ALT_LABEL_SIZE, SettingKey.ALT_MARK_SIZE),
            preset = listOf(SettingKey.ALT_TAPE_GROUP),
        ),
        // J 軌跡（前の距離環と軌跡）: 共通は 読み込んだ軌跡の色・明るさ・太さ、通った跡の色・太さ
        // プリセットは軌跡の点の間隔・軌跡のなめらかさ
        SettingsSectionDef(
            SettingsSectionId.TRACK,
            common = listOf(SettingKey.TRACK_COLOR, SettingKey.TRACK_BRIGHTNESS, SettingKey.TRACK_WIDTH, SettingKey.TRAIL_COLOR, SettingKey.TRAIL_WIDTH),
            preset = listOf(SettingKey.TRACK_STEP, SettingKey.TRACK_SMOOTH),
        ),
        // 再生: シークバーのコマ送りの 2 つ（共通の値）
        SettingsSectionDef(SettingsSectionId.REPLAY, common = listOf(SettingKey.SEEK_STEP_PRESS, SettingKey.SEEK_STEP_SEC)),
        // K 見え方: 共通の値を 画面の明るさ・色・不透明度・明るさ・大きさと太さ の小さな見出しで分ける（軌跡の色・明るさは軌跡の欄）
        SettingsSectionDef(
            SettingsSectionId.LOOK,
            commonGroups = listOf(
                SettingsGroup(SettingsGroupId.SCREEN, listOf(SettingKey.SCREEN_BRIGHTNESS_1, SettingKey.SCREEN_BRIGHTNESS_2)),
                SettingsGroup(SettingsGroupId.COLOR, listOf(SettingKey.UI_COLOR, SettingKey.MAP_COLOR)),
                SettingsGroup(SettingsGroupId.OPACITY, listOf(SettingKey.BUTTON_OPACITY, SettingKey.NUMBERS_OPACITY)),
                SettingsGroup(
                    SettingsGroupId.BRIGHTNESS,
                    listOf(SettingKey.MAP_LINE_BRIGHTNESS, SettingKey.LANDMARK_BRIGHTNESS, SettingKey.RING_BRIGHTNESS),
                ),
                SettingsGroup(SettingsGroupId.SIZE, listOf(SettingKey.MAP_LINE_WIDTH, SettingKey.RING_LABEL_SIZE)),
            ),
        ),
        // 音: WP の音の 4 つと 10 枠・無音の調整（共通の値）
        SettingsSectionDef(
            SettingsSectionId.SOUND,
            common = listOf(SettingKey.WP_SOUND, SettingKey.SOUND_VOLUME, SettingKey.SOUND_DUCK, SettingKey.SOUND_BACKGROUND),
            commonGroups = listOf(SettingsGroup(SettingsGroupId.SOUND_SLOTS, SOUND_SLOT_ITEMS), SettingsGroup(SettingsGroupId.SOUND_SILENCE, SOUND_SILENCE_ITEMS)),
        ),
        // L 測位と方位: 共通は裏に回ったあとも位置を取る時間と、細かい調整の 2 つ。プリセットは方位の出し方と 2 つの囲み
        SettingsSectionDef(
            SettingsSectionId.POSITION_HEADING,
            common = listOf(SettingKey.BACKGROUND_GPS),
            commonFine = listOf(SettingKey.MAX_GPS_ACC, SettingKey.NO_FIX_TIMEOUT),
            preset = listOf(SettingKey.HEADING_METHOD, SettingKey.GPS_BOX, SettingKey.TRK_BOX),
        ),
        // M その他（開発者モード。「回数を 0 に戻す」は開発者モードが ON のときだけ出す）
        SettingsSectionDef(
            SettingsSectionId.OTHER,
            common = listOf(
                SettingKey.KEEP_SCREEN_ON, SettingKey.KEEP_SCREEN_AFTER, SettingKey.APP_LANGUAGE,
                SettingKey.DEV_MODE, SettingKey.DEV_RESET_COUNTS, SettingKey.DEV_VERSIONS,
            ),
        ),
        // N 権限・情報・データの出典
        SettingsSectionDef(SettingsSectionId.INFO, plain = listOf(SettingKey.PERMISSIONS, SettingKey.ABOUT, SettingKey.SOURCES)),
    )

    // ---- 選んだ欄----

    /** 初めて設定画面を開いたときの欄 */
    val DEFAULT_SECTION = SettingsSectionId.NUMBERS

    /**
     * 印の説明（凡例）の行（「凡例」で出すダイアログの中だけ。画面には出さない）。
     * 「凡例」は上の固定の部分の 2 行目の右の端（並びは core/view の SettingsTopLayout）。
     * ダイアログには「変更はすぐ画面に反映され、保存されます。」の文も出す
     */
    enum class LegendMark { DEFAULT, SELECTED, CHANGED_PRESET, CHANGED_COMMON }

    val LEGEND: List<LegendMark> = LegendMark.entries

    /** 設定画面に出す欄（目次で選んだ欄だけ。選んでもスクロールしない・短い欄の下を空けない） */
    fun shown(selected: SettingsSectionId): List<SettingsSectionDef> = SECTIONS.filter { it.id == selected }

    /** 最後に選んだ欄を保存の文字から読む（覚えがない・知らない名前なら DEFAULT_SECTION） */
    fun decodeSection(s: String?): SettingsSectionId = SettingsSectionId.entries.firstOrNull { it.key == s?.trim() } ?: DEFAULT_SECTION

    /** 項目の名前の横に出す回数の文字（開発者モードが ON で 1 以上のとき「×3」） */
    fun countLabel(devMode: Boolean, n: Int): String? = if (devMode) ChangeCounts.label(n) else null

    /** 開発者モードが ON のときだけ出す項目（「回数を 0 に戻す」・版の表示） */
    val DEV_ONLY = setOf(SettingKey.DEV_RESET_COUNTS, SettingKey.DEV_VERSIONS)

    /** 項目を出すか（開発者モードだけの項目は ON のとき） */
    fun shownItem(k: SettingKey, devMode: Boolean): Boolean = k !in DEV_ONLY || devMode

    /** メイン画面の ⚙ の長押しで開発用の画面を開くか（開発者モードが ON のとき。OFF では何も起きない） */
    fun debugOnLongPress(devMode: Boolean): Boolean = devMode

    /**
     * 使う縮尺の初期値の短い書き方（「（初期値：全部）」「（初期値：25〜2.5k）」）: 全部の段なら null（「全部」と書く）、
     * そうでなければ いちばん詳細の段と いちばん広域の段の組 [km]
     */
    fun rangeStepsSpan(stepsKm: List<Double>): Pair<Double, Double>? =
        if (RangeAuto.ALL_STEPS_KM.all { a -> stepsKm.any { abs(it - a) < 1e-9 } }) null else stepsKm.min() to stepsKm.max()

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
