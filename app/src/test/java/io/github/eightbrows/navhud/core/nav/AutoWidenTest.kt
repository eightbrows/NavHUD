package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.FIX_T0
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
 * 20261217-D01: 速いときに自動縮尺の広域の上限を 1 段広域側にする（AutoWiden・RangeSelector.widenMax・NavEngine）。
 * 広域側にする: 切り替える速さ以上が続ける時間続いたら。戻す: 切り替える速さの 8 割を下回る状態が同じ時間続いたら
 */
class AutoWidenTest {

    private val kmh = 60
    private fun mps(k: Double) = k / 3.6

    /** 1 秒ごとに速さ v [km/h] を入れて、広域側にしているかを返す */
    private fun AutoWiden.feed(fromSec: Int, toSec: Int, v: Double, active: Boolean = true, k: Int = kmh): List<Boolean> =
        (fromSec..toSec).map { update(it * 1000L, mps(v), active, k, 20) }

    @Test
    fun widensOnlyAfterTheSpeedLastsAndGoesBackBelowEightyPercent() {
        val w = AutoWiden()
        // 61 km/h が 20 秒に届く前は広域側にしない。20 秒続いたら広域側にする
        val up = w.feed(0, 20, 61.0)
        assertTrue(up.dropLast(1).none { it })
        assertTrue(up.last())
        // 8 割（48 km/h）ちょうどや、それより上なら、いくら続いても戻さない
        assertTrue(w.feed(21, 100, 48.0).all { it })
        assertTrue(w.feed(101, 150, 55.0).all { it })
        // 47 km/h（8 割の下）が 20 秒に届く前は戻さない。20 秒続いたら戻す
        val down = w.feed(151, 171, 47.0)
        assertTrue(down.dropLast(1).all { it })
        assertFalse(down.last())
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
        // 広域側にしたあと: 47 km/h と 49 km/h を 10 秒ずつ繰り返しても、20 秒続かないので戻さない
        assertTrue(w.feed(t, t + 20, 70.0).last()); t += 21
        repeat(10) {
            assertTrue(w.feed(t, t + 9, 47.0).all { it }); t += 10
            assertTrue(w.feed(t, t + 9, 49.0).all { it }); t += 10
        }
        // 速さが分からない点があれば、続けた時間は数え直す
        val x = AutoWiden()
        x.feed(0, 15, 70.0)
        x.update(16_000, null, true, kmh, 20)
        assertTrue(x.feed(17, 36, 70.0).none { it })
        assertTrue(x.feed(37, 37, 70.0).single())
    }

    @Test
    fun offInactiveAndReset() {
        // OFF（0 km/h）なら何もしない
        val off = AutoWiden()
        assertTrue(off.feed(0, 100, 200.0, k = 0).none { it })
        // 判定しない（AUTO でない・NO FIX）ときは元に戻し、数え直す
        val w = AutoWiden()
        assertTrue(w.feed(0, 20, 70.0).last())
        assertFalse(w.update(21_000, mps(70.0), false, kmh, 20))
        assertTrue(w.feed(22, 41, 70.0).none { it })
        assertTrue(w.feed(42, 42, 70.0).single())
        w.reset()
        assertFalse(w.widened)
    }

    @Test
    fun widenIsOneStepAndNotBeyondTheTop() {
        val r = RangeSelector(RangeAuto.ALL_STEPS_KM, 0.5, true, autoMinKm = 0.1, autoMaxKm = 0.5)
        assertEquals(500.0, r.autoSteps.max(), 1e-6)
        r.widenMax = true
        assertEquals(1000.0, r.autoSteps.max(), 1e-6)
        assertEquals(100.0, r.autoSteps.min(), 1e-6)
        // いちばん上の段（R1 100 km）は超えない
        r.setAutoLimits(0.1, 200.0)
        assertEquals(200_000.0, r.autoSteps.max(), 1e-6)
        // 使う段にない段は飛ばして、使う段の 1 つ上
        val s = RangeSelector(listOf(0.1, 0.5, 2.0, 10.0), 0.5, true, autoMinKm = 0.1, autoMaxKm = 0.5)
        s.widenMax = true
        assertEquals(2000.0, s.autoSteps.max(), 1e-6)
    }

