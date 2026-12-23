package io.github.eightbrows.navhud.core.sound

import io.github.eightbrows.navhud.core.settings.NavSettings

/**
 * WP の音の前と後ろに足す無音の長さ（設定の「音が途切れる時の調整」。初期値は 0）。Android に依存しない。
 * 頭の無音は、音の機器が起きる間に頭が切れないように、終わりの無音は、機器の遅れの分だけ終わりが切れないように足す
 */
object WpSoundSilence {

    /** 選べる長さ [ms]（頭・終わりで同じ） */
    val CHOICES_MS = listOf(0, 100, 200, 300, 500, 700, 1_000, 1_500)

    /**
     * 頭の無音 [ms]。bluetooth: 音が Bluetooth に出るか（有線のイヤホン・USB はスピーカーと同じ）。
     * awake: 前の音の終わりの無音を流している間か。機器はもう起きているので、足さずにすぐ鳴らす
     */
    fun leadMs(s: NavSettings, bluetooth: Boolean, awake: Boolean): Int = when {
        awake -> 0
        bluetooth -> s.wpSoundLeadBluetoothMs
        else -> s.wpSoundLeadSpeakerMs
    }
}
