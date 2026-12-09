package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 軌跡と WP を選ぶ画面（20261209-D06）: 軌跡 → WP の組の記憶、軌跡を選んだときに下の一覧で自動で選ぶもの、読めない WP、
 * 画面を開いたときの軌跡、コメントの省き方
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
    fun pairsAreRememberedPerTrackAndSession() {
        val kv = MapStore()
        val p = TrackWpPairs(kv, "pairs")
        p.set(a, WpChoice.File(wp1))
        p.set(b, WpChoice.None)
        p.set(c, WpChoice.File(wp2))
        assertEquals(WpChoice.File(wp1), p.get(a))
        assertEquals(WpChoice.None, p.get(b))
        assertEquals(WpChoice.File(wp2), p.get(c))
        // 「WPを変えない」は組を作らない（前の組のまま）
        p.set(a, WpChoice.Keep)
        assertEquals(WpChoice.File(wp1), p.get(a))
        // 覚え直す
        p.set(a, WpChoice.None)
        assertEquals(WpChoice.None, p.get(a))
        // 保存の文字から読み直しても同じ
        assertEquals(p.all(), TrackWpPairs(kv, "pairs").all())
        // 軌跡の履歴にない軌跡の組は忘れる
        p.prune(listOf(a, c))
        assertNull(p.get(b))
        assertEquals(setOf(a, c), p.all().keys)
        p.prune(emptyList())
        assertNull(kv.get("pairs"))
        // 読めない行は飛ばす
        assertEquals(mapOf(c to WpChoice.None), TrackWpPairs.decode("x\n\t\t-\ncontent://doc/track.csv\t\t-\na\tb"))
    }

    @Test
    fun autoPickFollowsThePair() {
        val history = listOf(wp1, wp2)
        // 組がなければ「WPを変えない」
        assertEquals(AutoWp(WpChoice.Keep), TrackWpPairs.autoPick(null, history) { true })
        // 組が「WPなし」なら「WPなし」
        assertEquals(AutoWp(WpChoice.None), TrackWpPairs.autoPick(WpChoice.None, history) { true })
        // 組の WP（読める・確かめている間）
        assertEquals(AutoWp(WpChoice.File(wp1)), TrackWpPairs.autoPick(WpChoice.File(wp1), history) { true })
        assertEquals(AutoWp(WpChoice.File(wp1)), TrackWpPairs.autoPick(WpChoice.File(wp1), history) { null })
    }

    /** 組の WP ファイルが読めない（消えた・読む許可が切れた・履歴から外した）: 「WPを変えない」と「前回の WP が見つかりません」 */
    @Test
    fun unreadableWpFallsBackToKeep() {
        val history = listOf(wp1, wp2)
        assertEquals(AutoWp(WpChoice.Keep, missing = true), TrackWpPairs.autoPick(WpChoice.File(wp1), history) { it != wp1 })
        assertEquals(AutoWp(WpChoice.Keep, missing = true), TrackWpPairs.autoPick(WpChoice.File("content://doc/消えた.csv"), history) { true })
    }

    /** 画面を開いたとき: 前回読み込んだ軌跡（なければ履歴のいちばん上）。2 回目は「読み込む」だけで済む */
    @Test
    fun initialTrackIsTheLastLoaded() {
        val history = listOf(c, a, b)
        assertEquals(a, TrackWpPairs.initialTrack(history, a))
        assertEquals(b, TrackWpPairs.initialTrack(history, b))
        // 前回の軌跡が履歴にない → いちばん上
        assertEquals(c, TrackWpPairs.initialTrack(history, TrackKey("content://doc/other.csv")))
        assertEquals(c, TrackWpPairs.initialTrack(history, null))
        // 前回はセッションの分からない zip（前の版）で、その zip の行がある
        assertEquals(TrackKey(zip), TrackWpPairs.initialTrack(listOf(c, TrackKey(zip)), TrackKey(zip, "x/track.csv")))
        assertNull(TrackWpPairs.initialTrack(emptyList(), a))
    }

    /** 2 回目: 前回の軌跡と、組にした WP が選ばれている */
    @Test
    fun secondTimeOnlyNeedsLoad() {
        val p = TrackWpPairs(MapStore(), "pairs")
        // 1 回目: 軌跡 a と WP 峠.csv を選んで「読み込む」
        p.set(a, WpChoice.File(wp1))
        // 2 回目: 画面を開くと a と 峠.csv
        val t = TrackWpPairs.initialTrack(listOf(a, c), a)
        assertEquals(a, t)
        assertEquals(AutoWp(WpChoice.File(wp1)), TrackWpPairs.autoPick(p.get(t!!), listOf(wp1)) { true })
        // 上で別の軌跡を選ぶと、その組（なければ「WPを変えない」）
        assertEquals(AutoWp(WpChoice.Keep), TrackWpPairs.autoPick(p.get(c), listOf(wp1)) { true })
    }

    @Test
    fun commentPreview() {
        assertEquals(40, Tuning.TRACK_COMMENT_PREVIEW_MAX)
        assertNull(TrackWpPairs.commentPreview(null))
        assertNull(TrackWpPairs.commentPreview(""))
        assertNull(TrackWpPairs.commentPreview("  \n "))
        assertEquals("自動車走行ログ", TrackWpPairs.commentPreview(" 自動車走行ログ "))
        // 改行・タブは空白に
        assertEquals("1 行目 2 行目", TrackWpPairs.commentPreview("1 行目\n2 行目"))
        // 40 文字ちょうどは省かない、41 文字は 40 文字と「…」
        val forty = "あ".repeat(40)
        assertEquals(forty, TrackWpPairs.commentPreview(forty))
        assertEquals(forty + "…", TrackWpPairs.commentPreview(forty + "い"))
        // サロゲートの組も 1 文字
        assertEquals("🚗".repeat(5) + "…", TrackWpPairs.commentPreview("🚗".repeat(6), max = 5))
    }
}
