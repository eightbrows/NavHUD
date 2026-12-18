package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning

/**
 * 速いときに自動縮尺の広域の上限を広域側にする（20261217-D01。20261218-D01 から、段数と、戻すまでの時間を別に持つ）。Android に依存しない。
 * 設定はプリセットの値（autoWidenKmh・autoWidenSteps・autoWidenSec・autoWidenBackSec）。ここは「広域側にしているか」だけを決め、
 * 段数は RangeSelector.widenSteps に渡す。
 * - GS（画面の GS と同じ平均した速さ）が「広域を広げる速さ」以上の状態が「広げるまでの時間」続いたら、広域側にする（widened）。
 * - 広域側にしている間、GS がその速さの Tuning.AUTO_WIDEN_BACK_RATIO（8 割）を下回る状態が「戻すまでの時間」続いたら、元に戻す。
 *   続けている間に条件を外れたら、続けた時間は数え直す（境目の速さで行ったり来たりしない）。
 * - NO FIX の間は、広域側にしているかはそのまま、続けた時間は数えずに止める（測位が戻ったら続きから）。NO FIX が
 *   Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC（60 秒）を超えたら、元に戻して数え直す。NO FIX の始まりは「最後の Fix ＋ 途切れたとみなす時間」
 *   （tick が来ない間に過ぎた分も、次の Fix との間から数える）。
 * - 自動縮尺でないとき（手動で縮尺を選んだ・自動縮尺が OFF）・速さが OFF のときは、元に戻して数え直す。
 * - 時刻は Fix・時計の時刻（REPLAY は再生の時刻）。シーク・新しい軌跡では reset で数え直す。過去の点だけを使う。
 * 変えるのは上限だけで、縮尺そのものは今までどおり RangeSelector が決める
 */
class AutoWiden {
    /** 広域側にしているか */
    var widened: Boolean = false
        private set

    /** 切り替える条件（広域側にしていないなら速い、広域側にしているなら遅い）が始まった時刻（NO FIX の長さだけ後ろにずらす） */
    private var since: Long? = null

    /** 最後に Fix が来た時刻 [ms]（NO FIX の判定と同じ時計） */
    private var lastFixMs: Long? = null

    /** 元に戻して、続けた時間を数え直す（最後の Fix の時刻も捨てる。シーク・入力の切り替え・新しい軌跡） */
    fun reset() {
        back()
        lastFixMs = null
    }

    private fun back() {
        widened = false
        since = null
    }

    /**
     * Fix が来た（update の前に、1 点ずつ）。前の Fix との間が途切れたとみなす時間を超えていたら、超えた分（NO FIX だった時間）は数えない。
     * @param fixMs Fix の時刻 [ms]（NO FIX の判定に使う時刻。LIVE は受け取った時刻）
     * @param noFixTimeoutMs 測位が途切れたとみなす時間 [ms]
     */
    fun onFix(fixMs: Long, noFixTimeoutMs: Long) {
        val lost = lastFixMs?.let { fixMs - it - noFixTimeoutMs } ?: 0L
        lastFixMs = fixMs
        if (lost > KEEP_MS) back() else if (lost > 0) since = since?.plus(lost)
    }

    /**
     * 判定を進める。
     * @param nowMs 今の時刻 [ms]
     * @param gsMps 今の GS [m/s]（分からなければ null。そのときは続けた時間を数え直す）
     * @param active 判定するか（自動縮尺か）。false なら元に戻す
     * @param noFixTimeoutMs 測位が途切れたとみなす時間 [ms]（最後の Fix からこれを超えたら NO FIX）
     * @param kmh 広域を広げる速さ [km/h]（0 は OFF）
     * @param holdSec 広げるまでの時間 [秒]
     * @param backSec 戻すまでの時間 [秒]
     * @return 広域側にしているか
     */
    fun update(nowMs: Long, gsMps: Double?, active: Boolean, noFixTimeoutMs: Long, kmh: Int, holdSec: Int, backSec: Int): Boolean {
        val fixMs = lastFixMs
        if (!active || kmh <= 0 || fixMs == null) {
            back()
            return false
        }
        if (isNoFix(nowMs, fixMs, noFixTimeoutMs)) {
            if (nowMs - fixMs - noFixTimeoutMs > KEEP_MS) back()
            return widened
        }
        if (gsMps == null) {
            since = null
            return widened
        }
        val v = gsMps * 3.6
        val switching = if (widened) v < kmh * Tuning.AUTO_WIDEN_BACK_RATIO else v >= kmh
        if (!switching) {
            since = null
            return widened
        }
        val start = since ?: nowMs.also { since = it }
        if (nowMs - start >= (if (widened) backSec else holdSec) * 1000L) {
            widened = !widened
            since = null
        }
        return widened
    }

    private companion object {
        const val KEEP_MS = Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC * 1000L
    }
}
