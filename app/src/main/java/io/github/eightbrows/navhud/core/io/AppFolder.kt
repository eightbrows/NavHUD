package io.github.eightbrows.navhud.core.io

import java.net.URLDecoder

/**
 * アプリの保存フォルダ（20261210-D01）: Documents/NavHUD。読み書きの許可はこのフォルダ（ツリー）だけに付け、お気に入りは中の Favorites に置く
 * （Favorites はアプリが作る）。Android に依存しない（URI は文字で扱う）。
 *
 * 20261209-D07 は Documents を選んでもらい、その中に NavHUD/Favorites を作っていた（許可は Documents 全体）。その端末では、
 * 次にお気に入りを使うときに NavHUD を選び直してもらい（needsMove）、取れたら Documents の許可を手放す。
 * Favorites の中身と favorites.json はそのまま使う（同じフォルダを NavHUD のツリーから読む）
 */
object AppFolder {
    /** アプリの保存フォルダの名前（Documents の中） */
    const val NAME = "NavHUD"

    /** お気に入りのフォルダの名前（NavHUD の中） */
    const val FAVORITES = "Favorites"

    /** 保存フォルダの場所（共有の領域の中の相対パス。MediaStore の RELATIVE_PATH の形） */
    const val RELATIVE_PATH = "Documents/$NAME/"

    /** 選んだフォルダの名前が保存フォルダか（大文字・小文字も同じであること） */
    fun isAppFolderName(name: String?): Boolean = name == NAME

    /**
     * ツリーの URI（content://…/tree/<文書の id>）の文書の id（URI の中の符号を戻したもの）。形が違えば null
     */
    fun treeDocId(treeUri: String): String? {
        val enc = treeUri.substringAfter("/tree/", "").substringBefore('/').takeIf { it.isNotEmpty() } ?: return null
        return runCatching { URLDecoder.decode(enc.replace("+", "%2B"), "UTF-8") }.getOrNull()
    }

    /** ツリーの文書の id の最後の名前（「primary:Documents/NavHUD」→「NavHUD」） */
    fun lastName(docId: String): String = docId.substringAfter(':').trimEnd('/').substringAfterLast('/')

    /**
     * 今のお気に入りのフォルダ（ツリー）を NavHUD に選び直してもらうか: ツリーがあり、保存フォルダとして選んだもの（appTree）でも、
     * 名前が NavHUD のツリーでもないとき（20261209-D07 の Documents など）
     */
    fun needsMove(favTree: String?, appTree: String?): Boolean {
        if (favTree == null) return false
        if (favTree == appTree) return false
        return treeDocId(favTree)?.let { lastName(it) } != NAME
    }

    /**
     * 前のツリー（oldTree）を通して覚えている、保存フォルダの中のファイルの URI を、新しいツリー（newTree = NavHUD）を通す形に書き換える
     * （前回のファイル・履歴・組の覚えが、Documents の許可を手放したあとも読めるように）。
     * 書き換えるのは「oldTree/document/<NavHUD の文書の id>%2F…」の所だけ（NavHUD の中のファイル）。ほかはそのまま
     */
    fun rewrite(text: String, oldTree: String, newTree: String): String {
        if (oldTree == newTree) return text
        val enc = newTree.substringAfter("/tree/", "").substringBefore('/').takeIf { it.isNotEmpty() } ?: return text
        val from = "$oldTree/document/$enc%2F"
        if (!text.contains(from)) return text
        return text.replace(from, "$newTree/document/$enc%2F")
    }
}
