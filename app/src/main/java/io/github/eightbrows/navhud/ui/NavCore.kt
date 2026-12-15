package io.github.eightbrows.navhud.ui

import android.app.Application
import android.os.SystemClock
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.ShownKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * NavViewModel と、その係（再生・WP・設定・選ぶ画面）が共有するもの: 計算（NavEngine）とその結果の NavState、知らせのひとこと、背景地図。
 * NavEngine への入力はすべてメインスレッドから行う
 */
class NavCore(val app: Application, val scope: CoroutineScope, val engine: NavEngine) {

    private val _state = MutableStateFlow(engine.state)
    val state: StateFlow<NavState> = _state.asStateFlow()

    /** 今の設定だけ（変えたときだけ変わる。画面のいちばん上はこれを見て、0.2 秒ごとの NavState は見ない） */
    private val _settings = MutableStateFlow(engine.state.settings)
    val settings: StateFlow<NavSettings> = _settings.asStateFlow()

    /** 位置の状態の点滅: 状態が変わった時刻（端末の経過時間）を、状態を出すときに覚える。画面を離れても続く */
    val fixBlink = FixBlink().also { it.update(engine.state.fixStatus, SystemClock.elapsedRealtime()) }

    /**
     * 画面が裏から戻った最初の計算を出す。裏の間に位置の状態が変わっていたら（sinceMs: 変わった時刻。NavEngine.fixStatusSinceMs）、
     * 点滅はその時刻から数える（裏でも計算し続けていたときと同じ見た目）
     */
    fun publishResumed(s: NavState, sinceMs: Long?) {
        val now = SystemClock.elapsedRealtime()
        val ago = if (sinceMs != null && s.nowMs != null) (s.nowMs - sinceMs).coerceAtLeast(0L) else 0L
        fixBlink.update(s.fixStatus, now - ago)
        publish(s)
    }

    /** 計算した結果を画面に出す */
    fun publish(s: NavState) {
        fixBlink.update(s.fixStatus, SystemClock.elapsedRealtime())
        if (_state.value != s) RebuildCounts.state.incrementAndGet()
        _state.value = s
        _settings.value = s.settings
    }

    /**
     * 0.2 秒ごとの tick で計算した結果: 画面に出る値（core の ShownKeys.screen）が今出しているものと同じなら出さない（画面を組み直さない）。
     * seek は REPLAY の再生位置のスライダーの範囲（出していなければ null）
     */
    fun publishTick(s: NavState, seek: LongRange?) {
        if (ShownKeys.screen(s, seek) == ShownKeys.screen(_state.value, seek)) {
            fixBlink.update(s.fixStatus, SystemClock.elapsedRealtime())
            return
        }
        publish(s)
    }

    /** 今の INPUT（LIVE / REPLAY） */
    val kind: SourceKind get() = engine.state.sourceKind

    /** 端末のタイムゾーン。アプリを開いている間に変わることがあるので、使うたびに読む */
    val zone: ZoneId get() = ZoneId.systemDefault()

    /** 読み込んだ結果などのひとこと。Tuning.NOTICE_MS で消える。続けて来たものは行を分けて並べる */
    private val _notices = MutableStateFlow<List<UiText>>(emptyList())
    val notices: StateFlow<List<UiText>> = _notices.asStateFlow()
    private var noticeJob: Job? = null

    fun showNotice(text: UiText) {
        _notices.value = _notices.value + text
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(Tuning.NOTICE_MS)
            _notices.value = emptyList()
        }
    }

    /** 背景地図（§8）。起動のあとに読み終わるまでは null（その間は描かない） */
    val baseMap = MutableStateFlow<BaseMap?>(null)

    /** 設定を計算に入れる（保存はしない）。描くレイヤが増えたら、その線を別のスレッドで読む（読み終わるまでは、そのレイヤだけ描かない） */
    fun applySettings(next: NavSettings) {
        val before = engine.settings.mapLayersInUse()
        publish(engine.updateSettings(next))
        val map = baseMap.value
        if (map != null && next.mapLayersInUse() != before) scope.launch(Dispatchers.IO) { map.preload(next.mapLayersInUse()) }
    }
}

/** 例外の理由（メッセージがなければ例外の種類）。 */
internal fun Throwable.reason(): String = message ?: javaClass.simpleName
