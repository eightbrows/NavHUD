package io.github.eightbrows.navhud.core.replay

/**
 * 再生位置のスライダーを動かしている間の値（20261216-D08）。指が動くたびの位置は、いちばん新しいものだけを持つ
 * （途中の位置ではシークしない。NavState にも流さない）。指を離したら、最後に動かした所の時刻を一度だけ返す（必ず最新）。
 * 位置は 0〜1（0 が始まり、1 が終わり）。動かしていない間のつまみは、今の再生位置
 */
class SeekDrag {
    private var latest: Float? = null

    /** 指で動かしているか */
    val dragging: Boolean get() = latest != null

    /** 指が動いた（触った所を含む）。0〜1 に収める */
    fun move(fraction: Float) {
        latest = fraction.coerceIn(0f, 1f)
    }

    /** やめる（シークしない。コマ送りを終えたとき） */
    fun clear() {
        latest = null
    }

    /** つまみの位置: 動かしている間は指の位置、ほかは今の再生位置 nowFraction */
    fun shown(nowFraction: Float): Float = latest ?: nowFraction

    /**
     * 指を離した: 最後に動かした所の時刻 [ms]（startMs〜endMs）。動かしていなければ null。離したあとは何も持たない
     */
    fun release(startMs: Long, endMs: Long): Long? {
        val f = latest ?: return null
        latest = null
        return startMs + ((endMs - startMs) * f).toLong()
    }
}
