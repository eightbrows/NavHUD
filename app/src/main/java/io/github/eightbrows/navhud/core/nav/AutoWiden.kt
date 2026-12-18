package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning

/**
 * 巡航時の広域拡張（20261219-D01 からの名前）: 速いときに自動縮尺の広域の上限を、1 段ずつ広域側にする（20261217-D01。1 段ずつは 20261218-D02 から）。
 * Android に依存しない。設定はプリセットの値（autoWiden（ON / OFF）・autoWidenKmh・autoWidenSteps・autoWidenSec・autoWidenBackSec）。ここは「今、何段広域側にしているか」（steps）だけを決め、
 * RangeSelector.widenSteps に渡す。
 * - GS（画面の GS と同じ平均した速さ）が「広域を広げる速さ」以上の状態が「広げるまでの時間」続いたら、1 段広域側にする。そこから数え直して、
 *   もう一度「広げるまでの時間」続いたら、さらに 1 段。「広げる段数」（と、使う段の一番上まで）に届いたら、それより先は数えない。
 * - 広域側にしている間、GS がその速さの Tuning.AUTO_WIDEN_BACK_RATIO（8 割）を下回る状態が「戻すまでの時間」続いたら、一度に元の上限まで戻す。
 * - 続けている間に条件を外れたら、続けた時間は数え直す（8 割と 100% の間では段を保ち、どちらの時間も数えない。境目の速さで行ったり来たりしない）。
 * - NO FIX の間は、段はそのまま、続けた時間は数えずに止める（測位が戻ったら続きから）。NO FIX が
 *   Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC（60 秒）を超えたら、元に戻して数え直す。NO FIX の始まりは「最後の Fix ＋ 途切れたとみなす時間」
 *   （tick が来ない間に過ぎた分も、次の Fix との間から数える）。
 * - 自動縮尺でないとき（手動で縮尺を選んだ・自動縮尺が OFF）・巡航時の広域拡張が OFF のときは、元に戻して数え直す。PAN 中は、自動縮尺のままなら今までどおり動かす。
 * - 時刻は Fix・時計の時刻（REPLAY は再生の時刻）。シーク・新しい軌跡では reset で数え直す。過去の点だけを使う。
 * 変えるのは上限だけで、縮尺そのものは今までどおり RangeSelector が決める
 */
class AutoWiden {
    /** 広域側にしている段数（0 は元の上限） */
    var steps: Int = 0
        private set

    /** 数えている向き: 1 は次の段へ（速い）、-1 は戻す（遅い）、0 は数えていない */
    private var counting = 0

    /** 数え始めた時刻（NO FIX の長さだけ後ろにずらす） */
    private var since: Long? = null

    /** 最後に Fix が来た時刻 [ms]（NO FIX の判定と同じ時計） */
    private var lastFixMs: Long? = null

    /** 元に戻して、続けた時間を数え直す（最後の Fix の時刻も捨てる。シーク・入力の切り替え・新しい軌跡） */
    fun reset() {
        back()
        lastFixMs = null
    }

    private fun back() {
        steps = 0
        count(0)
    }

    /** 数える向きを変える（数え直す） */
    private fun count(dir: Int) {
        counting = dir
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
     * 判定を進める。1 回で動かすのは 1 段だけ。
     * @param nowMs 今の時刻 [ms]
     * @param gsMps 今の GS [m/s]（分からなければ null。そのときは続けた時間を数え直す）
     * @param active 判定するか（自動縮尺で、巡航時の広域拡張が ON か）。false なら元に戻す
     * @param noFixTimeoutMs 測位が途切れたとみなす時間 [ms]（最後の Fix からこれを超えたら NO FIX）
     * @param kmh 広域を広げる速さ [km/h]
     * @param maxSteps 広げる段数（上限より広域の、使う段の数まで）
     * @param holdSec 広げるまでの時間 [秒]（1 段ごと）
     * @param backSec 戻すまでの時間 [秒]
     * @return 広域側にしている段数
     */
    fun update(nowMs: Long, gsMps: Double?, active: Boolean, noFixTimeoutMs: Long, kmh: Int, maxSteps: Int, holdSec: Int, backSec: Int): Int {
        val fixMs = lastFixMs
        if (!active || fixMs == null) {
            back()
            return steps
        }
        // 設定の段数・使う段を少なくしたとき
        steps = steps.coerceAtMost(maxSteps)
        if (isNoFix(nowMs, fixMs, noFixTimeoutMs)) {
            if (nowMs - fixMs - noFixTimeoutMs > KEEP_MS) back()
            return steps
        }
        val v = gsMps?.let { it * 3.6 }
        val dir = when {
            v == null -> 0
            v >= kmh && steps < maxSteps -> 1
            v < kmh * Tuning.AUTO_WIDEN_BACK_RATIO && steps > 0 -> -1
            else -> 0
        }
        if (dir != counting) count(dir)
        if (dir == 0) return steps
        val start = since ?: nowMs.also { since = it }
        val need = (if (dir > 0) holdSec else backSec) * 1000L
        if (nowMs - start >= need) {
            // 次の段は、この段の時間が過ぎた所から数え直す（速い再生で判定の間があいても、段ごとの時間が延びないように）
            if (dir > 0) { steps++; since = start + need } else back()
        }
        return steps
    }

    private companion object {
        const val KEEP_MS = Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC * 1000L
    }
}
