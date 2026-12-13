package io.github.eightbrows.navhud.source

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.AppFolder
import io.github.eightbrows.navhud.core.io.Favorite
import io.github.eightbrows.navhud.core.io.Favorites
import io.github.eightbrows.navhud.core.io.FavoritesJson
import io.github.eightbrows.navhud.core.io.FavoritesRead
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
import io.github.eightbrows.navhud.core.io.SessionZip
import io.github.eightbrows.navhud.core.io.StampMemo
import io.github.eightbrows.navhud.core.model.Fix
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
 * 軌跡と WP を選ぶ画面のファイルの読み書き: 選んだフォルダ（ACTION_OPEN_DOCUMENT_TREE）の一覧とスキャン、
 * プレビュー（サムネイル・WP の点）、お気に入りのフォルダ（コピーと favorites.json）。
 * プレビューは、メモリの覚え（StampMemo）→ アプリのキャッシュのフォルダ（cacheDir/picker の PickerCache）→ 読んで作る、の順。
 * どれも大きさ・更新日時が同じときだけ使う。一時ファイルは作らない（zip はコピー・展開せず、選んだファイルから直接読む）。
 * 利用者のフォルダに書くのはお気に入りのフォルダだけ。どれもブロッキングなので IO スレッドで呼ぶ
 */
class PickerFiles(context: Context) {

    private val app = context.applicationContext
    private val cr get() = app.contentResolver
    val cache = PickerCache(java.io.File(app.cacheDir, "picker"))

    /** フォルダが読めない（許可が切れた・消えた） */
    class FolderLostException(cause: Throwable? = null) : IOException("folder lost", cause)

    /** お気に入りのフォルダに、保存フォルダ（NavHUD）でないフォルダを選んだ。name は選んだフォルダの名前 */
    class NotAppFolderException(val name: String) : IOException("not $APP_DIR: $name")

    // ---- アプリの保存フォルダ（Documents/NavHUD）----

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
            val _ = runCatching { cr.delete(uri, null, null) }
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

    /** 1 つのファイルを見分ける（開くのは 1 回。読めない zip の目次などのときだけ、流し読みで開き直す） */
    private fun inspect(doc: FolderDoc, want: FileKind, zone: ZoneId): List<ScanItem> {
        val uri = doc.uri.toUri()
        return when (want) {
            FileKind.TRACK -> inspectTrack(doc, uri)
            // WP リスト: 大きすぎるものは開かない。中身全部（上限まで）を 1 回読み、zip でなければ数える
            FileKind.WAYPOINTS -> {
                if (doc.size > Tuning.PICKER_WP_MAX_BYTES) return emptyList()
                val bytes = stream(uri).use { FileAccess.readUpTo(it, Tuning.PICKER_WP_MAX_BYTES) }
                if (isZip(bytes)) emptyList() else FolderScan.waypoints(doc, bytes, zone)
            }
            FileKind.UNKNOWN -> emptyList()
        }
    }

    /**
     * 軌跡のフォルダのファイル: 好きな位置から読める形で 1 回開き、先頭で見分けて、zip なら同じまま目次と meta.json だけを読む。
     * 好きな位置から読めないファイル・目次の読めない zip は、流し読みで開き直す
     */
    private fun inspectTrack(doc: FolderDoc, uri: Uri): List<ScanItem> {
        runCatching {
            cr.openFileDescriptor(uri, "r")?.use { pfd ->
                FdAccess(pfd).use { a ->
                    val head = a.read(0, FileKinds.HEAD_BYTES)
                    if (isZip(head)) FolderScan.trackZip(doc, SessionZip.peek(a)) else FolderScan.trackCsv(doc, head)
                }
            }
        }.getOrNull()?.let { return it }
        val head = stream(uri).use { FileAccess.readUpTo(it, FileKinds.HEAD_BYTES) }
        return if (isZip(head)) FolderScan.trackZip(doc, stream(uri).use { SessionZip.peekStream(it) }) else FolderScan.trackCsv(doc, head)
    }

    private fun isZip(head: ByteArray) = SessionZip.isZip(head.copyOf(minOf(head.size, 4)))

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

