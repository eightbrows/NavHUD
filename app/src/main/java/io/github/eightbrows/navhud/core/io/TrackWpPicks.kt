package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning

/** 軌跡の履歴の 1 行を指すもの（20261209-D06）: ファイル（URI の文字）と zip の中のセッション（zip でない・分からなければ null） */
data class TrackKey(val uri: String, val entry: String? = null)

/** 軌跡と WP を選ぶ画面の、下の一覧で選んだもの（20261209-D06） */
sealed interface WpChoice {
    /** 「WPを変えない」: 今読み込んでいる WP をそのまま使う（組は新しく作らない） */
    data object Keep : WpChoice

    /** 「WPなし」: WP を外す */
    data object None : WpChoice

    /** WP ファイルの履歴の 1 つ */
    data class File(val uri: String) : WpChoice
}

/**
 * 軌跡を選んだときに、下の一覧で自動で選ぶもの（20261209-D06）。missing は「前回の WP が見つかりません」を添えるか
 */
data class AutoWp(val choice: WpChoice, val missing: Boolean = false)

/**
 * 選び方のモード（20261212-D03。軌跡と WP を選ぶ画面の中央のブロックの切り替え。最後に選んだものを PickerMemory に覚える）:
 * HISTORY（履歴優先。初期値。軌跡を選ぶと前回組にした WP を自動で選ぶ）・SELECTION（選択優先。軌跡を選んでも WP は自動で変えない）
 */
enum class PickMode { HISTORY, SELECTION }

/**
 * 「今選んでいる」の WP（20261212-D03）: 選んでいるもの・「前回の WP が見つかりません」を添えるか・前回の組から自動で選んだか
 * （履歴優先で、組の WP ファイルか「WPなし」を選んだとき。「今選んでいる」の WP の行に「（前回の組）」を添える）
 */
data class WpPick(val choice: WpChoice, val missing: Boolean = false, val fromPair: Boolean = false)

/** 選び方のモードの決まり（20261212-D03）。Android に依存しない */
object PickModes {
    /**
     * 軌跡を選んだとき・一覧が変わったとき・モードを替えたときの WP:
     * - 自分で WP を選び直していれば（touched）、それのまま（「（前回の組）」は付けない）
     * - 選択優先は今の WP のまま（自動で変えない。「（前回の組）」も「見つかりません」も出さない）
     * - 履歴優先は TrackWpPairs.autoPick（組がなければ「WPを変えない」）。組から選べたら「（前回の組）」
     */
    fun wpFor(mode: PickMode, touched: Boolean, current: WpChoice, pair: WpChoice?, wpHistory: Collection<String>, readable: (String) -> Boolean?): WpPick {
        if (touched || mode == PickMode.SELECTION) return WpPick(current)
        val auto = TrackWpPairs.autoPick(pair, wpHistory, readable)
        return WpPick(auto.choice, auto.missing, fromPair = !auto.missing && auto.choice != WpChoice.Keep)
    }

    /** 「読み込む」で覚える組（どちらのモードでも同じ。「WPを変えない」は覚えない） */
    fun remember(pairs: TrackWpPairs, track: TrackKey, wp: WpChoice) = pairs.set(track, wp)
}

/**
 * 「読み込む」で何をするか（20261212-D06）: 軌跡の一覧の先頭の「軌跡なし」を選んでいれば、今の軌跡を外す（前の軌跡のタブの「クリア」と同じ）。
 * WP は選んだとおり（WPを変えない / WPなし / ファイル）。軌跡なしのときは組を覚えない。軌跡も軌跡なしも選んでいなければ読み込めない
 */
object PickLoad {
    /** clearTrack: 今の軌跡を外す。track: 読み込む軌跡。rememberPair: 軌跡と WP の組を覚える（「WPを変えない」は覚えない） */
    data class Plan(val clearTrack: Boolean, val track: TrackKey?, val wp: WpChoice, val rememberPair: Boolean)

    fun canLoad(track: TrackKey?, trackNone: Boolean): Boolean = trackNone || track != null

    fun plan(track: TrackKey?, trackNone: Boolean, wp: WpChoice): Plan? = when {
        trackNone -> Plan(clearTrack = true, track = null, wp = wp, rememberPair = false)
        track != null -> Plan(clearTrack = false, track = track, wp = wp, rememberPair = wp != WpChoice.Keep)
        else -> null
    }

    /** 確かめ（前のクリアと同じ）を出すか: 軌跡なしで、今読み込んでいる軌跡があるとき */
    fun confirm(trackNone: Boolean, trackLoaded: Boolean): Boolean = trackNone && trackLoaded
}

