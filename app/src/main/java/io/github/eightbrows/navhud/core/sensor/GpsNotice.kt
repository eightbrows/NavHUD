package io.github.eightbrows.navhud.core.sensor

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.record.RecState
import java.util.Locale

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

/** 通知の上段（位置取得のこと。20261216-D06） */
sealed interface GpsNoticeTop {
    /** 「位置取得中 ・ アプリ終了まで」（前にいる・裏で無制限） */
    data object UntilExit : GpsNoticeTop

    /** 「位置取得中 ・ 04:45後に停止」（裏で時間あり。20261216-D07 で短くした）。leftSec は残りの秒（STEP_SEC 刻みに切り上げ） */
    data class Left(val leftSec: Int) : GpsNoticeTop
}

/** 通知の上段と下段（20261216-D06）。下段は記録のことだけ（記録なし・記録中・一時停止中。記録の時間は出さない） */
data class GpsNoticeLines(val top: GpsNoticeTop, val rec: RecState)

/**
 * 通知の文の決まり（20261216-D04。D05 で 2 行、D06 から上段は位置取得・下段は記録）。Android に依存しない。
 *
 * | 状態 | 上段 |
 * |---|---|
 * | 前にいる / 裏で無制限 | 位置取得中 ・ アプリ終了まで |
 * | 裏で時間あり | 位置取得中 ・ 04:45後に停止（20261216-D07。分・秒とも 2 桁） |
 *
 * 下段は「記録なし」「記録中」「一時停止中」のどれか。
 * 残りの時間は 1 秒ごとには変えず、STEP_SEC（15 秒）刻みに切り上げて出す。通知を書き換えるのは、その刻みが変わるときと、
 * 状態（前・裏・記録）が変わるときだけ
 */
object GpsNotice {

    val STEP_SEC: Int = Tuning.GPS_NOTICE_STEP_SEC

    fun lines(s: GpsNoticeState, nowMs: Long): GpsNoticeLines =
        GpsNoticeLines(leftSecOrNull(s, nowMs)?.let { GpsNoticeTop.Left(it) } ?: GpsNoticeTop.UntilExit, s.rec)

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

    /** 「01:45」の形（分:秒。分・秒とも 2 桁。20261216-D07） */
    fun minSec(sec: Int): String = String.format(Locale.ROOT, "%02d:%02d", sec / 60, sec % 60)
}
