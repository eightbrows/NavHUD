package io.github.eightbrows.navhud.core.sound

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.model.ReachReason
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * WP の音の決まり（WpSoundCues）を、NavEngine に点を入れて確かめる。道は南北の直線で、WP A は北 3,000 m。
 * 位置は北へ何 m かで書き、1 点ごとに 1 秒進む。鳴った音は「北へ何 m の点:音」で比べる
 */
class WpSoundCuesTest {

    /** 決まりを確かめる枠（アプリの初期値とは別。同じ距離にマーカーと声の 2 枠がある）。ON はマーカーと通過の和音 */
    private val slots = listOf(
        1_000 to WpSound.MARKER_OUTER, 1_000 to WpSound.VOICE_1000, 500 to WpSound.MARKER_MIDDLE, 500 to WpSound.VOICE_500,
        100 to WpSound.MARKER_INNER, 100 to WpSound.VOICE_100, 50 to WpSound.VOICE_50, 30 to WpSound.VOICE_30, 10 to WpSound.VOICE_10,
        WpSoundSlot.PASSED to WpSound.PASSED_CHORD,
    ).map { (m, s) -> WpSoundSlot(!s.name.startsWith("VOICE"), m, s) }

    private val allOn = NavSettings(wpSound = true, wpSoundSlots = slots.map { it.copy(on = true) })

    /** 1000 外側・500 中間・100 内側と、通過の和音 */
    private val base = NavSettings(wpSound = true, wpSoundSlots = slots)

    private val a = wpAt("A", 3_000.0)
    private val b = wpAt("B", 6_000.0)

