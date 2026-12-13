package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixSec
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.PresetFields
import io.github.eightbrows.navhud.core.settings.PresetValues
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.changedCount
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.settings.presetOf
import io.github.eightbrows.navhud.core.settings.resetCustom
import io.github.eightbrows.navhud.core.settings.selectTravelMode
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudMetrics
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudSceneBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 20261208-D01: 予測の線（試験の表示）の計算・出さないとき・設定・平均した方位線を外したあとの保存の読み替え。
 * 20261209-D01: 方位だけの予測（線は方位の目盛りのある環まで、向きの変わり方を時間で等分した等しい長さの区間）、「予測する秒数」の保存の引き継ぎ
 * 20261209-D02: 線は 4 つ目の距離環まで（ARC・North Up とも）、先端の三角印、方位を止めている間（HLD）は描かない
 * 20261209-D03: North Up は 3 つ目の距離環まで（ARC は 4 つ目のまま）
 */
class PredictLineTest {

    private val t0 = FIX_T0
    private val zone = ZoneId.of("Asia/Tokyo")

    /** 北から時計回りに rateDeg [°/秒] で曲がり続ける円（速さ v）の、t 秒の Fix */
    private fun circle(t: Double, v: Double, rateDeg: Double): Fix {
        val w = Math.toRadians(rateDeg)
        val r = v / w
        val th = w * t
        return fixSec(t, r * (1 - cos(th)), r * sin(th), v, Math.toDegrees(th))
    }

    private fun dirDeg(a: EN, b: EN) = Math.toDegrees(atan2(b.e - a.e, b.n - a.n))

    /** 隣り合う点の間の長さ */
    private fun segLens(pts: List<EN>) = pts.zipWithNext { a, b -> kotlin.math.hypot(b.e - a.e, b.n - a.n) }

    private fun distOf(p: EN) = kotlin.math.hypot(p.e, p.n)

    @Test
    fun straightLine() {
        // 北へ 1.5 m/s で 30 秒: 線は北へまっすぐ。長さは速さによらず環の半径（ここでは 100 m）、点は 0.5 秒ごとに 20 区間・等しい長さ
        val p = PredictLine()
        for (i in 0..30) p.update(fixSec(i.toDouble(), 0.0, 1.5 * i, 1.5, 0.0), 0.5, 4.0)
        assertEquals(1.5, p.speedMps, 0.05)
        assertEquals(0.0, PredictLine.angleDiff(p.headingDeg!!, 0.0), 1.0)
        assertEquals(0.0, p.turnDegPerSec, 0.5)
        val pr = p.path(10, 2.0, 30.0, 100.0)!!
        val path = pr.points
        assertEquals(21, path.size)
        assertEquals(EN(0.0, 0.0), path.first())
        assertEquals(100.0, distOf(path.last()), 1e-6)
        assertEquals(0.0, path.last().e, 2.0)
        assertTrue(segLens(path).all { abs(it - 5.0) < 1e-3 })
        assertEquals(100.0, pr.reachM, 0.0)
        assertEquals(p.headingDeg!!, pr.headingDeg, 0.0)
        // 速さが違っても（車の速さ 15 m/s）線の長さは同じ
        val q = PredictLine()
        for (i in 0..30) q.update(fixSec(i.toDouble(), 0.0, 15.0 * i, 15.0, 0.0), 0.5, 4.0)
        assertEquals(100.0, distOf(q.path(10, 2.0, 30.0, 100.0)!!.points.last()), 1e-6)
    }

