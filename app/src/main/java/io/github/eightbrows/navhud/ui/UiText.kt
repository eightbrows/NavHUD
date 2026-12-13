package io.github.eightbrows.navhud.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import io.github.eightbrows.navhud.R

/**
 * 言語のリソースから組み立てる文字（ViewModel のメッセージなど）。画面に出すときに、その時の言語で文字にする。
 * 引数は文字にしたもの（数値は Locale.US で文字にしてから渡す）か、入れ子の UiText、名前の並び（UiNames）。
 */
data class UiText(@param:StringRes val id: Int, val args: List<Any> = emptyList()) {
    fun resolve(res: Resources): String = res.getString(id, *args.map { text(it, res) }.toTypedArray())

    private fun text(arg: Any, res: Resources): String = when (arg) {
        is UiText -> arg.resolve(res)
        is UiNames -> arg.names.joinToString(res.getString(R.string.list_separator))
        else -> arg.toString()
    }
}

/** ファイルの名前などの並び。画面の言語の区切り（「、」か「, 」）でつなぐ */
data class UiNames(val names: List<String>)

fun uiText(@StringRes id: Int, vararg args: Any) = UiText(id, args.toList())

@Composable
fun UiText.asString(): String = resolve(LocalResources.current)
