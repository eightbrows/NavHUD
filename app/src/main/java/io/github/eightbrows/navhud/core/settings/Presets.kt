package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.nav.LandmarkItem
import io.github.eightbrows.navhud.core.nav.MapItem
import io.github.eightbrows.navhud.core.nav.MapRange

/**
 * 移動のプリセットの決まり（20261121-D03）。Android に依存しない。
 *
 * - どのプリセットも値を変えられる。変えたかどうかは、自動車は自動車の初期値、歩行は歩行の初期値、
 *   カスタムは元（自動車・歩行・航空機のどれか）の初期値と比べる（コピーで今の値を写したときも、写した値を元の初期値と比べる。20261215-D01 に確かめた）。共通の値はアプリの初期値（NavSettings()）と比べる。
 * - 端末には初期値から変えた所だけを保存する（SettingsCodec）。変えていない項目は、アプリの初期値が変わったら新しい値に付いていく。
 * - 初期値と同じ値に戻せば、変えた所ではなくなる（いつも初期値と比べるので、別に覚えない）。
 */

/**
 * 比べる初期値。ふだんは CURRENT（アプリの初期値）。テストでは差し替えて、初期値が変わったときの付いていき方を確かめる
 * @param common 共通の値の初期値（プリセットの値の所は使わない）
 * @param car 自動車の初期値
 * @param walk 歩行の初期値
 * @param air 航空機の初期値（20261212-D08）
 */
data class SettingsDefaults(val common: NavSettings, val car: PresetValues, val walk: PresetValues, val air: PresetValues = PresetValues.AIR) {
    /** 元のプリセット（自動車・歩行・航空機）の初期値 */
    fun of(base: TravelMode): PresetValues = when (base) {
        TravelMode.WALK -> walk
        TravelMode.AIR -> air
        else -> car
    }

    /** 初期値のままの設定（全部のプリセットが初期値、自動車を選んでいる） */
    fun initialSettings(): NavSettings = common.copy(
        carPreset = car,
        walkPreset = walk,
        airPreset = air,
        customPresets = List(3) { car },
        customBase = List(3) { TravelMode.CAR },
        customCopied = List(3) { false },
        travelMode = TravelMode.CAR,
    ).selectTravelMode(TravelMode.CAR)

    companion object {
        val CURRENT: SettingsDefaults by lazy { SettingsDefaults(NavSettings(), PresetValues.CAR, PresetValues.WALK, PresetValues.AIR) }
    }
}

/** そのプリセットの元（自動車・歩行・航空機はそのもの、カスタムは customBase） */
fun NavSettings.baseOf(m: TravelMode): TravelMode = when (m) {
    TravelMode.CAR, TravelMode.WALK, TravelMode.AIR -> m
    else -> customBase.getOrNull(m.customIndex!!) ?: TravelMode.CAR
}

/** そのプリセットと比べる初期値（元の初期値） */
fun NavSettings.defaultPresetOf(m: TravelMode, d: SettingsDefaults = SettingsDefaults.CURRENT): PresetValues = d.of(baseOf(m))

/**
 * 今のプリセットの初期値を入れた NavSettings（設定画面の「（初期値：…）」と、変えた値の強調に使う）。
 * プリセットの値の所は今のプリセットの元の初期値、共通の値の所はアプリの初期値
 */