    @Test
    fun constantTurn() {
        // 弱まらない（τ がとても長い）10°/秒で 9 秒: 向きは 0° → 90°。区間は等しい長さで、先端は環の上（方向は弦の 45°）
        val w = 10.0
        val pts = PredictLine.pathOf(0.0, w, 9.0, 1e9, 50.0)
        assertEquals(19, pts.size)
        assertEquals(50.0, distOf(pts.last()), 1e-6)
        assertEquals(45.0, dirDeg(pts.first(), pts.last()), 1e-6)
        val lens = segLens(pts)
        assertTrue(lens.all { abs(it - lens.first()) < 1e-9 })
        // 区間の向きは区間の真ん中の時刻の向き（2.5°, 7.5°, … 87.5°）
        val dirs = pts.zipWithNext { a, b -> dirDeg(a, b) }
        dirs.forEachIndexed { k, d -> assertEquals(w * (k + 0.5) * 0.5, d, 1e-4) }
        // 円を回り続ける記録（歩行 1.5 m/s・10°/秒）: ならした曲がり方は 10°/秒に近づき、線は右へ曲がる
        val p = PredictLine()
        for (i in 0..60) p.update(circle(i.toDouble(), 1.5, w), 0.5, 4.0)
        assertTrue("${p.turnDegPerSec}", p.turnDegPerSec in 9.0..11.0)
        val pr = p.path(10, 2.0, 30.0, 80.0)!!
        val path = pr.points
        val first = dirDeg(path[0], path[1])
        val last = dirDeg(path[path.size - 2], path.last())
        assertTrue("右へ曲がる $first → $last", PredictLine.angleDiff(last, first) > 10)
        assertEquals(80.0, distOf(path.last()), 1e-6)
        // 先端の向き: θ + w·τ·(1 − e^(−T/τ))
        val expEnd = p.headingDeg!! + p.turnDegPerSec * 2.0 * (1 - kotlin.math.exp(-10.0 / 2.0))
        assertEquals(0.0, PredictLine.angleDiff(pr.endHeadingDeg, expEnd), 1e-9)
    }

    @Test
    fun turnFades() {
        // 曲がり方 20°/秒・弱まる時間 2 秒: 向きの変わりは w·τ = 40° に近づき、越えない。区間ごとに単調に曲がる
        val pts = PredictLine.pathOf(0.0, 20.0, 60.0, 2.0, 100.0)
        val dirs = pts.zipWithNext { a, b -> dirDeg(a, b) }
        assertEquals(40.0, dirs.last(), 0.1)
        assertTrue(dirs.all { it <= 40.0 + 1e-9 })
        assertTrue(dirs.zipWithNext().all { (a, b) -> b >= a - 1e-9 })
        // 最初の区間の向き: th + w·τ·(1 − e^(−0.25/τ))
        assertEquals(20.0 * 2 * (1 - kotlin.math.exp(-0.25 / 2)), dirs.first(), 1e-6)
        assertEquals(100.0, distOf(pts.last()), 1e-6)
    }

    @Test
    fun loopingShapeIsLimited() {
        // ぐるっと回る形（歩行の上限 30°/秒・弱まる時間 10 秒・20 秒先: 向きは 約 260° 変わる）: 先端が自機の近くに戻るので、
        // 線の道のりを環の半径の 2 倍までにする（環には届かない。選べる値の中では、この組がいちばん戻る）
        val pts = PredictLine.pathOf(0.0, 30.0, 20.0, 10.0, 100.0)
        val total = segLens(pts).sum()
        assertEquals(200.0, total, 1e-6)
        assertTrue(distOf(pts.last()) < 100.0)
        // 0 秒（区間なし）は自機の点だけ
        assertEquals(listOf(EN(0.0, 0.0)), PredictLine.pathOf(0.0, 0.0, 0.0, 2.0, 100.0))
    }

    @Test
    fun reachRing() {
        // 20261209-D02: ARC は 4 つ目の距離環（距離環の間隔 = 縮尺の 1/2 の 4 倍 = 縮尺の 2 倍）
        assertEquals(2000.0, PredictLine.reachM(1000.0), 0.0)
        assertEquals(200.0, PredictLine.reachM(100.0, DisplayMode.ARC), 0.0)
        // 20261209-D03: North Up は 3 つ目の距離環（縮尺の 1.5 倍。方位サークル）
        assertEquals(1500.0, PredictLine.reachM(1000.0, DisplayMode.NORTH_UP), 0.0)
        assertEquals(150.0, PredictLine.reachM(100.0, DisplayMode.NORTH_UP), 0.0)
        // エンジンも表示モードで決める（歩行・縮尺 R1 50m = 縮尺 100 m）
        for ((mode, k) in listOf(DisplayMode.ARC to 2.0, DisplayMode.NORTH_UP to 1.5)) {
            val st = walkEast(walkEngine(mode = mode), 20)
            assertEquals("$mode", k * st.rangeM, st.predict!!.reachM, 1e-9)
        }
    }

