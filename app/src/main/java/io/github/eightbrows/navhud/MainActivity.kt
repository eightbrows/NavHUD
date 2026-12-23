package io.github.eightbrows.navhud

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.PickLoad
import io.github.eightbrows.navhud.core.io.PickerTab
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.SettingsLibrary
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.view.BackExit
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.ScreenReading
import io.github.eightbrows.navhud.core.view.WpOps
import io.github.eightbrows.navhud.source.AppLanguage
import io.github.eightbrows.navhud.source.AppPermissions
import io.github.eightbrows.navhud.source.AppVersion
import io.github.eightbrows.navhud.source.FileAccess
import io.github.eightbrows.navhud.source.PickerFiles
import io.github.eightbrows.navhud.source.TrackDocumentStore
import io.github.eightbrows.navhud.source.WaypointDocumentStore
import io.github.eightbrows.navhud.ui.AppStartup
import io.github.eightbrows.navhud.ui.ConfirmDialog
import io.github.eightbrows.navhud.ui.DebugScreen
import io.github.eightbrows.navhud.ui.HudColors
import io.github.eightbrows.navhud.ui.HudPalette
import io.github.eightbrows.navhud.ui.KeepScreenOn
import io.github.eightbrows.navhud.ui.LocalScreenUpdating
import io.github.eightbrows.navhud.ui.LocationPermission
import io.github.eightbrows.navhud.ui.MainScreen
import io.github.eightbrows.navhud.ui.NavViewModel
import io.github.eightbrows.navhud.ui.PickerActions
import io.github.eightbrows.navhud.ui.RecButtonUi
import io.github.eightbrows.navhud.ui.SettingsDiffDialog
import io.github.eightbrows.navhud.ui.SettingsExportConfirm
import io.github.eightbrows.navhud.ui.SettingsFileActions
import io.github.eightbrows.navhud.ui.SettingsFileEditDialog
import io.github.eightbrows.navhud.ui.SettingsFilesDialog
import io.github.eightbrows.navhud.ui.SettingsScreen
import io.github.eightbrows.navhud.ui.TrackPickerSheet
import io.github.eightbrows.navhud.ui.WaypointSettingsScreen
import io.github.eightbrows.navhud.ui.WindowBrightness
import io.github.eightbrows.navhud.ui.ZipSessionDialog
import io.github.eightbrows.navhud.ui.brightnessNotice
import io.github.eightbrows.navhud.ui.theme.NavHUDTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 画面の切り替え（ライブラリは使わない）。 */
private enum class Screen { MAIN, WAYPOINTS, SETTINGS, DEBUG }

/** 設定ファイルを書き出すときのファイルの種類（Android のファイル保存の画面に渡す） */
private const val SETTINGS_FILE_MIME = "application/json"

/** 開発者モードの作り直しの回数のログの印（adb logcat -s NavHUD-rebuild） */
private const val REBUILD_LOG = "NavHUD-rebuild"

class MainActivity : ComponentActivity() {

    private lateinit var vm: NavViewModel

    /** 画面が前に来た回数（設定画面の言語・権限の表示を読み直す合図） */
    private var resumeCount by mutableIntStateOf(0)

    /** 画面が見えているか（onStart〜onStop）。見えていない間は NavState を読まない（WithNavState） */
    private var onScreen by mutableStateOf(false)

