package io.github.eightbrows.navhud.source

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.content.ContentValues
import android.os.Build
import io.github.eightbrows.navhud.core.io.AppFolder
import androidx.core.net.toUri
import androidx.core.content.edit
import io.github.eightbrows.navhud.core.io.FavoriteKey
import io.github.eightbrows.navhud.core.io.Favorites
import io.github.eightbrows.navhud.core.io.FavoritesJson
import io.github.eightbrows.navhud.core.io.FavoritesRead
import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.FileKind
import io.github.eightbrows.navhud.core.io.FileKinds
import io.github.eightbrows.navhud.core.io.FolderDoc
import io.github.eightbrows.navhud.core.io.FolderRole
import io.github.eightbrows.navhud.core.io.FolderScan
import io.github.eightbrows.navhud.core.io.FolderScanResult
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.io.PickerCache
import io.github.eightbrows.navhud.core.io.PickerCache.Companion.toHex
import io.github.eightbrows.navhud.core.io.RandomAccessBytes
import io.github.eightbrows.navhud.core.io.ScanItem
import io.github.eightbrows.navhud.core.io.SessionPeek
import io.github.eightbrows.navhud.core.io.SessionZip
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.view.TrackPreview
import io.github.eightbrows.navhud.core.view.TrackThumb
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.ZoneId

/**
 * 軌跡と WP を選ぶ画面のファイルの読み書き（20261209-D07）: 選んだフォルダ（ACTION_OPEN_DOCUMENT_TREE）の一覧とスキャン、
 * プレビューのサムネイル、お気に入りのフォルダ（コピーと favorites.json）。キャッシュはアプリのキャッシュのフォルダ（cacheDir/picker）。
 * 一時ファイルは作らない（zip はコピー・展開せず、選んだファイルから直接読む）。利用者のフォルダに書くのはお気に入りのフォルダだけ。
 * どれもブロッキングなので IO スレッドで呼ぶ
 */
class PickerFiles(context: Context) {

    private val app = context.applicationContext
    private val cr get() = app.contentResolver
    val cache = PickerCache(java.io.File(app.cacheDir, "picker"))

    /** フォルダが読めない（許可が切れた・消えた） */
    class FolderLostException(cause: Throwable? = null) : IOException("folder lost", cause)

    /** お気に入りのフォルダに、保存フォルダ（NavHUD）でないフォルダを選んだ（20261210-D01）。name は選んだフォルダの名前 */
    class NotAppFolderException(val name: String) : IOException("not $APP_DIR: $name")

    // ---- アプリの保存フォルダ（20261210-D01。Documents/NavHUD）----

    /**
     * 保存フォルダ Documents/NavHUD を先に作る（MediaStore。Android 11（API 30）から。共有の領域の Documents に、アプリがファイルを足せる）。
     * 中に一時のファイルを作って（フォルダもできる）すぐ消す。もうあれば何もできないことはない（同じく作って消す）。
     * 作れた（またはもうある）なら true。Android 10 以下・失敗は false（選ぶ画面の「新しいフォルダ」で作ってもらう）
     */
    fun ensureAppDir(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "navhud-folder.tmp")
                put(MediaStore.MediaColumns.MIME_TYPE, BINARY_MIME)
                put(MediaStore.MediaColumns.RELATIVE_PATH, AppFolder.RELATIVE_PATH)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = cr.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return false
            runCatching { cr.delete(uri, null, null) }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 前のツリー（oldTree）を通して覚えている保存フォルダの中のファイルの URI を、NavHUD のツリーを通す形に書き換える
     * （前回のファイル・履歴・組・元のファイルの組の覚え。SharedPreferences "replay"・"waypoints" の文字の値。AppFolder.rewrite）
     */
    fun rewriteStoredUris(oldTree: String, newTree: String) {
        for (name in listOf("replay", "waypoints")) {
            val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            val changed = prefs.all.mapNotNull { (k, v) ->
                (v as? String)?.let { AppFolder.rewrite(it, oldTree, newTree) }?.takeIf { it != v }?.let { k to it }
            }
            if (changed.isNotEmpty()) prefs.edit(commit = true) { changed.forEach { (k, v) -> putString(k, v) } }
        }
    }

    // ---- ファイルの情報 ----

    /** 大きさと更新日時（分からなければ null） */
    data class Stat(val name: String?, val size: Long?, val modifiedMs: Long?)

    fun stat(uri: Uri): Stat = runCatching {
        cr.query(uri, null, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            fun col(n: String) = c.getColumnIndex(n).takeIf { it >= 0 && !c.isNull(it) }
            Stat(
                col(OpenableColumns.DISPLAY_NAME)?.let(c::getString),
                col(OpenableColumns.SIZE)?.let(c::getLong),
                col(Document.COLUMN_LAST_MODIFIED)?.let(c::getLong)?.takeIf { it > 0 },
            )
        }
    }.getOrNull() ?: Stat(null, null, null)

