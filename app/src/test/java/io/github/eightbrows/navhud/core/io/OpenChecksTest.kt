package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * FILE の画面を開くたびの確かめ（開けるか・WP の数）と、メモリの覚え（StampMemo）: 大きさ・更新日時が前と同じファイルは前の結果を使い、
 * 変わった・分からないファイルは確かめ直す。端末のファイルは置き換え（FakeProbe）で動かす
 */
class OpenChecksTest {

    private class FakeProbe : OpenChecks.Probe {
        val stamps = HashMap<String, String?>()
        val openable = HashMap<String, Boolean>()
        val counts = HashMap<String, Int?>()
        var opens = 0
        var reads = 0
        override fun stamp(uri: String) = stamps[uri]
        override fun canOpen(uri: String): Boolean { opens++; return openable[uri] ?: false }
        override fun count(uri: String): Int? { reads++; return counts[uri] }
    }

    @Test
    fun unchangedFilesAreNotCheckedAgain() {
        val f = FakeProbe()
        f.stamps["a"] = "10:100"; f.openable["a"] = true
        val c = OpenChecks(f)
        assertEquals(OpenChecks.Result(true), c.check("a", wantCount = false))
        assertEquals(OpenChecks.Result(true), c.check("a", wantCount = false))
        assertEquals(1, f.opens)
        // 変わった（更新日時）: 確かめ直す
        f.stamps["a"] = "10:200"; f.openable["a"] = false
        assertEquals(OpenChecks.Result(false), c.check("a", wantCount = false))
        assertEquals(2, f.opens)
    }

    @Test
    fun unknownStampIsCheckedEveryTime() {
        val f = FakeProbe()
        f.stamps["gone"] = null
        val c = OpenChecks(f)
        repeat(3) { assertEquals(OpenChecks.Result(false), c.check("gone", wantCount = true)) }
        assertEquals(3, f.opens)
        assertEquals(0, f.reads)
    }

    @Test
    fun waypointCountsAreReadOncePerStamp() {
        val f = FakeProbe()
        f.stamps["w"] = "5:1"; f.openable["w"] = true; f.counts["w"] = 7
        f.stamps["bad"] = "6:1"; f.openable["bad"] = true; f.counts["bad"] = null
        val c = OpenChecks(f)
        assertEquals(OpenChecks.Result(true, 7, counted = true), c.check("w", wantCount = true))
        assertEquals(7, c.check("w", wantCount = true).count)
        // 読めなかった数も、変わるまで読み直さない
        assertNull(c.check("bad", wantCount = true).count)
        assertNull(c.check("bad", wantCount = true).count)
        assertEquals(2, f.reads)
        assertEquals(2, f.opens)
        // 開けるかだけを確かめたファイルで、あとから数が要る: 数える
        f.stamps["t"] = "1:1"; f.openable["t"] = true; f.counts["t"] = 3
        c.check("t", wantCount = false)
        assertEquals(3, c.check("t", wantCount = true).count)
        assertEquals(3, f.reads)
        // 開けないファイルは数えない
        f.stamps["x"] = "1:2"; f.openable["x"] = false; f.counts["x"] = 9
        assertEquals(OpenChecks.Result(false), c.check("x", wantCount = true))
        assertEquals(3, f.reads)
    }

    @Test
    fun memoForgetsTheOldestAndUnknownStamps() {
        val m = StampMemo<String>(max = 2)
        m.put("a", "1", "A"); m.put("b", "1", "B")
        m.get("a", "1")
        m.put("c", "1", "C")
        assertEquals("A", m.get("a", "1"))
        assertNull(m.get("b", "1"))
        assertNull(m.get("a", "2"))
        assertNull(m.get("a", null))
        m.put("d", null, "D")
        assertNull(m.get("d", null))
        m.remove("a")
        assertNull(m.get("a", "1"))
        // 鍵の形（キャッシュのファイルと同じ）
        assertEquals("10:-1", PickerCache.knownStamp(10, null))
        assertNull(PickerCache.knownStamp(null, null))
        assertEquals(PickerCache.stamp(3, 4), PickerCache.knownStamp(3, 4))
    }
}
