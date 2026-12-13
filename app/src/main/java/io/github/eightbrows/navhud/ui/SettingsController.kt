package io.github.eightbrows.navhud.ui

import android.net.Uri
import android.os.Build
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileError
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileNames
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.io.SettingsFileSource
import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SettingsCodec
import io.github.eightbrows.navhud.core.nav.SettingsLibrary
import io.github.eightbrows.navhud.core.nav.SettingsSession
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.nav.resetAll
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import io.github.eightbrows.navhud.core.nav.storeActive
import io.github.eightbrows.navhud.core.view.SettingsFilter
import io.github.eightbrows.navhud.core.view.SettingsView
import io.github.eightbrows.navhud.source.FileAccess
import io.github.eightbrows.navhud.source.SettingsFileStore
import io.github.eightbrows.navhud.source.SettingsStore
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 設定の係: 値を変える・変えた回数を数える、設定ファイル（SPEC §5.7）の一覧・切り替え・複製・編集・書き出し・読み込み。
 * 使っている設定ファイル（ふだんは自端末の設定）だけを書き換える（core の SettingsLibrary）
 */
class SettingsController(
    private val core: NavCore,
    private val store: SettingsStore,
    private val fileStore: SettingsFileStore,
    private val library: SettingsLibrary,
) {

    /** 設定を変える（すぐ画面に反映し、使っている設定ファイルに保存する。設定を変えた回数には数えない） */
    fun update(transform: (NavSettings) -> NavSettings) {
        // 今の値（縮尺・地図の表など）を変えたら、選んでいるプリセットの値にも入れる
        val next = transform(core.engine.settings).storeActive()
        core.applySettings(next)
        library.save(next)
    }

    /** 設定を初期値に戻す（全部のプリセットと共通の値）。 */
    fun resetAll() = update { it.resetAll() }

    /** 移動のプリセットを選ぶ（上部バーの一覧から。設定画面の帯のボタンと同じ） */
    fun selectTravelMode(m: TravelMode) = update { it.selectTravelMode(m) }

    /** ARC ⇔ North Up */
    fun toggleDisplayMode() = update {
        it.copy(displayMode = if (it.displayMode == DisplayMode.ARC) DisplayMode.NORTH_UP else DisplayMode.ARC)
    }

    /** 設定画面を開いている間の数え方（開いていなければ null） */
    private var session: SettingsSession? = null

    /** 設定画面の項目の操作で変える（数える。プリセットの切り替え・初期値に戻すなどは updateSettings で、数えない） */
    fun updateItem(item: String, transform: (NavSettings) -> NavSettings) {
        val before = core.engine.settings
        update(transform)
        session?.record(item, before, core.engine.settings)
    }

    /** 設定画面を開いた */
    fun beginSession() {
        session = SettingsSession(core.engine.settings)
    }

    /** 設定画面を閉じた: 操作して値が変わった項目に 1 を足す（今使っている設定ファイルに） */
    fun endSession() {
        val s = session ?: return
        session = null
        library.addCounts(s.finish(core.engine.settings))
        refreshFiles()
    }

    /** 設定ファイルが替わるとき（切り替え・使っている設定ファイルを消した）: それまでの分を前の設定ファイルに数え、新しい設定ファイルで数え直す */
    private inline fun aroundFileChange(block: () -> Unit) {
        val open = session != null
        endSession()
        block()
        if (open) beginSession()
    }

    /** 開発者モードの「回数を 0 に戻す」: 今使っている設定ファイルの回数を全部 0 にする（今開いている画面の分は、閉じたときに数える） */
    fun resetCounts() {
        library.resetCounts()
        refreshFiles()
    }

    /** 開発者モード（端末の設定。設定ファイルには入れない） */
    private val _developerMode = MutableStateFlow(store.developerMode)

    val developerMode: StateFlow<Boolean> = _developerMode.asStateFlow()

    /** 今の設定（変えたときだけ変わる） */
    val current: StateFlow<NavSettings> get() = core.settings

    fun setDeveloperMode(on: Boolean) {
        store.developerMode = on
        _developerMode.value = on
    }

    /**
     * 設定画面の最後に選んだもの（目次の欄・タグ・状態のどれか。初めては数値の表示。
     * 設定を初期値に戻しても変わらない。保存の名前は settingsSection）
     */
    var view: SettingsView
        get() = SettingsFilter.decode(store.settingsSection)
        set(v) { store.settingsSection = SettingsFilter.encode(v) }

    private val _files = MutableStateFlow(SettingsFilesUi())

    val files: StateFlow<SettingsFilesUi> = _files.asStateFlow()

    /** 違いの画面（読み込む前・一覧の「違いを見る」）。null は出していない */
    private val _diff = MutableStateFlow<SettingsDiffUi?>(null)

    val diff: StateFlow<SettingsDiffUi?> = _diff.asStateFlow()

    /** 読み込む前の設定ファイル（違いの画面の「足す」で一覧に足す） */
    private var pendingImport: SettingsFileDoc? = null

    /** 編集の画面（複製したあと・一覧の「編集」）。null は出していない */
    private val _edit = MutableStateFlow<SettingsFileEditUi?>(null)

    val edit: StateFlow<SettingsFileEditUi?> = _edit.asStateFlow()

    init {
        // ほかの設定ファイルを書けなかったら、短い知らせを 1 回だけ（同じ起動の中では、続けて失敗しても出さない）
        fileStore.onWriteFailed = { core.scope.launch(Dispatchers.Main) { core.showNotice(uiText(R.string.notice_settings_file_write_failed)) } }
        // 自端末の設定の識別名: 前の初期値「自分」のままなら、今の初期値「自端末」にする
        library.migrateMineShortName()
        refreshFiles()
    }

    private fun refreshFiles(message: UiText? = _files.value.message) {
        val s = library.summary()
        _files.value = SettingsFilesUi(
            rows = s.rows,
            activeId = s.activeId,
            activeName = s.activeName,
            activeShortName = s.activeShortName,
            activeComment = s.activeComment,
            full = s.full,
            message = message,
            counts = s.counts,
        )
    }

    fun clearMessage() = refreshFiles(null)

    /** 切り替える（すぐその設定で動かす。移動のプリセットの選択は変えない） */
    fun switchFile(id: String) {
        aroundFileChange { core.applySettings(library.switchTo(id, core.engine.settings.travelMode)) }
        refreshFiles(null)
    }

    /** 複製（「○○のコピー」。識別名・コメントは元のものを写す。いっぱいなら止めて知らせる）。足したら編集の画面を開く */
    fun duplicate(id: String, mineName: String, mineShort: String, copyFormat: String) {
        val r = library.duplicate(id, { copyFormat.format(it) }, mineName, mineShort)
        refreshFiles(addMessage(r))
        if (r is SettingsLibrary.AddResult.Added) openEdit(r.id)
    }

    /** 編集の画面を開く（設定ファイル名・識別名・コメント。自端末の設定は設定ファイル名なし） */
    fun openEdit(id: String) {
        val f = library.file(id)
        _edit.value = if (f == null) SettingsFileEditUi(SettingsLibrary.MINE, "", fileStore.mineShortName.orEmpty(), fileStore.mineComment, isMine = true)
        else SettingsFileEditUi(f.id, f.doc.name, f.doc.shortName, f.doc.comment, isMine = false)
    }

    /** 編集の画面の「保存」（識別名が空・5 文字以上なら保存しない。画面のほうで押せなくしてある） */
    fun saveEdit(e: SettingsFileEditUi) {
        if (SettingsFileNames.checkShortName(e.shortName) != SettingsFileNames.ShortNameCheck.OK) return
        if (!e.isMine) library.rename(e.id, e.name)
        library.setShortName(e.id, e.shortName)
        library.setComment(e.id, e.comment)
        _edit.value = null
        refreshFiles()
    }

    fun closeEdit() { _edit.value = null }

    private fun addMessage(r: SettingsLibrary.AddResult): UiText = when (r) {
        is SettingsLibrary.AddResult.Added -> uiText(R.string.files_msg_added, r.name)
        SettingsLibrary.AddResult.Full -> uiText(R.string.files_msg_full, SettingsFileNames.MAX_FILES)
    }

    fun deleteFile(id: String) {
        if (id == library.activeId) aroundFileChange { library.delete(id, core.engine.settings.travelMode)?.let(core::applySettings) }
        else library.delete(id, core.engine.settings.travelMode)?.let(core::applySettings)
        refreshFiles(null)
    }

    /** 今の設定ファイルの名前（自端末の設定は変えられない） */
    fun renameActive(name: String) {
        library.activeId?.let { library.rename(it, name) }
        refreshFiles()
    }

    /** 今の設定ファイルの識別名（4 文字まで・空は不可。自端末の設定も変えられる）。保存できなければ false */
    fun setActiveShortName(shortName: String): Boolean {
        val ok = library.setShortName(library.activeId ?: SettingsLibrary.MINE, shortName)
        refreshFiles()
        return ok
    }

    /** 今の設定ファイルのコメント（500 字まで・改行可） */
    fun setActiveComment(comment: String) {
        library.setComment(library.activeId ?: SettingsLibrary.MINE, comment)
        refreshFiles()
    }

    /**
     * 書き出すファイル名の初期値（ファイル保存の画面に渡す）: NavHUD_settings_<設定ファイル名>_<yyyyMMdd-HHmm>.json
     */
    fun exportFileName(id: String, mineName: String): String {
        val name = library.nameOf(id, mineName) ?: mineName
        return SettingsFileNames.exportFileName(name, LocalDateTime.now(core.zone))
    }

    /**
     * 書き出す（Android のファイル保存の画面で選んだ所へ書く）。今使っている設定ファイルの
     * 変えた所・設定ファイル名・識別名・コメント・アプリの版・端末の機種・Android の版。保存できた / できなかったを一覧とまとまりに知らせる。
     * uri が null（保存の画面でやめた）なら何もしない
     */
    fun exportFile(uri: Uri?, id: String, mineName: String, mineShort: String, appVersion: String) {
        uri ?: return
        val now = ZonedDateTime.now(core.zone).truncatedTo(ChronoUnit.SECONDS)
        val source = SettingsFileSource(
            appVersion = appVersion,
            exportedAt = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            travelMode = core.engine.settings.travelMode.name,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE,
        )
        // 一覧の行の設定ファイル（今使っているものに限らない）
        val doc = library.exportDoc(id, mineName, mineShort, source) ?: return
        core.scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    core.app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(SettingsFileJson.write(doc).toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            val shown = runCatching { FileAccess.displayName(core.app, uri) }.getOrNull().orEmpty()
            refreshFiles(if (ok) uiText(R.string.files_msg_saved, shown) else uiText(R.string.files_msg_save_failed))
        }
    }

    /** 読み込む（Android のファイル選択で選んだファイル）。読めたら違いの画面を出す。読めなければ理由を出して止める */
    fun importFile(uri: Uri?) {
        uri ?: return
        if (library.isFull) { refreshFiles(uiText(R.string.files_msg_full, SettingsFileNames.MAX_FILES)); return }
        core.scope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    core.app.contentResolver.openInputStream(uri)!!.use { input ->
                        // 上限より 1 バイト多く読めたら大きすぎる
                        val buf = ByteArrayOutputStream()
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
                        // 形式の番号が違う・識別名がない / 空 / 5 文字以上は「形式が違う」として理由を出す
                        SettingsFileError.OTHER_FORMAT -> uiText(R.string.files_err_other_format, (read.format ?: "?").toString(), SettingsFileJson.FILE_FORMAT.toString())
                        SettingsFileError.SHORT_NAME_MISSING -> uiText(R.string.files_err_short_missing)
                        SettingsFileError.SHORT_NAME_EMPTY -> uiText(R.string.files_err_short_empty)
                        SettingsFileError.SHORT_NAME_TOO_LONG -> uiText(R.string.files_err_short_long, SettingsFileNames.SHORT_MAX)
                    },
                )
                is SettingsFileRead.Ok -> {
                    val doc = read.doc.let { d -> if (d.name.isEmpty()) d.copy(name = runCatching { FileAccess.displayName(core.app, uri) }.getOrDefault("").removeSuffix(".json")) else d }
                    pendingImport = doc
                    _diff.value = diffOf(doc.name, doc.shortName, doc.comment, doc.source, doc.values, importing = true)
                    refreshFiles(null)
                }
            }
        }
    }

    /** 違いを見る（一覧の操作。ボタンは「閉じる」だけ） */
    fun showDiff(id: String, mineName: String, mineShort: String) {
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

    /** 違いの画面の「一覧に追加」 */
    fun confirmImport(mineName: String) {
        val doc = pendingImport ?: return
        pendingImport = null
        _diff.value = null
        refreshFiles(addMessage(library.add(doc, mineName)))
    }

    /** 違いの画面の「やめる」「閉じる」 */
    fun closeDiff() {
        pendingImport = null
        _diff.value = null
    }
}
