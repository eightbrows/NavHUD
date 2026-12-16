package io.github.eightbrows.navhud.core.sensor

/**
 * LIVE で画面が裏に回ったあとも位置を取り続ける決まり（20261216-D03。設定「裏に回ったあとも位置を取る時間」backgroundGpsSec）。
 * 時刻は端末の経過時間 [ms]（眠っている間も進む時計）。Android に依存しない。
 *
 * - 前にある間は取る
 * - 裏に回ったら（HOME・ほかのアプリ・画面を消した）、設定の秒数のあいだ取り続ける。0（「しない」）はすぐやめる。
 *   負（「無制限」。20261216-D04）は、閉じる・REPLAY に切り替える・通知の「終了」（どれも stopNow か呼ぶ側の止め）まで続ける
 * - その間に前に戻ったら、そのまま続ける（やめない・付け直さない）
 * - アプリを閉じたとき（「戻る」で閉じた・最近のアプリの一覧から消した・通知の「終了」）は、待たずにすぐやめる（stopNow）
 *
 * LIVE か・位置の許可があるかは、呼ぶ側（NavViewModel）が見る（LIVE から REPLAY に切り替えたら、そこですぐやめる）
 */
class BackgroundGps {

    /** 前にあるか */
    var foreground: Boolean = false
        private set

    /** 裏に回ったあと、位置を取るのをやめる時刻。前にある間・まだ前に来ていない・閉じたあとは null。無制限は Long.MAX_VALUE */
    private var untilMs: Long? = null

    /** 裏で、無制限に取り続けているか（20261216-D04） */
    val unlimited: Boolean get() = !foreground && untilMs == UNLIMITED

    /** 前に来た（onStart） */
    fun onForeground() {
        foreground = true
        untilMs = null
    }

    /** 裏に回った（onStop）。keepSec は設定の秒数（0 はすぐやめる。負は無制限） */
    fun onBackground(nowMs: Long, keepSec: Int) {
        foreground = false
        untilMs = if (keepSec < 0) UNLIMITED else nowMs + keepSec * 1000L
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

    /** 裏で取り続けている間の、やめるまでの残り [ms]。前にある・取っていない・無制限のときは null */
    fun remainingMs(nowMs: Long): Long? = if (foreground || unlimited) null else untilMs?.let { it - nowMs }?.takeIf { it > 0 }

    private companion object {
        const val UNLIMITED = Long.MAX_VALUE
    }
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
