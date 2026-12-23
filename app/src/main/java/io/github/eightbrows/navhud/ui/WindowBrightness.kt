package io.github.eightbrows.navhud.ui

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.view.ScreenBrightness

/**
 * 画面の明るさ（決まりは core の ScreenBrightness）を窓に付ける。値が変わったときだけ動く。
 * ダイアログ・一覧・FILE の画面は別の窓だが、明るさを指定しないので、Android は下にあるこの窓の値を使う。
 * アプリを離れると窓が見えなくなるので端末の明るさに戻り、戻ってくるとまた効く
 */
@Composable
internal fun WindowBrightness(window: Window, pct: Int) {
    LaunchedEffect(window, pct) {
        window.attributes = window.attributes.also { it.screenBrightness = ScreenBrightness.windowValue(pct) }
    }
}

/** 切り替えたときのひとこと:「明るさ 1（端末に合わせる）」「明るさ 2（10%）」「全点灯」 */
@Composable
internal fun brightnessNotice(b: ScreenBrightness, s: NavSettings): String {
    if (b.full) return stringResource(R.string.brightness_full)
    val name = stringResource(if (b.slot == ScreenBrightness.Slot.ONE) R.string.brightness_1 else R.string.brightness_2)
    return stringResource(R.string.brightness_notice, name, brightnessValue(b.pct(s)))
}

/** 明るさの値の文字（「端末に合わせる」か %） */
@Composable
internal fun brightnessValue(value: Int): String =
    if (value == NavSettings.SCREEN_BRIGHTNESS_SYSTEM) stringResource(R.string.brightness_device) else pct(value)
