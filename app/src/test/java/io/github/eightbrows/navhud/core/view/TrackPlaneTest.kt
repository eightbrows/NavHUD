package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.stateAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/**
 * REPLAY の軌跡の平面の座標（TrackPlane。20261216-D07）: 中心（自機・PAN）が動く・向きが変わるだけでは作り直さず、
 * 軌跡・縮尺・画面の大きさ・基準点（3 km より離れた）が変わったときだけ作り直す。画面の点は、毎回投影し直したもの（覚えなし）と 1 画素未満の違い
 */
class TrackPlaneTest {

    private val rect = HudRect(0f, 0f, 720f, 1200f)

    /** 南西から北東へ 30 km（北へ 24 km・東へ 18 km）、100 m ごと。1 点 10 秒 */
    private val track = (0..300).map { k -> TrackPoint(TestGeo.lat(k * 80.0), TestGeo.lon(k * 60.0), k * 10_000L) }

    /** 軌跡の k 番目の点の時刻に、その点にいる（向き headingDeg） */
    private fun at(k: Double, headingDeg: Float = 37f, rangeM: Double = 2_000.0, mode: DisplayMode = DisplayMode.ARC): NavState {
        val s = stateAt(headingDeg = headingDeg, rangeM = rangeM, settings = NavSettings(displayMode = mode))
        return s.copy(fix = fixAt((k * 10_000).toLong(), northM = k * 80.0, eastM = k * 60.0), sourceKind = SourceKind.REPLAY, replayTrack = track)
    }

    private fun build(s: NavState, cache: HudSceneCache?, r: HudRect = rect) = HudSceneBuilder.build(s, r, cache = cache)

    private fun plane(sc: HudScene) = (sc.trails.first().points as TrackPlane.View).plane

    /** 2 つの線の点の差の最大 [px]（画面の中の点だけ） */
    private fun maxDiff(a: Polyline, b: Polyline): Float {
        assertEquals(a.points.size, b.points.size)
        var d = 0f
        for (i in a.points.indices) {
            val p = b.points[i]
            if (!rect.contains(p)) continue
            d = max(d, max(abs(a.points[i].x - p.x), abs(a.points[i].y - p.y)))
        }
        return d
    }

    @Test
    fun movingTheCenterDoesNotRebuildThePlane() {
        val cache = HudSceneCache()
        RebuildCounts.take()
        val first = build(at(10.0), cache)
        assertEquals(1, RebuildCounts.take().trails)
        // 自機が動く（2.9 km まで）・向きが変わる・PAN: 作り直さない（平行移動と回転だけ）
        val moves = listOf(at(10.5), at(20.0, headingDeg = 90f), at(30.0), at(39.0, headingDeg = 300f)) +
            at(39.0).copy(pan = PanView(TestGeo.lat(3_000.0), TestGeo.lon(2_500.0), 37.0))
        for (s in moves) {
            val sc = build(s, cache)
            assertEquals(0, RebuildCounts.take().trails)
            assertSame(plane(first), plane(sc))
        }
        // North Up（1 m の画素の数が ARC と違う）・縮尺・画面の大きさが変わった: 作り直す
        build(at(39.0, mode = DisplayMode.NORTH_UP), cache)
        assertEquals(1, RebuildCounts.take().trails)
        val wide = build(at(39.0, rangeM = 5_000.0), cache)
        assertEquals(1, RebuildCounts.take().trails)
        assertNotSame(plane(first), plane(wide))
        val small = build(at(39.0, rangeM = 5_000.0), cache, HudRect(0f, 0f, 720f, 1000f))
        assertEquals(1, RebuildCounts.take().trails)
        assertNotSame(plane(wide), plane(small))
        // 軌跡が変わった: 作り直す
        build(at(39.0, rangeM = 5_000.0).copy(replayTrack = track.take(200)), cache, HudRect(0f, 0f, 720f, 1000f))
        assertEquals(1, RebuildCounts.take().trails)
    }

    @Test
    fun rebaseWhenFarFromTheBase() {
        val cache = HudSceneCache()
        val a = build(at(0.0), cache)
        RebuildCounts.take()
        // 基準点から 2.9 km（29 点 × 100 m）: そのまま。3.1 km: 作り直す（基準点は今の位置）
        assertSame(plane(a), plane(build(at(29.0), cache)))
        val b = build(at(31.0), cache)
        assertEquals(1, RebuildCounts.take().trails)
        assertNotSame(plane(a), plane(b))
        assertEquals(TestGeo.lat(31 * 80.0), plane(b).baseLat, 1e-9)
    }

    @Test
    fun pointsMatchTheDirectProjectionWithinASubPixel() {
        // 覚えなし（毎回、基準点 = 今の位置で作る）は今までの投影と同じ値。覚えあり（基準点は前のまま）との差は 1 画素未満
        var worst = 0f
        val cases: List<(Double) -> NavState> = listOf({ k -> at(k) }, { k -> at(k, mode = DisplayMode.NORTH_UP) }, { k -> at(k, rangeM = 500.0) }, { k -> at(k, rangeM = 50_000.0) })
        for (case in cases) {
            val cache = HudSceneCache()
            var k = 0.0
            while (k <= 300.0) {
                val s = case(k)
                val cached = build(s, cache)
                val fresh = build(s, null)
                for (i in cached.trails.indices) worst = max(worst, maxDiff(fresh.trails[i], cached.trails[i]))
                k += 0.7
            }
        }
        println("覚えありと覚えなしの差の最大 ${worst} px")
        assertTrue("差 $worst px", worst < 0.2f)
    }

    @Test
    fun freshBuildEqualsTheOldProjection() {
        // 基準点が地図の基準の地点と同じ（覚えなし・作った直後）なら、点は前の版の式 toScreen(toEN(地図の基準の地点, 点)) と同じ値
        for (s in listOf(at(12.0, rangeM = 1_000.0), at(12.0, mode = DisplayMode.NORTH_UP), at(12.0, headingDeg = 200f, rangeM = 20_000.0))) {
            val sc = build(s, null)
            val proj = HudSceneBuilder.projection(s.settings, rect, HudSceneBuilder.avoidFrame(rect, HudInsets()), s.rangeM, s.heading.deg?.toDouble(), HudMetrics())
            val fix = s.fix!!
            val old = track.map { proj.toScreen(Geo.toEN(fix.lat, fix.lon, it.lat, it.lon)) }
            assertEquals(old, sc.trails[0].points.toList())
            // 再生済みの線は 13 点（0〜12）＋自機
            assertEquals(old.take(13) + sc.ownShip!!.at, sc.trails[1].points.toList())
        }
    }
}