fun NavSettings.defaultsForDisplay(d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings =
    d.common.copy(travelMode = travelMode, customBase = customBase).withPreset(travelMode, defaultPresetOf(travelMode, d))

/**
 * プリセットの値の 1 つ 1 つ（変えた所の数を数える単位）。設定の表（SettingsTable.PRESET）の行と、地図の項目の表・ランドマークの表の行。
 * 名前は保存の名前（表の行は「mapItems.MOTORWAY」「landmarks.PEAK_HIGH」）。方位を止める / 戻す速度は 2 つ、予測の距離環の枠は ON / OFF と分の 2 つ
 */
object PresetFields {
    val ALL: List<Pair<String, (PresetValues) -> Any?>> =
        SettingsTable.PRESET.map { f -> f.name to { p: PresetValues -> f.valueOf(p) } } +
            MapItem.entries.map { item -> "mapItems.${item.name}" to { p: PresetValues -> p.mapItems[item] ?: MapRange.OFF } } +
            LandmarkItem.entries.map { item -> "landmarks.${item.name}" to { p: PresetValues -> p.landmarks[item] ?: MapRange.OFF } }
}

/** base（初期値）と比べて変えた所の名前（PresetFields の名前）。 */
fun PresetValues.changesFrom(base: PresetValues): List<String> = PresetFields.ALL.filter { (_, get) -> get(this) != get(base) }.map { it.first }

/** そのプリセットの変えた所の数（元の初期値と比べる）。 */
fun NavSettings.changedCount(m: TravelMode, d: SettingsDefaults = SettingsDefaults.CURRENT): Int =
    presetOf(m).changesFrom(defaultPresetOf(m, d)).size

/**
 * 共通の値の変えた所の数（アプリの初期値と比べる。20261121-D04）。
 * 表示言語（NavSettings の外。初期値は端末に合わせる）も、設定画面で共通の値として強調するので数に入れる
 */
fun NavSettings.commonChangedCount(language: LanguageMode = LanguageMode.SYSTEM, d: SettingsDefaults = SettingsDefaults.CURRENT): Int =
    SettingsCodec.commonChanges(this, d).size + if (language != LanguageMode.SYSTEM) 1 else 0

/**
 * 確かめの枠の種類（20261121-D04 で、設定画面の決まりを core に移した）。
 * RESET_PRESET: 自動車・歩行・航空機を初期値に戻す、RESET_CUSTOM: カスタムを自動車・歩行・航空機のどれかの初期値に、
 * RESET_COMMON: 共通の値（と表示言語）を初期値に戻す（20261214-D03）、COPY_OVERWRITE: コピーで変えた所を消すときの確かめ。
 * 前の RESET_ALL（設定画面のいちばん下の「設定を初期値に戻す」）は 20261214-D03 でなくした
 */
enum class ConfirmKind { RESET_PRESET, RESET_CUSTOM, RESET_COMMON, COPY_OVERWRITE }

/**
 * 設定画面の上の左の札（選んでいるプリセットの「変えた所 N」）を長押ししたときの確かめ（20261214-D03。前は帯の「初期値に戻す」）。
 * 変えた所がなければ null（「初期値」の札は長押ししても何もしない）。カスタムは元を選ぶ確かめ
 */
fun NavSettings.presetResetConfirm(): ConfirmKind? = when {
    changedCount(travelMode) == 0 -> null
    travelMode.customIndex != null -> ConfirmKind.RESET_CUSTOM
    else -> ConfirmKind.RESET_PRESET
}

/** 右の札（共通の「変えた所 N」）を長押ししたときの確かめ（20261214-D03）。変えた所（表示言語も数える）がなければ null */
fun NavSettings.commonResetConfirm(language: LanguageMode = LanguageMode.SYSTEM): ConfirmKind? =
    if (commonChangedCount(language) > 0) ConfirmKind.RESET_COMMON else null

/** コピーで今の値を入れるときの確かめ。そのカスタムに変えた所があれば上書きの確かめ、なければ null（そのまま入れる） */
fun NavSettings.copyConfirm(m: TravelMode): ConfirmKind? = if (changedCount(m) > 0) ConfirmKind.COPY_OVERWRITE else null

/**
 * 共通の値を初期値に戻す（20261214-D03）。プリセットの値（自動車・歩行・航空機・カスタムとその元）と選んでいるプリセットは変えない。
 * 表示言語は NavSettings の外なので、呼ぶ側が「端末に合わせる」に戻す
 */
fun NavSettings.resetCommon(d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings = d.common.copy(
    travelMode = travelMode,
    customPresets = customPresets,
    carPreset = carPreset,
    walkPreset = walkPreset,
    airPreset = airPreset,
    customBase = customBase,
    customCopied = customCopied,
)

/** 自動車・歩行を初期値に戻す（共通の値・ほかのプリセットは変えない）。カスタムは resetCustom を使う */
fun NavSettings.resetPreset(m: TravelMode, d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings {
    require(m in TravelMode.FIXED)
    return withPreset(m, d.of(m))
}

/** カスタムを、元 base（自動車・歩行・航空機）の初期値にする（変えた所は消える。元も base になる） */
fun NavSettings.resetCustom(m: TravelMode, base: TravelMode, d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings {
    val i = m.customIndex!!
    require(base in TravelMode.FIXED)
    return copy(
        customBase = customBase.toMutableList().also { it[i] = base },
        customCopied = customCopied.toMutableList().also { it[i] = false },
    ).withPreset(m, d.of(base))
}

/**
 * カスタムに、今の自動車・歩行・航空機の値（変えた所も含めて）を入れる。元はそのプリセットになり、写した値の変えた所は
 * 元の初期値と比べて数える（画面の元の名前は「（航空機）」。20261215-D01 から「今の」は付けない）
 */
fun NavSettings.copyToCustom(m: TravelMode, src: TravelMode): NavSettings {
    val i = m.customIndex!!
    require(src in TravelMode.FIXED)
    return copy(
        customBase = customBase.toMutableList().also { it[i] = src },
        customCopied = customCopied.toMutableList().also { it[i] = true },
    ).withPreset(m, presetOf(src))
}

/**
 * 全部のプリセットと共通の値を初期値にする（§6.9。20261121-D03 から。前はカスタムの値を残した）。
 * 設定画面の「設定を初期値に戻す」のボタンは 20261214-D03 でなくした（プリセットごとの・共通の「変えた所」の長押しで同じことができる）。
 * 今はテストで「初期値のままの設定」を作るのに使う
 */
fun NavSettings.resetAll(d: SettingsDefaults = SettingsDefaults.CURRENT): NavSettings = d.initialSettings()
