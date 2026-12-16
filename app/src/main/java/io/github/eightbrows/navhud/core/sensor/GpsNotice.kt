package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.record.RecState

/**
 * 位置のサービスの通知に出す状態（20261216-D04）。画面（NavViewModel）が決めて、サービスが通知の文にする。
 * foreground は画面が前にあるか、untilMs は裏で位置を取るのをやめる経過時間 [ms]（前にある・無制限のときは null）、
 * unlimited は裏で無制限に取っているか、rec は軌跡の記録の状態
 */
data class GpsNoticeState(
    val foreground: Boolean = true,
    val untilMs: Long? = null,
    val unlimited: Boolean = false,
    val rec: RecState = RecState.IDLE,
)

/** 通知の文の種類 */
sealed interface GpsNoticeText {
    /** 前にあるとき: 「位置を取得中」 */
    data object Foreground : GpsNoticeText

    /** 裏で時間を決めて取っているとき: 「裏で位置を取得中（あと 1:45 で停止）」。leftSec は残りの秒（STEP_SEC 刻みに切り上げ） */
    data class Background(val leftSec: Int) : GpsNoticeText

    /** 裏で無制限に取っているとき: 「裏で位置を取得中（止めるまで続けます）」 */
    data object Unlimited : GpsNoticeText
}

/**
 * 通知の文の決まり（20261216-D04）。Android に依存しない。
 * 残りの時間は 1 秒ごとには変えず、STEP_SEC（15 秒）刻みに切り上げて出す（通知を直すのも、その刻みが変わるときだけ）。
 * 記録中・一時停止中は、どの文にも「記録中」「記録を一時停止中」を足す（足すのは呼ぶ側。rec を見る）
 */
object GpsNotice {

    val STEP_SEC: Int = Tuning.GPS_NOTICE_STEP_SEC

    fun text(s: GpsNoticeState, nowMs: Long): GpsNoticeText = when {
        s.foreground -> GpsNoticeText.Foreground
        s.unlimited || s.untilMs == null -> GpsNoticeText.Unlimited
        else -> GpsNoticeText.Background(leftSec((s.untilMs - nowMs).coerceAtLeast(0L)))
    }

    /** 残り [ms] を STEP_SEC 刻みに切り上げた秒 */
    fun leftSec(leftMs: Long): Int {
        val stepMs = STEP_SEC * 1000L
        return (((leftMs + stepMs - 1) / stepMs) * STEP_SEC).toInt()
    }

    /** 次に文が変わるまで [ms]（残りの時間を出しているときだけ。ほかは null で、状態が変わるまで直さない） */
    fun nextChangeInMs(s: GpsNoticeState, nowMs: Long): Long? {
        if (s.foreground || s.unlimited) return null
        val left = (s.untilMs ?: return null) - nowMs
        if (left <= 0) return null
        val stepMs = STEP_SEC * 1000L
        // 切り上げた値が 1 つ下の刻みに変わるまで
        return (left - 1) % stepMs + 1
    }

    /** 「1:45」の形（分:秒） */
    fun minSec(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
}
