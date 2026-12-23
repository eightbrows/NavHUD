package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.EarlierScreen
import io.github.eightbrows.navhud.core.MeasuredScreen
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.TestSettings
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.nav.RangeAuto
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.desired
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.OwnshipPosition
import io.github.eightbrows.navhud.core.settings.editPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * AUTO 縮尺: 次の WP を画面に投影して、判定の枠（HudSceneBuilder.autoFrame）に余白付きで収まる最小の段。
 * 枠: 上は数値の下端、左右・下は描画の枠（画面）の端。左の列と右の操作列の裏も使う。
 * 寸法はエミュレータで測った値（密度 1.7）: 描画の枠 720×1239 px、上（上部バー・数値）211 px、右の操作列 102 px、
 * 下（WP 列 40dp・プロファイル 小 56dp・再生の帯 36dp・ナビゲーションバー）LIVE 204 px / REPLAY 265 px。
 * 操作列（＋ / RNG / −、306 px）は回避枠の縦中央: LIVE y 470..776、REPLAY y 439.5..745.5。
 */
class HudViewportTest {

    private val k = EarlierScreen.DENSITY
    private val m = HudMetrics().scaled(k)
    private val rect = EarlierScreen.RECT
    private val viewport = HudViewport(rect, m, EarlierScreen.LIVE)
    private val replayViewport = HudViewport(rect, m, EarlierScreen.REPLAY)
    private val stepsM = RangeAuto.ALL_STEPS_KM.map { it * 1000 }
    // 寸法は自機の位置「標準」（24dp）で測った値（既定は「高め」）
    private val arc = NavSettings(displayMode = DisplayMode.ARC, ownshipPosition = OwnshipPosition.STANDARD)
    private val arcHigh = arc.copy(ownshipPosition = OwnshipPosition.HIGH)
    private val northUp = NavSettings(displayMode = DisplayMode.NORTH_UP, ownshipPosition = OwnshipPosition.STANDARD)

    // 余白は 22 dp = 37.4 px。収まる範囲: x 37.4..682.6、y 248.4..1201.6（操作列の高さの範囲でも同じ）
    // ARC（標準）: 自機は画面の横中央、WP 列の上端から 24dp。LIVE (360, 994.2)、REPLAY (360, 933.2)。1 m = 360 / 縮尺 px
    private fun auto(target: EN, headingDeg: Double?, s: NavSettings, vp: HudViewport = viewport): Double =
        RangeAuto.desired(stepsM) { vp.fits(it, target, headingDeg, s) }!!

    /** 自機から見て、機首方位から右回りに relDeg の向き・distM 先の点（機首 000 なので北が前）。 */
    private fun at(relDeg: Double, distM: Double) =
        Math.toRadians(relDeg).let { EN(distM * Math.sin(it), distM * Math.cos(it)) }

    @Test
    fun arcAhead() {
        // 前方 2km: 上まで 745.8 px（LIVE）→ 1km の段（720 px）に収まる。REPLAY は 684.8 px → 2km
        assertEquals(1_000.0, auto(EN(0.0, 2_000.0), 0.0, arc), 0.0)
        assertEquals(2_000.0, auto(EN(0.0, 2_000.0), 0.0, arc, replayViewport), 0.0)
        assertEquals(5_000.0, RangeAuto.desired(stepsM, 2_000.0, null)!!, 0.0)
        // 機首方位で回る: 東を向いて東 2km も前方
        assertEquals(1_000.0, auto(EN(2_000.0, 0.0), 90.0, arc), 0.0)
    }

    @Test
    fun arcBehindUsesTheSpaceUnderTheBottomOverlays() {
        // 真後ろ 1km: 下は描画の枠の下端まで使う。自機の下に 207.4 px（LIVE）/ 268.4 px（REPLAY）→ 2km（180 px）
        assertEquals(2_000.0, auto(EN(0.0, -1_000.0), 0.0, arc), 0.0)
        assertEquals(2_000.0, auto(EN(0.0, -1_000.0), 0.0, arc, replayViewport), 0.0)
        // 自機の位置「高め」（84dp）なら自機の下は 309.4 px / 370.4 px で、1km の段（360 px）は REPLAY だけ入る
        assertEquals(2_000.0, auto(EN(0.0, -1_000.0), 0.0, arcHigh), 0.0)
        assertEquals(1_000.0, auto(EN(0.0, -1_000.0), 0.0, arcHigh, replayViewport), 0.0)
    }

