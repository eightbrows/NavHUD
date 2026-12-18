package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning

/**
 * 予測の距離環の 1 本の枠（20261209-D01。移動のプリセットの値）: 描くか（on）と、何分後か（min）
 */
data class PredictRing(val on: Boolean, val min: Int)

/**
 * 予測の距離環（20261209-D01）。Android に依存しない。
 * 自機を中心にした円で、半径は「速さ × 時間 × 進み具合の係数」（係数は 20261209-D02 から。WP の ETA と同じ値）。
 * 速さは ETA の計算と同じ平均の速さ（RateTracker.etaSpeed。秒数は ETA の平均速度の値）。
 * 見た目だけで、HDG・GS・ETA・AUTO 縮尺・到達の判定には使わない。
 */
object PredictRings {

    /** 枠の数（10。20261209-D03 から。前は 5） */
    const val SLOTS = Tuning.PREDICT_RING_SLOTS

    /** 何分後かの選べる値 [分] */
    val MIN_CHOICES: List<Int> = Tuning.PREDICT_RING_MIN_CHOICES

    /**
     * 初期値（20261217-D01 から、自動車・歩行・航空機とも同じ）: 1・2・3・5・10・15・20・30・40・60 分（分の小さい順）で、5・10 分（4・5 本目）だけ ON
     */
    val DEFAULT: List<PredictRing> = Tuning.PREDICT_RING_MIN.zip(Tuning.PREDICT_RING_DEFAULT_ON) { m, on -> PredictRing(on, m) }
    val CAR: List<PredictRing> = DEFAULT
    val WALK: List<PredictRing> = DEFAULT
    val AIR: List<PredictRing> = DEFAULT

    /**
     * 20261216-D11 までの枠の並びと初期値（途中で枠を足したので、分が小さい順でない）。前の保存・設定ファイル（並びの印
     * SettingsCodec.KEY_RING_ORDER がない）を読むときに、この並びで 10 本を組み立ててから、ON の分だけを新しい並びに移す（fromOldOrder）
     * - 自動車: 30・60・120・240・480・5・10・15・90・180 分（5・10 分の 6・7 本目が ON）
     * - 歩行: 5・10・15・20・30・1・2・3・40・60 分（1〜3 本目が ON）
     * - 航空機: 5・10・20・30・60・1・2・3・15・40 分（1〜3 本目が ON）
     */
    val OLD_ORDER_CAR: List<PredictRing> = listOf(30, 60, 120, 240, 480, 5, 10, 15, 90, 180).mapIndexed { i, m -> PredictRing(i == 5 || i == 6, m) }
    val OLD_ORDER_WALK: List<PredictRing> = listOf(5, 10, 15, 20, 30, 1, 2, 3, 40, 60).mapIndexed { i, m -> PredictRing(i < 3, m) }
    val OLD_ORDER_AIR: List<PredictRing> = listOf(5, 10, 20, 30, 60, 1, 2, 3, 15, 40).mapIndexed { i, m -> PredictRing(i < 3, m) }

    /**
     * 前の並びで組み立てた 10 本（old）を、新しい並びに移す（20261218-D01。20261217-D01 は 10 本の分をそのまま分の順に並べていたので、
     * 使っていない OFF の枠の分も残り、何も変えていなくても「変えた所」になった）:
     * 新しい初期値の 10 本（defaults）の分から始め、前に ON だった分だけを ON にする（初期値で ON の分も、前に OFF なら OFF）。
     * ON の分が 10 本の中になければ、いちばん大きい OFF の枠と入れ替える。最後に分の小さい順に並べる。描く環の分は前と同じになる
     */
    fun fromOldOrder(old: List<PredictRing>, defaults: List<PredictRing> = DEFAULT): List<PredictRing> {
        val on = minutesToDraw(old)
        val slots = defaults.map { PredictRing(it.min in on, it.min) }.toMutableList()
        for (min in on) {
            if (slots.any { it.min == min }) continue
            val i = slots.indices.filter { !slots[it].on }.maxByOrNull { slots[it].min } ?: break
            slots[i] = PredictRing(true, min)
        }
        return slots.sortedBy { it.min }
    }

    /** 描く分（ON の枠の分。同じ分が重なったら 1 本だけ。小さい順） */
    fun minutesToDraw(slots: List<PredictRing>): List<Int> = slots.filter { it.on }.map { it.min }.distinct().sorted()

    /**
     * 描く環（何分後か・半径 [m]）。全体が OFF・速さがない（ETA が出ない速さ）ときは null。
     * 20261209-D03 から、ON の枠が 1 本もなくても null にしない（画面に 1 本残す環・次の WP の環は出せるので。rings は空）。
     * @param speedMps ETA に使う平均の速さ [m/s]（null は速さがない）。出す / 出さないは、係数を掛ける前の速さで見る（ETA と同じ）
     * @param factor 進み具合の係数（20261209-D02。NavSettings.etaFactor）
     */
    fun rings(enabled: Boolean, slots: List<PredictRing>, speedMps: Double?, factor: Double = 1.0): PredictRingsState? {
        if (!enabled || speedMps == null || speedMps < WaypointNav.MIN_ETA_SPEED_MPS) return null
        return PredictRingsState(speedMps, minutesToDraw(slots).map { PredictRingM(it, speedMps * factor * it * 60.0) })
    }

