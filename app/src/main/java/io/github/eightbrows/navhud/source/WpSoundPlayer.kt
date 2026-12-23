package io.github.eightbrows.navhud.source

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.sound.WavPcm
import io.github.eightbrows.navhud.core.sound.WpSound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * WP の音を鳴らす。端末のメディアの音量で鳴らし、端末の音量の設定は変えない。
 * ファイルを読む・鳴らすのは画面と計算のスレッドの外。鳴らすたびに音の部品（AudioTrack・音声フォーカス）を作り、鳴り終わったら放す。
 * 鳴っている間に次を鳴らすと、前の音を止める。通話中は鳴らさない
 */
class WpSoundPlayer(private val context: Context, private val scope: CoroutineScope) {

    private var job: Job? = null

    /** sounds を順に続けて鳴らす。duck なら、鳴る間だけほかのアプリの音を小さくしてもらう。画面のスレッドから呼ぶ */
    fun play(sounds: List<WpSound>, volumePct: Int, duck: Boolean) {
        if (sounds.isEmpty()) return
        val before = job
        job = scope.launch(Dispatchers.IO) {
            before?.cancelAndJoin()
            try {
                ring(sounds, volumePct, duck)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 音が出せなくても、ナビは続ける
                Log.w(LOG, "WP の音を鳴らせない", e)
            }
        }
    }

    private suspend fun ring(sounds: List<WpSound>, volumePct: Int, duck: Boolean) {
        val am = context.getSystemService(AudioManager::class.java)
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION) return
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val lead = if (onBluetooth(am, attrs)) Tuning.WP_SOUND_LEAD_BLUETOOTH_MS else Tuning.WP_SOUND_LEAD_MS
        val pcm = WavPcm.join(lead, sounds.map { s -> WavPcm.parse(context.resources.openRawResource(fileOf(s)).use { it.readBytes() }) })
        val focus = if (duck) {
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
            if (volumePct != NavSettings.WP_SOUND_VOLUME_SYSTEM) track.setVolume(volumePct / 100f)
            track.play()
            delay(pcm.durationMs + Tuning.WP_SOUND_TAIL_MS)
        } finally {
            track?.release()
            focus?.let(am::abandonAudioFocusRequest)
        }
    }

    /** メディアの音が Bluetooth に出るか（Android 12 以前は、つながっている出力に Bluetooth があるか） */
    private fun onBluetooth(am: AudioManager, attrs: AudioAttributes): Boolean {
        val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) am.getAudioDevicesForAttributes(attrs)
        else am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        return devices.any { it.type in BLUETOOTH }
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

        /** Bluetooth の出力の種類（A2DP・BLE のヘッドセットとスピーカー・配信、補聴器）。通話用の SCO はメディアの音が出ないので入れない */
        val BLUETOOTH: Set<Int> = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add(AudioDeviceInfo.TYPE_HEARING_AID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
                add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(AudioDeviceInfo.TYPE_BLE_BROADCAST)
        }
    }
}
