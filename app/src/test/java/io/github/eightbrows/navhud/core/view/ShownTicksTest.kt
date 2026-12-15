package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.nav.EtaMinutes
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * 0.2 秒ごとの tick で、画面に出る値が変わらなければ NavState を出さない（NavCore.publishTick と同じ決まり）。
 * 出さなかった tick でも、画面に出ている値（時刻・ETA・カウントダウン・位置の状態・HUD）は、毎回出したときと同じことを確かめる。
 * Fix は今までどおり毎回出す
 */
class ShownTicksTest {

    private val zone = ZoneId.of("Asia/Tokyo")

    /** 画面に出る値（数値の欄・上部バー・WP の列・HUD の次の WP の分）。HUD は別に比べる */
    private fun shown(s: NavState) = listOf(
        HudFormat.time(s.nowMs, zone), HudFormat.time(s.etaMs, zone), s.targetCountdownSec, s.deadlineCountdownSec,
        s.fixStatus, s.noFix, EtaMinutes.label(s.etaMs, s.nowMs), s.groundSpeedMps, s.nextWpDistanceM,
    )

    private class Run(val published: Int, val ticks: Int, val noFixAtMs: Long?, val weakAtMs: Long?)

    /**
     * fixes 秒の間 1 秒ごとに Fix を受け取り、そのあと Fix が途切れる。tick は 0.2 秒ごとに untilSec 秒まで。
     * 毎回出す（always）と、変わったときだけ出す（shown）を並べ、tick ごとに画面に出ている値をくらべる
     */
    private fun run(kind: SourceKind, fixes: Int, untilSec: Int, seek: LongRange? = null): Run {
        val t0 = FIX_T0 + 300
        val local = Instant.ofEpochMilli(t0).atZone(zone).toLocalTime()
        val wps = listOf(
            wpAt("A", 3000.0).copy(targetTime = local.plusSeconds(25).withNano(0), deadlineTime = local.plusSeconds(40).withNano(0)),
            wpAt("B", 6000.0),
        )
        val engine = NavEngine(NavSettings(), zone, kind).apply { setWaypoints(wps) }
        var screen: NavState = engine.state
        var published = 0
        var ticks = 0
        var noFixAt: Long? = null
        var weakAt: Long? = null
        val rect = HudRect(0f, 0f, 720f, 1200f)
        var t = t0
        while (t <= t0 + untilSec * 1000L) {
            val k = ((t - t0) / 1000).toInt()
            val st: NavState
            if ((t - t0) % 1000 == 0L && k < fixes) {
                // Fix は毎回出す
                st = engine.onFix(fixAt(t, northM = k * 10.0, speed = 10f, bearing = 0f, acc = 4f), t)
                published++
                screen = st
            } else {
                // tick: 画面に出る値が変わったときだけ出す。出さなければ画面は前のまま
                ticks++
                st = engine.onTick(t)
                if (ShownKeys.screen(st, seek) != ShownKeys.screen(screen, seek)) {
                    published++
                    screen = st
                }
            }
            assertEquals("t=${t - t0}", shown(st), shown(screen))
            assertEquals("t=${t - t0}", ShownKeys.hud(st), ShownKeys.hud(screen))
            if (seek != null) assertEquals(ShownKeys.screen(st, seek).seekStep, ShownKeys.screen(screen, seek).seekStep)
            if ((t - t0) % 1000 == 600L) {
                // HUD に描くものも同じ（1 秒に 1 回くらべる）
                assertEquals("t=${t - t0}", HudSceneBuilder.build(st, rect, HudMetrics()), HudSceneBuilder.build(screen, rect, HudMetrics()))
            }
            if (noFixAt == null && screen.fixStatus == FixStatus.NO_FIX && t > t0 + 1000) noFixAt = t - t0
            if (weakAt == null && screen.fixStatus == FixStatus.WEAK) weakAt = t - t0
            t += 200
        }
        return Run(published, ticks, noFixAt, weakAt)
    }

    @Test
    fun liveShowsTheSameValuesAsPublishingEveryTick() {
        // LIVE: 20 秒 Fix を受け取り、途切れて 3 秒で WEAK・10 秒で NO FIX。カウントダウンは 25 秒・40 秒で 0 を過ぎる
        val r = run(SourceKind.LIVE, fixes = 20, untilSec = 60)
        assertEquals(22_000L, r.weakAtMs)
        assertEquals(29_200L, r.noFixAtMs)
        // 出すのは Fix（20 回）と、時刻か ETA の秒が変わったとき（1 秒に 2 回まで）だけ。前は tick ごと（5 回 / 秒）
        println("LIVE: 出した ${r.published} / Fix 20 + tick ${r.ticks}")
        assertTrue("出した ${r.published}", r.published <= 20 + 2 * 61)
        assertTrue("tick ${r.ticks}", r.ticks >= 280)
    }

    @Test
    fun replayShowsTheSameValuesAndSeekBar() {
        // REPLAY（トラックの時計）。スライダーの範囲 120 秒（2000 に分けると 0.06 秒ごとなので、tick ごとに出す）
        val short = run(SourceKind.REPLAY, fixes = 20, untilSec = 40, seek = FIX_T0..(FIX_T0 + 120_000))
        assertTrue(short.published >= short.ticks)
        // スライダーの範囲 1 時間（1.8 秒ごと）: 秒が変わるときだけ出す
        val long = run(SourceKind.REPLAY, fixes = 20, untilSec = 40, seek = FIX_T0..(FIX_T0 + 3_600_000))
        // 出すのは Fix（20 回）と、時刻か ETA の秒（1 秒に 2 回まで）・スライダーの位置（1.8 秒に 1 回）が変わったときだけ
        println("REPLAY 1 時間: 出した ${long.published} / Fix 20 + tick ${long.ticks}")
        assertTrue("出した ${long.published}", long.published <= 20 + 2 * 41 + 40 * 1000 / 1800 + 1)
        assertEquals(29_200L, long.noFixAtMs)
    }

}
