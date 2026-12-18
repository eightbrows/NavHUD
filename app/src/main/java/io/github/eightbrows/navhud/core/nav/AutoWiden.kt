package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning

/**
 * 速いときに自動縮尺の広域の上限を 1 段広域側にする（20261217-D01。プリセットの値 autoWidenKmh・autoWidenSec）。Android に依存しない。
 * - GS（画面の GS と同じ平均した速さ）が「広域を1段広げる速さ」以上の状態が「続ける時間」続いたら、広域側にする（widened）。
 * - 広域側にしている間、GS がその速さの Tuning.AUTO_WIDEN_BACK_RATIO（8 割）を下回る状態が、同じ時間続いたら、元に戻す。
 *   続けている間に条件を外れたら、続けた時間は数え直す（境目の速さで行ったり来たりしない）。
 * - 自動縮尺でないとき（手動で縮尺を選んだ・自動縮尺が OFF）・速さが OFF のとき・NO FIX のときは、元に戻して数え直す。
 * - 時刻は Fix・時計の時刻（REPLAY は再生の時刻）。シーク・新しい軌跡では reset で数え直す。過去の点だけを使う。
 * 変えるのは上限だけで、縮尺そのものは今までどおり RangeSelector が決める（RangeSelector.widenMax）
 */
class AutoWiden {
    /** 広域側にしているか */
    var widened: Boolean = false
        private set

    /** 切り替える条件（広域側にしていないなら速い、広域側にしているなら遅い）が始まった時刻 */
    private var since: Long? = null

    /** 元に戻して、続けた時間を数え直す */
    fun reset() {
        widened = false
        since = null
    }

    /**
     * 判定を進める。
     * @param nowMs 今の時刻 [ms]
     * @param gsMps 今の GS [m/s]（分からなければ null。そのときは続けた時間を数え直す）
     * @param active 判定するか（自動縮尺で、NO FIX でない）。false なら元に戻す
     * @param kmh 切り替える速さ [km/h]（0 は OFF）
     * @param holdSec 続ける時間 [秒]
     * @return 広域側にしているか
     */
    fun update(nowMs: Long, gsMps: Double?, active: Boolean, kmh: Int, holdSec: Int): Boolean {
        if (!active || kmh <= 0) {
            reset()
            return false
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
        if (nowMs - start >= holdSec * 1000L) {
            widened = !widened
            since = null
        }
        return widened
    }
}
