package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.PredictLine
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.nav.editReach
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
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
 */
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
    private fun dump(name: String, fixes: List<Fix>, mode: TravelMode, response: Int, out: File): Int {
        val rangeKm = if (mode == TravelMode.WALK) 0.1 else 1.0
        val s = NavSettings().selectTravelMode(mode).editReach {
            it.copy(predictLine = true, predictResponse = response, autoRange = false, initialRangeKm = rangeKm)
        }
        val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        var drawn = 0
        val diffs = if (response == 3) hdgDiff.getOrPut("${mode.name.lowercase()}:$name") { mutableListOf() } else null
        val f = File(out, "${name}_${mode.name.lowercase()}_r$response.csv")
        f.bufferedWriter().use { w ->
            w.write("time_ms,k,e,n\n")
            for (fix in fixes) {
                val st = e.onFix(fix, fix.timeMs)
                val p = st.predict ?: continue
                assertEquals(rangeKm * 1000 * 2, p.reachM, 1e-9)
                // 20261209-D02: 画面の HDG が HLD の間は描かない
                assertTrue(!st.heading.held)
                drawn++
                p.points.forEachIndexed { k, q -> w.write(String.format(Locale.US, "%d,%d,%.6f,%.6f\n", fix.timeMs, k, q.e, q.n)) }
                st.heading.deg?.let { h ->
                    val d = abs(PredictLine.angleDiff(p.headingDeg, h.toDouble()))
                    diffs?.add(d)
                    // 速さ（GPS の速さ）の帯ごとにも数える
                    if (response == 3) hdgDiffBands.getOrPut("${mode.name.lowercase()}|${band((fix.speedMps ?: 0f) * 3.6f)}") { mutableListOf() }.add(d)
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
        }
        assertTrue("歩き $walkDrawn / $walkFixes", walks.isEmpty() || walkDrawn > walkFixes / 3)
        car?.let { d ->
            val fixes = read(d)
            for (resp in listOf(3, 1, 5)) {
                val n = dump(d.name, fixes, TravelMode.CAR, resp, out)
                assertTrue("${d.name} r$resp: $n", n > fixes.size / 2)
            }
        }
        writeHdgDiff(out)
    }
}