    // ---- プレビュー ----

    private val previews = StampMemo<Any>()

    /**
     * 軌跡のサムネイル（覚え・キャッシュにあればそれ。なければ parse で読んで作り、置く）。parse が null（zip のセッションが分からない）なら null
     */
    fun trackThumb(uri: Uri, entry: String?, parse: () -> List<Fix>?): TrackThumb? =
        preview(uri, "thumb|$uri|${entry.orEmpty()}", TrackPreview::encode, TrackPreview::decode) { parse()?.let { TrackPreview.thumb(it) } }

    /** WP の点（覚え・キャッシュにあればそれ。なければ load で読んで、置く） */
    fun wpPoints(uri: Uri, load: () -> List<LatLon>): List<LatLon> =
        preview(uri, "wps|$uri", TrackPreview::encodePoints, TrackPreview::decodePoints, load)!!

    /**
     * プレビューの共通の形: 大きさ・更新日時（stamp）が同じなら、メモリの覚え → キャッシュのファイルの順に使う。なければ make で作って両方に置く。
     * stamp が分からないファイルは覚えずに毎回作る。キャッシュのファイルの id・stamp・中身の形は前の版と同じ
     */
    private inline fun <reified T : Any> preview(uri: Uri, id: String, encode: (T) -> String, decode: (String?) -> T?, make: () -> T?): T? {
        val st = stat(uri)
        val stamp = PickerCache.knownStamp(st.size, st.modifiedMs) ?: return make()
        (previews.get(id, stamp) as? T)?.let { return it }
        val v = decode(cache.get(id, stamp)) ?: make()?.also { cache.put(id, stamp, encode(it)) } ?: return null
        previews.put(id, stamp, v)
        return v
    }

    // ---- お気に入りのフォルダ ----

    /**
     * 選んだツリーから Favorites のフォルダを決める（なければ作る）: 選んだフォルダの名前が Favorites ならそのまま、
     * 選んだフォルダは保存フォルダ（NavHUD）でなければならない（許可を NavHUD だけにするため）。中の Favorites を見つけ（なければ作り）、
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

    /** お気に入りのフォルダの中のファイル 1 つ（場所・大きさ・更新日時） */
    data class FavFile(val uri: Uri, val size: Long, val modifiedMs: Long)

    /**
     * お気に入りのフォルダの中（名前 → ファイル）。1 回の操作（開く・入れる・外す）で 1 回だけ問い合わせ（favoritesDir）、
     * そのあとのコピー・書き込み・削除はこの中を直す（もう一度問い合わせない）
     */
    class FavDir internal constructor(val tree: Uri, val favId: String, val files: MutableMap<String, FavFile>) {
        /** 名前 → 場所の文字（お気に入りの行に出す） */
        fun uriOf(name: String): String? = files[name]?.uri?.toString()
    }

    /** お気に入りのフォルダの中を問い合わせる。読めなければ FolderLostException */
    fun favoritesDir(tree: Uri, favId: String): FavDir {
        if (!hasPermission(tree, write = false)) throw FolderLostException()
        val files = children(tree, favId).filter { !it.doc.isDir }
            .associateTo(LinkedHashMap()) { it.doc.name to FavFile(it.doc.uri.toUri(), it.doc.size, it.doc.modifiedMs) }
        return FavDir(tree, favId, files)
    }

    /** 前に読んだ favorites.json（場所ごと。大きさ・更新日時が同じなら読み直さない） */
    private val favJson = StampMemo<Pair<FavoritesRead, String>>(max = 4)

    /** favorites.json を読む（なければ空の一覧。中身が読めなければ Error） */
    fun readFavorites(dir: FavDir): Pair<FavoritesRead, String?> {
        val f = dir.files[FavoritesJson.FILE_NAME] ?: return FavoritesRead.Ok(emptyList()) to null
        val key = f.uri.toString()
        val stamp = PickerCache.knownStamp(f.size.takeIf { it >= 0 }, f.modifiedMs.takeIf { it > 0 })
        favJson.get(key, stamp)?.let { return it }
        val text = stream(f.uri).use { String(FileAccess.readUpTo(it, 4 * 1024 * 1024), Charsets.UTF_8) }
        return (FavoritesJson.read(text) to text).also { favJson.put(key, stamp, it) }
    }

