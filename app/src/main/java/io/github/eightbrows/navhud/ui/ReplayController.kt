package io.github.eightbrows.navhud.ui

import android.net.Uri
import android.os.SystemClock
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.io.FileKindException
import io.github.eightbrows.navhud.core.io.SessionZipError
import io.github.eightbrows.navhud.core.io.SessionZipException
import io.github.eightbrows.navhud.core.io.StepsStatus
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.StepsTimeline
import io.github.eightbrows.navhud.core.nav.Trail
import io.github.eightbrows.navhud.core.replay.AutoPauseNotice
import io.github.eightbrows.navhud.core.replay.ReplayClock
import io.github.eightbrows.navhud.core.replay.ReplaySpeed
import io.github.eightbrows.navhud.core.view.LoadSummary
import io.github.eightbrows.navhud.source.LoadedTrack
import io.github.eightbrows.navhud.source.MslAltitude
import io.github.eightbrows.navhud.source.OpenedTrack
import io.github.eightbrows.navhud.source.ReplayPositionSource
import io.github.eightbrows.navhud.source.ZipSessions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** リプレイのファイルと進み具合（NavState の外の、確認用画面のための情報）。 */
data class ReplayUiState(
    val fileName: String? = null,
    /** ファイルの名前だけ（zip でもセッションを付けない）と、zip のセッションの名前（ファイルの画面に出す） */
    val file: String? = null,
    val session: String? = null,
    val fixCount: Int = 0,
    val skippedLines: Int = 0,
    val loading: Boolean = false,
    val finished: Boolean = false,
    val message: UiText? = null,
    /** 倍速（×1 / ×2 / ×5 / ×10 / ×30） */
    val speed: Int = 1,
    /** トラックの最初と最後の時刻（シークバーの範囲） */
    val startMs: Long? = null,
    val endMs: Long? = null,
    /** zip を開いて、セッションを選んでもらっているところ（一覧を出す）。選ぶか閉じるまで */
    val sessions: ZipSessions? = null,
) {
    val ready: Boolean get() = fileName != null && !loading
}

/** 再生（REPLAY）の係: 軌跡のファイル（track.csv・GpsLogger の zip）を開く・外す、再生・停止・倍速・シーク */
class ReplayController(private val core: NavCore, private val files: OpenedFiles) {

    private val store get() = files.tracks
    private val clock = ReplayClock { SystemClock.elapsedRealtime() }
    private var source: ReplayPositionSource? = null
    private var fixJob: Job? = null

    private val _replay = MutableStateFlow(ReplayUiState())
    val state: StateFlow<ReplayUiState> = _replay.asStateFlow()

    /** 再生中に画面が裏に回って一時停止になったことの知らせ（core の AutoPauseNotice） */
    val autoPause = AutoPauseNotice()

    /** 知らせ始めた時刻（端末の経過時間。知らせていなければ null）。再生ボタンはこれを見て点滅する（光る・消えるは画面の側で数える） */
    private val _autoPauseSince = MutableStateFlow<Long?>(null)
    val autoPauseSince: StateFlow<Long?> = _autoPauseSince.asStateFlow()

    /** 画面が裏に回った: 一時停止にする（今までどおり）。再生していたら、戻ったときに知らせる */
    fun onBackground(nowMs: Long) {
        autoPause.onBackground(wasPlaying = (clock.playing || held) && source != null && core.kind == SourceKind.REPLAY, nowMs = nowMs)
        _autoPauseSince.value = autoPause.sinceMs
        pause()
    }

    /** 画面が前に戻った: 裏に回ったときに止めていたら、ここから知らせる */
    fun onForeground(nowMs: Long) {
        autoPause.onForeground(nowMs)
        _autoPauseSince.value = autoPause.sinceMs
    }

    /** 知らせをやめる（再生を押した・LIVE に切り替えた・ほかの軌跡を読み込んだ） */
    fun clearAutoPause() {
        autoPause.clear()
        _autoPauseSince.value = null
    }

    /** 再生中にコマ送り（スライダーの長押し）を始めたので、指を離すまで時計だけ止めている（画面の再生ボタンは再生中のまま） */
    private var held = false

    /** WP の音を鳴らすのは ×1 で再生中だけ（一時停止・コマ送り・×2 以上では鳴らさない）。時計を動かす・止める・速さを変えるたびに呼ぶ */
    private fun updateSoundOn() {
        core.engine.replaySoundOn = clock.playing && clock.speed == 1 && !held
    }

