package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 速いときに自動縮尺の広域の上限を広域側にする（AutoWiden・RangeSelector.widenSteps・NavEngine。20261217-D01）。
 * 20261218-D01: 段数（1〜3）、広げるまでの時間と戻すまでの時間を別に、NO FIX は 60 秒までそのまま
 */
class AutoWidenTest {

    private val kmh = 60
    private val timeout = 3_000L
    private fun mps(k: Double) = k / 3.6

    /** 時刻だけを進める（Fix は来ない） */
    private fun AutoWiden.tick(sec: Double, v: Double?, active: Boolean = true, k: Int = kmh, hold: Int = 20, back: Int = 10): Boolean =
        update((sec * 1000).toLong(), v?.let(::mps), active, timeout, k, hold, back)

    /** 1 秒ごとに速さ v [km/h] の Fix を入れて、広域側にしているかを返す */
    private fun AutoWiden.feed(fromSec: Int, toSec: Int, v: Double?, active: Boolean = true, k: Int = kmh, hold: Int = 20, back: Int = 10): List<Boolean> =
        (fromSec..toSec).map { onFix(it * 1000L, timeout); tick(it.toDouble(), v, active, k, hold, back) }

    @Test
    fun widensAndGoesBackAfterTheirOwnTimes() {
        val w = AutoWiden()
        // 広げるまで 20 秒・戻すまで 10 秒。60 km/h ちょうどが 20 秒に届く前は広域側にしない。20 秒続いたら広域側にする
        val up = w.feed(0, 20, 60.0)
        assertTrue(up.dropLast(1).none { it })
        assertTrue(up.last())
        // 8 割（48 km/h）ちょうどや、それより上なら、いくら続いても戻さない
        assertTrue(w.feed(21, 100, 48.0).all { it })
        assertTrue(w.feed(101, 150, 55.0).all { it })
        // 47.9 km/h（8 割の下）が 10 秒に届く前は戻さない。10 秒続いたら戻す
        val down = w.feed(151, 161, 47.9)
        assertTrue(down.dropLast(1).all { it })
        assertFalse(down.last())
        // 2 つの時間は別々に効く（戻すまでが長い組でもよい）: 広げるまで 5 秒・戻すまで 60 秒
        val x = AutoWiden()
        assertEquals(5, x.feed(0, 30, 70.0, hold = 5, back = 60).indexOf(true))
        assertEquals(60, x.feed(31, 120, 10.0, hold = 5, back = 60).indexOf(false))
    }

    @Test
    fun noFlappingAtTheBoundary() {
        // 広域側にする前: 60 km/h と 59 km/h を 10 秒ずつ繰り返しても、20 秒続かないので広域側にしない
        val w = AutoWiden()
        var t = 0
        repeat(10) {
            assertTrue(w.feed(t, t + 9, 60.0).none { it }); t += 10
            assertTrue(w.feed(t, t + 9, 59.0).none { it }); t += 10
        }
        // 広域側にしたあと: 47 km/h と 49 km/h を 5 秒ずつ繰り返しても、10 秒続かないので戻さない
        assertTrue(w.feed(t, t + 20, 70.0).last()); t += 21
        repeat(20) {
            assertTrue(w.feed(t, t + 4, 47.0).all { it }); t += 5
            assertTrue(w.feed(t, t + 4, 49.0).all { it }); t += 5
        }
        // 速さが分からない点があれば、続けた時間は数え直す
        val x = AutoWiden()
        x.feed(0, 15, 70.0)
        x.feed(16, 16, null)
        assertTrue(x.feed(17, 36, 70.0).none { it })
        assertTrue(x.feed(37, 37, 70.0).single())
    }

    @Test
    fun offInactiveAndReset() {
        // OFF（0 km/h）なら何もしない
        val off = AutoWiden()
        assertTrue(off.feed(0, 100, 200.0, k = 0).none { it })
        // 自動縮尺でないときは元に戻し、数え直す
        val w = AutoWiden()
        assertTrue(w.feed(0, 20, 70.0).last())
        assertFalse(w.feed(21, 21, 70.0, active = false).single())
        assertTrue(w.feed(22, 41, 70.0).none { it })
        assertTrue(w.feed(42, 42, 70.0).single())
        // 広域側にしている間に速さを OFF にしても戻す
        assertFalse(w.feed(43, 43, 70.0, k = 0).single())
        w.feed(44, 70, 70.0)
        assertTrue(w.widened)
        w.reset()
        assertFalse(w.widened)
    }

