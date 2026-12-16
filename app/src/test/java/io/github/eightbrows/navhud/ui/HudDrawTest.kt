package io.github.eightbrows.navhud.ui

import androidx.compose.ui.graphics.Color
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.io.MapLayer
import io.github.eightbrows.navhud.core.io.baseMap
import io.github.eightbrows.navhud.core.io.mapLine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import io.github.eightbrows.navhud.core.view.AltTapeBuilder
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudSceneCache
import io.github.eightbrows.navhud.core.view.P
import io.github.eightbrows.navhud.core.view.TrackPlane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * HUD を描く部分（HudDraw）: 描く順と中身は覚え（HudDrawCache）を使っても使わなくても同じ。
 * 背景地図・軌跡の道筋は同じ HudScene の一覧なら作り置きを使い、線の描き方（太さ・点線）は密度ごとに 1 つ
 */
class HudDrawTest {

    private val density = 2f
    private val rect = HudRect(0f, 0f, 720f, 1200f)
    private val map = baseMap(
        listOf(
            mapLine(MapLayer.COASTLINE, doubleArrayOf(TestGeo.lat(-500.0), TestGeo.lat(500.0)), doubleArrayOf(TestGeo.lon(-300.0), TestGeo.lon(300.0)), unit = 10_000_000),
            mapLine(MapLayer.PREF_BOUNDARY, doubleArrayOf(TestGeo.lat(200.0), TestGeo.lat(250.0), TestGeo.lat(800.0)), doubleArrayOf(TestGeo.lon(-800.0), TestGeo.lon(0.0), TestGeo.lon(100.0)), unit = 10_000_000),
        ),
    )
    private val trail = (0..10).map { TrackPoint(TestGeo.lat(-it * 40.0), TestGeo.lon(it * 15.0), it * 1_000L) }

    private fun scene(): HudScene = HudSceneBuilder.build(
        stateAt().copy(fix = fixAt(0), sourceKind = SourceKind.LIVE, liveTrail = trail), rect, baseMap = map,
    )

    /** 描いたもの（行）と、渡された道筋・線の描き方 */
    private class Capture(density: Float) {
        val lines = ArrayList<String>()
        val paths = ArrayList<HudPath>()
        val strokes = ArrayList<HudStroke?>()
        private val rec = HudDrawRecorder(density) { lines += it }
        val painter = object : HudPainter by rec {
            override fun drawPath(path: HudPath, color: Color, stroke: HudStroke?) {
                paths += path
                strokes += stroke
                rec.drawPath(path, color, stroke)
            }
        }
    }

    private fun draw(s: HudScene, cache: HudDrawCache, d: Float = density) = Capture(d).also { it.painter.drawHud(s, d, 1f, 11f, 11f, 50, cache) }

    @Test
    fun theCacheDoesNotChangeWhatIsDrawn() {
        val s = scene()
        val fresh = draw(s, HudDrawCache())
        val cache = HudDrawCache()
        draw(s, cache)
        val again = draw(s, cache)
        assertTrue(fresh.lines.size > 10)
        assertEquals(fresh.lines, again.lines)
        // 作り直した HudScene（中身は同じ・一覧は別のもの）でも同じ
        assertEquals(fresh.lines, draw(scene(), cache).lines)
    }

    @Test
    fun mapAndTrailPathsAreReusedForTheSameScene() {
        val s = scene()
        val cache = HudDrawCache()
        val a = draw(s, cache)
        val b = draw(s, cache)
        // 背景地図の線（線の種類ごとに 1 つ）と軌跡の道筋は、同じ HudScene の一覧なら同じもの
        assertEquals(a.paths.size, b.paths.size)
        val same = a.paths.indices.count { a.paths[it] === b.paths[it] }
        assertTrue("same=$same", same >= 3)
        // 新しい一覧（作り直した HudScene）では作り直す。描くものは同じ
        val c = draw(scene(), cache)
        assertEquals(0, a.paths.indices.count { a.paths[it] === c.paths[it] })
        assertEquals(a.lines, c.lines)
    }

    @Test
    fun strokesAreMadeOncePerDensity() {
        val s = scene()
        val cache = HudDrawCache()
        val a = draw(s, cache)
        val b = draw(s, cache)
        assertEquals(a.strokes.size, b.strokes.size)
        for (i in a.strokes.indices) assertSame(a.strokes[i], b.strokes[i])
        // 同じ太さ・端・つなぎ目・点線は 1 つ
        val stroked = a.strokes.filterNotNull()
        assertEquals(stroked.map { listOf(it.width, it.cap, it.join, it.dash) }.toSet().size, stroked.toSet().size)
        // 密度が変わったら作り直す
        val c = draw(s, cache, d = 3f)
        assertNotSame(a.strokes.first { it != null }, c.strokes.first { it != null })
    }

