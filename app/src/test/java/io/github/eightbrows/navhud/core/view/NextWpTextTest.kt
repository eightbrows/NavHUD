package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavSettings
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.OwnshipPosition
import io.github.eightbrows.navhud.core.nav.PanView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 次の WP の文字（距離・名前・方位）は、どんな場面でも消えない（§6.1）。
 * 画面内の WP の文字か、画面外の矢印の文字のどちらかが必ずあり、文字の塊は見える範囲（数値の下・WP ボタン列の上・操作列の外）に入る。
 * 重ねた表示はエミュレータの寸法に近い形（720×900、上 211、右の操作列 102、下 120）。
 */
class NextWpTextTest {

    private val rect = HudRect(0f, 0f, 720f, 900f)
    private val m = HudMetrics()
    private val sideTop = 330f
    private val sideBottom = 530f
    private val stripTop = 780f
    private val reserved = HudInsets(top = 211f, right = 102f, bottom = 120f, rightSpan = sideTop..sideBottom)
    private val numberBands = listOf(50f..211f)
    private val buttonBoxes = listOf(
        HudRect(0f, 0f, 720f, 50f),
        HudRect(618f, sideTop, 720f, sideBottom),
        HudRect(0f, stripTop, 720f, stripTop + 60f),
    )

    /** 文字を出してよい範囲: 数値の下（211）から WP ボタン列の上（780）まで、画面の左右の中。操作列の所は除く */
    private fun visible(b: HudSceneBuilder.Box): Boolean {
        val inside = b.c.x - b.hw >= rect.left - 0.5f && b.c.x + b.hw <= rect.right + 0.5f &&
            b.c.y - b.hh >= 211f - 0.5f && b.c.y + b.hh <= stripTop + 0.5f
        val underSide = b.c.x + b.hw > 618f + 0.5f && b.c.y + b.hh > sideTop && b.c.y - b.hh < sideBottom
        return inside && !underSide
    }

    private fun state(wps: List<Waypoint>, next: Int, mode: DisplayMode = DisplayMode.ARC, pan: PanView? = null, position: OwnshipPosition = OwnshipPosition.STANDARD) =
        NavState(
            nowMs = 0,
            fix = Fix(timeMs = 0, lat = TestGeo.LAT0, lon = TestGeo.LON0),
            noFix = false,
            heading = Heading(0f, HeadingSrc.GPS),
            waypoints = wps,
            nextWpIndex = next,
            settings = NavSettings(displayMode = mode, ownshipPosition = position),
            rangeM = 2_000.0,
            pan = pan,
        )

    private fun wp(name: String, northM: Double, eastM: Double) = Waypoint(name, TestGeo.lat(northM), TestGeo.lon(eastM))

    /** 次の WP の文字の塊（画面内の文字か矢印の文字）。なければ null */
    private fun nextText(s: NavState): HudSceneBuilder.Box? {
        val scene = HudSceneBuilder.build(s, rect, m, reserved, numberBands, buttonBoxes)
        val mark = scene.wpMarks.firstOrNull { it.ink == Ink.ACTIVE }
        mark?.nameAt?.let { return HudSceneBuilder.wpTextBox(mark.lines, it, m) }
        return scene.arrows.firstOrNull()?.let { HudSceneBuilder.arrowTextBox(it.lines, it.textAt, m) }
    }

    private fun assertShown(what: String, s: NavState) {
        val b = nextText(s)
        assertTrue("$what: 文字がない", b != null)
        assertTrue("$what: 見える範囲の外 $b", visible(b!!))
    }

    @Test
    fun underTheWpStrip() {
        // ARC 標準: 自機 (360, 756)。真後ろ・少し右後ろ 300m（WP ボタン列の下、見えている扱いの所）
        assertShown("真後ろ 300m", state(listOf(wp("峠の入口", -300.0, 0.0)), 0))
        assertShown("右後ろ 300m", state(listOf(wp("峠の入口", -300.0, 200.0)), 0))
    }

