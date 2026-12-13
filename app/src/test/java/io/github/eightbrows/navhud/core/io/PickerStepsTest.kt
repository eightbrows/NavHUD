package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 軌跡と WP を選ぶ画面（FILE）の、選んでいるものの変わり方: 開いたとき・行を選ぶ・✕・お気に入り・履歴の行を消す・
 * お気に入りのファイルを消す。そのあとの「読み込む」で何をするか・確かめを出すかまでを通して見る（PickLoad）
 */
class PickerStepsTest {

    private val a = TrackKey("content://t/a.csv")
    private val z = TrackKey("content://t/s.zip", "session_1/track.csv")
    private val wp1 = "content://w/1.csv"
    private val wp2 = "content://w/2.gpx"

    private fun open(now: PickSelection, recent: String? = null) = PickerSteps.open(now, recent, "loaded.csv", "list1")

    @Test
    fun openingSelectsWhatIsLoadedWithItsNames() {
        // 軌跡は履歴の行の名前が先、なければ読み込んでいるファイルの名前
        assertEquals(PickerPick(a, "a.csv", WpChoice.File(wp1), "list1"), open(PickSelection(a, WpChoice.File(wp1)), recent = "a.csv"))
        assertEquals(PickerPick(a, "loaded.csv", WpChoice.File(wp1), "list1"), open(PickSelection(a, WpChoice.File(wp1))))
        // ファイルのない WP（Current）・なしは名前なし。軌跡なしも名前なし
        assertEquals(PickerPick(null, null, WpChoice.Current, null), open(PickSelection(null, WpChoice.Current)))
        assertEquals(PickerPick(null, null, WpChoice.None, null), open(PickSelection(null, WpChoice.None)))
        // PickSelection.initial から開く
        val now = PickSelection.initial(z, wp2, hasWaypoints = true)
        assertEquals(PickSelection(z, WpChoice.File(wp2)), open(now).selection)
        assertEquals(WpChoice.Current, open(PickSelection.initial(z, null, hasWaypoints = true)).wp)
        assertEquals(WpChoice.None, open(PickSelection.initial(z, wp2, hasWaypoints = false)).wp)
    }

