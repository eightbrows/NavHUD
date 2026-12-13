package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.settings.NavSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

/**
 * 位置の状態の表示（20261209-D06）: 緑の FIX・黄の WEAK（水平の精度が 30 m より悪い・最後に位置を受け取ってから 3 秒以上）・赤の NO FIX。
 * しきい値は Tuning。REPLAY は記録の精度・時刻で（過去の点だけ）。見た目だけ（NO FIX の判定・HDG などは変えない）
 */
class FixStatusTest {

    @Test
    fun thresholdsAreInTuning() {
        assertEquals(30f, Tuning.FIX_WEAK_ACC_M, 0f)
        assertEquals(3_000L, Tuning.FIX_WEAK_AGE_MS)
        assertEquals(listOf("FIX", "WEAK", "NO FIX"), FixStatus.entries.map { it.label })
        assertEquals("NO FIX", FixStatus.LONGEST)
    }

    @Test
    fun accuracyBoundary() {
        assertEquals(FixStatus.FIX, FixStatus.of(false, 30f, 0))
        assertEquals(FixStatus.WEAK, FixStatus.of(false, 30.01f, 0))
        assertEquals(FixStatus.FIX, FixStatus.of(false, 4.5f, 0))
        // 精度が分からなければ、精度では WEAK にしない
        assertEquals(FixStatus.FIX, FixStatus.of(false, null, 0))
    }

    @Test
    fun ageBoundary() {
        assertEquals(FixStatus.FIX, FixStatus.of(false, 5f, 2_999))
        assertEquals(FixStatus.WEAK, FixStatus.of(false, 5f, 3_000))
        assertEquals(FixStatus.WEAK, FixStatus.of(false, 5f, 9_999))
        assertEquals(FixStatus.FIX, FixStatus.of(false, 5f, null))
    }

    @Test
    fun noFixWins() {
        assertEquals(FixStatus.NO_FIX, FixStatus.of(true, 5f, 0))
        assertEquals(FixStatus.NO_FIX, FixStatus.of(true, 100f, 60_000))
        assertEquals(FixStatus.NO_FIX, FixStatus.of(true, null, null))
    }

    private val zone = { ZoneId.of("Asia/Tokyo") }
    private val t0 = 1_786_661_555_000L
    private fun fix(t: Long, acc: Float? = 5f) = Fix(t, 35.0, 139.0, 50.0, 10f, 90f, acc)

    /** REPLAY: トラックの時計で、最後の点の時刻から。点の精度で。NO FIX は今までどおり（10 秒を超えたら） */
    @Test
    fun replayUsesTheRecordedTimeAndAccuracy() {
        val e = NavEngine(NavSettings(), zone, SourceKind.REPLAY)
        assertEquals(FixStatus.NO_FIX, e.state.fixStatus)
        var s = e.onFixes(listOf(fix(t0)), t0)
        assertEquals(FixStatus.FIX, s.fixStatus)
        s = e.onTick(t0 + 2_999)
        assertEquals(FixStatus.FIX, s.fixStatus)
        s = e.onTick(t0 + 3_000)
        assertEquals(FixStatus.WEAK, s.fixStatus)
        // NO FIX の判定は変えない（10 秒まではまだ位置あり）
        assertEquals(false, s.noFix)
        s = e.onTick(t0 + 10_001)
        assertEquals(FixStatus.NO_FIX, s.fixStatus)
        assertEquals(true, s.noFix)
        // 精度の悪い点
        s = e.onFixes(listOf(fix(t0 + 11_000, acc = 45f)), t0 + 11_000)
        assertEquals(FixStatus.WEAK, s.fixStatus)
        s = e.onFixes(listOf(fix(t0 + 12_000, acc = 8f)), t0 + 12_000)
        assertEquals(FixStatus.FIX, s.fixStatus)
    }

    /** LIVE: 端末の時計で、受け取った時刻から（GPS の時刻とずれていても） */
    @Test
    fun liveUsesTheReceivedTime() {
        val e = NavEngine(NavSettings(), zone, SourceKind.LIVE)
        // GPS の時刻が 1 分ずれていても、受け取った直後は FIX
        var s = e.onFix(fix(t0 - 60_000), t0)
        assertEquals(FixStatus.FIX, s.fixStatus)
        s = e.onTick(t0 + 3_500)
        assertEquals(FixStatus.WEAK, s.fixStatus)
        s = e.onFix(fix(t0 + 3_600 - 60_000), t0 + 3_600)
        assertEquals(FixStatus.FIX, s.fixStatus)
    }
}
