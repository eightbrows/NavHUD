package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.stateAt
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 次の WP の文字（分・距離・名前・方位）は、高度の印（「80 AGL ▶」「1060 WP ▼」「SEA ▶」）がある高さの範囲を避けて置く（20261214-D02）。
 * 置ける所がなければ動かさない（印と重なる。印が前に描かれる）。
 * 画面は 2 つ: エミュレータに近い縦長（720×1280。テープは数値の下から操作列の上まで高い）と、NextWpTextTest と同じ低い画面
 * （720×900。操作列が上にあり、テープが 107px しかなく印が詰まる）
 */
class NextWpAltMarkTest {

    private val m = HudMetrics()

    /** 画面の形: 高さ h・操作列 sideTop〜sideBottom・WP ボタン列の上 stripTop（数値の欄は 50〜211、上部バーは 0〜50） */
    private class Screen(h: Float, val sideTop: Float, sideBottom: Float, val stripTop: Float) {
        val rect = HudRect(0f, 0f, 720f, h)
        val reserved = HudInsets(top = 211f, right = 102f, bottom = h - stripTop, rightSpan = sideTop..sideBottom)
        val numberBands = listOf(50f..211f)
        val buttonBoxes = listOf(HudRect(0f, 0f, 720f, 50f), HudRect(618f, sideTop, 720f, sideBottom), HudRect(0f, stripTop, 720f, stripTop + 60f))
    }

    private val tall = Screen(1280f, 900f, 1100f, 1150f)
    private val low = Screen(900f, 330f, 530f, 780f)

    private fun state(northM: Double, eastM: Double, alt: Double, marks: Boolean, mode: DisplayMode = DisplayMode.ARC): NavState {
        val cfg = AltTapeConfig.CAR.copy(on = true, wpMark = marks, ground = marks, sea = marks)
        val s = NavSettings(displayMode = mode).editPreset { it.copy(altTape = cfg) }
        return stateAt(listOf(wpAt("道の駅", northM, eastM, ele = 1060.0), wpAt("先", northM + 800, eastM - 400)), next = 0, settings = s)
            .copy(altM = alt, aglM = 80.0, altTape = AltTapeState(500, alt - 80.0, 1060.0))
    }

    private fun Screen.scene(s: NavState) = HudSceneBuilder.build(s, rect, m, reserved, numberBands, buttonBoxes)

    /** 次の WP の文字の塊（画面内の文字か矢印の文字） */
    private fun nextText(scene: HudScene): HudSceneBuilder.Box? {
        val mark = scene.wpMarks.firstOrNull { it.next }
        mark?.nameAt?.let { return HudSceneBuilder.wpTextBox(mark.lines, it, m) }
        return scene.arrows.firstOrNull()?.let { HudSceneBuilder.arrowTextBox(it.lines, it.textAt, m) }
    }

    private class Count(var cases: Int = 0, var moved: Int = 0, var stuck: Int = 0) {
        override fun toString() = "cases=$cases moved=$moved stuck=$stuck"
    }