    /**
     * 20261214-D02: 前から 高度の印 → 目盛りのラベル → そのほか（地図・WP の印と名前・次の WP の文字・距離環の数字・矢印など）の順に描く。
     * 描いたものの順（あとのものが前）で、地図の文字 < 目盛りのラベル < 印 になる
     */
    @Test
    fun altitudeMarksAndTickLabelsAreDrawnLast() {
        val settings = NavSettings().editPreset { it.copy(altTape = AltTapeConfig.CAR.copy(on = true)) }
        val st = stateAt(listOf(wpAt("道の駅", 400.0, 300.0, ele = 520.0), wpAt("先", 900.0, -200.0)), next = 0, settings = settings)
            .copy(altM = 500.0, aglM = 80.0, verticalSpeedMpm = -120.0, altTape = AltTapeState(500, 420.0, 520.0))
        val s = HudSceneBuilder.build(st, rect, baseMap = map)
        val t = s.altTape!!
        val lines = draw(s, HudDrawCache()).lines
        fun textIdx(pred: (String) -> Boolean) = lines.indices.filter { lines[it].startsWith("TEXT ") && pred(lines[it].substringAfter("TEXT \"").substringBefore("\"")) }
        val labels = t.ticks.mapNotNull { it.label }.toSet()
        val labelIdx = textIdx { it in labels }
        // 印の部品（数字・名前・三角）
        val markParts = t.marks.flatMap { e -> AltTapeBuilder.markParts(e).let { listOfNotNull(it.number, it.name, it.arrow) } }.toSet()
        val markIdx = textIdx { it in markParts }.filter { "bold=true" in lines[it] }
        val mapIdx = textIdx { it == "道の駅" || it == "先" }
        val arrowIdx = lines.indices.filter { lines[it].startsWith("LINE ") && HudColors.Predict.value.toString(16) in lines[it] }
        assertTrue(labelIdx.isNotEmpty() && markIdx.isNotEmpty() && mapIdx.isNotEmpty() && arrowIdx.isNotEmpty())
        assertTrue(mapIdx.max() < labelIdx.min())
        assertTrue(arrowIdx.max() < labelIdx.min())
        assertTrue(labelIdx.max() < markIdx.min())
        // 印のあとに描くものはない（印がいちばん前）
        assertEquals(lines.indices.last { lines[it].startsWith("TEXT ") }, markIdx.max())
    }

    /** 平面の道筋の点を、TRANSFORM（平行移動・回転）で画面に置いたもの */
    private fun placed(path: HudPath, v: TrackPlane.View): List<P> {
        val out = ArrayList<P>()
        val r = Math.toRadians(v.rotateDeg.toDouble())
        path.forEach { op, a, k ->
            if (op == HudPath.MOVE || op == HudPath.LINE) {
                val x = a[k].toDouble()
                val y = a[k + 1].toDouble()
                out += P((v.atX.toFloat() + x * cos(r) - y * sin(r)).toFloat(), (v.atY.toFloat() + x * sin(r) + y * cos(r)).toFloat())
            }
        }
        return out
    }

    @Test
    fun replayTrackIsDrawnFromThePlaneWithATransform() {
        // 20261216-D07: REPLAY の読み込んだ軌跡は平面の道筋を TRANSFORM で置く。置いた点は HudScene の点と同じ所（1/100 px 未満）。
        // 自機が動いても、全体の道筋は同じもの（作り直さない）
        val track = (0..40).map { TrackPoint(TestGeo.lat(it * 50.0 - 1_000.0), TestGeo.lon(it * 20.0), it * 1_000L) }
        val sceneCache = HudSceneCache()
        val drawCache = HudDrawCache()
        var firstAll: HudPath? = null
        for ((t, heading) in listOf(20_000L to 30f, 21_000L to 35f, 26_000L to 80f)) {
            val st = stateAt(headingDeg = heading).copy(fix = fixAt(t, northM = t / 20.0 - 1_000.0, eastM = t / 50.0), sourceKind = SourceKind.REPLAY, replayTrack = track)
            val sc = HudSceneBuilder.build(st, rect, cache = sceneCache)
            val c = draw(sc, drawCache)
            assertEquals(2, c.lines.count { it.startsWith("TRANSFORM ") })
            for ((k, trail) in sc.trails.withIndex()) {
                val v = trail.points as TrackPlane.View
                val path = c.paths[k]
                val got = placed(path, v)
                assertEquals(trail.points.size, got.size)
                for (i in got.indices) {
                    assertEquals(trail.points[i].x, got[i].x, 0.01f)
                    assertEquals(trail.points[i].y, got[i].y, 0.01f)
                }
            }
            if (firstAll == null) firstAll = c.paths[0] else assertSame(firstAll, c.paths[0])
        }
    }
}
