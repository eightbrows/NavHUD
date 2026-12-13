package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.KeepRing
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.PredictLine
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
 * 20261208-D01: 予測の線を、歩きの記録と車の記録（sample。git 管理外なので、なければスキップ）の REPLAY で計算する。
 * 点を app/build/predict_dump/ に書き出す（自機からの東・北 [m] だけ。位置・座標は書かない）。
 * tools/smooth_study.py --app-dump で同じ記録から作った点と比べる（レポート 20261208-D01・20261209-D01）。
 *
 * 20261209-D01: 線は方位の目盛りのある環まで（環の半径は縮尺で決まる）。比べるために縮尺を固定する（自動縮尺を切り、ARC で
 * 歩行 0.1 km・自動車 1 km。環の半径は歩行 100 m・自動車 1000 m。tools/smooth_study.py の APP_CFG の reach と同じ）。
 * 始まりの向き（カルマンで推定した速度の向き）と画面の HDG の差を、線を描いた点で数えて hdg_diff.csv に書く（反応の速さ 3）。
 *
 * 20261209-D02: 線は 4 つ目の距離環まで（環の半径は縮尺の 2 倍。歩行 200 m・自動車 2000 m）。画面の HDG が HLD の間は描かない
 * （hdg_diff.csv も描いた点だけで数える）。
 *
 * 20261209-D03: North Up は 3 つ目の距離環まで（環の半径 歩行 150 m・自動車 1500 m）。反応の速さ 3 だけ、North Up の点も
 * 名前_プリセット_nup_r3.csv に書く（tools/smooth_study.py --app-dump --nup と比べる）。
 * 画面に 1 本残す環の時間が、速さの揺れでどのくらい切り替わるかを、車の記録で数えて keep_ring.csv に書く（keepRingSwitches）。
 *
 * 20261213-D01: 調べ用（StudyTest。`gradlew test -Pstudy` のときだけ動く）
 */
@Category(StudyTest::class)
class PredictSampleTest {

    private fun root(): File? = listOf(File("sample"), File("../sample")).firstOrNull { it.isDirectory }

    private fun read(dir: File): List<Fix> = File(dir, "track.csv").inputStream().use { TrackCsv.parse(it) }.fixes

    /** 線を描いた点の、始まりの向きと画面の HDG の差 [°]（絶対値）を集める所。記録の名前 → 差 */
    private val hdgDiff = LinkedHashMap<String, MutableList<Double>>()

    /** 同じ差を、プリセットと GPS の速さの帯で分けたもの（例 car|5-20） */
    private val hdgDiffBands = java.util.TreeMap<String, MutableList<Double>>()

    /** GPS の速さ [km/h] の帯: 0-2 / 2-6 / 6-20 / 20-（6 km/h は自動車の方位を戻す速度） */
    private fun band(kmh: Float): String = when {
        kmh < 2f -> "0-2"
        kmh < 6f -> "2-6"
        kmh < 20f -> "6-20"
        else -> "20-"
    }

    /** 1 つの記録を REPLAY で流し、予測の線の点を書き出す。描いた点の数を返す */
    private fun dump(name: String, fixes: List<Fix>, mode: TravelMode, response: Int, out: File, display: DisplayMode = DisplayMode.ARC): Int {
        val rangeKm = if (mode == TravelMode.WALK) 0.1 else 1.0
        val nup = display == DisplayMode.NORTH_UP
        val s = NavSettings(displayMode = display).selectTravelMode(mode).editPreset {
            it.copy(predictLine = true, predictResponse = response, autoRange = false, initialRangeKm = rangeKm)
        }
        val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        var drawn = 0
        val diffs = if (response == 3 && !nup) hdgDiff.getOrPut("${mode.name.lowercase()}:$name") { mutableListOf() } else null
        val f = File(out, "${name}_${mode.name.lowercase()}${if (nup) "_nup" else ""}_r$response.csv")
        f.bufferedWriter().use { w ->
            w.write("time_ms,k,e,n\n")
            for (fix in fixes) {
                val st = e.onFix(fix, fix.timeMs)
                val p = st.predict ?: continue
                // ARC は 4 つ目の距離環（縮尺の 2 倍）、North Up は 3 つ目（1.5 倍。20261209-D03）
                assertEquals(rangeKm * 1000 * if (nup) 1.5 else 2.0, p.reachM, 1e-9)
                // 20261209-D02: 画面の HDG が HLD の間は描かない
                assertTrue(!st.heading.held)
                drawn++
                p.points.forEachIndexed { k, q -> w.write(String.format(Locale.US, "%d,%d,%.6f,%.6f\n", fix.timeMs, k, q.e, q.n)) }
                st.heading.deg?.let { h ->
                    val d = abs(PredictLine.angleDiff(p.headingDeg, h.toDouble()))
                    diffs?.add(d)
                    // 速さ（GPS の速さ）の帯ごとにも数える
                    if (diffs != null) hdgDiffBands.getOrPut("${mode.name.lowercase()}|${band((fix.speedMps ?: 0f) * 3.6f)}") { mutableListOf() }.add(d)
                }
            }
        }
        return drawn
    }

