package io.github.eightbrows.navhud.ui

import io.github.eightbrows.navhud.core.nav.AltFill
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261211-D02: 高度のテープの地表面は茶色の半透明の塗り（前は斜線）。色は地表面の線と同じ茶色、海面の塗りは青のまま。
 * 20261212-D07: 濃さは設定「塗りの濃さ」（共通の値。ボタンの不透明度と同じ並び・初期値 100% は不透明）。
 * 20261212-D08: % がそのまま不透明度（茶も青も。50% は半分）
 */
class AltGroundFillColorTest {
    @Test
    fun groundFillIsBrownAndSeaFillIsBlue() {
        val fill = HudColors.altGroundFill(60)
        val line = HudColors.AltGround
        // 線と同じ茶色（RGB は同じ）
        assertEquals(line.red, fill.red, 0.001f)
        assertEquals(line.green, fill.green, 0.001f)
        assertEquals(line.blue, fill.blue, 0.001f)
        assertEquals(1f, line.alpha, 0f)
        assertTrue(fill.red > fill.green && fill.green > fill.blue)
        val sea = HudColors.altSeaFill(60)
        assertTrue(sea.blue > sea.red && sea.blue > sea.green)
        assertEquals(HudColors.AltSea.copy(alpha = sea.alpha), sea)
    }

    @Test
    fun densityFollowsTheSetting() {
        // 初期値 100%: 不透明
        assertEquals(100, NavSettings().altFillPct)
        assertEquals(1f, HudColors.altGroundFill(NavSettings().altFillPct).alpha, 0f)
        assertEquals(1f, HudColors.altSeaFill(100).alpha, 0f)
        // 20261212-D08: % がそのまま不透明度。茶も青も同じ（色の不透明度は 8 ビットに丸まる）
        for (pct in AltFill.CHOICES_PCT) {
            assertEquals(pct / 100f, AltFill.alpha(pct), 0f)
            assertEquals(HudColors.AltGround.copy(alpha = pct / 100f), HudColors.altGroundFill(pct))
            assertEquals(HudColors.AltSea.copy(alpha = pct / 100f), HudColors.altSeaFill(pct))
            assertEquals(HudColors.altGroundFill(pct).alpha, HudColors.altSeaFill(pct).alpha, 0f)
        }
        assertEquals(0.5f, AltFill.alpha(50), 0f)
        assertEquals(HudColors.AltGround.copy(alpha = 0.5f), HudColors.altGroundFill(50))
        assertEquals(HudColors.AltSea.copy(alpha = 0.5f), HudColors.altSeaFill(50))
        assertEquals(0f, AltFill.alpha(0), 0f)
        assertEquals(1f, AltFill.alpha(120), 0f)
        // 選べる値はボタンの不透明度と同じ。低いほど薄い（20% < 40% < 60% < 80% < 100%）
        assertEquals(NavSettings.OPACITY_CHOICES_PCT, AltFill.CHOICES_PCT)
        val g = AltFill.CHOICES_PCT.map { HudColors.altGroundFill(it).alpha }
        val s = AltFill.CHOICES_PCT.map { HudColors.altSeaFill(it).alpha }
        assertEquals(g.sorted(), g)
        assertEquals(s.sorted(), s)
        assertTrue(g.zipWithNext().all { (a, b) -> a < b })
        // 保存（共通の値）。読めない値は初期値、前の版の値（20〜100）は近い値
        assertEquals(40, SettingsCodec.decode(SettingsCodec.encode(NavSettings(altFillPct = 40))).altFillPct)
        assertEquals(100, SettingsCodec.decode(mapOf("settingsFormat" to "2", "altFillPct" to "x")).altFillPct)
        assertEquals(40, SettingsCodec.decode(mapOf("settingsFormat" to "2", "altFillPct" to "45")).altFillPct)
        assertTrue("altFillPct" in SettingsCodec.commonChanges(NavSettings(altFillPct = 20)))
    }
}
