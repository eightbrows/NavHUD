package io.github.eightbrows.navhud.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20261211-D02: 高度のテープの地表面は茶色の半透明の塗り（前は斜線）。色は地表面の線と同じ茶色、海面の塗りは青のまま */
class AltGroundFillColorTest {
    @Test
    fun groundFillIsTranslucentBrown() {
        val fill = HudColors.AltGroundFill
        val line = HudColors.AltGround
        // 線と同じ茶色（RGB は同じ）、半分くらい透ける
        assertEquals(line.red, fill.red, 0.001f)
        assertEquals(line.green, fill.green, 0.001f)
        assertEquals(line.blue, fill.blue, 0.001f)
        assertTrue(fill.alpha in 0.3f..0.7f)
        assertEquals(1f, line.alpha, 0f)
        // 茶色（赤 > 緑 > 青）。海面の塗りは青（青がいちばん大きい）
        assertTrue(fill.red > fill.green && fill.green > fill.blue)
        val sea = HudColors.AltSeaFill
        assertTrue(sea.blue > sea.red && sea.blue > sea.green)
    }
}
