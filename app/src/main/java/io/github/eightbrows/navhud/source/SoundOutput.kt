package io.github.eightbrows.navhud.source

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * WP の音が実際に出る先が Bluetooth かを見分ける。つながっている機器の一覧は見ない（登録や通話用につながっているだけの機器に、メディアの音は出ない）。
 * 有線のイヤホン・USB は Bluetooth ではない（スピーカーと同じ扱い）
 */
internal object SoundOutput {

    /**
     * 音が出る先の種類（AudioDeviceInfo の TYPE_*）に Bluetooth（A2DP・BLE のヘッドセットとスピーカー・配信、補聴器）があるか。通話用の SCO は入れない
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun isBluetooth(types: Collection<Int>): Boolean = types.any {
        when (it) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> true
            else -> false
        }
    }

    /**
     * attrs の音が Bluetooth に出るか。Android 13 からは、その音が出る先を端末に聞く。
     * 前の版にはその聞き方がないので、メディアの音の出力先として選ばれているもの（MediaRouter）で見る。画面のスレッドから呼ぶ
     */
    fun onBluetooth(context: Context, attrs: AudioAttributes): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isBluetooth(context.getSystemService(AudioManager::class.java).getAudioDevicesForAttributes(attrs).map { it.type })
        } else {
            context.getSystemService(MediaRouter::class.java).getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)?.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH
        }
}
