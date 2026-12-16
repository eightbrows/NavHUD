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

/**
 * 通知の 2 行目の部品（20261216-D05）。呼ぶ側が文にして「 ・ 」でつなぐ（1 行目はいつも「位置取得中」）
 */
sealed interface GpsNoticePart {
    /** 「記録なし」 */
    data object NoRecord : GpsNoticePart

    /** 「記録中」 */
    data object Recording : GpsNoticePart

    /** 「記録を一時停止中」 */
    data object Paused : GpsNoticePart

    /** 「終了を押すまで」（記録中で、前にいる・裏で無制限のとき） */
    data object UntilExit : GpsNoticePart

    /** 「あと 4:45 で停止」。leftSec は残りの秒（STEP_SEC 刻みに切り上げ） */
    data class Left(val leftSec: Int) : GpsNoticePart
}

/**
 * 通知の文の決まり（20261216-D04。20261216-D05 から 2 行）。Android に依存しない。
 * 1 行目はいつも「位置取得中」。2 行目は記録の状態と、裏で時間を決めて取っているかで作り分ける:
 *
 * | 状態 | 2 行目 |
 * |---|---|
 * | 記録していない・前にいる / 無制限 | 記録なし |
 * | 記録していない・裏で時間あり | あと 4:45 で停止 |
 * | 記録中・裏で時間あり | 記録中 ・ あと 4:45 で停止 |
 * | 記録中・前にいる / 無制限 | 記録中 ・ 終了を押すまで |
 * | 一時停止中 | 記録を一時停止中（裏で時間ありなら「 ・ あと 4:45 で停止」を続ける） |
 *
 * 残りの時間は 1 秒ごとには変えず、STEP_SEC（15 秒）刻みに切り上げて出す（通知を直すのも、その刻みが変わるときだけ）
 */
object GpsNotice {

    val STEP_SEC: Int = Tuning.GPS_NOTICE_STEP_SEC

    /** 2 行目の部品（並びのとおりにつなぐ） */
    fun line(s: GpsNoticeState, nowMs: Long): List<GpsNoticePart> {
        val left = leftSecOrNull(s, nowMs)?.let { GpsNoticePart.Left(it) }
        return when (s.rec) {
            RecState.IDLE -> listOf(left ?: GpsNoticePart.NoRecord)
            RecState.RECORDING -> listOf(GpsNoticePart.Recording, left ?: GpsNoticePart.UntilExit)
            RecState.PAUSED -> listOfNotNull(GpsNoticePart.Paused, left)
        }
    }

    /** 裏で時間を決めて取っているときの残りの秒（STEP_SEC 刻みに切り上げ）。前にいる・無制限なら null */
    private fun leftSecOrNull(s: GpsNoticeState, nowMs: Long): Int? {
        if (s.foreground || s.unlimited) return null
        val until = s.untilMs ?: return null
        return leftSec((until - nowMs).coerceAtLeast(0L))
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
