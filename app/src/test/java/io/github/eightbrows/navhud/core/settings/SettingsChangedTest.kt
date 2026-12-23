package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import kotlin.random.Random

/**
 * 「初期値から変えた」の決まりは 1 つ（SettingsFilter.changedItems）: 設定画面の項目の印と、絞り込みの「変えた項目」が同じになる。
 * 印の決まりは前の版では項目ごとに画面に書いてあった。その式（REF）と、全部の項目の 1 つずつを変えた設定・
 * いくつかを一緒に変えた設定で比べる
 */
class SettingsChangedTest {

    /** 画面の項目が見るもの（今の設定・初期値・表示言語・開発者モード） */
    private class Ctx(val s: NavSettings, val def: NavSettings, val lang: LanguageMode, val dev: Boolean)

    /** 前の版の画面の印の式（項目ごと） */
    private val REF: Map<SettingKey, Ctx.() -> Boolean> = mapOf<SettingKey, Ctx.() -> Boolean>(
        SettingKey.OWNSHIP_POSITION to { s.ownshipPosition != def.ownshipPosition },
        SettingKey.GS_AVERAGE to { s.activePreset.gsAverageSec != def.activePreset.gsAverageSec },
        SettingKey.ETA_AVERAGE to { s.activePreset.etaAverageSec != def.activePreset.etaAverageSec },
        SettingKey.ETA_FACTOR to { NavSettings.etaFactorChoice(s.activePreset.etaFactor) != NavSettings.etaFactorChoice(def.activePreset.etaFactor) },
        SettingKey.PAN_RETURN to { s.panReturnSec != def.panReturnSec },
        SettingKey.RANGE_STEPS to { s.activePreset.rangeStepsKm != def.activePreset.rangeStepsKm },
        SettingKey.INITIAL_RANGE to { s.activePreset.initialRangeKm != def.activePreset.initialRangeKm },
        SettingKey.AUTO_ON_START to { s.activePreset.autoRange != def.activePreset.autoRange },
        SettingKey.AUTO_MIN to { s.activePreset.autoMinRangeKm != def.activePreset.autoMinRangeKm },
        SettingKey.AUTO_MAX to { s.activePreset.autoMaxRangeKm != def.activePreset.autoMaxRangeKm },
        SettingKey.AUTO_WIDEN to { s.activePreset.autoWiden != def.activePreset.autoWiden },
        SettingKey.AUTO_WIDEN_SPEED to { s.activePreset.autoWidenKmh != def.activePreset.autoWidenKmh },
        SettingKey.AUTO_WIDEN_STEPS to { s.activePreset.autoWidenSteps != def.activePreset.autoWidenSteps },
        SettingKey.AUTO_WIDEN_SEC to { s.activePreset.autoWidenSec != def.activePreset.autoWidenSec },
        SettingKey.AUTO_WIDEN_BACK_SEC to { s.activePreset.autoWidenBackSec != def.activePreset.autoWidenBackSec },
        SettingKey.ZOOM_IN_DELAY to { s.activePreset.autoRangeZoomInDelaySec != def.activePreset.autoRangeZoomInDelaySec },
        SettingKey.HOLD_AFTER_WP to { s.activePreset.autoHoldAfterWpSec != def.activePreset.autoHoldAfterWpSec },
        SettingKey.ZOOM_IN_RATIO to { kotlin.math.abs(s.activePreset.autoZoomInDistRatio - def.activePreset.autoZoomInDistRatio) > 1e-9 },
        SettingKey.BASE_MAP to { s.baseMap != def.baseMap },
        SettingKey.WP_BUTTONS to { s.wpButtonsMax != def.wpButtonsMax },
        SettingKey.HUD_WP_COUNT to { s.hudWpCount != def.hudWpCount },
        SettingKey.WP_RING to { s.activePreset.wpRing != def.activePreset.wpRing },
        SettingKey.ARRIVAL_RADIUS to { s.activePreset.reachRadiusM != def.activePreset.reachRadiusM },
        SettingKey.SIDE_PASS to { s.activePreset.sidePass != def.activePreset.sidePass },
        SettingKey.SIDE_PASS_MAX to { s.activePreset.sidePassMaxM != def.activePreset.sidePassMaxM },
        SettingKey.SIDE_PASS_DEPART to { s.activePreset.sidePassDepartM != def.activePreset.sidePassDepartM },
        SettingKey.SIDE_PASS_MIN_SPEED to { s.activePreset.sidePassMinKmh != def.activePreset.sidePassMinKmh },
        SettingKey.PASS_DETECTION to { s.activePreset.passDetection != def.activePreset.passDetection },
        SettingKey.PASS_MAX to { s.activePreset.passMaxApproachM != def.activePreset.passMaxApproachM },
        SettingKey.PASS_DEPART to { s.activePreset.passDepartM != def.activePreset.passDepartM },
        SettingKey.PASS_HOLD to { s.activePreset.passHoldSec != def.activePreset.passHoldSec },
        SettingKey.PREDICT_RINGS to { s.activePreset.predictRings != def.activePreset.predictRings },
        SettingKey.PREDICT_RING_STYLE to { s.activePreset.predictRingStyle != def.activePreset.predictRingStyle },
        SettingKey.PREDICT_TEXT_SIZE to { s.activePreset.predictTextPct != def.activePreset.predictTextPct },
        SettingKey.PREDICT_KEEP_RING to { s.activePreset.predictKeepRing != def.activePreset.predictKeepRing },
        SettingKey.AGL_NEGATIVE to { s.aglNegative != def.aglNegative },
        SettingKey.ALT_OFFSET to { s.altOffsetM != def.altOffsetM },
        SettingKey.ALT_FILL to { s.altFillPct != def.altFillPct },
        SettingKey.ALT_LABEL_SIZE to { s.altLabelPct != def.altLabelPct },
        SettingKey.ALT_MARK_SIZE to { s.altMarkPct != def.altMarkPct },
        SettingKey.ALT_TAPE_SCALE to { s.activePreset.altTape.auto != def.activePreset.altTape.auto },
        SettingKey.ALT_TAPE_MIN_SPAN to { s.activePreset.altTape.minSpanM != def.activePreset.altTape.minSpanM },
        SettingKey.ALT_TAPE_AUTO_SEC to { s.activePreset.altTape.autoSec != def.activePreset.altTape.autoSec },
        SettingKey.ALT_TAPE_SPAN to { s.activePreset.altTape.spanM != def.activePreset.altTape.spanM },
        SettingKey.ALT_TAPE_ARROW_SEC to { s.activePreset.altTape.arrowSec != def.activePreset.altTape.arrowSec },
        SettingKey.ALT_TAPE_VS_FULL to { s.activePreset.altTape.vsFullMps != def.activePreset.altTape.vsFullMps },
        SettingKey.ALT_TAPE_WARN_M to { s.activePreset.altTape.warnM != def.activePreset.altTape.warnM },
        SettingKey.TRACK_STEP to { s.activePreset.trackStepM != def.activePreset.trackStepM },
        SettingKey.TRACK_SMOOTH to { s.activePreset.trackSmoothM != def.activePreset.trackSmoothM },
        SettingKey.UI_COLOR to { s.uiTheme != def.uiTheme },
        SettingKey.MAP_COLOR to { s.mapTheme != def.mapTheme },
        SettingKey.TRACK_COLOR to { s.trackColor != def.trackColor },
        SettingKey.BUTTON_OPACITY to { s.buttonOpacityPct != def.buttonOpacityPct },
        SettingKey.NUMBERS_OPACITY to { s.numbersOpacityPct != def.numbersOpacityPct },
        SettingKey.MAP_LINE_BRIGHTNESS to { s.mapLineBrightness != def.mapLineBrightness },
        SettingKey.LANDMARK_BRIGHTNESS to { s.landmarkBrightness != def.landmarkBrightness },
        SettingKey.RING_BRIGHTNESS to { s.ringBrightnessPct != def.ringBrightnessPct },
        SettingKey.TRACK_BRIGHTNESS to { s.trackBrightnessPct != def.trackBrightnessPct },
        SettingKey.TRAIL_COLOR to { s.trailColor != def.trailColor },
        SettingKey.TRACK_WIDTH to { s.trackWidthPct != def.trackWidthPct },
        SettingKey.TRAIL_WIDTH to { s.trailWidthPct != def.trailWidthPct },
        SettingKey.SEEK_STEP_PRESS to { s.seekStepPressMs != def.seekStepPressMs },
        SettingKey.SEEK_STEP_SEC to { s.seekStepSec != def.seekStepSec },
        SettingKey.BACKGROUND_GPS to { s.backgroundGpsSec != def.backgroundGpsSec },
        SettingKey.MAP_LINE_WIDTH to { s.mapLineWidth != def.mapLineWidth },
        SettingKey.RING_LABEL_SIZE to { s.ringLabelScalePct != def.ringLabelScalePct },
        SettingKey.MAX_GPS_ACC to { s.maxGpsAccM != def.maxGpsAccM },
        SettingKey.NO_FIX_TIMEOUT to { s.noFixTimeoutSec != def.noFixTimeoutSec },
        SettingKey.HEADING_METHOD to { s.activePreset.headingMethod != def.activePreset.headingMethod },
        SettingKey.MAX_GPS_BEARING_ACC to { s.activePreset.maxBearingAccDeg != def.activePreset.maxBearingAccDeg },
        SettingKey.TRACK_DISTANCE to { s.activePreset.trackDistanceM != def.activePreset.trackDistanceM },
        SettingKey.KEEP_SCREEN_ON to { s.keepScreenOn != def.keepScreenOn },
        SettingKey.KEEP_SCREEN_AFTER to { s.keepScreenAfterMin != def.keepScreenAfterMin },
        SettingKey.SCREEN_BRIGHTNESS_1 to { s.screenBrightness1Pct != def.screenBrightness1Pct },
        SettingKey.SCREEN_BRIGHTNESS_2 to { s.screenBrightness2Pct != def.screenBrightness2Pct },
        SettingKey.WP_SOUND to { s.wpSound != def.wpSound },
        SettingKey.SOUND_VOLUME to { s.wpSoundVolumePct != def.wpSoundVolumePct },
        SettingKey.SOUND_DUCK to { s.wpSoundDuck != def.wpSoundDuck },
        SettingKey.SOUND_BACKGROUND to { s.wpSoundBackground != def.wpSoundBackground },
        SettingKey.SOUND_LEAD_BLUETOOTH to { s.wpSoundLeadBluetoothMs != def.wpSoundLeadBluetoothMs },
        SettingKey.SOUND_LEAD_SPEAKER to { s.wpSoundLeadSpeakerMs != def.wpSoundLeadSpeakerMs },
        SettingKey.SOUND_TAIL to { s.wpSoundTailMs != def.wpSoundTailMs },
        SettingKey.APP_LANGUAGE to { lang != LanguageMode.SYSTEM },
        SettingKey.DEV_MODE to { dev },
        SettingKey.ALT_TAPE to { s.activePreset.altTape.on != def.activePreset.altTape.on },
        SettingKey.ALT_TAPE_TAPE to { s.activePreset.altTape.tape != def.activePreset.altTape.tape },
        SettingKey.ALT_TAPE_VS_BAR to { s.activePreset.altTape.vsBar != def.activePreset.altTape.vsBar },
        SettingKey.ALT_TAPE_ARROW to { s.activePreset.altTape.arrow != def.activePreset.altTape.arrow },
        SettingKey.ALT_TAPE_WP to { s.activePreset.altTape.wpMark != def.activePreset.altTape.wpMark },
        SettingKey.ALT_TAPE_GROUND to { s.activePreset.altTape.ground != def.activePreset.altTape.ground },
        SettingKey.ALT_TAPE_SEA to { s.activePreset.altTape.sea != def.activePreset.altTape.sea },
        SettingKey.ALT_TAPE_WARN to { s.activePreset.altTape.warn != def.activePreset.altTape.warn },
        SettingKey.HOLD_ENTER to { s.activePreset.holdEnterKmh != def.activePreset.holdEnterKmh },
        SettingKey.HOLD_EXIT to { s.activePreset.holdExitKmh != def.activePreset.holdExitKmh },
    ) + SettingsOutline.SOUND_SLOT_ITEMS.mapIndexed { i, k ->
        val changed: Ctx.() -> Boolean = { s.wpSoundSlots[i] != def.wpSoundSlots[i] }
        k to changed
    }

