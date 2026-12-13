package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.TravelMode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * 予測の線（試験の表示。20261208-D01。調べ 20261122-SMOOTH の 4節の案）。Android に依存しない。
 * 今の曲がり方が続いたら、この先どの向きへ進むかを、自機から方位の目盛りのある環までの曲線（0.5 秒ごとの点）で描くための計算
 * （20261209-D01 から方位だけの予測。前は速さ × 時間の長さ）。
 * 見た目だけで、HDG・ARC で地図を回す向き・到達の判定・GS・ETA には使わない。
 *
 * 過去の点だけを使う（Fix が来るたびに update。LIVE と REPLAY で同じ動き）:
 * 1. カルマンフィルタ（等速の形。東・北の軸ごとに [位置, 速度]。q は反応の速さ）で、位置と速度を推定する。
 *    - 位置の測り: 分散 max(水平精度, 2 m)²（水平精度がなければ 5 m）。
 *    - GPS の速度の測り: 方位精度が 15° 以内（方位精度のない点は使わない）で、速さが 0.5 m/s 以上の点だけ、速さと方位から作った速度を入れる
 *      （分散 max(0.3, 速さ × 方位精度[rad])²）。
 *    - 跳んだ点を割り引く: 位置の測りのマハラノビスの距離² が 3² を超えたら、その測りの分散を (d²/3²) 倍にする。
 * 2. 向き: 推定した速度の向き。GPS の速さが 1 km/h 以上で、推定した速さが 0.3 m/s 以上の点だけで変える（ほかの点は前の向きのまま）。
 * 3. 曲がり方 [°/秒]: 点ごとの向きの変わり方（点の間 2 秒以内・GPS の速さ 1 km/h 以上の点）を、時定数「曲がり方をならす時間」の一次遅れでならす。
 * 4. 線（20261209-D01 から方位だけの予測）: 向き θ・曲がり方 ω（上限 ±最大の曲がり方）から、θ(t) = θ + ω·τ·(1 − e^(−t/τ))
 *    （τ = 曲がりが弱まる時間）で、予測する秒数 T まで 0.5 秒ごとの向きを出す（各区間の向きは間の真ん中の時刻の値）。
 *    その向きを、等しい長さの区間でつなぐ（速さは長さに使わない）。形の大きさは、先端が環（reachM。20261209-D02 から ARC は 4 つ目の距離環。
 *    North Up は 20261209-D03 から 3 つ目）に届くように合わせる。始まりは自機（今の Fix の位置）。推定した速さは「止まっているか」だけに使う。
 *    画面の HDG が HLD の間は描かない（NavEngine。20261209-D02）。
 *
 * 点の間が 10 秒を超えたら・時刻が戻ったら、推定をやり直す（向き・曲がり方も捨てる）。
 * 計算は tools/smooth_study.py の app_pred（同じ式）と同じ。
 */
class PredictLine {

    /** 1 つの軸のカルマンの状態（位置・速度と、2×2 の分散） */
    private class Axis(var x: Double, var v: Double, var p00: Double, var p01: Double, var p11: Double) {
        fun predict(dt: Double, q: Double) {
            x += v * dt
            val a00 = p00 + 2 * dt * p01 + dt * dt * p11
            val a01 = p01 + dt * p11
            p00 = a00 + q * dt * dt * dt / 3
            p01 = a01 + q * dt * dt / 2
            p11 += q * dt
        }

        /** 位置の測り z（分散 r）で直す */
        fun updatePos(z: Double, r: Double) {
            val s = p00 + r
            val k0 = p00 / s
            val k1 = p01 / s
            val y = z - x
            x += k0 * y
            v += k1 * y
            val n00 = p00 - k0 * p00
            val n01 = p01 - k0 * p01
            val n11 = p11 - k1 * p01
            p00 = n00; p01 = n01; p11 = n11
        }

        /** 速度の測り z（分散 r）で直す */
        fun updateVel(z: Double, r: Double) {
            val s = p11 + r
            val k0 = p01 / s
            val k1 = p11 / s
            val y = z - v
            x += k0 * y
            v += k1 * y
            val n00 = p00 - k0 * p01
            val n01 = p01 - k0 * p11
            val n11 = p11 - k1 * p11
            p00 = n00; p01 = n01; p11 = n11
        }
    }

    private var originLat = 0.0
    private var originLon = 0.0
    private var east: Axis? = null
    private var north: Axis? = null
    private var lastTimeMs: Long? = null

    /** 推定した速度の向き [°]（まだなければ null） */
    var headingDeg: Double? = null
        private set

    /** ならした曲がり方 [°/秒]（右回りが正） */
    var turnDegPerSec: Double = 0.0
        private set

    /** 推定した速さ [m/s]（まだなければ 0） */
    val speedMps: Double get() {
        val e = east ?: return 0.0
        val n = north ?: return 0.0
        return hypot(e.v, n.v)
    }