    /** 何分後かの選べる値の中で、d 段動かした値（端で止まる。選べない値からは一番近い値から動かす） */
    fun stepMin(min: Int, d: Int): Int {
        val i = MIN_CHOICES.indexOf(min).takeIf { it >= 0 } ?: MIN_CHOICES.indices.minBy { kotlin.math.abs(MIN_CHOICES[it] - min) }
        return MIN_CHOICES[(i + d).coerceIn(0, MIN_CHOICES.lastIndex)]
    }
}

/**
 * 予測の距離環の形（20261210-D01。移動のプリセットの値）:
 * TIME = 時間の環（設定した 1〜10 本目の環。初期値。前と同じ）、ON_RANGE = 距離環に分（時間の環は描かず、距離環に「その環まで何分か」を書く）
 */
enum class PredictRingStyle { TIME, ON_RANGE }

/**
 * 距離環に分（20261210-D01）の分。Android に依存しない。見た目だけ。
 * 分 = 環の距離 ÷（ETA の速さ × 進み具合の係数）[分]（WP の ETA と同じ速さ・係数）。整数に四捨五入。
 */
object RangeMinutes {
    /** 1 分未満を表す値（文字は「<1 min」） */
    const val UNDER_ONE = 0

    /**
     * 環の距離 [m] の分（四捨五入。1 分未満は UNDER_ONE、上限は Tuning.PREDICT_RANGE_MIN_MAX）。
     * 速さがない（ETA の速さが WaypointNav.MIN_ETA_SPEED_MPS 未満）・距離が正でないときは null
     * @param speedMps ETA の平均の速さ [m/s]（係数を掛ける前。出す / 出さないはこの値で見る。ETA と同じ）
     */
    fun of(distanceM: Double, speedMps: Double?, factor: Double): Int? {
        if (speedMps == null || speedMps < WaypointNav.MIN_ETA_SPEED_MPS || !(distanceM > 0.0) || !(factor > 0.0)) return null
        val min = distanceM / (speedMps * factor) / 60.0
        if (min < 1.0) return UNDER_ONE
        return kotlin.math.floor(min + 0.5).toInt().coerceAtMost(Tuning.PREDICT_RANGE_MIN_MAX)
    }

    /** 文字（日本語・英語とも同じ）: 「<1 min」「2 min」「999 min」 */
    fun label(min: Int): String = if (min == UNDER_ONE) "<1 min" else "$min min"
}

/** 予測の距離環の 1 本（何分後か・半径 [m]） */
data class PredictRingM(val minutes: Int, val radiusM: Double)

/**
 * 予測の距離環（NavState。速さ [m/s] と、設定した環）。20261209-D03 から、画面に 1 本残す環（keep。時間は KeepRing が選ぶ。
 * 描くのは設定した環が 1 本も画面にないときだけで、それは画面の側（HudSceneBuilder）が決める）。
 * 次の WP の環（20261209-D03 の wp）は 20261211-D02 から WP の環（NavSettings.wpRing。HudSceneBuilder.wpRing）に移した
 */
data class PredictRingsState(
    val speedMps: Double,
    val rings: List<PredictRingM>,
    val keep: PredictRingM? = null,
)

/**
 * 画面に 1 本残す環の時間の選び方（20261209-D03）。半径（速さ × 時間 × 進み具合の係数）が limitM（ARC は基準の距離環 = 縮尺、
 * North Up は自機から地図の枠の左右の縁まで）に収まる、いちばん長い切りのいい値（Tuning.PREDICT_KEEP_RING_MIN）を選ぶ。
 * 値が境目で行ったり来たりしないように、ヒステリシスを入れる: 今の値が収まらなくなったらすぐ収まる値に下げるが、長い値に上げるのは
 * 長い値の半径が limitM × (1 − upMargin) 以内の状態が upHoldMs 続いたときだけ（続いた間にいちばん長く上げられる値にする）。
 * 1 分でも収まらないときは null（描かない）。過去の点だけを使う（今の速さと今までに選んだ値・時刻だけ）。シーク・測り直しで reset する
 */
class KeepRing(
    private val upMargin: Double = Tuning.PREDICT_KEEP_RING_UP_MARGIN,
    private val upHoldMs: Long = Tuning.PREDICT_KEEP_RING_UP_HOLD_SEC * 1000L,
) {
    /** 今選んでいる値 [分]（null はまだない・描かない） */
    var minutes: Int? = null
        private set

    /** 長い値に上げられる状態になった時刻 [ms]（続いている間だけ） */
    private var upSince: Long? = null

    fun reset() {
        minutes = null
        upSince = null
    }

    /**
     * @param speedMps 係数を掛けた速さ [m/s]（null・0 以下は描かない）
     * @param nowMs 今の時刻 [ms]（上げる前に待つ時間を数える）
     */
    fun update(speedMps: Double?, limitM: Double, nowMs: Long): Int? {
        if (speedMps == null || !(speedMps > 0.0) || !(limitM > 0.0)) { reset(); return null }
        fun r(min: Int) = speedMps * min * 60.0
        val fit = Tuning.PREDICT_KEEP_RING_MIN.lastOrNull { r(it) <= limitM }
        val cur = minutes
        if (fit == null || cur == null || r(cur) > limitM) {
            minutes = fit
            upSince = null
            return minutes
        }
        val up = Tuning.PREDICT_KEEP_RING_MIN.lastOrNull { it > cur && r(it) <= limitM * (1 - upMargin) }
        if (up == null) {
            upSince = null
        } else {
            val since = upSince ?: nowMs.also { upSince = it }
            if (nowMs - since >= upHoldMs) {
                minutes = up
                upSince = null
            }
        }
        return minutes
    }
}
