package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.Tuning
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
 * 軌跡と WP を選ぶ画面（20261212-D08 に作り直した）: 選んでいるのは「軌跡: ファイルかなし」「WP: ファイルかなし」の 2 つだけ。
 * 開いたときは今読み込んでいるもの。軌跡のタブの行は軌跡だけ、WP タブの行は WP だけ、お気に入りの行は両方を替える。✕ でなし。
 * 「読み込む」は変わった側だけ。何も変わっていなければ押せない。☆ は軌跡を選んでいるときだけ。コメントの省き方（20261209-D06）
 */
class TrackWpPicksTest {

    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(vararg keys: String) { keys.forEach { map.remove(it) } }
    }

    private val zip = "content://doc/gpslogger.zip"
    private val a = TrackKey(zip, "session_20261118_211404/track.csv")
    private val b = TrackKey(zip, "session_20261118_201957/track.csv")
    private val c = TrackKey("content://doc/track.csv")
    private val wp1 = "content://doc/峠.csv"
    private val wp2 = "content://doc/街.gpx"

    @Test
    fun openingStartsFromWhatIsLoaded() {
        assertEquals(PickSelection(a, WpChoice.File(wp1)), PickSelection.initial(a, wp1, hasWaypoints = true))
        // 読み込んでいなければ「なし」
        assertEquals(PickSelection(null, WpChoice.None), PickSelection.initial(null, null, hasWaypoints = false))
        assertEquals(PickSelection(c, WpChoice.None), PickSelection.initial(c, null, hasWaypoints = false))
        // ファイルのない WP（貼り付け・追加で作った）は Current。ファイルがあっても WP が空なら「なし」
        assertEquals(PickSelection(null, WpChoice.Current), PickSelection.initial(null, null, hasWaypoints = true))
        assertEquals(PickSelection(null, WpChoice.None), PickSelection.initial(null, wp1, hasWaypoints = false))
    }

    @Test
    fun rowsChangeOnlyTheirSideAndFavoritesChangeBoth() {
        val s = PickSelection(a, WpChoice.File(wp1))
        // 軌跡のタブの行（フォルダ・履歴・ほかの場所から選ぶ…）: 軌跡だけ
        assertEquals(PickSelection(c, WpChoice.File(wp1)), s.withTrack(c))
        assertEquals(PickSelection(b, WpChoice.None), PickSelection(null, WpChoice.None).withTrack(b))
        // WP タブの行: WP だけ
        assertEquals(PickSelection(a, WpChoice.File(wp2)), s.withWp(wp2))
        assertEquals(PickSelection(null, WpChoice.File(wp2)), PickSelection(null, WpChoice.Current).withWp(wp2))
        // お気に入りの行: 両方（WP のない組は「なし」）
        assertEquals(PickSelection(c, WpChoice.File(wp2)), PickSelection.favorite(c, wp2))
        assertEquals(PickSelection(b, WpChoice.None), PickSelection.favorite(b, null))
        // ✕ でその側を「なし」に（もう一方はそのまま）
        assertEquals(PickSelection(null, WpChoice.File(wp1)), s.clearTrack())
        assertEquals(PickSelection(a, WpChoice.None), s.clearWp())
        assertEquals(PickSelection(null, WpChoice.None), s.clearTrack().clearWp())
        assertEquals(PickSelection(a, WpChoice.None), PickSelection(a, WpChoice.Current).clearWp())
    }

    @Test
    fun loadAppliesOnlyWhatChanged() {
        val now = PickSelection(a, WpChoice.File(wp1))
        // 変わっていなければ押せない
        assertFalse(PickLoad.canLoad(now, now))
        assertTrue(PickLoad.plan(now, now).nothing)
        // 軌跡だけ
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Load(c), PickLoad.WpStep.Keep), PickLoad.plan(now.withTrack(c), now))
        // WP だけ
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Keep, PickLoad.WpStep.Load(wp2)), PickLoad.plan(now.withWp(wp2), now))
        // お気に入り（両方）
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Load(b), PickLoad.WpStep.Load(wp2)), PickLoad.plan(PickSelection.favorite(b, wp2), now))
        // なしは外す
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Clear, PickLoad.WpStep.Keep), PickLoad.plan(now.clearTrack(), now))
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Keep, PickLoad.WpStep.Clear), PickLoad.plan(now.clearWp(), now))
        assertEquals(PickLoad.Plan(PickLoad.TrackStep.Clear, PickLoad.WpStep.Clear), PickLoad.plan(now.clearTrack().clearWp(), now))
        // 何も読み込んでいないときに、なしのまま: 押せない
        val empty = PickSelection(null, WpChoice.None)
        assertFalse(PickLoad.canLoad(empty, empty))
        assertTrue(PickLoad.canLoad(empty.withTrack(c), empty))
        // 選び直して元に戻したら押せない（同じ軌跡・同じ WP）
        assertFalse(PickLoad.canLoad(now.withTrack(c).withTrack(a).clearWp().withWp(wp1), now))
        // ファイルのない今の WP（Current）は、そのままなら読み込まない。✕ で外せる
        val cur = PickSelection(c, WpChoice.Current)
        assertEquals(PickLoad.WpStep.Keep, PickLoad.plan(cur.withTrack(a), cur).wp)
        assertEquals(PickLoad.WpStep.Clear, PickLoad.plan(cur.clearWp(), cur).wp)
    }

    @Test
    fun confirmOnlyWhenUnexportedWpEditsWouldBeLost() {
        val now = PickSelection(a, WpChoice.File(wp1))
        for (dirty in listOf(false, true)) {
            // 軌跡を外す・替えるときは出さない
            assertFalse(PickLoad.confirm(PickLoad.plan(now.clearTrack(), now), dirty))
            assertFalse(PickLoad.confirm(PickLoad.plan(now.withTrack(c), now), dirty))
            // WP を外す・替える: 書き出していない編集があるときだけ
            assertEquals(dirty, PickLoad.confirm(PickLoad.plan(now.clearWp(), now), dirty))
            assertEquals(dirty, PickLoad.confirm(PickLoad.plan(now.withWp(wp2), now), dirty))
            assertEquals(dirty, PickLoad.confirm(PickLoad.plan(PickSelection.favorite(b, wp2), now), dirty))
        }
        // WP 設定の画面のクリア・逆順、軌跡を外す
        assertTrue(ConfirmRules.clearWaypoints(dirty = true))
        assertFalse(ConfirmRules.clearWaypoints(dirty = false))
        assertFalse(ConfirmRules.REVERSE_WAYPOINTS)
        assertFalse(ConfirmRules.CLEAR_TRACK)
    }

    @Test
    fun starNeedsATrack() {
        assertTrue(PickSelection(a, WpChoice.File(wp1)).canStar)
        // WP がなしの組も入れられる
        assertTrue(PickSelection(a, WpChoice.None).canStar)
        assertFalse(PickSelection(null, WpChoice.File(wp1)).canStar)
        assertFalse(PickSelection(null, WpChoice.None).canStar)
        // ファイルのない WP は組にできない
        assertFalse(PickSelection(a, WpChoice.Current).canStar)
        assertTrue(TrackPickerUi(track = a, wp = WpChoice.None).selection.canStar)
    }

    /** 軌跡をなしにして読み込んだあとは、読み込んでいないときと同じ（NavEngine.clearReplayTrack） */
    @Test
    fun afterClearingTheTrackItIsGone() {
        val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        e.setReplayTrack(listOf(TrackPoint(TestGeo.LAT0, TestGeo.LON0, 1_000), TrackPoint(TestGeo.lat(100.0), TestGeo.LON0, 11_000)))
        e.onFix(Fix(timeMs = 1_000, lat = TestGeo.LAT0, lon = TestGeo.LON0), 1_000)
        val now = PickSelection(c, WpChoice.None)
        val plan = PickLoad.plan(now.clearTrack(), now)
        val after = if (plan.track == PickLoad.TrackStep.Clear) e.clearReplayTrack() else e.state
        assertTrue(after.replayTrack.isEmpty())
        assertNull(after.fix)
    }

    /** 前の選び方のモード・組の覚え・「軌跡なし」「WPなし」「WPを変えない」の行はない。前の版の覚えは読み込みのときに消す */
    @Test
    fun oldModesAndRowsAreGone() {
        val kv = MapStore()
        kv.put("picker_pick_mode", "SELECTION")
        kv.put("picker_tab", "WPS")
        val m = PickerMemory(kv)
        assertNull(kv.get("picker_pick_mode"))
        assertEquals(PickerTab.WPS, m.tab)
        assertEquals(listOf("picker_pick_mode"), PickerMemory.OBSOLETE_KEYS)
        val fields = PickerActions::class.java.declaredFields.map { it.name }
        assertTrue("onClearTrack" in fields && "onClearWp" in fields)
        assertTrue(listOf("onMode", "onSelectTrackNone").none { it in fields })
        assertTrue(TrackPickerUi::class.java.declaredFields.none { it.name in setOf("mode", "trackNone", "wpTouched", "wpFromPair", "wpMissing") })
        val strings = R.string::class.java.fields.map { it.name }.toSet()
        for (gone in listOf("picker_mode_history", "picker_mode_selection", "picker_from_pair", "picker_track_none", "picker_keep", "picker_none", "picker_wp_missing")) {
            assertFalse(gone, gone in strings)
        }
        assertTrue("picker_sel_none" in strings && "picker_clear_track" in strings && "picker_clear_wp" in strings)
    }

    @Test
    fun commentPreview() {
        assertEquals(40, Tuning.TRACK_COMMENT_PREVIEW_MAX)
        assertNull(TrackRows.commentPreview(null))
        assertNull(TrackRows.commentPreview(""))
        assertNull(TrackRows.commentPreview("  \n "))
        assertEquals("自動車走行ログ", TrackRows.commentPreview(" 自動車走行ログ "))
        // 改行・タブは空白に
        assertEquals("1 行目 2 行目", TrackRows.commentPreview("1 行目\n2 行目"))
        // 40 文字ちょうどは省かない、41 文字は 40 文字と「…」
        val forty = "あ".repeat(40)
        assertEquals(forty, TrackRows.commentPreview(forty))
        assertEquals(forty + "…", TrackRows.commentPreview(forty + "い"))
        // サロゲートの組も 1 文字
        assertEquals("🚗".repeat(5) + "…", TrackRows.commentPreview("🚗".repeat(6), max = 5))
    }
}