/**
 * 軌跡と WP の組の記憶（20261209-D06。軌跡と WP を選ぶ画面）: 「読み込む」で読み込んだ軌跡 → WP（WP ファイル / WPなし）を覚える。
 * 「WPを変えない」で読み込んだときは覚え直さない（前の組のまま）。覚えておくのは軌跡の履歴にある軌跡の分だけ（prune）。Android に依存しない
 */
class TrackWpPairs(private val kv: KeyValueStore, private val key: String) {

    fun all(): Map<TrackKey, WpChoice> = decode(kv.get(key))

    fun get(track: TrackKey): WpChoice? = all()[track]

    /** 組を覚える（Keep は覚えない） */
    fun set(track: TrackKey, wp: WpChoice) {
        if (wp == WpChoice.Keep) return
        save(all() + (track to wp))
    }

    /** 軌跡の履歴にない軌跡の組を忘れる */
    fun prune(tracks: Collection<TrackKey>) {
        val now = all()
        val kept = now.filterKeys { it in tracks }
        if (kept.size != now.size) save(kept)
    }

    private fun save(m: Map<TrackKey, WpChoice>) {
        if (m.isEmpty()) kv.remove(key) else kv.put(key, encode(m))
    }

    companion object {
        /** WPなしの印（URI は「-」にならない） */
        private const val NONE = "-"

        /** 保存の文字: 1 行に 1 組「軌跡の URI TAB セッション（なければ空）TAB WP の URI か -」。読めない行は飛ばす */
        fun encode(m: Map<TrackKey, WpChoice>): String = m.entries.mapNotNull { (t, w) ->
            val v = when (w) {
                WpChoice.None -> NONE
                is WpChoice.File -> w.uri
                WpChoice.Keep -> return@mapNotNull null
            }
            "${t.uri}\t${t.entry.orEmpty()}\t$v"
        }.joinToString("\n")

        fun decode(s: String?): Map<TrackKey, WpChoice> {
            if (s.isNullOrEmpty()) return emptyMap()
            return s.split('\n').mapNotNull { line ->
                val p = line.split('\t')
                if (p.size != 3 || p[0].isEmpty() || p[2].isEmpty()) return@mapNotNull null
                TrackKey(p[0], p[1].ifEmpty { null }) to (if (p[2] == NONE) WpChoice.None else WpChoice.File(p[2]))
            }.toMap()
        }

        /**
         * 軌跡を選んだときに、下の一覧で選ぶもの:
         * - 組がなければ「WPを変えない」
         * - 組が「WPなし」なら「WPなし」
         * - 組の WP ファイルが WP の履歴にあり、読める（readable が false でない。確かめている間は null）ならそれ
         * - 組の WP ファイルが読めない（消えた・読む許可が切れた・履歴から外した）なら「WPを変えない」と「前回の WP が見つかりません」
         * @param wpHistory WP ファイルの履歴の URI
         * @param readable WP ファイルが読めるか（確かめていなければ null）
         */
        fun autoPick(pair: WpChoice?, wpHistory: Collection<String>, readable: (String) -> Boolean?): AutoWp = when (pair) {
            null, WpChoice.Keep -> AutoWp(WpChoice.Keep)
            WpChoice.None -> AutoWp(WpChoice.None)
            is WpChoice.File ->
                if (pair.uri in wpHistory && readable(pair.uri) != false) AutoWp(pair) else AutoWp(WpChoice.Keep, missing = true)
        }

        /**
         * 画面を開いたときに選んでおく軌跡: 前回読み込んだ軌跡（last）が履歴にあればそれ、なければ履歴のいちばん上（新しいもの）。履歴が空なら null
         */
        fun initialTrack(history: List<TrackKey>, last: TrackKey?): TrackKey? =
            last?.takeIf { it in history } ?: last?.let { l -> history.firstOrNull { it.uri == l.uri && it.entry == null } } ?: history.firstOrNull()

        /**
         * 軌跡の行の 2 行目に出すコメント: 改行・タブは空白にして前後の空白を取り、max 文字（コードポイント）を超えたら max 文字と「…」。
         * 空（コメントがない）なら null（2 行目は出さない）
         */
        fun commentPreview(comment: String?, max: Int = Tuning.TRACK_COMMENT_PREVIEW_MAX): String? {
            val c = comment?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (c.isEmpty()) return null
            if (c.codePointCount(0, c.length) <= max) return c
            return c.substring(0, c.offsetByCodePoints(0, max)).trimEnd() + "…"
        }
    }
}
