package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning

/**
 * 位置の状態（20261209-D06。上部バーのまん中にいつも出す。見た目だけで、HDG・GS・ETA・到達の判定・NO FIX のときの動きには使わない）。
 * 文字は日本語・英語とも label。
 */
enum class FixStatus(val label: String) {
    /** 問題ない（緑。HUD のほかの緑より暗い） */
    FIX("FIX"),

    /** 位置は取れているが、水平の精度が Tuning.FIX_WEAK_ACC_M より悪い・最後に位置を受け取ってから Tuning.FIX_WEAK_AGE_MS 以上たった（黄） */
    WEAK("WEAK"),

    /** 位置がない（§5.5 の NO FIX。赤） */
    NO_FIX("NO FIX"),
    ;

    companion object {
        /** いちばん長い文字（枠の幅を 3 つでそろえる） */
        val LONGEST: String = entries.maxBy { it.label.length }.label

        /**
         * @param noFix §5.5 の NO FIX（NavEngine の判定のまま）
         * @param horizAccM 最後の位置の水平の精度 [m]（分からなければ null。そのときは精度では WEAK にしない）
         * @param ageMs 最後に位置を受け取ってからの時間 [ms]。LIVE は端末の時計で受け取った時刻から、
         *   REPLAY はトラックの時計で最後の点の時刻から（過去の点だけ）。分からなければ null
         */
        fun of(
            noFix: Boolean,
            horizAccM: Float?,
            ageMs: Long?,
            weakAccM: Float = Tuning.FIX_WEAK_ACC_M,
            weakAgeMs: Long = Tuning.FIX_WEAK_AGE_MS,
        ): FixStatus = when {
            noFix -> NO_FIX
            horizAccM != null && horizAccM > weakAccM -> WEAK
            ageMs != null && ageMs >= weakAgeMs -> WEAK
            else -> FIX
        }
    }
}
