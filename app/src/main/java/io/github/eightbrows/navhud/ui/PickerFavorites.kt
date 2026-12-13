package io.github.eightbrows.navhud.ui

import android.net.Uri
import androidx.core.net.toUri
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.FavoriteSources
import io.github.eightbrows.navhud.core.io.Favorites
import io.github.eightbrows.navhud.core.io.FavoritesJson
import io.github.eightbrows.navhud.core.io.FavoritesRead
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.PickerSteps
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.source.PickerFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 選ぶ画面のお気に入りの係: 一覧を読む・☆ で入れる・外す・フォルダを選ぶ（ファイルは Documents/NavHUD/Favorites にコピーする） */
class PickerFavorites internal constructor(private val core: NavCore, private val box: PickerBox, private val refreshPreview: () -> Unit) {

    private val favSources = FavoriteSources(box.prefs, "picker_fav_sources")

    /** お気に入りのフォルダを選んだら、続けて今の組を入れる（初めて ☆ を押したとき） */
    private var pending = false

    private fun favTree(): Uri? = box.memory.folder(FolderRole.FAVORITES)?.toUri()

    /** 選ぶ画面を開いた */
    fun open() {
        pending = false
        load()
    }

    /** お気に入りの一覧を読む（favorites.json とフォルダの中のファイル）。読めなければ前に読んだ一覧を薄く出す */
    private fun load() {
        val tree = favTree()
        val favId = box.memory.favoritesDocId
        if (tree == null || favId == null) {
            box.update { withStar(it.copy(favorites = FavoritesUi(chosen = false))) }
            return
        }
        // お気に入りのフォルダが前の版の置き場所（Documents）のまま: NavHUD を選び直してもらう（行は前に読んだもので薄く出す）
        if (box.memory.favoritesNeedMove()) {
            box.update { withStar(it.copy(favorites = FavoritesUi(chosen = true, move = true, rows = lastRows()))) }
            return
        }
        core.scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = box.files.favoritesDir(tree, favId)
                    val (read, text) = box.files.readFavorites(dir)
                    Triple(dir, read, text)
                }
            }
            val ui = r.fold(
                { (dir, read, text) ->
                    when (read) {
                        is FavoritesRead.Ok -> shown(dir, read.list, text)
                        is FavoritesRead.Error -> FavoritesUi(chosen = true, bad = true)
                    }
                },
                { FavoritesUi(chosen = true, lost = true, rows = lastRows()) },
            )
            box.update { withStar(it.copy(favorites = ui)) }
        }
    }

    /**
     * 読めた一覧を出す形にする（行のファイルはフォルダの中から探す）。text は favorites.json の中身（前に読んだ一覧として覚える）。
     * 入れる・外すのあとは、問い合わせ直さずに、その操作で直したフォルダの中と一覧で出す
     */
    private fun shown(dir: PickerFiles.FavDir, list: List<Favorite>, text: String?): FavoritesUi {
        text?.let { box.memory.lastFavorites = it }
        favSources.prune(list.map { it.key })
        return FavoritesUi(chosen = true, rows = list.map { f -> FavoriteRow(f, dir.uriOf(f.track), f.wp?.let(dir::uriOf)) })
    }

    /** 入れる・外すが済んだ: その操作で読んだ（書いた）一覧を出す */
    private fun showAfter(done: FavDone) = box.update { withStar(it.copy(favorites = shown(done.dir, done.list, done.text))) }

    /** 入れる・外すの結果: フォルダの中と、そのあとの一覧（favorites.json の中身） */
    private class FavDone(val dir: PickerFiles.FavDir, val list: List<Favorite>, val text: String?)

    /** 前に読んだ一覧（フォルダを読めないときに薄く出す） */
    private fun lastRows(): List<FavoriteRow> =
        (box.memory.lastFavorites?.let(FavoritesJson::read) as? FavoritesRead.Ok)?.list.orEmpty().map { FavoriteRow(it, null, null) }

    /** 今の組の WP */
    private fun pairWp(p: TrackPickerUi): PairWp = when (val w = p.wp) {
        WpChoice.None -> PairWp.None
        is WpChoice.File -> PairWp.File(w.uri)
        WpChoice.Current -> PairWp.Unsaved
    }

    /** 今の組がお気に入りに入っているか（★）: お気に入りの行のファイルを選んでいるか、この端末で入れた元のファイルの組か */
    fun withStar(p: TrackPickerUi): TrackPickerUi {
        val t = p.track ?: return p.copy(starKey = null)
        val wpUri = when (val w = pairWp(p)) {
            PairWp.Unsaved -> return p.copy(starKey = null)
            PairWp.None -> null
            is PairWp.File -> w.uri
        }
        val rows = p.favorites.rows
        val key = rows.firstOrNull { it.trackUri == t.uri && it.fav.session == t.entry && it.wpUri == wpUri }?.fav?.key
            ?: favSources.get(FavoriteSources.Source(t.uri, t.entry, wpUri))?.takeIf { k -> rows.any { it.fav.key == k } }
        return p.copy(starKey = key)
    }

    /** ☆ / ★: 入っていなければ入れる（初めてならフォルダを選んでもらう）。入っていれば外す（削除と同じ確かめ） */
    fun toggle() {
        val p = box.ui.value ?: return
        if (p.favBusy || !p.selection.canStar) return
        p.starKey?.let { key ->
            box.ui.value = p.copy(dialog = PickerDialog.RemoveFavorite(key), message = null)
            return
        }
        if (favTree() == null || box.memory.favoritesDocId == null || p.favorites.lost || p.favorites.move) {
            pending = true
            showFolderDialog()
            return
        }
        add()
    }

    /** 「フォルダを選ぶ」（お気に入りのタブ）: 説明を出す */
    fun askFolder() {
        pending = false
        showFolderDialog()
    }

    /**
     * お気に入りのフォルダの説明を出す: 先に保存フォルダ Documents/NavHUD を作ってみて（PickerFiles.ensureAppDir）、
     * 作れたかで説明と選ぶ画面の開く場所を変える
     */
    private fun showFolderDialog() {
        val move = box.memory.favoritesNeedMove()
        box.update { it.copy(message = null, favBusy = true) }
        core.scope.launch {
            val ready = withContext(Dispatchers.IO) { box.files.ensureAppDir() }
            box.update { it.copy(favBusy = false, dialog = PickerDialog.FavoritesFolder(ready, move)) }
        }
    }

    fun dismissDialog() {
        pending = false
        box.update { it.copy(dialog = null) }
    }

    /** 説明の「フォルダを選ぶ」を押した（このあとフォルダを選ぶ画面を出す） */
    fun closeDialogForFolder() = box.update { it.copy(dialog = null) }

    /**
     * お気に入りのフォルダを選んだ: 読み書きの許可を残し、中に NavHUD/Favorites を見つける（なければ作る）。favorites.json があれば読んで戻す。
     * ☆ を押して選んだときは、続けて今の組を入れる
     */
    fun onFolderPicked(uri: Uri?) {
        if (uri == null) {
            pending = false
            return
        }
        val old = box.memory.chosenFolder(FolderRole.FAVORITES)
        box.files.takePermission(uri, write = true)
        box.update { it.copy(favorites = it.favorites.copy(loading = true), favBusy = true) }
        core.scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { box.files.resolveFavorites(uri) } }
            r.onSuccess { favId ->
                box.memory.setFolder(FolderRole.FAVORITES, uri.toString())
                box.memory.appTree = uri.toString()
                box.memory.favoritesDocId = favId
                // 前のツリー（前の版の Documents など）を通して覚えている NavHUD の中のファイルを、NavHUD のツリーを通す形にしてから、前の許可を手放す
                if (old != null && old != uri.toString()) withContext(Dispatchers.IO) { box.files.rewriteStoredUris(old, uri.toString()) }
                box.releaseTreeIfUnused(old, uri.toString())
                box.update { it.copy(favBusy = false) }
                load()
                if (pending) {
                    pending = false
                    add()
                }
            }.onFailure { e ->
                pending = false
                if (uri.toString() != old && uri.toString() !in box.memory.trees()) box.files.releasePermission(uri)
                val msg = if (e is PickerFiles.NotAppFolderException) uiText(R.string.msg_fav_not_app_folder, e.name) else uiText(R.string.msg_fav_folder_failed, e.reason())
                box.update { it.copy(favBusy = false, favorites = it.favorites.copy(loading = false), message = msg) }
            }
        }
    }

    /**
     * 今の組をお気に入りに入れる: 軌跡と WP のファイルをお気に入りのフォルダにコピーし（同じ中身があれば使い回す）、favorites.json に足す。
     * WP が「なし」なら WP のない組。いっぱい（100 組）なら知らせて止める
     */
    private fun add() {
        val p = box.ui.value ?: return
        val track = p.track ?: return
        val tree = favTree() ?: return
        val favId = box.memory.favoritesDocId ?: return
        val wpUri = when (val w = pairWp(p)) {
            PairWp.Unsaved -> {
                box.ui.value = p.copy(message = uiText(R.string.msg_fav_no_wp_file))
                return
            }
            PairWp.None -> null
            is PairWp.File -> w.uri
        }
        if (p.favorites.rows.size >= Tuning.FAVORITES_MAX) {
            box.ui.value = p.copy(message = uiText(R.string.msg_fav_full, Tuning.FAVORITES_MAX))
            return
        }
        box.ui.value = p.copy(favBusy = true, message = null)
        core.scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = box.files.favoritesDir(tree, favId)
                    val (read, text) = box.files.readFavorites(dir)
                    val list = (read as? FavoritesRead.Ok)?.list ?: throw FavoritesUnreadable()
                    if (list.size >= Tuning.FAVORITES_MAX) return@withContext Triple(Favorites.AddResult.Full, null, FavDone(dir, list, text))
                    val trackName = box.files.copyIn(dir, track.uri.toUri())
                    val wpName = wpUri?.let { box.files.copyIn(dir, it.toUri()) }
                    val fav = Favorite(trackName, track.entry, wpName, System.currentTimeMillis())
                    when (val res = Favorites.add(list, fav)) {
                        is Favorites.AddResult.Added -> Triple(res, fav.key, FavDone(dir, res.list, box.files.writeFavorites(dir, res.list)))
                        else -> Triple(res, fav.key, FavDone(dir, list, text))
                    }
                }
            }
            r.onSuccess { (res, key, done) ->
                if (key != null && res != Favorites.AddResult.Full) favSources.set(FavoriteSources.Source(track.uri, track.entry, wpUri), key)
                box.update {
                    it.copy(
                        favBusy = false,
                        message = when (res) {
                            is Favorites.AddResult.Added, Favorites.AddResult.Exists -> uiText(R.string.msg_fav_added)
                            Favorites.AddResult.Full -> uiText(R.string.msg_fav_full, Tuning.FAVORITES_MAX)
                        },
                    )
                }
                showAfter(done)
            }.onFailure { e ->
                showFailure(e)
                if (e !is FavoritesUnreadable) load()
            }
        }
    }

    /** 行の「⋮」の「削除」: 確かめを出す */
    fun askRemove(key: FavoriteKey) = box.update { it.copy(dialog = PickerDialog.RemoveFavorite(key), message = null) }

    /**
     * お気に入りから外す: favorites.json から消す。deleteFiles ならコピーしたファイルも消す（ほかのお気に入りが使っているファイルは消さず、
     * その旨を出す）。消したファイルを選んでいたら、選びを外す
     */
    fun remove(key: FavoriteKey, deleteFiles: Boolean) {
        val tree = favTree() ?: return
        val favId = box.memory.favoritesDocId ?: return
        box.update { it.copy(dialog = null, favBusy = true, message = null) }
        core.scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = box.files.favoritesDir(tree, favId)
                    val (read, text) = box.files.readFavorites(dir)
                    val list = (read as? FavoritesRead.Ok)?.list ?: throw FavoritesUnreadable()
                    val fav = list.firstOrNull { it.key == key } ?: return@withContext Triple(emptyList<String>(), emptyList<String>(), FavDone(dir, list, text))
                    val rest = Favorites.remove(list, key)
                    val done = FavDone(dir, rest, box.files.writeFavorites(dir, rest))
                    if (!deleteFiles) return@withContext Triple(emptyList<String>(), emptyList<String>(), done)
                    val (del, kept) = Favorites.filesOnRemove(fav, rest)
                    Triple(box.files.deleteFavoriteFiles(dir, del), kept, done)
                }
            }
            r.onSuccess { (deleted, kept, done) ->
                val p = box.ui.value
                val files = p?.favorites?.rows?.firstOrNull { it.fav.key == key }
                val gone = listOfNotNull(files?.trackUri?.takeIf { files.fav.track in deleted }, files?.wpUri?.takeIf { files.fav.wp in deleted })
                box.update { now ->
                    now.withPick(PickerSteps.filesGone(now.pick, gone)).copy(
                        favBusy = false,
                        message = if (kept.isEmpty()) uiText(R.string.msg_fav_removed) else uiText(R.string.msg_fav_kept, UiNames(kept)),
                    )
                }
                showAfter(done)
                if (gone.isNotEmpty()) refreshPreview()
            }.onFailure { e ->
                showFailure(e)
                load()
            }
        }
    }

    /** 入れる・外すのに失敗した: 理由を知らせる */
    private fun showFailure(e: Throwable) = box.update {
        it.copy(favBusy = false, message = if (e is FavoritesUnreadable) uiText(R.string.picker_fav_bad) else uiText(R.string.msg_fav_failed, e.reason()))
    }

    private class FavoritesUnreadable : Exception("favorites.json")
}

/** お気に入りの組にする WP */
private sealed interface PairWp {
    /** WP なしの組 */
    data object None : PairWp

    data class File(val uri: String) : PairWp

    /** ファイルのない今の WP。組にできない */
    data object Unsaved : PairWp
}