    @Test
    fun turnIsCappedByThePreset() {
        assertEquals(30.0, PredictLine.maxTurnOf(TravelMode.WALK), 0.0)
        assertEquals(15.0, PredictLine.maxTurnOf(TravelMode.CAR), 0.0)
        // 車の速さ（10 m/s）で 20°/秒の円: 曲がり方は 15°/秒を超える。自動車の上限 15°/秒で抑え、歩行の上限 30°/秒なら抑えない
        val p = PredictLine()
        for (i in 0..40) p.update(circle(i.toDouble(), 10.0, 20.0), 0.5, 4.0)
        val w = p.turnDegPerSec
        assertTrue("$w", w > 15.0 && w < 30.0)
        fun totalTurn(max: Double): Double {
            val path = p.path(10, 2.0, max, 100.0)!!.points
            return PredictLine.angleDiff(dirDeg(path[path.size - 2], path.last()), p.headingDeg!!)
        }
        val k = 2.0 * (1 - kotlin.math.exp(-9.75 / 2.0))
        assertEquals(15.0 * k, totalTurn(15.0), 0.01)
        assertEquals(w * k, totalTurn(30.0), 0.01)
    }

    @Test
    fun marks() {
        // 予測する秒数が 20 秒以下は 5 秒ごと、それより長いと 10 秒ごと（点の番号は 0.5 秒ごと）
        assertEquals(listOf(10, 20), PredictLine.markIndices(10))
        assertEquals(listOf(10, 20, 30, 40), PredictLine.markIndices(20))
        assertEquals(listOf(20, 40, 60), PredictLine.markIndices(30))
        assertEquals(listOf(10), PredictLine.markIndices(5))
        assertEquals(listOf(20, 40, 60, 80, 100, 120), PredictLine.markIndices(60))
    }

    @Test
    fun gapRestarts() {
        // 10 秒を超える欠けのあとは推定をやり直す（向き・曲がり方も捨てる）
        val p = PredictLine()
        for (i in 0..20) p.update(circle(i.toDouble(), 1.5, 10.0), 0.5, 4.0)
        assertTrue(p.turnDegPerSec > 5)
        p.update(fixSec(40.0, 100.0, 100.0, 1.5, 90.0), 0.5, 4.0)
        assertNull(p.headingDeg)
        assertEquals(0.0, p.turnDegPerSec, 0.0)
        assertNull(p.path(10, 2.0, 30.0, 100.0))
    }

    private fun walkEngine(on: Boolean = true, mode: DisplayMode = DisplayMode.ARC): NavEngine {
        val s = NavSettings(displayMode = mode).selectTravelMode(TravelMode.WALK).editPreset { it.copy(predictLine = on) }
        return NavEngine(s, zone, SourceKind.REPLAY)
    }

    /** 東へ 1.5 m/s で n 秒歩く */
    private fun walkEast(e: NavEngine, n: Int): NavState {
        var st: NavState? = null
        for (i in 0..n) {
            val f = fixSec(i.toDouble(), 1.5 * i, 0.0, 1.5, 90.0)
            st = e.onFix(f, f.timeMs)
        }
        return st!!
    }