    /** 小さい順に並べた sorted の q の点（0〜1。間は線形に補う） */
    private fun quantile(sorted: List<Double>, q: Double): Double {
        if (sorted.isEmpty()) return Double.NaN
        val x = q * (sorted.size - 1)
        val i = x.toInt()
        val j = minOf(i + 1, sorted.lastIndex)
        return sorted[i] + (sorted[j] - sorted[i]) * (x - i)
    }

    /** 始まりの向きと HDG の差の集計（記録ごと・歩き全部・車）を書く */
    private fun writeHdgDiff(out: File) {
        val groups = LinkedHashMap<String, List<Double>>(hdgDiff)
        groups["walk:ALL"] = hdgDiff.filterKeys { it.startsWith("walk:") }.values.flatten()
        groups.putAll(hdgDiffBands)
        File(out, "hdg_diff.csv").bufferedWriter().use { w ->
            w.write("group,n,median,p95,max\n")
            for ((k, v) in groups) {
                val s = v.sorted()
                w.write(String.format(Locale.US, "%s,%d,%.3f,%.3f,%.3f\n", k, s.size, quantile(s, 0.5), quantile(s, 0.95), s.lastOrNull() ?: Double.NaN))
            }
        }
    }

    @Test
    fun dumpForTheStudyTool() {
        val r = root()
        assumeTrue("記録がないためスキップ", r != null)
        val walks = File(r, "walk").listFiles { f -> f.isDirectory && File(f, "track.csv").isFile }?.sortedBy { it.name }.orEmpty()
        val car = File(r, "session_20260814_075234").takeIf { File(it, "track.csv").isFile }
        assumeTrue("記録がないためスキップ", walks.isNotEmpty() || car != null)
        val out = File("build/predict_dump").apply { mkdirs() }
        // 歩きの記録は全部合わせて数える（ほとんど止まっている短い記録もあるので、記録ごとには数えない）
        var walkFixes = 0
        var walkDrawn = 0
        for (d in walks) {
            val fixes = read(d)
            walkFixes += fixes.size
            for (resp in listOf(3, 1, 5)) {
                val n = dump(d.name, fixes, TravelMode.WALK, resp, out)
                if (resp == 3) walkDrawn += n
            }
            dump(d.name, fixes, TravelMode.WALK, 3, out, DisplayMode.NORTH_UP)
        }
        assertTrue("歩き $walkDrawn / $walkFixes", walks.isEmpty() || walkDrawn > walkFixes / 3)
        car?.let { d ->
            val fixes = read(d)
            for (resp in listOf(3, 1, 5)) {
                val n = dump(d.name, fixes, TravelMode.CAR, resp, out)
                assertTrue("${d.name} r$resp: $n", n > fixes.size / 2)
            }
            dump(d.name, fixes, TravelMode.CAR, 3, out, DisplayMode.NORTH_UP)
        }
        writeHdgDiff(out)
    }

    /**
     * 20261209-D03: 画面に 1 本残す環の時間の切り替わり。車の記録（D05）を自動車の初期値（予測の距離環 ON・係数 0.6・ETA の平均 10 秒）で流し、
     * 縮尺ごとに、1 本残す環が出ている時間と、時間（分）が切り替わった回数を数える（ヒステリシス（幅 10%・上げる前に 10 秒待つ）と、なしの比べ）。
     * 収まる半径は ARC の基準の距離環（縮尺。画面の大きさによらない）。設定した環が画面にあるかは見ない（どの縮尺でも数える）
     */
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
                    if (k == 1) assertTrue("$mode $rangeKm", pr.keep!!.radiusM <= limitM + 1e-6)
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
