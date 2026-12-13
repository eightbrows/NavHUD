package io.github.eightbrows.navhud.ui

import android.app.Application
import android.content.Context
import io.github.eightbrows.navhud.core.settings.SettingsLibrary
import io.github.eightbrows.navhud.source.SettingsFileStore
import io.github.eightbrows.navhud.source.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

/** 起動のときに読んでおいたもの: 設定の保存・設定ファイルの置き場所・設定ファイルの一覧（読んだ結果を覚えている） */
class StartupData(val settingsStore: SettingsStore, val fileStore: SettingsFileStore, val library: SettingsLibrary)

/**
 * 起動のときの読み込み（アプリの中で 1 回）: 保存（SharedPreferences の settings・replay・waypoints）と設定ファイルを、画面のスレッドでない所で読む。
 * 画面（MainActivity）は、読み終わるまで最初の絵を出さない（端末の起動の絵のまま）。画面を作り直したときは、読んだものをそのまま使う
 */
object AppStartup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Deferred<StartupData>? = null

    /** 読み始める（読み始めていれば、その続き） */
    @Synchronized
    fun begin(app: Application): Deferred<StartupData> = job ?: scope.async { load(app) }.also { job = it }

    /** 読んだもの（読み終わっていなければ待つ。ふつうは読み終わってから呼ぶ） */
    fun get(app: Application): StartupData = begin(app).let { d -> runBlocking { d.await() } }

    private fun load(app: Application): StartupData {
        // 保存のファイルを読んでおく（あとで画面のスレッドから読むときに待たない）
        for (name in listOf(SettingsStore.PREFS, "replay", "waypoints")) app.getSharedPreferences(name, Context.MODE_PRIVATE).all
        val store = SettingsStore(app)
        val fileStore = SettingsFileStore(app, store)
        val library = SettingsLibrary(fileStore).also { it.load() }
        return StartupData(store, fileStore, library)
    }
}
