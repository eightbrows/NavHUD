package io.github.eightbrows.navhud.ui

import android.os.SystemClock
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.view.KeepScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 画面の常時点灯（決まりは core の KeepScreen）。NavState からは、常時点灯にする場面かだけを見る（変わったときだけ動く）。
 * 画面に出すものはない。画面が見えていない間（onScreen が false）は何もせず、見えたときに今の時刻で決め直す
 */
@Composable
internal fun KeepScreenOn(
    keep: KeepScreen,
    window: Window,
    state: StateFlow<NavState>,
    enabled: Boolean,
    afterMin: Int,
    mainShown: Boolean,
    located: Boolean,
    onScreen: Boolean,
) {
    LaunchedEffect(state, mainShown, located, enabled, afterMin, onScreen) {
        if (!onScreen) return@LaunchedEffect
        state.map { KeepScreen.inUse(mainShown, it.sourceKind, located, it.playing) }.distinctUntilChanged().collectLatest { inUse ->
            keep.onScene(inUse, SystemClock.elapsedRealtime())
            while (true) {
                val now = SystemClock.elapsedRealtime()
                if (keep.isOn(enabled, afterMin, now)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                delay(keep.nextChangeInMs(enabled, afterMin, now) ?: break)
            }
        }
    }
}