    @Test
    fun hiddenWhenOffStoppedPanOrNoFix() {
        // オフ（どのプリセットも初期値はオフ）なら出さない
        assertNull(walkEast(walkEngine(on = false), 20).predict)
        assertFalse(PresetValues.CAR.predictLine)
        assertFalse(PresetValues.WALK.predictLine)
        val e = walkEngine()
        val st = walkEast(e, 20)
        val pr = assertNotNull(st.predict).let { st.predict!! }
        // 歩行の予測する秒数は 10 秒: 21 点、目印は 5 秒・10 秒。線の先は 4 つ目の距離環（縮尺の 2 倍。20261209-D02）
        assertEquals(21, pr.points.size)
        assertEquals(listOf(10, 20), pr.marks)
        assertEquals(2 * st.rangeM, pr.points.last().e, 1.0)
        assertEquals(2 * st.rangeM, pr.reachM, 0.0)
        // PAN 中は出さない。PAN をやめたら出す
        assertNull(e.panTo(TestGeo.lat(0.0), TestGeo.lon(0.0)).predict)
        assertNotNull(e.endPan().predict)
        // NO FIX（10 秒）は出さない
        assertNull(e.onTick(t0 + 31_000L).predict)
        // 止まる（同じ位置・速さ 0）: 推定した速さが 0.5 m/s 未満になったら出さない
        val e2 = walkEngine()
        walkEast(e2, 20)
        var last: NavState? = null
        for (i in 21..40) {
            val f = fixSec(i.toDouble(), 30.0, 0.0, 0.0, null)
            last = e2.onFix(f, f.timeMs)
        }
        assertNull(last!!.predict)
    }

    @Test
    fun drawnFromTheOwnshipInArcAndNorthUp() {
        val rect = HudRect(0f, 0f, 720f, 1280f)
        for (mode in DisplayMode.entries) {
            val st = walkEast(walkEngine(mode = mode), 20)
            val sc = HudSceneBuilder.build(st, rect)
            val pr = sc.predict!!
            assertEquals(sc.ownShip!!.at, pr.points.first())
            assertEquals(2, pr.marks.size)
            val end = pr.points.last()
            val o = pr.points.first()
            // 線の先は ARC は 4 つ目の距離環の上（20261209-D02）: 基準の距離環（2 つ目。半径 = 画面の幅の半分）の 2 倍。
            // North Up は 3 つ目の距離環（方位サークル。20261209-D03）
            val ringPx = HudSceneBuilder.projection(st.settings, rect, HudSceneBuilder.avoidFrame(rect, HudInsets()), st.rangeM, null, HudMetrics()).pxPerM *
                PredictLine.reachM(st.rangeM, mode)
            assertEquals(ringPx, io.github.eightbrows.navhud.core.view.HudGeometry.dist(o, end).toDouble(), 1.0)
            if (mode == DisplayMode.ARC) assertEquals(720.0, ringPx, 1e-3)
            // 東へ歩いている: ARC は画面の上（HDG が上）、North Up は画面の右
            if (mode == DisplayMode.ARC) assertTrue("ARC $o → $end", o.y - end.y > 10 && abs(end.x - o.x) < (o.y - end.y) / 5)
            else assertTrue("N-UP $o → $end", end.x - o.x > 10 && abs(end.y - o.y) < (end.x - o.x) / 5)
            // PAN 中は描かない
            val e = walkEngine(mode = mode)
            walkEast(e, 20)
            assertNull(HudSceneBuilder.build(e.panTo(TestGeo.lat(0.0), TestGeo.lon(0.0)), rect).predict)
        }
    }

