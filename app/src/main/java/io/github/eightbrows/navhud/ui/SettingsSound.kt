package io.github.eightbrows.navhud.ui

import android.media.AudioManager
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingKey
import io.github.eightbrows.navhud.core.settings.SettingsOutline
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSilence
import io.github.eightbrows.navhud.core.sound.WpSoundSlot

/** 音: WP までの距離で鳴らす音の全体・音量・鳴らし方と、10 枠・無音の調整 */
@Composable
internal fun ItemScope.SoundItems() {
    when (key) {
        SettingKey.WP_SOUND -> Toggle(title(), s.wpSound, note = stringResource(R.string.wp_sound_note), default = def.wpSound, changed = changed) { v ->
            onChange { it.copy(wpSound = v) }
        }
        SettingKey.SOUND_VOLUME -> Choice(
            title(), NavSettings.WP_SOUND_VOLUME_CHOICES_PCT.map { soundVolume(it) to it }, s.wpSoundVolumePct,
            note = stringResource(R.string.sound_volume_note), default = def.wpSoundVolumePct, changed = changed,
        ) { v -> onChange { it.copy(wpSoundVolumePct = v) } }
        SettingKey.SOUND_DUCK -> Toggle(title(), s.wpSoundDuck, default = def.wpSoundDuck, changed = changed) { v -> onChange { it.copy(wpSoundDuck = v) } }
        SettingKey.SOUND_BACKGROUND -> Toggle(
            title(), s.wpSoundBackground, note = stringResource(R.string.sound_background_note), default = def.wpSoundBackground, changed = changed,
        ) { v -> onChange { it.copy(wpSoundBackground = v) } }
        in SettingsOutline.SOUND_SLOT_ITEMS -> {
            val i = SettingsOutline.SOUND_SLOT_ITEMS.indexOf(key)
            SoundSlotRow(i + 1, s.wpSoundSlots[i], def.wpSoundSlots[i], env.onPreviewSound) { next ->
                onChange { it.copy(wpSoundSlots = it.wpSoundSlots.mapIndexed { k, slot -> if (k == i) next else slot }) }
            }
        }
        SettingKey.SOUND_LEAD_BLUETOOTH -> SilenceChoice(s.wpSoundLeadBluetoothMs, def.wpSoundLeadBluetoothMs, stringResource(R.string.sound_lead_note)) { n, v ->
            n.copy(wpSoundLeadBluetoothMs = v)
        }
        SettingKey.SOUND_LEAD_SPEAKER -> SilenceChoice(s.wpSoundLeadSpeakerMs, def.wpSoundLeadSpeakerMs, stringResource(R.string.sound_lead_speaker_note)) { n, v ->
            n.copy(wpSoundLeadSpeakerMs = v)
        }
        SettingKey.SOUND_TAIL -> SilenceChoice(s.wpSoundTailMs, def.wpSoundTailMs, stringResource(R.string.sound_tail_note)) { n, v -> n.copy(wpSoundTailMs = v) }
        else -> Unit
    }
}

/** 無音の長さ 1 つ（秒で選ぶ） */
@Composable
private fun ItemScope.SilenceChoice(now: Int, default: Int, note: String, set: (NavSettings, Int) -> NavSettings) =
    Choice(title(), WpSoundSilence.CHOICES_MS.map { soundSilence(it) to it }, now, note = note, default = default, changed = changed) { v ->
        onChange { set(it, v) }
    }

/** 無音の長さの文字（「0 秒」「0.5 秒」） */
@Composable
internal fun soundSilence(ms: Int): String = if (ms == 0) seconds(0) else secondsOf(ms)

@Composable
internal fun soundVolume(pct: Int): String = if (pct == NavSettings.WP_SOUND_VOLUME_SYSTEM) stringResource(R.string.sound_volume_device) else pct(pct)

