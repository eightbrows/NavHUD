package io.github.eightbrows.navhud.source

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import java.io.InputStream

/** 選んだファイル（URI）の読み書きの権限と、開けるかどうか */
object FileAccess {

    /** ファイルを選ぶ画面で最初に開く場所（Download フォルダ） */
    val DOWNLOADS_URI: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")

    /** 永続化した読み取り・書き込みの権限を返す（持っていなければ何もしない） */
    fun release(context: Context, uri: String) {
        val u = uri.toUri()
        for (flag in listOf(Intent.FLAG_GRANT_READ_URI_PERMISSION, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) {
            try {
                context.applicationContext.contentResolver.releasePersistableUriPermission(u, flag)
            } catch (_: SecurityException) {
            }
        }
    }

    /** 読み取り（writable なら書き込みも）の権限を永続化する。永続化できないプロバイダなら何もしない */
    fun take(context: Context, uri: Uri, writable: Boolean = false) {
        for (flag in listOfNotNull(Intent.FLAG_GRANT_READ_URI_PERMISSION, Intent.FLAG_GRANT_WRITE_URI_PERMISSION.takeIf { writable })) {
            try {
                context.applicationContext.contentResolver.takePersistableUriPermission(uri, flag)
            } catch (_: SecurityException) {
            }
        }
    }

    /** 今そのファイルを開けるか（消えた・権限がなくなったなら false）。ブロッキングなので IO スレッドで呼ぶ */
    fun canOpen(context: Context, uri: String): Boolean = runCatching {
        context.applicationContext.contentResolver.openAssetFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /** ファイルの表示名（分からなければ URI の最後の部分） */
    fun displayName(context: Context, uri: Uri): String =
        context.applicationContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: uri.toString()

    /** 先頭の max バイトまで（短いファイルはその長さ） */
    fun readUpTo(input: InputStream, max: Int): ByteArray {
        val buf = ByteArray(max)
        var n = 0
        while (n < max) {
            val r = input.read(buf, n, max - n)
            if (r < 0) break
            n += r
        }
        return buf.copyOf(n)
    }
}