    /** 選んだ表示言語にする（Android 12 以前。13 以降は端末がする） */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // アプリを開いている間は、端末の音量ボタンでメディアの音量が変わる（WP の音の音量）
        volumeControlStream = AudioManager.STREAM_MUSIC
        // 保存と設定ファイルは、画面のスレッドでない所で読む。読み終わるまで最初の絵を出さない（端末の起動の絵のまま）
        val startup = AppStartup.begin(application)
        if (startup.isCompleted) {
            showUi()
            return
        }
        val content = findViewById<View>(android.R.id.content)
        val hold = ViewTreeObserver.OnPreDrawListener { false }
        content.viewTreeObserver.addOnPreDrawListener(hold)
        lifecycleScope.launch {
            startup.await()
            content.viewTreeObserver.removeOnPreDrawListener(hold)
            showUi()
        }
    }

    /** 画面を作る（起動のときの読み込みが終わってから） */
    private fun showUi() {
        AppLanguage.migrate(this)
        vm = ViewModelProvider(this)[NavViewModel::class.java]
        // 通知の「終了」: 「戻る」2 回と同じく閉じる（裏にいる間も受ける。記録の保存・位置のサービスの停止は済んでいる）
        lifecycleScope.launch { vm.exitRequests.collect { finish() } }
        setContent {
            NavHUDTheme {
                SideEffect { RebuildCounts.screen.incrementAndGet() }
                // 計算した値（NavState）は 0.2 秒ごとに変わるので、ここでは読まない（読むと画面全体が組み直しになる）。
                // ここで使うのは設定だけ（変えたときだけ組み直す）。NavState は画面ごとの部品（WithNavState）の中で読む
                val settings by vm.settings.current.collectAsState()
                val replay by vm.replay.state.collectAsState()
                // REPLAY の自動停止の知らせを始めた時刻（始めた・やめたときだけ変わる）
                val autoPauseSince by vm.replay.autoPauseSince.collectAsState()
                // 軌跡の記録の状態（変わったときだけ）
                val recState by vm.recState.collectAsState()
                val wpUi by vm.waypoints.state.collectAsState()
                val live by vm.live.collectAsState()
                val baseMap by vm.baseMap.collectAsState()
                val notices by vm.notices.collectAsState()
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // WP設定の画面をどこから開いたか。「一覧・編集」から開いたら、戻ると FILE の画面の WP タブ
                var wpListFrom by rememberSaveable { mutableStateOf(WpOps.ListFrom.OTHER) }
                val context = LocalContext.current

                // 開発用の画面の「軌跡を選ぶ」（ファイル選択で直接読み込む）
                val pickTrack = rememberLauncherForActivityResult(TrackDocumentStore.OpenTrackDocument()) { uri -> uri?.let { vm.replay.open(it) } }
                val onPickTrack = { pickTrack.launch(TrackDocumentStore.MIME_TYPES) }
                val exportWaypoints = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument(WaypointDocumentStore.EXPORT_MIME_TYPE),
                ) { vm.waypoints.export(it) }
                // 設定ファイル: 読み込みはファイル選択（どの種類も選べる。JSON でなければ理由を出して止める）。
                // 書き出しは Android のファイル保存の画面（保存先とファイル名を選ぶ）
                val filesUi by vm.settings.files.collectAsState()
                val developerMode by vm.settings.developerMode.collectAsState()
                // 開発者モード: 1 秒ごとに、作り直しの回数をログに出す（HudScene・背景地図・軌跡・画面のいちばん上・NavState を出した・HUD を描いた・
                // メイン画面の部品ごとの組み直し）
                LaunchedEffect(developerMode) {
                    if (!developerMode) return@LaunchedEffect
                    RebuildCounts.take()
                    while (true) {
                        delay(1000)
                        val c = RebuildCounts.take()
                        Log.d(
                            REBUILD_LOG,
                            "scene=${c.scene} map=${c.map} trails=${c.trails} screen=${c.screen} state=${c.state} draw=${c.draw} " +
                                "top=${c.topBar} num=${c.numbers} side=${c.side} wp=${c.wpStrip} trk=${c.track}",
                        )
                    }
                }
                val settingsDiff by vm.settings.diff.collectAsState()
                val fileEdit by vm.settings.edit.collectAsState()
                var showFilesList by rememberSaveable { mutableStateOf(false) }
                // 書き出す設定ファイル（一覧の行の「書き出す」。今使っているものに限らない）。null は確認を出していない
                var exportId by rememberSaveable { mutableStateOf<String?>(null) }
                var confirmExport by remember { mutableStateOf(false) }
                val importSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.settings.importFile(it) }
                val mineName = stringResource(R.string.files_mine)
                val mineShort = stringResource(R.string.files_mine_short)
                val copyFormat = stringResource(R.string.files_copy_name)
                val appVersion = remember { AppVersion.name(this) }
                val exportSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SETTINGS_FILE_MIME)) {
                    vm.settings.exportFile(it, exportId ?: SettingsLibrary.MINE, mineName, mineShort, appVersion)
                    exportId = null
                }
                // FILE（軌跡と WP を選ぶ画面）
                val picker by vm.picker.state.collectAsState()
                var confirmPickerWp by remember { mutableStateOf(false) }
                // WP の操作も FILE の WP タブにあるので、開くときに前の WP の知らせを消す
                val onFileButton = {
                    vm.waypoints.clearMessage()
                    vm.picker.open()
                }
                // 軌跡と WP を選ぶ画面の「ほかの場所から選ぶ…」（選んだファイルは一覧に入れて選ぶだけ。読み込むのは「読み込む」で）
                val addPickerTrack = rememberLauncherForActivityResult(TrackDocumentStore.OpenTrackDocument()) { vm.picker.addTrack(it) }
                val addPickerWp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.picker.addWp(it) }
                // 軌跡・WP のフォルダ（ACTION_OPEN_DOCUMENT_TREE。選んだらその場で 1 回スキャンする）
                var folderRole by rememberSaveable { mutableStateOf(FolderRole.TRACK) }
                val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.picker.onFolderPicked(folderRole, it) }
                // お気に入りのフォルダ（初めは Documents の場所で出す）
                val pickFavoritesFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.picker.favorites.onFolderPicked(it) }
                // ナビ画面の「戻る」: 1 回目は「もう一度戻ると閉じます」、2 秒のうちにもう一度で閉じる
                val backExit = remember { BackExit() }
                var backHintAt by remember { mutableStateOf<Long?>(null) }
                LaunchedEffect(backHintAt) {
                    if (backHintAt != null) {
                        delay(Tuning.BACK_EXIT_WINDOW_MS)
                        backHintAt = null
                    }
                }

                // 通知の権限（Android 13 以降）。拒否されても動作は続ける
                val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
                // 位置情報の権限。FINE がないと GPS は使えない
                val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
                    vm.onLocationPermission(
                        fine = r[Manifest.permission.ACCESS_FINE_LOCATION] == true || granted(Manifest.permission.ACCESS_FINE_LOCATION),
                        coarse = r[Manifest.permission.ACCESS_COARSE_LOCATION] == true || granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                        requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                val onRequestPermission = {
                    requestLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                // LIVE で起動して、まだ許可されていなければ最初に1回だけ聞く
                LaunchedEffect(Unit) {
                    if (vm.state.value.sourceKind == SourceKind.LIVE && live.permission == LocationPermission.UNKNOWN) onRequestPermission()
                }
                // 色（UI の色と地図の色。基本色だけ切り替える）と、読み込んだ軌跡の色・明るさ
                val uiTheme = settings.uiTheme
                val mapTheme = settings.mapTheme
                val trackColor = settings.trackColor
                val trackBrightness = settings.trackBrightnessPct
                val trailColor = settings.trailColor
                LaunchedEffect(uiTheme, mapTheme, trackColor, trackBrightness, trailColor) {
                    HudColors.uiPalette = HudPalette.of(uiTheme)
                    HudColors.mapPalette = HudPalette.of(mapTheme)
                    HudColors.trackColor = trackColor
                    HudColors.trackBrightnessPct = trackBrightness
                    HudColors.trailColor = trailColor
                }
                // FILE の画面を開いている間は、下のメイン画面を更新しない（計算・記録・位置取得は続く。閉じたらすぐ最新にする）
                val mainReading = ScreenReading.main(onScreen, pickerOpen = picker != null)
                // 画面常時点灯: LIVE と再生中のメイン画面だけ。ほかの場面に移ったら、設定の時間のあとでやめる
                KeepScreenOn(
                    vm.keepScreen, window, vm.state, settings.keepScreenOn, settings.keepScreenAfterMin,
                    mainShown = screen == Screen.MAIN && picker == null,
                    located = live.permission == LocationPermission.GRANTED,
                    onScreen = onScreen,
                )

                // 画面の明るさ: どの画面でも同じ（core の ScreenBrightness）。切り替えたら、短い間だけひとことを出す（続けて切り替えたら最新の 1 つ）
                val brightness by vm.brightness.collectAsState()
                WindowBrightness(window, brightness.pct(settings))
                var brightnessTaps by remember { mutableIntStateOf(0) }
                var brightnessShown by remember { mutableStateOf(false) }
                LaunchedEffect(brightnessTaps) {
                    if (brightnessTaps == 0) return@LaunchedEffect
                    brightnessShown = true
                    delay(Tuning.BRIGHTNESS_NOTICE_MS)
                    brightnessShown = false
                }

                // WP設定の画面から戻る: 「一覧・編集」から開いたなら FILE の画面（WP タブ）を開き直す。ほかは地図
                val backFromWaypoints = {
                    screen = Screen.MAIN
                    if (WpOps.backFrom(wpListFrom) == WpOps.Back.PICKER_WPS) {
                        vm.waypoints.clearMessage()
                        vm.picker.open()
                        vm.picker.setTab(PickerTab.WPS)
                    }
                    wpListFrom = WpOps.ListFrom.OTHER
                }
                BackHandler(enabled = screen != Screen.MAIN) { if (screen == Screen.WAYPOINTS) backFromWaypoints() else screen = Screen.MAIN }
                BackHandler(enabled = screen == Screen.MAIN) {
                    val now = SystemClock.uptimeMillis()
                    if (backExit.onBack(now)) finish() else backHintAt = now
                }

                Scaffold(containerColor = HudColors.Background) { innerPadding ->
                    val modifier = Modifier.padding(innerPadding)
                    when (screen) {
                        Screen.MAIN -> CompositionLocalProvider(LocalScreenUpdating provides mainReading) { WithNavState(vm.state, mainReading) { state -> MainScreen(
                            state = state,
                            fixBlink = vm.fixBlink,
                            replay = replay,
                            autoPause = vm.replay.autoPause,
                            autoPauseSince = autoPauseSince,
                            // 記録の状態と LIVE かが同じ間は同じものを渡す（上部バーを時刻の tick で組み直さない）
                            rec = (state.sourceKind == SourceKind.LIVE).let { live -> remember(recState, live) { RecButtonUi(recState, vm.recording, live, vm::onRecMenu) } },
                            onPickTrack = onFileButton,
                            onTogglePlay = vm.replay::togglePlay,
                            onToggleDisplay = vm.settings::toggleDisplayMode,
                            // 開発用の画面は ⚙ の長押しで。開発者モードのときだけ（OFF なら長押しでは何も起きない）
                            onOpenDebug = if (SettingsOutline.debugOnLongPress(developerMode)) ({ screen = Screen.DEBUG }) else null,
                            onToggleReached = vm.waypoints::toggleReached,
                            onPanToWaypoint = vm::panToWaypoint,
                            live = live,
                            onToggleSourceKind = vm::toggleSourceKind,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = ::openAppSettings,
                            onZoomIn = vm::zoomIn,
                            onZoomOut = vm::zoomOut,
                            onToggleAutoRange = vm::toggleAutoRange,
                            onViewport = vm::setViewport,
                            onPan = vm::panBy,
                            onPinch = vm::zoomBy,
                            onDoubleTap = vm::zoomInAt,
                            onTwoFingerTap = vm::twoFingerTap,
                            notices = notices,
                            onEndPan = vm::endPan,
                            onSlower = vm.replay::slower,
                            onFaster = vm.replay::faster,
                            onSeek = vm.replay::seek,
                            onSeekSteps = { on -> if (on) vm.replay.startSteps() else vm.replay.endSteps() },
                            onOpenSettings = { screen = Screen.SETTINGS },
                            // 上部バーの移動のプリセットと設定ファイルの一覧（選ぶとすぐ切り替わる）
                            onSelectTravelMode = vm.settings::selectTravelMode,
                            files = filesUi,
                            onSwitchFile = vm.settings::switchFile,
                            backHint = if (backHintAt != null) stringResource(R.string.back_again_to_exit) else null,
                            brightnessHint = if (brightnessShown) brightnessNotice(brightness, settings) else null,
                            onNumbersTap = { vm.toggleBrightness(); brightnessTaps++ },
                            onNumbersLongPress = { vm.fullBrightness(); brightnessTaps++ },
                            baseMap = baseMap,
                            // 地図はステータスバーの下から画面の下端まで（WP ボタン列はナビゲーションバーの上に置く）
                            modifier = Modifier.statusBarsPadding(),
                        ) } }
                        Screen.WAYPOINTS -> WithNavState(vm.state, onScreen) { state -> WaypointSettingsScreen(
                            state = state,
                            wpUi = wpUi,
                            defaultName = vm.waypoints::defaultName,
                            onBack = backFromWaypoints,
                            onAdd = vm.waypoints::add,
                            onUpdate = vm.waypoints::update,
                            onDelete = vm.waypoints::delete,
                            onMove = vm.waypoints::move,
                            onSetEnabled = vm.waypoints::setEnabled,
                            onPaste = { vm.waypoints.paste(clipboardText(context)) },
                            onExport = { exportWaypoints.launch(WaypointDocumentStore.EXPORT_DEFAULT_NAME) },
                            onReverse = vm.waypoints::reverse,
                            onAdjustTimes = vm.waypoints::adjustTimes,
                            onClear = { vm.waypoints.clear() },
                            modifier = modifier,
                        ) }
                        Screen.SETTINGS -> {
                        // 設定を変えた回数: 開いている間の操作を数え、閉じたときに今の設定ファイルに足す
                        DisposableEffect(Unit) {
                            vm.settings.beginSession()
                            onDispose { vm.settings.endSession() }
                        }
                        SettingsScreen(
                            settings = settings,
                            // 言語と権限は、画面に戻ってきたとき（端末の設定で変えたあとなど）に読み直す
                            language = remember(resumeCount) { AppLanguage.current(context) },
                            permissions = remember(resumeCount) { AppPermissions.statuses(context) },
                            versionName = remember { AppVersion.name(this) },
                            onChange = vm.settings::update,
                            onItemChange = { item, f -> vm.settings.updateItem(item, f) },
                            onLanguage = { AppLanguage.set(this@MainActivity, it) },
                            onOpenAppSettings = ::openAppSettings,
                            onBack = { screen = Screen.MAIN },
                            modifier = modifier,
                            // 最後に選んだ欄・絞り込みを出す（初めては数値の表示）
                            initialView = remember { vm.settings.view },
                            onView = { vm.settings.view = it },
                            versions = vm.launchVersions,
                            devMode = developerMode,
                            onDevMode = vm.settings::setDeveloperMode,
                            onResetCounts = vm.settings::resetCounts,
                            onPreviewSound = vm::previewSound,
                            files = filesUi,
                            fileActions = SettingsFileActions(
                                onRename = vm.settings::renameActive,
                                onShortName = vm.settings::setActiveShortName,
                                onComment = vm.settings::setActiveComment,
                                onOpenList = { vm.settings.clearMessage(); showFilesList = true },
                            ),
                        )
                        }
                        Screen.DEBUG -> WithNavState(vm.state, onScreen) { state -> DebugScreen(
                            state = state,
                            replay = replay,
                            onPickTrack = onPickTrack,
                            onTogglePlay = vm.replay::togglePlay,
                            onToggleWp = vm.waypoints::toggleReached,
                            onClose = { screen = Screen.MAIN },
                            canLoadTemporaryWaypoints = state.waypoints.isEmpty() && replay.fileName != null,
                            onLoadTemporaryWaypoints = vm.waypoints::loadTemporary,
                            modifier = modifier,
                        ) }
                    }
                }

                // ---- 設定ファイル: 一覧・違いの画面・書き出す前の確認 ----
                if (showFilesList && screen == Screen.SETTINGS) {
                    SettingsFilesDialog(
                        files = filesUi,
                        onSwitch = vm.settings::switchFile,
                        onDiff = { vm.settings.showDiff(it, mineName, mineShort) },
                        // 書き出す（その行の設定ファイル）: 前の確認と保存の画面は今のまま
                        onExport = { vm.settings.clearMessage(); exportId = it; confirmExport = true },
                        onDuplicate = { vm.settings.duplicate(it, mineName, mineShort, copyFormat) },
                        onDelete = vm.settings::deleteFile,
                        onImport = { vm.settings.clearMessage(); importSettings.launch(arrayOf("*/*")) },
                        onDismiss = { showFilesList = false },
                    )
                }
                settingsDiff?.let { d ->
                    SettingsDiffDialog(
                        diff = d,
                        onAdd = { vm.settings.confirmImport(mineName) },
                        onClose = vm.settings::closeDiff,
                    )
                }
                fileEdit?.let { e ->
                    SettingsFileEditDialog(e, onSave = vm.settings::saveEdit, onDismiss = vm.settings::closeEdit)
                }
                if (confirmExport) {
                    SettingsExportConfirm(
                        onSave = {
                            confirmExport = false
                            exportSettings.launch(vm.settings.exportFileName(exportId ?: SettingsLibrary.MINE, mineName))
                        },
                        onDismiss = { confirmExport = false; exportId = null },
                    )
                }

                // GpsLogger の zip を開いたとき: 中のセッションの一覧
                replay.sessions?.let { zip ->
                    ZipSessionDialog(zip, java.time.ZoneId.systemDefault(), vm.replay::pickSession, vm.replay::dismissSessions)
                }
                // 軌跡と WP を選ぶ画面
                picker?.let { p ->
                    val zone = java.time.ZoneId.systemDefault()
                    TrackPickerSheet(
                        picker = p,
                        dot = HudColors.lineColor(settings.trackColor, HudColors.mapPalette),
                        currentTrack = replay.file,
                        zone = zone,
                        actions = PickerActions(
                            onTab = vm.picker::setTab,
                            onPreviewShow = vm.picker::nextPreviewShow,
                            onSource = vm.picker::setSource,
                            onSelectTrack = vm.picker::selectTrack,
                            onRemoveTrack = vm.picker::removeTrack,
                            onOtherTrack = { addPickerTrack.launch(TrackDocumentStore.MIME_TYPES) },
                            onSelectWp = vm.picker::selectWp,
                            onRemoveWp = vm.picker::removeWp,
                            onOtherWp = { addPickerWp.launch(WaypointDocumentStore.IMPORT_MIME_TYPES) },
                            onChooseFolder = { role ->
                                folderRole = role
                                pickFolder.launch(FileAccess.DOWNLOADS_URI)
                            },
                            onScan = vm.picker::scanFolder,
                            onSelectFavorite = vm.picker::selectFavorite,
                            onAskRemoveFavorite = vm.picker.favorites::askRemove,
                            onAskFavoritesFolder = vm.picker.favorites::askFolder,
                            onStar = vm.picker.favorites::toggle,
                            // 保存フォルダ Documents/NavHUD を先に作れたら NavHUD で、作れなければ Documents で開く
                            onChooseFavoritesFolder = { ready ->
                                vm.picker.favorites.closeDialogForFolder()
                                pickFavoritesFolder.launch(if (ready) PickerFiles.APP_DIR_URI else PickerFiles.DOCUMENTS_URI)
                            },
                            onRemoveFavorite = vm.picker.favorites::remove,
                            onDialogDismiss = vm.picker.favorites::dismissDialog,
                            // 確かめは、WP を外す・替えるときに書き出していない編集があるときだけ（軌跡を外すときは出さない）
                            onLoad = {
                                val plan = vm.picker.plan()
                                if (plan != null && PickLoad.confirm(plan, wpUi.dirty)) confirmPickerWp = true else vm.picker.load()
                            },
                            onClearTrack = vm.picker::clearTrack,
                            onClearWp = vm.picker::clearWp,
                            onDismiss = vm.picker::close,
                            // WP の一覧・編集…（WP タブのいちばん下）: WP設定の画面を開く。戻ると FILE の WP タブ
                            onWpList = {
                                vm.picker.close()
                                vm.waypoints.clearMessage()
                                wpListFrom = WpOps.ListFrom.PICKER
                                screen = Screen.WAYPOINTS
                            },
                        ),
                    )
                    p.zip?.let { zip -> ZipSessionDialog(zip, zone, vm.picker::addZipSession, vm.picker::dismissZip) }
                }
                if (confirmPickerWp) {
                    // 書き出していない WP の編集があるのに、WP を外す・ほかのリストに替える（元に戻せないので確かめる）
                    ConfirmDialog(
                        stringResource(R.string.picker_dirty_title),
                        stringResource(R.string.picker_dirty_confirm, wpUi.listName ?: stringResource(R.string.sheet_no_file)),
                        stringResource(R.string.picker_load),
                        onConfirm = {
                            vm.picker.load()
                            confirmPickerWp = false
                        },
                        onDismiss = { confirmPickerWp = false },
                    )
                }
            }
        }
        // 読み終わる前に前面に来ていたら、前面に来たときのことをここでする
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onForegroundReady()
    }

    // 前面に来たら GPS を開始し、裏に回ったら止める（LIVE は設定の「裏に回ったあとも位置を取る時間」だけ続けてから止める）
    override fun onStart() {
        super.onStart()
        onScreen = true
        if (::vm.isInitialized) onForegroundReady()
    }

    private fun onForegroundReady() {
        // 設定画面から戻ったときなど、今の許可を反映する（まだ聞いていなければ聞くまで待つ）
        val fine = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        if (fine || vm.live.value.permission != LocationPermission.UNKNOWN) {
            vm.onLocationPermission(fine, granted(Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        vm.onForeground()
    }

    override fun onResume() {
        super.onResume()
        resumeCount++
    }

    override fun onStop() {
        super.onStop()
        onScreen = false
        // 言語の切り替えなどで画面を作り直すだけのときは、止めない（すぐ onStart に戻る。再生も続ける）。
        // 「戻る」で閉じたとき（isFinishing）は、裏で位置を取る時間を待たずに止める
        if (!isChangingConfigurations && ::vm.isInitialized) vm.onBackground(closing = isFinishing)
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    /** アプリの設定画面（権限を「許可しない」にしたあと、もう一度許可するため）。 */
    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** クリップボードの文字列（なければ null）。 */
private fun clipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

/**
 * 計算した値（NavState。0.2 秒ごとに変わる）を読む所を、この部品の中だけにする。
 * 値が変わったときに組み直すのはこの部品と content だけで、外の画面（ダイアログ・FILE の画面など）は組み直さない。
 * 画面が見えていない間（active が false。裏に回した・画面を消した間と、メイン画面が FILE の画面に隠れている間）は値を読まず、組み直さない。
 * 見えたらすぐ今の値で組み直す（core の ScreenReading）
 */
@Composable
private fun WithNavState(state: StateFlow<NavState>, active: Boolean, content: @Composable (NavState) -> Unit) {
    var s by remember(state) { mutableStateOf(state.value) }
    LaunchedEffect(state, active) {
        ScreenReading.follow(state, active) { s = it }
    }
    content(s)
}