    /** favorites.json を書く（なければ作る）。書いた文字を返す */
    fun writeFavorites(dir: FavDir, list: List<Favorite>): String {
        val text = FavoritesJson.write(list)
        val bytes = text.toByteArray(Charsets.UTF_8)
        val uri = dir.files[FavoritesJson.FILE_NAME]?.uri
            ?: DocumentsContract.createDocument(cr, docUri(dir.tree, dir.favId), BINARY_MIME, FavoritesJson.FILE_NAME)
            ?: throw IOException("cannot create")
        favJson.remove(uri.toString())
        cr.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("cannot write")
        // 更新日時は分からないので -1（次に問い合わせたときに読み直す）
        dir.files[FavoritesJson.FILE_NAME] = FavFile(inTree(dir, uri), bytes.size.toLong(), -1)
        return text
    }

    /**
     * ファイルをお気に入りのフォルダにコピーする（同じ名前・大きさ・中身のものがあれば使い回す。名前が同じで中身が違えば番号を付ける。
     * Favorites.planCopy）。フォルダの中の名前を返す。元のファイルは動かさない・変えない
     */
    fun copyIn(dir: FavDir, src: Uri): String {
        val st = stat(src)
        val name = st.name ?: src.lastPathSegment?.substringAfterLast('/') ?: "file"
        // 元の大きさ（分からないプロバイダなら読んで数える）と中身のハッシュ（要るときだけ計算する）
        val srcSize = st.size ?: readAll(src)
        val srcHash by lazy { sha256(src) }
        val plan = Favorites.planCopy(
            name, srcSize,
            sizeOf = { dir.files[it]?.size },
            sameContent = { n -> dir.files[n]?.uri?.let { sha256(it) } == srcHash },
        )
        if (plan is Favorites.CopyPlan.Reuse) return plan.name
        val made = DocumentsContract.createDocument(cr, docUri(dir.tree, dir.favId), BINARY_MIME, plan.name) ?: throw IOException("cannot create")
        try {
            stream(src).use { input -> (cr.openOutputStream(made, "w") ?: throw IOException("cannot write")).use { input.copyTo(it) } }
        } catch (e: Exception) {
            val _ = runCatching { DocumentsContract.deleteDocument(cr, made) }
            throw e
        }
        // プロバイダが名前を変えたときは、その名前を使う
        val madeName = stat(made).name ?: plan.name
        dir.files[madeName] = FavFile(inTree(dir, made), srcSize, -1)
        return madeName
    }

    /** お気に入りのフォルダのファイルを消す（ないものは飛ばす）。消せた名前を返す */
    fun deleteFavoriteFiles(dir: FavDir, names: Collection<String>): List<String> =
        names.filter { n -> dir.files[n]?.uri?.let { runCatching { DocumentsContract.deleteDocument(cr, it) }.getOrDefault(false) } == true }
            .onEach { dir.files.remove(it) }

    /** 作ったファイルの場所を、問い合わせの結果と同じ形（ツリーを通す形）にする */
    private fun inTree(dir: FavDir, made: Uri): Uri =
        runCatching { docUri(dir.tree, DocumentsContract.getDocumentId(made)) }.getOrDefault(made)

    /** 中身を全部読む（バイト数を返す。md があれば中身のハッシュも計算する） */
    private fun readAll(uri: Uri, md: MessageDigest? = null): Long = stream(uri).use { s ->
        var n = 0L
        val b = ByteArray(64 * 1024)
        while (true) {
            val r = s.read(b)
            if (r < 0) break
            md?.update(b, 0, r)
            n += r
        }
        n
    }

    private fun sha256(uri: Uri): String = MessageDigest.getInstance("SHA-256").also { readAll(uri, it) }.digest().toHex()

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

        /** 保存フォルダを先に作れたとき、選ぶ画面で開く場所（Documents/NavHUD） */
        val APP_DIR_URI: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/$APP_DIR")
    }
}
