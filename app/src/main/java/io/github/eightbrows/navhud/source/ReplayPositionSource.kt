package io.github.eightbrows.navhud.source

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.PositionSource
import io.github.eightbrows.navhud.core.replay.ReplayClock
import io.github.eightbrows.navhud.core.replay.ReplayPlayer
import io.github.eightbrows.navhud.core.replay.SeekResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * track.csv のリプレイ（§6.7）。元の時刻間隔どおりに Fix を流す。
 * 送出は clock（トラック時刻）を基準にするので、欠損区間では Fix が来ずに時計だけ進む。倍速は clock の速さで変える。
 * 操作は再生 / 一時停止（clock の play / pause）、倍速（clock の setSpeed）、シーク（seek）。
 */
class ReplayPositionSource(
    track: List<Fix>,
    val clock: ReplayClock,
    private val pollMs: Long = POLL_MS,
) : PositionSource {

    private val player = ReplayPlayer(track)

    init {
        player.startMs?.let(clock::seek)
    }

    val startMs: Long? get() = player.startMs

    /** 最後の Fix の時刻。 */
    val endMs: Long? get() = player.endMs

    /** 全部出し終わったか。 */
    val finished: Boolean get() = player.finished

    /** 最後の Fix を出したら完了する。一時停止中は何も出さずに待つ。1回だけ collect すること。 */
    override val fixes: Flow<Fix> = flow {
        while (!player.finished) {
            player.due(clock.nowMs()).forEach { emit(it) }
            if (!player.finished) delay(pollMs)
        }
    }

    /**
     * 刻み（pollMs）ごとに、出すべき Fix をまとめて流す（倍速でも画面の更新は刻みごとに1回）。
     * 出し終わっても終わらずに待つ（シークで戻せるように）。1回だけ collect すること。
     * 再生していない間（一時停止・LIVE・裏に回した間）は、出すべき Fix を出したあと、刻みを止めて再生を始めるまで待つ
     * （止まっている時計では新しく出す Fix がないので、出すものと順は同じ。読み込んだ直後の最初の点・一時停止した時刻までの点は、待つ前に出す）
     */
    val batches: Flow<List<Fix>> = flow {
        while (true) {
            val due = player.due(clock.nowMs())
            if (due.isNotEmpty()) emit(due)
            if (clock.playing) delay(pollMs) else clock.playingFlow.first { it }
        }
    }

    /**
     * シーク: トラック時刻を trackMs にする。シーク先の Fix と、前方へのシークで飛ばした Fix を返す。
     * 最後の点までシークしたら、再生中でも時計を止める（もう出す点がないのに時計だけ進んで NO FIX にならないように。20261219-D01）
     */
    fun seek(trackMs: Long): SeekResult {
        if (endMs.let { it != null && trackMs >= it }) clock.pause()
        clock.seek(trackMs)
        return player.seek(trackMs)
    }

    companion object {
        const val POLL_MS = Tuning.REPLAY_POLL_MS
    }
}
