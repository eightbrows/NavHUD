package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * 調べ用: 車の記録（track.csv）を、WP の音 ON・10 枠とも ON で流し、鳴った時刻・WP・枠・距離・速さを
 * build/wp_sound/car.txt・air.txt に書き出す。
 * - 自動車の初期値: 5 km と 2.5 km も鳴るように、直線で SPACING_M ずつ離れた WP（3 つに 1 つは道から 60 m 離す）
 * - 航空機の初期値（到着半径 1000 m）: 同じ WP。記録の速さと位置は車のまま
 */
@Category(StudyTest::class)
class WpSoundSampleTest {

    private companion object {
        const val SPACING_M = 5_600.0
    }

    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Asia/Tokyo"))

    private class Ring(val timeMs: Long, val wp: String, val slot: WpSoundSlot, val distM: Double, val kmh: Double?)

    /** 記録の点 i の進む向きから右へ offsetM ずらした WP */
    private fun wpNear(fixes: List<Fix>, i: Int, name: String, offsetM: Double): Waypoint {
        val a = fixes[(i - 20).coerceAtLeast(0)]
        val b = fixes[(i + 20).coerceAtMost(fixes.lastIndex)]
        val r = Math.toRadians(Geo.bearingDeg(a.lat, a.lon, b.lat, b.lon) + 90)
        return Waypoint(name, TestGeo.lat(offsetM * cos(r), fixes[i].lat), TestGeo.lon(offsetM * sin(r), fixes[i].lat, fixes[i].lon))
    }

    /** 記録の始めから、前の WP（はじめは始めの点）から直線で SPACING_M 離れるたびに置く WP */
    private fun waypoints(fixes: List<Fix>): List<Waypoint> {
        val out = mutableListOf<Waypoint>()
        var from = fixes.first()
        for ((i, f) in fixes.withIndex()) if (Geo.distanceM(from.lat, from.lon, f.lat, f.lon) >= SPACING_M) {
            out += wpNear(fixes, i, "WP${out.size + 1}", if (out.size % 3 == 2) 60.0 else 0.0)
            from = f
        }
        return out
    }

    private fun run(fixes: List<Fix>, mode: TravelMode, name: String): List<Ring> {
        val slots = WpSoundSlot.DEFAULTS.map { it.copy(on = true) }
        val e = NavEngine(NavSettings(wpSound = true, wpSoundSlots = slots).selectTravelMode(mode), ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        val wps = waypoints(fixes)
        e.setWaypoints(wps)
        e.replaySoundOn = true
        val rings = mutableListOf<Ring>()
        for (f in fixes) {
            e.onFix(f, f.timeMs)
            val sounds: List<WpSound> = e.takeWpSounds()
            if (sounds.isEmpty()) continue
            // 音と枠は 1 対 1（初期値の 10 枠）。相手の WP は、枠の距離にいちばん合うもの
            for (s in sounds) {
                val slot = slots.single { it.sound == s }
                val wp = wps.minBy { w ->
                    val d = Geo.distanceM(f.lat, f.lon, w.lat, w.lon)
                    if (slot.distanceM == WpSoundSlot.PASSED) d else if (d <= slot.distanceM) slot.distanceM - d else Double.MAX_VALUE
                }
                rings += Ring(f.timeMs, wp.name, slot, Geo.distanceM(f.lat, f.lon, wp.lat, wp.lon), f.speedMps?.let { it * 3.6 })
            }
        }
        val sb = StringBuilder("time\twp\tslot\tslot_m\tsound\tdistance_m\tspeed_kmh\n")
        for (r in rings) {
            sb.append(fmt.format(Instant.ofEpochMilli(r.timeMs))).append('\t').append(r.wp).append('\t').append(slots.indexOf(r.slot) + 1).append('\t')
                .append(if (r.slot.distanceM == WpSoundSlot.PASSED) "passed" else r.slot.distanceM.toString()).append('\t').append(r.slot.sound).append('\t')
                .append("%.0f".format(Locale.US, r.distM)).append('\t').append(r.kmh?.let { "%.0f".format(Locale.US, it) } ?: "").append('\n')
        }
        sb.append("\n# 到達: ").append(e.state.waypoints.joinToString("・") { "${it.name} ${it.reach?.reason ?: "-"}${it.reach?.timeMs?.let { t -> " " + fmt.format(Instant.ofEpochMilli(t)) } ?: ""}" }).append('\n')
        File("build/wp_sound").apply { mkdirs() }.let { File(it, "$name.txt").writeText(sb.toString()) }
        println(sb)
        return rings
    }

    @Test
    fun carTrack() {
        val rings = run(SampleTrack.fixes(), TravelMode.CAR, "car")
        checkOnce(rings)
        // 10 枠のどれも、どこかで鳴る
        assertEquals(WpSoundSlot.DEFAULTS.map { it.sound }.toSet(), rings.map { it.slot.sound }.toSet())
    }

    @Test
    fun airDefaults() {
        val rings = run(SampleTrack.fixes(), TravelMode.AIR, "air")
        checkOnce(rings)
        // 到着半径 1000 m で到達になった後も 500 m と 100 m が鳴る。曲がった道で近づく前にいったん離れた WP は、そこで通り過ぎたことになる（自動縮尺と同じ決まり）
        val both = (1..20).filter { k -> listOf(500, 100).all { m -> rings.any { it.wp == "WP$k" && it.slot.distanceM == m } } }
        assertTrue("$both", both.size >= 4)
    }

    /** 1 つの WP で、同じ枠は 1 回だけ */
    private fun checkOnce(rings: List<Ring>) {
        assertEquals(rings.size, rings.map { it.wp to it.slot }.toSet().size)
    }
}
