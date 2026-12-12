package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 選び方のモード（20261212-D03。軌跡と WP を選ぶ画面）: 履歴優先は軌跡を選ぶと前回組にした WP を自動で選び「（前回の組）」を添える。
 * 選択優先は WP を自動で変えず「（前回の組）」も出さない。最後に選んだモードを覚える。「読み込む」で組を覚えるのはどちらのモードでも同じ
 */
class PickModesTest {

    private class MapStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(vararg keys: String) { keys.forEach { map.remove(it) } }
    }

    private val a = TrackKey("content://doc/gpslogger.zip", "session_20261118_211404/track.csv")
    private val b = TrackKey("content://doc/track.csv")
    private val wp1 = "content://doc/峠.csv"
    private val wp2 = "content://doc/展望台.gpx"
    private val history = listOf(wp1, wp2)
    private val ok: (String) -> Boolean? = { true }

    @Test
    fun historyFirstPicksThePairedWp() {
        val pairs = TrackWpPairs(MapStore(), "pairs")
        pairs.set(a, WpChoice.File(wp1))
        pairs.set(b, WpChoice.None)
        // 組の WP ファイル・「WPなし」を自動で選び、「（前回の組）」を添える
        assertEquals(WpPick(WpChoice.File(wp1), fromPair = true), PickModes.wpFor(PickMode.HISTORY, false, WpChoice.Keep, pairs.get(a), history, ok))
        assertEquals(WpPick(WpChoice.None, fromPair = true), PickModes.wpFor(PickMode.HISTORY, false, WpChoice.File(wp2), pairs.get(b), history, ok))
        // 組がなければ「WPを変えない」（「（前回の組）」なし）
        val c = TrackKey("content://doc/other.csv")
        assertEquals(WpPick(WpChoice.Keep), PickModes.wpFor(PickMode.HISTORY, false, WpChoice.File(wp2), pairs.get(c), history, ok))
        // 組の WP が読めない: 「WPを変えない」と「前回の WP が見つかりません」（「（前回の組）」なし）
        assertEquals(WpPick(WpChoice.Keep, missing = true), PickModes.wpFor(PickMode.HISTORY, false, WpChoice.Keep, pairs.get(a), history) { false })
        // 自分で選び直した WP はそのまま（「（前回の組）」なし）
        assertEquals(WpPick(WpChoice.File(wp2)), PickModes.wpFor(PickMode.HISTORY, true, WpChoice.File(wp2), pairs.get(a), history, ok))
    }

    @Test
    fun selectionFirstNeverChangesTheWp() {
        val pairs = TrackWpPairs(MapStore(), "pairs")
        pairs.set(a, WpChoice.File(wp1))
        pairs.set(b, WpChoice.None)
        for (current in listOf(WpChoice.Keep, WpChoice.None, WpChoice.File(wp2))) {
            for (t in listOf(a, b)) {
                for (touched in listOf(false, true)) {
                    val p = PickModes.wpFor(PickMode.SELECTION, touched, current, pairs.get(t), history, ok)
                    // 選んだものをそのまま。「（前回の組）」も「見つかりません」も出さない
                    assertEquals(WpPick(current), p)
                    assertFalse(p.fromPair)
                    assertFalse(p.missing)
                }
            }
        }
        // 組の WP が読めなくても「見つかりません」は出さない
        assertFalse(PickModes.wpFor(PickMode.SELECTION, false, WpChoice.Keep, pairs.get(a), history) { false }.missing)
    }

    @Test
    fun theLastModeIsRemembered() {
        val kv = MapStore()
        // 初めは履歴優先
        assertEquals(PickMode.HISTORY, PickerMemory(kv).pickMode)
        PickerMemory(kv).pickMode = PickMode.SELECTION
        assertEquals(PickMode.SELECTION, PickerMemory(kv).pickMode)
        PickerMemory(kv).pickMode = PickMode.HISTORY
        assertEquals(PickMode.HISTORY, PickerMemory(kv).pickMode)
        // 読めない値は履歴優先
        kv.put("picker_pick_mode", "???")
        assertEquals(PickMode.HISTORY, PickerMemory(kv).pickMode)
        // ほかの覚え（タブ・プレビュー）とは別
        PickerMemory(kv).pickMode = PickMode.SELECTION
        assertEquals(PickerTab.TRACKS, PickerMemory(kv).tab)
    }

    @Test
    fun loadingRemembersThePairInBothModes() {
        for (mode in PickMode.entries) {
            val pairs = TrackWpPairs(MapStore(), "pairs")
            // 選択優先で選んだ組（軌跡 a と WP 2）を読み込むと覚える
            PickModes.remember(pairs, a, WpChoice.File(wp2))
            assertEquals(mode.name, WpChoice.File(wp2), pairs.get(a))
            // 「WPなし」も覚える。「WPを変えない」は覚え直さない（前の組のまま）
            PickModes.remember(pairs, b, WpChoice.None)
            PickModes.remember(pairs, a, WpChoice.Keep)
            assertEquals(WpChoice.File(wp2), pairs.get(a))
            assertEquals(WpChoice.None, pairs.get(b))
            // 覚えた組は、履歴優先で軌跡を選んだときに使う
            val p = PickModes.wpFor(PickMode.HISTORY, false, WpChoice.Keep, pairs.get(a), history, ok)
            assertEquals(WpChoice.File(wp2), p.choice)
            assertTrue(p.fromPair)
        }
    }
}
