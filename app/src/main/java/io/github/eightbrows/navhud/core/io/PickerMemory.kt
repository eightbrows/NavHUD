package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.view.PreviewShow

/** 軌跡と WP を選ぶ画面のタブ（20261209-D07） */
enum class PickerTab { FAVORITES, TRACKS, WPS }

/** 軌跡・WP のタブの中の一覧の出どころ（20261209-D07）: 選んだフォルダか、履歴か */
enum class PickerSource { FOLDER, HISTORY }

/** フォルダの役目（20261209-D07）: 軌跡のフォルダ・WP のフォルダ・お気に入りのフォルダ */
enum class FolderRole { TRACK, WP, FAVORITES }

/**
 * 軌跡と WP を選ぶ画面の覚え（20261209-D07）: 前回のタブ（初めは軌跡）、軌跡・WP のタブのフォルダ / 履歴（タブごと。初めはフォルダ）、
 * 選んだフォルダ（ツリーの URI の文字）。お気に入りのフォルダは、ツリーと、その中の Favorites のフォルダ（文書の id）。
 * WP のフォルダを選んでいなければ、軌跡のフォルダを使う。Android に依存しない
 */
class PickerMemory(private val kv: KeyValueStore) {

    var tab: PickerTab
        get() = kv.get(K_TAB)?.let { v -> PickerTab.entries.firstOrNull { it.name == v } } ?: PickerTab.TRACKS
        set(v) = kv.put(K_TAB, v.name)

    fun source(tab: PickerTab): PickerSource =
        kv.get(K_SOURCE + tab.name)?.let { v -> PickerSource.entries.firstOrNull { it.name == v } } ?: PickerSource.FOLDER

    fun setSource(tab: PickerTab, s: PickerSource) = kv.put(K_SOURCE + tab.name, s.name)

    /** 自分で選んだフォルダ（WP は選んでいなければ null） */
    fun chosenFolder(role: FolderRole): String? = kv.get(K_FOLDER + role.name)

    /** 使うフォルダ（WP は選んでいなければ軌跡のフォルダ） */
    fun folder(role: FolderRole): String? = chosenFolder(role) ?: if (role == FolderRole.WP) chosenFolder(FolderRole.TRACK) else null

    fun setFolder(role: FolderRole, tree: String?) {
        if (tree == null) kv.remove(K_FOLDER + role.name) else kv.put(K_FOLDER + role.name, tree)
    }

    /** お気に入りのフォルダ（Favorites）の文書の id（ツリーは folder(FAVORITES)） */
    var favoritesDocId: String?
        get() = kv.get(K_FAV_DOC)
        set(v) = if (v == null) kv.remove(K_FAV_DOC) else kv.put(K_FAV_DOC, v)

    /** 前に読んだ favorites.json（フォルダが読めなくなったとき、行を薄く出すため） */
    var lastFavorites: String?
        get() = kv.get(K_FAV_LAST)
        set(v) = if (v == null) kv.remove(K_FAV_LAST) else kv.put(K_FAV_LAST, v)

    /**
     * 保存フォルダ（NavHUD）として選んだツリー（20261210-D01）。お気に入りのフォルダ（folder(FAVORITES)）がこれと違い、名前も NavHUD でなければ、
     * 選び直してもらう（AppFolder.needsMove。20261209-D07 の Documents から移す）
     */
    var appTree: String?
        get() = kv.get(K_APP_TREE)
        set(v) = if (v == null) kv.remove(K_APP_TREE) else kv.put(K_APP_TREE, v)

    /** プレビューに出すもの（20261211-D01。最後に選んだもの。初めは軌跡＋WP） */
    var previewShow: PreviewShow
        get() = kv.get(K_PREVIEW_SHOW)?.let { v -> PreviewShow.entries.firstOrNull { it.name == v } } ?: PreviewShow.BOTH
        set(v) = kv.put(K_PREVIEW_SHOW, v.name)

    /** 選び方のモード（20261212-D03。最後に選んだもの。初めは履歴優先） */
    var pickMode: PickMode
        get() = kv.get(K_PICK_MODE)?.let { v -> PickMode.entries.firstOrNull { it.name == v } } ?: PickMode.HISTORY
        set(v) = kv.put(K_PICK_MODE, v.name)

    /** お気に入りのフォルダを NavHUD に選び直してもらうか（20261210-D01） */
    fun favoritesNeedMove(): Boolean = AppFolder.needsMove(chosenFolder(FolderRole.FAVORITES), appTree)

    /** 今使っているツリー（権限を返すか決めるのに使う） */
    fun trees(): Set<String> = FolderRole.entries.mapNotNull(::chosenFolder).toSet()

    companion object {
        private const val K_TAB = "picker_tab"
        private const val K_SOURCE = "picker_source_"
        private const val K_FOLDER = "picker_folder_"
        private const val K_FAV_DOC = "picker_fav_doc"
        private const val K_FAV_LAST = "picker_fav_last"
        private const val K_APP_TREE = "picker_app_tree"
        private const val K_PREVIEW_SHOW = "picker_preview_show"
        private const val K_PICK_MODE = "picker_pick_mode"

        /**
         * フォルダを選び直したときに、前のツリーの権限を返してよいか: ほかの役目でまだ使っていなければ返す
         */
        fun shouldReleaseTree(old: String?, new: String, others: Collection<String?>): Boolean =
            old != null && old != new && old !in others
    }
}