    /** コマ送りを始めた: 再生中なら、指を離すまで時計を止める */
    fun startSteps() {
        if (!clock.playing) return
        clock.pause()
        held = true
        updateSoundOn()
    }

    /** コマ送りを終えた: 再生中だったら、今の時刻から再生を続ける（最後の点にいれば、再生の終わりと同じく止める） */
    fun endSteps() {
        if (!held) return
        if (source?.finished != false) pause() else {
            held = false
            clock.play()
            updateSoundOn()
        }
    }

    /** 読み込んでいる軌跡の点（なければ空） */
    var fixes: List<Fix> = emptyList()
        private set

    /** 軌跡の今の時刻。軌跡がなければ null */
    fun nowMs(): Long? = if (source != null) clock.nowMs() else null

    /** 再生位置のスライダーの範囲（REPLAY で軌跡があるときだけ。ほかは null。TrackColumn と同じ値） */
    fun seekRange(): LongRange? {
        if (core.kind != SourceKind.REPLAY) return null
        val s = _replay.value
        val start = s.startMs ?: return null
        val end = s.endMs ?: return null
        return if (end > start) start..end else null
    }

    /** 起動のとき: 前回のファイルを開く。zip なら前回選んだセッション（見つからなければ一覧を出す） */
    fun openPrevious() {
        store.savedUri?.let { load(it, isSaved = true, entryName = store.savedEntry) }
    }

    /** 選んだファイルを読み込む（開発用の画面の「軌跡を選ぶ」と、軌跡と WP を選ぶ画面の「読み込む」）。entry は zip のセッション */
    fun open(uri: Uri, entry: String? = null) {
        store.remember(uri)
        entry?.let(store::rememberEntry)
        load(uri, isSaved = false, entryName = entry)
    }

    /** zip のセッションの一覧で1つ選んだ。選んだセッションを覚えて、その track.csv を読む。 */
    fun pickSession(entryName: String) {
        val zip = _replay.value.sessions ?: return
        store.rememberEntry(entryName)
        load(zip.uri, isSaved = false, entryName = entryName)
    }

    /** zip のセッションの一覧を、選ばずに閉じた。何も読み込んでいない状態にする（次の起動でも一覧を出す）。 */
    fun dismissSessions() {
        if (_replay.value.sessions != null) _replay.value = ReplayUiState()
    }

    /** ファイルを開く。zip で entryName のセッションがない（選んでいない・見つからない）ときは、セッションの一覧を出す。 */
    private fun load(uri: Uri, isSaved: Boolean, entryName: String? = null) {
        clearAutoPause()
        pause()
        fixJob?.cancel()
        source = null
        _replay.value = ReplayUiState(loading = true)
        core.scope.launch {
            runCatching { withContext(Dispatchers.IO) { store.open(uri, entryName).withMsl() } }
                .onSuccess { opened ->
                    // 最近のファイル: 軌跡のファイルだったら入れる（zip はファイルの名前で）
                    // セッション・最初の点の時刻・コメントも入れる。zip を開いてセッションを選んでいないときは、
                    // その zip の行がまだなければ入れる（あればそのまま。セッションを選んだら、その行に替わる）
                    when (opened) {
                        is OpenedTrack.Track -> files.record(
                            store, uri, opened.track.fileName,
                            entry = opened.track.entry, startMs = opened.track.result.fixes.minOfOrNull { it.timeMs }, comment = opened.track.comment,
                        )
                        is OpenedTrack.Sessions -> if (store.recent.none { it.uri == uri.toString() }) files.record(store, uri, opened.zip.displayName)
                    }
                    when (opened) {
                        is OpenedTrack.Track -> start(opened.track)
                        is OpenedTrack.Sessions -> {
                            // 前のトラックは外す（線も消す）
                            fixes = emptyList()
                            core.publish(core.engine.clearReplayTrack())
                            _replay.value = ReplayUiState(sessions = opened.zip)
                        }
                    }
                }
                .onFailure { e ->
                    files.forget(store)
                    if (e is FileKindException) files.record(store, uri, e.fileName, e)
                    // 読み込めなかった: トラックを読み込んでいないときと同じにする（前のトラックの線も消す）
                    fixes = emptyList()
                    core.publish(core.engine.clearReplayTrack())
                    val what = uiText(if (isSaved) R.string.what_last_file else R.string.what_chosen_file)
                    // WP リストのファイルだった: 読み込まずに知らせる（前回のファイルのときも同じ）
                    val message = trackOpenError(e, what)
                    if (e is FileKindException) core.showNotice(message)
                    _replay.value = ReplayUiState(message = message)
                }
        }
    }

