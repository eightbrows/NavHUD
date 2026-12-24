package io.github.eightbrows.navhud.core.replay

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.ReachReason
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.sound.WpSound
import io.github.eightbrows.navhud.core.sound.WpSoundSlot
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 再生と同じ順にエンジンへ入れる（ReplayController の再生とシークと同じ呼び方） */
internal class ReplayDrive(val e: NavEngine, val track: List<Fix>) {
    private val player = ReplayPlayer(track)

    /** 時刻 ms まで 1 点ずつ再生する。each は 1 点ごとに呼ぶ */
    fun play(ms: Long, each: (Fix) -> Unit = {}) = player.due(ms).forEach {
        e.onFix(it, it.timeMs)
        each(it)
    }

    fun seek(ms: Long): NavState {
        val r = player.seek(ms)
        e.seekReset(toStart = ms <= track.first().timeMs, passed = r.passed, back = r.back)
        e.primeVerticalSpeed(r.before)
        return r.last?.let { e.onFix(it, ms) } ?: e.onTick(ms)
    }
}

/**
 * REPLAY の後方へのシークと WP の到達。道は北へまっすぐ 10 m/s（1 秒ごと、400 秒）。WP は順に
 * A = 500 m（到着半径）、B = 東 80 m・1,200 m（WP ごとの半径 100 m）、C = 東 40 m・2,000 m（真横通過）、D = 東 150 m・3,000 m（通過判定）、
 * E = 9,000 m（着かない）
 */
class SeekBackTest {
    private val track = (0..400).map { fixSec(it.toDouble(), 0.0, it * 10.0, 10.0, 0.0) }
    private val wps = listOf(
        wpAt("A", 500.0), wpAt("B", 1_200.0, 80.0, radiusM = 100.0), wpAt("C", 2_000.0, 40.0), wpAt("D", 3_000.0, 150.0), wpAt("E", 9_000.0),
    )

    /** 到着半径 30 m・真横通過は 100 m まで・通過判定は 200 m まで（30 m 離れて 5 秒） */
    private val settings = NavSettings().editPreset {
        it.copy(
            reachRadiusM = 30.0, sidePass = true, sidePassMaxM = 100.0, sidePassDepartM = 10.0,
            passDetection = true, passMaxApproachM = 200.0, passDepartM = 30.0, passHoldSec = 5,
        )
    }

    private fun ms(sec: Int) = FIX_T0 + sec * 1000L
    private fun sec(w: Waypoint) = ((w.reach!!.timeMs!! - FIX_T0) / 1000).toInt()

    private fun drive(s: NavSettings = settings, list: List<Waypoint> = wps) =
        ReplayDrive(NavEngine(s, sourceKind = SourceKind.REPLAY).apply { setReplayTrack(emptyList()); setWaypoints(list) }, track)

    private fun ReplayDrive.reached() = e.state.waypoints.filter { it.reached }.joinToString("") { it.name }

    /** 続けて再生したときの、秒ごとの WP の一覧 */
    private val reference: List<List<Waypoint>> = mutableListOf<List<Waypoint>>().also { o -> drive().let { d -> d.play(ms(400)) { o += d.e.state.waypoints } } }

    private val reachedAt = reference.last().filter { it.reached }.map(::sec)

    @Test
    fun theCourseUsesEveryKindOfReach() {
        assertEquals(
            listOf(ReachReason.ARRIVAL, ReachReason.RADIUS, ReachReason.SIDE, ReachReason.PASS), reference.last().filter { it.reached }.map { it.reach!!.reason },
        )
        // C は 200 秒、D は 300 秒にいちばん近づき、到達はそのあと
        assertTrue("$reachedAt", reachedAt[2] in 201..210 && reachedAt[3] in 306..325)
    }

