package io.github.eightbrows.navhud.source

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 音が出る先の種類から Bluetooth かを見分ける（端末に聞く所は実機とエミュレータで確かめる） */
class SoundOutputTest {

    @Test
    fun mediaOverBluetooth() {
        for (t in listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID,
        )) assertTrue("$t", SoundOutput.isBluetooth(listOf(t)))
    }

    @Test
    fun speakerWiredUsbAndCallsAreNotBluetooth() {
        for (t in listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        )) assertFalse("$t", SoundOutput.isBluetooth(listOf(t)))
        assertFalse(SoundOutput.isBluetooth(emptyList()))
    }
}
