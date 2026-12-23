package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind

/**
 * 速い再生（REPLAY を ×2 以上で再生中）のとき、画面に出す NavState（数値の欄・左の列・HUD）を 1 秒に
 * Tuning.FAST_REPLAY_UPDATES_PER_SEC 回までにする決まり。Android に依存しない。
 * - 計算（NavEngine）は全部の点で行う。ここは、できた値を今出すか、待つかを決めるだけ（WP の到達・通った跡・広域拡張の判断は変えない）
 * - 待つのは、再生の刻みと時計の tick と PAN のドラッグでできた値だけ（呼ぶ側が hold を聞く）。待たせた値は捨ててよい:
 *   次の刻みか tick が、その時の最新の値を持ってくる
 * - 一時停止・再生の終わり・シーク・倍速の切り替え・ボタンの操作は hold を聞かず、すぐ最新の値を出す
 * - 速い再生でないとき（LIVE・×1・一時停止）は待たない
 */
class PublishGate(private val intervalMs: Long = 1_000L / Tuning.FAST_REPLAY_UPDATES_PER_SEC) {

    /** 再生の倍速（×1 / ×2 / ×5 / ×10 / ×30） */
    var speed: Int = 1

    private var shownAtMs: Long? = null

    /** 速い再生の値か */
    fun fast(s: NavState): Boolean = s.sourceKind == SourceKind.REPLAY && s.playing && speed > 1

    /** s をまだ出さずに待つか（速い再生で、前に出してから間隔がたっていない）。nowMs は端末の経過時間 */
    fun hold(s: NavState, nowMs: Long): Boolean {
        val at = shownAtMs ?: return false
        return fast(s) && nowMs - at < intervalMs
    }

    /** 画面に出した */
    fun shown(nowMs: Long) {
        shownAtMs = nowMs
    }
}
