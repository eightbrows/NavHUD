package io.github.eightbrows.navhud.core.nav

/**
 * WP の環（20261211-D02。移動のプリセットの値。初期値 OFF）: 前の「次の WP の環」（自機中心）と「WP 中心の環」を 1 つにまとめた。
 * 同時には 1 つだけ描く。線はどれもマゼンタの破線で、文字はない。見た目だけ（HudSceneBuilder.wpRing）。
 * - OWN 自機中心: 自機を中心に、次の WP を通る環
 * - WP WP 中心: 次の WP を中心に、自機を通る環
 * - MID 中点中心: 自機と次の WP を結ぶ線の真ん中を中心に、両方を通る環（直径 = 自機と次の WP の距離）
 */
enum class WpRingMode {
    OFF, OWN, WP, MID;

    companion object {
        /**
         * 前の保存（20261211-D01 まで）からの移し: 次の WP の環が ON なら自機中心、そうでなく WP 中心の環が ON なら WP 中心、両方 OFF なら OFF。
         * どちらも保存がない（null）なら null（そのプリセットの初期値を使う）
         */
        fun fromOld(nextWpRing: Boolean?, wpCenterRing: Boolean?): WpRingMode? = when {
            nextWpRing == true -> OWN
            wpCenterRing == true -> WP
            nextWpRing == null && wpCenterRing == null -> null
            else -> OFF
        }
    }
}