    @Test
    fun noFixKeepsTheStateForSixtySeconds() {
        assertEquals(60, Tuning.AUTO_WIDEN_NO_FIX_KEEP_SEC)
        // 最後の Fix は 25 秒。NO FIX は 28 秒（途切れたとみなす 3 秒）から。88 秒（NO FIX の 60 秒）までは広域側のまま、超えたら戻す
        val w = AutoWiden()
        w.feed(0, 25, 70.0)
        for (s in 26..88) assertTrue("$s", w.tick(s.toDouble(), 70.0))
        assertFalse(w.tick(88.2, 70.0))
        // 戻ったあとは数え直す
        assertTrue(w.feed(100, 119, 70.0).none { it })
        assertTrue(w.feed(120, 120, 70.0).single())
        // 60 秒以内に測位が戻れば、そのまま
        val k = AutoWiden()
        k.feed(0, 25, 70.0)
        for (s in 26..80) k.tick(s.toDouble(), 70.0)
        assertTrue(k.feed(81, 100, 70.0).all { it })
    }

    @Test
    fun countingStopsDuringNoFixAndGoesOn() {
        // 70 km/h を 0〜15 秒。NO FIX は 18〜48 秒の 30 秒。18 秒ぶん数えてあるので、測位が戻ってから 2 秒（50 秒）で広域側にする。
        // tick が来ても来なくても（画面が裏のとき）同じ
        for (ticks in listOf(true, false)) {
            val w = AutoWiden()
            w.feed(0, 15, 70.0)
            if (ticks) for (s in 16..47) assertFalse("$s", w.tick(s.toDouble(), 70.0))
            assertTrue("$ticks", w.feed(48, 49, 70.0).none { it })
            assertTrue("$ticks", w.feed(50, 50, 70.0).single())
            // 戻すときも同じ: 遅い状態を 51〜56 秒、NO FIX は 59〜89 秒。8 秒ぶん数えてあるので 91 秒で戻す
            w.feed(51, 56, 30.0)
            if (ticks) for (s in 57..88) assertTrue("$s", w.tick(s.toDouble(), 30.0))
            assertTrue("$ticks", w.feed(89, 90, 30.0).all { it })
            assertFalse("$ticks", w.feed(91, 91, 30.0).single())
            // tick がないまま NO FIX が 60 秒を超えたら、元に戻して数え直す（最後の Fix 120 秒 → 183 秒まではそのまま、184 秒は戻す）
            for ((next, kept) in listOf(183 to true, 184 to false)) {
                val x = AutoWiden()
                x.feed(95, 120, 70.0)
                assertEquals("$next", kept, x.feed(next, next, 70.0).single())
            }
        }
    }

    @Test
    fun widenStepsAreCountedInTheStepsInUseAndStopAtTheTop() {
        val r = RangeSelector(RangeAuto.ALL_STEPS_KM, 0.5, true, autoMinKm = 0.1, autoMaxKm = 0.5)
        for ((n, top) in listOf(0 to 500.0, 1 to 1000.0, 2 to 2000.0, 3 to 5000.0)) {
            r.widenSteps = n
            assertEquals("$n", top, r.autoSteps.max(), 1e-6)
            assertEquals("$n", 100.0, r.autoSteps.min(), 1e-6)
            assertEquals(n, r.widenedSteps)
        }
        // いちばん上の段（R1 100 km）は超えない。段数は実際に広域側にした数
        r.setAutoLimits(0.1, 100.0)
        assertEquals(200_000.0, r.autoSteps.max(), 1e-6)
        assertEquals(1, r.widenedSteps)
        r.setAutoLimits(0.1, 200.0)
        assertEquals(200_000.0, r.autoSteps.max(), 1e-6)
        assertEquals(0, r.widenedSteps)
        // 使う段にない段は飛ばして数える
        val s = RangeSelector(listOf(0.1, 0.5, 2.0, 10.0), 0.5, true, autoMinKm = 0.1, autoMaxKm = 0.5)
        for ((n, top, used) in listOf(Triple(1, 2000.0, 1), Triple(2, 10_000.0, 2), Triple(3, 10_000.0, 2))) {
            s.widenSteps = n
            assertEquals("$n", top, s.autoSteps.max(), 1e-6)
            assertEquals("$n", used, s.widenedSteps)
        }
        // 手動にしたら 0
        s.zoomIn()
        assertEquals(0, s.widenedSteps)
    }

    /** 自動車（60 km/h・20 秒・10 秒、広域の上限 R1 250 m）。WP は北 800 m（R1 250 m の縮尺では収まらない） */
    private fun engine(wpNorthM: Double = 800.0, kind: SourceKind = SourceKind.REPLAY, f: (PresetValues) -> PresetValues = { it }): NavEngine {
        val e = NavEngine(NavSettings().editPreset(f), ZoneId.of("Asia/Tokyo"), kind)
        e.setWaypoints(listOf(wpAt("N", wpNorthM)))
        return e
    }

    private fun fix(sec: Int, v: Double) = fixSec(sec.toDouble(), mps(v) * sec, 0.0, mps(v), 90.0)

    /** 東へ v [km/h] で from〜to 秒（1 秒ごと） */
    private fun NavEngine.drive(from: Int, to: Int, v: Double): NavState {
        for (i in from..to) fix(i, v).let { onFix(it, it.timeMs) }
        return state
    }

