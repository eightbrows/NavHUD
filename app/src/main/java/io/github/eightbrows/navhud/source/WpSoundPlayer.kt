package io.github.eightbrows.navhud.source

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.sound.WavPcm
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSilence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * WP の音を鳴らす。端末のメディアの音量で鳴らし、端末の音量の設定は変えない。
 * ファイルを読む・鳴らすのは画面と計算のスレッドの外。鳴らすたびに音の部品（AudioTrack・音声フォーカス）を作り、終わりの無音まで流し終わったら放す。
 * 鳴っている間に次を鳴らすと、前の音を止める。終わりの無音を流している間なら、次の音は頭の無音なしですぐ鳴らす。通話中は鳴らさない
 */
class WpSoundPlayer(private val context: Context, private val scope: CoroutineScope) {

    private var job: Job? = null

    /** 音は鳴り終わり、終わりの無音を流している間か */
    @Volatile
    private var inTail = false

    /** sounds を順に続けて鳴らす。音量・無音の長さ・ほかのアプリの音を小さくしてもらうかは s の値。画面のスレッドから呼ぶ */
    fun play(sounds: List<WpSound>, s: NavSettings) {
        if (sounds.isEmpty()) return
        val before = job
        val awake = inTail
        job = scope.launch(Dispatchers.IO) {
            before?.cancelAndJoin()
            try {
                ring(sounds, s, awake)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 音が出せなくても、ナビは続ける
                Log.w(LOG, "WP の音を鳴らせない", e)
            }
        }
    }

    private suspend fun ring(sounds: List<WpSound>, s: NavSettings, awake: Boolean) {
        val am = context.getSystemService(AudioManager::class.java)
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION) return
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val bluetooth = withContext(Dispatchers.Main) { SoundOutput.onBluetooth(context, attrs) }
        val lead = WpSoundSilence.leadMs(s, bluetooth, awake)
        val pcm = WavPcm.join(lead, sounds.map { w -> WavPcm.parse(context.resources.openRawResource(fileOf(w)).use { it.readBytes() }) }, s.wpSoundTailMs)
        val soundEnd = pcm.frames - pcm.framesOf(s.wpSoundTailMs)
        val focus = if (s.wpSoundDuck) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs).build()
        } else null
        var track: AudioTrack? = null
        try {
            // 取れなくても（ほかのアプリが渡さないとき）、重ねて鳴らす
            focus?.let(am::requestAudioFocus)
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(pcm.sampleRate)
                        .setChannelMask(if (pcm.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO).build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.data.size)
                .build()
            track.write(pcm.data, 0, pcm.data.size)
            if (s.wpSoundVolumePct != NavSettings.WP_SOUND_VOLUME_SYSTEM) track.setVolume(s.wpSoundVolumePct / 100f)
            track.play()
            // 流し終わったかは、時計ではなく流した所で見る（Bluetooth の機器が起きるまで、流し始めが遅れるので）
            val start = SystemClock.elapsedRealtime()
            val limit = pcm.durationMs + Tuning.WP_SOUND_END_LIMIT_MS
            while (true) {
                val at = track.playbackHeadPosition
                if (at >= pcm.frames || SystemClock.elapsedRealtime() - start > limit) break
                inTail = at >= soundEnd
                delay(Tuning.WP_SOUND_POLL_MS)
            }
            Log.d(LOG, "bluetooth=$bluetooth lead=$lead tail=${s.wpSoundTailMs} data=${pcm.durationMs} played=${SystemClock.elapsedRealtime() - start} ms")
        } finally {
            inTail = false
            track?.release()
            focus?.let(am::abandonAudioFocusRequest)
        }
    }

    private fun fileOf(s: WpSound): Int = when (s) {
        WpSound.MARKER_OUTER -> R.raw.snd_marker_outer
        WpSound.MARKER_MIDDLE -> R.raw.snd_marker_middle
        WpSound.MARKER_INNER -> R.raw.snd_marker_inner
        WpSound.VOICE_5000 -> R.raw.snd_voice_5000
        WpSound.VOICE_2500 -> R.raw.snd_voice_2500
        WpSound.VOICE_1000 -> R.raw.snd_voice_1000
        WpSound.VOICE_500 -> R.raw.snd_voice_500
        WpSound.VOICE_250 -> R.raw.snd_voice_250
        WpSound.VOICE_100 -> R.raw.snd_voice_100
        WpSound.VOICE_50 -> R.raw.snd_voice_50
        WpSound.VOICE_30 -> R.raw.snd_voice_30
        WpSound.VOICE_10 -> R.raw.snd_voice_10
        WpSound.PASSED_CHORD -> R.raw.snd_passed_chord
    }

    private companion object {
        const val LOG = "NavHUD-sound"
    }
}
