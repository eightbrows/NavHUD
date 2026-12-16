package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import kotlin.math.abs

/**
 * 高度の表示（20261210-D03）の設定（移動のプリセットの値）。Android に依存しない。見た目だけで、HDG・GS・ETA・AUTO 縮尺・到達の判定には使わない。
 * - on: 全体の ON / OFF（初期値はどのプリセットも OFF）
 * - 部品の ON / OFF: テープ（目盛りと中央の枠）・V/S のバー・矢印・WP の標高の印・地表面・海面・地面に近づいたときの色（これだけ初期値 OFF）
 * - 目盛り: 自動（auto）/ 手動。手動の幅 spanM（AltTape.MANUAL_SPAN_CHOICES_M から選ぶ。下限 10 m）、自動の最小の幅 minSpanM と秒数 autoSec
 *   （テープ全体の幅 [m]。最小の幅は AltTape.SPAN_CHOICES_M から選ぶ）
 * - 矢印の秒数 arrowSec、V/S のバーの振れ幅 vsFullMps（バーが端まで伸びる V/S [m/s]）、警告の高さ warnM（AGL がこれ未満で地表面の線を赤）
 */
data class AltTapeConfig(
    val on: Boolean = false,
    val tape: Boolean = true,
    val vsBar: Boolean = true,
    val arrow: Boolean = true,
    val wpMark: Boolean = true,
    val ground: Boolean = true,
    val sea: Boolean = true,
    val warn: Boolean = false,
    val auto: Boolean = true,
    val minSpanM: Int = Tuning.CAR_ALT_TAPE_MIN_SPAN_M,
    val autoSec: Int = Tuning.CAR_ALT_TAPE_AUTO_SEC,
    val spanM: Int = Tuning.CAR_ALT_TAPE_SPAN_M,
    val arrowSec: Int = Tuning.ALT_TAPE_ARROW_SEC,
    val vsFullMps: Double = Tuning.CAR_ALT_TAPE_VS_FULL_MPS,
    val warnM: Int = Tuning.ALT_TAPE_WARN_M,
) {
    companion object {
        /**
         * 自動車の初期値（20261216-D11 に実機の設定にした）: 全体 ON・V/S のバーと矢印は OFF・ほかの部品と地面に近づいたときの色は ON・
         * 目盛り 手動 20 m（自動の最小 50 m・30 秒）・矢印 10 秒・振れ幅 2 m/s・警告 30 m。
         * 前は 全体 OFF・部品は ON（地面に近づいたときの色だけ OFF）・目盛り 自動・手動 100 m
         */
        val CAR = AltTapeConfig(
            // 20261216-D11: 実機の設定にした（全体 ON・V/S のバーと矢印は OFF・地面に近づいたときの色 ON・目盛りは手動 20 m）
            on = true,
            vsBar = false,
            arrow = false,
            warn = true,
            auto = false,
        )

        /** 歩行の初期値: 自動車と同じで、最小 20 m・60 秒・手動 50 m・振れ幅 0.5 m/s */
        val WALK = AltTapeConfig(
            minSpanM = Tuning.WALK_ALT_TAPE_MIN_SPAN_M,
            autoSec = Tuning.WALK_ALT_TAPE_AUTO_SEC,
            spanM = Tuning.WALK_ALT_TAPE_SPAN_M,
            vsFullMps = Tuning.WALK_ALT_TAPE_VS_FULL_MPS,
        )

        /**
         * 航空機の初期値（20261212-D08）: 全体 ON・地面に近づいたときの色も ON。20261210-D03 のレポートの「航空機のおすすめの値」
         * （目盛り 自動・最小 200 m・30 秒・手動 1000 m・矢印 10 秒・振れ幅 10 m/s・警告 150 m）
         */
        val AIR = AltTapeConfig(
            on = true,
            warn = true,
            minSpanM = Tuning.AIR_ALT_TAPE_MIN_SPAN_M,
            autoSec = Tuning.AIR_ALT_TAPE_AUTO_SEC,
            spanM = Tuning.AIR_ALT_TAPE_SPAN_M,
            vsFullMps = Tuning.AIR_ALT_TAPE_VS_FULL_MPS,
            warnM = Tuning.AIR_ALT_TAPE_WARN_M,
        )
    }
}

/**
 * 高度のテープの塗り（地表面の茶・海面の青）の濃さ（20261212-D07。共通の値。選べる値はボタンの不透明度と同じ。初期値 100% は不透明）。
 * 20261212-D08 から % がそのまま不透明度（100% は不透明・50% は半分。茶も青も同じ）。D07 の「60% が D06 と同じ濃さ」はやめた
 */
object AltFill {
    const val DEFAULT_PCT = 100

    val CHOICES_PCT: List<Int> = Tuning.PCT_CHOICES

    /** pct の濃さの不透明度（0〜1） */
    fun alpha(pct: Int): Float = pct.coerceIn(0, 100) / 100f
}

/** 高度の表示の決まり（20261210-D03）。Android に依存しない */
object AltTape {
    /** テープ全体の幅の選べる値 [m]（自動の最小の幅・自動で選ぶ幅） */
    val SPAN_CHOICES_M: List<Int> = Tuning.ALT_TAPE_SPAN_CHOICES_M

    /** 手動の幅の選べる値 [m]（20261215-D01 から 10 m からで、自動の幅の選べる値に 10 m を足したもの） */
    val MANUAL_SPAN_CHOICES_M: List<Int> = Tuning.ALT_TAPE_MANUAL_SPAN_CHOICES_M