    @Test
    fun arcRightBehind() {
        // 右後ろ（右回り 126°）4.19km: 5km の段で (604.1, 1171.5)（LIVE）/ (604.1, 1110.5)（REPLAY）。
        // 右は画面の右端まで使える → 5km
        assertEquals(5_000.0, auto(at(126.0, 4_190.0), 0.0, arc), 0.0)
        assertEquals(5_000.0, auto(at(126.0, 4_190.0), 0.0, arc, replayViewport), 0.0)
        // ほぼ真後ろ（右回り 166°、REPLAY 0:01 の展望台）4.19km: 5km の段では自機の 292.7 px 下で、下の余裕
        // （207.4 / 268.4 px）に入らない → 10km
        assertEquals(10_000.0, auto(at(166.0, 4_190.0), 0.0, arc), 0.0)
        assertEquals(10_000.0, auto(at(166.0, 4_190.0), 0.0, arc, replayViewport), 0.0)
        // 「高め」なら自機の下は 309.4 px（LIVE）/ 370.4 px（REPLAY）→ どちらも 5km
        assertEquals(5_000.0, auto(at(166.0, 4_190.0), 0.0, arcHigh), 0.0)
        assertEquals(5_000.0, auto(at(166.0, 4_190.0), 0.0, arcHigh, replayViewport), 0.0)
    }

    @Test
    fun arcSideIsBelowTheColumn() {
        // 真横 800m: 左右とも 322.6 px → 1km（288 px）
        assertEquals(1_000.0, auto(EN(800.0, 0.0), 0.0, arc), 0.0)
        assertEquals(1_000.0, auto(EN(-800.0, 0.0), 0.0, arc), 0.0)
        assertEquals(1_000.0, auto(EN(800.0, 0.0), 0.0, arc, replayViewport), 0.0)
    }

    @Test
    fun arcRightAheadUsesTheSpaceBehindTheSideColumn() {
        // 右前方（右回り 30°）1.1km: 1km の段で (558, 651) … 操作列の裏でも収まる
        assertEquals(1_000.0, auto(at(30.0, 1_100.0), 0.0, arc), 0.0)
        // 操作列がないときと同じ
        val noColumn = viewport.copy(reserved = HudInsets(top = 211f, bottom = 204f))
        assertEquals(1_000.0, auto(at(30.0, 1_100.0), 0.0, arc, noColumn), 0.0)
    }

    @Test
    fun northUpUsesTheSameFunction() {
        // North Up: 中心は (画面の横中央 360, 回避枠の縦中央 623)。方位サークルの半径 = min(360, 412) − 8dp = 346.4 px
        // 北 3km: 上まで 374.6 px → 2km の段（519.6 px）は入らず 5km
        assertEquals(5_000.0, auto(EN(0.0, 3_000.0), 0.0, northUp), 0.0)
        // 南 1km: 下まで 578.6 px → 1km（346.4 px）。500m の段（692.8 px）は入らない
        assertEquals(1_000.0, auto(EN(0.0, -1_000.0), 0.0, northUp), 0.0)
        assertEquals(1_000.0, auto(EN(0.0, -1_000.0), 123.0, northUp), 0.0)
        // 東 1km・西 1km: 左右とも 322.6 px（操作列の裏も使う）→ 2km の段（173.2 px）。1km の段（346.4 px）は入らない
        assertEquals(2_000.0, auto(EN(1_000.0, 0.0), 0.0, northUp), 0.0)
        assertEquals(2_000.0, auto(EN(-1_000.0, 0.0), 0.0, northUp), 0.0)
        // REPLAY（中心 592.5、半径は同じ 346.4 px）も同じ段
        assertEquals(5_000.0, auto(EN(0.0, 3_000.0), 0.0, northUp, replayViewport), 0.0)
        assertEquals(1_000.0, auto(EN(0.0, -1_000.0), 0.0, northUp, replayViewport), 0.0)
        assertEquals(2_000.0, auto(EN(1_000.0, 0.0), 0.0, northUp, replayViewport), 0.0)
    }

    @Test
    fun spreadPutsTheTargetFarther() {
        // 前方 1.9km は 1km の段で上へ 684 px（収まる範囲は 745.8 px）。1.25 倍遠く（855 px）にすると収まらない
        assertTrue(viewport.fits(1_000.0, EN(0.0, 1_900.0), 0.0, arc))
        assertFalse(viewport.fits(1_000.0, EN(0.0, 1_900.0), 0.0, arc, spread = 1.25))
        assertTrue(viewport.fits(2_000.0, EN(0.0, 1_900.0), 0.0, arc, spread = 1.25))
    }

