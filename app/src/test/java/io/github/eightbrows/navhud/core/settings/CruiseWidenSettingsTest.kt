package io.github.eightbrows.navhud.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 20261219-D01: 巡航時の広域拡張の ON / OFF と、前の版の「広域を広げる速さ」の OFF（0）の読み替え（OFF → 機能 OFF・速さは初期値、
 * ほかの速さ → 機能 ON・速さはそのまま）。再生の欄のコマ送りの 2 つの読み書き
 */
class CruiseWidenSettingsTest {

    /** 前の版の保存（どのプリセットも。custom1 は歩行・custom2 は航空機が元） */
    private val old = mapOf(
        "settingsFormat" to "2", "travelMode" to "CAR", "predictRingOrder" to "2",
        "custom1.base" to "WALK", "custom2.base" to "AIR", "custom3.base" to "CAR",
    )

    private val prefixes = listOf("car.", "walk.", "air.", "custom1.", "custom2.", "custom3.")

    /** プリセットごとの初期値の速さ（prefixes の順） */
    private val defaultKmh = listOf(60, 15, 150, 15, 150, 60)

    private fun NavSettings.widen() = TravelMode.entries.map { presetOf(it).run { autoWiden to autoWidenKmh } }

    @Test
    fun defaultIsOnForEveryPreset() {
        assertEquals(defaultKmh.map { true to it }, SettingsCodec.decode(old).widen())
        assertTrue(SettingsCodec.encode(SettingsCodec.decode(old)).keys.none { it.contains("autoWiden") })
    }

    @Test
    fun speedOffInAnOldSaveBecomesFeatureOffWithTheDefaultSpeed() {
        // 全部のプリセットで OFF にしていた保存。ほかの 3 つの値はそのまま
        val saved = old + prefixes.associate { "${it}autoWidenKmh" to "0" } + ("car.autoWidenSteps" to "3") + ("walk.autoWidenBackSec" to "30")
        val s = SettingsCodec.decode(saved)
        assertEquals(defaultKmh.map { false to it }, s.widen())
        assertEquals(3, s.carPreset.autoWidenSteps)
        assertEquals(30, s.walkPreset.autoWidenBackSec)
        // 保存し直すと、新しい名前の OFF だけになり（速さは初期値なので書かない）、読み直しても同じ
        val enc = SettingsCodec.encode(s)
        for (p in prefixes) {
            assertEquals(p, "false", enc["${p}autoWiden"])
            assertFalse(p, "${p}autoWidenKmh" in enc)
        }
        assertEquals(s, SettingsCodec.decode(enc))
        // ON に戻すと、初期値の速さで動く（変えた所でなくなる）
        val on = s.editPreset { it.copy(autoWiden = true) }
        assertEquals(60, on.carPreset.autoWidenKmh)
        assertFalse("car.autoWiden" in SettingsCodec.encode(on))
    }

    @Test
    fun otherSpeedsInAnOldSaveStayAndTheFeatureIsOn() {
        for (v in NavSettings.AUTO_WIDEN_KMH_CHOICES) for ((i, p) in prefixes.withIndex()) {
            val s = SettingsCodec.decode(old + ("${p}autoWidenKmh" to "$v"))
            assertEquals("$p $v", true to v, s.widen()[i])
            // ほかのプリセットは変わらない
            assertEquals(defaultKmh.map { true to it }.filterIndexed { j, _ -> j != i }, s.widen().filterIndexed { j, _ -> j != i })
        }
        // 読めない速さは OFF とみなさない（初期値の速さで ON）
        for (v in listOf("x", "-1", "", "55")) assertEquals(v, true to 60, SettingsCodec.decode(old + ("car.autoWidenKmh" to v)).widen()[0])
    }

    @Test
    fun theNewNameWins() {
        // 新しい名前があれば、それを使う（速さが 0 でも）
        for (on in listOf(true, false)) {
            val s = SettingsCodec.decode(old + mapOf("car.autoWiden" to "$on", "car.autoWidenKmh" to "0"))
            assertEquals(on to 60, s.widen()[0])
        }
        assertEquals(false to 80, SettingsCodec.decode(old + mapOf("car.autoWiden" to "false", "car.autoWidenKmh" to "80")).widen()[0])
    }

    @Test
    fun oldSettingsFileWithSpeedOffHasNoUnreadableItem() {
        // 設定ファイル: 速さ OFF は機能の OFF に移して読むので、読めない項目には数えない。ほかの読めない値は今までどおり
        assertEquals(emptyList<SettingsCodec.ImportIssue>(), SettingsCodec.importIssues(old + ("walk.autoWidenKmh" to "0") + ("car.autoWidenKmh" to "80")))
        assertEquals(
            listOf(SettingsCodec.ImportIssue("car.autoWidenKmh", "55", "60")),
            SettingsCodec.importIssues(old + ("car.autoWidenKmh" to "55")),
        )
        // 違いの画面: 機能の ON / OFF の 1 行だけ
        val off = SettingsCodec.decode(old + ("car.autoWidenKmh" to "0"))
        assertEquals(listOf(SettingsCodec.DiffRow(TravelMode.CAR, "autoWiden", "true", "false")), SettingsCodec.diff(SettingsCodec.decode(old), off))
    }

    @Test
    fun boxIsDimmedWhenOff() {
        assertEquals(SettingsOutline.AUTO_WIDEN_ITEMS, SettingsOutline.boxItems(SettingKey.AUTO_WIDEN_GROUP))
        assertTrue(SettingsOutline.AUTO_WIDEN_ITEMS.none { SettingsOutline.autoWidenDimmed(it, on = true) })
        // OFF: ON / OFF のほかの 4 項目を薄くする
        assertEquals(SettingsOutline.AUTO_WIDEN_ITEMS.drop(1), SettingsOutline.AUTO_WIDEN_ITEMS.filter { SettingsOutline.autoWidenDimmed(it, on = false) })
        assertEquals(SettingKey.AUTO_WIDEN, SettingsOutline.AUTO_WIDEN_ITEMS.first())
    }

    @Test
    fun seekStepSettingsAreSavedAndRead() {
        assertEquals(800 to 5, SettingsCodec.decode(old).run { seekStepPressMs to seekStepSec })
        for (ms in NavSettings.SEEK_STEP_PRESS_CHOICES_MS) for (sec in NavSettings.SEEK_STEP_CHOICES_SEC) {
            val s = NavSettings(seekStepPressMs = ms, seekStepSec = sec)
            val enc = SettingsCodec.encode(s)
            assertEquals(s, SettingsCodec.decode(enc))
            assertEquals("$ms".takeIf { ms != 800 }, enc["seekStepPressMs"])
            assertEquals("$sec".takeIf { sec != 5 }, enc["seekStepSec"])
        }
        // 選べない値は初期値
        for (bad in listOf("0", "700", "x", "-1")) {
            assertEquals(bad, 800 to 5, SettingsCodec.decode(old + mapOf("seekStepPressMs" to bad, "seekStepSec" to bad)).run { seekStepPressMs to seekStepSec })
        }
    }
}
