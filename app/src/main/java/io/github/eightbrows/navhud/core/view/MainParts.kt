package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings

/*
 * メイン画面の部品が NavState から使う値（20261216-D06。効率の E3・C1）。Android に依存しない。
 *
 * NavState は時刻が進むたびに変わるが、上部バー・右の操作列・WP ボタン列が使う値はめったに変わらない。
 * 部品には NavState を丸ごと渡さず、ここで取り出した値だけを渡す（値が前と同じなら、画面は部品を組み直さない）。
 * 部品が使う値を足すときは、ここにも足す（足し忘れると、表示が古いまま残る。MainPartsTest で守る）
 */

/** 上部バー: 位置の状態と設定（表示モード・移動のプリセット・ボタンの不透明度） */
data class TopBarValues(val fixStatus: FixStatus, val settings: NavSettings) {
    companion object {
        fun of(s: NavState) = TopBarValues(s.fixStatus, s.settings)
    }
}

/** 右の操作列: 縮尺の R1・AUTO か・PAN 中か・ボタンの不透明度・自動縮尺の広域の上限を広域側にしている段数（▲） */
data class SideValues(val rangeM: Double, val rangeAuto: Boolean, val panning: Boolean, val buttonOpacityPct: Int, val widenedSteps: Int = 0) {
    /** 縮尺のボタンの見た目 */
    val face: RangeButtonFace get() = RangeButtonFace.of(rangeM, rangeAuto, panning, widenedSteps)

    companion object {
        fun of(s: NavState) = SideValues(s.rangeM, s.rangeAuto, s.pan != null, s.settings.buttonOpacityPct, s.rangeWidenedSteps)
    }
}

/** WP ボタン列: WP の一覧・次の WP・見せる数・ボタンの不透明度 */
data class WpStripValues(val waypoints: List<Waypoint>, val nextWpIndex: Int?, val wpButtonsMax: Int, val buttonOpacityPct: Int) {
    companion object {
        fun of(s: NavState) = WpStripValues(s.waypoints, s.nextWpIndex, s.settings.wpButtonsMax, s.settings.buttonOpacityPct)
    }
}