    /** data class の値を 1 つだけ変えたものを、変え方ごとに作る（変えられない型の値は飛ばす） */
    private fun <T : Any> eachChange(obj: T): List<T> {
        val cls = obj.javaClass
        val copy = cls.methods.first { it.name == "copy" && !Modifier.isStatic(it.modifiers) }
        val values = (1..copy.parameterCount).map { cls.getMethod("component$it").invoke(obj) }
        return values.indices.flatMap { i ->
            alternatives(values[i]).map { v ->
                @Suppress("UNCHECKED_CAST")
                copy.invoke(obj, *values.toMutableList().also { it[i] = v }.toTypedArray()) as T
            }
        }
    }

    private fun alternatives(v: Any?): List<Any?> = when (v) {
        is Boolean -> listOf(!v)
        is Int -> listOf(v + 1, v - 1, v + 10)
        is Long -> listOf(v + 1)
        is Float -> listOf(v + 1e-6f, v + 0.3f, v + 1f)
        is Double -> listOf(v + 1e-12, v + 0.01, v + 0.05, v + 0.5, v * 2 + 1)
        is Enum<*> -> v.javaClass.enumConstants!!.filter { it != v }
        // 縮尺の段（数の並び）は数を減らしてもよい。予測の距離環の枠などは数を変えない
        is List<*> -> listOfNotNull(v.drop(1).takeIf { v.firstOrNull() is Number }, v.reversed().takeIf { it != v }) +
            v.firstOrNull()?.let { f -> alternatives(f).map { listOf(it) + v.drop(1) } }.orEmpty()
        is Map<*, *> -> v.entries.take(3).flatMap { (k, x) -> alternatives(x).map { v + (k to it) } }
        null -> emptyList()
        else -> if (v.javaClass.methods.any { it.name == "copy" }) eachChange(v) else emptyList()
    }

