package io.github.eightbrows.navhud.core.sound

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV（16 bit の PCM）の中身。data は波形のバイト列（小さい桁が先） */
class WavPcm(val sampleRate: Int, val channels: Int, val data: ByteArray) {

    /** 1 コマ（全チャンネルの 1 点）のバイト数と、コマの数・長さ */
    val frameBytes: Int get() = channels * 2
    val frames: Int get() = data.size / frameBytes
    val durationMs: Long get() = frames * 1000L / sampleRate

    /** ms の長さのコマの数 */
    fun framesOf(ms: Int): Int = (sampleRate.toLong() * ms / 1000).toInt()

    companion object {
        /** WAV のファイルを読む（16 bit の PCM でなければ例外） */
        fun parse(bytes: ByteArray): WavPcm {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
            require(bytes.size >= 12 && tag(0) == "RIFF" && tag(8) == "WAVE") { "WAV ではない" }
            var rate = 0
            var channels = 0
            var at = 12
            while (at + 8 <= bytes.size) {
                val size = b.getInt(at + 4)
                val body = at + 8
                require(size >= 0 && size <= bytes.size - body) { "WAV が途中で切れている" }
                when (tag(at)) {
                    "fmt " -> {
                        require(size >= 16 && b.getShort(body).toInt() == 1 && b.getShort(body + 14).toInt() == 16) { "16 bit の PCM ではない" }
                        channels = b.getShort(body + 2).toInt()
                        rate = b.getInt(body + 4)
                    }
                    "data" -> {
                        require(rate > 0 && channels in 1..2) { "WAV の形が分からない" }
                        return WavPcm(rate, channels, bytes.copyOfRange(body, body + size - size % (channels * 2)))
                    }
                }
                at = body + size + size % 2
            }
            throw IllegalArgumentException("WAV に音がない")
        }

        /** 最初の音の前に leadMs、最後の音の後に tailMs の無音を付けて、音を順につなぐ（音の間には足さない）。音の形（周波数・チャンネル数）は同じであること */
        fun join(leadMs: Int, sounds: List<WavPcm>, tailMs: Int): WavPcm {
            val first = sounds.first()
            require(sounds.all { it.sampleRate == first.sampleRate && it.channels == first.channels }) { "音の形が違う" }
            fun silence(ms: Int) = ByteArray(first.framesOf(ms) * first.frameBytes)
            return WavPcm(first.sampleRate, first.channels, sounds.fold(silence(leadMs)) { all, w -> all + w.data } + silence(tailMs))
        }
    }
}
