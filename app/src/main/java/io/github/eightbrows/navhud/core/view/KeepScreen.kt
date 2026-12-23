package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.SourceKind

/**
 * 画面の常時点灯の決まり（設定「画面常時点灯」keepScreenOn と「止めた後も点けておく時間」keepScreenAfterMin）。Android に依存しない。
 *
 * | 場面 | 常時点灯 |
 * |---|---|
 * | メイン画面で LIVE（位置の権限がある） | する |
 * | メイン画面で REPLAY を再生中 | する |
 * | ほか（一時停止・再生の終わり・設定・FILE・WP設定・権限のない LIVE など） | 移ってから設定の時間だけ続けて、やめる |
 *
 * ほかの場面どうしで移っても、数え直さない。待つ間に点灯する場面に戻ったら、待ちを取り消す。
 * アプリを開いて最初に出たのがほかの場面なら、そこから数える。
 * やめたあとは、端末の画面消灯の時間に従う。時刻は端末の経過時間 [ms]
 */
class KeepScreen {

    /** 点灯する場面から離れた時刻。null は、点灯する場面にいる（か、まだ何も出していない） */
    private var leftAtMs: Long? = null

    /** 今の場面を伝える（変わっていなければ何も変わらない） */
    fun onScene(inUse: Boolean, nowMs: Long) {
        leftAtMs = if (inUse) null else leftAtMs ?: nowMs
    }

    /** 今、常時点灯にするか */
    fun isOn(enabled: Boolean, afterMin: Int, nowMs: Long): Boolean {
        if (!enabled) return false
        val at = leftAtMs ?: return true
        return nowMs - at < afterMin * 60_000L
    }

    /** 待っている間、やめるまでの残り [ms]。待っていなければ null（場面か設定が変わるまで変わらない） */
    fun nextChangeInMs(enabled: Boolean, afterMin: Int, nowMs: Long): Long? {
        val at = leftAtMs ?: return null
        return if (isOn(enabled, afterMin, nowMs)) at + afterMin * 60_000L - nowMs else null
    }

    companion object {
        /**
         * 常時点灯にする場面か。mainShown はメイン画面を出していて、FILE の画面に隠れていないとき、
         * located は LIVE で位置の権限があるとき
         */
        fun inUse(mainShown: Boolean, kind: SourceKind, located: Boolean, playing: Boolean): Boolean =
            mainShown && if (kind == SourceKind.LIVE) located else playing
    }
}