    /** 手動の幅の保存の値を読む: 下限 10 m より小さい値は 10 m、ほかは選べる値ならそのまま・選べない値なら def（20261215-D01） */
    fun readManualSpanM(v: Int, def: Int): Int = if (v < MANUAL_SPAN_CHOICES_M.first()) MANUAL_SPAN_CHOICES_M.first() else if (v in MANUAL_SPAN_CHOICES_M) v else def

    /** 自動の秒数の選べる値 [秒]（10〜120・10 秒刻み） */
    val AUTO_SEC_CHOICES: List<Int> = (10..120 step 10).toList()

    /** 矢印の秒数の選べる値 [秒]（5〜30・5 秒刻み） */
    val ARROW_SEC_CHOICES: List<Int> = (5..30 step 5).toList()

    /** V/S のバーの振れ幅の選べる値 [m/s]（0.2〜20） */
    val VS_FULL_CHOICES_MPS: List<Double> = Tuning.ALT_TAPE_VS_FULL_CHOICES_MPS

    /** 警告の高さの選べる値 [m]（10〜500） */
    val WARN_CHOICES_M: List<Int> = Tuning.ALT_TAPE_WARN_CHOICES_M

    /**
     * 目盛りの自動で要る幅: テープの半分の幅 ≥ max(最小の幅 ÷ 2、|V/S| × 自動の秒数) となる、いちばん小さい選べる幅（全体の幅 [m]）。
     * 選べる幅でいちばん大きい値でも足りなければ、いちばん大きい値
     * @param vsMps V/S [m/s]（null は 0 として数える）
     */
    fun neededSpanM(minSpanM: Int, autoSec: Int, vsMps: Double?): Int {
        val half = maxOf(minSpanM / 2.0, abs(vsMps ?: 0.0) * autoSec)
        return SPAN_CHOICES_M.firstOrNull { it / 2.0 >= half } ?: SPAN_CHOICES_M.last()
    }

    /** 矢印の先の高度 [m] = 高度 + V/S × 矢印の秒数。V/S がなければ null */
    fun arrowTipM(altM: Double, vsMps: Double?, arrowSec: Int): Double? = vsMps?.let { altM + it * arrowSec }

    /** V/S のバーの長さ（−1〜1。テープの半分の高さに対する割合）: V/S ÷ 振れ幅を端で止める */
    fun vsBarRatio(vsMps: Double, fullMps: Double): Double = if (!(fullMps > 0.0)) 0.0 else (vsMps / fullMps).coerceIn(-1.0, 1.0)

    /**
     * 地表面の線の色（地面に近づいたときの色が ON のとき）: AGL が警告の高さ未満なら WARNING（赤）、
     * そうでなく矢印の先（高度 + V/S × 矢印の秒数）が地表面に届けば CAUTION（黄）、どちらでもなければ NORMAL（茶色）
     */
    fun groundInk(c: AltTapeConfig, altM: Double, aglM: Double, vsMps: Double?): GroundInk {
        if (!c.warn) return GroundInk.NORMAL
        if (aglM < c.warnM) return GroundInk.WARNING
        val tip = arrowTipM(altM, vsMps, c.arrowSec) ?: return GroundInk.NORMAL
        return if (tip <= altM - aglM) GroundInk.CAUTION else GroundInk.NORMAL
    }
}

/** 地表面の線の色（20261210-D03）: 茶色・黄（矢印の先が地表面に届く）・赤（AGL が警告の高さ未満） */
enum class GroundInk { NORMAL, CAUTION, WARNING }

/**
 * 高度の表示の状態（NavState。20261210-D03）: テープ全体の幅 [m]（自動は AltTapeSpan が選んだ値）、足元の地面の標高 [m]（高度 − AGL。
 * 標高のデータがなければ null）、次の WP の標高 [m]（WP の値、なければ標高のデータのその地点の値。どちらもなければ null）。
 * 全体が OFF なら NavState.altTape は null。高度・V/S・AGL は数値の欄と同じ NavState の値を使う
 */
data class AltTapeState(val spanM: Int, val groundM: Double?, val wpElevM: Double?)

/**
 * 目盛りの自動の幅の選び方（20261210-D03）: 要る幅（AltTape.neededSpanM）が今の幅より大きければすぐその幅にする。
 * 小さい状態が shrinkHoldMs 続いたら小さくする（その間に要った幅のいちばん大きい値に）。過去の点だけを使う（今の V/S と今までの値・時刻）。
 * シーク・測り直しで reset する
 */
class AltTapeSpan(private val shrinkHoldMs: Long = Tuning.ALT_TAPE_SHRINK_HOLD_SEC * 1000L) {
    /** 今の幅 [m]（null はまだない） */
    var spanM: Int? = null
        private set

    private var smallSince: Long? = null
    private var smallMax: Int = 0

    fun reset() {
        spanM = null
        smallSince = null
        smallMax = 0
    }

    fun update(neededM: Int, nowMs: Long): Int {
        val cur = spanM
        if (cur == null || neededM >= cur) {
            spanM = neededM
            smallSince = null
            return neededM
        }
        val since = smallSince
        if (since == null) {
            smallSince = nowMs
            smallMax = neededM
        } else {
            smallMax = maxOf(smallMax, neededM)
            if (nowMs - since >= shrinkHoldMs) {
                spanM = smallMax
                smallSince = null
            }
        }
        return spanM!!
    }
}