    @Test
    fun rightNextToTheOwnship() {
        // 自機のすぐ後ろ 10m・すぐ前 5m: 文字の上も下も自機の記号にかかる
        assertShown("後ろ 10m", state(listOf(wp("峠の入口", -10.0, 0.0)), 0))
        assertShown("前 5m", state(listOf(wp("峠の入口", 5.0, 0.0)), 0))
    }

    @Test
    fun justBelowTheNumbers() {
        // 数値の下端（211）のすぐ下: 文字を上に置くと数値にかかる
        assertShown("北 2900m", state(listOf(wp("ダム", 2_900.0, 0.0)), 0))
    }

    @Test
    fun besideTheSideColumn() {
        // 操作列（x 618〜）のすぐ左
        assertShown("右前", state(listOf(wp("展望台", 1_450.0, 1_330.0)), 0))
    }

    @Test
    fun nearTheLeftEdge() {
        // 画面の左端の近く（文字を印の真上に置くと左にはみ出す）
        assertShown("左前", state(listOf(wp("旧道（通行止め）", 1_000.0, -1_950.0)), 0))
    }

    @Test
    fun everywhereAroundInEveryMode() {
        // 自機のまわり 0〜14km を 15° ごと・いろいろな距離で。ARC（標準・高め・さらに高め）・North Up・PAN
        val distances = listOf(5.0, 20.0, 60.0, 150.0, 300.0, 600.0, 1_000.0, 1_500.0, 2_000.0, 2_500.0, 3_000.0, 4_000.0, 6_000.0, 14_000.0)
        val pan = PanView(TestGeo.lat(1_500.0), TestGeo.LON0, 0.0)
        val cases = listOf(
            "ARC 標準" to { w: Waypoint -> state(listOf(w), 0) },
            "ARC 高め" to { w: Waypoint -> state(listOf(w), 0, position = OwnshipPosition.HIGH) },
            "ARC さらに高め" to { w: Waypoint -> state(listOf(w), 0, position = OwnshipPosition.HIGHER) },
            "North Up" to { w: Waypoint -> state(listOf(w), 0, mode = DisplayMode.NORTH_UP) },
            "PAN" to { w: Waypoint -> state(listOf(w), 0, pan = pan) },
        )
        val failures = mutableListOf<String>()
        for ((name, make) in cases) for (d in distances) for (deg in 0 until 360 step 15) {
            val r = Math.toRadians(deg.toDouble())
            val w = wp("道の駅", d * kotlin.math.cos(r), d * kotlin.math.sin(r))
            val b = nextText(make(w))
            if (b == null) failures += "$name ${d}m ${deg}°: なし" else if (!visible(b)) failures += "$name ${d}m ${deg}°: 外 $b"
        }
        assertTrue("${failures.size} 件\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
    }

    // ---- 次の WP の ETA の分（20261209-D04）: 文字の塊のいちばん上の行 ----

    private fun withEta(s: NavState, etaMs: Long?) = s.copy(etaMs = etaMs)

    private fun nextLines(s: NavState, format: String = "%d min"): List<String> {
        val scene = HudSceneBuilder.build(s, rect, m, reserved, numberBands, buttonBoxes, wpMinutesFormat = format)
        return scene.wpMarks.firstOrNull { it.next }?.takeIf { it.nameAt != null }?.lines ?: scene.arrows.single().lines
    }

    @Test
    fun etaMinutesIsTheTopLine() {
        val near = state(listOf(wp("東", 0.0, 800.0)), 0)
        // 16 分 20 秒 → 16 分（四捨五入。画面の ETA と同じ値）
        assertEquals(listOf("16 min", "800 m", "東", "090°"), nextLines(withEta(near, 16 * 60_000L + 20_000L)))
        // 16 分 31 秒 → 17 分（ちょうど 30 秒は偶数の方へ。D03 の次の WP の環の文字と同じ計算）
        assertEquals("17 min", nextLines(withEta(near, 16 * 60_000L + 31_000L)).first())
        // 60 分を超えても分のまま
        assertEquals("75 min", nextLines(withEta(near, 75 * 60_000L)).first())
        // 日本語の形
        assertEquals("16分", nextLines(withEta(near, 16 * 60_000L), "%1\$d分").first())
        // ETA が過ぎている（遅れ）: 0 分より小さくしない
        assertEquals("0 min", nextLines(withEta(near, -5 * 60_000L)).first())
        // 画面の外（矢印の文字）でも同じ
        val far = state(listOf(wp("ダム", -6_000.0, -6_000.0)), 0)
        assertEquals("16 min", nextLines(withEta(far, 16 * 60_000L)).first())
    }

    @Test
    fun noEtaKeepsAnEmptyTopLine() {
        // ETA が出ていないときは空の行（ほかの行が ETA の出る / 出ないで動かない）
        val near = state(listOf(wp("東", 0.0, 800.0)), 0)
        assertEquals(listOf("", "800 m", "東", "090°"), nextLines(near))
        val with = HudSceneBuilder.build(withEta(near, 16 * 60_000L), rect, m, reserved, numberBands, buttonBoxes).wpMarks.single()
        val without = HudSceneBuilder.build(near, rect, m, reserved, numberBands, buttonBoxes).wpMarks.single()
        assertEquals(with.nameAt, without.nameAt)
        // 位置がないとき（名前だけ・分の行も作らない）は NoFixWaypointsTest
    }

    @Test
    fun etaMinutesLineStaysVisible() {
        // 分の行が増えても、文字の塊は上部バー・数値・WP ボタン列・操作列にかからない（ARC / North Up、自機の位置 2 つ、16 方位 × 4 距離）
        for (mode in DisplayMode.entries) for (pos in OwnshipPosition.entries) for (k in 0 until 16) for (d in listOf(300.0, 900.0, 1_800.0, 8_000.0)) {
            val a = Math.toRadians(k * 22.5)
            val s = withEta(state(listOf(wp("峠の入口", d * kotlin.math.cos(a), d * kotlin.math.sin(a))), 0, mode, position = pos), 125 * 60_000L)
            assertEquals("125 min", nextLines(s).first())
            assertShown("$mode $pos ${k * 22.5}° ${d}m", s)
        }
    }

    /**
     * 20261209-D06: いちばん上の行の残り時間は日本語・英語とも「16 min」。上限は 999 分（それより長くても「999 min」。「+」は付けない）
     */
    @Test
    fun minutesAreCappedAt999() {
        assertEquals(999, io.github.eightbrows.navhud.core.Tuning.WP_ETA_MINUTES_MAX)
        assertEquals(16, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(16 * 60_000L, 0))
        assertEquals(999, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(999 * 60_000L, 0))
        assertEquals(999, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(1_000 * 60_000L, 0))
        assertEquals(999, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(5_000 * 60_000L, 0))
        assertEquals(0, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(-60_000L, 0))
        assertEquals(null, io.github.eightbrows.navhud.core.nav.EtaMinutes.label(null, 0))
        // 前の分（予測の距離環の次の WP の環に使う）は止めない
        assertEquals(1_000, io.github.eightbrows.navhud.core.nav.EtaMinutes.of(1_000 * 60_000L, 0))
        // 文字の塊のいちばん上の行（画面は日本語・英語とも「%1${'$'}d min」）
        for ((etaMin, text) in listOf(16L to "16 min", 999L to "999 min", 1_500L to "999 min")) {
            val st = state(listOf(wp("A", 500.0, 0.0)), 0).copy(etaMs = etaMin * 60_000L)
            val scene = HudSceneBuilder.build(st, rect, m, reserved, numberBands, buttonBoxes, wpMinutesFormat = "%1${'$'}d min")
            val lines = scene.wpMarks.firstOrNull { it.ink == Ink.ACTIVE }?.lines ?: scene.arrows.first().lines
            assertEquals(text, lines.first())
        }
    }
}
