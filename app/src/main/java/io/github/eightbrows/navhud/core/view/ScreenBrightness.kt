package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.settings.NavSettings

/**
 * 画面の明るさの切り替え（メイン画面の数値の欄のタップと長押し）。Android に依存しない。
 *
 * | 今 | タップ | 長押し |
 * |---|---|---|
 * | 明るさ 1 | 明るさ 2 | 全点灯 |
 * | 明るさ 2 | 明るさ 1 | 全点灯 |
 * | 全点灯 | 直前に使っていた 1 か 2 | 全点灯のまま |
 *
 * 1 と 2 の値は設定（screenBrightness1Pct・screenBrightness2Pct）。変えるのはこのアプリの窓の明るさだけで、端末の設定は書き換えない。
 * どれを使っているかは保存しない（アプリを起動し直すと明るさ 1）
 */
data class ScreenBrightness(
    /** 使っている 1 か 2（全点灯の間は、直前に使っていた方） */
    val slot: Slot = Slot.ONE,
    /** 全点灯か */
    val full: Boolean = false,
) {
    enum class Slot { ONE, TWO }

    fun tap(): ScreenBrightness = when {
        full -> copy(full = false)
        slot == Slot.ONE -> copy(slot = Slot.TWO)
        else -> copy(slot = Slot.ONE)
    }

    fun longPress(): ScreenBrightness = copy(full = true)

    /** 今の明るさ [%]（NavSettings.SCREEN_BRIGHTNESS_SYSTEM は端末に合わせる） */
    fun pct(s: NavSettings): Int = when {
        full -> FULL_PCT
        slot == Slot.ONE -> s.screenBrightness1Pct
        else -> s.screenBrightness2Pct
    }

    companion object {
        const val FULL_PCT = 100

        /** 窓の明るさ（WindowManager.LayoutParams.screenBrightness）の「端末に合わせる」 */
        const val WINDOW_SYSTEM = -1f

        /** 明るさ [%] → 窓の明るさ（0〜1。端末に合わせるなら WINDOW_SYSTEM） */
        fun windowValue(pct: Int): Float = if (pct == NavSettings.SCREEN_BRIGHTNESS_SYSTEM) WINDOW_SYSTEM else pct.coerceIn(1, 100) / 100f
    }
}
