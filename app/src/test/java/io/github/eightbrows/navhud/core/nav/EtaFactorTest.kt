package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.sin

/**
 * 20261209-D02: 進み具合の係数（プリセットの値。0.3〜1.0、0.05 刻み。自動車 0.6・歩行 0.8）。
 * WP の ETA（残り時間 = 直線距離 ÷（ETA の速さ × 係数））と予測の距離環（半径 = ETA の速さ × 時間 × 係数）に掛け、ほかには掛けない。
 */
class EtaFactorTest {

    private val zone = ZoneId.of("Asia/Tokyo")

    @Test
    fun defaultsAndChoices() {
        assertEquals(0.6, PresetValues.CAR.etaFactor, 0.0)
        assertEquals(0.8, PresetValues.WALK.etaFactor, 0.0)
        assertEquals(0.6, NavSettings().activePreset.etaFactor, 0.0)
        val c = NavSettings.ETA_FACTOR_CHOICES
        assertEquals(15, c.size)
        assertEquals(0.3, c.first(), 1e-12)
        assertEquals(1.0, c.last(), 1e-12)
        assertTrue(c.zipWithNext { a, b -> b - a }.all { kotlin.math.abs(it - 0.05) < 1e-9 })
        // 小数の誤差は見ない（0.6 も 0.6000000001 も同じ値）。選べない値は null
        assertEquals(0.6, NavSettings.etaFactorChoice(0.6000000001)!!, 0.0)
        assertNull(NavSettings.etaFactorChoice(0.62))
        assertNull(NavSettings.etaFactorChoice(0.25))
        assertNull(NavSettings.etaFactorChoice(1.05))
    }

    @Test
    fun settingsSaving() {
        // 初期値のままなら保存しない。変えた所は 1 つ
        assertTrue(SettingsCodec.encode(NavSettings()).keys.none { "etaFactor" in it })
        val c = NavSettings().editPreset { it.copy(etaFactor = 1.0) }
        assertEquals(1, c.changedCount(TravelMode.CAR))
        val enc = SettingsCodec.encode(c)
        assertEquals("1.0", enc["car.etaFactor"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 範囲の外・選べない値は、そのプリセットの初期値
        for (bad in listOf("0.25", "0.62", "1.5", "x", "NaN")) {
            val d = SettingsCodec.decode(enc + mapOf("car.etaFactor" to bad, "walk.etaFactor" to bad))
            assertEquals(bad, 0.6, d.carPreset.etaFactor, 0.0)
            assertEquals(bad, 0.8, d.walkPreset.etaFactor, 0.0)
        }
        assertEquals(0.35, SettingsCodec.decode(mapOf(SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT, "walk.etaFactor" to "0.35")).walkPreset.etaFactor, 1e-12)
        assertTrue(SettingsCodec.isSettingsKey("car.etaFactor"))
    }

    /** 東へ v [m/s] で走り、点ごとの状態を返す（WP は東 5 km） */
    private fun run(mode: TravelMode, edit: (PresetValues) -> PresetValues, v: Double = 10.0): List<NavState> {
        val e = NavEngine(NavSettings().selectTravelMode(mode).editPreset(edit), zone, SourceKind.REPLAY)
        e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(5000.0))))
        return (0..60).map { i ->
            val f = fixSec(i.toDouble(), v * i, 0.3 * sin(i.toDouble()), v, 90.0 + 3 * sin(i * 0.7))
            e.onFix(f, f.timeMs)
        }
    }

    @Test
    fun appliedToEtaAndRingsOnly() {
        val one = run(TravelMode.CAR, { it.copy(etaFactor = 1.0, predictRings = true) })
        val car = run(TravelMode.CAR, { it.copy(predictRings = true) })
        // ETA の残り時間は 1 / 0.6 倍（出す / 出さないは同じ）
        for ((a, b) in one.zip(car)) {
            assertEquals(a.etaMs == null, b.etaMs == null)
            if (a.etaMs != null) assertEquals((a.etaMs!! - a.nowMs!!) / 0.6, (b.etaMs!! - b.nowMs!!).toDouble(), 2.0)
        }
        assertNotEquals(one.last().etaMs, car.last().etaMs)
        // 予測の距離環の半径は 0.6 倍
        val r1 = one.last().predictRings!!.rings.map { it.radiusM }
        val r6 = car.last().predictRings!!.rings.map { it.radiusM }
        for ((a, b) in r1.zip(r6)) assertEquals(a * 0.6, b, 1e-6)
        // GS・HDG・縮尺と AUTO・到達の判定・予測の線は同じ
        fun rest(s: List<NavState>) = s.map { "${it.heading} ${it.groundSpeedMps} ${it.rangeM} ${it.rangeAuto} ${it.nextWpIndex} ${it.waypoints.map { w -> w.reached }} ${it.predict}" }
        assertEquals(rest(one), rest(car))
        // 歩行も同じ（0.8）
        val w1 = run(TravelMode.WALK, { it.copy(etaFactor = 1.0) }, 1.5)
        val w8 = run(TravelMode.WALK, { it }, 1.5)
        assertEquals((w1.last().etaMs!! - w1.last().nowMs!!) / 0.8, (w8.last().etaMs!! - w8.last().nowMs!!).toDouble(), 2.0)
        assertEquals(rest(w1), rest(w8))
    }
}
