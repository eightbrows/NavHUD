package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.ProfileSize
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * メイン画面の部品に渡す値（MainParts。20261216-D06・効率の E3）: 時刻だけが進む tick では同じ値になり（部品を組み直さない）、
 * 部品が使う値が変わったときは違う値になる（表示が古いまま残らない）。標高プロファイルは、使う値（ProfileKey）から作っても
 * NavState から作っても同じ答えになる（前の答えを使ってよい）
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
            assertEquals(ProfileKey.of(base), ProfileKey.of(t))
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
        // WP ボタン列: WP の一覧（到達の印）・次の WP・見せる数
        val strip = WpStripValues.of(base)
        assertNotEquals(strip, WpStripValues.of(base.copy(nextWpIndex = 2)))
        assertNotEquals(strip, WpStripValues.of(base.copy(waypoints = wps.mapIndexed { i, w -> if (i == 0) w.copy(reached = true) else w })))
        assertNotEquals(strip, WpStripValues.of(base.copy(settings = base.settings.copy(wpButtonsMax = 3))))
        // 標高プロファイル: 位置・高度・NO FIX・次の WP・描く WP の数・大きさ
        val key = ProfileKey.of(base)
        assertNotEquals(key, ProfileKey.of(base.copy(fix = fixAt(1_000, northM = 50.0))))
        assertNotEquals(key, ProfileKey.of(base.copy(altM = 150.0)))
        assertNotEquals(key, ProfileKey.of(base.copy(noFix = true)))
        assertNotEquals(key, ProfileKey.of(base.copy(nextWpIndex = 2)))
        assertNotEquals(key, ProfileKey.of(base.copy(settings = base.settings.copy(hudWpCount = 5))))
    }

    @Test
    fun profileFromKeyIsTheSameAsFromState() {
        val rect = HudRect(0f, 0f, 400f, 100f)
        val states = listOf(
            base,
            base.copy(nextWpIndex = 2, altM = null),
            base.copy(noFix = true),
            base.copy(fix = null),
            base.copy(nextWpIndex = null),
            base.copy(settings = base.settings.copy(hudWpCount = 1)),
            ticked(base.copy(fix = fixAt(5_000, northM = 400.0, eastM = -30.0), altM = 95.5), 3),
        )
        for (s in states) for (names in listOf(false, true)) {
            assertEquals(
                "$s",
                ProfileBuilder.build(s, rect, ProfileMetrics(), names),
                ProfileBuilder.build(ProfileKey.of(s).toState(), rect, ProfileMetrics(), names),
            )
        }
        // 大きさ（名前を描くか）は鍵に入る
        assertEquals(ProfileSize.entries.toSet(), ProfileSize.entries.map { p ->
            ProfileKey.of(base.copy(settings = base.settings.editPresetForTest(p))).profileSize
        }.toSet())
    }

    private fun NavSettings.editPresetForTest(p: ProfileSize): NavSettings {
        val now = activePreset.copy(profileSize = p)
        return copy(carPreset = now)
    }
}
