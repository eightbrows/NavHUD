package io.github.eightbrows.navhud.core.settings

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** 端末の中に置いた設定ファイル 1 つ（id はファイルの名前に使う。作った順に並ぶ） */
data class StoredSettingsFile(val id: String, val doc: SettingsFileDoc)

/**
 * 設定ファイルを置くフォルダ（アプリの領域の settings_files。<id>.json に SettingsFileJson の形で 1 つずつ）。Android に依存しない。
 * - 読むのは list の 1 回だけ（呼ぶ側が結果を覚える。SettingsLibrary）。1 つのファイルは 1 回だけ読み解く
 * - 書く・消すのは io に渡す（アプリでは画面のスレッドでない 1 本のスレッドで、渡した順に。テストではその場で）
 * - 形式 1 のファイルは、読んだときに形式 2 で書き直す（識別名は readStored が設定ファイル名から作る）
 * - 新しい id は、フォルダにある名前（読めないファイルも）と書いた名前を覚えておいて、そのどれとも違うものにする（フォルダを見に行かない）
 * - 書けなかったら（端末の空きがないなど）、書く所のスレッドで onWriteFailed を呼ぶ。この置き場所で初めて失敗したときの 1 回だけ
 *   （覚えている一覧は書いた内容のままなので、次に開くと前の内容に戻ることを知らせる）
 */
class SettingsFileDir(private val dir: File, private val io: (() -> Unit) -> Unit = { it() }) {

    /** 書けなかったときに 1 回だけ呼ぶ（アプリでは知らせを出す）。呼ぶ前に失敗していたら、渡したときに呼ぶ */
    var onWriteFailed: (() -> Unit)? = null
        set(v) {
            field = v
            if (v != null && failed.get() && told.compareAndSet(false, true)) v()
        }

    private val failed = AtomicBoolean(false)
    private val told = AtomicBoolean(false)

    private fun failedToWrite() {
        failed.set(true)
        val f = onWriteFailed ?: return
        if (told.compareAndSet(false, true)) f()
    }

    /** フォルダにある・書いた id（読めないファイルも入る）。初めて要るときにフォルダの名前だけを見る */
    private var ids: MutableSet<String>? = null

    private fun ids(): MutableSet<String> = ids ?: names().map { it.removeSuffix(EXT) }.toMutableSet().also { ids = it }

    private fun names(): List<String> = dir.list { _, n -> n.endsWith(EXT) }?.toList().orEmpty()

    /** 置いてある設定ファイル（名前の順 = 作った順）。読めないファイルは飛ばす */
    fun list(): List<StoredSettingsFile> {
        dir.mkdirs()
        val files = (dir.listFiles { f -> f.isFile && f.name.endsWith(EXT) } ?: emptyArray()).sortedBy { it.name }
        ids = files.map { it.name.removeSuffix(EXT) }.toMutableSet()
        return files.mapNotNull { f ->
            val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@mapNotNull null
            val r = SettingsFileJson.readStored(bytes) as? SettingsFileRead.Ok ?: return@mapNotNull null
            StoredSettingsFile(f.name.removeSuffix(EXT), r.doc).also { if (r.oldFormat) write(it) }
        }
    }

    /** 書く（書きかけで落ちても前のファイルが残るように、別の名前に書いてから置き換える） */
    fun write(f: StoredSettingsFile) {
        ids() += f.id
        val text = SettingsFileJson.write(f.doc)
        io {
            runCatching {
                dir.mkdirs()
                val tmp = File(dir, f.id + TMP)
                tmp.writeText(text)
                if (!tmp.renameTo(File(dir, f.id + EXT))) {
                    File(dir, f.id + EXT).writeText(text)
                    tmp.delete()
                }
            }.onFailure { failedToWrite() }
        }
    }

    fun delete(id: String) {
        ids() -= id
        io { val _ = runCatching { File(dir, id + EXT).delete() } }
    }

    /** 新しい id（f<作った時刻>。今までのどれとも違い、作った順に並ぶ） */
    fun newId(nowMs: Long): String {
        val taken = ids()
        var t = nowMs
        while ("f$t" in taken) t++
        return "f$t"
    }

    companion object {
        const val EXT = ".json"
        private const val TMP = ".tmp"
    }
}
