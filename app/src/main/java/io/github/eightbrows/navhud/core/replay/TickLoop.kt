package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.Tuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 時計の tick（時刻だけを進める計算。Fix が来ない間も NO FIX とカウントダウンを進める）の決まり。
 * 画面が前にある間だけ動かす: start で、すぐ 1 回 tick してから intervalMs ごと。stop で止める（裏に回した・画面を消した間は計算しない）。
 * 止めていた間の時間は、次の tick が「今の時刻」で計算するので、前に戻ったときの NO FIX・カウントダウンは、止めずに続けたときと同じ値になる
 */
class TickLoop(private val intervalMs: Long = Tuning.TICK_MS) {
    private var job: Job? = null

    /** 動いているか */
    val running: Boolean get() = job?.isActive == true

    /**
     * 動かす（もう動いていれば何もしない）。tick はすぐ 1 回、そのあと intervalMs ごと。tick の引数は、始めてすぐの 1 回なら true
     * （裏から戻った最初の計算。止めていた間に変わったことを、その 1 回で受け取る）。sleep は待ち方（テストで差し替える）
     */
    fun start(scope: CoroutineScope, sleep: suspend (Long) -> Unit = { delay(it) }, tick: (first: Boolean) -> Unit) {
        if (running) return
        job = scope.launch {
            tick(true)
            while (isActive) {
                sleep(intervalMs)
                tick(false)
            }
        }
    }

    /** 止める（次の start まで tick しない） */
    fun stop() {
        job?.cancel()
        job = null
    }
}
