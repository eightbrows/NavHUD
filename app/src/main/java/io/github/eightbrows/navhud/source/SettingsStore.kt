package io.github.eightbrows.navhud.source

import android.content.Context
import androidx.core.content.edit
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.ChangeCounts
import io.github.eightbrows.navhud.core.settings.LaunchVersions
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.VersionMemory

/** 設定の保存（SharedPreferences）。値の変換は SettingsCodec。 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): NavSettings {
        // もう使わない値は読まずに消す（20261104-D03: RATE の窓。20261119-D03: 全体の方位を止める / 戻す速度と、D02 の移し替えの印）
        // 20261208-D01: 平均した方位線の 2 つ（プリセットごと）も読まずに消す
        // 20261211-D02: 次の WP の環・WP 中心の環は、読んで WP の環（wpRing）に移してから消し、移した値を保存し直す
        val obsolete = prefs.all.keys.filter(SettingsCodec::isObsoleteKey)
        // 20261212-D07: 設定画面のスクロール位置・閉じた欄の覚えはなくした（選んだ欄だけを出す）。残っていれば消す
        if (OLD_SCREEN_KEYS.any(prefs::contains)) prefs.edit { OLD_SCREEN_KEYS.forEach { remove(it) } }
        val saved = prefs.all.mapValues { it.value?.toString() }
        val s = SettingsCodec.decode(saved)
        // 20261217-D01: 予測の距離環の枠が前の並びの保存は、並べ直して読んだ値を新しい並びで保存し直す（並びの印も書く）
        if (obsolete.isNotEmpty() || SettingsCodec.oldRingOrder(saved)) {
            prefs.edit { obsolete.forEach { remove(it) } }
            save(s)
        }
        return s
    }

    /**
     * 保存する（20261121-D03 から初期値から変えた所だけ）。前に保存した設定の名前のうち、今回書かないもの（初期値に戻した値・
     * 前の形の全体の値・もう使わない値）は消す。設定以外の名前（INPUT・スクロール位置など）は残す
     */
    fun save(s: NavSettings) {
        val next = SettingsCodec.encode(s)
        prefs.edit {
            prefs.all.keys.filter { SettingsCodec.isSettingsKey(it) && it !in next }.forEach { remove(it) }
            next.forEach { (k, v) -> putString(k, v) }
        }
    }

    /**
     * 移動のプリセットの選択だけを書く（20261209-D04。ほかの設定ファイルを使っているとき。選択は設定ファイルで切り替えないので、
     * 自分の設定と同じ所に置く。自分の設定のほかの値は書かない）
     */
    fun saveTravelMode(m: io.github.eightbrows.navhud.core.settings.TravelMode) = prefs.edit { putString("travelMode", m.name) }

    /** 自分の設定のコメント（20261209-D04。値ではないので NavSettings の外） */
    var mineComment: String
        get() = runCatching { prefs.getString(KEY_MINE_COMMENT, null) }.getOrNull().orEmpty()
        set(v) = prefs.edit { putString(KEY_MINE_COMMENT, v) }

    /** 自分の設定の識別名（20261209-D05。値ではないので NavSettings の外。null は初期値（画面の言語の「自分」）） */
    var mineShortName: String?
        get() = runCatching { prefs.getString(KEY_MINE_SHORT, null) }.getOrNull()
        set(v) = prefs.edit { if (v == null) remove(KEY_MINE_SHORT) else putString(KEY_MINE_SHORT, v) }

    /** 使っている設定ファイルの id（20261209-D04。null は自分の設定） */
    var activeSettingsFile: String?
        get() = runCatching { prefs.getString(KEY_ACTIVE_FILE, null) }.getOrNull()
        set(v) = prefs.edit { if (v == null) remove(KEY_ACTIVE_FILE) else putString(KEY_ACTIVE_FILE, v) }

    /** INPUT（LIVE / REPLAY）。既定は LIVE。 */
    var input: SourceKind
        get() = SourceKind.entries.firstOrNull { it.name == prefs.getString(KEY_INPUT, null) } ?: SourceKind.LIVE
        set(v) = prefs.edit { putString(KEY_INPUT, v.name) }

    /**
     * 設定画面の最後に選んだ欄（20261212-D07。SettingsSectionId.key か、絞り込みの SettingsView.key。null は覚えていない）。
     * NavSettings の外なので「設定を初期値に戻す」では変わらない
     */
    var settingsSection: String?
        get() = runCatching { prefs.getString(KEY_SETTINGS_SECTION, null) }.getOrNull()
        set(v) = prefs.edit { if (v == null) remove(KEY_SETTINGS_SECTION) else putString(KEY_SETTINGS_SECTION, v) }

    /** 開発者モード（20261212-D07。端末の設定。設定ファイルには入れない。初期値 OFF） */
    var developerMode: Boolean
        get() = runCatching { prefs.getBoolean(KEY_DEV_MODE, false) }.getOrDefault(false)
        set(v) = prefs.edit { putBoolean(KEY_DEV_MODE, v) }

    /** 自端末の設定の、設定を変えた回数（20261212-D07。ChangeCounts.encode の文字） */
    var mineCounts: Map<String, Int>
        get() = ChangeCounts.decode(runCatching { prefs.getString(KEY_MINE_COUNTS, null) }.getOrNull())
        set(v) = prefs.edit { ChangeCounts.encode(v).let { s -> if (s.isEmpty()) remove(KEY_MINE_COUNTS) else putString(KEY_MINE_COUNTS, s) } }

    /**
     * 前回最後にいた位置（緯度, 経度。LIVE の Fix。20261024-D04）。次に起動したとき、位置が来るまでの地図の中心にする。
     * 覚えていなければ null。NavSettings の外なので、「設定を初期値に戻す」では変わらない
     */
    var lastPosition: Pair<Double, Double>?
        get() {
            val lat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull() ?: return null
            val lon = prefs.getString(KEY_LAST_LON, null)?.toDoubleOrNull() ?: return null
            return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
        }
        set(v) = prefs.edit {
            if (v == null) { remove(KEY_LAST_LAT); remove(KEY_LAST_LON) } else { putString(KEY_LAST_LAT, v.first.toString()); putString(KEY_LAST_LON, v.second.toString()) }
        }

    /**
     * 版の覚え（20261212-D09。端末の保存で、設定ファイルには入れない）: 起動のとき 1 回、最後に起動した版と前に使っていた版を書き換える
     * （決まりは core の VersionMemory）。hasOtherSaves は、この覚えのほかに保存があるか（hasSaves。ほかの保存を書く前に調べる）
     */
    fun recordLaunch(current: String, hasOtherSaves: Boolean): LaunchVersions {
        val stored = LaunchVersions(
            runCatching { prefs.getString(KEY_LAST_LAUNCHED, null) }.getOrNull(),
            runCatching { prefs.getString(KEY_PREV_USED, null) }.getOrNull(),
        )
        val next = VersionMemory.onLaunch(stored, hasOtherSaves, current) ?: return stored
        prefs.edit {
            putString(KEY_LAST_LAUNCHED, next.lastLaunched)
            if (next.prevUsed == null) remove(KEY_PREV_USED) else putString(KEY_PREV_USED, next.prevUsed)
        }
        return next
    }

    internal companion object {
        /** 版の覚えの名前（20261212-D09） */
        private const val KEY_LAST_LAUNCHED = "lastLaunchedVersion"
        private const val KEY_PREV_USED = "prevUsedVersion"
        private val VERSION_KEYS = setOf(KEY_LAST_LAUNCHED, KEY_PREV_USED)

        /** 版の覚えのほかに、このアプリの保存（設定・軌跡・WP の覚え）があるか（20261212-D09。前の版から上げたかの見分け） */
        fun hasSaves(context: Context): Boolean = listOf(PREFS, "replay", "waypoints").any { name ->
            context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE).all.keys.any { it !in VERSION_KEYS }
        }

        /** 設定のファイル名。表示言語の選択（AppLanguage。Android 12 以前）もここに置く */
        const val PREFS = "settings"
        private const val KEY_INPUT = "input"
        private const val KEY_SETTINGS_SECTION = "settingsSection"
        private const val KEY_DEV_MODE = "developerMode"
        private const val KEY_MINE_COUNTS = "mineChangeCounts"

        /** 前の版の設定画面の状態（20261023-D01 のスクロール位置・20261104-D02 の閉じた欄。20261212-D07 に外した） */
        val OLD_SCREEN_KEYS = listOf("settingsScrollY", "settingsClosedSections")
        private const val KEY_LAST_LAT = "lastLat"
        private const val KEY_LAST_LON = "lastLon"
        private const val KEY_MINE_COMMENT = "mineComment"
        private const val KEY_ACTIVE_FILE = "activeSettingsFile"
        private const val KEY_MINE_SHORT = "mineShortName"
    }
}
