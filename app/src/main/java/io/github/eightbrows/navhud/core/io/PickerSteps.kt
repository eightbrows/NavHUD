package io.github.eightbrows.navhud.core.io

/**
 * 軌跡と WP を選ぶ画面（FILE）の中央のブロックで選んでいるもの: 軌跡（null は「なし」）と WP、それぞれ出す名前
 */
data class PickerPick(val track: TrackKey?, val trackName: String?, val wp: WpChoice, val wpName: String?) {
    val selection: PickSelection get() = PickSelection(track, wp)
}

/**
 * 軌跡と WP を選ぶ画面で、選んでいるものがどう変わるか（画面の係 PickerController が呼ぶ）。Android に依存しない。
 * 「読み込む」で何をするか・確かめを出すかは PickLoad
 */
object PickerSteps {

    /**
     * 画面を開いたとき: 今読み込んでいるもの（PickSelection.initial）を選んでおく。
     * 軌跡の名前は履歴の行の名前（なければ読み込んでいるファイルの名前）、WP の名前は読み込んでいるリストの名前（ファイルのない WP・「なし」は null）
     */
    fun open(now: PickSelection, recentTrackName: String?, loadedTrackName: String?, loadedWpName: String?): PickerPick = PickerPick(
        track = now.track,
        trackName = recentTrackName ?: now.track?.let { loadedTrackName },
        wp = now.wp,
        wpName = (now.wp as? WpChoice.File)?.let { loadedWpName },
    )

    /** 軌跡のタブの行（フォルダ・履歴）: 軌跡だけを替える */
    fun selectTrack(p: PickerPick, key: TrackKey, name: String): PickerPick = p.copy(track = key, trackName = name)

    /** 中央のブロックの軌跡の ✕: 軌跡を「なし」にする（読み込むと今の軌跡を外す） */
    fun clearTrack(p: PickerPick): PickerPick = p.copy(track = null, trackName = null)

    /** WP のタブの行: WP だけを替える */
    fun selectWp(p: PickerPick, uri: String, name: String?): PickerPick = p.copy(wp = WpChoice.File(uri), wpName = name)

    /** 中央のブロックの WP の ✕: WP を「なし」にする（読み込むと今の WP を外す） */
    fun clearWp(p: PickerPick): PickerPick = p.copy(wp = WpChoice.None, wpName = null)

    /** お気に入りの行: 組の軌跡と WP の両方を替える（WP のない組は「なし」）。名前はお気に入りに入れたときのファイルの名前 */
    fun favorite(trackUri: String, fav: Favorite, wpUri: String?): PickerPick =
        PickSelection.favorite(TrackKey(trackUri, fav.session), wpUri).let { s -> PickerPick(s.track, fav.track, s.wp, fav.wp) }

    /**
     * 軌跡の履歴の行を消した（✕）: その軌跡を選んでいたら、今読み込んでいるもの（開いたときと同じ）に戻す。
     * 読み込んでいる軌跡の行を消したときは、選んでいるのはそのまま
     */
    fun removeTrackRow(p: PickerPick, key: TrackKey, now: PickSelection, loadedTrackName: String?): PickerPick {
        if (p.track != key || now.track == key) return p
        return p.copy(track = now.track, trackName = now.track?.let { loadedTrackName })
    }

    /** WP の履歴の行を消した（✕）: そのリストを選んでいたら、今読み込んでいるもの（開いたときと同じ）に戻す */
    fun removeWpRow(p: PickerPick, uri: String, now: PickSelection, loadedWpName: String?): PickerPick {
        if (p.wp != WpChoice.File(uri) || now.wp == p.wp) return p
        return p.copy(wp = now.wp, wpName = (now.wp as? WpChoice.File)?.let { loadedWpName })
    }

    /** お気に入りから外して、コピーしたファイルを消した: 消したファイル（gone。URI の文字）を選んでいたら外す */
    fun filesGone(p: PickerPick, gone: Collection<String>): PickerPick {
        val clearTrack = p.track?.uri in gone
        val clearWp = (p.wp as? WpChoice.File)?.uri in gone
        return p.copy(
            track = if (clearTrack) null else p.track, trackName = if (clearTrack) null else p.trackName,
            wp = if (clearWp) WpChoice.None else p.wp, wpName = if (clearWp) null else p.wpName,
        )
    }

    /** 選んでいる行が変わったか（変わったらプレビューを描き直す） */
    fun changed(before: PickerPick, after: PickerPick): Boolean = before.selection != after.selection
}