    @Test
    fun separationOfVisibleNeighbours() {
        // 最小の間隔は 40dp = 68 px。前方 300m と 400m（100m 離れた2つ）
        val pair = listOf(EN(0.0, 300.0), EN(0.0, 400.0))
        // 1km の段: 36 px → 近すぎる。500m の段: 72 px → 区別できる。200m の段: 180 px
        assertFalse(viewport.separated(1_000.0, pair, 0.0, arc))
        assertTrue(viewport.separated(500.0, pair, 0.0, arc))
        assertTrue(viewport.separated(200.0, pair, 0.0, arc))
        // 描画の枠の外にある2つは数えない（前方 3km と 3.05km は 1km の段で上へ 1080 px、画面の外）
        assertTrue(viewport.separated(1_000.0, listOf(EN(0.0, 3_000.0), EN(0.0, 3_050.0)), 0.0, arc))
        // 1つ目が見えていて（上へ 986 px、y = 8）、2つ目が画面の外（y = −14）でも数えない
        assertTrue(viewport.separated(1_000.0, listOf(EN(0.0, 2_740.0), EN(0.0, 2_800.0)), 0.0, arc))
    }

    /** 前の既定の AUTO（詳細の限度 100m・広域の限度 1km の段）で、自機から見た東 m・北 m の WP（順に）を置いて t 秒まで1秒ごとに進める。 */
    private fun autoRange(seconds: Int, vararg wps: EN, initialKm: Double = 1.0): Double {
        val lat0 = TestGeo.LAT0
        val lon0 = TestGeo.LON0
        val e = NavEngine(TestSettings.BEFORE_D03.editPreset { it.copy(initialRangeKm = initialKm) }, sourceKind = SourceKind.LIVE)
        e.setViewport(viewport)
        e.setWaypoints(wps.mapIndexed { i, p -> Waypoint("W$i", TestGeo.lat(p.n), TestGeo.lon(p.e)) })
        var r = e.onFix(Fix(timeMs = 0, lat = lat0, lon = lon0), 0).rangeM
        for (t in 1..seconds) r = e.onTick(t * 1_000L).rangeM
        return r
    }

    @Test
    fun autoRulesWithTheEarlierScreen() {
        // 遠い次の WP（ほぼ真後ろ 4.19km）: 広域の限度の 1km の段（R1 500m）で止まり、矢印で示す
        assertEquals(1_000.0, autoRange(30, at(166.0, 4_190.0)), 0.0)
        assertEquals(1_000.0, autoRange(30, at(166.0, 4_190.0), initialKm = 0.1), 0.0)
        // 前方 1.9km: 1km の段に収まる。500m の段には収まらないので 1km の段のまま
        assertEquals(1_000.0, autoRange(30, EN(0.0, 1_900.0)), 0.0)
        // 前方 140m: 1段ずつ、それぞれ 5 秒待って詳細にする（5 秒で 500m、11 秒で 200m の段）。100m の段へは、
        // 次の WP が 1.3 × 200m の段の R1（100m）= 130m 以内になるまで詳細にしない
        assertEquals(500.0, autoRange(5, EN(0.0, 140.0)), 0.0)
        assertEquals(200.0, autoRange(16, EN(0.0, 140.0)), 0.0)
        assertEquals(200.0, autoRange(60, EN(0.0, 140.0)), 0.0)
        // 前方 120m（130m 以内）: 200m の段からさらに 5 秒で 100m の段
        assertEquals(200.0, autoRange(16, EN(0.0, 120.0)), 0.0)
        assertEquals(100.0, autoRange(60, EN(0.0, 120.0)), 0.0)
        // 近い2つ（前方 300m と、その 100m 先）: 1km の段では 36 px で近すぎるので、すぐ 500m の段（72 px）
        assertEquals(500.0, autoRange(0, EN(0.0, 300.0), EN(0.0, 400.0)), 0.0)
        // 近い2つが遠くにある（前方 800m と、その 50m 先）: 1km の段（18 px）では近すぎるので 500m の段へ詳細にする。
        // 500m の段（36 px）でもまだ近いが、200m の段では次の WP が枠に収まらないので、500m の段で止める
        assertEquals(500.0, autoRange(30, EN(0.0, 800.0), EN(0.0, 850.0)), 0.0)
        // 次の WP がない: 中央の段（100m / 200m / 500m / 1km のうち広域の方の 500m の段、R1 250m）
        assertEquals(500.0, autoRange(0), 0.0)
    }

