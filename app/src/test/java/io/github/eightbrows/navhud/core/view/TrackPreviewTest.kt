package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.model.Fix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 軌跡と WP を選ぶ画面のプレビュー（20261209-D07）: 縮め方（縦横の比・全部が入る）・間引き・距離と時間・縮尺の線・覚えておく形 */
class TrackPreviewTest {

    private val w = 360f
    private val h = 90f
    private val pad = 12f

    private fun inside(f: PreviewFrame, pts: List<LatLon>) = pts.all { p ->
        val x = f.x(p.lat, p.lon)
        val y = f.y(p.lat, p.lon)
        x >= pad - 0.01f && x <= w - pad + 0.01f && y >= pad - 0.01f && y <= h - pad + 0.01f
    }

    @Test
    fun everythingFitsAndAspectIsKept() {
        // 東西に長い・南北に長い・斜め、の 3 通り
        val sets = listOf(
            listOf(LatLon(34.70, 135.40), LatLon(34.71, 135.60)),
            listOf(LatLon(34.50, 135.50), LatLon(34.90, 135.51)),
            listOf(LatLon(35.0, 139.0), LatLon(35.3, 139.4), LatLon(35.1, 139.9)),
        )
        for (pts in sets) {
            val f = TrackPreview.fit(pts, w, h, pad)!!
            assertTrue(inside(f, pts))
            // 縦横の比: 東 1 km と北 1 km が同じ長さ [px]
            val o = pts.first()
            val east = Geo.fromEN(o.lat, o.lon, io.github.eightbrows.navhud.core.geo.EN(1000.0, 0.0))
            val north = Geo.fromEN(o.lat, o.lon, io.github.eightbrows.navhud.core.geo.EN(0.0, 1000.0))
            val dx = abs(f.x(east.first, east.second) - f.x(o.lat, o.lon))
            val dy = abs(f.y(north.first, north.second) - f.y(o.lat, o.lon))
            assertEquals(dx, dy, dx * 0.02f)
            // 北が上（北の点は y が小さい）
            assertTrue(f.y(north.first, north.second) < f.y(o.lat, o.lon))
            // 長い方の向きが枠いっぱい（どちらかの余白が pad）
            val xs = pts.map { f.x(it.lat, it.lon) }
            val ys = pts.map { f.y(it.lat, it.lon) }
            val fillsW = abs((xs.max() - xs.min()) - (w - 2 * pad)) < 0.5f
            val fillsH = abs((ys.max() - ys.min()) - (h - 2 * pad)) < 0.5f
            assertTrue(fillsW || fillsH)
        }
        // 1 点だけ: まん中に、決まった範囲で
        val one = TrackPreview.fit(listOf(LatLon(34.7, 135.5)), w, h, pad)!!
        assertEquals(w / 2, one.x(34.7, 135.5), 0.01f)
        assertEquals(h / 2, one.y(34.7, 135.5), 0.01f)
        assertNull(TrackPreview.fit(emptyList(), w, h, pad))
    }

    @Test
    fun thinningKeepsEndsAndStatsUseAllPoints() {
        val fixes = (0 until 1000).map { Fix(1_000_000L + it * 1000L, 34.7 + it * 1e-4, 135.5) }
        val t = TrackPreview.thumb(fixes, max = 300)
        assertEquals(300, t.points.size)
        assertEquals(LatLon(34.7, 135.5), t.points.first())
        assertEquals(LatLon(fixes.last().lat, 135.5), t.points.last())
        // 距離は間引く前の全部の点の間の和、時間は最初と最後の点の差
        assertEquals(Geo.distanceM(34.7, 135.5, fixes.last().lat, 135.5), t.distanceM, 1.0)
        assertEquals(999_000L, t.durationMs)
        // 少なければそのまま
        assertEquals(3, TrackPreview.thin(listOf(LatLon(0.0, 0.0), LatLon(1.0, 1.0), LatLon(2.0, 2.0)), 300).size)
        assertNull(TrackPreview.thumb(emptyList()).durationMs)
    }

    @Test
    fun scaleBarIsARoundNumberThatFits() {
        // 1 px = 10 m、90 px まで: 500 m
        val b = TrackPreview.scaleBar(0.1, 90f)!!
        assertEquals(500.0, b.meters, 0.0)
        assertEquals(50f, b.px, 0.01f)
        assertEquals("500 m", b.label)
        assertEquals("2 km", TrackPreview.scaleBar(0.001, 2.5f)!!.label)
        assertEquals("1 km", TrackPreview.lengthLabel(1000.0))
        assertEquals("20 km", TrackPreview.lengthLabel(20_000.0))
        assertEquals("42 min", TrackPreview.duration(42 * 60_000L))
        assertEquals("3 h 09 min", TrackPreview.duration((3 * 60 + 9) * 60_000L))
    }

    @Test
    fun thumbnailRoundTrip() {
        val t = TrackThumb(listOf(LatLon(34.123456789, 135.987654321), LatLon(-1.5, -179.25)), 1234.5, 1L, 99L)
        assertEquals(t, TrackPreview.decode(TrackPreview.encode(t)))
        val noTime = t.copy(startMs = null, endMs = null)
        assertEquals(noTime, TrackPreview.decode(TrackPreview.encode(noTime)))
        assertEquals(t.points, TrackPreview.decodePoints(TrackPreview.encodePoints(t.points)))
        assertEquals(emptyList<LatLon>(), TrackPreview.decodePoints(TrackPreview.encodePoints(emptyList())))
        assertNull(TrackPreview.decode("x"))
    }
}
