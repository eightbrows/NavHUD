package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.Tuning
import kotlin.math.abs
import kotlin.math.hypot

/**
 * スライダーを押したあと、ふつうのドラッグか長押し（コマ送り）かを決める（20261218-D02）。長押しの時間が来る前に指が slopPx より動いたらドラッグ、
 * 動かなければ長押し。画面の処理が詰まって指の動きがまとめて遅れて届いても間違えないよう、届いた時刻ではなく、指の動き 1 つずつの時刻で決める。
 * 時間が来る前の点と後の点の間があいていれば、来た時刻の位置は、その 2 点の間をまっすぐ動いたとみなして決める。
 * 一度決まったら変わらない。時刻は端末の経過時間 [ms]、位置は [px]
 */
class SeekPress(
    downMs: Long,
    private val downX: Float,
    private val downY: Float,
    private val slopPx: Float,
    /** 長押しの時間 [ms]（設定「コマ送りに入る長押しの時間」） */
    longPressMs: Long,
) {
    enum class Kind { WAITING, DRAG, STEPS }

    /** 長押しの時間が来る時刻 */
    val deadlineMs: Long = downMs + longPressMs

    var kind: Kind = Kind.WAITING
        private set

    /** 長押しの時間が来るまでの、最後の指の位置（コマ送りはここから数える）と、その時刻 */
    var y: Float = downY
        private set
    private var x = downX
    private var atMs = downMs

    private fun far(x: Float, y: Float) = hypot(x - downX, y - downY) > slopPx

    /** 指が動いた（時刻の順に、まとめて届いた途中の位置も 1 つずつ） */
    fun move(timeMs: Long, x: Float, y: Float): Kind {
        if (kind != Kind.WAITING) return kind
        if (timeMs > deadlineMs) {
            val k = (deadlineMs - atMs).toFloat() / (timeMs - atMs)
            kind = if (far(this.x + (x - this.x) * k, this.y + (y - this.y) * k)) Kind.DRAG else Kind.STEPS
        } else {
            this.x = x
            this.y = y
            atMs = timeMs
            if (far(x, y)) kind = Kind.DRAG
        }
        return kind
    }

    /** 時間が過ぎても指の動きが届かない（指が止まっている） */
    fun still() {
        if (kind == Kind.WAITING) kind = Kind.STEPS
    }
}

/**
 * 再生位置のスライダーの長押しからのコマ送り（20261218-D02）: 指を stepPx 動かすごとに、記録の時刻を stepMs 進める（上へ）・戻す（下へ）。
 * 点の数ではなく時刻で数える。1 つの長押しで 1 つ作る。Android に依存しない。
 * - コマが変わるたびに、指の位置の基準もその分だけ動かす: 進めたあとに戻すには、そこから stepPx 戻す（境目で指が揺れても行き来しない）
 * - 記録の始め・終わりで止まる。端に着いたあと指をさらに動かしても、返せば 1 コマ目からすぐ戻る
 * - シークは minGapMs に 1 回まで。間に変わった分は、いちばん新しいコマだけにまとめ、間があいたら（waitMs）か、指を離したら（release）必ずシークする
 * 「そのコマの時刻でシークする」のは使う側（ui の TrackColumn）
 *
 * @param baseMs 始まりの時刻 [ms]
 * @param shownMs 今、画面に出ている時刻 [ms]（始まりと違えば、すぐシークする）
 * @param y 長押しになったときの指の位置 [px]（下が正）
 */
class SeekSteps(
    private val startMs: Long,
    private val endMs: Long,
    baseMs: Long,
    shownMs: Long,
    y: Float,
    private val stepPx: Float,
    /** 1 コマの記録の時間 [ms]（設定「コマ送りの秒数」） */
    private val stepMs: Long,
    private val minGapMs: Long = Tuning.SEEK_STEP_MIN_GAP_MS,
) {
    /** 今のコマの時刻 [ms] */
    var timeMs: Long = baseMs.coerceIn(startMs, endMs)
        private set

    /** つまみの位置（0〜1） */
    val fraction: Float get() = if (endMs > startMs) (timeMs - startMs).toFloat() / (endMs - startMs) else 0f

    private var anchorY = y

    /** 最後にシークした（画面に出ている）時刻と、シークしたとき（端末の経過時間） */
    private var soughtMs = shownMs
    private var soughtAt: Long? = null

    /** 指が動いた。コマの時刻が変わったら true */
    fun move(y: Float): Boolean {
        val n = ((anchorY - y) / stepPx).toInt()
        if (n == 0) return false
        anchorY -= n * stepPx
        val t = (timeMs + n * stepMs).coerceIn(startMs, endMs)
        if (t == timeMs) return false
        timeMs = t
        return true
    }

    /** まだシークしていないコマがあるとき、シークできるまでの時間 [ms]（今すぐなら 0）。なければ null */
    fun waitMs(nowMs: Long): Long? =
        if (timeMs == soughtMs) null else soughtAt?.let { (it + minGapMs - nowMs).coerceIn(0, minGapMs) } ?: 0L

    /** 今シークする時刻 [ms]（なければ null。返したら、シークしたことにする） */
    fun due(nowMs: Long): Long? {
        if (waitMs(nowMs) != 0L) return null
        soughtAt = nowMs
        return release()
    }

    /** 指を離した: まだシークしていないコマがあれば、その時刻 [ms]（間隔によらない） */
    fun release(): Long? = timeMs.takeIf { it != soughtMs }?.also { soughtMs = it }

    companion object {
        /** 始まりの時刻: つまみ（中心 thumbY）の近くを押したら今の再生の時刻 nowMs、離れた所なら触った所の時刻 touchedMs */
        fun baseMs(touchY: Float, thumbY: Float, grabPx: Float, nowMs: Long, touchedMs: Long): Long =
            if (abs(touchY - thumbY) <= grabPx) nowMs else touchedMs
    }
}