    @Test
    fun engineWidensTheAutoLimitAndTheRangeFollows() {
        val e = engine()
        val before = e.drive(0, 19, 70.0)
        assertEquals(0, before.rangeWidenedSteps)
        assertEquals(500.0, before.rangeM, 1e-6)
        // 20 秒続いたら広域側にする。縮尺は AUTO が決める（次の WP を収める R1 500 m の段）
        val after = e.drive(20, 22, 70.0)
        assertEquals(1, after.rangeWidenedSteps)
        assertEquals(1000.0, after.rangeM, 1e-6)
        // 遅くなって 10 秒たったら戻す（縮尺も上限の段に戻る）。GS の平均の分だけ遅れる
        e.drive(23, 32, 40.0)
        assertEquals(1, e.state.rangeWidenedSteps)
        val back = e.drive(33, 40, 40.0)
        assertEquals(0, back.rangeWidenedSteps)
        assertEquals(500.0, back.rangeM, 1e-6)
    }

    @Test
    fun widenedStepsInNavStateChangeOnlyWhenSwitching() {
        // 段数 1〜3: NavState の段数は切り替わるときだけ変わる（0 → n → 0）。遠い WP なら、縮尺はその段まで広域にする
        for ((n, top) in listOf(1 to 1000.0, 2 to 2000.0, 3 to 5000.0)) {
            val e = engine(wpNorthM = 30_000.0) { it.copy(autoWidenSteps = n) }
            val seen = mutableListOf(e.state.rangeWidenedSteps)
            var max = 0.0
            for (i in 0..120) {
                val f = fix(i, if (i < 60) 70.0 else 20.0)
                for (st in listOf(e.onFix(f, f.timeMs), e.onTick(f.timeMs + 500))) {
                    if (st.rangeWidenedSteps != seen.last()) seen += st.rangeWidenedSteps
                    max = maxOf(max, st.rangeM)
                }
            }
            assertEquals(listOf(0, n, 0), seen)
            assertEquals(top, max, 1e-6)
        }
        // 上限がいちばん広域の段なら、広域側にする段がないので 0
        val top = engine { it.copy(autoMaxRangeKm = 200.0) }
        assertEquals(0, top.drive(0, 60, 70.0).rangeWidenedSteps)
    }

    @Test
    fun fastReplayBatchesAreNotTakenAsNoFix() {
        // 速い再生: 20 点（20 秒ぶん）をまとめて入れても、点の間は 1 秒なので NO FIX とみなさない
        val e = engine()
        fun batch(from: Int) = (from until from + 20).map { fix(it, 70.0) }.let { e.onFixes(it, it.last().timeMs) }
        assertEquals(0, batch(0).rangeWidenedSteps)
        assertEquals(1, batch(20).rangeWidenedSteps)
        assertEquals(1, batch(40).rangeWidenedSteps)
    }

    @Test
    fun manualAutoOffNoFixAndSeek() {
        // 手動で縮尺を選んだ（＋ / −）: AUTO でなくなるので元に戻す
        val m = engine()
        m.drive(0, 25, 70.0)
        assertEquals(1, m.state.rangeWidenedSteps)
        assertEquals(0, m.zoomOut().rangeWidenedSteps)
        assertEquals(0, m.drive(26, 60, 70.0).rangeWidenedSteps)
        // AUTO に戻したら数え直す
        m.toggleAutoRange()
        assertEquals(0, m.drive(61, 79, 70.0).rangeWidenedSteps)
        assertEquals(1, m.drive(80, 82, 70.0).rangeWidenedSteps)
        // 自動縮尺が OFF の設定・速さが OFF
        assertEquals(0, engine { it.copy(autoRange = false) }.drive(0, 60, 70.0).rangeWidenedSteps)
        assertEquals(0, engine { it.copy(autoWidenKmh = 0) }.drive(0, 60, 70.0).rangeWidenedSteps)
        // シーク: 元に戻し、数え直す
        val sk = engine()
        sk.drive(0, 25, 70.0)
        assertEquals(0, sk.seekReset(toStart = false).rangeWidenedSteps)
        assertEquals(0, sk.drive(100, 118, 70.0).rangeWidenedSteps)
        assertEquals(1, sk.drive(119, 121, 70.0).rangeWidenedSteps)
        // NO FIX: 60 秒まではそのまま（縮尺も）、超えたら戻す。LIVE（受け取った時刻で数える）も同じ
        val t = NavSettings().noFixTimeoutSec
        for (kind in SourceKind.entries) {
            val nf = engine(kind = kind)
            nf.drive(0, 25, 70.0)
            val kept = nf.onTick(FIX_T0 + (25 + t + 60) * 1000L)
            assertTrue(kept.noFix)
            assertEquals("$kind", 1, kept.rangeWidenedSteps)
            assertEquals("$kind", 1000.0, kept.rangeM, 1e-6)
            assertEquals("$kind", 0, nf.onTick(FIX_T0 + (25 + t + 60) * 1000L + 200).rangeWidenedSteps)
        }
    }
}
