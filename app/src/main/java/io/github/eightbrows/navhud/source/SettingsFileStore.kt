package io.github.eightbrows.navhud.source

import android.content.Context
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SettingsLibraryBackend
import io.github.eightbrows.navhud.core.nav.StoredSettingsFile
import io.github.eightbrows.navhud.core.nav.TravelMode
import java.io.File

/**
 * 設定ファイルの置き場所（20261209-D04）: 自分の設定は今までどおり SettingsStore（SharedPreferences）、
 * ほかの設定ファイルはアプリの領域（filesDir/settings_files/<id>.json。SettingsFileJson の形）。端末の外には置かない。
 * 20261209-D05: 書き出しは Android のファイル保存の画面で選んだ所へ直接書く（NavViewModel）ので、ここでは作らない
 * （20261209-D04 の共有メニュー用の cache/exports は、残っていれば消す）。20261209-D04 の形式 1 のファイルは、
 * 読んだときに識別名を設定ファイル名から作り、形式 2 で書き直す
 */
class SettingsFileStore(context: Context, private val store: SettingsStore) : SettingsLibraryBackend {

    private val dir = File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    init {
        runCatching { File(context.applicationContext.cacheDir, OLD_EXPORT_DIR).deleteRecursively() }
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

    override fun files(): List<StoredSettingsFile> =
        (dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) } ?: emptyArray()).sortedBy { it.name }.mapNotNull { f ->
            val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@mapNotNull null
            val r = SettingsFileJson.readStored(bytes) as? SettingsFileRead.Ok ?: return@mapNotNull null
            val stored = StoredSettingsFile(f.name.removeSuffix(EXT), r.doc)
            // 形式 1（20261209-D04）のファイルは形式 2 で書き直す（識別名は readStored が設定ファイル名から作ったもの）
            if (SettingsFileJson.read(bytes) !is SettingsFileRead.Ok) runCatching { writeFile(stored) }
            stored
        }

    override fun writeFile(f: StoredSettingsFile) {
        // 書きかけで落ちても前のファイルが残るように、別の名前に書いてから置き換える
        val tmp = File(dir, f.id + ".tmp")
        tmp.writeText(SettingsFileJson.write(f.doc))
        tmp.renameTo(File(dir, f.id + EXT)) || run { File(dir, f.id + EXT).writeText(SettingsFileJson.write(f.doc)); tmp.delete() }
    }

    override fun deleteFile(id: String) {
        File(dir, id + EXT).delete()
    }

    override fun newId(): String {
        var t = System.currentTimeMillis()
        while (File(dir, "f$t$EXT").exists()) t++
        return "f$t"
    }

    companion object {
        const val DIR = "settings_files"

        /** 20261209-D04 の共有メニュー用の書き出しの置き場所（cacheDir の中。もう使わない） */
        private const val OLD_EXPORT_DIR = "exports"
        private const val EXT = ".json"
    }
}
