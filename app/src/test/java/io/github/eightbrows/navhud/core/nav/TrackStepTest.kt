package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 20261122-D03: 軌跡の点の間隔（移動のプリセットの値）と軌跡の間引き（20261208-D01 で平均した方位線を外したので、名前を TrackStepTest にした） */
class TrackStepTest {

    private val t0 = 1_800_000_000_000L

    @Test
    fun presetValues() {
        assertEquals(10, PresetValues.CAR.trackStepM)
        assertEquals(3, PresetValues.WALK.trackStepM)
        assertEquals(listOf(2, 3, 5, 10, 20), NavSettings.TRACK_STEP_CHOICES_M)
        // 今の値は選んでいるプリセットの値
        val w = NavSettings().selectTravelMode(TravelMode.WALK)
        assertEquals(3, w.activePreset.trackStepM)
        assertEquals(null, SettingsCodec.encode(w)["walk.trackStepM"])
        val c = NavSettings().editPreset { it.copy(trackStepM = 5) }
        assertEquals(1, c.changedCount(TravelMode.CAR))
        val enc = SettingsCodec.encode(c)
        assertEquals("5", enc["car.trackStepM"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 選べない値は、そのプリセットの初期値
        assertEquals(10, SettingsCodec.decode(enc + mapOf("car.trackStepM" to "7")).activePreset.trackStepM)
    }

    @Test
    fun thinningKeepsCorners() {
        // 東へ 31 m、北へ 30 m の L 字を 1 m ごと（角は東 31 m。10 の倍数でないので、10 m 間隔では角の点が落ちやすい）
        val pts = (0..31).map { TrackPoint(TestGeo.lat(0.0), TestGeo.lon(it.toDouble()), t0 + it * 1000L) } +
            (1..30).map { TrackPoint(TestGeo.lat(it.toDouble()), TestGeo.lon(31.0), t0 + (31 + it) * 1000L) }
        val corner = pts[31]
        fun cornerGap(step: Double): Double = Trail.thin(pts, step).minOf { Geo.distanceM(it.lat, it.lon, corner.lat, corner.lon) }
        // 残した点のうち角にいちばん近い点までの距離: 歩行の 3 m では 3 m 未満、自動車の 10 m ではそれより遠い
        assertTrue("3 m: ${cornerGap(3.0)}", cornerGap(3.0) < 3.0)
        assertTrue("10 m: ${cornerGap(10.0)}", cornerGap(10.0) > cornerGap(3.0))
        assertTrue(Trail.thin(pts, 3.0).size > Trail.thin(pts, 10.0).size * 2)
        // 間引いた結果を同じ間隔でもう一度間引いても同じ（最初と最後の点は残す）
        for (step in listOf(2.0, 3.0, 10.0)) {
            val once = Trail.thin(pts, step)
            assertEquals(once, Trail.thin(once, step))
            assertEquals(pts.first(), once.first())
            assertEquals(pts.last(), once.last())
        }
        assertEquals(Trail.decimate(emptyList(), 10.0), emptyList<TrackPoint>())
        // LIVE の軌跡はその半分
        assertEquals(5.0, Trail.liveStepM(10), 0.0)
        assertEquals(1.5, Trail.liveStepM(3), 0.0)
        assertEquals(Tuning.LIVE_TRAIL_MIN_STEP_M, Trail.liveStepM(Tuning.TRACK_DECIMATE_M.toInt()), 0.0)
    }

    @Test
    fun engineRethinsTheLoadedTrackWhenTheStepChanges() {
        val pts = (0..200).map { TrackPoint(TestGeo.lat(it.toDouble()), TestGeo.lon(0.0), t0 + it * 1000L) }
        val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        val car = e.setReplayTrack(pts).replayTrack
        assertEquals(Trail.thin(pts, 10.0), car)
        // 間隔だけを確かめる（軌跡のなめらかさ（20261122-D04）はなしにする。なめらかさは TrackDistanceAndSmoothTest）
        val walk = NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(trackSmoothM = 0) }
        assertEquals(Trail.thin(pts, 3.0), e.updateSettings(walk).replayTrack)
        assertTrue(Trail.thin(pts, 3.0).size > car.size * 2)
        assertEquals(car, e.updateSettings(NavSettings()).replayTrack)
        // LIVE の軌跡: 歩行は 1.5 m ごと、自動車は 5 m ごと
        val live = NavEngine(walk, ZoneId.of("Asia/Tokyo"), SourceKind.LIVE)
        var st: NavState? = null
        for (i in 0..20) {
            val f = Fix(timeMs = t0 + i * 1000L, lat = TestGeo.lat(i.toDouble()), lon = TestGeo.lon(0.0), speedMps = 1f)
            st = live.onFix(f, f.timeMs)
        }
        // 1 m ずつ北へ 20 m: 1.5 m ごとなら 10 か 11 点（自動車の 5 m ごとなら 4〜5 点）
        assertTrue("${st!!.liveTrail.size}", st.liveTrail.size in 10..11)
    }
}