    fun reset() {
        east = null
        north = null
        lastTimeMs = null
        headingDeg = null
        turnDegPerSec = 0.0
    }

    /**
     * 点を 1 つ入れる。
     * @param q カルマンの q（反応の速さ。Tuning.PREDICT_RESPONSE_Q）
     * @param turnSmoothSec 曲がり方をならす時間 [秒]
     */
    fun update(fix: Fix, q: Double, turnSmoothSec: Double) {
        val prevT = lastTimeMs
        val gap = prevT == null || fix.timeMs < prevT || (fix.timeMs - prevT) / 1000.0 > Tuning.PREDICT_GAP_SEC
        val dt = if (prevT == null) 0.0 else (fix.timeMs - prevT) / 1000.0
        lastTimeMs = fix.timeMs
        val acc = fix.horizAccM?.toDouble()?.takeIf { it > 0 } ?: Tuning.PREDICT_POS_NO_ACC_M
        var rp = max(acc, Tuning.PREDICT_POS_MIN_SIGMA_M).let { it * it }
        val prevHeading = headingDeg
        val gpsKmh = (fix.speedMps ?: 0f).toDouble() * 3.6
        if (gap) {
            // やり直し: 今の位置を原点に、速度 0 から
            originLat = fix.lat
            originLon = fix.lon
            east = Axis(0.0, 0.0, rp, 0.0, Tuning.PREDICT_INIT_VEL_VAR)
            north = Axis(0.0, 0.0, rp, 0.0, Tuning.PREDICT_INIT_VEL_VAR)
            headingDeg = null
            if (prevT != null) turnDegPerSec = 0.0
        } else {
            val e = east!!
            val n = north!!
            val z = Geo.toEN(originLat, originLon, fix.lat, fix.lon)
            e.predict(dt, q)
            n.predict(dt, q)
            val d2 = (z.e - e.x) * (z.e - e.x) / (e.p00 + rp) + (z.n - n.x) * (z.n - n.x) / (n.p00 + rp)
            val g2 = Tuning.PREDICT_GATE * Tuning.PREDICT_GATE
            if (d2 > g2) rp *= d2 / g2
            e.updatePos(z.e, rp)
            n.updatePos(z.n, rp)
            val brg = fix.bearingDeg?.toDouble()
            val ba = fix.bearingAccDeg?.toDouble()?.takeIf { it > 0 }
            val v = (fix.speedMps ?: 0f).toDouble()
            if (brg != null && ba != null && ba <= Tuning.PREDICT_VEL_MAX_BEARING_ACC_DEG && v >= Tuning.PREDICT_VEL_MIN_SPEED_MPS) {
                val rv = max(Tuning.PREDICT_VEL_MIN_SIGMA_MPS, v * Math.toRadians(ba)).let { it * it }
                e.updateVel(v * sin(Math.toRadians(brg)), rv)
                n.updateVel(v * cos(Math.toRadians(brg)), rv)
            }
        }
        // 向き: GPS の速さ 1 km/h 以上・推定した速さ 0.3 m/s 以上の点だけで変える
        if (gpsKmh >= Tuning.TRACK_HEADING_MIN_KMH) {
            val e = east!!
            val n = north!!
            if (hypot(e.v, n.v) >= Tuning.PREDICT_HEADING_MIN_SPEED_MPS) headingDeg = Geo.normalize360(Math.toDegrees(atan2(e.v, n.v)))
        }
        // 曲がり方: 前の点と今の点の向きの差 ÷ 点の間（2 秒以内）を、一次遅れでならす
        val h = headingDeg
        if (!gap && h != null && prevHeading != null && dt > 0 && dt <= Tuning.PREDICT_TURN_MAX_DT_SEC && gpsKmh >= Tuning.TRACK_HEADING_MIN_KMH) {
            val r = angleDiff(h, prevHeading) / dt
            turnDegPerSec += (1 - exp(-dt / turnSmoothSec)) * (r - turnDegPerSec)
        }
    }

    /**
     * 予測の線（自機からの東・北 [m] の点と目印の点）。推定した速さが Tuning.PREDICT_MIN_SPEED_MPS 未満・向きがまだないときは null。
     * @param aheadSec 予測する秒数 [秒]（線の先端が何秒後の向きか）
     * @param decaySec 曲がりが弱まる時間 [秒]
     * @param maxTurnDegPerSec 曲がり方の上限 [°/秒]
     * @param reachM 線を届かせる環の半径 [m]（reachM(縮尺, 表示モード)。ARC は 4 つ目・North Up は 3 つ目の距離環）
     */
    fun path(aheadSec: Int, decaySec: Double, maxTurnDegPerSec: Double, reachM: Double): PredictPath? {
        val th = headingDeg ?: return null
        if (speedMps < Tuning.PREDICT_MIN_SPEED_MPS) return null
        val w = turnDegPerSec.coerceIn(-maxTurnDegPerSec, maxTurnDegPerSec)
        val pts = pathOf(th, w, aheadSec.toDouble(), decaySec, reachM)
        return PredictPath(
            pts, markIndices(aheadSec).filter { it < pts.size },
            headingDeg = th, endHeadingDeg = Geo.normalize360(headingAt(th, w, aheadSec.toDouble(), decaySec)), reachM = reachM,
        )
    }