    /** 今の画面（MeasuredScreen）で、自機の西 westM [m] にある WP に向けて、R1 250m から 60 秒たつまでの各秒の段 */
    private fun westRun(d: DisplayMode, vp: HudViewport, westM: Double, vararg more: EN): List<Double> {
        val e = NavEngine(NavSettings(displayMode = d), sourceKind = SourceKind.LIVE)
        e.setViewport(vp)
        e.setWaypoints((listOf(EN(-westM, 0.0)) + more).mapIndexed { i, p -> Waypoint("W$i", TestGeo.lat(p.n), TestGeo.lon(p.e)) })
        e.onFix(Fix(timeMs = 0, lat = TestGeo.LAT0, lon = TestGeo.LON0), 0)
        return (0..60L).map { e.onTick(it * 1_000).rangeM }
    }

    @Test
    fun autoNarrowsNearTheWaypointOnBothDisplays() {
        val metrics = HudMetrics().scaled(MeasuredScreen.DENSITY)
        val screens = listOf(MeasuredScreen.LIVE, MeasuredScreen.REPLAY).map { HudViewport(MeasuredScreen.RECT, metrics, it) }
        for (d in DisplayMode.entries) {
            // 左は 316 px（余白 22dp = 44 px）まで。R1 100m に収まるのは、ARC（1.8 px/m）が西 175.5m、North Up（1.72 px/m）が 183.7m まで
            val replay = screens[1]
            val s = NavSettings(displayMode = d)
            val inside = if (d == DisplayMode.ARC) 175.0 else 183.0
            assertTrue("$d", replay.fits(200.0, EN(-inside, 0.0), null, s))
            assertFalse("$d", replay.fits(200.0, EN(-inside - 1.5, 0.0), null, s))
            // すぐ内なら、待機の 2 秒で R1 100m にし、広域に戻さない。すぐ外なら R1 250m のまま
            assertEquals("$d", List(2) { 500.0 } + List(59) { 200.0 }, westRun(d, replay, inside))
            assertEquals("$d", List(61) { 500.0 }, westRun(d, replay, inside + 1.5))
            // 64m: R1 50m（詳細の限度）まで。LIVE の画面でも同じ
            for (vp in screens) {
                val n = westRun(d, vp, 64.0)
                assertEquals("$d", 100.0, n.last(), 0.0)
                assertEquals("$d", n.sortedDescending(), n)
            }
            // 次の次の WP がすぐ近く（25m 先）でも、1段ずつで、広域に戻らない
            val two = westRun(d, replay, 120.0, EN(-145.0, 0.0))
            assertEquals("$d", two.sortedDescending(), two)
            assertEquals("$d", 200.0, two.last(), 0.0)
        }
    }

    @Test
    fun leavingTheFrameJustAfterNarrowingKeepsTheRange() {
        // 枠のすぐ内で R1 100m にした直後に、WP が枠の少し外へ出ても（自機が東へ 10m 動く）、広域に戻さない
        val metrics = HudMetrics().scaled(MeasuredScreen.DENSITY)
        for (d in DisplayMode.entries) for (insets in listOf(MeasuredScreen.LIVE, MeasuredScreen.REPLAY)) {
            val vp = HudViewport(MeasuredScreen.RECT, metrics, insets)
            val s = NavSettings(displayMode = d)
            val e = NavEngine(s, sourceKind = SourceKind.LIVE)
            e.setViewport(vp)
            e.setWaypoints(listOf(Waypoint("W", TestGeo.LAT0, TestGeo.lon(-175.0))))
            fun at(sec: Long, eastM: Double) = e.onFix(Fix(timeMs = sec * 1_000, lat = TestGeo.LAT0, lon = TestGeo.lon(eastM)), sec * 1_000).rangeM
            assertEquals("$d", 500.0, at(0, 0.0), 0.0)
            assertEquals("$d", 500.0, at(1, 0.0), 0.0)
            assertEquals("$d", 200.0, at(2, 0.0), 0.0)
            assertFalse("$d", vp.fits(200.0, EN(-185.0, 0.0), null, s))
            for (t in 3..60L) assertEquals("$d t=$t", 200.0, at(t, 10.0), 0.0)
        }
    }

