package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning

/**
 * 速い再生のとき、HUD に出す値を選ぶ（20261216-D07。20261216-A01 の G3 の案 a）。
 * 速い再生（×2 以上で再生中）は、HUD を描き直す回数を 1 秒に Tuning.FAST_REPLAY_DRAWS_PER_SEC 回までにする:
 * 前に出した値に替えてから間隔（intervalMs）がたっていなければ、前に出した値のまま。たっていれば最新の値にする。
 * 待っている間に新しい値が来なくても、呼ぶ側が waitMs だけ待ってもう一度 pick すれば、最新の値になる（最後の点も描く）。
 * 速い再生でないとき（LIVE・×1・一時停止）は、いつも最新の値（今までと同じ）。
 * 位置の計算（NavState）は全部の点で行う。ここは HUD に出す値を選ぶだけ（WP の到達・記録・通った跡の判断は変えない）
 */
class HudDrawPace<T>(private val intervalMs: Long = 1_000L / Tuning.FAST_REPLAY_DRAWS_PER_SEC) {
    private var shown: T? = null
    private var hasShown = false
    private var shownAtMs = 0L

    /** HUD に出す値: latest か、前に出した値 */
    fun pick(latest: T, fast: Boolean, nowMs: Long): T {
        if (hasShown && shown === latest) return latest
        if (fast && hasShown && nowMs - shownAtMs < intervalMs) {
            @Suppress("UNCHECKED_CAST")
            return shown as T
        }
        shown = latest
        hasShown = true
        shownAtMs = nowMs
        return latest
    }

    /** latest を出すまでに待つ時間 [ms]。もう出していれば 0 */
    fun waitMs(latest: T, nowMs: Long): Long =
        if (!hasShown || shown === latest) 0L else (intervalMs - (nowMs - shownAtMs)).coerceAtLeast(0L)
}