    @Test
    fun rowsAndCrossesChangeOnlyTheirSide() {
        val now = PickSelection(a, WpChoice.File(wp1))
        val p0 = open(now)
        val t = PickerSteps.selectTrack(p0, z, "s.zip")
        assertEquals(PickerPick(z, "s.zip", WpChoice.File(wp1), "list1"), t)
        val w = PickerSteps.selectWp(t, wp2, "2.gpx")
        assertEquals(PickerPick(z, "s.zip", WpChoice.File(wp2), "2.gpx"), w)
        assertEquals(PickerPick(null, null, WpChoice.File(wp2), "2.gpx"), PickerSteps.clearTrack(w))
        assertEquals(PickerPick(z, "s.zip", WpChoice.None, null), PickerSteps.clearWp(w))
        // 読み込む: 変わった側だけ
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Load(z), PickLoad.WpStep.Keep), PickLoad.plan(t.selection, now))
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Clear, PickLoad.WpStep.Load(wp2)), PickLoad.plan(PickerSteps.clearTrack(w).selection, now))
        assertFalse(PickLoad.canLoad(p0.selection, now))
        // 選び直して元に戻したら押せない
        assertFalse(PickLoad.canLoad(PickerSteps.selectWp(PickerSteps.selectTrack(w, a, "a.csv"), wp1, "1.csv").selection, now))
        // 確かめ: WP を外す・替えるときに、書き出していない編集があるときだけ
        assertTrue(PickLoad.confirm(PickLoad.plan(w.selection, now), wpDirty = true))
        assertFalse(PickLoad.confirm(PickLoad.plan(w.selection, now), wpDirty = false))
        assertFalse(PickLoad.confirm(PickLoad.plan(t.selection, now), wpDirty = true))
        assertTrue(PickLoad.confirm(PickLoad.plan(PickerSteps.clearWp(p0).selection, now), wpDirty = true))
        // 変わったか（プレビューを描き直す）
        assertTrue(PickerSteps.changed(p0, t))
        assertFalse(PickerSteps.changed(p0, p0.copy(trackName = "other")))
    }

    @Test
    fun favoritesChangeBothSides() {
        val p0 = open(PickSelection(a, WpChoice.File(wp1)))
        val withWp = PickerSteps.favorite("content://fav/s.zip", Favorite("s.zip", "session_1/track.csv", "2.gpx", 1L), "content://fav/2.gpx")
        assertEquals(PickerPick(TrackKey("content://fav/s.zip", "session_1/track.csv"), "s.zip", WpChoice.File("content://fav/2.gpx"), "2.gpx"), withWp)
        // WP のない組は「なし」
        val noWp = PickerSteps.favorite("content://fav/a.csv", Favorite("a.csv", null, null, 1L), null)
        assertEquals(PickerPick(TrackKey("content://fav/a.csv"), "a.csv", WpChoice.None, null), noWp)
        assertTrue(PickerSteps.changed(p0, noWp))
    }

    @Test
    fun removingARowGoesBackToWhatIsLoaded() {
        val now = PickSelection(a, WpChoice.File(wp1))
        val p = PickerSteps.selectWp(PickerSteps.selectTrack(open(now), z, "s.zip"), wp2, "2.gpx")
        // 選んでいる軌跡の行を消す: 読み込んでいるものに戻す
        assertEquals(PickerPick(a, "loaded.csv", WpChoice.File(wp2), "2.gpx"), PickerSteps.removeTrackRow(p, z, now, "loaded.csv"))
        // 選んでいない行・読み込んでいる軌跡の行: そのまま
        assertSame(p, PickerSteps.removeTrackRow(p, TrackKey("content://t/other.csv"), now, "loaded.csv"))
        val onLoaded = PickerSteps.selectTrack(p, a, "a.csv")
        assertSame(onLoaded, PickerSteps.removeTrackRow(onLoaded, a, now, "loaded.csv"))
        // WP も同じ
        assertEquals(PickerPick(z, "s.zip", WpChoice.File(wp1), "list1"), PickerSteps.removeWpRow(p, wp2, now, "list1"))
        assertSame(p, PickerSteps.removeWpRow(p, wp1, now, "list1"))
        // 何も読み込んでいないとき: 「なし」に戻る
        val empty = PickSelection(null, WpChoice.None)
        val q = PickerSteps.selectWp(PickerSteps.selectTrack(open(empty), z, "s.zip"), wp2, "2.gpx")
        assertEquals(PickerPick(null, null, WpChoice.File(wp2), "2.gpx"), PickerSteps.removeTrackRow(q, z, empty, null))
        assertEquals(PickerPick(z, "s.zip", WpChoice.None, null), PickerSteps.removeWpRow(q, wp2, empty, null))
    }

    @Test
    fun deletedFavoriteFilesAreUnselected() {
        val p = PickerPick(TrackKey("content://fav/a.csv"), "a.csv", WpChoice.File("content://fav/1.csv"), "1.csv")
        assertEquals(PickerPick(null, null, WpChoice.File("content://fav/1.csv"), "1.csv"), PickerSteps.filesGone(p, listOf("content://fav/a.csv")))
        assertEquals(PickerPick(null, null, WpChoice.None, null), PickerSteps.filesGone(p, listOf("content://fav/a.csv", "content://fav/1.csv")))
        assertEquals(p, PickerSteps.filesGone(p, listOf("content://fav/other.csv")))
        val none = PickerSteps.filesGone(PickerPick(null, null, WpChoice.Current, null), listOf("content://fav/a.csv"))
        assertNull(none.track)
        assertEquals(WpChoice.Current, none.wp)
    }
}
