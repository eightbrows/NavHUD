package io.github.eightbrows.navhud.core

import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TravelMode
import io.github.eightbrows.navhud.core.nav.editReach
import io.github.eightbrows.navhud.core.nav.selectTravelMode
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.util.Locale

/**
 * 20261208-D01: 予測の線を、歩きの記録と車の記録（sample。git 管理外なので、なければスキップ）の REPLAY で計算する。
 * 点を app/build/predict_dump/ に書き出す（自機からの東・北 [m] だけ。位置・座標は書かない）。
 * tools/smooth_study.py --app-dump で同じ記録から作った点と比べる（レポート 20261208-D01）。
 */
class PredictSampleTest {

    private fun root(): File? = listOf(File("sample"), File("../sample")).firstOrNull { it.isDirectory }

    private fun read(dir: File): List<Fix> = File(dir, "track.csv").inputStream().use { TrackCsv.parse(it) }.fixes

    /** 1 つの記録を REPLAY で流し、予測の線の点を書き出す。描いた点の数を返す */
    private fun dump(name: String, fixes: List<Fix>, mode: TravelMode, response: Int, out: File): Int {
        val s = NavSettings().selectTravelMode(mode).editReach { it.copy(predictLine = true, predictResponse = response) }
        val e = NavEngine(s, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        var drawn = 0
        val f = File(out, "${name}_${mode.name.lowercase()}_r$response.csv")
        f.bufferedWriter().use { w ->
            w.write("time_ms,k,e,n\n")
            for (fix in fixes) {
                val p = e.onFix(fix, fix.timeMs).predict ?: continue
                drawn++
                p.points.forEachIndexed { k, q -> w.write(String.format(Locale.US, "%d,%d,%.6f,%.6f\n", fix.timeMs, k, q.e, q.n)) }
            }
        }
        return drawn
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
    }
}