    /** WP の位置・高度・ARC / North Up を変えて、次の WP の文字と印の重なりを数える */
    private fun sweep(sc: Screen): Count {
        val c = Count()
        for (mode in listOf(DisplayMode.ARC, DisplayMode.NORTH_UP)) for (alt in listOf(1000.0, 1060.0, 1120.0, 1300.0)) {
            for (n in -200..1600 step 40) for (e in 0..1400 step 40) {
                val with = sc.scene(state(n.toDouble(), e.toDouble(), alt, marks = true, mode = mode))
                val t = with.altTape ?: continue
                val boxes = AltTapeBuilder.markBoxes(t, m)
                if (boxes.isEmpty()) continue
                val b = nextText(with) ?: error("次の WP の文字がない n=$n e=$e")
                val what = "mode=$mode alt=$alt n=$n e=$e $b"
                c.cases++
                // 印がない場面での置き場所（前の版と同じ）が印にかかるなら、動かす場面
                val before = nextText(sc.scene(state(n.toDouble(), e.toDouble(), alt, marks = false, mode = mode)))!!
                if (boxes.any { before.overlaps(it) }) {
                    c.moved++
                    // 動かした文字は、自分の印（ひし形）にかけない（もとの置き場所が見える範囲に寄せて印にかかっているのは前のまま）
                    if (b.c != before.c) with.wpMarks.firstOrNull { it.next && it.nameAt != null }?.let { w ->
                        assertTrue("自分の印 $what", !b.overlaps(HudSceneBuilder.Box(w.at, m.pointerSize * 0.6f, m.pointerSize * 0.6f)))
                    }
                }
                // 置ける所がなければ動かさない（印と重なる。印が前に描かれる）: もとの置き場所のまま
                if (boxes.any { b.overlaps(it) }) {
                    c.stuck++
                    assertEquals(what, before.c, b.c)
                }
                // 見える範囲（数値の下・WP ボタン列の上・テープの左）の中
                assertTrue(what, b.c.y - b.hh >= 211f - 0.5f && b.c.y + b.hh <= sc.stripTop + 0.5f && b.c.x - b.hw >= -0.5f && b.c.x + b.hw <= t.frame.left)
            }
        }
        return c
    }

    @Test
    fun nextTextKeepsOffTheAltitudeMarks() {
        val t = sweep(tall)
        val l = sweep(low)
        println("NextWpAltMarkTest: tall $t / low $l")
        // 縦長の画面では、置ける所がないのは印にかかる場面の 1 割より少ない
        assertTrue("$t", t.cases > 1000 && t.moved > 20 && t.stuck * 10 < t.moved)
        // 低い画面（テープが短く印が詰まる）でも、動かす場面がある。置けないときは前の置き場所のまま（上で確かめた）
        assertTrue("$l", l.cases > 1000 && l.moved > 20 && l.stuck < l.moved)
    }

    @Test
    fun movesTheShortestWay() {
        // 印 1 つ（右の 600〜700・高さ 400±10）。文字（半幅 50・半高 20）が中心 (620, 395) なら、上（400-10-2-20=368）へ 27 動かすのが、
        // 下（432）へ 37・左（600-2-50=548）へ 72 より近い
        val frame = TargetFrame(HudRect(0f, 211f, 705f, 780f), null)
        val marks = listOf(HudSceneBuilder.Box(P(650f, 400f), 50f, 10f))
        val gap = Tuning.ALT_MARK_TEXT_GAP_DP * m.density
        val p = HudSceneBuilder.avoidAltMarks(HudSceneBuilder.Box(P(620f, 395f), 50f, 20f), marks, frame, emptyList(), m)
        assertEquals(P(620f, 400f - 10f - gap - 20f), p)
        // 上に数値の欄があって置けなければ、次に近い 下（400+10+2+20=432）
        val q = HudSceneBuilder.avoidAltMarks(HudSceneBuilder.Box(P(620f, 395f), 50f, 20f), marks, frame, listOf(HudSceneBuilder.Box(P(360f, 330f), 360f, 50f)), m)
        assertEquals(P(620f, 400f + 10f + gap + 20f), q)
        // かからなければ動かさない
        assertEquals(P(300f, 405f), HudSceneBuilder.avoidAltMarks(HudSceneBuilder.Box(P(300f, 405f), 50f, 20f), marks, frame, emptyList(), m))
    }

    @Test
    fun staysWhenThereIsNoRoom() {
        // 見える範囲が文字の高さしかなく、左にも置けない（印が見える範囲の幅いっぱい）: 動かさない（印と重なる）
        val frame = TargetFrame(HudRect(0f, 380f, 705f, 430f), null)
        val marks = listOf(HudSceneBuilder.Box(P(352f, 405f), 352f, 10f))
        val b = HudSceneBuilder.Box(P(620f, 405f), 50f, 20f)
        assertEquals(b.c, HudSceneBuilder.avoidAltMarks(b, marks, frame, emptyList(), m))
    }
}
