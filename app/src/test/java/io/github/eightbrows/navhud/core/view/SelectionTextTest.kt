package io.github.eightbrows.navhud.core.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 20261211-D02: 「今選んでいる」の 2 行は、ファイル名だけを省かずに全部（長い名前は区切りのあとで折り返せる） */
class SelectionTextTest {

    private fun plain(s: String) = s.replace(SelectionText.BREAK.toString(), "")

    @Test
    fun keepsTheWholeName() {
        val long = "軌跡：session_20261122_121430_とても長い名前のフォルダの中の記録-その2.zip"
        val t = SelectionText.track(long)
        // 文字は省かない（…にしない）。幅のない空白を除けば元のまま
        assertEquals(long, plain(t))
        assertFalse(t.contains("…"))
        assertEquals("WP：route-A.gpx", plain(SelectionText.wp("WP：route-A.gpx")))
    }

    @Test
    fun breaksAfterSeparators() {
        assertEquals("a_\u200Bb-\u200Bc.d/\u200Be", SelectionText.breakable("a_b-c.d/e"))
        // 「.」のあとには入れない（拡張子だけが次の行に行かない）。行の終わりには入れない。区切りのない名前はそのまま
        assertEquals("wp_\u200Bprofile.csv", SelectionText.breakable("wp_profile.csv"))
        assertEquals("track_", SelectionText.breakable("track_"))
        assertEquals("track", SelectionText.breakable("track"))
        // 日付は付けない（行は渡した文字だけ）
        assertEquals("軌跡：track.csv", plain(SelectionText.track("軌跡：track.csv")))
    }
}