    private inner class Drive(s: NavSettings, wps: List<Waypoint>, val kind: SourceKind = SourceKind.LIVE) {
        val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), kind).apply { setWaypoints(wps) }
        var t = 0L
        val log = mutableListOf<String>()

        fun at(northM: Double, bearing: Float? = 0f, speed: Float? = 15f, sec: Long = 1, eastM: Double = 0.0): List<WpSound> {
            t += sec
            val f = fixAt(FIX_T0 + t * 1000, northM, eastM, speed, bearing, 4f, 5f)
            e.onFix(f, f.timeMs)
            return e.takeWpSounds().also { if (it.isNotEmpty()) log += "${northM.toInt()}:" + it.joinToString("+") { w -> w.name } }
        }

        fun go(from: Int, to: Int, step: Int, bearing: Float? = if (to > from) 0f else 180f, speed: Float? = 15f) {
            for (n in IntProgression.fromClosedRange(from, to, step)) at(n.toDouble(), bearing, speed)
        }
    }

    @Test
    fun ringsWhenCrossingEachDistance() {
        val d = Drive(base, listOf(a))
        d.go(1_000, 3_200, 30)
        // 到着半径 30 m で到達し、真横より後ろで 10 m 以上離れた点で通過
        assertEquals(listOf("2020:MARKER_OUTER", "2500:MARKER_MIDDLE", "2920:MARKER_INNER", "3010:PASSED_CHORD").map { it.substringAfter(':') }, d.log.map { it.substringAfter(':') })
        assertEquals(2020, d.log[0].substringBefore(':').toInt(), 20)
        assertEquals(2510, d.log[1].substringBefore(':').toInt(), 20)
        assertEquals(2920, d.log[2].substringBefore(':').toInt(), 20)
    }

    private fun assertEquals(expected: Int, actual: Int, within: Int) = assertTrue("$actual", kotlin.math.abs(actual - expected) <= within)

    @Test
    fun defaultSlotsRingFromFarToNear() {
        // アプリの初期値の 10 枠を全部 ON にしたとき。10 m は、10 m より近い点がある道で
        val s = NavSettings(wpSound = true, wpSoundSlots = WpSoundSlot.DEFAULTS.map { it.copy(on = true) })
        val d = Drive(s, listOf(wpAt("A", 6_000.0)))
        d.go(500, 6_200, 5)
        assertEquals(WpSoundSlot.DEFAULTS.map { it.sound.name }, d.log.map { it.substringAfter(':') })
        // 全体だけを ON にしても、枠が OFF なら鳴らない
        val off = Drive(NavSettings(wpSound = true), listOf(wpAt("A", 6_000.0)))
        off.go(500, 6_200, 5)
        assertEquals(emptyList<String>(), off.log)
    }

    @Test
    fun offRingsNothing() {
        val d = Drive(base.copy(wpSound = false), listOf(a))
        d.go(1_000, 3_200, 30)
        assertEquals(emptyList<String>(), d.log)
        // 走っている途中で ON にしても、もう越えた枠は鳴らさない
        val d2 = Drive(base.copy(wpSound = false), listOf(a))
        d2.go(1_000, 2_300, 50)
        d2.e.updateSettings(base)
        d2.go(2_350, 2_600, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE"), d2.log)
    }

    @Test
    fun onceForOneWaypointEvenAfterLeaving() {
        val d = Drive(base, listOf(a))
        d.go(1_800, 2_600, 50)
        d.go(2_550, 1_500, -50)
        d.go(1_550, 2_800, 50)
        assertEquals(listOf("2000:MARKER_OUTER", "2500:MARKER_MIDDLE"), d.log)
    }

    @Test
    fun alreadyInsideAtStartOrListChangeOrNextChange() {
        // 起動したときに 700 m の所: 1000 m は鳴らさず、500 m から
        val d = Drive(base, listOf(a))
        d.go(2_300, 2_600, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE"), d.log)
        // WP リストを変えた: 新しい次の WP まで 400 m → 500 m は鳴らさず、100 m から
        d.e.setWaypoints(listOf(wpAt("C", 2_999.0), a))
        d.go(2_650, 2_950, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE", "2900:MARKER_INNER"), d.log)
        // 手で次へ進めた: 次の WP まで 700 m なら 1000 m は鳴らさない
        val m = Drive(base, listOf(a, wpAt("B", 3_300.0)))
        m.go(2_450, 2_600, 50)
        m.log.clear()
        m.e.toggleReached(0)
        m.go(2_650, 2_850, 50)
        assertEquals(listOf("2800:MARKER_MIDDLE"), m.log)
    }

    @Test
    fun onlyTheNearestWhenCrossingSeveral() {
        val d = Drive(allOn, listOf(a))
        d.at(1_500.0)
        // 1500 m → 450 m: 1000 と 500 を越えたので 500 だけ。同じ距離の 2 枠は番号の順
        assertEquals(listOf(WpSound.MARKER_MIDDLE, WpSound.VOICE_500), d.at(2_550.0))
        // 450 m → 40 m: 100 と 50 → 50 だけ
        assertEquals(listOf(WpSound.VOICE_50), d.at(2_960.0))
    }

    @Test
    fun sameDistanceInSlotOrder() {
        val same = slots.mapIndexed { i, s ->
            when (i) {
                1 -> WpSoundSlot(true, 500, WpSound.VOICE_10)
                2 -> s.copy(on = false)
                4 -> WpSoundSlot(true, 500, WpSound.PASSED_CHORD)
                8 -> WpSoundSlot(true, 500, WpSound.MARKER_OUTER)
                else -> s.copy(on = false)
            }
        }
        val d = Drive(NavSettings(wpSound = true, wpSoundSlots = same), listOf(a))
        d.go(2_400, 2_600, 50)
        assertEquals(listOf("2500:VOICE_10+PASSED_CHORD+MARKER_OUTER"), d.log)
    }

    @Test
    fun keepsTheReachedWaypointUntilPassed() {
        // 航空機: 到着半径 1000 m で到達したあとも、A を通り過ぎるまで A までの距離で鳴らす。B（A の 700 m 先）の音は A を過ぎてから
        val air = base.selectTravelMode(TravelMode.AIR)
        val d = Drive(air, listOf(a, wpAt("B", 3_700.0)))
        d.go(1_900, 4_000, 50, speed = 50f)
        assertEquals(ReachReason.ARRIVAL, d.e.state.waypoints[0].reach!!.reason)
        assertEquals(
            // A を過ぎて 50 m 以上離れた 3100 m の点で通過。B までは 600 m なので 1000 m は鳴らさず、500 m から
            listOf("2000:MARKER_OUTER", "2500:MARKER_MIDDLE", "2900:MARKER_INNER", "3100:PASSED_CHORD", "3200:MARKER_MIDDLE", "3600:MARKER_INNER", "3800:PASSED_CHORD"),
            d.log,
        )
    }

    @Test
    fun passedSoundAtTheReachOfSidePassAndPassDetection() {
        // 真横通過: 道から 80 m 東の WP。到達した点で和音
        val side = Drive(base, listOf(wpAt("S", 3_000.0, 80.0)))
        side.go(2_600, 3_200, 10)
        assertEquals("PASSED_CHORD", side.log.last().substringAfter(':'))
        assertEquals(ReachReason.SIDE, side.e.state.waypoints[0].reach!!.reason)
        val reachedAt = (side.e.state.waypoints[0].reach!!.timeMs!! - FIX_T0) / 1000
        assertEquals(reachedAt, (side.log.last().substringBefore(':').toLong() - 2_600) / 10 + 1)
        // 通過判定: 方位のない記録
        val pass = Drive(base, listOf(wpAt("P", 3_000.0, 80.0)))
        pass.go(2_600, 3_400, 10, bearing = null)
        assertEquals(ReachReason.PASS, pass.e.state.waypoints[0].reach!!.reason)
        assertEquals(1, pass.log.count { it.endsWith("PASSED_CHORD") })
    }

    @Test
    fun lastWaypointIsTheSame() {
        val d = Drive(base.selectTravelMode(TravelMode.AIR), listOf(a))
        d.go(1_900, 3_300, 50, speed = 50f)
        assertEquals(listOf("2000:MARKER_OUTER", "2500:MARKER_MIDDLE", "2900:MARKER_INNER", "3100:PASSED_CHORD"), d.log)
    }

    @Test
    fun manualReachIsSilentAndMovesOn() {
        val d = Drive(base, listOf(a, b))
        d.go(2_400, 2_600, 50)
        d.e.toggleReached(0)
        assertEquals(emptyList<WpSound>(), d.e.takeWpSounds())
        // A のそばを通っても鳴らさず、B の 1000 m から
        d.go(2_650, 5_100, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE", "5000:MARKER_OUTER"), d.log)
    }

    @Test
    fun silentWhileNoFixAndNearestAfterIt() {
        val d = Drive(base, listOf(a))
        d.go(1_500, 1_900, 50)
        // 60 秒とぎれている間は時計だけが進む
        repeat(60) {
            d.e.onTick(FIX_T0 + (d.t + it) * 1000)
            assertEquals(emptyList<WpSound>(), d.e.takeWpSounds())
        }
        assertTrue(d.e.state.noFix)
        // 戻ったら 450 m: 1000 と 500 を越えているので 500 だけ
        assertEquals(listOf(WpSound.MARKER_MIDDLE), d.at(2_550.0, sec = 60))
    }

    @Test
    fun replayRingsOnlyWhilePlayingAtNormalSpeed() {
        val d = Drive(base, listOf(a), SourceKind.REPLAY)
        // 一時停止・×2 以上・コマ送り（どれも replaySoundOn = false）
        d.go(1_800, 2_100, 50)
        assertEquals(emptyList<String>(), d.log)
        // ×1 に戻したら、そのときの距離（900 m）から数え直す
        d.e.replaySoundOn = true
        d.go(2_150, 2_600, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE"), d.log)
        // 速い再生の間に離れて、×1 に戻して近づいたら、もう一度鳴る
        d.e.replaySoundOn = false
        d.go(2_550, 1_900, -50)
        d.e.replaySoundOn = true
        d.go(1_950, 2_050, 50)
        assertEquals(listOf("2500:MARKER_MIDDLE", "2000:MARKER_OUTER"), d.log)
    }

    @Test
    fun seekIsSilentAndCountsFromThere() {
        val d = Drive(base, listOf(a, b), SourceKind.REPLAY)
        d.e.replaySoundOn = true
        d.go(1_500, 1_900, 50)
        // 前へのシーク: 飛ばした区間の点で A に到達しても鳴らさない
        d.e.seekReset(toStart = false, passed = (1_950..5_400 step 50).mapIndexed { i, n -> fixAt(FIX_T0 + (d.t + 1 + i) * 1000, n.toDouble(), speed = 15f, bearing = 0f, acc = 4f) })
        assertEquals(emptyList<WpSound>(), d.e.takeWpSounds())
        assertTrue(d.e.state.waypoints[0].reached)
        d.t += 100
        // シーク先は B まで 600 m: 1000 m は鳴らさず 500 m から
        d.go(5_400, 5_600, 50)
        assertEquals(listOf("5500:MARKER_MIDDLE"), d.log)
        // 後ろへのシークのあとも、その距離から
        d.e.seekReset(toStart = false)
        d.t -= 60
        d.go(4_900, 5_050, 50)
        assertEquals(listOf("5500:MARKER_MIDDLE", "5000:MARKER_OUTER"), d.log)
    }

    // ---- 待ちが終わらない場面（音だけの決まり）----

    @Test
    fun holdingEndsWithoutBearing() {
        // 方位のない記録: 自動縮尺の「通り過ぎた」は成り立たない。通過判定と同じ離れ方で待ちが終わり、B の音が鳴る
        val d = Drive(base, listOf(a, b))
        d.go(2_800, 5_600, 20, bearing = null)
        assertEquals(ReachReason.ARRIVAL, d.e.state.waypoints[0].reach!!.reason)
        assertEquals(listOf("MARKER_INNER", "PASSED_CHORD", "MARKER_OUTER", "MARKER_MIDDLE"), d.log.map { it.substringAfter(':') })
    }

    @Test
    fun holdingEndsWhenCrawlingAway() {
        // 判定を始める速さ（11 km/h）より遅く離れる
        val d = Drive(base, listOf(a, wpAt("B", 3_800.0)))
        d.go(2_900, 3_400, 2, speed = 2f)
        assertEquals(listOf("PASSED_CHORD", "MARKER_MIDDLE"), d.log.map { it.substringAfter(':') })
    }

    @Test
    fun holdingEndsWhenPassDetectionIsOff() {
        val s = base.editPreset { it.copy(passDetection = false) }
        val d = Drive(s, listOf(a, b))
        d.go(2_800, 5_100, 20, bearing = null)
        assertEquals("MARKER_OUTER", d.log.last().substringAfter(':'))
    }

    @Test
    fun holdingContinuesWhileStoppedAtTheWaypoint() {
        val d = Drive(base, listOf(a, wpAt("B", 3_150.0)))
        d.go(2_880, 2_990, 10)
        repeat(300) { d.at(2_990.0, bearing = null, speed = 0f) }
        assertEquals(listOf("2900:MARKER_INNER"), d.log)
    }

    @Test
    fun severalReachedWaypointsInOrder() {
        // 航空機の到着半径（1000 m）より短い間隔の WP: B に到達しても、A を過ぎるまでは A
        val d = Drive(base.selectTravelMode(TravelMode.AIR), listOf(a, wpAt("B", 3_400.0), wpAt("C", 3_800.0)))
        d.go(1_900, 4_000, 50, speed = 50f)
        assertEquals(
            listOf("2000:MARKER_OUTER", "2500:MARKER_MIDDLE", "2900:MARKER_INNER", "3100:PASSED_CHORD", "3300:MARKER_INNER", "3500:PASSED_CHORD", "3700:MARKER_INNER", "3900:PASSED_CHORD"),
            d.log,
        )
    }

    @Test
    fun editedOrDisabledWaypointIsNotHeld() {
        val d = Drive(base.selectTravelMode(TravelMode.AIR), listOf(a, b))
        d.go(1_900, 2_600, 50, speed = 50f)
        d.e.setWaypoints(d.e.state.waypoints.drop(1))
        d.log.clear()
        d.go(2_650, 5_100, 50, speed = 50f)
        assertEquals(listOf("5000:MARKER_OUTER"), d.log)
    }

    @Test
    fun batchKeepsTheLastSound() {
        val d = Drive(base, listOf(a))
        d.at(1_900.0)
        val batch = listOf(2_100.0, 2_600.0).mapIndexed { i, n -> fixAt(FIX_T0 + (2 + i) * 1000L, n, speed = 15f, bearing = 0f) }
        d.e.onFixes(batch, batch.last().timeMs)
        assertEquals(listOf(WpSound.MARKER_MIDDLE), d.e.takeWpSounds())
        assertEquals(emptyList<WpSound>(), d.e.takeWpSounds())
    }

    @Test
    fun soundsDoNotChangeNavigation() {
        // 音の ON / OFF で、到達も縮尺も変わらない
        val on = Drive(allOn, listOf(a, b))
        val off = Drive(NavSettings(), listOf(a, b))
        for (n in 1_000..6_300 step 25) {
            on.at(n.toDouble())
            off.at(n.toDouble())
            assertEquals(off.e.state, on.e.state.copy(settings = off.e.state.settings))
        }
        assertEquals(PresetValues.CAR, NavSettings().carPreset)
    }
}
