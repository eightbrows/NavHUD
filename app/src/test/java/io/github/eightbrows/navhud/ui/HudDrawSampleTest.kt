package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.StudyTest
import io.github.eightbrows.navhud.core.WP_PROFILE
import io.github.eightbrows.navhud.core.io.BaseMapFile
import io.github.eightbrows.navhud.core.io.TrackCsv
import io.github.eightbrows.navhud.core.io.WaypointCsv
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudScene
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import io.github.eightbrows.navhud.core.view.HudSceneCache
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.RebuildCounts
import io.github.eightbrows.navhud.core.view.ShownKeys
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.security.MessageDigest
import java.time.ZoneId

/**
 * 調べ用: 記録を流して、NavState・HudScene・HUD に描いたもの（HudDrawRecorder の書き出し）を、25 点ごとにハッシュで書き出す
 * （app/build/hud_draw_dump/<言語>/）。前の版の木で同じテストを動かして、ファイルを比べる（描くものが変わっていないことの確かめ）。
 * 組: 記録（車 1・sample/walk の全部）× プリセット 3 × ARC / North Up × 追加の表示（予測の距離環・予測の線・高度の表示）なし / あり。
 * 流し方: 計算に画面の大きさを渡さない（自動縮尺は距離だけで決まる。フォルダは <言語>）・REPLAY と LIVE の画面の大きさを渡す
 * （自動縮尺は画面に投影して決まる。フォルダは <言語>_replay・<言語>_live。日本語だけ）。
 * 言語: 日本語は全部の組、英語は追加の表示ありの組だけ（違うのは予測の距離環の文字だけなので）。
 * 背景地図と軌跡は覚え（HudSceneCache・HudDrawCache）を通す: 点を受け取った直後の画面を作って描いてから、0.5 秒あとの画面を作る
 * （2 つ目は覚えと、前に作った道筋を使う）。
 * 1 行: 点の番号・NavState・HudScene・描いたもの（予測の色の文字を除く）のハッシュ、描いた数、予測の色の文字（文字と位置）、
 * 縮尺 [m]・画面に 1 本残す環の分（前の版と違う行の理由を見分けるため）
 */
@Category(StudyTest::class)
class HudDrawSampleTest {
    private fun sha(s: String) = hex(MessageDigest.getInstance("SHA-1").digest(s.toByteArray()))
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** HudScene の文字の形のうち、版で書き方だけが変わる所をそろえる（予測の距離環の文字そのもの） */
    private fun sceneText(s: HudScene) = s.toString().replace(Regex(", text=[^,)]*"), "")

    /**
     * NavState の文字（設定は入力なので除く。設定の読み書きは SettingsCodecDumpTest で比べる。
     * 到達の理由の中の、後方へのシークのための覚え（ReachInfo.replay）も除く。画面に出ず、それがない前の版と比べるため）
     */
    private fun stateText(s: NavState) = s.toString().replace(s.settings.toString(), "settings").replace(Regex(", replay=(null|ReplayReach\\([^)]*\\))"), "")

    private class Lang(val name: String, val ring: String, val keep: String)

    private val ja = Lang("ja", "%1\$d分", "約%1\$d分")
    private val en = Lang("en", "%1\$d min", "≈%1\$d min")

    /** 流し方。viewport: 計算に画面の大きさを渡すか */
    private class Run(val dir: String, val lang: Lang, val insets: HudInsets, val viewport: Boolean)

    private val runs = listOf(
        Run("ja", ja, MeasuredScreen.REPLAY, false),
        Run("en", en, MeasuredScreen.REPLAY, false),
        Run("ja_replay", ja, MeasuredScreen.REPLAY, true),
        Run("ja_live", ja, MeasuredScreen.LIVE, true),
    )

    private fun scene(t: NavState, m: HudMetrics, map: io.github.eightbrows.navhud.core.io.BaseMap, lang: Lang, insets: HudInsets, cache: HudSceneCache): HudScene =
        HudSceneBuilder.build(t, MeasuredScreen.RECT, m, insets, listOf(MeasuredScreen.NUMBER_BAND), baseMap = map, cache = cache, ringMinutesFormat = lang.ring, keepRingFormat = lang.keep)

