package io.github.eightbrows.navhud.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 20261211-D02: 高度のテープの地表面は茶色の半透明の塗り（前は斜線）。色は地表面の線と同じ茶色、海面の塗りは青のまま。20261212-D04 から濃さは前の 60% */
class AltGroundFillColorTest {
    @Test
    fun groundFillIsTranslucentBrown() {
        val fill = HudColors.AltGroundFill
        val line = HudColors.AltGround
        // 線と同じ茶色（RGB は同じ）、半分くらい透ける
        assertEquals(line.red, fill.red, 0.001f)
        assertEquals(line.green, fill.green, 0.001f)
        assertEquals(line.blue, fill.blue, 0.001f)
        // 20261212-D04 から前の濃さ（0x80）の 60%（約 0.30）
        assertEquals(0x80 / 255f * 0.6f, fill.alpha, 0.001f)
        assertEquals(1f, line.alpha, 0f)
        // 茶色（赤 > 緑 > 青）。海面の塗りは青（青がいちばん大きい）
        assertTrue(fill.red > fill.green && fill.green > fill.blue)
        val sea = HudColors.AltSeaFill
        assertTrue(sea.blue > sea.red && sea.blue > sea.green)
        // 海面の塗りも前の濃さ（0x66）の 60%（約 0.24）。色は海面の線と同じ青
        assertEquals(0x66 / 255f * 0.6f, sea.alpha, 0.001f)
        assertEquals(HudColors.AltSea.copy(alpha = sea.alpha), sea)
    }
}