    @Test
    fun goingBackUndoesOnlyLaterReaches() {
        val d = drive()
        d.play(ms(390))
        assertEquals("ABCD", d.reached())
        // D の後: そのまま。到達した時刻ちょうども残す
        d.seek(ms(reachedAt[3] + 1))
        assertEquals("ABCD", d.reached())
        d.seek(ms(reachedAt[3]))
        assertEquals("ABCD", d.reached())
        // D の前: D だけ戻り、理由も消える。次の WP は D
        val s = d.seek(ms(290))
        assertEquals("ABC", d.reached())
        assertNull(s.waypoints[3].reach)
        assertEquals(3, s.nextWpIndex)
        assertEquals(reference[290], s.waypoints)
        // 2 つまたいで戻る
        assertEquals(1, d.seek(ms(60)).nextWpIndex)
        assertEquals("A", d.reached())
    }

    @Test
    fun playingAgainFromAnySecondGivesTheSameReaches() {
        // 60 秒前〜60 秒後の 1 秒ずつ。理由・時刻・いちばん近づいた距離まで、続けて再生したときと同じ
        for (r in reachedAt) for (dt in -60..60) {
            val at = r + dt
            if (at !in 1..399) continue
            val d = drive()
            d.play(ms(minOf(at + 70, 400)))
            assertEquals("戻した直後 $at", reference[at], d.seek(ms(at)).waypoints)
            d.play(ms(400)) { f -> assertEquals("$at から再生", reference[((f.timeMs - FIX_T0) / 1000).toInt()], d.e.state.waypoints) }
        }
    }

    @Test
    fun manyStepsBackThenPlay() {
        // コマ送りのように、続けて 1 秒ずつ・7 秒ずつ戻す
        for (step in listOf(1, 7)) {
            val d = drive()
            d.play(ms(400))
            for (at in 400 - step downTo 1 step step) assertEquals("$at", reference[at], d.seek(ms(at)).waypoints)
            d.play(ms(400))
            assertEquals(reference[400], d.e.state.waypoints)
        }
    }

    @Test
    fun goingBackBetweenPassingAndTheDecisionBeforeItIsReached() {
        // D を通り過ぎて（300 秒）、まだ到達していない所で止めて、少し戻す: 続けて再生したときと同じ所で到達になる
        val d = drive()
        d.play(ms(reachedAt[3] - 1))
        assertEquals("ABC", d.reached())
        d.seek(ms(302))
        d.play(ms(400))
        assertEquals(reference[400], d.e.state.waypoints)
        // 点と点の間へ戻しても同じ
        val h = drive()
        h.play(ms(reachedAt[3] - 1))
        h.seek(ms(303) + 500)
        h.seek(ms(303) + 200)
        h.play(ms(400))
        assertEquals(reference[400], h.e.state.waypoints)
    }

    @Test
    fun manualReachesStay() {
        val d = drive()
        d.play(ms(100))
        // B・C を WP ボタンで到達にして進み、D は自動で到達
        d.e.toggleReached(1)
        d.e.toggleReached(2)
        d.play(ms(390))
        assertEquals("ABCD", d.reached())
        d.seek(ms(30))
        assertEquals("BC", d.reached())
        assertEquals(ReachReason.MANUAL, d.e.state.waypoints[1].reach!!.reason)
        assertEquals(0, d.e.state.nextWpIndex)
        // 先頭まで戻すと、手動の分も未到達に戻す
        d.seek(ms(0))
        assertEquals("", d.reached())
    }

    @Test
    fun aWaypointTurnedBackByHandIsNotReachedAgainByGoingBack() {
        // 通り過ぎて到達した C を、300 秒に手で未到達に戻した: 後ろへ戻しても、通り過ぎたときの点で判定をやり直さない
        val d = drive()
        d.play(ms(250))
        d.e.toggleReached(2)
        d.play(ms(280))
        assertEquals("AB", d.reached())
        d.seek(ms(270))
        assertEquals("AB", d.reached())
        assertEquals(2, d.e.state.nextWpIndex)
    }

