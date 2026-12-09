package io.github.eightbrows.navhud.source

import android.content.Context
import io.github.eightbrows.navhud.core.io.SettingsFileDoc
import io.github.eightbrows.navhud.core.io.SettingsFileJson
import io.github.eightbrows.navhud.core.io.SettingsFileRead
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SettingsLibraryBackend
import io.github.eightbrows.navhud.core.nav.StoredSettingsFile
import io.github.eightbrows.navhud.core.nav.TravelMode
import java.io.File

/**
 * 設定ファイルの置き場所（20261209-D04）: 自分の設定は今までどおり SettingsStore（SharedPreferences）、
 * ほかの設定ファイルはアプリの領域（filesDir/settings_files/<id>.json。SettingsFileJson の形）。端末の外には置かない
 */
class SettingsFileStore(context: Context, private val store: SettingsStore) : SettingsLibraryBackend {

    private val dir = File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    override fun loadMine(): NavSettings = store.load()
    override fun saveMine(s: NavSettings) = store.save(s)
    override fun saveTravelMode(m: TravelMode) = store.saveTravelMode(m)

    override var mineComment: String
        get() = store.mineComment
        set(v) { store.mineComment = v }

    override var activeId: String?
        get() = store.activeSettingsFile
        set(v) { store.activeSettingsFile = v }

    override fun files(): List<StoredSettingsFile> =
        (dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) } ?: emptyArray()).sortedBy { it.name }.mapNotNull { f ->
            val r = runCatching { SettingsFileJson.read(f.readBytes()) }.getOrNull() as? SettingsFileRead.Ok ?: return@mapNotNull null
            StoredSettingsFile(f.name.removeSuffix(EXT), r.doc)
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

    /** 書き出すファイルを作る（cacheDir/exports。前に書き出したファイルは消す）。共有メニューで FileProvider の URI として渡す */
    fun exportFile(context: Context, fileName: String, doc: SettingsFileDoc): File {
        val out = File(context.cacheDir, EXPORT_DIR).apply { mkdirs() }
        out.listFiles()?.forEach { it.delete() }
        return File(out, fileName).apply { writeText(SettingsFileJson.write(doc)) }
    }

    companion object {
        const val DIR = "settings_files"
        const val EXPORT_DIR = "exports"
        private const val EXT = ".json"
    }
}
