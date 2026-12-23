package io.github.eightbrows.navhud.core.view

import kotlinx.coroutines.flow.StateFlow

/**
 * 画面が NavState を読む決まり。計算（NavEngine）・記録・位置取得・通知は、読んでいるかによらず続く。止めるのは画面の更新だけ
 */
object ScreenReading {

    /** メイン画面が値を読むか: 画面が見えていて、FILE の画面（軌跡と WP）に隠れていないときだけ */
    fun main(onScreen: Boolean, pickerOpen: Boolean): Boolean = onScreen && !pickerOpen

    /**
     * active の間、state の値が変わるたびに show を呼ぶ（始めにすぐ、その時の最新の値で 1 回）。active でなければ何も読まない。
     * active が変わったら、呼ぶ側が呼び直す（読み始めるので、隠れていた間に変わった最新の値がすぐ出る）
     */
    suspend fun <T> follow(state: StateFlow<T>, active: Boolean, show: (T) -> Unit) {
        if (active) state.collect { show(it) }
    }
}