    /** 自動車（切り替える速さ 60 km/h・20 秒、広域の上限 R1 250 m）。WP は北 800 m（R1 250 m の縮尺では収まらない） */
    private fun engine(f: (PresetValues) -> PresetValues = { it }, s: NavSettings = NavSettings()): NavEngine {
        val e = NavEngine(s.editPreset(f), ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        e.setWaypoints(listOf(wpAt("N", 800.0)))
        return e
    }

    /** 東へ v [km/h] で from〜to 秒（1 秒ごと） */
    private fun NavEngine.drive(from: Int, to: Int, v: Double): NavState {
        var st: NavState? = null
        for (i in from..to) {
            val f = fixSec(i.toDouble(), mps(v) * i, 0.0, mps(v), 90.0)
            st = onFix(f, f.timeMs)
        }
        return st!!
    }

    @Test
    fun engineWidensTheAutoLimitAndTheRangeFollows() {
        val e = engine()
        val before = e.drive(0, 19, 70.0)
        assertFalse(e.autoMaxWidened)
        assertEquals(500.0, before.rangeM, 1e-6)
        // 20 秒続いたら広域側にする。縮尺は AUTO が決める（次の WP を収める R1 500 m の段）
        val after = e.drive(20, 22, 70.0)
        assertTrue(e.autoMaxWidened)
        assertEquals(1000.0, after.rangeM, 1e-6)
        // 遅くなって 20 秒たったら戻す（縮尺も上限の段に戻る）
        e.drive(23, 42, 40.0)
        assertTrue(e.autoMaxWidened)
        val back = e.drive(43, 44, 40.0)
        assertFalse(e.autoMaxWidened)
        assertEquals(500.0, back.rangeM, 1e-6)
    }

    @Test
    fun manualAutoOffNoFixAndSeek() {
        // 手動で縮尺を選んだ（＋ / −）: AUTO でなくなるので広域側にしない
        val m = engine()
        m.drive(0, 5, 70.0)
        m.zoomOut()
        m.drive(6, 60, 70.0)
        assertFalse(m.autoMaxWidened)
        // 自動縮尺が OFF の設定
        val off = engine({ it.copy(autoRange = false) })
        off.drive(0, 60, 70.0)
        assertFalse(off.autoMaxWidened)
        // 切り替える速さが OFF
        val zero = engine({ it.copy(autoWidenKmh = 0) })
        zero.drive(0, 60, 70.0)
        assertFalse(zero.autoMaxWidened)
        // NO FIX（点が「測位が途切れたとみなす時間」来ない）: 元に戻し、点が戻ったら数え直す
        val nf = engine()
        nf.drive(0, 25, 70.0)
        assertTrue(nf.autoMaxWidened)
        nf.onTick(FIX_T0 + 25_000 + (NavSettings().noFixTimeoutSec + 1) * 1000L)
        assertFalse(nf.autoMaxWidened)
        nf.drive(40, 58, 70.0)
        assertFalse(nf.autoMaxWidened)
        nf.drive(59, 61, 70.0)
        assertTrue(nf.autoMaxWidened)
        // シーク: 元に戻し、数え直す
        val sk = engine()
        sk.drive(0, 25, 70.0)
        assertTrue(sk.autoMaxWidened)
        sk.seekReset(toStart = false)
        assertFalse(sk.autoMaxWidened)
        sk.drive(100, 118, 70.0)
        assertFalse(sk.autoMaxWidened)
        sk.drive(119, 121, 70.0)
        assertTrue(sk.autoMaxWidened)
    }
}