    @Test
    fun liveReachesStay() {
        val d = drive()
        // LIVE で A に到達（時刻は軌跡の中のどこか）
        d.e.switchSource(SourceKind.LIVE, playing = true)
        d.e.onFix(track[50], ms(50))
        assertEquals("A", d.reached())
        assertNull(d.e.state.waypoints[0].reach!!.replay)
        d.e.switchSource(SourceKind.REPLAY, playing = false)
        d.play(ms(390))
        assertEquals("ABCD", d.reached())
        d.seek(ms(20))
        assertEquals("A", d.reached())
        // REPLAY → LIVE → REPLAY と切り替えても、同じ軌跡で到達した分は戻る
        d.play(ms(390))
        d.e.switchSource(SourceKind.LIVE, playing = true)
        d.e.switchSource(SourceKind.REPLAY, playing = false)
        d.seek(ms(20))
        assertEquals("A", d.reached())
    }

    @Test
    fun reachesOfAnotherTrackStay() {
        val d = drive()
        d.play(ms(130))
        assertEquals("AB", d.reached())
        // 別の軌跡（時刻は同じ範囲）を読み込む。前の軌跡で到達した A・B は、時刻が後でも残る
        d.e.resetPosition()
        d.e.setReplayTrack(emptyList())
        val other = ReplayDrive(d.e, track)
        other.play(ms(390))
        assertEquals("ABCD", d.reached())
        other.seek(ms(20))
        assertEquals("AB", d.reached())
        other.play(ms(390))
        // 軌跡を外しても残る
        d.e.clearReplayTrack()
        assertEquals("ABCD", d.reached())
    }

    @Test
    fun forwardSeekStillReachesTheSkippedOnesAndTheyCanBeUndone() {
        val d = drive()
        d.play(ms(0))
        d.seek(ms(390))
        assertEquals("ABCD", d.reached())
        assertTrue(d.e.state.waypoints.take(4).all { it.reach!!.viaSeek })
        d.seek(ms(150))
        assertEquals("AB", d.reached())
        d.play(ms(400))
        assertEquals(reachedAt, d.e.state.waypoints.filter { it.reached }.map(::sec))
    }

    @Test
    fun soundsRingAgainButNotAtTheSeek() {
        val sound = settings.copy(
            wpSound = true, wpSoundSlots = listOf(WpSoundSlot(true, 500, WpSound.MARKER_MIDDLE), WpSoundSlot(true, WpSoundSlot.PASSED, WpSound.PASSED_CHORD)),
        )
        val d = drive(sound)
        d.e.replaySoundOn = true
        fun ring(until: Int): List<String> {
            val o = mutableListOf<String>()
            d.play(ms(until)) { f -> d.e.takeWpSounds().forEach { o += "${(f.timeMs - FIX_T0) / 1000}:$it" } }
            return o
        }
        val first = ring(400).filter { it.substringBefore(':').toInt() > 130 }
        assertTrue("$first", first.size >= 4)
        // 1 秒ずつ戻しても、シークした瞬間には鳴らない
        for (at in 399 downTo 130) {
            d.seek(ms(at))
            assertEquals("$at", emptyList<WpSound>(), d.e.takeWpSounds())
        }
        // 戻した先（130 秒）から再生すると、初めてのときと同じ所で同じ音が鳴る
        assertEquals(first, ring(400))
    }

    @Test
    fun autoRangeNarrowsAgain() {
        fun ranges(d: ReplayDrive, until: Int): List<Pair<Long, Double>> {
            val o = mutableListOf<Pair<Long, Double>>()
            d.play(ms(until)) { o += it.timeMs to d.e.state.rangeM }
            return o
        }
        val d = drive()
        d.play(ms(140))
        val first = ranges(d, reachedAt[2])
        d.play(ms(250))
        d.seek(ms(140))
        assertEquals(first, ranges(d, reachedAt[2]))
        assertTrue(first.map { it.second }.distinct().size > 1)
    }
}