    private fun variants(): List<NavSettings> {
        val bases = TravelMode.entries.map { NavSettings().selectTravelMode(it) }
        val one = bases.flatMap { b -> listOf(b) + eachChange(b) + eachChange(b.activePreset).map { p -> b.editPreset { p } } }
        // いくつかを一緒に変えたもの
        val rnd = Random(20261213)
        val many = (0 until 300).map {
            var s = bases[rnd.nextInt(bases.size)]
            repeat(4) { val c = eachChange(s); s = c[rnd.nextInt(c.size)] }
            s
        }
        return one + many
    }

    @Test
    fun theMarkAndTheChangedFilterUseTheSameRule() {
        val vs = variants()
        assertTrue(vs.size > 1000)
        var marked = 0
        for (s in vs) for (lang in LanguageMode.entries) for (dev in listOf(false, true)) {
            val ctx = Ctx(s, s.defaultsForDisplay(), lang, dev)
            val changed = SettingsFilter.changedItems(s, lang, dev)
            for ((k, ref) in REF) {
                val want = ctx.ref()
                if (want) marked++
                assertEquals("$k ${s.travelMode}", want, k in changed)
            }
        }
        assertTrue(marked > 1000)
    }

    /** 印のある項目は、絞り込みで見る項目と同じ（表・予測の距離環の枠は、行・部分ごとの印。下で確かめる） */
    @Test
    fun everyValueItemHasAMark() {
        val parts = SettingsOutline.PREDICT_RING_SLOT_ITEMS.toSet() + SettingKey.MAP_TABLE + SettingKey.LANDMARK_TABLE
        assertEquals(SettingsFilter.VALUE_ITEMS - parts, REF.keys)
    }

    /** 表と予測の距離環の枠: どれかの行・部分に印があるとき、絞り込みの「変えた項目」に入る */
    @Test
    fun tablesAndRingSlotsAreChangedWhenAnyPartIs() {
        for (s in variants()) {
            val def = s.defaultsForDisplay()
            val changed = SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false)
            SettingsOutline.PREDICT_RING_SLOT_ITEMS.forEachIndexed { i, k ->
                val now = s.activePreset.predictRingSlots[i]
                val d0 = def.activePreset.predictRingSlots[i]
                assertEquals(k.name, now.on != d0.on || now.min != d0.min, k in changed)
            }
            assertEquals(SettingsOutline.MAP_TABLE_ROWS.any { s.mapRangeOf(it) != def.mapRangeOf(it) }, SettingKey.MAP_TABLE in changed)
            assertEquals(SettingsOutline.LANDMARK_TABLE_ROWS.any { s.landmarkRangeOf(it) != def.landmarkRangeOf(it) }, SettingKey.LANDMARK_TABLE in changed)
        }
    }
}