    private fun stream(uri: Uri): InputStream = cr.openInputStream(uri) ?: throw IOException("cannot open")

    // ---- フォルダ ----

    /** ツリーの持っている許可（読み取り。書くなら書き込みも）があるか */
    fun hasPermission(tree: Uri, write: Boolean): Boolean =
        cr.persistedUriPermissions.any { it.uri == tree && it.isReadPermission && (!write || it.isWritePermission) }

    fun takePermission(tree: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        try {
            cr.takePersistableUriPermission(tree, flags)
        } catch (_: SecurityException) {
        }
    }

    fun releasePermission(tree: Uri) {
        for (f in listOf(Intent.FLAG_GRANT_READ_URI_PERMISSION, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) {
            try {
                cr.releasePersistableUriPermission(tree, f)
            } catch (_: SecurityException) {
            }
        }
    }

    private fun docUri(tree: Uri, docId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)

    /** ツリーのいちばん上のフォルダの名前 */
    fun folderName(tree: Uri): String = folderName(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun folderName(tree: Uri, docId: String): String =
        stat(docUri(tree, docId)).name ?: docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { docId }

    /** 中のもの（下の階層は見ない）。読めなければ FolderLostException */
    private data class Child(val docId: String, val doc: FolderDoc)

    private fun children(tree: Uri, parentDocId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val cols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        val cursor = try {
            cr.query(uri, cols, null, null, null)
        } catch (e: Exception) {
            throw FolderLostException(e)
        } ?: throw FolderLostException()
        return cursor.use { c ->
            val out = ArrayList<Child>()
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val dir = c.getString(2) == Document.MIME_TYPE_DIR
                out += Child(id, FolderDoc(docUri(tree, id).toString(), name, if (c.isNull(3)) -1 else c.getLong(3), if (c.isNull(4)) 0 else c.getLong(4), dir))
            }
            out
        }
    }

    private fun scanId(role: FolderRole, tree: String) = "scan|${role.name}|$tree"

    /** 前回のスキャンの結果（キャッシュ。なければ null） */
    fun cachedScan(role: FolderRole, tree: String): FolderScanResult? =
        FolderScan.decode(cache.get(scanId(role, tree), SCAN_STAMP))?.takeIf { it.folder == tree }

    /**
     * スキャンする（フォルダの中だけ）。前回の結果のファイル（大きさ・更新日時が同じ）は読み直さない。結果はキャッシュに置く。
     * @throws FolderLostException フォルダが読めない
     */
    fun scan(role: FolderRole, tree: String, zone: ZoneId): FolderScanResult {
        val t = tree.toUri()
        if (!hasPermission(t, write = false)) throw FolderLostException()
        val rootId = try {
            DocumentsContract.getTreeDocumentId(t)
        } catch (e: IllegalArgumentException) {
            throw FolderLostException(e)
        }
        val docs = children(t, rootId).map { it.doc }
        val want = if (role == FolderRole.WP) FileKind.WAYPOINTS else FileKind.TRACK
        val result = FolderScan.scan(tree, folderName(t, rootId), docs, want, cachedScan(role, tree), System.currentTimeMillis()) { doc ->
            runCatching { inspect(doc, want, zone) }.getOrDefault(emptyList())
        }
        cache.put(scanId(role, tree), SCAN_STAMP, FolderScan.encode(result))
        return result
    }

    private fun inspect(doc: FolderDoc, want: FileKind, zone: ZoneId): List<ScanItem> {
        val uri = doc.uri.toUri()
        val head = stream(uri).use { readUpTo(it, FileKinds.HEAD_BYTES) }
        val zip = SessionZip.isZip(head.copyOf(minOf(head.size, 4)))
        return when (want) {
            FileKind.TRACK -> if (zip) FolderScan.trackZip(doc, peekZip(uri)) else FolderScan.trackCsv(doc, head)
            FileKind.WAYPOINTS -> when {
                zip -> emptyList()
                doc.size > Tuning.PICKER_WP_MAX_BYTES -> emptyList()
                else -> FolderScan.waypoints(doc, stream(uri).use { readUpTo(it, Tuning.PICKER_WP_MAX_BYTES) }, zone)
            }
            FileKind.UNKNOWN -> emptyList()
        }
    }

    /** zip のセッション（目次と meta.json だけを読む。目次の読めない zip・好きな位置から読めないファイルは流し読み） */
    private fun peekZip(uri: Uri): List<SessionPeek> {
        val viaIndex = runCatching {
            cr.openFileDescriptor(uri, "r")?.use { pfd -> FdAccess(pfd).use { SessionZip.peek(it) } }
        }.getOrNull()
        return viaIndex ?: stream(uri).use { SessionZip.peekStream(it) }
    }

    private class FdAccess(pfd: ParcelFileDescriptor) : RandomAccessBytes, Closeable {
        private val input = FileInputStream(pfd.fileDescriptor)
        private val ch = input.channel
        override val size: Long = pfd.statSize.takeIf { it >= 0 } ?: throw IOException("not seekable")
        override fun read(pos: Long, len: Int): ByteArray {
            val buf = ByteBuffer.allocate(len)
            var p = pos
            while (buf.hasRemaining()) {
                val r = ch.read(buf, p)
                if (r < 0) break
                p += r
            }
            return buf.array().copyOf(buf.position())
        }
        override fun close() = input.close()
    }

    // ---- プレビューのサムネイル ----

    /**
     * 軌跡のサムネイル（キャッシュにあればそれ。なければ parse で読んで作り、置く）。parse が null（zip のセッションが分からない）なら null
     */
    fun trackThumb(uri: Uri, entry: String?, parse: () -> List<io.github.eightbrows.navhud.core.model.Fix>?): TrackThumb? {
        val st = stat(uri)
        val id = "thumb|$uri|${entry.orEmpty()}"
        val stamp = PickerCache.stamp(st.size, st.modifiedMs)
        val cacheable = st.size != null || st.modifiedMs != null
        if (cacheable) TrackPreview.decode(cache.get(id, stamp))?.let { return it }
        val fixes = parse() ?: return null
        val t = TrackPreview.thumb(fixes)
        if (cacheable) cache.put(id, stamp, TrackPreview.encode(t))
        return t
    }

    /** WP の点（キャッシュにあればそれ。なければ load で読んで、置く） */
    fun wpPoints(uri: Uri, load: () -> List<LatLon>): List<LatLon> {
        val st = stat(uri)
        val id = "wps|$uri"
        val stamp = PickerCache.stamp(st.size, st.modifiedMs)
        val cacheable = st.size != null || st.modifiedMs != null
        if (cacheable) TrackPreview.decodePoints(cache.get(id, stamp))?.let { return it }
        val pts = load()
        if (cacheable) cache.put(id, stamp, TrackPreview.encodePoints(pts))
        return pts
    }

    // ---- お気に入りのフォルダ ----

    /**
     * 選んだツリーから Favorites のフォルダを決める（なければ作る）: 選んだフォルダの名前が Favorites ならそのまま、
     * 20261210-D01 から、選んだフォルダは保存フォルダ（NavHUD）でなければならない（許可を NavHUD だけにするため）。中の Favorites を見つけ（なければ作り）、
     * その文書の id を返す
     * @throws FolderLostException 読めない・作れない
     * @throws NotAppFolderException NavHUD でないフォルダを選んだ
     */
    fun resolveFavorites(tree: Uri): String {
        val rootId = try {
            DocumentsContract.getTreeDocumentId(tree)
        } catch (e: IllegalArgumentException) {
            throw FolderLostException(e)
        }
        val rootName = folderName(tree, rootId)
        if (!AppFolder.isAppFolderName(rootName)) throw NotAppFolderException(rootName)
        return childDir(tree, rootId, FAVORITES_DIR)
    }

    private fun childDir(tree: Uri, parentId: String, name: String): String {
        children(tree, parentId).firstOrNull { it.doc.isDir && it.doc.name == name }?.let { return it.docId }
        val made = try {
            DocumentsContract.createDocument(cr, docUri(tree, parentId), Document.MIME_TYPE_DIR, name)
        } catch (e: Exception) {
            throw FolderLostException(e)
        } ?: throw FolderLostException()
        return DocumentsContract.getDocumentId(made)
    }

    /** お気に入りのフォルダの中のファイル（名前 → 場所と大きさ）。読めなければ FolderLostException */
    fun favoriteFiles(tree: Uri, favId: String): Map<String, Pair<Uri, Long>> {
        if (!hasPermission(tree, write = false)) throw FolderLostException()
        return children(tree, favId).filter { !it.doc.isDir }.associate { it.doc.name to (it.doc.uri.toUri() to it.doc.size) }
    }

    /** favorites.json を読む（なければ空の一覧。中身が読めなければ Error） */
    fun readFavorites(tree: Uri, favId: String): Pair<FavoritesRead, String?> {
        val f = favoriteFiles(tree, favId)[FavoritesJson.FILE_NAME] ?: return FavoritesRead.Ok(emptyList()) to null
        val text = stream(f.first).use { String(readUpTo(it, 4 * 1024 * 1024), Charsets.UTF_8) }
        return FavoritesJson.read(text) to text
    }

    /** favorites.json を書く（なければ作る）。書いた文字を返す */
    fun writeFavorites(tree: Uri, favId: String, list: List<Favorite>): String {
        val text = FavoritesJson.write(list)
        val uri = favoriteFiles(tree, favId)[FavoritesJson.FILE_NAME]?.first
            ?: DocumentsContract.createDocument(cr, docUri(tree, favId), BINARY_MIME, FavoritesJson.FILE_NAME)
            ?: throw IOException("cannot create")
        cr.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: throw IOException("cannot write")
        return text
    }

    /**
     * ファイルをお気に入りのフォルダにコピーする（同じ名前・大きさ・中身のものがあれば使い回す。名前が同じで中身が違えば番号を付ける。
     * Favorites.planCopy）。フォルダの中の名前を返す。元のファイルは動かさない・変えない
     */
    fun copyIn(tree: Uri, favId: String, src: Uri): String {
        val name = stat(src).name ?: src.lastPathSegment?.substringAfterLast('/') ?: "file"
        val files = favoriteFiles(tree, favId)
        // 元の大きさ（分からないプロバイダなら読んで数える）と中身のハッシュ（要るときだけ計算する）
        val srcSize = stat(src).size ?: stream(src).use { s -> var n = 0L; val b = ByteArray(64 * 1024); while (true) { val r = s.read(b); if (r < 0) break; n += r }; n }
        val srcHash by lazy { sha256(src) }
        val plan = Favorites.planCopy(name, srcSize, sizeOf = { files[it]?.second }, sameContent = { n -> files[n]?.first?.let { sha256(it) } == srcHash })
        if (plan is Favorites.CopyPlan.Reuse) return plan.name
        val made = DocumentsContract.createDocument(cr, docUri(tree, favId), BINARY_MIME, plan.name) ?: throw IOException("cannot create")
        try {
            stream(src).use { input -> (cr.openOutputStream(made, "w") ?: throw IOException("cannot write")).use { input.copyTo(it) } }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(cr, made) }
            throw e
        }
        // プロバイダが名前を変えたときは、その名前を使う
        return stat(made).name ?: plan.name
    }

