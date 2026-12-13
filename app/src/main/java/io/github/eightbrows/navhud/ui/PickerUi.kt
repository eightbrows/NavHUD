package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.FolderScanResult
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.io.PickSelection
import io.github.eightbrows.navhud.core.io.PickerPick
import io.github.eightbrows.navhud.core.io.PickerSource
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.io.RecentFile
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.view.PreviewShow
import io.github.eightbrows.navhud.core.view.TrackThumb
import io.github.eightbrows.navhud.source.ZipSessions

/**
 * 軌跡・WP のタブの「フォルダ」: chosen はフォルダを選んであるか、name はフォルダの名前、scan は前回のスキャンの結果
 * （なければ null）、scanning はスキャンしているところ、lost は読めない（許可が切れた・消えた）
 */
data class FolderUi(
    val chosen: Boolean = false,
    val name: String? = null,
    val scan: FolderScanResult? = null,
    val scanning: Boolean = false,
    val lost: Boolean = false,
)

/** お気に入りの 1 行: 組と、コピーしたファイルの場所（見つからなければ null） */
data class FavoriteRow(val fav: Favorite, val trackUri: String?, val wpUri: String?) {
    /** 組のファイルが見つからない（行を薄くして押せない） */
    val missing: Boolean get() = trackUri == null || (fav.wp != null && wpUri == null)
}

/**
 * お気に入りのタブ: chosen はフォルダを選んであるか、lost は読めない（行は前に読んだもので、全部見つからない）、
 * bad は favorites.json を読めない（新しい形式など。登録しない）
 */
data class FavoritesUi(
    val chosen: Boolean = false,
    val lost: Boolean = false,
    val loading: Boolean = false,
    val bad: Boolean = false,
    val rows: List<FavoriteRow> = emptyList(),
    /** お気に入りのフォルダが前の版の置き場所（Documents）のまま。NavHUD を選び直すまで、行は前に読んだもので薄く出す */
    val move: Boolean = false,
)

/**
 * プレビュー（見た目だけ）: 軌跡のサムネイル（なければ null）・WP の点（順に）・WP の数（WP を描かないなら null）。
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

/** 軌跡と WP を選ぶ画面の上に出す確かめ */
sealed interface PickerDialog {
    /**
     * 初めてお気に入りに入れるとき（・フォルダを選び直すとき）の説明。appDirReady は保存フォルダ Documents/NavHUD を先に作れた（あるいはもうある）か
     * （作れたら選ぶ画面を NavHUD で開き、作れなければ Documents で開いて「新しいフォルダ」で作ってもらう）。
     * move は前の版の置き場所（Documents）から NavHUD に選び直してもらうとき
     */
    data class FavoritesFolder(val appDirReady: Boolean, val move: Boolean = false) : PickerDialog

    /** お気に入りから外す（コピーしたファイルも消すか） */
    data class RemoveFavorite(val key: FavoriteKey) : PickerDialog
}

/**
 * 軌跡と WP を選ぶ画面。tab は今のタブ、trackSource・wpSource は軌跡・WP のタブのフォルダ / 履歴。
 * tracks・wps は新しい順の履歴。track・wp は選んでいるもの（軌跡はファイルか null の「なし」、WP はファイルか「なし」。
 * trackName・wpName は出す名前）、now は今読み込んでいるもの（開いたときに選んでおくもの。「読み込む」を押せるかを比べる）。
 * zip は「ほかの場所から選ぶ…」で zip を選んだとき、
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
    val wp: WpChoice = WpChoice.None,
    val wpName: String? = null,
    /** 今読み込んでいるもの */
    val now: PickSelection = PickSelection(null, WpChoice.None),
    val zip: ZipSessions? = null,
    val preview: PreviewUi = PreviewUi(),
    /** プレビューに出すもの（軌跡＋WP・軌跡のみ・WP のみ） */
    val previewShow: PreviewShow = PreviewShow.BOTH,
    val starKey: FavoriteKey? = null,
    val favBusy: Boolean = false,
    val dialog: PickerDialog? = null,
    /** 画面の中に出すひとこと（次の操作で消す） */
    val message: UiText? = null,
) {
    val starred: Boolean get() = starKey != null

    /** 選んでいるもの */
    val selection: PickSelection get() = PickSelection(track, wp)

    /** 選んでいるものと名前（PickerSteps で変える） */
    val pick: PickerPick get() = PickerPick(track, trackName, wp, wpName)

    fun withPick(p: PickerPick): TrackPickerUi = copy(track = p.track, trackName = p.trackName, wp = p.wp, wpName = p.wpName)
}

/**
 * 履歴の 1 行。openable は開けるか（確かめている間は null。押せる）、entry は zip の中のセッション、startMs は軌跡の最初の点の時刻、
 * comment はセッションのコメント、count は WP の数
 */
data class RecentFileRow(
    val uri: String,
    val name: String,
    val openedAtMs: Long,
    val openable: Boolean? = null,
    val entry: String? = null,
    val startMs: Long? = null,
    val comment: String? = null,
    val count: Int? = null,
) {
    val key: TrackKey get() = TrackKey(uri, entry)
}

internal fun RecentFile.row(): RecentFileRow = RecentFileRow(uri, name, openedAtMs, null, entry, startMs, comment, count)
