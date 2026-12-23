package io.github.eightbrows.navhud.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.settings.SettingsGroupId
import io.github.eightbrows.navhud.core.settings.SettingsSectionId
import io.github.eightbrows.navhud.core.settings.SettingsState
import io.github.eightbrows.navhud.core.settings.SettingsTag
import io.github.eightbrows.navhud.core.settings.SettingsView
import io.github.eightbrows.navhud.core.view.HudFormat
import java.util.Locale

// 移動のプリセットの名前と色（presetName・presetColor）は PresetLabels.kt（メイン画面の上部バーでも使う）

@Composable
internal fun sectionTitle(id: SettingsSectionId): String = stringResource(
    when (id) {
        SettingsSectionId.POSITION_HEADING -> R.string.sec_position_heading
        SettingsSectionId.REACH -> R.string.sec_reach
        SettingsSectionId.RANGE -> R.string.sec_range
        SettingsSectionId.WP -> R.string.sec_wp
        SettingsSectionId.NUMBERS -> R.string.sec_numbers
        SettingsSectionId.TRACK -> R.string.sec_track
        SettingsSectionId.REPLAY -> R.string.sec_replay
        SettingsSectionId.MAP -> R.string.sec_map
        SettingsSectionId.LANDMARKS -> R.string.sec_landmarks
        SettingsSectionId.ALT -> R.string.sec_alt
        SettingsSectionId.PREDICT -> R.string.sec_predict
        SettingsSectionId.LOOK -> R.string.sec_look
        SettingsSectionId.SOUND -> R.string.sec_sound
        SettingsSectionId.OTHER -> R.string.sec_other
        SettingsSectionId.FILES -> R.string.sec_files
        SettingsSectionId.INFO -> R.string.sec_info
    },
)

/** 見え方と音の欄の小さな見出し */
@Composable
internal fun groupTitle(id: SettingsGroupId): String = stringResource(
    when (id) {
        SettingsGroupId.SCREEN -> R.string.group_screen
        SettingsGroupId.COLOR -> R.string.group_color
        SettingsGroupId.OPACITY -> R.string.group_opacity
        SettingsGroupId.BRIGHTNESS -> R.string.group_brightness
        SettingsGroupId.SIZE -> R.string.group_size
        SettingsGroupId.SOUND_SLOTS -> R.string.group_sound_slots
        SettingsGroupId.SOUND_SILENCE -> R.string.group_sound_silence
    },
)

/** 小さな見出しのすぐ下の説明（あるものだけ） */
@Composable
internal fun groupNote(id: SettingsGroupId): String? = if (id == SettingsGroupId.SOUND_SILENCE) stringResource(R.string.group_sound_silence_note) else null

/** 絞り込みの名前（ボタンと、絞り込みの枠の見出し） */
@Composable
internal fun filterTitle(v: SettingsView): String = when (v) {
    is SettingsView.Section -> sectionTitle(v.id)
    is SettingsView.Tag -> stringResource(
        when (v.tag) {
            SettingsTag.LOOK -> R.string.filter_tag_look
            SettingsTag.WP -> R.string.filter_tag_wp
            SettingsTag.ALT -> R.string.filter_tag_alt
            SettingsTag.PREDICT -> R.string.filter_tag_predict
        },
    )
    is SettingsView.State -> stringResource(
        when (v.state) {
            SettingsState.CHANGED -> R.string.filter_changed
            SettingsState.NEW -> R.string.filter_new
        },
    )
}

/** 地図・ランドマークの表の列の見出し: OFF ／ 〜5k ／ 〜10k ／ 〜25k ／ 〜50k ／ 〜100k（SettingsOutline.TABLE_COLUMNS の順） */
@Composable
internal fun mapRangeLabel(r: MapRange): String = stringResource(
    when (r) {
        MapRange.OFF -> R.string.map_range_off
        MapRange.UPTO_5KM -> R.string.map_range_5
        MapRange.UPTO_10KM -> R.string.map_range_10
        MapRange.UPTO_25KM -> R.string.map_range_25
        MapRange.UPTO_50KM -> R.string.map_range_50
        MapRange.UPTO_100KM -> R.string.map_range_100
    },
)

