package io.github.eightbrows.navhud.core.sensor

/**
 * LIVE で画面が裏に回ったあとも位置を取り続ける決まり（20261216-D03。設定「裏に回ったあとも位置を取る時間」backgroundGpsSec）。
 * 時刻は端末の経過時間 [ms]（眠っている間も進む時計）。Android に依存しない。
 *
 * - 前にある間は取る
 * - 裏に回ったら（HOME・ほかのアプリ・画面を消した）、設定の秒数のあいだ取り続ける。0（「しない」）はすぐやめる
 * - その間に前に戻ったら、そのまま続ける（やめない・付け直さない）
 * - アプリを閉じたとき（「戻る」で閉じた・最近のアプリの一覧から消した）は、待たずにすぐやめる（stopNow）
 *
 * LIVE か・位置の許可があるかは、呼ぶ側（NavViewModel）が見る（LIVE から REPLAY に切り替えたら、そこですぐやめる）
 */
class BackgroundGps {

    /** 前にあるか */
    var foreground: Boolean = false
        private set

    /** 裏に回ったあと、位置を取るのをやめる時刻。前にある間・まだ前に来ていない・閉じたあとは null */
    private var untilMs: Long? = null

    /** 前に来た（onStart） */
    fun onForeground() {
        foreground = true
        untilMs = null
    }

    /** 裏に回った（onStop）。keepSec は設定の秒数（0 はすぐやめる） */
    fun onBackground(nowMs: Long, keepSec: Int) {
        foreground = false
        untilMs = nowMs + keepSec.coerceAtLeast(0) * 1000L
    }

    /** アプリを閉じた: 待たずにすぐやめる */
    fun stopNow() {
        foreground = false
        untilMs = null
    }

    /** 今、位置を取るか */
    fun wanted(nowMs: Long): Boolean = foreground || untilMs?.let { nowMs < it } == true

    /**
     * 位置のサービスをどうするか。live は LIVE か、granted は位置の許可（正確な位置）があるか。
     * 始める（START）のは前にあるときだけ。裏で時間の中なら続ける（KEEP。裏からは始めない）。ほかは止める（STOP）
     */
    fun action(live: Boolean, granted: Boolean, nowMs: Long): GpsAction = when {
        !live || !granted || !wanted(nowMs) -> GpsAction.STOP
        foreground -> GpsAction.START
        else -> GpsAction.KEEP
    }

    /** 裏で取り続けている間の、やめるまでの残り [ms]。前にある・取っていないときは null */
    fun remainingMs(nowMs: Long): Long? = if (foreground) null else untilMs?.let { it - nowMs }?.takeIf { it > 0 }
}

/** 位置のサービスをどうするか（BackgroundGps.action） */
enum class GpsAction {
    /** 始める（動いていればそのまま） */
    START,

    /** 裏で続ける（動いているサービスをそのまま。始めはしない） */
    KEEP,

    /** 止める */
    STOP,
}