    /** お気に入りのフォルダのファイルを消す（ないものは飛ばす）。消せた名前を返す */
    fun deleteFavoriteFiles(tree: Uri, favId: String, names: Collection<String>): List<String> {
        val files = favoriteFiles(tree, favId)
        return names.filter { n -> files[n]?.first?.let { runCatching { DocumentsContract.deleteDocument(cr, it) }.getOrDefault(false) } == true }
    }

    /** 組のファイルの場所（どちらかが見つからなければ null） */
    fun favoriteUris(files: Map<String, Pair<Uri, Long>>, key: FavoriteKey): Pair<Uri, Uri?>? {
        val t = files[key.track]?.first ?: return null
        if (key.wp == null) return t to null
        return t to (files[key.wp]?.first ?: return null)
    }

    private fun sha256(uri: Uri): String = stream(uri).use { s ->
        val md = MessageDigest.getInstance("SHA-256")
        val b = ByteArray(64 * 1024)
        while (true) {
            val r = s.read(b)
            if (r < 0) break
            md.update(b, 0, r)
        }
        md.digest().toHex()
    }

    private fun readUpTo(input: InputStream, max: Int): ByteArray {
        val buf = ByteArray(max)
        var n = 0
        while (n < max) {
            val r = input.read(buf, n, max - n)
            if (r < 0) break
            n += r
        }
        return buf.copyOf(n)
    }

    companion object {
        /** スキャンの結果のキャッシュの鍵（結果の中にスキャンした日時がある） */
        private const val SCAN_STAMP = "scan1"

        /** 保存フォルダとお気に入りのフォルダの名前（表示の言語によらず英語。AppFolder） */
        const val APP_DIR = AppFolder.NAME
        const val FAVORITES_DIR = AppFolder.FAVORITES

        /** 書くファイルの種類（プロバイダが拡張子を足さないように） */
        private const val BINARY_MIME = "application/octet-stream"

        /** 保存フォルダを先に作れなかったとき、選ぶ画面で開く場所（Documents。「新しいフォルダ」で NavHUD を作ってもらう） */
        val DOCUMENTS_URI: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

        /** 保存フォルダを先に作れたとき、選ぶ画面で開く場所（Documents/NavHUD。20261210-D01） */
        val APP_DIR_URI: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/$APP_DIR")
        val DOWNLOADS_URI: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
    }
}
