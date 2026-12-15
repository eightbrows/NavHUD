package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.Tuning

/**
 * REPLAY が自動で止まったことの知らせ（20261216-D03）: 再生中に画面が裏に回って一時停止になったときだけ、前に戻ったあと再生ボタンを
 * 控えめに点滅させる（periodMs ごとに flashMs だけ光る。戻った時刻にまず 1 回光る）。
 * 戻ってから showMs たった・再生を押した・LIVE に切り替えた・ほかの軌跡を読み込んだ（clear）ら、やめる。自分で一時停止したときは点滅しない。
 * 時刻は端末の経過時間 [ms]。Android に依存しない
 */
class AutoPauseNotice(
    private val showMs: Long = Tuning.REPLAY_AUTO_PAUSE_NOTICE_MS,
    private val periodMs: Long = Tuning.REPLAY_AUTO_PAUSE_FLASH_PERIOD_MS,
    private val flashMs: Long = Tuning.REPLAY_AUTO_PAUSE_FLASH_MS,
) {
    /** 裏に回ったときに再生を止めたので、前に戻ったら知らせる */
    private var pending = false

    /** 知らせ始めた時刻（前に戻った時刻）。知らせていなければ null */
    var sinceMs: Long? = null
        private set

    /**
     * 画面が裏に回った（一時停止にする前に呼ぶ）。wasPlaying は止める前に再生していたか。
     * 知らせている途中で裏に回ったときも、次に戻ったら知らせ直す
     */
    fun onBackground(wasPlaying: Boolean, nowMs: Long) {
        pending = wasPlaying || active(nowMs)
        sinceMs = null
    }

    /** 画面が前に戻った */
    fun onForeground(nowMs: Long) {
        if (pending) sinceMs = nowMs
        pending = false
    }

    /** やめる（再生を押した・LIVE に切り替えた・ほかの軌跡を読み込んだ） */
    fun clear() {
        pending = false
        sinceMs = null
    }

    /** 知らせているか（戻ってから showMs の間） */
    fun active(nowMs: Long): Boolean = sinceMs?.let { nowMs - it in 0 until showMs } == true

    /** 光っているか */
    fun lit(nowMs: Long): Boolean {
        val s = sinceMs ?: return false
        return active(nowMs) && (nowMs - s) % periodMs < flashMs
    }

    /** 次に光る・消えるが変わるまでの時間 [ms]（知らせていなければ null） */
    fun nextChangeInMs(nowMs: Long): Long? {
        val s = sinceMs ?: return null
        if (!active(nowMs)) return null
        val age = nowMs - s
        val inPeriod = age % periodMs
        val next = if (inPeriod < flashMs) flashMs - inPeriod else periodMs - inPeriod
        // 知らせの終わりも変わり目
        return minOf(next, showMs - age)
    }
}
