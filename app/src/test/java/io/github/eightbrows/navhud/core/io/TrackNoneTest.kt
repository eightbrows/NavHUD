package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.ui.PickerActions
import io.github.eightbrows.navhud.ui.TrackPickerUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 軌跡のクリアの形を WP にそろえる（20261212-D06）: 軌跡のタブの一覧の先頭の「軌跡なし」を選んで「読み込む」と、今の軌跡を外す
 * （前の「クリア」と同じ動き。今の軌跡があれば前と同じ確かめを出す）。軌跡のタブの「クリア」のボタンはない
 */
class TrackNoneTest {

    private val track = TrackKey("content://t/a.csv", null)
    private val wpFile = WpChoice.File("content://w/b.csv")

    @Test
    fun loadingNoTrackClearsTheTrack() {
        for (wp in listOf(WpChoice.Keep, WpChoice.None, wpFile)) {
            val plan = PickLoad.plan(track = null, trackNone = true, wp = wp)!!
            assertTrue(plan.clearTrack)
            assertNull(plan.track)
            // WP は選んだとおり。組は覚えない
            assertEquals(wp, plan.wp)
            assertFalse(plan.rememberPair)
        }
        // 軌跡を選んだときは前と同じ（外さない。WPを変えないなら組を覚えない）
        assertEquals(PickLoad.Plan(false, track, wpFile, true), PickLoad.plan(track, false, wpFile))
        assertEquals(PickLoad.Plan(false, track, WpChoice.Keep, false), PickLoad.plan(track, false, WpChoice.Keep))
        // どちらも選んでいなければ読み込めない
        assertNull(PickLoad.plan(null, false, wpFile))
        assertFalse(PickLoad.canLoad(null, false))
        assertTrue(PickLoad.canLoad(null, true))
        assertTrue(PickLoad.canLoad(track, false))
    }

    @Test
    fun confirmOnlyWhenATrackIsLoaded() {
        assertTrue(PickLoad.confirm(trackNone = true, trackLoaded = true))
        assertFalse(PickLoad.confirm(trackNone = true, trackLoaded = false))
        assertFalse(PickLoad.confirm(trackNone = false, trackLoaded = true))
    }

    /** 外したあとは、前のクリアと同じく読み込んでいないときと同じ（NavEngine.clearReplayTrack） */
    @Test
    fun afterLoadingNoTrackTheTrackIsGone() {
        val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        e.setReplayTrack(listOf(TrackPoint(TestGeo.LAT0, TestGeo.LON0, 1_000), TrackPoint(TestGeo.lat(100.0), TestGeo.LON0, 11_000)))
        e.onFix(Fix(timeMs = 1_000, lat = TestGeo.LAT0, lon = TestGeo.LON0), 1_000)
        assertEquals(2, e.state.replayTrack.size)
        val plan = PickLoad.plan(null, true, WpChoice.Keep)!!
        val after = if (plan.clearTrack) e.clearReplayTrack() else e.state
        assertTrue(after.replayTrack.isEmpty())
        assertNull(after.fix)
    }

    /** 画面の状態: 「軌跡なし」は選んだ軌跡がない（☆ は押せない）。軌跡のタブの「クリア」はなく、「軌跡なし」を選ぶ操作がある */
    @Test
    fun pickerStateAndActions() {
        val p = TrackPickerUi(trackNone = true)
        assertNull(p.track)
        assertFalse(TrackPickerUi().trackNone)
        assertTrue(PickerActions::class.java.declaredFields.none { it.name == "onClearTrack" })
        assertTrue(PickerActions::class.java.declaredFields.any { it.name == "onSelectTrackNone" })
        assertTrue(R.string::class.java.fields.any { it.name == "picker_track_none" })
    }
}
