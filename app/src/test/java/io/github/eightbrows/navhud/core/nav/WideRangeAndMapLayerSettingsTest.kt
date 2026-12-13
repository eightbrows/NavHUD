package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.settings.editPreset
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

/**
 * 20261017-D02: 縮尺の段 R1 50 km・100 km（ピンチ・＋/−・保存）。
 * 背景地図のレイヤの設定のテストは、20261018-D04 で設定の形を作り直したので MapItemSettingsTest に移した。
 */
class WideRangeAndMapLayerSettingsTest {

    private val all = RangeAuto.ALL_STEPS_KM

    @Test
    fun pinchAndButtonsReachTheNewWideSteps() {
        // 使う段を全部（12 段）にして、R1 25 km（50 km の段）から
        val e = NavEngine(NavSettings().editPreset { it.copy(rangeStepsKm = all, initialRangeKm = 50.0, autoRange = false) }, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        assertEquals(50_000.0, e.state.rangeM, 0.0)
        // ピンチで広域へ 2 段: R1 100 km（200 km の段）。その先は止まる
        assertEquals(200_000.0, e.zoomBy(-2).rangeM, 0.0)
        assertEquals(200_000.0, e.zoomOut().rangeM, 0.0)
        // ＋ で 1 段詳細へ: R1 50 km
        assertEquals(100_000.0, e.zoomIn().rangeM, 0.0)
        assertEquals(50_000.0, e.zoomBy(1).rangeM, 0.0)
        // 使う段が R1 25 km まで（20261024-D09 までの初期値）でも、ピンチなら R1 100 km（200 km の段）まで行ける（20261024-D04）。＋ / − は使う段だけ
        val d = NavEngine(io.github.eightbrows.navhud.core.TestSettings.BEFORE_1025_D01.editPreset { it.copy(initialRangeKm = 50.0, autoRange = false) }, ZoneId.of("Asia/Tokyo"), SourceKind.REPLAY)
        assertEquals(50_000.0, d.zoomOut().rangeM, 0.0)
        assertEquals(200_000.0, d.zoomBy(-3).rangeM, 0.0)
        assertEquals(50_000.0, d.zoomIn().rangeM, 0.0)
    }

    @Test
    fun savedStepsAndLimitsWithTheNewStepsAreReadBack() {
        val s = NavSettings().editPreset { it.copy(rangeStepsKm = all, initialRangeKm = 100.0, autoMaxRangeKm = 200.0) }
        val back = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(all, back.activePreset.rangeStepsKm)
        assertEquals(100.0, back.activePreset.initialRangeKm, 0.0)
        assertEquals(200.0, back.activePreset.autoMaxRangeKm, 0.0)
        // 前の版で保存した使う段（R1 25 km までの 10 段）は、そのまま読む（新しい段は入らない）
        val old = mapOf("rangeStepsKm" to "0.05,0.1,0.2,0.5,1.0,2.0,5.0,10.0,20.0,50.0")
        assertEquals(all.take(10), SettingsCodec.decode(old).activePreset.rangeStepsKm)
        // 段の一覧にない値（例: 300 km）は捨てる
        assertEquals(listOf(50.0, 200.0), SettingsCodec.decode(mapOf("rangeStepsKm" to "50.0,200.0,300.0")).activePreset.rangeStepsKm)
    }
}
