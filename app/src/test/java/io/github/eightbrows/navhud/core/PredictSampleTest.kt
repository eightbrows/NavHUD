package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.KeepRing
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * 予測の距離環の調べ（sample。git 管理外なので、なければスキップ）: 画面に 1 本残す環の時間が、速さの揺れでどのくらい切り替わるかを、
 * 車の記録で数えて app/build/predict_dump/keep_ring.csv に書く（20261209-D03）。
 * 20261208-D01〜20261209-D03 の予測の線の点の書き出し（tools/smooth_study.py --app-dump と比べるもの）と hdg_diff.csv は、
 * 20261216-D10 に予測の線をなくしたので外した。
 *
 * 20261213-D01: 調べ用（StudyTest。`gradlew test -Pstudy` のときだけ動く）
 */
@Category(StudyTest::class)
class PredictSampleTest {

    private fun root(): File? = listOf(File("sample"), File("../sample")).firstOrNull { it.isDirectory }

    private fun read(dir: File): List<Fix> = File(dir, "track.csv").inputStream().use { TrackCsv.parse(it) }.fixes

    @Test
    fun keepRingSwitches() {
        val r = root()
        assumeTrue("記録がないためスキップ", r != null)
        val d = File(r, "session_20260814_075234").takeIf { File(it, "track.csv").isFile }
        assumeTrue("記録がないためスキップ", d != null)
        val fixes = read(d!!)
        val out = File("build/predict_dump").apply { mkdirs() }
        // 速さの並び（時刻・係数を掛けた ETA の速さ [m/s]。速さがない点は空）: 切り替わりの決まりの比べ（調べ）に使う
        File(out, "keep_speed.csv").bufferedWriter().use { w ->
            w.write("time_ms,speed_mps\n")
            val s = NavSettings().selectTravelMode(TravelMode.CAR).editPreset { it.copy(predictRings = true) }
            val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
            for (fix in fixes) {
                val v = e.onFix(fix, fix.timeMs).predictRings?.speedMps?.times(s.activePreset.etaFactor)
                w.write("${fix.timeMs},${v ?: ""}\n")
            }
        }
        // 20261209-D04: 収まる半径は長い方向の縁まで。画面はエミュレータ（NavHUD_Shots）の地図の枠に近い形
        // （720×1232 px・密度 2・上 252 px（上部バーと数値）・下 130 px（WP ボタン列から下）。North Up の自機は上から 677 px・下から 555 px）
        val vp = io.github.eightbrows.navhud.core.view.HudViewport(
            io.github.eightbrows.navhud.core.view.HudRect(0f, 0f, 720f, 1232f),
            io.github.eightbrows.navhud.core.view.HudMetrics().scaled(2f),
            io.github.eightbrows.navhud.core.view.HudInsets(top = 252f, bottom = 130f),
        )
        File(out, "keep_ring.csv").bufferedWriter().use { w ->
            w.write("mode,range_km,limit_m,d03_limit_m,d03_shown_min,d03_switches,d03_per_min,shown_min,switches,per_min,switches_nohyst,per_min_nohyst,appear,gone_after_1min,max_r1min_before_gone_m,min_r1min_after_gone_m,values\n")
            for (mode in DisplayMode.entries) for (rangeKm in listOf(0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0)) {
                val s = NavSettings(displayMode = mode).selectTravelMode(TravelMode.CAR)
                    .editPreset { it.copy(predictRings = true, autoRange = false, initialRangeKm = rangeKm) }
                val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
                e.setViewport(vp)
                val noHyst = KeepRing(upMargin = 0.0, upHoldMs = 0L)
                // D03 の決まり（収まる半径 = 縮尺。ヒステリシスは同じ）を同じ記録で
                val d03 = KeepRing()
                var prevD: Int? = null
                var swD = 0
                var shownD = 0L
                var prev: Int? = null
                var prevR: Double? = null
                var prev0: Int? = null
                var shownMs = 0L
                var lastT: Long? = null
                var sw = 0
                var sw0 = 0
                var appear = 0
                var gone1 = 0
                var maxR1 = 0.0
                var minAfter = Double.MAX_VALUE
                var limitM = 0.0
                val values = java.util.TreeMap<Int, Int>()
                for (fix in fixes) {
                    val st = e.onFix(fix, fix.timeMs)
                    val pr = st.predictRings
                    val k = pr?.keep?.minutes
                    limitM = vp.keepRingLimitM(st.rangeM, st.settings)
                    val k0 = pr?.let { noHyst.update(it.speedMps * s.activePreset.etaFactor, limitM, fix.timeMs) }.also { if (pr == null) noHyst.reset() }
                    if (k != null && prev != null && k != prev) sw++
                    if (k != null && prev == null) appear++
                    // 1 分の環が消えた（速さが上がって 1 分でも縁を越えた）: 消える直前の半径
                    if (pr != null && k == null && prev == 1) {
                        gone1++
                        maxR1 = maxOf(maxR1, prevR ?: 0.0)
                        minAfter = minOf(minAfter, pr.speedMps * s.activePreset.etaFactor * 60.0)
                        // 消えるのは 1 分の環が縁を越えたときだけ
                        assertTrue("$mode $rangeKm", pr.speedMps * s.activePreset.etaFactor * 60.0 > limitM)
                    }
                    if (k0 != null && prev0 != null && k0 != prev0) sw0++
                    val kd = pr?.let { d03.update(it.speedMps * s.activePreset.etaFactor, st.rangeM, fix.timeMs) }.also { if (pr == null) d03.reset() }
                    if (kd != null && prevD != null && kd != prevD) swD++
                    if (kd != null && prevD != null) lastT?.let { shownD += fix.timeMs - it }
                    prevD = kd
                    if (k != null && prev != null) lastT?.let { shownMs += fix.timeMs - it }
                    if (k != null) values.merge(k, 1, Int::plus)
                    // 1 分の環は縁の内側（収まる半径以下）
                    if (k == 1) assertTrue("$mode $rangeKm", pr.keep.radiusM <= limitM + 1e-6)
                    prev = k
                    prevR = pr?.keep?.radiusM
                    prev0 = k0
                    lastT = fix.timeMs
                }
                val min = shownMs / 60_000.0
                val minD = shownD / 60_000.0
                w.write(String.format(Locale.US, "%s,%.1f,%.0f,%.0f,%.1f,%d,%.3f,%.1f,%d,%.3f,%d,%.3f,%d,%d,%.0f,%.0f,%s\n", mode, rangeKm, limitM, rangeKm * 1000, minD, swD, swD / minD, min, sw, sw / min, sw0, sw0 / min, appear,
                    gone1, maxR1, if (gone1 > 0) minAfter else 0.0, values.entries.joinToString(" ") { "${it.key}:${it.value}" }))
                assertTrue("$mode $rangeKm: $sw <= $sw0", sw <= sw0)
            }
        }
    }
}
