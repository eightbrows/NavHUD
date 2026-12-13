package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.nav.LanguageMode
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.nav.defaultsForDisplay
import io.github.eightbrows.navhud.core.nav.editReach
import io.github.eightbrows.navhud.core.nav.reachProfile
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import kotlin.random.Random

/**
 * 「初期値から変えた」の決まりは 1 つ（SettingsFilter.changedItems）: 設定画面の項目の印と、絞り込みの「変えた項目」が同じになる。
 * 印の決まりは前の版（20261213-D02）では項目ごとに画面に書いてあった。その式（REF）と、全部の項目の 1 つずつを変えた設定・
 * いくつかを一緒に変えた設定で比べる
 */
class SettingsChangedTest {

    /** 画面の項目が見るもの（今の設定・初期値・表示言語・開発者モード） */
    private class Ctx(val s: NavSettings, val def: NavSettings, val lang: LanguageMode, val dev: Boolean)

    /** 前の版の画面の印の式（項目ごと） */
    private val REF: Map<SettingKey, Ctx.() -> Boolean> = mapOf(
        SettingKey.OWNSHIP_POSITION to { s.ownshipPosition != def.ownshipPosition },
        SettingKey.PROFILE to { s.profileSize != def.profileSize },
        SettingKey.GS_AVERAGE to { s.gsAverageSec != def.gsAverageSec },
        SettingKey.ETA_AVERAGE to { s.etaAverageSec != def.etaAverageSec },
        SettingKey.ETA_FACTOR to { NavSettings.etaFactorChoice(s.etaFactor) != NavSettings.etaFactorChoice(def.etaFactor) },
        SettingKey.PAN_RETURN to { s.panReturnSec != def.panReturnSec },
        SettingKey.RANGE_STEPS to { s.rangeStepsKm != def.rangeStepsKm },
        SettingKey.INITIAL_RANGE to { s.initialRangeKm != def.initialRangeKm },
        SettingKey.AUTO_ON_START to { s.autoRange != def.autoRange },
        SettingKey.AUTO_MIN to { s.autoMinRangeKm != def.autoMinRangeKm },
        SettingKey.AUTO_MAX to { s.autoMaxRangeKm != def.autoMaxRangeKm },
        SettingKey.ZOOM_IN_DELAY to { s.autoRangeZoomInDelaySec != def.autoRangeZoomInDelaySec },
        SettingKey.HOLD_AFTER_WP to { s.autoHoldAfterWpSec != def.autoHoldAfterWpSec },
        SettingKey.ZOOM_IN_RATIO to { kotlin.math.abs(s.autoZoomInDistRatio - def.autoZoomInDistRatio) > 1e-9 },
        SettingKey.BASE_MAP to { s.baseMap != def.baseMap },
        SettingKey.WP_BUTTONS to { s.wpButtonsMax != def.wpButtonsMax },
        SettingKey.HUD_WP_COUNT to { s.hudWpCount != def.hudWpCount },
        SettingKey.WP_RING to { s.wpRing != def.wpRing },
        SettingKey.ARRIVAL_RADIUS to { s.reachRadiusM != def.reachRadiusM },
        SettingKey.SIDE_PASS to { s.sidePass != def.sidePass },
        SettingKey.SIDE_PASS_MAX to { s.sidePassMaxM != def.sidePassMaxM },
        SettingKey.SIDE_PASS_DEPART to { s.sidePassDepartM != def.sidePassDepartM },
        SettingKey.SIDE_PASS_MIN_SPEED to { s.sidePassMinKmh != def.sidePassMinKmh },
        SettingKey.PASS_DETECTION to { s.passDetection != def.passDetection },
        SettingKey.PASS_MAX to { s.passMaxApproachM != def.passMaxApproachM },
        SettingKey.PASS_DEPART to { s.passDepartM != def.passDepartM },
        SettingKey.PASS_HOLD to { s.passHoldSec != def.passHoldSec },
        SettingKey.PREDICT_RINGS to { s.predictRings != def.predictRings },
        SettingKey.PREDICT_RING_STYLE to { s.predictRingStyle != def.predictRingStyle },
        SettingKey.PREDICT_TEXT_SIZE to { s.predictTextPct != def.predictTextPct },
        SettingKey.PREDICT_KEEP_RING to { s.predictKeepRing != def.predictKeepRing },
        SettingKey.PREDICT_LINE to { s.predictLine != def.predictLine },
        SettingKey.PREDICT_RESPONSE to { s.predictResponse != def.predictResponse },
        SettingKey.PREDICT_TURN_SMOOTH to { s.predictTurnSmoothSec != def.predictTurnSmoothSec },
        SettingKey.PREDICT_TURN_DECAY to { s.predictTurnDecaySec != def.predictTurnDecaySec },
        SettingKey.PREDICT_AHEAD to { s.predictAheadSec != def.predictAheadSec },
        SettingKey.AGL_NEGATIVE to { s.aglNegative != def.aglNegative },
        SettingKey.ALT_OFFSET to { s.altOffsetM != def.altOffsetM },
        SettingKey.ALT_FILL to { s.altFillPct != def.altFillPct },
        SettingKey.ALT_LABEL_SIZE to { s.altLabelPct != def.altLabelPct },
        SettingKey.ALT_MARK_SIZE to { s.altMarkPct != def.altMarkPct },
        SettingKey.ALT_TAPE_SCALE to { s.altTape.auto != def.altTape.auto },
        SettingKey.ALT_TAPE_MIN_SPAN to { s.altTape.minSpanM != def.altTape.minSpanM },
        SettingKey.ALT_TAPE_AUTO_SEC to { s.altTape.autoSec != def.altTape.autoSec },
        SettingKey.ALT_TAPE_SPAN to { s.altTape.spanM != def.altTape.spanM },
        SettingKey.ALT_TAPE_ARROW_SEC to { s.altTape.arrowSec != def.altTape.arrowSec },
        SettingKey.ALT_TAPE_VS_FULL to { s.altTape.vsFullMps != def.altTape.vsFullMps },
        SettingKey.ALT_TAPE_WARN_M to { s.altTape.warnM != def.altTape.warnM },
        SettingKey.TRACK_STEP to { s.trackStepM != def.trackStepM },
        SettingKey.TRACK_SMOOTH to { s.trackSmoothM != def.trackSmoothM },
        SettingKey.UI_COLOR to { s.uiTheme != def.uiTheme },
        SettingKey.MAP_COLOR to { s.mapTheme != def.mapTheme },
        SettingKey.TRACK_COLOR to { s.trackColor != def.trackColor },
        SettingKey.BUTTON_OPACITY to { s.buttonOpacityPct != def.buttonOpacityPct },
        SettingKey.NUMBERS_OPACITY to { s.numbersOpacityPct != def.numbersOpacityPct },
        SettingKey.MAP_LINE_BRIGHTNESS to { s.mapLineBrightness != def.mapLineBrightness },
        SettingKey.LANDMARK_BRIGHTNESS to { s.landmarkBrightness != def.landmarkBrightness },
        SettingKey.RING_BRIGHTNESS to { s.ringBrightnessPct != def.ringBrightnessPct },
        SettingKey.TRACK_BRIGHTNESS to { s.trackBrightnessPct != def.trackBrightnessPct },
        SettingKey.MAP_LINE_WIDTH to { s.mapLineWidth != def.mapLineWidth },
        SettingKey.RING_LABEL_SIZE to { s.ringLabelScalePct != def.ringLabelScalePct },
        SettingKey.MAX_GPS_ACC to { s.maxGpsAccM != def.maxGpsAccM },
        SettingKey.NO_FIX_TIMEOUT to { s.noFixTimeoutSec != def.noFixTimeoutSec },
        SettingKey.HEADING_METHOD to { s.headingMethod != def.headingMethod },
        SettingKey.MAX_GPS_BEARING_ACC to { s.maxGpsBearingAccDeg != def.maxGpsBearingAccDeg },
        SettingKey.TRACK_DISTANCE to { s.trackDistanceM != def.trackDistanceM },
        SettingKey.KEEP_SCREEN_ON to { s.keepScreenOn != def.keepScreenOn },
        SettingKey.APP_LANGUAGE to { lang != LanguageMode.SYSTEM },
        SettingKey.DEV_MODE to { dev },
        SettingKey.ALT_TAPE to { s.altTape.on != def.altTape.on },
        SettingKey.ALT_TAPE_TAPE to { s.altTape.tape != def.altTape.tape },
        SettingKey.ALT_TAPE_VS_BAR to { s.altTape.vsBar != def.altTape.vsBar },
        SettingKey.ALT_TAPE_ARROW to { s.altTape.arrow != def.altTape.arrow },
        SettingKey.ALT_TAPE_WP to { s.altTape.wpMark != def.altTape.wpMark },
        SettingKey.ALT_TAPE_GROUND to { s.altTape.ground != def.altTape.ground },
        SettingKey.ALT_TAPE_SEA to { s.altTape.sea != def.altTape.sea },
        SettingKey.ALT_TAPE_WARN to { s.altTape.warn != def.altTape.warn },
        SettingKey.HOLD_ENTER to { NavSettings.holdSpeedKmh(s.holdEnterSpeedMps) != NavSettings.holdSpeedKmh(def.holdEnterSpeedMps) },
        SettingKey.HOLD_EXIT to { NavSettings.holdSpeedKmh(s.holdExitSpeedMps) != NavSettings.holdSpeedKmh(def.holdExitSpeedMps) },
    )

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
        val one = bases.flatMap { b -> listOf(b) + eachChange(b) + eachChange(b.reachProfile).map { p -> b.editReach { p } } }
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
                val now = s.predictRingSlots[i]
                val d0 = def.predictRingSlots[i]
                assertEquals(k.name, now.on != d0.on || now.min != d0.min, k in changed)
            }
            assertEquals(SettingsOutline.MAP_TABLE_ROWS.any { s.mapRangeOf(it) != def.mapRangeOf(it) }, SettingKey.MAP_TABLE in changed)
            assertEquals(SettingsOutline.LANDMARK_TABLE_ROWS.any { s.landmarkRangeOf(it) != def.landmarkRangeOf(it) }, SettingKey.LANDMARK_TABLE in changed)
        }
    }
}