    /** 今の画面（MeasuredScreen）の点 (x, y) [px] に見える地図の点（機首 000） */
    private fun under(x: Float, y: Float, rangeM: Double, s: NavSettings, vp: HudViewport): EN {
        val p = HudSceneBuilder.projection(s, vp.rect, HudSceneBuilder.avoidFrame(vp.rect, vp.reserved), rangeM, 0.0, vp.metrics)
        return EN((x - p.origin.x) / p.pxPerM, (p.origin.y - y) / p.pxPerM)
    }

    @Test
    fun theFrameUsesTheSpaceBehindTheButtonColumns() {
        // 今の画面: 720×1232、数値の下端 252、余白 22dp = 44 px → x 44..676、y 296..1188。
        // 左の列（REPLAY）は x 16..136・y 252..1104、右の操作列は x 600..720・y 744..1104
        val metrics = HudMetrics().scaled(MeasuredScreen.DENSITY)
        for (d in DisplayMode.entries) for (insets in listOf(MeasuredScreen.LIVE, MeasuredScreen.REPLAY)) {
            val vp = HudViewport(MeasuredScreen.RECT, metrics, insets)
            val s = NavSettings(displayMode = d)
            fun fits(x: Float, y: Float) = vp.fits(200.0, under(x, y, 200.0, s, vp), 0.0, s)
            // 左の列の裏・右の操作列の裏
            assertTrue("$d", fits(100f, 700f))
            assertTrue("$d", fits(620f, 900f))
            // 左右の縁の余白は残る
            assertTrue("$d", fits(45f, 700f))
            assertFalse("$d", fits(43f, 700f))
            assertTrue("$d", fits(675f, 900f))
            assertFalse("$d", fits(677f, 900f))
            // 上（数値の下端から）と下（画面の下端から）
            assertTrue("$d", fits(360f, 297f))
            assertFalse("$d", fits(360f, 295f))
            assertTrue("$d", fits(360f, 1187f))
            assertFalse("$d", fits(360f, 1189f))
        }
    }

    @Test
    fun seekAndPanUseTheSameFrame() {
        // 西 140m は R1 100m で左の列の裏（North Up で x 119）。シークのあとと PAN から戻ったときは、入るいちばん詳細な段にすぐ決める
        val vp = HudViewport(MeasuredScreen.RECT, HudMetrics().scaled(MeasuredScreen.DENSITY), MeasuredScreen.REPLAY)
        for (d in DisplayMode.entries) {
            val e = NavEngine(NavSettings(displayMode = d))
            e.setViewport(vp)
            e.setWaypoints(listOf(Waypoint("W", TestGeo.LAT0, TestGeo.lon(-140.0))))
            fun fix(t: Long) = Fix(timeMs = t, lat = TestGeo.LAT0, lon = TestGeo.LON0)
            assertEquals("$d", 500.0, e.onFix(fix(0), 0).rangeM, 0.0)
            e.seekReset(toStart = false)
            assertEquals("$d", 200.0, e.onFix(fix(1_000), 1_000).rangeM, 0.0)
            // その段に入っているので、広域に戻さない
            assertEquals("$d", 200.0, e.onTick(60_000).rangeM, 0.0)
            val p = NavEngine(NavSettings(displayMode = d))
            p.setViewport(vp)
            p.setWaypoints(listOf(Waypoint("W", TestGeo.LAT0, TestGeo.lon(-140.0))))
            p.onFix(fix(0), 0)
            p.panBy(50f, 0f)
            p.endPan()
            assertEquals("$d", 200.0, p.onTick(1_000).rangeM, 0.0)
        }
    }

