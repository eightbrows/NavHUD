package io.github.eightbrows.navhud.source

import android.content.Context
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingsFileDir
import io.github.eightbrows.navhud.core.settings.SettingsLibraryBackend
import io.github.eightbrows.navhud.core.settings.StoredSettingsFile
import io.github.eightbrows.navhud.core.settings.TravelMode
import java.io.File
import java.util.concurrent.Executors

/**
 * 設定ファイルの置き場所: 自端末の設定は SettingsStore（SharedPreferences）、ほかの設定ファイルはアプリの領域
 * （filesDir/settings_files/<id>.json。SettingsFileDir）。端末の外には置かない（書き出しは SettingsController が、選んだ所へ直接書く）。
 * ほかの設定ファイルを書く・消すのは、画面のスレッドでない 1 本のスレッドで、頼んだ順にする
 */
class SettingsFileStore(context: Context, private val store: SettingsStore) : SettingsLibraryBackend {

    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "settings-files").apply { isDaemon = true } }

    private val dir = SettingsFileDir(File(context.applicationContext.filesDir, DIR)) { job -> writer.execute(job) }

    init {
        val _ = runCatching { File(context.applicationContext.cacheDir, OLD_EXPORT_DIR).deleteRecursively() }
    }

    override fun loadMine(): NavSettings = store.load()
    override fun saveMine(s: NavSettings) = store.save(s)
    override fun saveTravelMode(m: TravelMode) = store.saveTravelMode(m)

    override var mineComment: String
        get() = store.mineComment
        set(v) { store.mineComment = v }

    override var mineShortName: String?
        get() = store.mineShortName
        set(v) { store.mineShortName = v }

    override var mineCounts: Map<String, Int>
        get() = store.mineCounts
        set(v) { store.mineCounts = v }

    override var activeId: String?
        get() = store.activeSettingsFile
        set(v) { store.activeSettingsFile = v }

    override fun files(): List<StoredSettingsFile> = dir.list()

    override fun writeFile(f: StoredSettingsFile) = dir.write(f)

    override fun deleteFile(id: String) = dir.delete(id)

    override fun newId(): String = dir.newId(System.currentTimeMillis())

    /** ほかの設定ファイルを書けなかったとき（この起動で初めての 1 回だけ。書く所のスレッドから呼ぶ） */
    var onWriteFailed: (() -> Unit)?
        get() = dir.onWriteFailed
        set(v) { dir.onWriteFailed = v }

    companion object {
        const val DIR = "settings_files"

        /** 前の版の共有メニュー用の書き出しの置き場所（cacheDir の中。もう使わないので、残っていれば消す） */
        private const val OLD_EXPORT_DIR = "exports"
    }
}