    private fun start(track: LoadedTrack) {
        val points = track.result.fixes
        if (points.isEmpty()) {
            _replay.value = ReplayUiState(
                message = uiText(R.string.msg_track_empty, track.displayName, track.result.skippedLines.toString()),
            )
            return
        }
        val src = ReplayPositionSource(points, clock)
        source = src
        fixes = points
        // LIVE 中に読み込んだときは、REPLAY に切り替えたときに最初から使う
        if (core.kind == SourceKind.REPLAY) {
            core.engine.resetPosition()
            core.engine.setSource(SourceKind.REPLAY, playing = false)
            core.publish(core.engine.onTick(clock.nowMs()))
        }
        // 軌跡の表示に使うトラック全体（エンジンが、軌跡の点の間隔（プリセットの値。自動車 10 m・歩行 3 m）に間引く）。倍速は読み直したら ×1
        core.publish(core.engine.setReplayTrack(Trail.decimate(points, 0.0)))
        // 歩数: 使えるときだけ、軌跡の時刻に置いてエンジンに渡す（REPLAY で軌跡と一緒に流れる）
        val steps = track.steps
        core.publish(core.engine.setReplaySteps(if (steps.status == StepsStatus.OK) steps.csv?.let { StepsTimeline.align(points, it, steps.resumeElapsedNs) } else null))
        setClockSpeed(1)
        // ひとこと: 「軌跡 11,172 点・7:52〜11:01（track.csv）」（zip はファイル名 / セッションの名前）。
        // 歩数があれば「・歩数 1,234 歩」を足す（counter の区間ごとの合計。counter がなければ detector の数）。使えない歩数（時刻の基準が合わない・軌跡に経過時間がない）は、そう出す
        LoadSummary.track(points, core.zone)?.let { t ->
            val n = steps.steps
            if (n != null && n > 0) {
                core.showNotice(uiText(R.string.notice_track_loaded_steps, t.points, t.start, t.end, track.displayName, LoadSummary.points(n)))
            } else {
                core.showNotice(uiText(R.string.notice_track_loaded, t.points, t.start, t.end, track.displayName))
            }
            when (steps.status) {
                StepsStatus.TIMEBASE -> core.showNotice(uiText(R.string.notice_steps_timebase))
                StepsStatus.NO_ELAPSED -> core.showNotice(uiText(R.string.notice_steps_no_elapsed))
                else -> Unit
            }
        }
        _replay.value = ReplayUiState(
            fileName = track.displayName,
            file = track.fileName,
            session = track.session,
            fixCount = points.size,
            skippedLines = track.result.skippedLines,
            startMs = src.startMs,
            endMs = src.endMs,
        )
        fixJob = core.scope.launch {
            // 刻みごとにまとめて計算に入れる（全部の点）。画面に出すのは、速い再生では 1 秒に 5 回まで（core の PublishGate）
            src.batches.collect { batch ->
                if (core.kind == SourceKind.REPLAY) {
                    core.publishPaced(core.engine.onFixes(batch, clock.nowMs()))
                    core.ringWpSounds()
                }
                // 最後の Fix まで出したら止める（シークで戻せば再開できる）
                if (src.finished && !_replay.value.finished) {
                    pause()
                    _replay.value = _replay.value.copy(finished = true)
                }
            }
        }
    }

    /** 読んだトラックの Fix に海抜高度（AltitudeConverter。API 34 以上）を入れる（IO のスレッドで呼ぶ） */
    private fun OpenedTrack.withMsl(): OpenedTrack = when (this) {
        is OpenedTrack.Track -> OpenedTrack.Track(track.copy(result = track.result.copy(fixes = track.result.fixes.map { MslAltitude.withMsl(core.app, it) })))
        is OpenedTrack.Sessions -> this
    }

