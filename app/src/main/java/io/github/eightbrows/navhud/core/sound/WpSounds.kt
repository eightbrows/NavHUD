package io.github.eightbrows.navhud.core.sound

/** WP の音で選べる音（アプリに入れた WAV。ファイルは source の WpSoundPlayer で res/raw につなぐ）。並びは設定画面の一覧の順。名前は保存に使うので変えない */
enum class WpSound {
    MARKER_OUTER, MARKER_MIDDLE, MARKER_INNER,
    VOICE_5000, VOICE_2500, VOICE_1000, VOICE_500, VOICE_250, VOICE_100, VOICE_50, VOICE_30, VOICE_10,
    PASSED_CHORD,
}

/**
 * WP の音の 1 つの枠: ON / OFF・鳴らす距離 [m]（PASSED は通り過ぎたとき）・音
 */
data class WpSoundSlot(val on: Boolean, val distanceM: Int, val sound: WpSound) {

    /** 保存の文字（「ON:1000:MARKER_OUTER」「OFF:PASSED:PASSED_CHORD」） */
    fun encode(): String = listOf(if (on) "ON" else "OFF", if (distanceM == PASSED) PASSED_NAME else distanceM.toString(), sound.name).joinToString(":")

    companion object {
        /** 距離の代わりの「通過」。いちばん近い距離として比べるので 0 */
        const val PASSED = 0
        private const val PASSED_NAME = "PASSED"

        /** 選べる距離 [m]（最後は通過） */
        val DISTANCE_CHOICES_M = listOf(10, 20, 30, 50, 100, 200, 250, 300, 500, 1_000, 2_000, 2_500, 3_000, 5_000, 10_000, 20_000, PASSED)

        /** 10 枠の初期値（距離の大きい順。どれも OFF） */
        val DEFAULTS = listOf(
            WpSoundSlot(false, 5_000, WpSound.VOICE_5000),
            WpSoundSlot(false, 2_500, WpSound.VOICE_2500),
            WpSoundSlot(false, 1_000, WpSound.VOICE_1000),
            WpSoundSlot(false, 500, WpSound.VOICE_500),
            WpSoundSlot(false, 250, WpSound.VOICE_250),
            WpSoundSlot(false, 100, WpSound.VOICE_100),
            WpSoundSlot(false, 50, WpSound.VOICE_50),
            WpSoundSlot(false, 30, WpSound.VOICE_30),
            WpSoundSlot(false, 10, WpSound.VOICE_10),
            WpSoundSlot(false, PASSED, WpSound.PASSED_CHORD),
        )

        /** 保存の文字を読む（形が違う・選べない距離や音なら null） */
        fun decode(s: String?): WpSoundSlot? {
            val p = s?.trim()?.split(':')?.takeIf { it.size == 3 } ?: return null
            val on = when (p[0]) { "ON" -> true; "OFF" -> false; else -> return null }
            val m = if (p[1] == PASSED_NAME) PASSED else p[1].toIntOrNull()?.takeIf { it != PASSED && it in DISTANCE_CHOICES_M } ?: return null
            val sound = WpSound.entries.firstOrNull { it.name == p[2] } ?: return null
            return WpSoundSlot(on, m, sound)
        }
    }
}
