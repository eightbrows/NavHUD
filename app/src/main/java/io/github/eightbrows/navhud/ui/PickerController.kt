package io.github.eightbrows.navhud.ui

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.io.PickLoad
import io.github.eightbrows.navhud.core.io.PickSelection
import io.github.eightbrows.navhud.core.io.PickerMemory
import io.github.eightbrows.navhud.core.io.PickerSource
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.io.RecentFile
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.view.TrackThumb
import io.github.eightbrows.navhud.source.FileAccess
import io.github.eightbrows.navhud.source.OpenedTrack
import io.github.eightbrows.navhud.source.PickerFiles
import io.github.eightbrows.navhud.source.PrefsKeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 軌跡と WP を選ぶ画面（FILE）の係: 開く・閉じる、選ぶ、フォルダ・履歴・「ほかの場所から選ぶ…」、プレビュー、「読み込む」 */
class PickerController(
    private val core: NavCore,
    private val files: OpenedFiles,
    private val replay: ReplayController,
    private val waypoints: WaypointController,
) {

    private val box = PickerBox(core)
    val state: StateFlow<TrackPickerUi?> = box.ui.asStateFlow()

    /** お気に入り（一覧・☆・フォルダ） */
    val favorites = PickerFavorites(core, box, ::refreshPreview)

    /** 開けるかを確かめた結果（URI → 開けるか）。画面を開くたびに確かめ直す */
    private var readable: Map<String, Boolean> = emptyMap()

    private var previewJob: Job? = null

    /**
     * 画面を開く: 前回のタブ（初めは軌跡）。今読み込んでいる軌跡と WP を選んでおく（読み込んでいなければ「なし」）。
     * 開けるか（履歴）と WP の数（数のない前の版の行）を IO スレッドで確かめる。フォルダは前回のスキャンの結果を出す（スキャンは「スキャン」を押したときだけ）
     */
    fun open() {
        readable = emptyMap()
        val tracks = files.tracks.recent.map { it.row() }
        val now = currentPick()
        val trackRow = tracks.firstOrNull { it.key == now.track }
        box.ui.value = favorites.withStar(
            TrackPickerUi(
                tab = box.memory.tab,
                trackSource = box.memory.source(PickerTab.TRACKS),
                wpSource = box.memory.source(PickerTab.WPS),
                tracks = tracks, wps = files.waypoints.recent.map { it.row() },
                trackFolder = FolderUi(chosen = box.memory.folder(FolderRole.TRACK) != null),
                wpFolder = FolderUi(chosen = box.memory.folder(FolderRole.WP) != null),
                favorites = FavoritesUi(chosen = box.memory.folder(FolderRole.FAVORITES) != null, loading = true),
                track = now.track, trackName = trackRow?.name ?: now.track?.let { replay.state.value.fileName },
                wp = now.wp, wpName = (now.wp as? WpChoice.File)?.let { waypoints.state.value.listName },
                now = now,
                previewShow = box.memory.previewShow,
            ),
        )
        checkReadable()
        loadCachedScans()
        favorites.open()
        refreshPreview()
    }

    fun close() {
        previewJob?.cancel()
        box.ui.value = null
    }

    fun setTab(tab: PickerTab) {
        box.memory.tab = tab
        box.update { it.copy(tab = tab, message = null) }
    }

    /** プレビューの左のボタン: 軌跡＋WP → 軌跡のみ → WP のみ → 軌跡＋WP。描き方だけで、読み込む組は変えない。最後のものを覚える */
    fun nextPreviewShow() {
        val next = (box.ui.value?.previewShow ?: box.memory.previewShow).next()
        box.memory.previewShow = next
        box.update { it.copy(previewShow = next) }
    }

    fun setSource(tab: PickerTab, source: PickerSource) {
        box.memory.setSource(tab, source)
        box.update { if (tab == PickerTab.WPS) it.copy(wpSource = source, message = null) else it.copy(trackSource = source, message = null) }
    }

    /**
     * 今読み込んでいるもの（core の PickSelection.initial）: 軌跡は読み込めている前回のファイル（zip はセッションも）、
     * WP はファイルから読み込んだ・書き出したリストならそのファイル、ファイルのない WP なら Current、WP がなければ「なし」
     */
    private fun currentPick(): PickSelection = PickSelection.initial(
        loadedTrack = files.tracks.savedUri?.takeIf { replay.state.value.fileName != null }?.let { TrackKey(it.toString(), files.tracks.savedEntry) },
        loadedWpFile = files.waypoints.savedUri?.takeIf { waypoints.state.value.listName != null }?.toString(),
        hasWaypoints = core.engine.state.waypoints.isNotEmpty(),
    )

    /** 軌跡のタブの行（フォルダ・履歴）: 軌跡だけを替える */
    fun selectTrack(key: TrackKey, name: String) {
        box.update { favorites.withStar(it.copy(track = key, trackName = name, message = null)) }
        refreshPreview()
    }

    /** 中央のブロックの軌跡の ✕: 軌跡を「なし」にする（読み込むと今の軌跡を外す） */
    fun clearTrack() {
        box.update { favorites.withStar(it.copy(track = null, trackName = null, message = null)) }
        refreshPreview()
    }

    /** WP のタブの行: WP だけを替える */
    fun selectWp(uri: String, name: String?) {
        box.update { favorites.withStar(it.copy(wp = WpChoice.File(uri), wpName = name, message = null)) }
        refreshPreview()
    }

    /** 中央のブロックの WP の ✕: WP を「なし」にする（読み込むと今の WP を外す） */
    fun clearWp() {
        box.update { favorites.withStar(it.copy(wp = WpChoice.None, wpName = null, message = null)) }
        refreshPreview()
    }

    /** お気に入りの行を押した: その組の軌跡と WP を選ぶ（ファイルが見つからなければ何もしない） */
    fun selectFavorite(row: FavoriteRow) {
        if (row.missing) return
        val t = row.trackUri ?: return
        box.update {
            favorites.withStar(
                PickSelection.favorite(TrackKey(t, row.fav.session), row.wpUri).let { s ->
                    it.copy(track = s.track, trackName = row.fav.track, wp = s.wp, wpName = row.fav.wp, message = null)
                },
            )
        }
        refreshPreview()
    }

    /** 開けるか・WP の数を確かめて、一覧と自動で選ぶものを直す */
    private fun checkReadable() {
        val p = box.ui.value ?: return
        core.scope.launch {
            val (checked, counts) = withContext(Dispatchers.IO) {
                val uris = (p.tracks + p.wps).map { it.uri }.distinct()
                val ok = uris.associateWith { FileAccess.canOpen(core.app, it) }
                // 前の版で入れた WP の行は数がないので、読んで数える（読めなければ数なし）
                val n = p.wps.filter { it.count == null && ok[it.uri] == true }
                    .mapNotNull { r -> runCatching { r.uri to files.waypoints.load(r.uri.toUri(), core.zone).result.waypoints.size }.getOrNull() }.toMap()
                ok to n
            }
            readable = readable + checked
            for ((uri, n) in counts) files.waypoints.recent.firstOrNull { it.uri == uri }?.let { files.waypoints.updateRecent(it.copy(count = n)) }
            box.update { now ->
                now.copy(
                    tracks = now.tracks.map { it.copy(openable = checked[it.uri] ?: it.openable) },
                    wps = now.wps.map { it.copy(openable = checked[it.uri] ?: it.openable, count = it.count ?: counts[it.uri]) },
                )
            }
        }
    }

    private fun folderOf(p: TrackPickerUi, role: FolderRole): FolderUi = if (role == FolderRole.WP) p.wpFolder else p.trackFolder

    private fun withFolder(p: TrackPickerUi, role: FolderRole, f: FolderUi): TrackPickerUi =
        if (role == FolderRole.WP) p.copy(wpFolder = f) else p.copy(trackFolder = f)

    /** 前回のスキャンの結果（キャッシュ）を出す。なければ「まだスキャンしていません」 */
    private fun loadCachedScans() {
        core.scope.launch {
            for (role in listOf(FolderRole.TRACK, FolderRole.WP)) {
                val tree = box.memory.folder(role) ?: continue
                val (scan, name) = withContext(Dispatchers.IO) {
                    val s = box.files.cachedScan(role, tree)
                    s to (s?.folderName ?: runCatching { box.files.folderName(tree.toUri()) }.getOrNull())
                }
                box.update { withFolder(it, role, folderOf(it, role).copy(name = name, scan = scan)) }
            }
        }
    }

    /** 「スキャン」: フォルダの中だけを読み直す（大きさ・更新日時の変わっていないファイルは前の結果を使う） */
    fun scanFolder(role: FolderRole) {
        val tree = box.memory.folder(role) ?: return
        box.update { withFolder(it, role, folderOf(it, role).copy(scanning = true, lost = false)).copy(message = null) }
        core.scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { box.files.scan(role, tree, core.zone) } }
            box.update { p ->
                val f = folderOf(p, role)
                withFolder(
                    p, role,
                    r.fold(
                        { FolderUi(chosen = true, name = it.folderName, scan = it) },
                        { FolderUi(chosen = true, name = f.name, scan = f.scan, lost = true) },
                    ),
                )
            }
        }
    }

    /**
     * フォルダを選んだ（ACTION_OPEN_DOCUMENT_TREE）: 読み取りの許可を残し、前のフォルダの許可はほかで使っていなければ返して、その場で 1 回スキャンする
     */
    fun onFolderPicked(role: FolderRole, uri: Uri?) {
        uri ?: return
        val tree = uri.toString()
        val old = box.memory.chosenFolder(role)
        box.files.takePermission(uri, write = false)
        box.memory.setFolder(role, tree)
        box.releaseTreeIfUnused(old, tree)
        box.update { withFolder(it, role, FolderUi(chosen = true)) }
        scanFolder(role)
        // WP のフォルダを選んでいなければ、軌跡のフォルダを使う（WP の一覧も同じフォルダでスキャンし直す）
        if (role == FolderRole.TRACK && box.memory.chosenFolder(FolderRole.WP) == null) {
            box.update { withFolder(it, FolderRole.WP, FolderUi(chosen = true)) }
            scanFolder(FolderRole.WP)
        }
    }

    /**
     * 軌跡の履歴から消す（✕）。どこにも使っていなければ権限を返す。選んでいた軌跡なら、選びは今読み込んでいるもの（開いたときと同じ）に戻す
     * （読み込んでいる軌跡の行を消したときは、選んでいるのはそのまま）
     */
    fun removeTrack(key: TrackKey) {
        files.removeRecent(files.tracks, key.uri, key.entry)
        val p = box.ui.value ?: return
        val tracks = p.tracks.filter { it.key != key }
        val removed = p.track == key && p.now.track != key
        box.ui.value = favorites.withStar(
            p.copy(
                tracks = tracks,
                track = if (removed) p.now.track else p.track,
                trackName = if (removed) p.now.track?.let { replay.state.value.fileName } else p.trackName,
            ),
        )
        if (removed) refreshPreview()
    }

    /** WP の履歴から消す（✕）。選んでいたリストなら、選びは今読み込んでいるもの（開いたときと同じ）に戻す */
    fun removeWp(uri: String) {
        files.removeRecent(files.waypoints, uri)
        val p = box.ui.value ?: return
        val wps = p.wps.filter { it.uri != uri }
        val removed = p.wp == WpChoice.File(uri) && p.now.wp != p.wp
        box.ui.value = favorites.withStar(
            p.copy(
                wps = wps,
                wp = if (removed) p.now.wp else p.wp,
                wpName = if (removed) (p.now.wp as? WpChoice.File)?.let { waypoints.state.value.listName } else p.wpName,
            ),
        )
        if (removed) refreshPreview()
    }

    /**
     * 軌跡の「ほかの場所から選ぶ…」で選んだファイル: 軌跡なら履歴に入れて選ぶ（読み込むのは「読み込む」で）。
     * zip ならセッションを選んでもらう。WP リストのファイル・読めないファイルは入れずに知らせる
     */
    fun addTrack(uri: Uri?) {
        uri ?: return
        FileAccess.take(core.app, uri)
        core.scope.launch {
            runCatching { withContext(Dispatchers.IO) { files.tracks.open(uri, null) } }
                .onSuccess { opened ->
                    when (opened) {
                        is OpenedTrack.Track -> addTrackRow(
                            RecentFile(uri.toString(), opened.track.fileName, System.currentTimeMillis(), null, opened.track.result.fixes.minOfOrNull { it.timeMs }),
                        )
                        is OpenedTrack.Sessions -> box.update { it.copy(zip = opened.zip) }
                    }
                }
                .onFailure { e ->
                    files.releaseUnused(listOf(uri.toString()))
                    box.update { it.copy(message = trackOpenError(e, uiText(R.string.what_chosen_file))) }
                }
        }
    }

    /** 「ほかの場所から選ぶ…」の zip のセッションを選んだ: その行を履歴に入れて選ぶ */
    fun addZipSession(entryName: String) {
        val p = box.ui.value ?: return
        val zip = p.zip ?: return
        val s = zip.sessions.firstOrNull { it.entryName == entryName } ?: return
        box.ui.value = p.copy(zip = null)
        addTrackRow(RecentFile(zip.uri.toString(), zip.displayName, System.currentTimeMillis(), entryName, s.summary.startMs, s.comment.ifEmpty { null }))
    }

    /** zip のセッションを選ばずに閉じた: 入れない（どこにも使っていなければ権限を返す） */
    fun dismissZip() {
        val p = box.ui.value ?: return
        val uri = p.zip?.uri?.toString()
        box.ui.value = p.copy(zip = null)
        files.releaseUnused(listOfNotNull(uri))
    }

    private fun addTrackRow(file: RecentFile) {
        files.record(files.tracks, file)
        val p = box.ui.value ?: return
        readable = readable + (file.uri to true)
        val tracks = files.tracks.recent.map { r -> r.row().copy(openable = readable[r.uri]) }
        box.ui.value = favorites.withStar(p.copy(tracks = tracks, track = TrackKey(file.uri, file.entry), trackName = file.name, message = null))
        refreshPreview()
    }

    /** WP の「ほかの場所から選ぶ…」で選んだファイル: WP リストなら履歴に入れて選ぶ（読み込むのは「読み込む」で） */
    fun addWp(uri: Uri?) {
        uri ?: return
        FileAccess.take(core.app, uri)
        core.scope.launch {
            runCatching { withContext(Dispatchers.IO) { files.waypoints.load(uri, core.zone) } }
                .onSuccess { loaded ->
                    files.record(files.waypoints, uri, loaded.displayName, count = loaded.result.waypoints.size)
                    readable = readable + (uri.toString() to true)
                    box.update { p ->
                        favorites.withStar(
                            p.copy(
                                wps = files.waypoints.recent.map { r -> r.row().copy(openable = readable[r.uri]) },
                                wp = WpChoice.File(uri.toString()), wpName = loaded.displayName, message = null,
                            ),
                        )
                    }
                    refreshPreview()
                }
                .onFailure { e ->
                    files.releaseUnused(listOf(uri.toString()))
                    box.update { it.copy(message = waypointOpenError(e, uiText(R.string.what_chosen_file))) }
                }
        }
    }

    /**
     * 選んでいる軌跡と WP のプレビューを描き直す: 軌跡はサムネイル（キャッシュ。なければ読んで作る）、WP はファイルならその点（キャッシュ）、
     * 「なし」なら描かない、ファイルのない今の WP なら今の WP
     */
    private fun refreshPreview() {
        val p = box.ui.value ?: return
        previewJob?.cancel()
        val track = p.track
        val wp = p.wp
        val keep = core.engine.state.waypoints.map { LatLon(it.lat, it.lon) }
        box.ui.value = p.copy(preview = p.preview.copy(loading = true))
        previewJob = core.scope.launch {
            val t = withContext(Dispatchers.IO) { track?.let { k -> runCatching { previewTrack(k) } } }
            val w: List<LatLon>? = when (wp) {
                WpChoice.Current -> keep
                WpChoice.None -> null
                is WpChoice.File -> withContext(Dispatchers.IO) {
                    runCatching {
                        box.files.wpPoints(wp.uri.toUri()) { files.waypoints.load(wp.uri.toUri(), core.zone).result.waypoints.map { LatLon(it.lat, it.lon) } }
                    }.getOrNull()
                }
            }
            val now = box.ui.value ?: return@launch
            if (now.track != track || now.wp != wp) return@launch
            val thumb = t?.getOrNull()
            box.ui.value = now.copy(
                preview = PreviewUi(
                    track = thumb,
                    wps = w.orEmpty(),
                    wpCount = if (wp == WpChoice.None) null else w?.size,
                    sessionUnknown = t?.isSuccess == true && thumb == null,
                    failed = t?.isFailure == true,
                ),
            )
        }
    }

    /** 軌跡のサムネイル。zip でセッションが分からないとき（セッションが 2 つ以上）は null */
    private fun previewTrack(k: TrackKey): TrackThumb? = box.files.trackThumb(k.uri.toUri(), k.entry) {
        when (val o = files.tracks.open(k.uri.toUri(), k.entry)) {
            is OpenedTrack.Track -> o.track.result.fixes
            is OpenedTrack.Sessions -> o.zip.sessions.singleOrNull()?.let { s ->
                (files.tracks.open(k.uri.toUri(), s.entryName) as? OpenedTrack.Track)?.track?.result?.fixes
            }
        }
    }

    /** 「読み込む」で何をするか（core の PickLoad.plan）。画面が開いていなければ null */
    fun plan(): PickLoad.Plan? = box.ui.value?.let { PickLoad.plan(it.selection, it.now) }

    /**
     * 「読み込む」: 選んでいる軌跡と WP を、今読み込んでいるものと比べて、変わった側だけを読み込む・外す
     * （「なし」は外す。確かめは画面が出す: WP を外す・替えるときに書き出していない編集があるときだけ）。組は覚えない
     */
    fun load() {
        val plan = plan() ?: return
        if (plan.nothing) return
        previewJob?.cancel()
        box.ui.value = null
        when (val w = plan.wp) {
            PickLoad.WpStep.Keep -> Unit
            PickLoad.WpStep.Clear -> waypoints.clear(message = null)
            is PickLoad.WpStep.Load -> waypoints.load(w.uri.toUri(), isSaved = false)
        }
        when (val t = plan.track) {
            PickLoad.TrackStep.Keep -> Unit
            PickLoad.TrackStep.Clear -> replay.clear()
            is PickLoad.TrackStep.Load -> replay.open(t.key.uri.toUri(), t.key.entry)
        }
    }
}

/** 選ぶ画面の係どうしで共有するもの: 画面の状態（開いていなければ null）・画面の覚え・フォルダとお気に入りのファイル */
internal class PickerBox(core: NavCore) {
    val ui = MutableStateFlow<TrackPickerUi?>(null)

    /** 画面の覚えを置く所（軌跡の覚えと同じ） */
    val prefs = PrefsKeyValueStore(core.app.getSharedPreferences("replay", Context.MODE_PRIVATE))
    val memory = PickerMemory(prefs)
    val files = PickerFiles(core.app)

    fun update(f: (TrackPickerUi) -> TrackPickerUi) {
        ui.value = ui.value?.let(f)
    }

    /** 選び直したフォルダの前の許可を、ほかで使っていなければ返す */
    fun releaseTreeIfUnused(old: String?, new: String) {
        if (PickerMemory.shouldReleaseTree(old, new, memory.trees())) files.releasePermission(old!!.toUri())
    }
}
