package io.github.eightbrows.navhud.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.io.CoordinateText
import io.github.eightbrows.navhud.core.io.StepsStatus
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.LastPositionSaver
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.StepsTimeline
import io.github.eightbrows.navhud.core.nav.TemporaryWaypoints
import io.github.eightbrows.navhud.core.nav.Trail
import io.github.eightbrows.navhud.core.nav.WaypointTimes
import io.github.eightbrows.navhud.core.nav.resetAll
import io.github.eightbrows.navhud.core.nav.storeActive
import io.github.eightbrows.navhud.core.replay.LiveClock
import io.github.eightbrows.navhud.core.replay.ReplayClock
import io.github.eightbrows.navhud.core.replay.ReplaySpeed
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.LoadSummary
import io.github.eightbrows.navhud.core.nav.SettingsSession
import io.github.eightbrows.navhud.core.view.SettingsOutline
import io.github.eightbrows.navhud.core.view.SettingsSectionId
import io.github.eightbrows.navhud.source.AppLanguage
import io.github.eightbrows.navhud.source.BaseMapStore
import io.github.eightbrows.navhud.source.LiveGpsSource
import io.github.eightbrows.navhud.source.MaxElevStore
import io.github.eightbrows.navhud.source.MslAltitude
import io.github.eightbrows.navhud.source.LiveLocationBus
import io.github.eightbrows.navhud.source.LoadedTrack
import io.github.eightbrows.navhud.source.NavLocationService
import io.github.eightbrows.navhud.source.ReplayPositionSource
import io.github.eightbrows.navhud.source.SettingsStore
import io.github.eightbrows.navhud.source.SettingsFileStore
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileError
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import io.github.eightbrows.navhud.core.nav.SettingsCodec
import io.github.eightbrows.navhud.core.nav.SettingsLibrary
import io.github.eightbrows.navhud.source.TrackDocumentStore
import io.github.eightbrows.navhud.source.OpenedTrack
import io.github.eightbrows.navhud.core.io.FileKindException
import io.github.eightbrows.navhud.core.io.RecentFile
import io.github.eightbrows.navhud.core.io.RecentFiles
import io.github.eightbrows.navhud.core.io.TrackKey
import io.github.eightbrows.navhud.core.io.TrackWpPairs
import io.github.eightbrows.navhud.core.io.WpChoice
import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.FavoriteSources
import io.github.eightbrows.navhud.core.io.Favorites
import io.github.eightbrows.navhud.core.io.FavoritesJson
import io.github.eightbrows.navhud.core.io.FavoritesRead
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.io.PickerMemory
import io.github.eightbrows.navhud.core.io.PickMode
import io.github.eightbrows.navhud.core.io.PickLoad
import io.github.eightbrows.navhud.core.io.PickModes
import io.github.eightbrows.navhud.core.io.PickerSource
import io.github.eightbrows.navhud.core.io.StartupWaypoints
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.view.TrackThumb
import io.github.eightbrows.navhud.source.PickerFiles
import io.github.eightbrows.navhud.source.PrefsKeyValueStore
import io.github.eightbrows.navhud.source.ZipSessions
import io.github.eightbrows.navhud.source.FileAccess
import io.github.eightbrows.navhud.core.io.SessionZipError
import io.github.eightbrows.navhud.core.io.SessionZipException
import io.github.eightbrows.navhud.source.WaypointDocumentStore
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 軌跡と WP を選ぶ画面の覚えを置く所（20261209-D07。軌跡の覚えと同じ） */
private const val PICKER_PREFS = "replay"
private const val KEY_FAV_SOURCES = "picker_fav_sources"

/** リプレイのファイルと進み具合（NavState の外の、確認用画面のための情報）。 */
data class ReplayUiState(
    val fileName: String? = null,
    /** ファイルの名前だけ（zip でもセッションを付けない）と、zip のセッションの名前（20261104-D03。ファイルの画面に出す） */
    val file: String? = null,
    val session: String? = null,
    val fixCount: Int = 0,
    val skippedLines: Int = 0,
    val loading: Boolean = false,
    val finished: Boolean = false,
    val message: UiText? = null,
    /** 倍速（×1 / ×2 / ×5 / ×10 / ×30） */
    val speed: Int = 1,
    /** トラックの最初と最後の時刻（シークバーの範囲） */
    val startMs: Long? = null,
    val endMs: Long? = null,
    /** zip を開いて、セッションを選んでもらっているところ（一覧を出す）。選ぶか閉じるまで */
    val sessions: ZipSessions? = null,
) {
    val ready: Boolean get() = fileName != null && !loading
}

/** WP リストのファイルと、WP 関連の画面の状態。 */
data class WaypointUiState(
    /** 読み込んだか書き出したファイルの名前。リストなしなら null */
    val listName: String? = null,
    /** 未エクスポートの編集がある */
    val dirty: Boolean = false,
    val message: UiText? = null,
    /** 「前回のリスト」がある */
    val hasSavedList: Boolean = false,
    val loading: Boolean = false,
) {
    /**
     * WP リストをクリアしたあと（20261102-D01）: リストを読み込んでいないとき（起動のときに前回のリストを開かなかったとき）と同じ。
     * 前回のリストはない
     */
    fun cleared(message: UiText?): WaypointUiState =
        WaypointUiState(hasSavedList = false, message = message)
}

/** 最近のファイル（履歴）の種類: 軌跡か WP リストか（20261212-D06 に前のファイルの画面の RecentKind から名前を変えた） */
enum class RecentKind { TRACK, WAYPOINTS }

/**
 * 最近のファイルの 1 行。openable: 開けるか（確かめている間は null。押せる）。
 * 20261209-D06 から（軌跡と WP を選ぶ画面）: entry は zip の中のセッション、startMs は軌跡の最初の点の時刻、comment はセッションのコメント、count は WP の数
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

private fun RecentFile.row(): RecentFileRow = RecentFileRow(uri, name, openedAtMs, null, entry, startMs, comment, count)

/**
 * NavState を StateFlow で公開する。NavEngine への入力（Fix・tick）はすべてメインスレッドから行う。
 * LIVE は GPS（フォアグラウンドサービス）とコンパス、REPLAY は track.csv。
 */
class NavViewModel(app: Application) : AndroidViewModel(app) {

    /**
     * 端末のタイムゾーン。使うたびに読む（20261121-D06。前は起動時に一度だけ取っていたので、アプリを開いている間に
     * ゾーンが変わると、TGT・DDL のカウントダウンだけ前のゾーンのままだった。TIME・ETA の表示は MainScreen で毎回読んでいる）
     */
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val store = TrackDocumentStore(app)
    private val wpStore = WaypointDocumentStore(app)
    private val clock = ReplayClock { SystemClock.elapsedRealtime() }
    private val settingsStore = SettingsStore(app)

    // 設定ファイル（20261209-D04）: 自分の設定（settingsStore）と、アプリの領域のほかの設定ファイル
    private val fileStore = SettingsFileStore(app, settingsStore)
    private val library = SettingsLibrary(fileStore)

    // 使っている設定ファイル（ふだんは自分の設定）と INPUT（LIVE / REPLAY）で始める
    private val engine = NavEngine(library.loadActive(), { ZoneId.systemDefault() }, settingsStore.input)

    private val _state = MutableStateFlow(engine.state)
    val state: StateFlow<NavState> = _state.asStateFlow()

    /** 位置の状態の点滅（20261212-D04）: 状態が変わった時刻（端末の経過時間）を、状態を出すときに覚える。画面を離れても続く */
    val fixBlink = FixBlink().also { it.update(engine.state.fixStatus, SystemClock.elapsedRealtime()) }

    private val _replay = MutableStateFlow(ReplayUiState())
    val replay: StateFlow<ReplayUiState> = _replay.asStateFlow()

    private val _wp = MutableStateFlow(WaypointUiState(hasSavedList = wpStore.savedUri != null))
    val wp: StateFlow<WaypointUiState> = _wp.asStateFlow()

    /** 読み込んだ結果などのひとこと（20261103-D01）。Tuning.NOTICE_MS で消える。続けて来たものは行を分けて並べる */
    private val _notices = MutableStateFlow<List<UiText>>(emptyList())
    val notices: StateFlow<List<UiText>> = _notices.asStateFlow()
    private var noticeJob: Job? = null

