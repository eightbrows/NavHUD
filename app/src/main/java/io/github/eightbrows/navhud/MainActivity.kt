package io.github.eightbrows.navhud

import io.github.eightbrows.navhud.core.view.WpOps
import io.github.eightbrows.navhud.core.io.PickLoad
import io.github.eightbrows.navhud.core.view.SettingsOutline
import io.github.eightbrows.navhud.core.io.PickerTab
import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.view.BackExit
import io.github.eightbrows.navhud.ui.TrackPickerSheet
import io.github.eightbrows.navhud.ui.PickerActions
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.source.PickerFiles
import kotlinx.coroutines.delay
import io.github.eightbrows.navhud.source.AppLanguage
import io.github.eightbrows.navhud.source.AppPermissions
import io.github.eightbrows.navhud.source.TrackDocumentStore
import io.github.eightbrows.navhud.source.WaypointDocumentStore
import io.github.eightbrows.navhud.core.view.LoadSummary
import io.github.eightbrows.navhud.ui.DebugScreen
import io.github.eightbrows.navhud.ui.SettingsDiffDialog
import io.github.eightbrows.navhud.ui.SettingsExportConfirm
import io.github.eightbrows.navhud.ui.SettingsFileActions
import io.github.eightbrows.navhud.ui.SettingsFilesDialog
import io.github.eightbrows.navhud.ui.SettingsFileEditDialog
import io.github.eightbrows.navhud.core.nav.SettingsLibrary
import io.github.eightbrows.navhud.ui.ReplayUiState
import io.github.eightbrows.navhud.ui.HudColors
import io.github.eightbrows.navhud.ui.HudPalette
import io.github.eightbrows.navhud.ui.LocationPermission
import io.github.eightbrows.navhud.ui.MainScreen
import io.github.eightbrows.navhud.ui.NavViewModel
import io.github.eightbrows.navhud.ui.SettingsScreen
import io.github.eightbrows.navhud.ui.WaypointSettingsScreen
import io.github.eightbrows.navhud.ui.WaypointUiState
import io.github.eightbrows.navhud.ui.ZipSessionDialog
import io.github.eightbrows.navhud.ui.theme.NavHUDTheme

/** 画面の切り替え（ライブラリは使わない）。 */
private enum class Screen { MAIN, WAYPOINTS, SETTINGS, DEBUG }

/** 設定ファイルを書き出すときのファイルの種類（20261209-D05。Android のファイル保存の画面に渡す） */
private const val SETTINGS_FILE_MIME = "application/json"

class MainActivity : ComponentActivity() {

    private lateinit var vm: NavViewModel

    /** 画面が前に来た回数（設定画面の言語・権限の表示を読み直す合図） */
    private var resumeCount by mutableIntStateOf(0)