    companion object {
        /** a − b を −180..180 に（tools/hdg_walk_study.py の ang と同じ） */
        fun angleDiff(a: Double, b: Double): Double {
            val x = (a - b + 180.0) % 360.0
            return (if (x < 0) x + 360.0 else x) - 180.0
        }

        /** 時刻 t [秒] の向き [°]（正規化しない）: th + w·τ·(1 − e^(−t/τ)) */
        fun headingAt(th: Double, w: Double, t: Double, decaySec: Double): Double = th + w * decaySec * (1 - exp(-t / decaySec))

        /**
         * 向き th [°]・曲がり方 w [°/秒] から aheadSec 秒先までの向きを、Tuning.PREDICT_STEP_SEC ごとの等しい長さの区間でつないだ点
         * （自機の (0, 0) を含む）。各区間の向きは、区間の真ん中の時刻の向き（曲がり方は時定数 decaySec で弱まる）。
         * 形の大きさは、先端が自機から reachM [m] になるように合わせる。ただし線の道のりは reachM の Tuning.PREDICT_MAX_PATH_TO_REACH 倍まで
         * （ぐるっと回って先端が自機の近くに戻る形では、環に届かない）
         */
        fun pathOf(th: Double, w: Double, aheadSec: Double, decaySec: Double, reachM: Double): List<EN> {
            val step = Tuning.PREDICT_STEP_SEC
            val unit = ArrayList<EN>()
            unit.add(EN(0.0, 0.0))
            var e = 0.0
            var n = 0.0
            var t = 0.0
            while (t < aheadSec - 1e-9) {
                val r = Math.toRadians(headingAt(th, w, t + step / 2, decaySec))
                e += sin(r)
                n += cos(r)
                t += step
                unit.add(EN(e, n))
            }
            val segs = unit.size - 1
            if (segs == 0) return unit
            val k = reachM / max(hypot(e, n), segs / Tuning.PREDICT_MAX_PATH_TO_REACH)
            return unit.map { EN(it.e * k, it.n * k) }
        }

        /**
         * 線を届かせる環の半径 [m]（20261209-D02 から）: ARC は 4 つ目の距離環（R4 = 距離環の間隔（縮尺の 1/2）× 4 = 縮尺の 2 倍）。
         * North Up は 20261209-D03 から 3 つ目の距離環（R3 = 縮尺の 1.5 倍。20261209-D02 は R4）。
         * 20261209-D01 は ARC が基準の距離環（縮尺）、North Up が方位サークル（縮尺の 1.5 倍）だった
         */
        fun reachM(rangeM: Double, mode: DisplayMode = DisplayMode.ARC): Double =
            rangeM / 2 * if (mode == DisplayMode.NORTH_UP) Tuning.PREDICT_REACH_RING_NORTH_UP else Tuning.PREDICT_REACH_RING

        /** 目印の点の間隔 [秒]（予測する秒数が 20 秒以下なら 5 秒、それより長いと 10 秒） */
        fun markIntervalSec(aheadSec: Int): Int =
            if (aheadSec <= Tuning.PREDICT_MARK_SWITCH_SEC) Tuning.PREDICT_MARK_SHORT_SEC else Tuning.PREDICT_MARK_LONG_SEC

        /** 目印の点の番号（pathOf の点の番号。5 秒ごと / 10 秒ごと、予測する秒数まで。点は時間で等分なので、時間の位置に置く） */
        fun markIndices(aheadSec: Int): List<Int> {
            val every = markIntervalSec(aheadSec)
            val perSec = (1 / Tuning.PREDICT_STEP_SEC).toInt()
            return (every..aheadSec step every).map { it * perSec }
        }

        /** 反応の速さの段（1〜5）のカルマンの q */
        fun qOf(response: Int): Double = Tuning.PREDICT_RESPONSE_Q[(response - 1).coerceIn(0, Tuning.PREDICT_RESPONSE_Q.size - 1)]

        /** 曲がり方の上限 [°/秒]: プリセットの元が歩行なら歩行の値、ほかは自動車の値 */
        fun maxTurnOf(base: TravelMode): Double =
            if (base == TravelMode.WALK) Tuning.WALK_PREDICT_MAX_TURN_DEG_S else Tuning.CAR_PREDICT_MAX_TURN_DEG_S
    }
}
