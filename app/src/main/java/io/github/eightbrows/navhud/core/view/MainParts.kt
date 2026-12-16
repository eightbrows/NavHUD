package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.ProfileSize
import io.github.eightbrows.navhud.core.settings.activePreset

/*
 * メイン画面の部品が NavState から使う値（20261216-D06。効率の E3・C1）。Android に依存しない。
 *
 * NavState は時刻が進むたびに変わるが、上部バー・右の操作列・WP ボタン列・標高プロファイルが使う値はめったに変わらない。
 * 部品には NavState を丸ごと渡さず、ここで取り出した値だけを渡す（値が前と同じなら、画面は部品を組み直さない）。
 * 部品が使う値を足すときは、ここにも足す（足し忘れると、表示が古いまま残る。MainPartsTest で守る）
 */

/** 上部バー: 位置の状態と設定（表示モード・移動のプリセット・ボタンの不透明度） */
data class TopBarValues(val fixStatus: FixStatus, val settings: NavSettings) {
    companion object {
        fun of(s: NavState) = TopBarValues(s.fixStatus, s.settings)
    }
}

/** 右の操作列: 縮尺の R1・AUTO か・PAN 中か・ボタンの不透明度 */
data class SideValues(val rangeM: Double, val rangeAuto: Boolean, val panning: Boolean, val buttonOpacityPct: Int) {
    /** 縮尺のボタンの見た目 */
    val face: RangeButtonFace get() = RangeButtonFace.of(rangeM, rangeAuto, panning)

    companion object {
        fun of(s: NavState) = SideValues(s.rangeM, s.rangeAuto, s.pan != null, s.settings.buttonOpacityPct)
    }
}

/** WP ボタン列: WP の一覧・次の WP・見せる数・ボタンの不透明度 */
data class WpStripValues(val waypoints: List<Waypoint>, val nextWpIndex: Int?, val wpButtonsMax: Int, val buttonOpacityPct: Int) {
    companion object {
        fun of(s: NavState) = WpStripValues(s.waypoints, s.nextWpIndex, s.settings.wpButtonsMax, s.settings.buttonOpacityPct)
    }
}

/**
 * 標高プロファイル（ProfileBuilder）が使う値: 位置・高度・NO FIX・次の WP・WP の一覧・描く WP の数・大きさ。
 * これが同じなら ProfileBuilder.build の答えも同じ（前の答えを使う。時刻だけが進む tick では作り直さない）
 */
data class ProfileKey(
    val fix: Fix?,
    val altM: Double?,
    val noFix: Boolean,
    val nextWpIndex: Int?,
    val waypoints: List<Waypoint>,
    val hudWpCount: Int,
    val profileSize: ProfileSize,
) {
    /** ProfileBuilder に渡す NavState（使う値だけを入れたもの。大きさは画面が名前を描くかに使う） */
    fun toState(): NavState = NavState(
        fix = fix, altM = altM, noFix = noFix, nextWpIndex = nextWpIndex, waypoints = waypoints, settings = NavSettings(hudWpCount = hudWpCount),
    )

    companion object {
        fun of(s: NavState) = ProfileKey(
            s.fix, s.altM, s.noFix, s.nextWpIndex, s.waypoints, s.settings.hudWpCount, s.settings.activePreset.profileSize,
        )
    }
}