    /** 選んだ表示言語にする（§6.11。Android 12 以前。13 以降は端末がする） */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLanguage.migrate(this)
        enableEdgeToEdge()
        vm = ViewModelProvider(this)[NavViewModel::class.java]
        setContent {
            NavHUDTheme {
                val state by vm.state.collectAsState()
                val replay by vm.replay.collectAsState()
                val wpUi by vm.wp.collectAsState()
                val live by vm.live.collectAsState()
                val baseMap by vm.baseMap.collectAsState()
                val notices by vm.notices.collectAsState()
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                // WP設定の画面をどこから開いたか（20261212-D01）。「一覧・編集」から開いたら、戻ると FILE の画面の WP タブ
                var wpListFrom by rememberSaveable { mutableStateOf(WpOps.ListFrom.OTHER) }
                val context = LocalContext.current

                // 開発用の画面の「軌跡を選ぶ」（ファイル選択で直接読み込む）
                val pickTrack = rememberLauncherForActivityResult(TrackDocumentStore.OpenTrackDocument()) { vm.onTrackPicked(it) }
                val onPickTrack = { pickTrack.launch(TrackDocumentStore.MIME_TYPES) }
                val exportWaypoints = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument(WaypointDocumentStore.EXPORT_MIME_TYPE),
                ) { vm.exportWaypoints(it) }
                // 設定ファイル（20261209-D04）: 読み込みはファイル選択（どの種類も選べる。JSON でなければ理由を出して止める）。
                // 20261209-D05: 書き出しは Android のファイル保存の画面（保存先とファイル名を選ぶ。前は共有メニュー）
                val filesUi by vm.files.collectAsState()
                val developerMode by vm.developerMode.collectAsState()
                val settingsDiff by vm.diff.collectAsState()
                val fileEdit by vm.edit.collectAsState()
                var showFilesList by rememberSaveable { mutableStateOf(false) }
                // 書き出す設定ファイル（20261209-D06。一覧の行の「書き出す」。今使っているものに限らない）。null は確認を出していない
                var exportId by rememberSaveable { mutableStateOf<String?>(null) }
                var confirmExport by remember { mutableStateOf(false) }
                val importSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.importSettingsFile(it) }
                val mineName = stringResource(R.string.files_mine)
                val mineShort = stringResource(R.string.files_mine_short)
                val copyFormat = stringResource(R.string.files_copy_name)
                val appVersion = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
                val exportSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SETTINGS_FILE_MIME)) {
                    vm.exportSettingsFile(it, exportId ?: SettingsLibrary.MINE, mineName, mineShort, appVersion)
                    exportId = null
                }
                // FILE（20261104-D03。20261209-D06 から軌跡と WP を選ぶ画面。20261209-D07 からプレビュー・タブ・フォルダ・お気に入り）
                val picker by vm.picker.collectAsState()
                var confirmTrackClear by remember { mutableStateOf(false) }
                // 20261211-D02: WP の操作も FILE の WP タブに移したので、開くときに前の WP の知らせを消す
                val onFileButton = {
                    vm.clearWaypointMessage()
                    vm.openTrackPicker()
                }
                // 軌跡と WP を選ぶ画面の「ほかの場所から選ぶ…」（選んだファイルは一覧に入れて選ぶだけ。読み込むのは「読み込む」で）
                val addPickerTrack = rememberLauncherForActivityResult(TrackDocumentStore.OpenTrackDocument()) { vm.addPickerTrack(it) }
                val addPickerWp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.addPickerWp(it) }
                // 軌跡・WP のフォルダ（20261209-D07。ACTION_OPEN_DOCUMENT_TREE。選んだらその場で 1 回スキャンする）
                var folderRole by rememberSaveable { mutableStateOf(FolderRole.TRACK) }
                val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.onFolderPicked(folderRole, it) }
                // お気に入りのフォルダ（20261209-D07。初めは Documents の場所で出す）
                val pickFavoritesFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.onFavoritesFolderPicked(it) }
                // ナビ画面の「戻る」（20261209-D06）: 1 回目は「もう一度戻ると閉じます」、2 秒のうちにもう一度で閉じる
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
                    if (state.sourceKind == SourceKind.LIVE && live.permission == LocationPermission.UNKNOWN) onRequestPermission()
                }
                // 色（UI の色と地図の色。基本色だけ切り替える）と、読み込んだ軌跡の色・明るさ
                val uiTheme = state.settings.uiTheme
                val mapTheme = state.settings.mapTheme
                val trackColor = state.settings.trackColor
                val trackBrightness = state.settings.trackBrightnessPct
                LaunchedEffect(uiTheme, mapTheme, trackColor, trackBrightness) {
                    HudColors.uiPalette = HudPalette.of(uiTheme)
                    HudColors.mapPalette = HudPalette.of(mapTheme)
                    HudColors.trackColor = trackColor
                    HudColors.trackBrightnessPct = trackBrightness
                }
                // 画面常時点灯（§6.8）
                val keepScreenOn = state.settings.keepScreenOn
                DisposableEffect(keepScreenOn) {
                    if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    onDispose {}
                }

                // WP設定の画面から戻る（20261212-D01）: 「一覧・編集」から開いたなら FILE の画面（WP タブ）を開き直す。ほかは地図
                val backFromWaypoints = {
                    screen = Screen.MAIN
                    if (WpOps.backFrom(wpListFrom) == WpOps.Back.PICKER_WPS) {
                        vm.clearWaypointMessage()
                        vm.openTrackPicker()
                        vm.setPickerTab(PickerTab.WPS)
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
                        Screen.MAIN -> MainScreen(
                            state = state,
                            fixBlink = vm.fixBlink,
                            replay = replay,
                            onPickTrack = onFileButton,
                            onTogglePlay = vm::togglePlay,
                            onToggleDisplay = vm::toggleDisplayMode,
                            // 開発用の画面は ⚙ の長押しで。20261212-D07 から開発者モードのときだけ（OFF なら長押しでは何も起きない）
                            onOpenDebug = if (SettingsOutline.debugOnLongPress(developerMode)) ({ screen = Screen.DEBUG }) else null,
                            onToggleReached = vm::toggleReached,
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
                            onSlower = vm::slowerReplay,
                            onFaster = vm::fasterReplay,
                            onSeek = vm::seekReplay,
                            onOpenSettings = { screen = Screen.SETTINGS },
                            // 上部バーの移動のプリセットと設定ファイルの一覧（20261209-D05。選ぶとすぐ切り替わる）
                            onSelectTravelMode = vm::selectTravelMode,
                            files = filesUi,
                            onSwitchFile = vm::switchSettingsFile,
                            backHint = if (backHintAt != null) stringResource(R.string.back_again_to_exit) else null,
                            baseMap = baseMap,
                            // 地図はステータスバーの下から画面の下端まで（WP ボタン列・標高プロファイルはナビゲーションバーの上に置く）
                            modifier = Modifier.statusBarsPadding(),
                        )
                        Screen.WAYPOINTS -> WaypointSettingsScreen(
                            state = state,
                            wpUi = wpUi,
                            defaultName = vm::defaultWaypointName,
                            onBack = backFromWaypoints,
                            onAdd = vm::addWaypoint,
                            onUpdate = vm::updateWaypoint,
                            onDelete = vm::deleteWaypoint,
                            onMove = vm::moveWaypoint,
                            onSetEnabled = vm::setWaypointEnabled,
                            onPaste = { vm.pasteCoordinates(clipboardText(context)) },
                            onExport = { exportWaypoints.launch(WaypointDocumentStore.EXPORT_DEFAULT_NAME) },
                            onReverse = vm::reverseWaypoints,
                            onAdjustTimes = vm::adjustWaypointTimes,
                            onClear = vm::clearWaypoints,
                            modifier = modifier,
                        )
                        Screen.SETTINGS -> {
                        // 設定を変えた回数（20261212-D07）: 開いている間の操作を数え、閉じたときに今の設定ファイルに足す
                        DisposableEffect(Unit) {
                            vm.beginSettingsSession()
                            onDispose { vm.endSettingsSession() }
                        }
                        SettingsScreen(
                            settings = state.settings,
                            // 言語と権限は、画面に戻ってきたとき（端末の設定で変えたあとなど）に読み直す
                            language = remember(resumeCount) { AppLanguage.current(context) },
                            permissions = remember(resumeCount) { AppPermissions.statuses(context) },
                            versionName = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() },
                            onChange = vm::updateSettings,
                            onItemChange = { item, f -> vm.updateSettingItem(item, f) },
                            onReset = vm::resetSettings,
                            onLanguage = { AppLanguage.set(this@MainActivity, it) },
                            onOpenAppSettings = ::openAppSettings,
                            onBack = { screen = Screen.MAIN },
                            modifier = modifier,
                            // 最後に選んだ欄を出す（20261212-D07。初めては数値の表示）
                            initialSection = remember { vm.settingsSection },
                            onSection = { vm.settingsSection = it },
                            devMode = developerMode,
                            onDevMode = vm::setDeveloperMode,
                            onResetCounts = vm::resetChangeCounts,
                            files = filesUi,
                            fileActions = SettingsFileActions(
                                onRename = vm::renameActiveSettingsFile,
                                onShortName = vm::setActiveSettingsShortName,
                                onComment = vm::setActiveSettingsComment,
                                onOpenList = { vm.clearFilesMessage(); showFilesList = true },
                            ),
                        )
                        }
                        Screen.DEBUG -> DebugScreen(
                            state = state,
                            replay = replay,
                            onPickTrack = onPickTrack,
                            onTogglePlay = vm::togglePlay,
                            onToggleWp = vm::toggleReached,
                            onClose = { screen = Screen.MAIN },
                            canLoadTemporaryWaypoints = state.waypoints.isEmpty() && replay.fileName != null,
                            onLoadTemporaryWaypoints = vm::loadTemporaryWaypoints,
                            modifier = modifier,
                        )
                    }
                }

                // ---- 設定ファイル（20261209-D04）: 一覧・違いの画面・書き出す前の確認 ----
                if (showFilesList && screen == Screen.SETTINGS) {
                    SettingsFilesDialog(
                        files = filesUi,
                        onSwitch = vm::switchSettingsFile,
                        onDiff = { vm.showSettingsDiff(it, mineName, mineShort) },
                        // 書き出す（20261209-D06。その行の設定ファイル）: 前の確認と保存の画面は今のまま
                        onExport = { vm.clearFilesMessage(); exportId = it; confirmExport = true },
                        onDuplicate = { vm.duplicateSettingsFile(it, mineName, mineShort, copyFormat) },
                        onDelete = vm::deleteSettingsFile,
                        onImport = { vm.clearFilesMessage(); importSettings.launch(arrayOf("*/*")) },
                        onDismiss = { showFilesList = false },
                    )
                }
                settingsDiff?.let { d ->
                    SettingsDiffDialog(
                        diff = d,
                        onAdd = { vm.confirmImport(mineName) },
                        onClose = vm::closeSettingsDiff,
                    )
                }
                fileEdit?.let { e ->
                    SettingsFileEditDialog(e, onSave = vm::saveSettingsFileEdit, onDismiss = vm::closeSettingsFileEdit)
                }
                if (confirmExport) {
                    SettingsExportConfirm(
                        onSave = {
                            confirmExport = false
                            exportSettings.launch(vm.exportSettingsFileName(exportId ?: SettingsLibrary.MINE, mineName))
                        },
                        onDismiss = { confirmExport = false; exportId = null },
                    )
                }

                // GpsLogger の zip を開いたとき: 中のセッションの一覧（20261212-D04 から起動のときの WP リストのダイアログはないので、待たずに出す）
                replay.sessions?.let { zip ->
                    ZipSessionDialog(zip, java.time.ZoneId.systemDefault(), vm::onZipSessionPicked, vm::onZipSessionDismissed)
                }
                // 軌跡と WP を選ぶ画面（20261209-D06）
                picker?.let { p ->
                    val zone = java.time.ZoneId.systemDefault()
                    TrackPickerSheet(
                        picker = p,
                        dot = HudColors.trackFull(state.settings.trackColor),
                        currentTrack = replay.file,
                        currentWpName = currentWpName(wpUi, state.waypoints),
                        zone = zone,
                        actions = PickerActions(
                            onTab = vm::setPickerTab,
                            onPreviewShow = vm::nextPreviewShow,
                            onSource = vm::setPickerSource,
                            onSelectTrack = vm::selectPickerTrack,
                            onRemoveTrack = vm::removePickerTrack,
                            onOtherTrack = { addPickerTrack.launch(TrackDocumentStore.MIME_TYPES) },
                            onSelectWp = vm::selectPickerWp,
                            onRemoveWp = vm::removePickerWp,
                            onOtherWp = { addPickerWp.launch(WaypointDocumentStore.IMPORT_MIME_TYPES) },
                            onChooseFolder = { role ->
                                folderRole = role
                                pickFolder.launch(PickerFiles.DOWNLOADS_URI)
                            },
                            onScan = vm::scanFolder,
                            onSelectFavorite = vm::selectFavorite,
                            onAskRemoveFavorite = vm::askRemoveFavorite,
                            onAskFavoritesFolder = vm::askFavoritesFolder,
                            onStar = vm::toggleFavorite,
                            // 20261210-D01: 保存フォルダ Documents/NavHUD を先に作れたら NavHUD で、作れなければ Documents で開く
                            onChooseFavoritesFolder = { ready ->
                                vm.closePickerDialogForFolder()
                                pickFavoritesFolder.launch(if (ready) PickerFiles.APP_DIR_URI else PickerFiles.DOCUMENTS_URI)
                            },
                            onRemoveFavorite = vm::removeFavorite,
                            onDialogDismiss = vm::dismissPickerDialog,
                            // 20261212-D06:「軌跡なし」で読み込むときは、前の軌跡のクリアと同じ確かめを出す（今の軌跡があるとき）
                            onLoad = { if (PickLoad.confirm(p.trackNone, replay.fileName != null)) confirmTrackClear = true else vm.loadPicked() },
                            onMode = vm::setPickMode,
                            onSelectTrackNone = vm::selectPickerTrackNone,
                            onDismiss = vm::closeTrackPicker,
                            // WP の一覧・編集…（20261212-D06。WP タブのいちばん下）: WP設定の画面を開く。戻ると FILE の WP タブ
                            onWpList = {
                                vm.closeTrackPicker()
                                vm.clearWaypointMessage()
                                wpListFrom = WpOps.ListFrom.PICKER
                                screen = Screen.WAYPOINTS
                            },
                        ),
                    )
                    p.zip?.let { zip -> ZipSessionDialog(zip, zone, vm::addPickerZipSession, vm::dismissPickerZip) }
                }
                if (confirmTrackClear) {
                    AlertDialog(
                        onDismissRequest = { confirmTrackClear = false },
                        title = { Text(stringResource(R.string.track_clear_title)) },
                        text = { Text(stringResource(R.string.track_clear_confirm, replay.fileName.orEmpty())) },
                        confirmButton = {
                            // 20261212-D06:「軌跡なし」で読み込む（今の軌跡を外し、WP は選んだとおり。前の「クリア」と同じ確かめ）
                            TextButton(onClick = {
                                vm.loadPicked()
                                confirmTrackClear = false
                            }) { Text(stringResource(R.string.track_clear)) }
                        },
                        dismissButton = { TextButton(onClick = { confirmTrackClear = false }) { Text(stringResource(R.string.cancel)) } },
                    )
                }
            }
        }
    }

    // フォアグラウンドのみで動作する（§6.8）。前面に来たら GPS・コンパスを開始し、裏に回ったら止める
    override fun onStart() {
        super.onStart()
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
        // 言語の切り替えなどで画面を作り直すだけのときは、止めない（すぐ onStart に戻る。再生も続ける）
        if (!isChangingConfigurations) vm.onBackground()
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

/**
 * 軌跡と WP を選ぶ画面の「WPを変えない」に添える今の WP（20261209-D06）: ファイルの名前。ファイルなしで WP があれば「（ファイルなし）」、
 * 何もなければ null（「今：なし」）
 */
@Composable
private fun currentWpName(wpUi: WaypointUiState, wps: List<io.github.eightbrows.navhud.core.model.Waypoint>): String? = when {
    wpUi.listName != null -> wpUi.listName
    wps.isNotEmpty() -> stringResource(R.string.sheet_no_file)
    else -> null
}

/** クリップボードの文字列（なければ null）。 */
private fun clipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