    @Test
    fun dumpDrawing() {
        val root = listOf(File("sample"), File("../sample")).firstOrNull { it.isDirectory }
        assumeTrue("記録がないためスキップ", root != null)
        val out = File("build/hud_draw_dump").apply { deleteRecursively(); mkdirs() }
        val map = BaseMapFile.decode(File("src/main/assets/basemap.bin").readBytes())
        val density = MeasuredScreen.DENSITY
        val m = HudMetrics().scaled(density)
        val tracks = (listOf(File(root, "session_20260814_075234/track.csv")) +
            (File(root, "walk").listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.map { File(it, "track.csv") } ?: emptyList()))
            .filter { it.exists() }
        val profileWps = WaypointCsv.parse(WP_PROFILE).waypoints
        val predictHex = HudColors.Predict.value.toString(16)
        val summary = StringBuilder()
        // 書き出した点のうち、tick で NavState を出さなかった・HUD を描き直さなかった数と、全部の数
        val kept = IntArray(3)
        for (run in runs) {
            val lang = run.lang
            val dir = File(out, run.dir).apply { mkdirs() }
            for (tf in tracks) {
                val fixes = tf.inputStream().use { TrackCsv.parse(it) }.fixes
                val wps: List<Waypoint> = if (tf.path.contains("walk")) {
                    (1..4).map { k -> fixes[fixes.size * k / 5].let { f -> profileWps[0].copy(lat = f.lat, lon = f.lon, name = "W$k") } }
                } else profileWps
                for (mode in listOf(TravelMode.CAR, TravelMode.WALK, TravelMode.AIR)) for (d in DisplayMode.entries) for (x in 0..1) {
                    if (lang.name == "en" && x == 0) continue
                    var s = NavSettings(displayMode = d).selectTravelMode(mode)
                    if (x == 1) s = s.editPreset { it.copy(predictRings = true, altTape = it.altTape.copy(on = true)) }
                    val e = NavEngine(s, ZoneId.of("Asia/Tokyo"))
                    e.setWaypoints(wps)
                    if (run.viewport) e.setViewport(HudViewport(MeasuredScreen.RECT, m, run.insets))
                    // 背景地図と軌跡の覚え: 点を受け取った直後の画面を先に作り、0.5 秒あとの画面はその覚えを使う（同じ位置）
                    val cache = HudSceneCache()
                    val drawCache = HudDrawCache()
                    RebuildCounts.take()
                    val sb = StringBuilder()
                    var total = 0
                    val texts = ArrayList<Int>()
                    fixes.forEachIndexed { i, f ->
                        val st = e.onFix(f, f.timeMs)
                        val t = e.onTick(f.timeMs + 500)
                        if (i % 25 == 0) {
                            // 先の画面も描いておく（0.5 秒あとの画面は、前に作った道筋を使う）
                            val stScene = scene(st, m, map, lang, run.insets, cache)
                            HudDrawRecorder(density) {}.drawHud(stScene, density, 1f, 11f, 11f, 50, drawCache)
                            val sc = scene(t, m, map, lang, run.insets, cache)
                            // 0.5 秒あとの tick は、画面に出る値が同じなら出さず（NavCore.publishTick）、HUD に使う値が同じなら
                            // 前の HudScene のまま描き直さない（HudCanvas）。そのときに画面に残る HUD が、毎回出して描き直したもの（sc）と同じ
                            val shown = if (ShownKeys.screen(t) == ShownKeys.screen(st)) st.also { kept[0]++ } else t
                            val shownScene = if (ShownKeys.hud(shown) == ShownKeys.hud(st)) stScene.also { kept[1]++ } else sc
                            assertEquals("${tf.parentFile?.name} $mode $d $x $i", sceneText(sc), sceneText(shownScene))
                            kept[2]++
                            val md = MessageDigest.getInstance("SHA-1")
                            val ring = StringBuilder()
                            val rec = HudDrawRecorder(density) { op ->
                                if (op.startsWith("TEXT") && op.contains("style=$predictHex ")) ring.append(op.substringAfter("TEXT ").substringBefore(" sp=")).append('@').append(op.split(' ').let { p -> p[p.size - 4] + "," + p[p.size - 3] }).append(' ')
                                else md.update((op + "\n").toByteArray())
                            }
                            rec.drawHud(sc, density, t.settings.buttonOpacityPct / 100f, HudSceneBuilder.ringSp(t.settings), HudSceneBuilder.predictSp(t.settings), t.settings.altFillPct, drawCache)
                            total += rec.count
                            texts += rec.measured.size
                            sb.append(i).append('\t').append(sha(stateText(st))).append('\t').append(sha(stateText(t))).append('\t').append(sha(sceneText(sc)))
                                .append('\t').append(hex(md.digest())).append('\t').append(rec.count).append('\t').append(ring.toString().trim())
                                .append('\t').append(t.rangeM).append('\t').append(t.predictRings?.keep?.minutes).append('\n')
                        }
                    }
                    val name = "${requireNotNull(tf.parentFile) { "記録のフォルダがない: $tf" }.name}_${mode}_${d}_$x"
                    File(dir, "$name.txt").writeText(sb.toString())
                    summary.append(run.dir).append('\t').append(name).append('\t').append(sb.lines().count { it.isNotEmpty() }).append('\t').append(total).append('\t')
                        // 前の版と同じ形で書く（NavState を出した回数・描いた回数は、ここでは数えない）
                        .append(RebuildCounts.take().let { "Counts(scene=${it.scene}, map=${it.map}, trails=${it.trails}, screen=${it.screen})" })
                        .append("\ttexts max=").append(texts.maxOrNull()).append(" median=").append(texts.sorted().getOrNull(texts.size / 2)).append('\n')
                }
            }
        }
        File(out, "summary.txt").writeText(summary.toString())
        println("書き出した点 ${kept[2]}: tick で NavState を出さない ${kept[0]}・HUD を描き直さない ${kept[1]}")
    }
}
