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

/**
 * 位置の状態の点滅（20261212-D04。見た目だけ）: WEAK・NO FIX になってから Tuning.FIX_BLINK_DURATION_MS の間、Tuning.FIX_BLINK_HALF_MS ずつ点く・消えるを
 * くり返し（点くのが先）、そのあとは点いたまま。状態が変わったら（FIX→WEAK・WEAK→NO FIX・NO FIX→WEAK など）、そこからまた点滅する。FIX は点滅しない。
 * 時刻は画面の時計（端末の経過時間 [ms]。REPLAY の時計ではない）。Android に依存しない
 */
class FixBlink(
    private val durationMs: Long = Tuning.FIX_BLINK_DURATION_MS,
    private val halfMs: Long = Tuning.FIX_BLINK_HALF_MS,
) {
    /** 今の状態と、その状態になった時刻（状態を出す所と画面の両方から見るので、1 つの値にまとめて入れ替える） */
    private class Since(val status: FixStatus, val ms: Long)

    @Volatile private var since: Since? = null

    /** 今の状態を渡す（変わっていれば、その時刻から点滅を始める） */
    fun update(s: FixStatus, nowMs: Long) {
        if (s != since?.status) since = Since(s, nowMs)
    }

    /** 点滅を始めてからの時間 [ms]。点滅していなければ null */
    private fun blinkAge(nowMs: Long): Long? {
        val s = since ?: return null
        val age = nowMs - s.ms
        return if (s.status != FixStatus.FIX && age < durationMs) age else null
    }

    /** 点滅している間か */
    fun blinking(nowMs: Long): Boolean = blinkAge(nowMs) != null

    /** 点いているか（点滅していなければいつも点いている） */
    fun lit(nowMs: Long): Boolean = blinkAge(nowMs)?.let { (it / halfMs) % 2 == 0L } ?: true

    /** 次に点く・消えるが変わるまでの時間 [ms]（点滅していなければ null） */
    fun nextChangeInMs(nowMs: Long): Long? = blinkAge(nowMs)?.let { halfMs - it % halfMs }

    /** 今の見た目（FixLook.of） */
    fun look(status: FixStatus, nowMs: Long): FixLook = FixLook.of(status, lit(nowMs))
}

/**
 * 位置の状態の見た目（20261212-D08。見た目だけ）: inverted は地を状態の色で塗って文字を地の色にするか（反転）、textLevel は文字の明るさ
 * （状態の色に対する割合。1 は状態の色のまま）。20261212-D08 から、点滅の「消えている」間も文字を出す:
 * WEAK は明るい黄色と暗い黄色（Tuning.FIX_BLINK_WEAK_DIM）、NO FIX は反転（赤の地に黒の文字）と通常（暗い地に赤の文字）をくり返す
 * （D04〜D07 は消えている間は枠だけ）。点滅が終わったら点いたまま（WEAK は明るい黄色・NO FIX は反転）
 */
data class FixLook(val inverted: Boolean, val textLevel: Float) {
    companion object {
        fun of(status: FixStatus, lit: Boolean): FixLook = when (status) {
            FixStatus.FIX -> FixLook(inverted = false, textLevel = 1f)
            FixStatus.WEAK -> FixLook(inverted = false, textLevel = if (lit) 1f else Tuning.FIX_BLINK_WEAK_DIM)
            FixStatus.NO_FIX -> FixLook(inverted = lit, textLevel = 1f)
        }
    }
}