    @Test
    fun tipTriangle() {
        // 20261209-D02: 先端に、ラバーラインの三角と同じ形・大きさの三角印。向きは最後の区間の画面の向き。先端が画面の外なら付けない
        val tall = HudRect(0f, 0f, 720f, 2400f)
        val st = walkEast(walkEngine(), 20)
        val sc = HudSceneBuilder.build(st, tall)
        val pr = sc.predict!!
        val tip = pr.tip!!
        assertEquals(pr.points.last(), tip.tip)
        assertEquals(HudMetrics().pointerSize, tip.sizePx, 0f)
        assertEquals(sc.pointers.first().sizePx, tip.sizePx, 0f)
        // 東へまっすぐ: ARC は HDG が上なので、三角も上（0°）
        assertEquals(0f, tip.angleDeg, 1f)
        // 曲がっている線: 三角の向きは最後の区間の向き
        val a = pr.points[pr.points.size - 2]
        val b = pr.points.last()
        assertEquals(Math.toDegrees(atan2((b.x - a.x).toDouble(), (a.y - b.y).toDouble())), tip.angleDeg.toDouble(), 1e-3)
        // 普通の画面（720×1280）の ARC: 上へ向く線の先（4 つ目の距離環）は画面の上の端の近く（画面の中）なので三角を付ける
        val small = HudSceneBuilder.build(st, HudRect(0f, 0f, 720f, 1280f)).predict!!
        assertTrue(small.points.last().y in 0f..200f)
        assertNotNull(small.tip)
        // 低い画面（720×800）: 先端は画面の上の外なので、三角は付けない（線は描く。画面の縁で切る）
        val low = HudSceneBuilder.build(st, HudRect(0f, 0f, 720f, 800f)).predict!!
        assertTrue(low.points.last().y < 0f)
        assertNull(low.tip)
        // North Up で東へ: 先端（3 つ目の距離環。20261209-D03）も画面の右の外
        val nup = HudSceneBuilder.build(walkEast(walkEngine(mode = DisplayMode.NORTH_UP), 20), HudRect(0f, 0f, 720f, 1280f)).predict!!
        assertTrue(nup.points.last().x > 720f)
        assertNull(nup.tip)
        // North Up で北へ: 3 つ目の距離環は画面の上の縁より内側なので、三角を付ける（20261209-D02 の 4 つ目の距離環では上の外だった）
        val en = walkEngine(mode = DisplayMode.NORTH_UP)
        var stN: NavState? = null
        for (i in 0..20) {
            val f = fixSec(i.toDouble(), 0.0, 1.5 * i, 1.5, 0.0)
            stN = en.onFix(f, f.timeMs)
        }
        val north = HudSceneBuilder.build(stN!!, HudRect(0f, 0f, 720f, 1280f)).predict!!
        assertTrue("${north.points.last()}", north.points.last().y > 100f)
        assertNotNull(north.tip)
        assertEquals(0f, north.tip!!.angleDeg, 1f)
    }

