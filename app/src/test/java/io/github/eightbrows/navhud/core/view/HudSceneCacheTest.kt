package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.io.MapLayer
import io.github.eightbrows.navhud.core.io.baseMap
import io.github.eightbrows.navhud.core.io.mapLine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.stateAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 背景地図と軌跡の覚え（HudSceneCache）: 作るのに使ったものが同じなら前の結果を使い、どれかが変われば作り直す。
 * どちらの場合も、覚えを使わずに作ったものと同じになる
 */
class HudSceneCacheTest {

    private val rect = HudRect(0f, 0f, 720f, 1200f)

    private val map = baseMap(
        listOf(
            mapLine(MapLayer.COASTLINE, doubleArrayOf(TestGeo.lat(-500.0), TestGeo.lat(500.0)), doubleArrayOf(TestGeo.lon(-300.0), TestGeo.lon(300.0)), unit = 10_000_000),
            mapLine(MapLayer.COASTLINE, doubleArrayOf(TestGeo.lat(200.0), TestGeo.lat(250.0), TestGeo.lat(800.0)), doubleArrayOf(TestGeo.lon(-800.0), TestGeo.lon(0.0), TestGeo.lon(100.0)), unit = 10_000_000),
        ),
    )

    private val track = (0..20).map { TrackPoint(TestGeo.lat(it * 50.0), TestGeo.lon(it * 10.0), it * 1_000L) }

    private fun replay(t: Long, nowMs: Long = t) = stateAt().copy(nowMs = nowMs, fix = fixAt(t, northM = t / 20.0), sourceKind = SourceKind.REPLAY, replayTrack = track)

    private fun live(trail: List<TrackPoint>, nowMs: Long, northM: Double = 0.0) = stateAt().copy(nowMs = nowMs, fix = fixAt(0, northM), sourceKind = SourceKind.LIVE, liveTrail = trail)

    private fun build(s: NavState, cache: HudSceneCache?) = HudSceneBuilder.build(s, rect, baseMap = map, cache = cache)

    private fun counts() = RebuildCounts.take()

    @Test
    fun liveTicksWithoutMovingReuseTheMapAndTrail() {
        val cache = HudSceneCache()
        val trail = track.take(5)
        counts()
        val a = build(live(trail, 0), cache)
        // 0.2 秒ごとの時刻だけの計算: 位置・向き・縮尺・PAN・画面・地図の設定は同じ
        val b = build(live(trail, 200), cache)
        val c = build(live(trail, 400), cache)
        val n = counts()
        assertEquals(3, n.scene)
        assertEquals(1, n.map)
        assertEquals(1, n.trails)
        assertSame(a.baseMap, b.baseMap)
        assertSame(a.baseMap, c.baseMap)
        assertSame(a.trails, c.trails)
        // 覚えを使わずに作ったものと同じ
        assertEquals(build(live(trail, 400), null), c)
    }

    @Test
    fun anyChangeRebuilds() {
        val cache = HudSceneCache()
        val trail = track.take(5)
        val base = live(trail, 0)
        val first = build(base, cache)
        counts()
        val changes = listOf(
            "位置" to live(trail, 200, northM = 30.0),
            "軌跡の点" to live(track.take(6), 400),
            "縮尺" to live(track.take(6), 600).copy(rangeM = 5_000.0),
            "向き" to live(track.take(6), 800).copy(rangeM = 5_000.0, heading = base.heading.copy(deg = 45f)),
            "PAN" to live(track.take(6), 1_000).copy(rangeM = 5_000.0, heading = base.heading.copy(deg = 45f), pan = PanView(TestGeo.lat(100.0), TestGeo.lon(50.0), 45.0)),
        )
        var prev = first
        for ((name, s) in changes) {
            val built = build(s, cache)
            val n = counts()
            assertEquals(name, 1, n.map)
            assertEquals(name, 1, n.trails)
            assertEquals(name, build(s, null), built)
            counts()
            prev = built
        }
        // 画面の大きさ
        val other = HudSceneBuilder.build(changes.last().second, HudRect(0f, 0f, 720f, 1000f), baseMap = map, cache = cache)
        assertEquals(1, counts().map)
        assertNotSame(prev.baseMap, other.baseMap)
    }

    @Test
    fun replayRebuildsTheTrailOnlyWhenAPointIsPlayed() {
        val cache = HudSceneCache()
        val a = build(replay(3_000), cache)
        counts()
        // 同じ点の間の時刻（次の点はまだ再生していない・位置も同じ）: 作らない
        val b = build(replay(3_000, nowMs = 3_400), cache)
        assertEquals(0, counts().trails)
        assertSame(a.trails, b.trails)
        // 次の点まで再生した: 再生済みの線は伸びるが、軌跡の平面の座標は作り直さない（20261216-D07。位置が 50 m 動いただけ）
        val c = build(replay(4_000), cache)
        assertEquals(0, counts().trails)
        assertNotSame(a.trails, c.trails)
        assertSame((a.trails[0].points as TrackPlane.View).plane, (c.trails[0].points as TrackPlane.View).plane)
        // 覚えを使わずに作ったもの（基準点 = 今の位置）と、点の数は同じで、位置は 1 画素未満の違い
        val fresh = build(replay(4_000), null).trails
        assertEquals(fresh.map { it.points.size }, c.trails.map { it.points.size })
        for (i in fresh.indices) for (k in fresh[i].points.indices) {
            assertEquals(fresh[i].points[k].x, c.trails[i].points[k].x, 0.01f)
            assertEquals(fresh[i].points[k].y, c.trails[i].points[k].y, 0.01f)
        }
    }
}