internal fun mapItemLabel(item: MapItem): Int = when (item) {
    MapItem.COASTLINE -> R.string.map_item_coastline
    MapItem.PREF_BOUNDARY -> R.string.map_item_pref_boundary
    MapItem.MUNI_BOUNDARY -> R.string.map_item_muni_boundary
    MapItem.MOTORWAY -> R.string.map_item_motorway
    MapItem.OTHER_MOTORWAY -> R.string.map_item_other_motorway
    MapItem.NATIONAL_ROAD -> R.string.map_item_national_road
    MapItem.PREF_ROAD -> R.string.map_item_pref_road
    MapItem.SHINKANSEN -> R.string.map_item_shinkansen
    MapItem.RAILWAY -> R.string.map_item_railway
    MapItem.WATER -> R.string.map_item_water
    MapItem.FERRY -> R.string.map_item_ferry
}

internal fun landmarkLabel(item: LandmarkItem): Int = when (item) {
    LandmarkItem.AIRPORT_CIVIL_LARGE -> R.string.landmark_airport_civil_large
    LandmarkItem.AIRPORT_CIVIL_SMALL -> R.string.landmark_airport_civil_small
    LandmarkItem.AIRPORT_MIL_LARGE -> R.string.landmark_airport_mil_large
    LandmarkItem.AIRPORT_MIL_SMALL -> R.string.landmark_airport_mil_small
    LandmarkItem.AIRPORT_AREA -> R.string.landmark_airport_area
    LandmarkItem.AIRPORT_CODE -> R.string.landmark_airport_code
    LandmarkItem.RUNWAY -> R.string.landmark_runway
    LandmarkItem.RUNWAY_EXT -> R.string.landmark_runway_ext
    LandmarkItem.PEAK_HIGH -> R.string.landmark_peak_high
    LandmarkItem.PEAK_MID -> R.string.landmark_peak_mid
    LandmarkItem.PEAK_LOW -> R.string.landmark_peak_low
}

// ---- 値の文字。数値は端末の言語によらず同じ書き方（Locale.US）で文字にしてから、言語ごとの単位の書き方に入れる ----

internal fun kmh(kmh: Int) = "$kmh km/h"

internal fun deg(d: Float) = "%.0f°".format(Locale.US, d)

/** m/s（高度の表示の V/S の振れ幅。0.2 → 「0.2 m/s」、2.0 → 「2 m/s」） */
internal fun mps(v: Double) = (if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()) + " m/s"

@Composable
internal fun seconds(sec: Int) = stringResource(R.string.value_seconds, sec.toString())

/** ミリ秒の値を秒で（コマ送りに入る長押しの時間・音の無音の長さ。800 → 「0.8 秒」） */
@Composable
internal fun secondsOf(ms: Int) = stringResource(R.string.value_seconds, "%.1f".format(Locale.US, ms / 1000f))

/** 分（予測の距離環。「30 分」「30 min」） */
@Composable
internal fun minutes(min: Int) = stringResource(R.string.value_minutes, min.toString())

internal fun pct(p: Int) = "$p%"

/** 進み具合の係数の文字（0.60 の形） */
internal fun factor(f: Double) = "%.2f".format(Locale.US, f)

/** % の選ぶボタン（「70%」など） */
internal fun percentChoices(values: List<Int>): List<Pair<String, Int>> = values.map { pct(it) to it }

// 設定画面の距離は、m は数字だけ、km は「k」（距離環の文字と同じ書き方）
internal fun meters(m: Number) = "%.0f".format(Locale.US, m.toDouble())

/** 縮尺の段 [m] の表示: 自機から 1 つ目の距離環の距離（段の 1/2）を、距離環の文字と同じ書き方で（25 / 250 / 2.5k / 100k） */
internal fun r1Label(rangeM: Double) = HudFormat.ringLabel(rangeM / 2)

@Composable
internal fun count(n: Int) = stringResource(R.string.value_count, n.toString())
