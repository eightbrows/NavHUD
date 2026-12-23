package io.github.eightbrows.navhud.core.sound

import io.github.eightbrows.navhud.core.settings.NavSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** WP の音の無音の調整: 出力先ごとの長さの選び方と、音のデータへの足し方 */
class WpSoundSilenceTest {

    private val s = NavSettings(wpSoundLeadBluetoothMs = 700, wpSoundLeadSpeakerMs = 200, wpSoundTailMs = 300)

    @Test
    fun leadFollowsTheOutput() {
        assertEquals(700, WpSoundSilence.leadMs(s, bluetooth = true, awake = false))
        assertEquals(200, WpSoundSilence.leadMs(s, bluetooth = false, awake = false))
        // 初期値は Bluetooth 0.5 秒・スピーカー 0.1 秒
        assertEquals(500, WpSoundSilence.leadMs(NavSettings(), bluetooth = true, awake = false))
        assertEquals(100, WpSoundSilence.leadMs(NavSettings(), bluetooth = false, awake = false))
    }

    @Test
    fun noLeadWhileTheTailOfThePreviousSoundIsRunning() {
        for (bt in listOf(true, false)) assertEquals(0, WpSoundSilence.leadMs(s, bt, awake = true))
    }

    /** 1 秒 1,000 コマの音で、1 コマ = 1 ms */
    private val a = WavPcm(1_000, 1, ByteArray(4) { 1 })
    private val b = WavPcm(1_000, 1, ByteArray(6) { 2 })
    private fun zeros(ms: Int) = ByteArray(ms * 2)

    @Test
    fun silenceIsAddedOnlyBeforeTheFirstAndAfterTheLast() {
        assertArrayEquals(zeros(3) + a.data + zeros(5), WavPcm.join(3, listOf(a), 5).data)
        // 続けて鳴らす音の間には足さない
        val three = WavPcm.join(3, listOf(a, b, a), 5)
        assertArrayEquals(zeros(3) + a.data + b.data + a.data + zeros(5), three.data)
        assertEquals(3L + 2 + 3 + 2 + 5, three.durationMs)
    }

    @Test
    fun zeroSecondsAddsNothing() {
        assertArrayEquals(a.data + b.data, WavPcm.join(0, listOf(a, b), 0).data)
        assertArrayEquals(a.data + zeros(5), WavPcm.join(0, listOf(a), 5).data)
        assertArrayEquals(zeros(3) + a.data, WavPcm.join(3, listOf(a), 0).data)
    }

    /** どの長さも、アプリの音の形（22,050 Hz）で 1 コマの幅の中に合う。ステレオはコマの途中で切れない */
    @Test
    fun everyChoiceHasItsLength() {
        for (ch in 1..2) for (ms in WpSoundSilence.CHOICES_MS) {
            val w = WavPcm(22_050, ch, ByteArray(22_050 * 2 * ch))
            val j = WavPcm.join(ms, listOf(w), ms)
            assertEquals(0, j.data.size % j.frameBytes)
            assertEquals(1_000.0 + 2 * ms, j.frames * 1000.0 / j.sampleRate, 0.1)
        }
    }
}