    /**
     * 読み込んでいるトラック（track.csv・GpsLogger の zip）をクリアする: 再生を止めてトラックを外し、
     * 前回のファイル（と zip のセッション）の覚えも消す（次の起動では自動で開かない）。画面はトラックを読み込んでいないときと同じ。
     */
    fun clear() {
        clearAutoPause()
        pause()
        fixJob?.cancel()
        fixJob = null
        source = null
        fixes = emptyList()
        files.forget(store)
        setClockSpeed(1)
        core.publish(core.engine.clearReplayTrack())
        _replay.value = ReplayUiState()
    }

    fun togglePlay() {
        val src = source ?: return
        if (core.kind != SourceKind.REPLAY || src.finished) return
        if (clock.playing || held) pause() else play()
    }

    /** 倍速を1段遅く / 速く（×1 / ×2 / ×5 / ×10 / ×30。端では変えない。保存しない）。 */
    fun slower() = setSpeed(ReplaySpeed.slower(clock.speed))

    fun faster() = setSpeed(ReplaySpeed.faster(clock.speed))

    private fun setSpeed(next: Int?) {
        if (next == null) return
        setClockSpeed(next)
        _replay.value = _replay.value.copy(speed = next)
        // 速い再生でまだ出していない値があれば、すぐ出す
        core.publish(core.engine.state)
    }

    private fun setClockSpeed(speed: Int) {
        clock.setSpeed(speed)
        core.gate.speed = speed
        updateSoundOn()
    }

    /**
     * シーク: トラック時刻を trackMs にする。RATE・通過判定の記録などをリセットし、シーク先の Fix をすぐ出す。
     * 前方へのシークでは飛ばした区間で通った WP を到達にする。後方へは、戻した先より後にこの軌跡の再生で自動で到達した WP を未到達に戻し、
     * 先頭まで戻したときはすべて未到達に戻す。
     * 再生中に終わりまでシークしたら、終わりの時刻で止める（時計を止めるのは ReplayPositionSource.seek。コマ送りの間は指を離したとき endSteps で）
     */
    fun seek(trackMs: Long) {
        val src = source ?: return
        if (core.kind != SourceKind.REPLAY) return
        val start = src.startMs ?: return
        val end = src.endMs ?: return
        val t = trackMs.coerceIn(start, end)
        val wasPlaying = clock.playing
        val r = src.seek(t)
        // 前方へのシークでは、飛ばした区間で通った WP を到達にする。後方へは、戻した先より後の到達を取り消す
        core.publish(core.engine.seekReset(toStart = t <= start, passed = r.passed, back = r.back))
        // V/S は、シーク先の前の 60 秒の記録からすぐに出す
        core.engine.primeVerticalSpeed(r.before)
        val fix = r.last
        core.publish(if (fix != null) core.engine.onFix(fix, clock.nowMs()) else core.engine.onTick(clock.nowMs()))
        if (wasPlaying && !clock.playing) pause()
        _replay.value = _replay.value.copy(finished = src.finished)
    }

    private fun play() {
        clearAutoPause()
        clock.play()
        updateSoundOn()
        core.publish(core.engine.setPlaying(true))
    }

    /** リプレイを止める。LIVE の「動作中」には影響しない。 */
    fun pause() {
        held = false
        clock.pause()
        updateSoundOn()
        if (core.kind == SourceKind.REPLAY) core.publish(core.engine.setPlaying(false))
    }

    /**
     * INPUT を REPLAY にしたあと: 止めている軌跡の時刻の点を、すぐ自機の位置として出す
     * （LIVE の間に読んだ軌跡は、最初の点を LIVE の間に送って捨てているので、出さないと再生を始めるまで位置がない）
     */
    fun showCurrentFix() {
        val src = source ?: return
        val r = src.seek(clock.nowMs())
        core.engine.primeVerticalSpeed(r.before)
        r.last?.let { core.publish(core.engine.onFix(it, clock.nowMs())) }
    }
}

/** 軌跡のファイルを開けなかったときの知らせ。what は「選んだファイル」「前回のファイル」 */
internal fun trackOpenError(e: Throwable, what: UiText): UiText = when {
    e is FileKindException -> uiText(R.string.msg_not_track, e.fileName)
    (e as? SessionZipException)?.error == SessionZipError.BROKEN -> uiText(R.string.msg_zip_broken, what)
    (e as? SessionZipException)?.error == SessionZipError.NO_TRACK -> uiText(R.string.msg_zip_no_track, what)
    else -> uiText(R.string.msg_read_failed_retry, what, e.reason())
}
