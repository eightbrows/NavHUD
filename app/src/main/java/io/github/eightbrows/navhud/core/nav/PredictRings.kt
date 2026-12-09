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

    /** 枠の数（5） */
    const val SLOTS = Tuning.PREDICT_RING_SLOTS

    /** 何分後かの選べる値 [分] */
    val MIN_CHOICES: List<Int> = Tuning.PREDICT_RING_MIN_CHOICES

    /** 自動車の初期値: 30・60・120 分を ON、240・480 分は OFF */
    val CAR: List<PredictRing> = Tuning.CAR_PREDICT_RING_MIN.zip(Tuning.PREDICT_RING_DEFAULT_ON) { m, on -> PredictRing(on, m) }

    /** 歩行の初期値: 5・10・15 分を ON、20・30 分は OFF */
    val WALK: List<PredictRing> = Tuning.WALK_PREDICT_RING_MIN.zip(Tuning.PREDICT_RING_DEFAULT_ON) { m, on -> PredictRing(on, m) }

    /** 描く分（ON の枠の分。同じ分が重なったら 1 本だけ。小さい順） */
    fun minutesToDraw(slots: List<PredictRing>): List<Int> = slots.filter { it.on }.map { it.min }.distinct().sorted()

    /**
     * 描く環（何分後か・半径 [m]）。全体が OFF・速さがない（ETA が出ない速さ）ときは null。
     * @param speedMps ETA に使う平均の速さ [m/s]（null は速さがない）。出す / 出さないは、係数を掛ける前の速さで見る（ETA と同じ）
     * @param factor 進み具合の係数（20261209-D02。NavSettings.etaFactor）
     */
    fun rings(enabled: Boolean, slots: List<PredictRing>, speedMps: Double?, factor: Double = 1.0): PredictRingsState? {
        if (!enabled || speedMps == null || speedMps < WaypointNav.MIN_ETA_SPEED_MPS) return null
        val mins = minutesToDraw(slots)
        if (mins.isEmpty()) return null
        return PredictRingsState(speedMps, mins.map { PredictRingM(it, speedMps * factor * it * 60.0) })
    }

    /** 何分後かの選べる値の中で、d 段動かした値（端で止まる。選べない値からは一番近い値から動かす） */
    fun stepMin(min: Int, d: Int): Int {
        val i = MIN_CHOICES.indexOf(min).takeIf { it >= 0 } ?: MIN_CHOICES.indices.minBy { kotlin.math.abs(MIN_CHOICES[it] - min) }
        return MIN_CHOICES[(i + d).coerceIn(0, MIN_CHOICES.lastIndex)]
    }
}

/** 予測の距離環の 1 本（何分後か・半径 [m]） */
data class PredictRingM(val minutes: Int, val radiusM: Double)

/** 予測の距離環（NavState。速さ [m/s] と、描く環） */
data class PredictRingsState(val speedMps: Double, val rings: List<PredictRingM>)
