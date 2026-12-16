package io.github.eightbrows.navhud.core.record

import io.github.eightbrows.navhud.core.sensor.GpsAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 軌跡の記録の状態（20261216-D04） */
enum class RecState {
    /** 記録していない */
    IDLE,

    /** 記録中（受け取った位置を書く） */
    RECORDING,

    /** 一時停止中（書かない。時間も数えない） */
    PAUSED,
}

/** 記録のボタンを押したときに出す一覧の行 */
enum class RecMenu { PAUSE, RESUME, STOP_SAVE, CANCEL }

/** 記録を止めた結果: 点があれば保存（points は書いた点の数）、なければファイルを残さない */
sealed interface RecStop {
    data class Saved(val points: Int) : RecStop
    data object Empty : RecStop
}

/**
 * 軌跡の記録の決まり（20261216-D04）。Android に依存しない。時刻は端末の経過時間 [ms]（眠っている間も進む時計）を渡す。
 *
 * - 記録できるのは LIVE のときだけ（REPLAY ではボタンを押せない。canStart）
 * - 「■」（記録していない）を押すと始める。記録中・一時停止中に押すと一覧（menu）を出す
 * - 記録中は受け取った位置を 1 点ずつ書く（accepts）。一時停止の間は書かず、時間（elapsedMs）も数えない
 * - 位置のサービス（GPS）が止まるときは、記録も止めて保存する（stopsWith）。LIVE から REPLAY に切り替えた・「戻る」2 回で閉じた・
 *   最近のアプリの一覧から消した・通知の「終了」・裏の時間が過ぎた、はどれも GPS が止まるときなので、ここで 1 つにまとめる
 * - 点が 1 つもないまま止めたときは、ファイルを残さない（RecStop.Empty）
 */
class TrackRecording {

    var state: RecState = RecState.IDLE
        private set

    /** 記録を始めた端末の時刻 [ms]（ファイルの名前に使う）。記録していなければ null */
    var startedWallMs: Long? = null
        private set

    /** 書いた点の数 */
    var points: Int = 0
        private set

    /** 今の記録中の区間より前の、記録中だった時間の合計 [ms] */
    private var doneMs = 0L

    /** 今の記録中の区間を始めた経過時間 [ms]（一時停止中・記録していないなら null） */
    private var runSinceMs: Long? = null

    /** 記録を始められるか（記録していない・LIVE） */
    fun canStart(live: Boolean): Boolean = live && state == RecState.IDLE

    /** 始める（記録していないときだけ）。始めたら true */
    fun start(nowMs: Long, wallMs: Long): Boolean {
        if (state != RecState.IDLE) return false
        state = RecState.RECORDING
        startedWallMs = wallMs
        points = 0
        doneMs = 0L
        runSinceMs = nowMs
        return true
    }

    /** 一時停止（記録中のときだけ） */
    fun pause(nowMs: Long) {
        if (state != RecState.RECORDING) return
        doneMs += nowMs - (runSinceMs ?: nowMs)
        runSinceMs = null
        state = RecState.PAUSED
    }

    /** 再開（一時停止中のときだけ） */
    fun resume(nowMs: Long) {
        if (state != RecState.PAUSED) return
        runSinceMs = nowMs
        state = RecState.RECORDING
    }

    /** 止める（記録していなければ null）。点があれば保存、なければファイルを残さない */
    fun stop(): RecStop? {
        if (state == RecState.IDLE) return null
        val n = points
        state = RecState.IDLE
        startedWallMs = null
        points = 0
        doneMs = 0L
        runSinceMs = null
        return if (n > 0) RecStop.Saved(n) else RecStop.Empty
    }

    /** 受け取った位置を書くか（記録中だけ） */
    fun accepts(): Boolean = state == RecState.RECORDING

    /** 1 点書いた */
    fun onWritten() {
        points++
    }

    /** 位置のサービスがこうなるとき、記録を止めて保存するか（GPS が止まるとき） */
    fun stopsWith(action: GpsAction): Boolean = state != RecState.IDLE && action == GpsAction.STOP

    /** 記録を始めてからの時間 [ms]（一時停止の間は数えない） */
    fun elapsedMs(nowMs: Long): Long = doneMs + (runSinceMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L)

    /** 記録のボタンを押したときの一覧（記録していなければ空。押すと始める） */
    fun menu(): List<RecMenu> = when (state) {
        RecState.IDLE -> emptyList()
        RecState.RECORDING -> listOf(RecMenu.PAUSE, RecMenu.STOP_SAVE, RecMenu.CANCEL)
        RecState.PAUSED -> listOf(RecMenu.RESUME, RecMenu.STOP_SAVE, RecMenu.CANCEL)
    }

    /** 時間の表示が次に変わるまで [ms]（記録中だけ。ほかは null で、変わらない） */
    fun nextChangeInMs(nowMs: Long): Long? =
        if (state == RecState.RECORDING) 1000L - elapsedMs(nowMs) % 1000L else null

    companion object {
        /** 記録のボタンの記号 */
        const val MARK_IDLE = "■"
        const val MARK_RECORDING = "●"
        const val MARK_PAUSED = "‖"

        fun mark(state: RecState): String = when (state) {
            RecState.IDLE -> MARK_IDLE
            RecState.RECORDING -> MARK_RECORDING
            RecState.PAUSED -> MARK_PAUSED
        }

        /** 記録の時間の文字（「12:34」。1 時間からは「1:02:03」） */
        fun duration(ms: Long): String {
            val s = (ms / 1000L).coerceAtLeast(0L)
            val h = s / 3600
            val m = s / 60 % 60
            val sec = s % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
        }

        /**
         * 記録のボタンの文字: 記録していなければ「■」、記録中・一時停止中は「● 12:34」「‖ 12:34」。
         * withTime が false（狭い画面で時間が入らない）なら記号だけ
         */
        fun label(state: RecState, elapsedMs: Long, withTime: Boolean): String =
            if (state == RecState.IDLE || !withTime) mark(state) else "${mark(state)} ${duration(elapsedMs)}"

        private val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

        /** 記録のファイルの名前（記録を始めた日時。例: navhud_20261216_094105.csv） */
        fun fileName(startedWallMs: Long, zone: ZoneId): String =
            "navhud_" + FILE_TIME.format(Instant.ofEpochMilli(startedWallMs).atZone(zone)) + ".csv"
    }
}
