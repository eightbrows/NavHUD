package io.github.eightbrows.navhud.source

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import io.github.eightbrows.navhud.core.io.AppFolder
import io.github.eightbrows.navhud.core.io.RecordCsv
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/** 保存した記録のファイル（uri と、表示の名前） */
data class SavedRecord(val uri: Uri, val name: String)

/**
 * 軌跡の記録のファイルを書く（20261216-D04。形は core の RecordCsv、決まりは core の TrackRecording）。
 * 最初の点を書くときにファイルを作り（点がないまま止めたらファイルはできない）、1 点ごとに 1 行を書き足す
 * （書くたびに端末に渡すので、途中でアプリが落ちてもそこまで残る）。閉じるまで同じファイルを開いたままにする。
 *
 * 置き場所は保存フォルダ Documents/NavHUD:
 * - Android 11（API 30）から: MediaStore で作る（権限は要らない。アプリが作ったファイルなので、そのまま読める）
 * - Android 10 以下: 権限なしでは Documents に書けないので、アプリの領域の Documents/NavHUD（getExternalFilesDir）に書く
 *
 * 書くのは画面のスレッドから（1 秒に 1 行ほどの小さな書き込み。閉じるときに止めて保存するのを、その場で済ませるため）
 */
class TrackRecordFile(context: Context) {

    private val app = context.applicationContext
    private var out: OutputStream? = null
    private var uri: Uri? = null

    /**
     * 1 点の行を書き足す（ファイルがなければ name で作って見出しを書く）。書けなければ IOException。
     * このときファイルを作ったなら、その uri と名前を返す（ほかは null）
     */
    fun append(name: String, line: String): SavedRecord? {
        val created = out == null
        val o = out ?: open(name)
        o.write((line + "\n").toByteArray(Charsets.UTF_8))
        o.flush()
        return if (created) uri?.let { SavedRecord(it, FileAccess.displayName(app, it)) } else null
    }

    /** 閉じる。ファイルを作っていれば、その uri と名前 */
    fun close(): SavedRecord? {
        val u = uri
        val _ = runCatching { out?.close() }
        out = null
        uri = null
        return u?.let { SavedRecord(it, FileAccess.displayName(app, it)) }
    }

    private fun open(name: String): OutputStream {
        val (u, o) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) mediaStore(name) else appDir(name)
        uri = u
        out = o
        o.write((RecordCsv.HEADER + "\n").toByteArray(Charsets.UTF_8))
        o.flush()
        return o
    }

    // 開いた OutputStream は記録の間ずっと使い、close() で閉じる（lint の Recycle は、ここで閉じないことを指す）
    @SuppressLint("Recycle")
    @RequiresApi(Build.VERSION_CODES.R)
    private fun mediaStore(name: String): Pair<Uri, OutputStream> {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
            put(MediaStore.MediaColumns.RELATIVE_PATH, AppFolder.RELATIVE_PATH)
        }
        val cr = app.contentResolver
        val u = cr.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: throw IOException("cannot create $name")
        val o = try {
            cr.openOutputStream(u, "w") ?: throw IOException("cannot open $name")
        } catch (e: Exception) {
            val _ = runCatching { cr.delete(u, null, null) }
            throw e as? IOException ?: IOException(e)
        }
        return u to o
    }

    private fun appDir(name: String): Pair<Uri, OutputStream> {
        val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: app.filesDir, AppFolder.NAME)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create $dir")
        val f = File(dir, name)
        return Uri.fromFile(f) to FileOutputStream(f, true)
    }

    private companion object {
        const val MIME = "text/csv"
    }
}