    /**
     * 10 m/s で北へ走り、405m 北の A に到達（到達半径 100m なので 31 秒目）して、そのまま走り続ける。次は 5km 北の B。各秒の段を返す。
     * A を通り過ぎるのは 42 秒目（40〜41 秒目の間に A の横を通り、42 秒目に 15m 離れた）
     */
    private fun passRun(holdSec: Int): List<Double> {
        val lat0 = TestGeo.LAT0
        val lon0 = TestGeo.LON0
        val e = NavEngine(TestSettings.BEFORE_D03.editPreset { it.copy(autoHoldAfterWpSec = holdSec, reachRadiusM = 100.0) }, sourceKind = SourceKind.LIVE)
        e.setViewport(viewport)
        e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(405.0), lon0), Waypoint("B", TestGeo.lat(5_000.0), lon0)))
        return (0..60L).map { t ->
            val s = e.onFix(Fix(timeMs = t * 1_000, lat = TestGeo.lat(t * 10.0), lon = lon0, speedMps = 10f, bearingDeg = 0f), t * 1_000)
            if (t == 31L) assertEquals(1, s.nextWpIndex)
            if (t == 30L) assertEquals(0, s.nextWpIndex)
            s.rangeM
        }
    }

    @Test
    fun autoHoldsAfterPassingAWaypoint() {
        // 既定（10 秒）: A に到達した 31 秒目から、通り過ぎる 42 秒目と、そこから 10 秒（51 秒目）までは段を動かさず、
        // 52 秒目から B へ向けて1段ずつ広域にする
        val r = passRun(10)
        val atReach = r[31]
        assertTrue(atReach < 1_000.0)
        for (t in 31..51) assertEquals("t=$t", atReach, r[t], 0.0)
        assertTrue(r[52] > atReach)
        // 0 秒: 通り過ぎたその刻み（42 秒目）から広域にする。通り過ぎるまでは変えない
        val z = passRun(0)
        for (t in 31..41) assertEquals("t=$t", z[31], z[t], 0.0)
        assertTrue(z[42] > z[41])
    }

    @Test
    fun smallStepsForNearWaypoints() {
        // 50m / 100m の段: 前方 130m → 100m、前方 30m → 50m
        assertEquals(100.0, auto(EN(0.0, 130.0), 0.0, arc), 0.0)
        assertEquals(50.0, auto(EN(0.0, 30.0), 0.0, arc), 0.0)
    }

    @Test
    fun farWaypointGetsTheLargestStep() {
        // いちばん広域の段（200 km の段 = R1 100 km）
        assertEquals(stepsM.last(), auto(EN(0.0, 250_000.0), 0.0, arc), 0.0)
        assertEquals(stepsM.last(), auto(EN(0.0, -200_000.0), 0.0, northUp), 0.0)
    }

    @Test
    fun frameCenterOffsetAndScale() {
        // ARC 標準・機首 000: PAN の中心に置く点 (360, 623) は、自機 (360, 994.2) の前方 371.2 px。2km で 1 m = 0.18 px
        val px = viewport.pxPerM(2_000.0, arc)
        assertEquals(360.0 / 2_000.0, px, 1e-6)
        val c = viewport.frameCenterOffset(2_000.0, 0.0, arc)
        assertEquals(0.0, c.e, 0.5)
        assertEquals(371.2 / px, c.n, 0.5)
        // 機首 090 なら、前方は東
        val east = viewport.frameCenterOffset(2_000.0, 90.0, arc)
        assertEquals(371.2 / px, east.e, 0.5)
        assertEquals(0.0, east.n, 0.5)
        // North Up は自機がその点
        val nu = viewport.frameCenterOffset(2_000.0, 45.0, northUp)
        assertEquals(0.0, hypot(nu.e, nu.n), 1e-6)
    }

    @Test
    fun engineUsesTheViewportWhenKnown() {
        val lat0 = TestGeo.LAT0
        val lon0 = TestGeo.LON0
        // AUTO の広域の限度は 20km の段（距離の判定と画面の判定の違いを見るため）
        // 表示・使う段などは前の初期値（ARC・R1 25 km までの段）
        val e = NavEngine(TestSettings.BEFORE_1025_D01.editPreset { it.copy(initialRangeKm = 1.0, autoMaxRangeKm = 20.0) }, sourceKind = SourceKind.LIVE)
        // 北へ 1.9km の WP。方位がないので北が上
        e.setWaypoints(listOf(Waypoint("A", TestGeo.lat(1_900.0), lon0)))
        // 画面が分からないうちは距離で判定（1.9km は 2km の段の 0.9 倍を超える）: 1段ずつ広域にして 5km
        assertEquals(2_000.0, e.onFix(Fix(timeMs = 0, lat = lat0, lon = lon0), 0).rangeM, 0.0)
        assertEquals(5_000.0, e.onTick(1_000).rangeM, 0.0)
        // 画面が分かれば、2km の段に収まる（上へ 342 px）ので、5 秒待って1段詳細にする
        e.setViewport(viewport)
        assertEquals(5_000.0, e.onTick(5_999).rangeM, 0.0)
        assertEquals(2_000.0, e.onTick(6_000).rangeM, 0.0)
        // 1km の段にも収まる（684 px）が、詳細へ切り替える距離（1.3 × R1 1000m）より遠いので、2km の段のまま
        assertEquals(2_000.0, e.onTick(60_000).rangeM, 0.0)
    }
}