    private fun showNotice(text: UiText) {
        _notices.value = _notices.value + text
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(Tuning.NOTICE_MS)
            _notices.value = emptyList()
        }
    }

    private val _live = MutableStateFlow(LiveUiState())
    val live: StateFlow<LiveUiState> = _live.asStateFlow()

    /** 背景地図（§8）。起動のあとに読み終わるまでは null（その間は描かない） */
    private val _baseMap = MutableStateFlow<BaseMap?>(null)
    val baseMap: StateFlow<BaseMap?> = _baseMap.asStateFlow()

    private var source: ReplayPositionSource? = null
    private var trackFixes: List<Fix> = emptyList()
    private var fixJob: Job? = null

    private var panJob: Job? = null
    private var foreground = false

    /** 前回最後にいた位置を覚え直すか（20261024-D04） */
    private val lastPositionSaver = LastPositionSaver()
    private var lastLiveFix: Fix? = null

    init {
        // 位置が来るまでの地図の中心: 前回最後にいた位置、なければ皇居（20261024-D04）
        // （publish は、このクラスの全部の値ができてから動くよう、コルーチンで呼ぶ）
        LastPositionSaver.idleCenter(settingsStore.lastPosition).let { (lat, lon) ->
            engine.setIdleCenter(lat, lon)
            viewModelScope.launch { publish(engine.state) }
        }
        // 前回のファイル。zip なら前回選んだセッションを開く（見つからなければ一覧を出す）
        store.savedUri?.let { load(it, isSaved = true, entryName = store.savedEntry) }
        // 前回の WP リスト（20261212-D06 から軌跡と同じく、いつも開く。設定「前回の WP リストを自動で開く」はなくした）。
        // 前回のリストがなければ WP なしで始める（core の StartupWaypoints）
        if (StartupWaypoints.openPrevious(wpStore.savedUri != null)) openPreviousList()
        // 時計の tick。Fix が来ない欠損区間でも NO FIX とカウントダウンを進める
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_MS)
                nowMs()?.let { publish(engine.onTick(it)) }
            }
        }
        // LIVE: サービスが受け取った GPS の Fix
        viewModelScope.launch {
            LiveLocationBus.fixes.collect {
                if (kind == SourceKind.LIVE) {
                    publish(engine.onFix(it, LiveClock.nowMs()))
                    rememberPosition(it)
                }
            }
        }
        viewModelScope.launch {
            LiveLocationBus.gpsEnabled.collect { _live.value = _live.value.copy(gpsEnabled = it) }
        }
        // 最高標高のファイル（assets）を読む。読めたら地上高を出す（20261025-D07）
        viewModelScope.launch {
            val terrain = withContext(Dispatchers.IO) { MaxElevStore.load(getApplication()) }
            if (terrain != null) publish(engine.setTerrain(terrain))
        }
        // 背景地図のファイル（assets）を読む
        viewModelScope.launch {
            // 読むのはかたまりの見出しと点だけ。描くレイヤの線は、ここで（画面とは別のスレッドで）読んでから出す
            _baseMap.value = withContext(Dispatchers.IO) { BaseMapStore.load(getApplication()).also { it.preload(engine.settings.mapLayersInUse()) } }
        }
    }

    /** LIVE の位置を、前回最後にいた位置として覚える（間引いて書く。20261024-D04） */
    private fun rememberPosition(fix: Fix) {
        lastLiveFix = fix
        if (lastPositionSaver.shouldSave(fix)) settingsStore.lastPosition = fix.lat to fix.lon
    }

    override fun onCleared() {
        // 閉じるときは、間引いて書かなかった最後の位置も覚える
        lastLiveFix?.let { settingsStore.lastPosition = it.lat to it.lon }
    }

    /** ファイル選択の結果。キャンセルなら null。 */
    // ---- 軌跡と WP を選ぶ画面（20261209-D06。FILE で開く。20261209-D07 に作り直した: プレビュー・タブ・フォルダ・お気に入り）----

    private val _picker = MutableStateFlow<TrackPickerUi?>(null)
    val picker: StateFlow<TrackPickerUi?> = _picker.asStateFlow()

    /** フォルダ・お気に入り・プレビューのファイル（20261209-D07） */
    private val pickerFiles = PickerFiles(app)
    private val pickerMemory = PickerMemory(PrefsKeyValueStore(app.getSharedPreferences(PICKER_PREFS, android.content.Context.MODE_PRIVATE)))
    private val favSources = FavoriteSources(PrefsKeyValueStore(app.getSharedPreferences(PICKER_PREFS, android.content.Context.MODE_PRIVATE)), KEY_FAV_SOURCES)

    /** 開けるかを確かめた結果（URI → 開けるか）。画面を開くたびに確かめ直す */
    private var pickerReadable: Map<String, Boolean> = emptyMap()

    /** 「読み込む」で zip のセッションをまだ選んでいない軌跡を読み込んだとき、セッションを選んだら覚える組の WP */
    private var pendingPairWp: WpChoice? = null

    /** お気に入りのフォルダを選んだら、続けて今の組を入れる（初めて ☆ を押したとき） */
    private var pendingFavorite = false

    private var previewJob: Job? = null

    private fun updatePicker(f: (TrackPickerUi) -> TrackPickerUi) {
        _picker.value = _picker.value?.let(f)
    }

    /**
     * 画面を開く: 前回のタブ（初めは軌跡）。前回読み込んだ軌跡（なければ履歴のいちばん上）と、その軌跡と組にした WP を選んでおく
     * （2 回目は「読み込む」だけで済む）。開けるか（履歴）と WP の数（前の版の行）を IO スレッドで確かめ、組の WP が読めなければ
     * 「WPを変えない」にして「前回の WP が見つかりません」。フォルダは前回のスキャンの結果を出す（スキャンは「スキャン」を押したときだけ）
     */
    fun openTrackPicker() {
        pickerReadable = emptyMap()
        pendingFavorite = false
        val tracks = store.recent.map { it.row() }
        val last = store.savedUri?.let { TrackKey(it.toString(), store.savedEntry) }
        val track = TrackWpPairs.initialTrack(tracks.map { it.key }, last)
        val trackRow = tracks.firstOrNull { it.key == track }
        _picker.value = withAutoWp(
            TrackPickerUi(
                tab = pickerMemory.tab,
                trackSource = pickerMemory.source(PickerTab.TRACKS),
                wpSource = pickerMemory.source(PickerTab.WPS),
                tracks = tracks, wps = wpStore.recent.map { it.row() },
                trackFolder = FolderUi(chosen = pickerMemory.folder(FolderRole.TRACK) != null),
                wpFolder = FolderUi(chosen = pickerMemory.folder(FolderRole.WP) != null),
                favorites = FavoritesUi(chosen = pickerMemory.folder(FolderRole.FAVORITES) != null, loading = true),
                track = track, trackName = trackRow?.name,
                previewShow = pickerMemory.previewShow,
                mode = pickerMemory.pickMode,
            ),
        )
        checkPicker()
        loadCachedScans()
        loadFavorites()
        refreshPreview()
    }

    fun closeTrackPicker() {
        previewJob?.cancel()
        _picker.value = null
    }

    fun setPickerTab(tab: PickerTab) {
        pickerMemory.tab = tab
        updatePicker { it.copy(tab = tab, message = null) }
    }

    /** プレビューの左のボタン（20261211-D01）: 軌跡＋WP → 軌跡のみ → WP のみ → 軌跡＋WP。描き方だけで、読み込む組は変えない。最後のものを覚える */
    fun nextPreviewShow() {
        val next = (_picker.value?.previewShow ?: pickerMemory.previewShow).next()
        pickerMemory.previewShow = next
        updatePicker { it.copy(previewShow = next) }
    }

    fun setPickerSource(tab: PickerTab, source: PickerSource) {
        pickerMemory.setSource(tab, source)
        updatePicker { if (tab == PickerTab.WPS) it.copy(wpSource = source, message = null) else it.copy(trackSource = source, message = null) }
    }

    /**
     * 選び方のモード（20261212-D03）: 最後に選んだものを覚える。履歴優先に替えたときは、WP を自分で選び直していなければ組の WP を選び直す。
     * 選択優先に替えたときは今の WP のまま（「（前回の組）」は消す）
     */
    fun setPickMode(mode: PickMode) {
        pickerMemory.pickMode = mode
        val before = _picker.value?.wp
        updatePicker { withAutoWp(it.copy(mode = mode, message = null)) }
        if (_picker.value?.wp != before) refreshPreview()
    }

    /** 軌跡を選ぶ: 履歴優先なら WP はその軌跡と組にした WP を選び直す。選択優先なら WP は変えない（20261212-D03） */
    fun selectPickerTrack(key: TrackKey, name: String) {
        updatePicker { withAutoWp(it.copy(track = key, trackName = name, trackNone = false, wpTouched = false, message = null)) }
        refreshPreview()
    }

    /**
     * 軌跡の一覧の先頭の「軌跡なし」（20261212-D06。WP の「WPなし」と同じ形）: 読み込むと今の軌跡を外す（前の「クリア」）。
     * 組はないので、履歴優先でも WP は「WPを変えない」（自分で選んだ WP はそのまま）
     */
    fun selectPickerTrackNone() {
        updatePicker { withAutoWp(it.copy(track = null, trackName = null, trackNone = true, message = null)) }
        refreshPreview()
    }

    /** WP を選び直す（自分で選んだので、あとから自動で変えない） */
    fun selectPickerWp(choice: WpChoice, name: String?) {
        updatePicker { withStar(it.copy(wp = choice, wpName = name, wpMissing = false, wpTouched = true, wpFromPair = false, message = null)) }
        refreshPreview()
    }

    /** お気に入りの行を押した: その組の軌跡と WP を選ぶ（ファイルが見つからなければ何もしない） */
    fun selectFavorite(row: FavoriteRow) {
        if (row.missing) return
        val t = row.trackUri ?: return
        updatePicker {
            withStar(
                it.copy(
                    track = TrackKey(t, row.fav.session), trackName = row.fav.track, trackNone = false,
                    wp = row.wpUri?.let(WpChoice::File) ?: WpChoice.None, wpName = row.fav.wp,
                    wpMissing = false, wpTouched = true, wpFromPair = false, message = null,
                ),
            )
        }
        refreshPreview()
    }

    /**
     * WP で選ぶもの（core の PickModes.wpFor）: 自分で選び直していれば・選択優先ならそのまま。履歴優先なら軌跡の組から
     * （TrackWpPairs.autoPick。見るのは履歴と WP のフォルダの一覧）
     */
    private fun withAutoWp(p: TrackPickerUi): TrackPickerUi {
        val pair = p.track?.let(store.pairs::get)
        val known = p.wps.map { it.uri } + p.wpFolder.scan?.items.orEmpty().map { it.uri }
        val pick = PickModes.wpFor(p.mode, p.wpTouched, p.wp, pair, known) { pickerReadable[it] }
        // 名前: 自動で選んだときは一覧から（前と同じ）。そのままのときは今の名前
        val name = if (p.wpTouched || p.mode == PickMode.SELECTION) p.wpName else (pick.choice as? WpChoice.File)?.let { c -> wpNameOf(p, c.uri) }
        return withStar(p.copy(wp = pick.choice, wpName = name, wpMissing = pick.missing, wpFromPair = pick.fromPair))
    }

    private fun wpNameOf(p: TrackPickerUi, uri: String): String? =
        p.wps.firstOrNull { it.uri == uri }?.name ?: p.wpFolder.scan?.items?.firstOrNull { it.uri == uri }?.name
            ?: p.favorites.rows.firstOrNull { it.wpUri == uri }?.fav?.wp

    /** 開けるか・WP の数を確かめて、一覧と自動で選ぶものを直す */
    private fun checkPicker() {
        val p = _picker.value ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val (readable, counts) = withContext(Dispatchers.IO) {
                val uris = (p.tracks + p.wps).map { it.uri }.distinct()
                val ok = uris.associateWith { FileAccess.canOpen(app, it) }
                // 前の版で入れた WP の行は数がないので、読んで数える（読めなければ数なし）
                val n = p.wps.filter { it.count == null && ok[it.uri] == true }
                    .mapNotNull { r -> runCatching { r.uri to wpStore.load(r.uri.toUri(), zone).result.waypoints.size }.getOrNull() }.toMap()
                ok to n
            }
            pickerReadable = pickerReadable + readable
            for ((uri, n) in counts) wpStore.recent.firstOrNull { it.uri == uri }?.let { wpStore.updateRecent(it.copy(count = n)) }
            val before = _picker.value ?: return@launch
            updatePicker { now ->
                withAutoWp(
                    now.copy(
                        tracks = now.tracks.map { it.copy(openable = readable[it.uri] ?: it.openable) },
                        wps = now.wps.map { it.copy(openable = readable[it.uri] ?: it.openable, count = it.count ?: counts[it.uri]) },
                    ),
                )
            }
            if (_picker.value?.wp != before.wp) refreshPreview()
        }
    }

    // ---- フォルダ（20261209-D07）----

    private fun folderOf(p: TrackPickerUi, role: FolderRole): FolderUi = if (role == FolderRole.WP) p.wpFolder else p.trackFolder

    private fun withFolder(p: TrackPickerUi, role: FolderRole, f: FolderUi): TrackPickerUi =
        if (role == FolderRole.WP) p.copy(wpFolder = f) else p.copy(trackFolder = f)

    /** 前回のスキャンの結果（キャッシュ）を出す。なければ「まだスキャンしていません」 */
    private fun loadCachedScans() {
        viewModelScope.launch {
            for (role in listOf(FolderRole.TRACK, FolderRole.WP)) {
                val tree = pickerMemory.folder(role) ?: continue
                val (scan, name) = withContext(Dispatchers.IO) {
                    val s = pickerFiles.cachedScan(role, tree)
                    s to (s?.folderName ?: runCatching { pickerFiles.folderName(tree.toUri()) }.getOrNull())
                }
                updatePicker { withFolder(it, role, folderOf(it, role).copy(name = name, scan = scan)) }
            }
            updatePicker { withAutoWp(it) }
        }
    }

    /** 「スキャン」: フォルダの中だけを読み直す（大きさ・更新日時の変わっていないファイルは前の結果を使う） */
    fun scanFolder(role: FolderRole) {
        val tree = pickerMemory.folder(role) ?: return
        updatePicker { withFolder(it, role, folderOf(it, role).copy(scanning = true, lost = false)).copy(message = null) }
        viewModelScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { pickerFiles.scan(role, tree, zone) } }
            updatePicker { p ->
                val f = folderOf(p, role)
                withAutoWp(
                    withFolder(
                        p, role,
                        r.fold(
                            { FolderUi(chosen = true, name = it.folderName, scan = it) },
                            { FolderUi(chosen = true, name = f.name, scan = f.scan, lost = true) },
                        ),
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
        val old = pickerMemory.chosenFolder(role)
        pickerFiles.takePermission(uri, write = false)
        pickerMemory.setFolder(role, tree)
        releaseTreeIfUnused(old, tree)
        updatePicker { withFolder(it, role, FolderUi(chosen = true)) }
        scanFolder(role)
        // WP のフォルダを選んでいなければ、軌跡のフォルダを使う（WP の一覧も同じフォルダでスキャンし直す）
        if (role == FolderRole.TRACK && pickerMemory.chosenFolder(FolderRole.WP) == null) {
            updatePicker { withFolder(it, FolderRole.WP, FolderUi(chosen = true)) }
            scanFolder(FolderRole.WP)
        }
    }

    private fun releaseTreeIfUnused(old: String?, new: String) {
        if (PickerMemory.shouldReleaseTree(old, new, pickerMemory.trees())) pickerFiles.releasePermission(old!!.toUri())
    }

    // ---- 履歴（20261209-D06 の一覧）と「ほかの場所から選ぶ…」----

    /** 軌跡の履歴から消す（✕）。組も忘れ、どこにも使っていなければ権限を返す */
    fun removePickerTrack(key: TrackKey) {
        store.removeRecent(key.uri, key.entry)
        store.pairs.prune(store.recent.map { TrackKey(it.uri, it.entry) })
        releaseUnused(listOf(key.uri))
        val p = _picker.value ?: return
        val tracks = p.tracks.filter { it.key != key }
        val removed = p.track == key
        _picker.value = withAutoWp(
            p.copy(
                tracks = tracks,
                track = if (removed) null else p.track, trackName = if (removed) null else p.trackName,
                wpTouched = p.wpTouched && !removed,
            ),
        )
        if (removed) refreshPreview()
    }

    /** WP の履歴から消す（✕）。選んでいたら「WPを変えない」に戻す */
    fun removePickerWp(uri: String) {
        wpStore.removeRecent(uri)
        releaseUnused(listOf(uri))
        val p = _picker.value ?: return
        val wps = p.wps.filter { it.uri != uri }
        val removed = p.wp == WpChoice.File(uri)
        _picker.value = withAutoWp(p.copy(wps = wps, wp = if (removed) WpChoice.Keep else p.wp, wpName = if (removed) null else p.wpName))
        if (removed) refreshPreview()
    }

    /**
     * 軌跡の「ほかの場所から選ぶ…」で選んだファイル: 軌跡なら履歴に入れて選ぶ（読み込むのは「読み込む」で）。
     * zip ならセッションを選んでもらう。WP リストのファイル・読めないファイルは入れずに知らせる
     */
    fun addPickerTrack(uri: Uri?) {
        uri ?: return
        val app = getApplication<Application>()
        FileAccess.takeRead(app, uri.toString())
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { store.open(uri, null) } }
                .onSuccess { opened ->
                    when (opened) {
                        is OpenedTrack.Track -> addPickerTrackRow(
                            RecentFile(uri.toString(), opened.track.fileName, System.currentTimeMillis(), null, opened.track.result.fixes.minOfOrNull { it.timeMs }),
                        )
                        is OpenedTrack.Sessions -> updatePicker { it.copy(zip = opened.zip) }
                    }
                }
                .onFailure { e ->
                    releaseUnused(listOf(uri.toString()))
                    updatePicker { it.copy(message = pickerError(e)) }
                }
        }
    }

    /** 「ほかの場所から選ぶ…」の zip のセッションを選んだ: その行を履歴に入れて選ぶ */
    fun addPickerZipSession(entryName: String) {
        val p = _picker.value ?: return
        val zip = p.zip ?: return
        val s = zip.sessions.firstOrNull { it.entryName == entryName } ?: return
        _picker.value = p.copy(zip = null)
        addPickerTrackRow(RecentFile(zip.uri.toString(), zip.displayName, System.currentTimeMillis(), entryName, s.summary.startMs, s.comment.ifEmpty { null }))
    }

    /** zip のセッションを選ばずに閉じた: 入れない（どこにも使っていなければ権限を返す） */
    fun dismissPickerZip() {
        val p = _picker.value ?: return
        val uri = p.zip?.uri?.toString()
        _picker.value = p.copy(zip = null)
        releaseUnused(listOfNotNull(uri))
    }

    private fun addPickerTrackRow(file: RecentFile) {
        releaseUnused(store.recordRecent(file, null))
        store.pairs.prune(store.recent.map { TrackKey(it.uri, it.entry) })
        val p = _picker.value ?: return
        pickerReadable = pickerReadable + (file.uri to true)
        val tracks = store.recent.map { r -> r.row().copy(openable = pickerReadable[r.uri]) }
        _picker.value = withAutoWp(p.copy(tracks = tracks, track = TrackKey(file.uri, file.entry), trackName = file.name, wpTouched = false, message = null))
        refreshPreview()
    }

    /** WP の「ほかの場所から選ぶ…」で選んだファイル: WP リストなら履歴に入れて選ぶ（読み込むのは「読み込む」で） */
    fun addPickerWp(uri: Uri?) {
        uri ?: return
        val app = getApplication<Application>()
        FileAccess.takeRead(app, uri.toString())
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { wpStore.load(uri, zone) } }
                .onSuccess { loaded ->
                    releaseUnused(wpStore.recordRecent(RecentFile(uri.toString(), loaded.displayName, System.currentTimeMillis(), count = loaded.result.waypoints.size), null))
                    pickerReadable = pickerReadable + (uri.toString() to true)
                    updatePicker { p ->
                        withStar(
                            p.copy(
                                wps = wpStore.recent.map { r -> r.row().copy(openable = pickerReadable[r.uri]) },
                                wp = WpChoice.File(uri.toString()), wpName = loaded.displayName, wpMissing = false, wpTouched = true, message = null,
                            ),
                        )
                    }
                    refreshPreview()
                }
                .onFailure { e ->
                    releaseUnused(listOf(uri.toString()))
                    updatePicker {
                        it.copy(
                            message = (e as? FileKindException)?.let { k -> uiText(R.string.msg_not_wp_list, k.fileName) }
                                ?: uiText(R.string.msg_read_failed, uiText(R.string.what_chosen_file), e.reason()),
                        )
                    }
                }
        }
    }

    private fun pickerError(e: Throwable): UiText {
        val what = uiText(R.string.what_chosen_file)
        return when {
            e is FileKindException -> uiText(R.string.msg_not_track, e.fileName)
            (e as? SessionZipException)?.error == SessionZipError.BROKEN -> uiText(R.string.msg_zip_broken, what)
            (e as? SessionZipException)?.error == SessionZipError.NO_TRACK -> uiText(R.string.msg_zip_no_track, what)
            else -> uiText(R.string.msg_read_failed_retry, what, e.reason())
        }
    }

    // ---- プレビュー（20261209-D07。見た目だけ。読み込む前の HUD には何も影響しない）----

    /**
     * 選んでいる軌跡と WP のプレビューを描き直す: 軌跡はサムネイル（キャッシュ。なければ読んで作る）、WP は「WPを変えない」なら今の WP、
     * 「WPなし」なら描かない、ファイルならその点（キャッシュ）
     */
    private fun refreshPreview() {
        val p = _picker.value ?: return
        previewJob?.cancel()
        val track = p.track
        val wp = p.wp
        val keep = engine.state.waypoints.map { LatLon(it.lat, it.lon) }
        _picker.value = p.copy(preview = p.preview.copy(loading = true))
        previewJob = viewModelScope.launch {
            val t = withContext(Dispatchers.IO) { track?.let { k -> runCatching { previewTrack(k) } } }
            val w: List<LatLon>? = when (wp) {
                WpChoice.Keep -> keep
                WpChoice.None -> null
                is WpChoice.File -> withContext(Dispatchers.IO) {
                    runCatching {
                        pickerFiles.wpPoints(wp.uri.toUri()) { wpStore.load(wp.uri.toUri(), zone).result.waypoints.map { LatLon(it.lat, it.lon) } }
                    }.getOrNull()
                }
            }
            val now = _picker.value ?: return@launch
            if (now.track != track || now.wp != wp) return@launch
            val thumb = t?.getOrNull()
            _picker.value = now.copy(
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
    private fun previewTrack(k: TrackKey): TrackThumb? = pickerFiles.trackThumb(k.uri.toUri(), k.entry) {
        when (val o = store.open(k.uri.toUri(), k.entry)) {
            is OpenedTrack.Track -> o.track.result.fixes
            is OpenedTrack.Sessions -> o.zip.sessions.singleOrNull()?.let { s ->
                (store.open(k.uri.toUri(), s.entryName) as? OpenedTrack.Track)?.track?.result?.fixes
            }
        }
    }

    // ---- お気に入り（20261209-D07）----

    private fun favTree(): Uri? = pickerMemory.folder(FolderRole.FAVORITES)?.toUri()

    /** お気に入りの一覧を読む（favorites.json とフォルダの中のファイル）。読めなければ前に読んだ一覧を薄く出す */
    private fun loadFavorites() {
        val tree = favTree()
        val favId = pickerMemory.favoritesDocId
        if (tree == null || favId == null) {
            updatePicker { withStar(it.copy(favorites = FavoritesUi(chosen = false))) }
            return
        }
        // 20261209-D07 の Documents のまま（20261210-D01）: NavHUD を選び直してもらう（行は前に読んだもので薄く出す）
        if (pickerMemory.favoritesNeedMove()) {
            val last = (pickerMemory.lastFavorites?.let(FavoritesJson::read) as? FavoritesRead.Ok)?.list.orEmpty()
            updatePicker { withStar(it.copy(favorites = FavoritesUi(chosen = true, move = true, rows = last.map { f -> FavoriteRow(f, null, null) }))) }
            return
        }
        viewModelScope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val files = pickerFiles.favoriteFiles(tree, favId)
                    val (read, text) = pickerFiles.readFavorites(tree, favId)
                    Triple(files, read, text)
                }
            }
            val ui = r.fold(
                { (files, read, text) ->
                    when (read) {
                        is FavoritesRead.Ok -> {
                            text?.let { pickerMemory.lastFavorites = it }
                            favSources.prune(read.list.map { it.key })
                            FavoritesUi(chosen = true, rows = read.list.map { f -> FavoriteRow(f, files[f.track]?.first?.toString(), f.wp?.let { files[it]?.first?.toString() }) })
                        }
                        is FavoritesRead.Error -> FavoritesUi(chosen = true, bad = true)
                    }
                },
                {
                    val last = (pickerMemory.lastFavorites?.let(FavoritesJson::read) as? FavoritesRead.Ok)?.list.orEmpty()
                    FavoritesUi(chosen = true, lost = true, rows = last.map { FavoriteRow(it, null, null) })
                },
            )
            updatePicker { withStar(it.copy(favorites = ui)) }
        }
    }

    /** 「WPを変えない」のときに組にする WP: 今読み込んでいる WP のファイル。WP がなければ WPなし。ファイルのない WP なら組にできない */
    private sealed interface KeepWp {
        data class File(val uri: String) : KeepWp
        data object None : KeepWp
        data object NoFile : KeepWp
    }

    private fun keepWp(): KeepWp = when {
        waypoints.isEmpty() -> KeepWp.None
        _wp.value.listName != null && wpStore.savedUri != null -> KeepWp.File(wpStore.savedUri.toString())
        else -> KeepWp.NoFile
    }

    /** 今の組の WP（WPなしは null）。組にできなければ Unit */
    private fun pairWpUri(p: TrackPickerUi): Any? = when (val w = p.wp) {
        WpChoice.None -> null
        is WpChoice.File -> w.uri
        WpChoice.Keep -> when (val k = keepWp()) {
            is KeepWp.File -> k.uri
            KeepWp.None -> null
            KeepWp.NoFile -> Unit
        }
    }

    /** 今の組がお気に入りに入っているか（★）: お気に入りの行のファイルを選んでいるか、この端末で入れた元のファイルの組か */
    private fun withStar(p: TrackPickerUi): TrackPickerUi {
        val t = p.track ?: return p.copy(starKey = null)
        val wpUri = pairWpUri(p)
        if (wpUri == Unit) return p.copy(starKey = null)
        val rows = p.favorites.rows
        val key = rows.firstOrNull { it.trackUri == t.uri && it.fav.session == t.entry && it.wpUri == wpUri }?.fav?.key
            ?: favSources.get(FavoriteSources.Source(t.uri, t.entry, wpUri as String?))?.takeIf { k -> rows.any { it.fav.key == k } }
        return p.copy(starKey = key)
    }

    /** ☆ / ★: 入っていなければ入れる（初めてならフォルダを選んでもらう）。入っていれば外す（削除と同じ確かめ） */
    fun toggleFavorite() {
        val p = _picker.value ?: return
        if (p.favBusy || p.track == null) return
        p.starKey?.let { key ->
            _picker.value = p.copy(dialog = PickerDialog.RemoveFavorite(key), message = null)
            return
        }
        if (favTree() == null || pickerMemory.favoritesDocId == null || p.favorites.lost || p.favorites.move) {
            pendingFavorite = true
            showFavoritesFolderDialog()
            return
        }
        addFavorite()
    }

    /** 「フォルダを選ぶ」（お気に入りのタブ）: 説明を出す */
    fun askFavoritesFolder() {
        pendingFavorite = false
        showFavoritesFolderDialog()
    }

    /**
     * お気に入りのフォルダの説明を出す（20261210-D01）: 先に保存フォルダ Documents/NavHUD を作ってみて（PickerFiles.ensureAppDir）、
     * 作れたかで説明と選ぶ画面の開く場所を変える
     */
    private fun showFavoritesFolderDialog() {
        val move = pickerMemory.favoritesNeedMove()
        updatePicker { it.copy(message = null, favBusy = true) }
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) { pickerFiles.ensureAppDir() }
            updatePicker { it.copy(favBusy = false, dialog = PickerDialog.FavoritesFolder(ready, move)) }
        }
    }

    fun dismissPickerDialog() {
        pendingFavorite = false
        updatePicker { it.copy(dialog = null) }
    }

    /** 説明の「フォルダを選ぶ」を押した（このあとフォルダを選ぶ画面を出す） */
    fun closePickerDialogForFolder() = updatePicker { it.copy(dialog = null) }

    /**
     * お気に入りのフォルダを選んだ: 読み書きの許可を残し、中に NavHUD/Favorites を見つける（なければ作る）。favorites.json があれば読んで戻す。
     * ☆ を押して選んだときは、続けて今の組を入れる
     */
    fun onFavoritesFolderPicked(uri: Uri?) {
        if (uri == null) {
            pendingFavorite = false
            return
        }
        val old = pickerMemory.chosenFolder(FolderRole.FAVORITES)
        pickerFiles.takePermission(uri, write = true)
        updatePicker { it.copy(favorites = it.favorites.copy(loading = true), favBusy = true) }
        viewModelScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { pickerFiles.resolveFavorites(uri) } }
            r.onSuccess { favId ->
                pickerMemory.setFolder(FolderRole.FAVORITES, uri.toString())
                pickerMemory.appTree = uri.toString()
                pickerMemory.favoritesDocId = favId
                // 前のツリー（20261209-D07 の Documents など）を通して覚えている NavHUD の中のファイルを、NavHUD のツリーを通す形にしてから、前の許可を手放す
                if (old != null && old != uri.toString()) withContext(Dispatchers.IO) { pickerFiles.rewriteStoredUris(old, uri.toString()) }
                releaseTreeIfUnused(old, uri.toString())
                updatePicker { it.copy(favBusy = false) }
                loadFavorites()
                if (pendingFavorite) {
                    pendingFavorite = false
                    addFavorite()
                }
            }.onFailure { e ->
                pendingFavorite = false
                if (uri.toString() != old && uri.toString() !in pickerMemory.trees()) pickerFiles.releasePermission(uri)
                val msg = if (e is PickerFiles.NotAppFolderException) uiText(R.string.msg_fav_not_app_folder, e.name) else uiText(R.string.msg_fav_folder_failed, e.reason())
                updatePicker { it.copy(favBusy = false, favorites = it.favorites.copy(loading = false), message = msg) }
            }
        }
    }

    /**
     * 今の組をお気に入りに入れる: 軌跡と WP のファイルをお気に入りのフォルダにコピーし（同じ中身があれば使い回す）、favorites.json に足す。
     * 「WPを変えない」は今読み込んでいる WP と組にする。いっぱい（100 組）なら知らせて止める
     */
    private fun addFavorite() {
        val p = _picker.value ?: return
        val track = p.track ?: return
        val tree = favTree() ?: return
        val favId = pickerMemory.favoritesDocId ?: return
        val wpUri = pairWpUri(p)
        if (wpUri == Unit) {
            _picker.value = p.copy(message = uiText(R.string.msg_fav_no_wp_file))
            return
        }
        if (p.favorites.rows.size >= Tuning.FAVORITES_MAX) {
            _picker.value = p.copy(message = uiText(R.string.msg_fav_full, Tuning.FAVORITES_MAX))
            return
        }
        _picker.value = p.copy(favBusy = true, message = null)
        viewModelScope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val (read, _) = pickerFiles.readFavorites(tree, favId)
                    val list = (read as? FavoritesRead.Ok)?.list ?: throw FavoritesUnreadable()
                    if (list.size >= Tuning.FAVORITES_MAX) return@withContext Favorites.AddResult.Full to null
                    val trackName = pickerFiles.copyIn(tree, favId, track.uri.toUri())
                    val wpName = (wpUri as String?)?.let { pickerFiles.copyIn(tree, favId, it.toUri()) }
                    val fav = Favorite(trackName, track.entry, wpName, System.currentTimeMillis())
                    val res = Favorites.add(list, fav)
                    if (res is Favorites.AddResult.Added) pickerMemory.lastFavorites = pickerFiles.writeFavorites(tree, favId, res.list)
                    res to fav.key
                }
            }
            r.onSuccess { (res, key) ->
                if (key != null && res != Favorites.AddResult.Full) favSources.set(FavoriteSources.Source(track.uri, track.entry, wpUri as String?), key)
                updatePicker {
                    it.copy(
                        favBusy = false,
                        message = when (res) {
                            is Favorites.AddResult.Added, Favorites.AddResult.Exists -> uiText(R.string.msg_fav_added)
                            Favorites.AddResult.Full -> uiText(R.string.msg_fav_full, Tuning.FAVORITES_MAX)
                        },
                    )
                }
                loadFavorites()
            }.onFailure { e ->
                updatePicker {
                    it.copy(
                        favBusy = false,
                        message = if (e is FavoritesUnreadable) uiText(R.string.picker_fav_bad) else uiText(R.string.msg_fav_failed, e.reason()),
                    )
                }
                if (e !is FavoritesUnreadable) loadFavorites()
            }
        }
    }

    private class FavoritesUnreadable : Exception("favorites.json")

    /** 行の「⋮」の「削除」: 確かめを出す */
    fun askRemoveFavorite(key: FavoriteKey) = updatePicker { it.copy(dialog = PickerDialog.RemoveFavorite(key), message = null) }

    /**
     * お気に入りから外す: favorites.json から消す。deleteFiles ならコピーしたファイルも消す（ほかのお気に入りが使っているファイルは消さず、
     * その旨を出す）。消したファイルを選んでいたら、選びを外す
     */
    fun removeFavorite(key: FavoriteKey, deleteFiles: Boolean) {
        val tree = favTree() ?: return
        val favId = pickerMemory.favoritesDocId ?: return
        updatePicker { it.copy(dialog = null, favBusy = true, message = null) }
        viewModelScope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val (read, _) = pickerFiles.readFavorites(tree, favId)
                    val list = (read as? FavoritesRead.Ok)?.list ?: throw FavoritesUnreadable()
                    val fav = list.firstOrNull { it.key == key } ?: return@withContext emptyList<String>() to emptyList<String>()
                    val rest = Favorites.remove(list, key)
                    pickerMemory.lastFavorites = pickerFiles.writeFavorites(tree, favId, rest)
                    if (!deleteFiles) return@withContext emptyList<String>() to emptyList<String>()
                    val (del, kept) = Favorites.filesOnRemove(fav, rest)
                    pickerFiles.deleteFavoriteFiles(tree, favId, del) to kept
                }
            }
            r.onSuccess { (deleted, kept) ->
                val p = _picker.value
                val files = p?.favorites?.rows?.firstOrNull { it.fav.key == key }
                val gone = listOfNotNull(files?.trackUri?.takeIf { files.fav.track in deleted }, files?.wpUri?.takeIf { files.fav.wp in deleted })
                updatePicker { now ->
                    val clearTrack = now.track?.uri in gone
                    val clearWp = (now.wp as? WpChoice.File)?.uri in gone
                    now.copy(
                        favBusy = false,
                        track = if (clearTrack) null else now.track, trackName = if (clearTrack) null else now.trackName,
                        wp = if (clearWp) WpChoice.Keep else now.wp, wpName = if (clearWp) null else now.wpName,
                        message = if (kept.isEmpty()) uiText(R.string.msg_fav_removed) else uiText(R.string.msg_fav_kept, kept.joinToString("、")),
                    )
                }
                loadFavorites()
                if (gone.isNotEmpty()) refreshPreview()
            }.onFailure { e ->
                updatePicker {
                    it.copy(favBusy = false, message = if (e is FavoritesUnreadable) uiText(R.string.picker_fav_bad) else uiText(R.string.msg_fav_failed, e.reason()))
                }
                loadFavorites()
            }
        }
    }

    // ---- 読み込む ----

    /**
     * 「読み込む」: 選んだ軌跡と WP（または WPなし・変えない）を一度に読み込み、その組（軌跡 → WP / WPなし）を覚える。
     * 「WPを変えない」のときは組を新しく作らない（前の組のまま）。zip でセッションの分からない行（前の版の行）は、
     * セッションの一覧を出し、選んだセッションとの組を覚える
     */
    fun loadPicked() {
        val p = _picker.value ?: return
        val plan = PickLoad.plan(p.track, p.trackNone, p.wp) ?: return
        previewJob?.cancel()
        _picker.value = null
        // 20261212-D06:「軌跡なし」は WP を選んだとおりにして、今の軌跡を外す（前の軌跡のタブの「クリア」と同じ。確かめは画面が出す）。組は覚えない
        if (plan.clearTrack) {
            applyPickedWp(p.wp)
            clearTrack()
            return
        }
        val track = plan.track ?: return
        if (plan.rememberPair) {
            // 組を覚えるのは、選び方のモードによらず同じ（20261212-D03）
            if (track.entry == null && isZipRow(track, p.trackName)) pendingPairWp = p.wp else PickModes.remember(store.pairs, track, p.wp)
        } else {
            pendingPairWp = null
        }
        applyPickedWp(p.wp)
        val uri = track.uri.toUri()
        store.remember(uri)
        track.entry?.let(store::rememberEntry)
        load(uri, isSaved = false, entryName = track.entry)
    }

    /** 選んだ WP にする（WPを変えない / WPなし / ファイル） */
    private fun applyPickedWp(wp: WpChoice) {
        when (wp) {
            WpChoice.Keep -> Unit
            WpChoice.None -> clearWaypointsForPicker()
            is WpChoice.File -> loadWaypoints(wp.uri.toUri(), isSaved = false)
        }
    }

    /** zip の行か（名前で見る。開くまで中身は分からないので、.zip で終わるもの） */
    private fun isZipRow(track: TrackKey, name: String?): Boolean =
        (store.recent.firstOrNull { it.uri == track.uri && it.entry == track.entry }?.name ?: name)?.endsWith(".zip", ignoreCase = true) == true

    /** 「WPなし」で読み込んだ: WP を外す（クリアと同じ。前回の WP リストの覚えも消す） */
    private fun clearWaypointsForPicker() {
        forgetWaypointFile()
        publish(engine.setWaypoints(emptyList()))
        _wp.value = _wp.value.cleared(null)
    }

    /**
     * 開いた結果を最近のファイルに反映する（RecentFiles.recordOpen）: 読めたら入れ、違う種類のファイルなら入れない（入っていれば消す）。
     * 履歴から外れたファイルは、どこにも使っていなければ権限を返す。20261209-D06 から、軌跡はセッション・最初の点の時刻・コメント、
     * WP は数も入れる。軌跡の履歴から外れた軌跡の組（軌跡 → WP）は忘れる
     */
    private fun recordRecent(
        kind: RecentKind, uri: Uri, name: String, error: Throwable? = null,
        entry: String? = null, startMs: Long? = null, comment: String? = null, count: Int? = null,
    ) {
        val file = RecentFile(uri.toString(), name, System.currentTimeMillis(), entry, startMs, comment?.ifEmpty { null }, count)
        val out = if (kind == RecentKind.TRACK) store.recordRecent(file, error) else wpStore.recordRecent(file, error)
        if (kind == RecentKind.TRACK) store.pairs.prune(store.recent.map { TrackKey(it.uri, it.entry) })
        releaseUnused(out)
    }

    /**
     * 読み取りの権限を返す（20261104-D03）: WP リストと軌跡の、最近のファイル・前回のファイル（読み込み中のファイル）の
     * どれでもなくなったファイルだけ（RecentFiles.shouldRelease。前の「もう一方が覚えていれば返さない」の、見るファイルを増やした）
     */
    private fun releaseUnused(uris: Collection<String?>) {
        val inUse = store.inUse() + wpStore.inUse()
        uris.filterNotNull().distinct().filter { RecentFiles.shouldRelease(it, inUse) }.forEach { FileAccess.release(getApplication(), it) }
    }

    /** 前回の軌跡のファイルを忘れる（読めなかったとき・クリアしたとき）。使っていなければ権限も返す */
    private fun forgetTrackFile() = releaseUnused(listOf(store.forget()))

    /** 前回の WP リストを忘れる（読めなかったとき・クリアしたとき）。使っていなければ権限も返す */
    private fun forgetWaypointFile() = releaseUnused(listOf(wpStore.forget()))

    /** 開発用の画面の「軌跡を選ぶ」: 選んだファイルを読み込む */
    fun onTrackPicked(uri: Uri?) {
        if (uri == null) return
        store.remember(uri)
        load(uri, isSaved = false)
    }

    /** zip のセッションの一覧で1つ選んだ（§6.7）。選んだセッションを覚えて、その track.csv を読む。 */
    fun onZipSessionPicked(entryName: String) {
        val zip = _replay.value.sessions ?: return
        store.rememberEntry(entryName)
        // 軌跡と WP を選ぶ画面の「読み込む」で、セッションの分からない zip の行を読み込んだとき（20261209-D06）: 選んだセッションとの組を覚える
        pendingPairWp?.let { store.pairs.set(TrackKey(zip.uri.toString(), entryName), it) }
        pendingPairWp = null
        load(zip.uri, isSaved = false, entryName = entryName)
    }

    /** zip のセッションの一覧を、選ばずに閉じた。何も読み込んでいない状態にする（次の起動でも一覧を出す）。 */
    fun onZipSessionDismissed() {
        pendingPairWp = null
        if (_replay.value.sessions != null) _replay.value = ReplayUiState()
    }

    fun togglePlay() {
        val src = source ?: return
        if (kind != SourceKind.REPLAY || src.finished) return
        if (clock.playing) pauseReplay() else play()
    }

    /** 倍速を1段遅く / 速く（×1 / ×2 / ×5 / ×10 / ×30。端では変えない。保存しない）。 */
    fun slowerReplay() = setReplaySpeed(ReplaySpeed.slower(clock.speed))

    fun fasterReplay() = setReplaySpeed(ReplaySpeed.faster(clock.speed))

    private fun setReplaySpeed(next: Int?) {
        if (next == null) return
        clock.setSpeed(next)
        _replay.value = _replay.value.copy(speed = next)
    }

    /**
     * シーク（§6.7）: トラック時刻を trackMs にする。RATE・通過判定の記録などをリセットし、シーク先の Fix をすぐ出す。
     * 前方へのシークでは飛ばした区間で通った WP を到達にする。後方へは到達状態を残し、先頭まで戻したときだけすべて未到達に戻す。
     */
    fun seekReplay(trackMs: Long) {
        val src = source ?: return
        if (kind != SourceKind.REPLAY) return
        val start = src.startMs ?: return
        val end = src.endMs ?: return
        val t = trackMs.coerceIn(start, end)
        val r = src.seek(t)
        // 前方へのシークでは、飛ばした区間で通った WP を到達にする
        publish(engine.seekReset(toStart = t <= start, passed = r.passed))
        // V/S は、シーク先の前の 60 秒の記録からすぐに出す（20261104-D03）
        engine.primeVerticalSpeed(r.before)
        val fix = r.last
        publish(if (fix != null) engine.onFix(fix, clock.nowMs()) else engine.onTick(clock.nowMs()))
        _replay.value = _replay.value.copy(finished = src.finished)
    }

    /** リプレイを止める。LIVE の「動作中」には影響しない。 */
    private fun pauseReplay() {
        clock.pause()
        if (kind == SourceKind.REPLAY) publish(engine.setPlaying(false))
    }

    private fun play() {
        clock.play()
        publish(engine.setPlaying(true))
    }

    /** 設定を変える（すぐ画面に反映し、保存する）。 */
    fun updateSettings(transform: (NavSettings) -> NavSettings) {
        val before = engine.settings.mapLayersInUse()
        // 今の値（縮尺・地図の表など）を変えたら、選んでいるプリセットの値にも入れる（20261121-D03）
        val next = transform(engine.settings).storeActive()
        publish(engine.updateSettings(next))
        // 使っている設定ファイルに書く（20261209-D04。ほかの設定ファイルを使っている間は、自分の設定は書き換えない）
        library.save(next)
        // 地図レイヤを足したら、そのレイヤの線を別のスレッドで読む（読み終わるまでは、そのレイヤだけ描かない。次の刻みで出る）
        val map = _baseMap.value
        if (map != null && next.mapLayersInUse() != before) viewModelScope.launch(Dispatchers.IO) { map.preload(next.mapLayersInUse()) }
    }

    // ---- 設定を変えた回数（20261212-D07。core の SettingsSession・ChangeCounts）----

    /** 設定画面を開いている間の数え方（開いていなければ null） */
    private var settingsSession: SettingsSession? = null

    /** 設定画面の項目の操作で変える（数える。プリセットの切り替え・初期値に戻すなどは updateSettings で、数えない） */
    fun updateSettingItem(item: String, transform: (NavSettings) -> NavSettings) {
        val before = engine.settings
        updateSettings(transform)
        settingsSession?.record(item, before, engine.settings)
    }

    /** 設定画面を開いた */
    fun beginSettingsSession() {
        settingsSession = SettingsSession(engine.settings)
    }

    /** 設定画面を閉じた: 操作して値が変わった項目に 1 を足す（今使っている設定ファイルに） */
    fun endSettingsSession() {
        val s = settingsSession ?: return
        settingsSession = null
        library.addCounts(s.finish(engine.settings))
        refreshFiles()
    }

    /** 設定ファイルが替わるとき（切り替え・使っている設定ファイルを消した）: それまでの分を前の設定ファイルに数え、新しい設定ファイルで数え直す */
    private inline fun aroundFileChange(block: () -> Unit) {
        val open = settingsSession != null
        endSettingsSession()
        block()
        if (open) beginSettingsSession()
    }

    /** 開発者モードの「回数を 0 に戻す」: 今使っている設定ファイルの回数を全部 0 にする（今開いている画面の分は、閉じたときに数える） */
    fun resetChangeCounts() {
        library.resetCounts()
        refreshFiles()
    }

    /** 開発者モード（20261212-D07。端末の設定。設定ファイルには入れない） */
    private val _developerMode = MutableStateFlow(settingsStore.developerMode)
    val developerMode: StateFlow<Boolean> = _developerMode.asStateFlow()

    fun setDeveloperMode(on: Boolean) {
        settingsStore.developerMode = on
        _developerMode.value = on
    }

    /** 移動のプリセットを選ぶ（20261209-D05。上部バーの一覧から。設定画面の帯のボタンと同じ） */
    fun selectTravelMode(m: io.github.eightbrows.navhud.core.nav.TravelMode) = updateSettings { it.selectTravelMode(m) }

    /** 設定を差し替える（設定ファイルの切り替え。保存はしない: 切り替えでは、どの設定ファイルも書き換えない） */
    private fun applySettings(next: NavSettings) {
        val before = engine.settings.mapLayersInUse()
        publish(engine.updateSettings(next))
        val map = _baseMap.value
        if (map != null && next.mapLayersInUse() != before) viewModelScope.launch(Dispatchers.IO) { map.preload(next.mapLayersInUse()) }
    }

    // ---- 設定ファイル（20261209-D04。SPEC §5.7）----

    private val _files = MutableStateFlow(SettingsFilesUi())
    val files: StateFlow<SettingsFilesUi> = _files.asStateFlow()

    /** 違いの画面（読み込む前・一覧の「違いを見る」）。null は出していない */
    private val _diff = MutableStateFlow<SettingsDiffUi?>(null)
    val diff: StateFlow<SettingsDiffUi?> = _diff.asStateFlow()

    /** 読み込む前の設定ファイル（違いの画面の「足す」で一覧に足す） */
    private var pendingImport: SettingsFileDoc? = null

    /** 編集の画面（20261209-D05。複製したあと・一覧の「編集」）。null は出していない */
    private val _edit = MutableStateFlow<SettingsFileEditUi?>(null)
    val edit: StateFlow<SettingsFileEditUi?> = _edit.asStateFlow()

    init {
        // 自端末の設定の識別名（20261209-D06）: 前の初期値「自分」のままなら、今の初期値「自端末」にする
        library.migrateMineShortName()
        refreshFiles()
    }

    private fun refreshFiles(message: UiText? = _files.value.message) {
        val active = library.activeId
        val f = active?.let(library::file)
        _files.value = SettingsFilesUi(
            rows = library.rows(""),
            activeId = active,
            activeName = f?.doc?.name,
            // 自分の設定の識別名は、覚えていなければ空（画面の言語の「自分」で出す）
            activeShortName = f?.doc?.shortName ?: fileStore.mineShortName.orEmpty(),
            activeComment = f?.doc?.comment ?: fileStore.mineComment,
            full = library.isFull,
            message = message,
            counts = library.counts(),
        )
    }

    fun clearFilesMessage() = refreshFiles(null)

    /** 切り替える（すぐその設定で動かす。移動のプリセットの選択は変えない） */
    fun switchSettingsFile(id: String) {
        aroundFileChange { applySettings(library.switchTo(id, engine.settings.travelMode)) }
        refreshFiles(null)
    }

    /** 複製（「○○のコピー」。識別名・コメントは元のものを写す。いっぱいなら止めて知らせる）。足したら編集の画面を開く（20261209-D05） */
    fun duplicateSettingsFile(id: String, mineName: String, mineShort: String, copyFormat: String) {
        val r = library.duplicate(id, { copyFormat.format(it) }, mineName, mineShort)
        refreshFiles(addMessage(r))
        if (r is SettingsLibrary.AddResult.Added) openSettingsFileEdit(r.id)
    }

    /** 編集の画面を開く（設定ファイル名・識別名・コメント。自分の設定は設定ファイル名なし） */
    fun openSettingsFileEdit(id: String) {
        val f = library.file(id)
        _edit.value = if (f == null) SettingsFileEditUi(SettingsLibrary.MINE, "", fileStore.mineShortName.orEmpty(), fileStore.mineComment, isMine = true)
        else SettingsFileEditUi(f.id, f.doc.name, f.doc.shortName, f.doc.comment, isMine = false)
    }

    /** 編集の画面の「保存」（識別名が空・5 文字以上なら保存しない。画面のほうで押せなくしてある） */
    fun saveSettingsFileEdit(e: SettingsFileEditUi) {
        if (SettingsFileNames.checkShortName(e.shortName) != SettingsFileNames.ShortNameCheck.OK) return
        if (!e.isMine) library.rename(e.id, e.name)
        library.setShortName(e.id, e.shortName)
        library.setComment(e.id, e.comment)
        _edit.value = null
        refreshFiles()
    }

    fun closeSettingsFileEdit() { _edit.value = null }

    private fun addMessage(r: SettingsLibrary.AddResult): UiText = when (r) {
        is SettingsLibrary.AddResult.Added -> uiText(R.string.files_msg_added, r.name)
        SettingsLibrary.AddResult.Full -> uiText(R.string.files_msg_full, SettingsFileNames.MAX_FILES)
    }

    fun deleteSettingsFile(id: String) {
        if (id == library.activeId) aroundFileChange { library.delete(id, engine.settings.travelMode)?.let(::applySettings) }
        else library.delete(id, engine.settings.travelMode)?.let(::applySettings)
        refreshFiles(null)
    }

    /** 今の設定ファイルの名前（自分の設定は変えられない） */
    fun renameActiveSettingsFile(name: String) {
        library.activeId?.let { library.rename(it, name) }
        refreshFiles()
    }

    /** 今の設定ファイルの識別名（20261209-D05。4 文字まで・空は不可。自分の設定も変えられる）。保存できなければ false */
    fun setActiveSettingsShortName(shortName: String): Boolean {
        val ok = library.setShortName(library.activeId ?: SettingsLibrary.MINE, shortName)
        refreshFiles()
        return ok
    }

    /** 今の設定ファイルのコメント（500 字まで・改行可） */
    fun setActiveSettingsComment(comment: String) {
        library.setComment(library.activeId ?: SettingsLibrary.MINE, comment)
        refreshFiles()
    }

    /**
     * 書き出すファイル名の初期値（20261209-D05。ファイル保存の画面に渡す）: NavHUD_settings_<設定ファイル名>_<yyyyMMdd-HHmm>.json
     */
    fun exportSettingsFileName(id: String, mineName: String): String {
        val name = library.nameOf(id, mineName) ?: mineName
        return SettingsFileNames.exportFileName(name, java.time.LocalDateTime.now(zone))
    }

    /**
     * 書き出す（20261209-D05。Android のファイル保存の画面で選んだ所へ書く。前は共有メニュー）。今使っている設定ファイルの
     * 変えた所・設定ファイル名・識別名・コメント・アプリの版・端末の機種・Android の版。保存できた / できなかったを一覧とまとまりに知らせる。
     * uri が null（保存の画面でやめた）なら何もしない
     */
    fun exportSettingsFile(uri: Uri?, id: String, mineName: String, mineShort: String, appVersion: String) {
        uri ?: return
        val now = java.time.ZonedDateTime.now(zone).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
        val source = SettingsFileSource(
            appVersion = appVersion,
            exportedAt = now.format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            travelMode = engine.settings.travelMode.name,
            manufacturer = android.os.Build.MANUFACTURER,
            model = android.os.Build.MODEL,
            androidVersion = android.os.Build.VERSION.RELEASE,
        )
        // 20261209-D06: 一覧の行の設定ファイル（今使っているものに限らない）
        val doc = library.exportDoc(id, mineName, mineShort, source) ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(SettingsFileJson.write(doc).toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            val shown = runCatching { wpStore.displayName(uri) }.getOrNull().orEmpty()
            refreshFiles(if (ok) uiText(R.string.files_msg_saved, shown) else uiText(R.string.files_msg_save_failed))
        }
    }

    /** 読み込む（Android のファイル選択で選んだファイル）。読めたら違いの画面を出す。読めなければ理由を出して止める */
    fun importSettingsFile(uri: Uri?) {
        uri ?: return
        if (library.isFull) { refreshFiles(uiText(R.string.files_msg_full, SettingsFileNames.MAX_FILES)); return }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)!!.use { input ->
                        // 上限より 1 バイト多く読めたら大きすぎる
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        while (buf.size() <= SettingsFileJson.MAX_BYTES) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            buf.write(chunk, 0, n)
                        }
                        SettingsFileJson.read(buf.toByteArray())
                    }
                }.getOrNull()
            }
            when (read) {
                null -> refreshFiles(uiText(R.string.files_err_read))
                is SettingsFileRead.Error -> refreshFiles(
                    when (read.reason) {
                        SettingsFileError.TOO_LARGE -> uiText(R.string.files_err_too_large, SettingsFileJson.MAX_BYTES / 1024)
                        SettingsFileError.NOT_JSON -> uiText(R.string.files_err_not_json)
                        SettingsFileError.UNKNOWN_FORMAT -> uiText(R.string.files_err_format)
                        // 20261209-D05: 形式の番号が違う・識別名がない / 空 / 5 文字以上は「形式が違う」として理由を出す
                        SettingsFileError.OTHER_FORMAT -> uiText(R.string.files_err_other_format, (read.format ?: "?").toString(), SettingsFileJson.FILE_FORMAT.toString())
                        SettingsFileError.SHORT_NAME_MISSING -> uiText(R.string.files_err_short_missing)
                        SettingsFileError.SHORT_NAME_EMPTY -> uiText(R.string.files_err_short_empty)
                        SettingsFileError.SHORT_NAME_TOO_LONG -> uiText(R.string.files_err_short_long, SettingsFileNames.SHORT_MAX)
                    },
                )
                is SettingsFileRead.Ok -> {
                    val doc = read.doc.let { d -> if (d.name.isEmpty()) d.copy(name = runCatching { wpStore.displayName(uri) }.getOrDefault("").removeSuffix(".json")) else d }
                    pendingImport = doc
                    _diff.value = diffOf(doc.name, doc.shortName, doc.comment, doc.source, doc.values, importing = true)
                    refreshFiles(null)
                }
            }
        }
    }

    /** 違いを見る（一覧の操作。ボタンは「閉じる」だけ） */
    fun showSettingsDiff(id: String, mineName: String, mineShort: String) {
        val f = library.file(id)
        _diff.value = if (f == null) {
            diffOf(mineName, library.mineShortName(mineShort), fileStore.mineComment, SettingsFileSource(), SettingsLibrary.valuesOf(fileStore.loadMine()), importing = false)
        } else {
            diffOf(f.doc.name, f.doc.shortName, f.doc.comment, f.doc.source, f.doc.values, importing = false)
        }
    }

    private fun diffOf(name: String, shortName: String, comment: String, source: SettingsFileSource, values: Map<String, String>, importing: Boolean): SettingsDiffUi {
        val mine = fileStore.loadMine()
        val other = SettingsLibrary.settingsOf(values, mine.travelMode)
        return SettingsDiffUi(name, shortName, comment, source, SettingsCodec.diff(mine, other), if (importing) SettingsCodec.importIssues(values) else emptyList(), importing)
    }

    /** 違いの画面の「一覧に追加」（20261209-D06。前の「足す」。「足して切り替える」は外した） */
    fun confirmImport(mineName: String) {
        val doc = pendingImport ?: return
        pendingImport = null
        _diff.value = null
        refreshFiles(addMessage(library.add(doc, mineName)))
    }

    /** 違いの画面の「やめる」「閉じる」 */
    fun closeSettingsDiff() {
        pendingImport = null
        _diff.value = null
    }

    /** 設定画面の最後に選んだ欄（20261212-D07。初めては数値の表示。設定を初期値に戻しても変わらない） */
    var settingsSection: SettingsSectionId
        get() = SettingsOutline.decodeSection(settingsStore.settingsSection)
        set(v) { settingsStore.settingsSection = SettingsOutline.encodeSection(v) }

    /** 設定を初期値に戻す（20261121-D03 から全部のプリセットと共通の値。前はカスタム1〜3 の値を残した）。 */
    fun resetSettings() = updateSettings { it.resetAll() }

    /** 縮尺の ＋ / − / AUTO */
    fun zoomIn() {
        publish(engine.zoomIn())
        restartPanTimer()
    }

    fun zoomOut() {
        publish(engine.zoomOut())
        restartPanTimer()
    }

    /** 地図の 2 本指のタップ（20261024-D09）: − と同じ（いちばん広域の段では何もしない） */
    fun twoFingerTap() {
        val before = engine.state
        val after = engine.zoomOutByTwoFingerTap()
        if (after === before) return   // いちばん広域の段: 何もしない
        publish(after)
        restartPanTimer()
    }

    /** ピンチ（§6.12）: steps 段だけ ＋（正）か −（負）を押したのと同じ。 */
    fun zoomBy(steps: Int) {
        if (steps == 0) return
        publish(engine.zoomBy(steps))
        restartPanTimer()
    }

    /** 地図のダブルタップ（20261023-D02）: タップした所を基準に 1段詳細にして PAN にする。現在地に戻る時間は PAN と同じ。 */
    fun zoomInAt(xPx: Float, yPx: Float) {
        publish(engine.zoomInAt(xPx, yPx))
        restartPanTimer()
    }

    fun toggleAutoRange() = publish(engine.toggleAutoRange())

    /** HUD の描画領域が変わったとき（AUTO 縮尺は、次の WP がこの表示枠に収まる最小の段を選ぶ）。 */
    fun setViewport(viewport: HudViewport) = publish(engine.setViewport(viewport))

    /** PAN: ドラッグの量 [px] だけ地図を動かす。操作がないまま設定の秒数たったら現在地へ戻る。 */
    fun panBy(dxPx: Float, dyPx: Float) {
        publish(engine.panBy(dxPx, dyPx))
        restartPanTimer()
    }

    /** WP ボタンの長押し: その WP を地図の中心にした PAN にする。 */
    fun panToWaypoint(index: Int) {
        val wp = engine.state.waypoints.getOrNull(index) ?: return
        publish(engine.panTo(wp.lat, wp.lon))
        restartPanTimer()
    }

    /** 現在地の表示に戻る。 */
    fun endPan() {
        panJob?.cancel()
        publish(engine.endPan())
    }

    /** PAN の自動復帰の時計（端末の時計で数える。リプレイの一時停止中も戻る）。 */
    private fun restartPanTimer() {
        panJob?.cancel()
        if (engine.state.pan == null) return
        panJob = viewModelScope.launch {
            delay(engine.settings.panReturnSec * 1000L)
            publish(engine.endPan())
        }
    }

    /** ARC ⇔ North Up */
    fun toggleDisplayMode() = updateSettings {
        it.copy(displayMode = if (it.displayMode == DisplayMode.ARC) DisplayMode.NORTH_UP else DisplayMode.ARC)
    }


    fun toggleReached(index: Int) = publish(engine.toggleReached(index))

    // ---- WP（§5.4, §6.4, §6.5） ----

    private val waypoints: List<Waypoint> get() = engine.state.waypoints

    /** 編集した WP リストを反映する。未エクスポートの編集ありにする。 */
    private fun edit(wps: List<Waypoint>, message: UiText? = null) {
        publish(engine.setWaypoints(wps))
        _wp.value = _wp.value.copy(dirty = true, message = message)
    }

    /** 逆順にする（§6.5）: 並びを反転し、到達済みをすべて解除する。 */
    fun reverseWaypoints() {
        if (waypoints.size < 2) return
        edit(WaypointTimes.reverse(waypoints), uiText(R.string.msg_reversed))
    }

    /** 時刻を一括調整する（§6.5）。基準の WP（index）の目標時刻を target にして、前後を決め直す。 */
    fun adjustWaypointTimes(index: Int, target: LocalTime) {
        val next = WaypointTimes.adjust(waypoints, index, target)
        if (next == waypoints) return
        edit(next, uiText(R.string.msg_times_adjusted, waypoints[index].name))
    }

    /** 新しい WP の名前の既定値（WP<番号>）。 */
    fun defaultWaypointName(): String = "WP${waypoints.size + 1}"

    fun addWaypoint(wp: Waypoint) = edit(waypoints + wp, uiText(R.string.msg_added, wp.name))

    fun updateWaypoint(index: Int, wp: Waypoint) {
        if (index !in waypoints.indices) return
        edit(waypoints.toMutableList().also { it[index] = wp })
    }

    fun deleteWaypoint(index: Int) {
        if (index !in waypoints.indices) return
        val name = waypoints[index].name
        edit(waypoints.toMutableList().also { it.removeAt(index) }, uiText(R.string.msg_deleted, name))
    }

    fun moveWaypoint(from: Int, to: Int) {
        if (from !in waypoints.indices || to !in waypoints.indices || from == to) return
        edit(waypoints.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    fun setWaypointEnabled(index: Int, enabled: Boolean) {
        if (index !in waypoints.indices) return
        edit(waypoints.toMutableList().also { it[index] = it[index].copy(enabled = enabled) })
    }

    /** クリップボードの座標（"34.69370, 135.50230"）から WP を追加する。 */
    fun pasteCoordinates(text: String?) {
        val ll = text?.let(CoordinateText::parse)
        if (ll == null) {
            _wp.value = _wp.value.copy(message = uiText(R.string.msg_no_clipboard_coord))
            return
        }
        addWaypoint(Waypoint(defaultWaypointName(), ll.lat, ll.lon))
    }

    /** エクスポート（CSV）。キャンセルなら null。 */
    fun exportWaypoints(uri: Uri?) {
        if (uri == null) return
        val wps = waypoints
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { wpStore.save(uri, wps) } }
                .onSuccess { name ->
                    wpStore.remember(uri, writable = true)
                    _wp.value = _wp.value.copy(
                        listName = name, dirty = false, hasSavedList = true,
                        message = uiText(R.string.msg_exported, name, wps.size.toString()),
                    )
                }
                .onFailure { e -> _wp.value = _wp.value.copy(message = uiText(R.string.msg_export_failed, e.reason())) }
        }
    }

    /** 起動のとき: 前回のリストを開く */
    private fun openPreviousList() {
        wpStore.savedUri?.let { loadWaypoints(it, isSaved = true) }
    }

    private fun loadWaypoints(uri: Uri, isSaved: Boolean) {
        _wp.value = _wp.value.copy(loading = true, message = null)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { wpStore.load(uri, zone) } }
                .onSuccess { loaded ->
                    wpStore.remember(uri, writable = false)
                    // 最近のファイル（20261104-D03）: 読み込めた（WP リストだった）ファイルだけ入れる
                    recordRecent(RecentKind.WAYPOINTS, uri, loaded.displayName, count = loaded.result.waypoints.size)
                    publish(engine.setWaypoints(loaded.result.waypoints))
                    // ひとこと（20261103-D01）: 「WP 6 件（うち無効 1）を読み込みました（wp_profile.csv）」
                    val sum = LoadSummary.waypoints(loaded.result.waypoints)
                    showNotice(
                        if (sum.disabled > 0) uiText(R.string.notice_wp_loaded_disabled, sum.count.toString(), sum.disabled.toString(), loaded.displayName)
                        else uiText(R.string.notice_wp_loaded, sum.count.toString(), loaded.displayName),
                    )
                    val skipped = loaded.result.skippedLines
                    _wp.value = _wp.value.copy(
                        listName = loaded.displayName, dirty = false, loading = false, hasSavedList = true,
                        message = uiText(
                            R.string.msg_loaded, loaded.displayName, loaded.result.waypoints.size.toString(),
                            if (skipped > 0) uiText(R.string.msg_skipped_lines, skipped.toString()) else "",
                        ),
                    )
                }
                .onFailure { e ->
                    if (isSaved) forgetWaypointFile()
                    // 違う種類のファイルだったら、最近のファイルに入れない（入っていれば消す）
                    if (e is FileKindException) recordRecent(RecentKind.WAYPOINTS, uri, e.fileName, e)
                    val what = uiText(if (isSaved) R.string.what_last_list else R.string.what_chosen_file)
                    // 軌跡のファイルだった（20261103-D01）: 読み込まずに知らせる（前回のリストのときも同じ）
                    val message = (e as? FileKindException)?.let { uiText(R.string.msg_not_wp_list, it.fileName) }
                        ?: uiText(R.string.msg_read_failed, what, e.reason())
                    if (e is FileKindException) showNotice(message)
                    _wp.value = _wp.value.copy(
                        loading = false, hasSavedList = wpStore.savedUri != null,
                        message = message,
                    )
                }
        }
    }

    /**
     * WP リストをクリアする（20261102-D01）: リストを空にし、前回のリストの覚えも消す（次の起動では自動で開かない）。
     * エクスポートしていない編集も消える（確認は画面の側で出す）。画面はリストを読み込んでいないときと同じ。
     */
    fun clearWaypoints() {
        forgetWaypointFile()
        publish(engine.setWaypoints(emptyList()))
        _wp.value = _wp.value.cleared(uiText(R.string.msg_wp_cleared))
    }


    fun clearWaypointMessage() {
        _wp.value = _wp.value.copy(message = null)
    }

    /** 開発用: トラックから仮 WP を入れる（WP リストが空のときだけ）。 */
    val canLoadTemporaryWaypoints: Boolean get() = waypoints.isEmpty() && trackFixes.size >= 2

    fun loadTemporaryWaypoints() {
        if (!canLoadTemporaryWaypoints) return
        publish(engine.setWaypoints(TemporaryWaypoints.fromTrack(trackFixes, zone)))
        _wp.value = _wp.value.copy(listName = AppLanguage.localized(getApplication()).getString(R.string.temp_wp_list), dirty = false, message = null)
    }

    /** ファイルを開く。zip で entryName のセッションがない（選んでいない・見つからない）ときは、セッションの一覧を出す。 */
    private fun load(uri: Uri, isSaved: Boolean, entryName: String? = null) {
        pauseReplay()
        fixJob?.cancel()
        source = null
        _replay.value = ReplayUiState(loading = true)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { store.open(uri, entryName).withMsl() } }
                .onSuccess { opened ->
                    // 最近のファイル（20261104-D03）: 軌跡のファイルだったら入れる（zip はファイルの名前で）
                    // 20261209-D06: セッション・最初の点の時刻・コメントも入れる。zip を開いてセッションを選んでいないときは、
                    // その zip の行がまだなければ入れる（あればそのまま。セッションを選んだら、その行に替わる）
                    when (opened) {
                        is OpenedTrack.Track -> recordRecent(
                            RecentKind.TRACK, uri, opened.track.fileName,
                            entry = opened.track.entry, startMs = opened.track.result.fixes.minOfOrNull { it.timeMs }, comment = opened.track.comment,
                        )
                        is OpenedTrack.Sessions -> if (store.recent.none { it.uri == uri.toString() }) recordRecent(RecentKind.TRACK, uri, opened.zip.displayName)
                    }
                    when (opened) {
                        is OpenedTrack.Track -> start(opened.track)
                        is OpenedTrack.Sessions -> {
                            // 前のトラックは外す（線も消す。20261103-D01）
                            trackFixes = emptyList()
                            publish(engine.clearReplayTrack())
                            _replay.value = ReplayUiState(sessions = opened.zip)
                        }
                    }
                }
                .onFailure { e ->
                    forgetTrackFile()
                    if (e is FileKindException) recordRecent(RecentKind.TRACK, uri, e.fileName, e)
                    // 読み込めなかった: トラックを読み込んでいないときと同じにする（前のトラックの線も消す。20261103-D01。前は線だけ残っていた）
                    trackFixes = emptyList()
                    publish(engine.clearReplayTrack())
                    val what = uiText(if (isSaved) R.string.what_last_file else R.string.what_chosen_file)
                    val message = when {
                        // WP リストのファイルだった（20261103-D01）: 読み込まずに知らせる（前回のファイルのときも同じ）
                        e is FileKindException -> uiText(R.string.msg_not_track, e.fileName)
                        (e as? SessionZipException)?.error == SessionZipError.BROKEN -> uiText(R.string.msg_zip_broken, what)
                        (e as? SessionZipException)?.error == SessionZipError.NO_TRACK -> uiText(R.string.msg_zip_no_track, what)
                        else -> uiText(R.string.msg_read_failed_retry, what, e.reason())
                    }
                    if (e is FileKindException) showNotice(message)
                    _replay.value = ReplayUiState(message = message)
                }
        }
    }

    /**
     * 読み込んでいるトラック（track.csv・GpsLogger の zip）をクリアする（20261102-D01）: 再生を止めてトラックを外し、
     * 前回のファイル（と zip のセッション）の覚えも消す（次の起動では自動で開かない）。画面はトラックを読み込んでいないときと同じ。
     */
    fun clearTrack() {
        pauseReplay()
        fixJob?.cancel()
        fixJob = null
        source = null
        trackFixes = emptyList()
        forgetTrackFile()
        clock.setSpeed(1)
        publish(engine.clearReplayTrack())
        _replay.value = ReplayUiState()
    }

    /** 読んだトラックの Fix に海抜高度（AltitudeConverter。API 34 以上）を入れる（IO のスレッドで呼ぶ。20261025-D07） */
    private fun OpenedTrack.withMsl(): OpenedTrack = when (this) {
        is OpenedTrack.Track -> {
            val app = getApplication<Application>()
            OpenedTrack.Track(track.copy(result = track.result.copy(fixes = track.result.fixes.map { MslAltitude.withMsl(app, it) })))
        }
        is OpenedTrack.Sessions -> this
    }

    private fun start(track: LoadedTrack) {
        val fixes = track.result.fixes
        if (fixes.isEmpty()) {
            _replay.value = ReplayUiState(
                message = uiText(R.string.msg_track_empty, track.displayName, track.result.skippedLines.toString()),
            )
            return
        }
        val src = ReplayPositionSource(fixes, clock)
        source = src
        trackFixes = fixes
        // LIVE 中に読み込んだときは、REPLAY に切り替えたときに最初から使う
        if (kind == SourceKind.REPLAY) {
            engine.resetPosition()
            engine.setSource(SourceKind.REPLAY, playing = false)
            publish(engine.onTick(clock.nowMs()))
        }
        // 軌跡の表示に使うトラック全体（エンジンが、軌跡の点の間隔（プリセットの値。自動車 10 m・歩行 3 m）に間引く）。倍速は読み直したら ×1
        publish(engine.setReplayTrack(Trail.decimate(fixes, 0.0)))
        // 歩数（20261124-D01）: 使えるときだけ、軌跡の時刻に置いてエンジンに渡す（REPLAY で軌跡と一緒に流れる）
        val steps = track.steps
        publish(engine.setReplaySteps(if (steps.status == StepsStatus.OK) steps.csv?.let { StepsTimeline.align(fixes, it, steps.resumeElapsedNs) } else null))
        clock.setSpeed(1)
        // ひとこと（20261103-D01）: 「軌跡 11,172 点・7:52〜11:01（track.csv）」（zip はファイル名 / セッションの名前）。
        // 歩数があれば「・歩数 1,234 歩」を足す（20261125-D01 から counter の区間ごとの合計。counter がなければ detector の数）。使えない歩数（時刻の基準が合わない・軌跡に経過時間がない）は、そう出す（20261124-D01）
        LoadSummary.track(fixes, zone)?.let { t ->
            val n = steps.steps
            if (n != null && n > 0) {
                showNotice(uiText(R.string.notice_track_loaded_steps, t.points, t.start, t.end, track.displayName, LoadSummary.points(n)))
            } else {
                showNotice(uiText(R.string.notice_track_loaded, t.points, t.start, t.end, track.displayName))
            }
            when (steps.status) {
                StepsStatus.TIMEBASE -> showNotice(uiText(R.string.notice_steps_timebase))
                StepsStatus.NO_ELAPSED -> showNotice(uiText(R.string.notice_steps_no_elapsed))
                else -> Unit
            }
        }
        _replay.value = ReplayUiState(
            fileName = track.displayName,
            file = track.fileName,
            session = track.session,
            fixCount = fixes.size,
            skippedLines = track.result.skippedLines,
            startMs = src.startMs,
            endMs = src.endMs,
        )
        fixJob = viewModelScope.launch {
            // 刻みごとにまとめて入れる（倍速でも画面の更新は刻みごとに1回）
            src.batches.collect { batch ->
                if (kind == SourceKind.REPLAY) publish(engine.onFixes(batch, clock.nowMs()))
                // 最後の Fix まで出したら止める（シークで戻せば再開できる）
                if (src.finished && !_replay.value.finished) {
                    pauseReplay()
                    _replay.value = _replay.value.copy(finished = true)
                }
            }
        }
    }

    // ---- LIVE（§6.8） ----

    private val kind: SourceKind get() = engine.state.sourceKind

    /** 今の「現在時刻」。LIVE は端末の時刻、REPLAY はトラックの時刻（トラックがなければ null）。 */
    private fun nowMs(): Long? = when {
        kind == SourceKind.LIVE -> LiveClock.nowMs()
        source != null -> clock.nowMs()
        else -> null
    }

    /** 画面が前面に来た（onStart）。LIVE なら位置のサービスを開始する（20261121-D01 でコンパスを外した）。 */
    fun onForeground() {
        foreground = true
        updateService()
    }

    /** 画面が裏に回った（onStop）。フォアグラウンドのみで動作する（§6.8）。 */
    fun onBackground() {
        foreground = false
        pauseReplay()
        updateService()
    }

    /** 位置情報の権限の結果。FINE がなければ GPS_PROVIDER は使えない。 */
    fun onLocationPermission(fine: Boolean, coarse: Boolean) {
        val p = when {
            fine -> LocationPermission.GRANTED
            coarse -> LocationPermission.APPROXIMATE_ONLY
            else -> LocationPermission.DENIED
        }
        _live.value = _live.value.copy(permission = p)
        updateService()
    }

    /** LIVE ⇔ REPLAY。RATE の履歴・通過判定の記録はリセットし、WP の到達状態は残す。 */
    fun toggleSourceKind() = setSourceKind(if (kind == SourceKind.LIVE) SourceKind.REPLAY else SourceKind.LIVE)

    /** INPUT を変える（保存する）。 */
    fun setSourceKind(next: SourceKind) {
        if (next == kind) return
        settingsStore.input = next
        pauseReplay()
        publish(engine.switchSource(next, playing = next == SourceKind.LIVE))
        // REPLAY にしたら、止めているトラックの時刻の点をすぐ自機の位置として出す（20261102-D01。LIVE 中に読んだトラックは、
        // 最初の点を LIVE のあいだに送って捨てているので、再生を始めるまで位置がなかった）
        val src = source
        if (next == SourceKind.REPLAY && src != null) {
            val r = src.seek(clock.nowMs())
            engine.primeVerticalSpeed(r.before)
            r.last?.let { publish(engine.onFix(it, clock.nowMs())) }
        }
        nowMs()?.let { publish(engine.onTick(it)) }
        updateService()
    }

    private fun updateService() {
        val ctx = getApplication<Application>()
        if (foreground && kind == SourceKind.LIVE && _live.value.permission == LocationPermission.GRANTED) {
            NavLocationService.start(ctx)
        } else {
            NavLocationService.stop(ctx)
        }
    }

    private fun publish(s: NavState) {
        fixBlink.update(s.fixStatus, SystemClock.elapsedRealtime())
        _state.value = s
    }

    companion object {
        private const val TICK_MS = Tuning.TICK_MS
    }
}

enum class LocationPermission {
    /** まだ聞いていない */
    UNKNOWN,
    GRANTED,

    /** おおよその位置だけ許可（GPS_PROVIDER は使えない） */
    APPROXIMATE_ONLY,
    DENIED,
}

/** LIVE の状態（NavState の外の、権限・端末の設定）。 */
data class LiveUiState(
    val permission: LocationPermission = LocationPermission.UNKNOWN,
    /** 端末の位置情報（GPS）がオン */
    val gpsEnabled: Boolean = true,
)

/** 例外の理由（メッセージがなければ例外の種類）。 */
private fun Throwable.reason(): String = message ?: javaClass.simpleName
