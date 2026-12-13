package io.github.eightbrows.navhud.source

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.LastFileMemory
import io.github.eightbrows.navhud.core.io.RecentFile
import io.github.eightbrows.navhud.core.io.RecentFiles
import java.io.InputStream

/**
 * 選んだファイルの覚え（軌跡と WP で共通）: 前回のファイル（次の起動で開く）・最近のファイル・読み書きの権限の永続化・表示名。
 * 保存の名前（prefsName・uriKey・entryKey・recentKey）は前の版の覚えを読めるように変えない。entryKey は zip のセッションを覚えるときだけ
 */
abstract class DocumentMemory(context: Context, prefsName: String, uriKey: String, recentKey: String, entryKey: String? = null) {

    protected val appContext: Context = context.applicationContext
    protected val prefs: SharedPreferences = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    protected val memory = LastFileMemory(PrefsKeyValueStore(prefs), uriKey, entryKey)
    private val recentFiles = RecentFiles(PrefsKeyValueStore(prefs), recentKey)

    /** 前回のファイル。なければ null */
    val savedUri: Uri? get() = memory.uri?.let(Uri::parse)

    /** 読み取り（書き出したファイルなら書き込みも）の権限を永続化して、前回のファイルとして覚える */
    fun remember(uri: Uri, writable: Boolean = false) {
        // 永続化できないプロバイダでも、今回の起動中は読めるので覚えておく
        FileAccess.take(appContext, uri, writable)
        memory.remember(uri.toString())
    }

    /**
     * 前回のファイルを忘れる（読めなかったとき・クリアしたとき）。次の起動では自動で開かない。
     * 忘れたファイル（URI の文字）を返す。権限は呼び出し側が、まだ使っているか確かめてから返す
     */
    fun forget(): String? {
        val uri = memory.uri
        memory.forget()
        return uri
    }

    /** 最近のファイル（新しい順） */
    val recent: List<RecentFile> get() = recentFiles.list()

    /** 開いた結果を最近のファイルに反映する（RecentFiles.recordOpen）。履歴から外れたファイル（URI の文字）を返す */
    fun recordRecent(file: RecentFile, error: Throwable?): List<String> = recentFiles.recordOpen(file, error)

    /** 最近のファイルから消す（✕。zip はファイルとセッション） */
    fun removeRecent(uri: String, entry: String? = null): Boolean = recentFiles.remove(uri, entry) != null

    /** 最近のファイルの行の中身を直す */
    fun updateRecent(file: RecentFile) = recentFiles.update(file)

    /** 使っているファイル（最近のファイルと前回のファイル）。権限を返すか決めるのに使う */
    fun inUse(): Set<String> = recent.map { it.uri }.toSet() + listOfNotNull(memory.uri)

    /** 開けなければ例外 */
    protected fun stream(uri: Uri): InputStream =
        appContext.contentResolver.openInputStream(uri) ?: error(AppLanguage.localized(appContext).getString(R.string.err_file_open))

    protected fun displayName(uri: Uri): String = FileAccess.displayName(appContext, uri)
}