    @Test
    fun hiddenWhileHeadingHeld() {
        // 20261209-D02: 画面の HDG が止めた向き（HLD）を保っている間は描かない（判定は HDG の止め方と同じ。自動車 4 / 6 km/h）
        val s = NavSettings().selectTravelMode(TravelMode.CAR).editPreset { it.copy(predictLine = true) }
        val e = NavEngine(s, zone, SourceKind.REPLAY)
        var x = 0.0
        fun drive(from: Int, to: Int, v: Double): List<NavState> = (from..to).map { i ->
            x += v
            val f = fixSec(i.toDouble(), x, 0.0, v, 90.0)
            e.onFix(f, f.timeMs)
        }
        // 36 km/h で東へ: 線あり、HLD ではない
        val run = drive(0, 20, 10.0).last()
        assertFalse(run.heading.held)
        assertNotNull(run.predict)
        // 0.8 m/s（2.9 km/h。止める速度 4 km/h 未満）: 推定した速さは 0.5 m/s 以上だが、HDG は HLD なので描かない
        val slow = drive(21, 40, 0.8)
        assertTrue(slow.all { it.heading.held })
        assertTrue(slow.all { it.predict == null })
        // 戻す速度（6 km/h）を超えたら、その点から描く（カルマンは HLD の間も続けているので、やり直さない）
        val back = drive(41, 41, 2.0).last()
        assertFalse(back.heading.held)
        assertNotNull(back.predict)
        // 歩行（位置だけ）は HLD にならない: 同じ遅さでも描く
        val w = NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editPreset { it.copy(predictLine = true) }, zone, SourceKind.REPLAY)
        var y = 0.0
        val ws = (0..40).map { i ->
            y += 0.8
            val f = fixSec(i.toDouble(), y, 0.0, 0.8, 90.0)
            w.onFix(f, f.timeMs)
        }
        assertFalse(ws.last().heading.held)
        assertNotNull(ws.last().predict)
    }

    @Test
    fun displayOnly() {
        // 予測の線のオン / オフ・設定を変えても、HDG・GS・ETA・縮尺・到達の判定の元になる値は変わらない（線だけ）
        fun run(f: (PresetValues) -> PresetValues): List<String> {
            val e = NavEngine(NavSettings().selectTravelMode(TravelMode.WALK).editPreset(f), zone, SourceKind.REPLAY)
            e.setWaypoints(listOf(io.github.eightbrows.navhud.core.model.Waypoint("A", TestGeo.lat(0.0), TestGeo.lon(60.0))))
            return (0..40).map { i ->
                val f = fixSec(i.toDouble(), 1.5 * i, 0.3 * sin(i.toDouble()), 1.5, 90.0 + 5 * sin(i * 0.7))
                val st = e.onFix(f, f.timeMs)
                "${st.heading.deg} ${st.groundSpeedMps} ${st.etaMs} ${st.rangeM} ${st.nextWpIndex} ${st.waypoints.map { it.reached }}"
            }
        }
        val off = run { it }
        assertEquals(off, run { it.copy(predictLine = true) })
        assertEquals(off, run { it.copy(predictLine = true, predictResponse = 5, predictTurnSmoothSec = 1, predictTurnDecaySec = 0.5, predictAheadSec = 60) })
    }

    @Test
    fun settingsDefaultsAndSaving() {
        // 初期値: どのプリセットもオフ・反応の速さ 3（q 0.5）・ならす 4 秒・弱まる 2 秒。予測する秒数は自動車 30 秒・歩行 10 秒
        for (p in listOf(PresetValues.CAR, PresetValues.WALK)) {
            assertEquals(false, p.predictLine)
            assertEquals(3, p.predictResponse)
            assertEquals(4, p.predictTurnSmoothSec)
            assertEquals(2.0, p.predictTurnDecaySec, 0.0)
        }
        assertEquals(30, PresetValues.CAR.predictAheadSec)
        assertEquals(10, PresetValues.WALK.predictAheadSec)
        assertEquals(0.5, PredictLine.qOf(3), 0.0)
        assertEquals(listOf(0.1, 0.2, 0.5, 1.0, 2.0), (1..5).map(PredictLine::qOf))
        assertEquals(1..5, NavSettings.PREDICT_RESPONSE_RANGE)
        assertEquals(1..10, NavSettings.PREDICT_TURN_SMOOTH_SEC_RANGE)
        assertEquals(listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0), NavSettings.PREDICT_TURN_DECAY_CHOICES_SEC)
        assertEquals((5..60 step 5).toList(), NavSettings.PREDICT_AHEAD_CHOICES_SEC)
        // 今の値は選んでいるプリセットの値
        assertEquals(10, NavSettings().selectTravelMode(TravelMode.WALK).activePreset.predictAheadSec)
        assertEquals(30, NavSettings().activePreset.predictAheadSec)
        // 初期値のままなら保存しない
        assertTrue(SettingsCodec.encode(NavSettings().selectTravelMode(TravelMode.WALK)).keys.none { "predict" in it })
        // 予測する秒数（20261209-D01 で「線の長さ」から替えた）: 保存のキーは前の predictLengthSec のまま、同じ数として読む
        assertEquals(45, SettingsCodec.decode(mapOf(SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT, "walk.predictLengthSec" to "45")).walkPreset.predictAheadSec)
        assertEquals(20, SettingsCodec.decode(mapOf(SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT, "car.predictLengthSec" to "20")).carPreset.predictAheadSec)
        // 変えたら変えた所（5 つ）。保存して読むと同じ
        val c = NavSettings().selectTravelMode(TravelMode.WALK)
            .editPreset { it.copy(predictLine = true, predictResponse = 1, predictTurnSmoothSec = 7, predictTurnDecaySec = 0.5, predictAheadSec = 45) }
        assertEquals(5, c.changedCount(TravelMode.WALK))
        val enc = SettingsCodec.encode(c)
        assertEquals("true", enc["walk.predictLine"])
        assertEquals("1", enc["walk.predictResponse"])
        assertEquals("7", enc["walk.predictTurnSmoothSec"])
        assertEquals("0.5", enc["walk.predictTurnDecaySec"])
        assertEquals("45", enc["walk.predictLengthSec"])
        assertEquals(c, SettingsCodec.decode(enc))
        // 範囲の外・選べない値は、そのプリセットの初期値
        val bad = SettingsCodec.decode(
            enc + mapOf("walk.predictResponse" to "6", "walk.predictTurnSmoothSec" to "0", "walk.predictTurnDecaySec" to "2.5", "walk.predictLengthSec" to "7"),
        ).walkPreset
        assertEquals(3, bad.predictResponse)
        assertEquals(4, bad.predictTurnSmoothSec)
        assertEquals(2.0, bad.predictTurnDecaySec, 0.0)
        assertEquals(10, bad.predictAheadSec)
        assertEquals(true, bad.predictLine)
        // カスタムは元の初期値と比べる（歩行から作ったカスタムの予測する秒数 10 秒は変えた所でない）
        val cu = NavSettings().resetCustom(TravelMode.CUSTOM1, TravelMode.WALK)
        assertEquals(10, cu.presetOf(TravelMode.CUSTOM1).predictAheadSec)
        assertEquals(0, cu.changedCount(TravelMode.CUSTOM1))
    }

    @Test
    fun oldAverageLineSettingsAreDropped() {
        // 前の版（20261125-R03）で「平均した方位線」「平均する秒数」を変えていた保存: 読まずに捨て、ほかの値は変わらない
        val other = mapOf(
            SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT, "travelMode" to "WALK",
            "car.trackStepM" to "5", "walk.reachRadiusM" to "30.0", "custom1.gsAverageSec" to "3", "uiTheme" to "AMBER",
        )
        val old = other + mapOf(
            "car.avgHeadingLine" to "true", "car.avgHeadingSec" to "8",
            "walk.avgHeadingLine" to "false", "walk.avgHeadingSec" to "3",
            "custom1.avgHeadingLine" to "true", "custom2.avgHeadingSec" to "10",
        )
        val a = SettingsCodec.decode(old)
        val b = SettingsCodec.decode(other)
        assertEquals(b, a)
        assertEquals(TravelMode.WALK, a.travelMode)
        assertEquals(5, a.carPreset.trackStepM)
        assertEquals(30.0, a.walkPreset.reachRadiusM, 0.0)
        // 変えた所の数に入らない（自動車は軌跡の点の間隔だけ・歩行は到着半径だけ）
        assertEquals(1, a.changedCount(TravelMode.CAR))
        assertEquals(1, a.changedCount(TravelMode.WALK))
        assertEquals(1, a.changedCount(TravelMode.CUSTOM1))
        assertEquals(0, a.changedCount(TravelMode.CUSTOM2))
        // 保存し直すと、平均した方位線の名前は書かない（読み込みのときに消す名前）
        assertTrue(SettingsCodec.encode(a).keys.none { "avgHeading" in it })
        for (k in old.keys.filter { "avgHeading" in it }) {
            assertTrue(k, SettingsCodec.isObsoleteKey(k))
            assertTrue(k, SettingsCodec.isSettingsKey(k))
        }
        assertTrue(SettingsCodec.isObsoleteKey("rateWindowSec"))
        assertFalse(SettingsCodec.isObsoleteKey("car.trackStepM"))
        assertFalse(SettingsCodec.isObsoleteKey("avgHeadingLine"))
        // プリセットの値の数え方からも外した
        assertTrue(PresetFields.ALL.none { it.first.startsWith("avgHeading") })
        // 予測の線の 5 つと、予測の距離環の 21（全体 1・枠 10 × 2）（20261209-D01。20261209-D03 に枠を 10 本にした）、
        // 画面に 1 本残す・次の WP の環の 2 つ（20261209-D03）
        // 予測の距離環の形と文字の大きさの 2 つ（20261210-D01）。次の WP の環・WP 中心の環は 20261211-D02 に WP の環（wpRing）1 つにした
        val ringFields = setOf("predictKeepRing", "predictRingStyle", "predictTextPct")
        assertEquals(5, PresetFields.ALL.count { it.first.startsWith("predict") && !it.first.startsWith("predictRing") && it.first !in ringFields })
        assertEquals(1, PresetFields.ALL.count { it.first == "wpRing" })
        assertTrue(PresetFields.ALL.none { it.first == "predictWpRing" || it.first == "predictWpCenterRing" })
        assertEquals(21, PresetFields.ALL.count { it.first.startsWith("predictRing") && it.first !in ringFields })
        assertEquals(ringFields, PresetFields.ALL.map { it.first }.filter { it in ringFields }.toSet())
    }
}