/** 枠の 1 行: 番号（下に NEW か回数）・ON / OFF・距離・音・試し聞き。初期値から変えた所は黄色。幅 360dp の画面で文字が切れない幅にする */
@Composable
private fun SoundSlotRow(number: Int, now: WpSoundSlot, default: WpSoundSlot, onPreview: (WpSound) -> Unit, onChange: (WpSoundSlot) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(Modifier.width(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(number.toString(), style = HudText.mono14)
            LocalCountLabel.current?.let { Text(it, style = HudText.count, maxLines = 1) }
            if (LocalNewMark.current) NewMark()
        }
        SettingsSwitch(now.on, true, now.on != default.on) { onChange(now.copy(on = it)) }
        PickMenu(
            WpSoundSlot.DISTANCE_CHOICES_M.map { soundDistance(it) to it }, now.distanceM, default.distanceM, Modifier.width(72.dp),
        ) { onChange(now.copy(distanceM = it)) }
        PickMenu(WpSound.entries.map { soundName(it) to it }, now.sound, default.sound, Modifier.weight(1f)) { onChange(now.copy(sound = it)) }
        val preview = stringResource(R.string.sound_preview)
        Box(Modifier.semantics { contentDescription = preview }) { HudButton("▶", { onPreview(now.sound) }) }
    }
}

/** 今の値を出すボタン（右に ▼。長い名前は 2 行まで）。押すと一覧を出して選ぶ。一覧の初期値の行には「（初期値）」 */
@Composable
private fun <T> PickMenu(options: List<Pair<String, T>>, current: T, default: T, modifier: Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val changed = current != default
    val color = if (changed) HudColors.Changed else HudColors.Scale
    val style = HudText.label.copy(fontSize = 13.sp, color = color, fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal)
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 34.dp).border(if (changed) 1.5.dp else 1.dp, color, RoundedCornerShape(4.dp))
                .clickable { open = true }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                options.first { it.second == current }.first, style = style.copy(lineHeight = 15.sp), modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text("▼", style = style.copy(fontSize = 9.sp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((text, value) in options) {
                val label = if (value == default) stringResource(R.string.sound_menu_default, text) else text
                MenuRow(label, HudColors.Scale, current = value == current) {
                    open = false
                    if (value != current) onPick(value)
                }
            }
        }
    }
}

/** 枠の距離の文字（「500 m」「2.5 km」「通過」） */
@Composable
internal fun soundDistance(m: Int): String = when {
    m == WpSoundSlot.PASSED -> stringResource(R.string.sound_passed)
    m < 1_000 -> "$m m"
    m % 1_000 == 0 -> "${m / 1_000} km"
    else -> "${m / 1_000.0} km"
}

@Composable
internal fun soundName(s: WpSound): String = stringResource(
    when (s) {
        WpSound.MARKER_OUTER -> R.string.sound_marker_outer
        WpSound.MARKER_MIDDLE -> R.string.sound_marker_middle
        WpSound.MARKER_INNER -> R.string.sound_marker_inner
        WpSound.VOICE_5000 -> R.string.sound_voice_5000
        WpSound.VOICE_2500 -> R.string.sound_voice_2500
        WpSound.VOICE_1000 -> R.string.sound_voice_1000
        WpSound.VOICE_500 -> R.string.sound_voice_500
        WpSound.VOICE_250 -> R.string.sound_voice_250
        WpSound.VOICE_100 -> R.string.sound_voice_100
        WpSound.VOICE_50 -> R.string.sound_voice_50
        WpSound.VOICE_30 -> R.string.sound_voice_30
        WpSound.VOICE_10 -> R.string.sound_voice_10
        WpSound.PASSED_CHORD -> R.string.sound_passed_chord
    },
)

/** 枠の値を 1 行にした文字（設定ファイルの違いの画面。「ON・500 m・マーカー 中間」） */
@Composable
internal fun soundSlotText(slot: WpSoundSlot): String =
    stringResource(R.string.sound_slot_value, if (slot.on) "ON" else "OFF", soundDistance(slot.distanceM), soundName(slot.sound))

/** ダイアログと FILE の画面は別の窓なので、音量ボタンでメディアの音量が変わることを、その窓にも伝える（中身のいちばん上で呼ぶ） */
@Composable
internal fun MediaVolumeKeys() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    LaunchedEffect(window) { window?.volumeControlStream = AudioManager.STREAM_MUSIC }
}
