package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning

/**
 * ナビ画面の「戻る」（20261209-D06。ジェスチャー・3 ボタンとも）: 1 回目は「もう一度戻ると閉じます」を出すだけ。
 * windowMs（2 秒）のうちにもう一度「戻る」を受けたら閉じる。過ぎたら元のまま（次の「戻る」はまた 1 回目）。
 * 設定画面・一覧・違いの画面などの「戻る」は、ここを通さない（今までどおり 1 回で前の画面に戻る）。Android に依存しない
 */
class BackExit(private val windowMs: Long = Tuning.BACK_EXIT_WINDOW_MS) {
    private var firstAtMs: Long? = null

    /** 「戻る」を受けた。閉じるなら true、案内を出すだけなら false */
    fun onBack(nowMs: Long): Boolean {
        val first = firstAtMs
        if (first != null && nowMs - first <= windowMs) {
            firstAtMs = null
            return true
        }
        firstAtMs = nowMs
        return false
    }

    /** 案内を出しておくか（1 回目から windowMs のうち） */
    fun hintVisible(nowMs: Long): Boolean = firstAtMs?.let { nowMs - it <= windowMs } ?: false
}
