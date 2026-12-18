package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * メイン画面の部品に渡す値（MainParts。20261216-D06・効率の E3）: 時刻だけが進む tick では同じ値になり（部品を組み直さない）、
 * 部品が使う値が変わったときは違う値になる（表示が古いまま残らない）
 */
class MainPartsTest {

    private val wps = listOf(
        wpAt("A", 300.0, ele = 120.0), wpAt("B", 900.0, ele = 80.0, reached = true),
        wpAt("C", 1_500.0, ele = 300.0), wpAt("D", 2_400.0, ele = null, enabled = false), wpAt("E", 3_000.0, ele = 50.0),
    )
    private val base = stateAt(wps, next = 0, settings = NavSettings(hudWpCount = 3)).copy(altM = 140.0, fixStatus = FixStatus.FIX)

    /** 部品が使わない値（時刻・方位・速さなど）だけを変えた状態 */
    private fun ticked(s: NavState, n: Int) = s.copy(
        nowMs = (s.nowMs ?: 0L) + 200L * n,
        heading = Heading(37f * n, HeadingSrc.TRACK),
        groundSpeedMps = 3.5f * n,
    )

    @Test
    fun sameValuesOnATickWithOnlyTimeAndHeading() {
        for (n in 1..5) {
            val t = ticked(base, n)
            assertEquals(TopBarValues.of(base), TopBarValues.of(t))
            assertEquals(SideValues.of(base), SideValues.of(t))
            assertEquals(WpStripValues.of(base), WpStripValues.of(t))
        }
    }

    @Test
    fun changesWhenAPartsValueChanges() {
        // 上部バー: 位置の状態・設定（表示モード・移動のプリセット・ボタンの不透明度）
        assertNotEquals(TopBarValues.of(base), TopBarValues.of(base.copy(fixStatus = FixStatus.WEAK)))
        assertNotEquals(TopBarValues.of(base), TopBarValues.of(base.copy(settings = base.settings.copy(travelMode = TravelMode.WALK))))
        assertNotEquals(TopBarValues.of(base), TopBarValues.of(base.copy(settings = base.settings.copy(buttonOpacityPct = 60))))
        // 右の操作列: 縮尺・AUTO・PAN・ボタンの不透明度（縮尺のボタンの見た目も変わる）
        val side = SideValues.of(base)
        assertNotEquals(side, SideValues.of(base.copy(rangeM = 5_000.0)))
        assertNotEquals(side.face, SideValues.of(base.copy(rangeM = 5_000.0)).face)
        assertNotEquals(side, SideValues.of(base.copy(rangeAuto = false)))
        assertNotEquals(side, SideValues.of(base.copy(pan = PanView(0.0, 0.0, 0.0))))
        assertEquals(RangeButtonFace.of(base.rangeM, base.rangeAuto, false), side.face)
        // 自動縮尺の広域の上限を広域側にしている段数（20261218-D01）: ボタンの右上の ▲ だけが変わる
        for ((n, mark) in listOf(1 to "▲", 2 to "▲2", 3 to "▲3")) {
            val w = SideValues.of(base.copy(rangeWidenedSteps = n))
            assertNotEquals(side, w)
            assertEquals(side.face.copy(mark = mark), w.face)
            // PAN 中は ▲ を出さない。段数は持ったままなので、PAN が終わればすぐ出る（20261218-D02）
            val p = SideValues.of(base.copy(rangeWidenedSteps = n, pan = PanView(0.0, 0.0, 0.0)))
            assertEquals(null, p.face.mark)
            assertEquals(n, p.widenedSteps)
        }
        // WP ボタン列: WP の一覧（到達の印）・次の WP・見せる数
        val strip = WpStripValues.of(base)
        assertNotEquals(strip, WpStripValues.of(base.copy(nextWpIndex = 2)))
        assertNotEquals(strip, WpStripValues.of(base.copy(waypoints = wps.mapIndexed { i, w -> if (i == 0) w.copy(reached = true) else w })))
        assertNotEquals(strip, WpStripValues.of(base.copy(settings = base.settings.copy(wpButtonsMax = 3))))
    }
}
