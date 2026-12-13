package io.github.eightbrows.navhud.ui

import android.app.Application
import android.os.SystemClock
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * NavViewModel と、その係（再生・WP・設定・選ぶ画面）が共有するもの: 計算（NavEngine）とその結果の NavState、知らせのひとこと、背景地図。
 * NavEngine への入力はすべてメインスレッドから行う
 */
class NavCore(val app: Application, val scope: CoroutineScope, val engine: NavEngine) {

    private val _state = MutableStateFlow(engine.state)
    val state: StateFlow<NavState> = _state.asStateFlow()

    /** 位置の状態の点滅: 状態が変わった時刻（端末の経過時間）を、状態を出すときに覚える。画面を離れても続く */
    val fixBlink = FixBlink().also { it.update(engine.state.fixStatus, SystemClock.elapsedRealtime()) }

    /** 計算した結果を画面に出す */
    fun publish(s: NavState) {
        fixBlink.update(s.fixStatus, SystemClock.elapsedRealtime())
        _state.value = s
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
