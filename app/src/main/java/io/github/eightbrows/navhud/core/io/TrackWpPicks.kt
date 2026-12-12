package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning

/** 軌跡の履歴の 1 行を指すもの（20261209-D06）: ファイル（URI の文字）と zip の中のセッション（zip でない・分からなければ null） */
data class TrackKey(val uri: String, val entry: String? = null)

/**
 * 軌跡と WP を選ぶ画面で選んでいる WP（20261212-D08 に作り直した。前の「WPを変えない」はない）:
 * ファイルか「なし」。Current は、画面を開いたときに読み込んでいた WP がファイルのないもの（貼り付け・追加で作ったものなど）のときだけで、
 * 読み込んでもそのまま（ほかを選ぶか ✕ で「なし」にすると戻せない）
 */
sealed interface WpChoice {
    /** なし（読み込むと WP を外す） */
    data object None : WpChoice

    /** WP のファイル */
    data class File(val uri: String) : WpChoice

    /** 開いたときに読み込んでいた、ファイルのない WP */
    data object Current : WpChoice
}

/**
 * 軌跡と WP を選ぶ画面で選んでいるもの（20261212-D08）: 軌跡（ファイルか、null は「なし」）と WP（WpChoice）の 2 つだけ。
 * 前の選び方のモード（履歴優先 / 選択優先）・軌跡と WP の組の覚え・「軌跡なし」「WPなし」「WPを変えない」の行はない
 */
data class PickSelection(val track: TrackKey?, val wp: WpChoice) {

    /** 軌跡のタブの行（フォルダ・履歴・ほかの場所から選ぶ…）: 軌跡だけが変わる */
    fun withTrack(key: TrackKey): PickSelection = copy(track = key)

    /** WP のタブの行: WP だけが変わる */
    fun withWp(uri: String): PickSelection = copy(wp = WpChoice.File(uri))

    /** 中央のブロックの軌跡の ✕: 軌跡を「なし」に */
    fun clearTrack(): PickSelection = copy(track = null)

    /** 中央のブロックの WP の ✕: WP を「なし」に */
    fun clearWp(): PickSelection = copy(wp = WpChoice.None)

    /** ☆ を押せるか: 軌跡を選んでいるとき（WP が「なし」の組も入れられる。ファイルのない WP は組にできないので押せない） */
    val canStar: Boolean get() = track != null && wp != WpChoice.Current

    companion object {
        /**
         * 画面を開いたときに選んでおくもの: 今読み込んでいる軌跡と WP。
         * @param loadedTrack 今読み込んでいる軌跡（なければ null）
         * @param loadedWpFile 今の WP のファイル（ファイルから読み込んだ・書き出した WP。編集していても同じファイル）
         * @param hasWaypoints 今 WP があるか（ファイルがなくても）
         */
        fun initial(loadedTrack: TrackKey?, loadedWpFile: String?, hasWaypoints: Boolean): PickSelection = PickSelection(
            loadedTrack,
            when {
                loadedWpFile != null && hasWaypoints -> WpChoice.File(loadedWpFile)
                hasWaypoints -> WpChoice.Current
                else -> WpChoice.None
            },
        )

        /** お気に入りの行: 軌跡と WP の両方が変わる（組で選ぶのはお気に入りだけ。WP のない組は「なし」） */
        fun favorite(track: TrackKey, wpUri: String?): PickSelection = PickSelection(track, wpUri?.let(WpChoice::File) ?: WpChoice.None)
    }
}

/**
 * 「読み込む」で何をするか（20261212-D08）: 選んでいる軌跡と WP を今の状態（画面を開いたときと同じ形で、読み込んでいるもの）に当てはめる。
 * 変わった側だけを読み込む・外す。何も変わっていなければ押せない。確かめは、WP を外す・替えるときに書き出していない編集があるときだけ
 */
object PickLoad {
    sealed interface TrackStep {
        data object Keep : TrackStep
        data object Clear : TrackStep
        data class Load(val key: TrackKey) : TrackStep
    }

    sealed interface WpStep {
        data object Keep : WpStep
        data object Clear : WpStep
        data class Load(val uri: String) : WpStep
    }

    data class Plan(val track: TrackStep, val wp: WpStep) {
        val nothing: Boolean get() = track == TrackStep.Keep && wp == WpStep.Keep
    }

    fun plan(selected: PickSelection, now: PickSelection): Plan = Plan(
        track = when {
            selected.track == now.track -> TrackStep.Keep
            selected.track == null -> TrackStep.Clear
            else -> TrackStep.Load(selected.track)
        },
        wp = when (val w = selected.wp) {
            now.wp, WpChoice.Current -> WpStep.Keep
            WpChoice.None -> WpStep.Clear
            is WpChoice.File -> WpStep.Load(w.uri)
        },
    )

    /** 「読み込む」を押せるか: 今の状態と何か違うとき */
    fun canLoad(selected: PickSelection, now: PickSelection): Boolean = !plan(selected, now).nothing

    /**
     * 確かめを出すか（20261212-D08）: WP を外す・ほかのリストに替えるときに、書き出していない編集があるときだけ（元に戻せないので）。
     * 軌跡を外す・替えるときは出さない（また選べば戻せる）
     */
    fun confirm(plan: Plan, wpDirty: Boolean): Boolean = wpDirty && plan.wp != WpStep.Keep
}

/**
 * 確かめのダイアログを出すか（20261212-D08）: あとから元に戻せる操作では出さない。元に戻せない操作では出す
 */
object ConfirmRules {
    /** WP リストを外す（WP設定の画面の「クリア」）: 書き出していない編集があるときだけ */
    fun clearWaypoints(dirty: Boolean): Boolean = dirty

    /** WP の逆順: 出さない（もう一度押せば戻る） */
    const val REVERSE_WAYPOINTS = false

    /** 軌跡を外す: 出さない（また選べば戻る） */
    const val CLEAR_TRACK = false
}

/** 軌跡の行の文字（20261209-D06。前の TrackWpPairs から移した） */
object TrackRows {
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
