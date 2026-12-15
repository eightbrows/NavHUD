package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.settings.NavSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 画面が裏から戻ったときの位置の状態の点滅（見た目だけ）: 裏の間は計算しないが、戻った最初の 1 回で、状態が変わった時刻
 * （NavEngine.fixStatusSinceMs）から点滅を数える。裏でも 0.2 秒ごとに計算し続けていた前の動きと、点滅の終わる時刻が tick の刻み（0.2 秒）の中で同じになる
 */
class FixBlinkResumeTest {
    private val tick = Tuning.TICK_MS

    /** LIVE で 1 秒ごとに位置を受け取ったあと、最後の位置から awayAfterMs で裏に回し、awayMs 後に戻る。点滅の終わる時刻（端末の経過時間）を前の動きと今の動きで返す */
    private fun blinkEnds(awayAfterMs: Long, awayMs: Long, acc: Float = 4f): Triple<Long?, Long?, FixStatus> {
        val s = NavSettings()
        val old = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.LIVE)
        val new = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.LIVE)
        val oldBlink = FixBlink()
        val newBlink = FixBlink()
        // 端末の経過時間 = LIVE の時計（このテストでは同じ値にする）
        var now = FIX_T0
        for (k in 0..10) {
            now = FIX_T0 + k * 1000L
            val f = fixAt(now, northM = k * 15.0, speed = 15f, bearing = 0f, acc = acc)
            oldBlink.update(old.onFix(f, now).fixStatus, now)
            newBlink.update(new.onFix(f, now).fixStatus, now)
        }
        val last = now
        // 裏に回すまで: どちらも 0.2 秒ごとに計算する
        var t = last
        while (t + tick <= last + awayAfterMs) {
            t += tick
            oldBlink.update(old.onTick(t).fixStatus, t)
            newBlink.update(new.onTick(t).fixStatus, t)
        }
        val leave = t
        // 裏: 前の動きは計算し続ける。今の動きは計算しない
        while (t + tick <= leave + awayMs) {
            t += tick
            oldBlink.update(old.onTick(t).fixStatus, t)
        }
        // 戻った最初の 1 回（NavCore.publishResumed と同じ）
        val back = new.onTick(t)
        val since = new.fixStatusSinceMs()
        val ago = if (since != null) (t - since).coerceAtLeast(0L) else 0L
        newBlink.update(back.fixStatus, t - ago)
        assertEquals("戻ってすぐの状態は前の動きと同じ", old.state.fixStatus, back.fixStatus)
        // 点滅の終わる時刻（戻ったときにもう点滅していなければ null）
        fun end(b: FixBlink): Long? = if (b.nextChangeInMs(t) == null) null else (t..t + 60_000L step 10).first { b.nextChangeInMs(it) == null }
        return Triple(end(oldBlink), end(newBlink), back.fixStatus)
    }

    @Test
    fun blinkEndsAtTheSameTimeAsBeforeWithinOneTick() {
        // (裏に回すまで, 裏にいた時間, 戻ったときの状態)
        val cases = listOf(
            Triple(500L, 3_000L, FixStatus.WEAK),     // 裏の間に WEAK（3 秒）になった
            Triple(500L, 12_000L, FixStatus.NO_FIX),  // 裏の間に NO FIX（10 秒）になった。点滅中に戻る
            Triple(500L, 25_000L, FixStatus.NO_FIX),
            Triple(500L, 45_000L, FixStatus.NO_FIX),  // NO FIX になって 30 秒より後に戻る: もう点滅していない
            Triple(12_000L, 20_000L, FixStatus.NO_FIX), // NO FIX になってから裏に回した: 前からの点滅を続ける
        )
        for ((after, away, status) in cases) {
            val (oldEnd, newEnd, got) = blinkEnds(after, away)
            assertEquals("状態（裏に回すまで $after ms・裏 $away ms）", status, got)
            if (oldEnd == null) {
                assertNull("前の動きで点滅が終わっていれば、今も点滅しない（$after・$away）", newEnd)
            } else {
                val n = requireNotNull(newEnd) { "前の動きで点滅中なら、今も点滅する（$after・$away）" }
                assertTrue("点滅の終わる時刻の差は tick の刻みの中（$after・$away: 前 $oldEnd・今 $n）", kotlin.math.abs(oldEnd - n) <= tick)
            }
        }
    }

    @Test
    fun statusSinceIsNullWhenNotCausedByTime() {
        val e = NavEngine(NavSettings(), ZoneId.of("Asia/Tokyo"), SourceKind.LIVE)
        assertNull("位置がまだない", e.fixStatusSinceMs())
        e.onFix(fixAt(FIX_T0, acc = 4f), FIX_T0)
        assertNull("FIX", e.fixStatusSinceMs())
        // 精度が悪い WEAK は時間がたって始まったのではない
        e.onFix(fixAt(FIX_T0 + 1000, acc = 50f), FIX_T0 + 1000)
        assertEquals(FixStatus.WEAK, e.state.fixStatus)
        assertNull("精度の WEAK", e.fixStatusSinceMs())
        // 位置が来ないまま 11 秒: NO FIX は最後の位置の 10 秒あと
        e.onTick(FIX_T0 + 12_000)
        assertEquals(FixStatus.NO_FIX, e.state.fixStatus)
        assertEquals(FIX_T0 + 1000 + 10_000, e.fixStatusSinceMs())
    }
}
