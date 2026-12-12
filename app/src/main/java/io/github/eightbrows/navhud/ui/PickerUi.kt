package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.FolderScanResult
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.io.PickMode
import io.github.eightbrows.navhud.core.io.PickerSource
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.view.PreviewShow
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.view.TrackThumb
import io.github.eightbrows.navhud.source.ZipSessions

/**
 * 軌跡・WP のタブの「フォルダ」（20261209-D07）: chosen はフォルダを選んであるか、name はフォルダの名前、scan は前回のスキャンの結果
 * （なければ null）、scanning はスキャンしているところ、lost は読めない（許可が切れた・消えた）
 */
data class FolderUi(
    val chosen: Boolean = false,
    val name: String? = null,
    val scan: FolderScanResult? = null,
    val scanning: Boolean = false,
    val lost: Boolean = false,
)

/** お気に入りの 1 行（20261209-D07）: 組と、コピーしたファイルの場所（見つからなければ null） */
data class FavoriteRow(val fav: Favorite, val trackUri: String?, val wpUri: String?) {
    /** 組のファイルが見つからない（行を薄くして押せない） */
    val missing: Boolean get() = trackUri == null || (fav.wp != null && wpUri == null)
}

/**
 * お気に入りのタブ（20261209-D07）: chosen はフォルダを選んであるか、lost は読めない（行は前に読んだもので、全部見つからない）、
 * bad は favorites.json を読めない（新しい形式など。登録しない）
 */
data class FavoritesUi(
    val chosen: Boolean = false,
    val lost: Boolean = false,
    val loading: Boolean = false,
    val bad: Boolean = false,
    val rows: List<FavoriteRow> = emptyList(),
    /** 20261209-D07 の Documents のまま（20261210-D01）。NavHUD を選び直すまで、行は前に読んだもので薄く出す */
    val move: Boolean = false,
)

/**
 * プレビュー（20261209-D07。見た目だけ）: 軌跡のサムネイル（なければ null）・WP の点（順に）・WP の数（WP を描かないなら null）。
 * sessionUnknown は zip のセッションが分からない（読み込むときに選ぶ）、failed は軌跡を読めない
 */
data class PreviewUi(
    val track: TrackThumb? = null,
    val wps: List<LatLon> = emptyList(),
    val wpCount: Int? = null,
    val loading: Boolean = false,
    val sessionUnknown: Boolean = false,
    val failed: Boolean = false,
)

/** 軌跡と WP を選ぶ画面の上に出す確かめ（20261209-D07） */
sealed interface PickerDialog {
    /**
     * 初めてお気に入りに入れるとき（・フォルダを選び直すとき）の説明。appDirReady は保存フォルダ Documents/NavHUD を先に作れた（あるいはもうある）か
     * （20261210-D01。作れたら選ぶ画面を NavHUD で開き、作れなければ Documents で開いて「新しいフォルダ」で作ってもらう）。
     * move は 20261209-D07 の Documents から NavHUD に選び直してもらうとき
     */
    data class FavoritesFolder(val appDirReady: Boolean, val move: Boolean = false) : PickerDialog

    /** お気に入りから外す（コピーしたファイルも消すか） */
    data class RemoveFavorite(val key: FavoriteKey) : PickerDialog
}

/**
 * 軌跡と WP を選ぶ画面（20261209-D06。20261209-D07 に作り直した）。tab は今のタブ、trackSource・wpSource は軌跡・WP のタブのフォルダ / 履歴。
 * tracks・wps は新しい順の履歴。track・wp は選んでいるもの（trackName・wpName は出す名前）、wpMissing は「前回の WP が見つかりません」を添えるか、
 * wpTouched は軌跡を選んでから WP を自分で選び直したか（自動で選び直さない）。zip は「ほかの場所から選ぶ…」で zip を選んだとき、
 * セッションを選んでもらっているところ。starred は今の組がお気に入りに入っているか（starKey はその組）
 */
data class TrackPickerUi(
    val tab: PickerTab = PickerTab.TRACKS,
    val trackSource: PickerSource = PickerSource.FOLDER,
    val wpSource: PickerSource = PickerSource.FOLDER,
    val tracks: List<RecentFileRow> = emptyList(),
    val wps: List<RecentFileRow> = emptyList(),
    val trackFolder: FolderUi = FolderUi(),
    val wpFolder: FolderUi = FolderUi(),
    val favorites: FavoritesUi = FavoritesUi(),
    val track: TrackKey? = null,
    val trackName: String? = null,
    /** 軌跡の一覧の先頭の「軌跡なし」を選んでいる（20261212-D06。読み込むと今の軌跡を外す。track は null） */
    val trackNone: Boolean = false,
    val wp: WpChoice = WpChoice.Keep,
    val wpName: String? = null,
    val wpMissing: Boolean = false,
    val wpTouched: Boolean = false,
    /** 選び方のモード（20261212-D03） */
    val mode: PickMode = PickMode.HISTORY,
    /** 前回の組から自動で選んだ WP か（履歴優先だけ。「今選んでいる」の WP の行に「（前回の組）」。20261212-D03） */
    val wpFromPair: Boolean = false,
    val zip: ZipSessions? = null,
    val preview: PreviewUi = PreviewUi(),
    /** プレビューに出すもの（20261211-D01。軌跡＋WP・軌跡のみ・WP のみ） */
    val previewShow: PreviewShow = PreviewShow.BOTH,
    val starKey: FavoriteKey? = null,
    val favBusy: Boolean = false,
    val dialog: PickerDialog? = null,
    /** 画面の中に出すひとこと（次の操作で消す） */
    val message: UiText? = null,
) {
    val starred: Boolean get() = starKey != null
}
