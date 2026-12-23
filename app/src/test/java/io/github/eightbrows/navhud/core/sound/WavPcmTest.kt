package io.github.eightbrows.navhud.core.sound

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** WAV の読み方とつなぎ方。アプリに入れた 13 個（res/raw）も読む */
class WavPcmTest {

    private val raw = listOf(File("src/main/res/raw"), File("app/src/main/res/raw")).first { it.exists() }

    private val names = listOf(
        "snd_marker_outer", "snd_marker_middle", "snd_marker_inner", "snd_voice_5000", "snd_voice_2500", "snd_voice_1000",
        "snd_voice_500", "snd_voice_250", "snd_voice_100",
        "snd_voice_50", "snd_voice_30", "snd_voice_10", "snd_passed_chord",
    )

    @Test
    fun bundledFilesHaveTheSameForm() {
        assertEquals(names.sorted(), raw.listFiles()!!.map { it.nameWithoutExtension }.sorted())
        assertEquals(WpSound.entries.size, names.size)
        for (n in names) {
            val w = WavPcm.parse(File(raw, "$n.wav").readBytes())
            assertEquals(n, 22_050, w.sampleRate)
            assertEquals(n, 1, w.channels)
            assertTrue("$n ${w.durationMs}", w.durationMs in 300..2_000)
        }
    }

    @Test
    fun joinAddsSilenceOnlyAtTheHead() {
        val a = WavPcm(1_000, 1, byteArrayOf(1, 2, 3, 4))
        val b = WavPcm(1_000, 1, byteArrayOf(5, 6))
        val j = WavPcm.join(3, listOf(a, b), 0)
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6), j.data)
        assertEquals(6, j.frames)
        assertEquals(6L, j.durationMs)
        assertThrows(IllegalArgumentException::class.java) { WavPcm.join(0, listOf(a, WavPcm(2_000, 1, byteArrayOf(1, 2))), 0) }
    }

    @Test
    fun brokenFilesAreRefused() {
        val ok = File(raw, "snd_voice_10.wav").readBytes()
        assertThrows(IllegalArgumentException::class.java) { WavPcm.parse(ok.copyOf(200)) }
        assertThrows(IllegalArgumentException::class.java) { WavPcm.parse(ByteArray(100)) }
        assertThrows(IllegalArgumentException::class.java) { WavPcm.parse(ok.copyOf(12)) }
    }
}
