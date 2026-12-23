package io.github.eightbrows.navhud.core.settings

import io.github.eightbrows.navhud.core.StudyTest
import io.github.eightbrows.navhud.core.nav.MapRange
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.sound.WpSoundSlot
import org.junit.Test
import org.junit.experimental.categories.Category
import java.io.File
import java.security.MessageDigest

/**
 * 調べ用: 保存の文字のマップを、いろいろな値で読んで書き戻した結果を書き出す（app/build/settings_codec_dump/dump.txt）。
 * 前の版の木で同じテストを動かして、ファイルを比べる（設定の持ち方・読み書きの作りを変えても、保存と画面の数え方が変わっていないことの確かめ）。
 * 1 行: 入力（どの名前をどの値にしたか・移動のプリセット・形 2 か）と、書き戻した保存（encode）・全部の値（fullValues）のハッシュ・
 * 選んでいるプリセットの値のハッシュ・プリセットごとの変えた所の数・共通の変えた所の数・変えた項目（絞り込み）・読めない項目（importIssues）
 */
@Category(StudyTest::class)
class SettingsCodecDumpTest {
    private companion object {
        /** 20261216-D09 でなくした標高プロファイルの値の名前（前の ProfileSize） */
        val OLD_PROFILE_SIZES = listOf("OFF", "SMALL", "MEDIUM", "LARGE")
    }

    private fun sha(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    /** 名前の値の候補（その名前の初期値の形で選ぶ。範囲の外・読めない値も入れる） */
    private fun candidates(key: String, def: String): List<String> {
        // 20261216-D09 でなくした標高プロファイルの値の名前も、前と同じ所に残す（候補を前の版の書き出しとそろえる）
        val enumNames = ((DisplayMode.entries + ColorTheme.entries + OwnshipPosition.entries + TrackColor.entries + AglNegative.entries).map { it.name } +
            OLD_PROFILE_SIZES + (HeadingMethod.entries + PredictRingStyle.entries + WpRingMode.entries + MapRange.entries + TravelMode.entries).map { it.name })
            .distinct()
        return when {
            // WP の音の枠（20261223-D06 から）
            WpSoundSlot.decode(def) != null -> listOf("ON:500:MARKER_MIDDLE", "OFF:20000:VOICE_10", "ON:PASSED:PASSED_CHORD", "OFF:PASSED:VOICE_100", "ON:15:VOICE_10", "nope")
            def == "true" || def == "false" -> listOf(if (def == "true") "false" else "true", "yes")
            ',' in def || key.endsWith("rangeStepsKm") -> listOf("0.5,1,2.5", "100,25,2.5,2.5", "7,abc", "", def.split(',').reversed().joinToString(","))
            def.toDoubleOrNull() != null -> {
                val pool = listOf("0", "1", "2", "3", "4", "5", "6", "8", "10", "12", "15", "20", "25", "30", "40", "50", "60", "75", "80",
                    "100", "120", "125", "150", "200", "250", "300", "500", "1000", "0.5", "1.5", "2.5", "0.65", "0.7", "1.3", "-1", "-5", "99999", "abc", "NaN")
                val h = key.hashCode().let { if (it < 0) -it else it }
                (0 until 6).map { pool[(h + it * 7) % pool.size] } + listOf("-1", "abc", (def.toDouble() * 2).toString())
            }
            else -> enumNames + "nope"
        }.filter { it != def }.distinct()
    }

    /** fullValues の名前（表は car.mapItems.MOTORWAY）を、保存の名前と値（car.mapItems = MOTORWAY:値）にする */
    private fun savedPair(k: String, v: String): Pair<String, String> {
        for (t in listOf("mapItems", "landmarkItems")) {
            val i = k.indexOf(".$t.")
            if (i >= 0) return k.substring(0, i + 1 + t.length) to "${k.substring(i + 2 + t.length)}:$v"
        }
        return k to v
    }

    private fun line(id: String, m: Map<String, String>, format2: Boolean): String {
        val input = if (format2) m + (SettingsCodec.KEY_FORMAT to SettingsCodec.FORMAT) else m
        val s = SettingsCodec.decode(input)
        val enc = SettingsCodec.encode(s).toSortedMap().entries.joinToString(";") { "${it.key}=${it.value}" }
        val full = sha(SettingsCodec.fullValues(s).entries.joinToString("\n") { "${it.key}=${it.value}" })
        val act = s.activePreset
        val active = sha(act.toString())
        val counts = TravelMode.entries.joinToString(",") { "${it.name}:${s.changedCount(it)}" }
        val common = s.commonChangedCount()
        val changed = SettingsFilter.changedItems(s, LanguageMode.SYSTEM, false).map { it.name }.sorted().joinToString(",")
        val issues = if (format2) SettingsCodec.importIssues(m).joinToString(",") { "${it.key}=${it.value}>${it.used}" } else "-"
        return "$id | E $enc | F $full | A $active | C $counts | K $common | X $changed | I $issues"
    }

    /**
     * 名前と初期値（fullValues）。20261216-D09 でなくした標高プロファイル（各プリセットの profileSize、初期値 OFF）も、前と同じ所
     * （プリセットの値のいちばん後ろ、地図の表の前）に入れる: 読み飛ばすことを確かめ、行を前の版の書き出しとそろえる。
     * 20261216-D10 でなくした予測の線の 5 つも同じように、前と同じ所（予測の距離環の前）に入れる
     */
    private fun names(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in SettingsCodec.fullValues(NavSettings())) {
            if (isNew1219(k) || isNew1223(k) || isNewBrightness(k) || isNewSound(k)) continue
            val i = k.indexOf("mapItems.")
            if (i > 0) k.substring(0, i).let { pre -> if ("${pre}profileSize" !in out) out["${pre}profileSize"] = "OFF" }
            // 20261216-D10 でなくした予測の線の 5 つ（前は予測の距離環の前。初期値は前の版の値）
            if (k.endsWith(".predictRings")) {
                val pre = k.removeSuffix("predictRings")
                out[pre + "predictLine"] = "false"
                out[pre + "predictResponse"] = "3"
                out[pre + "predictTurnSmoothSec"] = "4"
                out[pre + "predictTurnDecaySec"] = "2.0"
                out[pre + "predictLengthSec"] = when (pre) { "walk." -> "10"; "air." -> "60"; else -> "30" }
            }
            out[k] = v
        }
        return out
    }

    /** 20261219-D01 に足した保存の名前か */
    private fun isNew1219(k: String) = k.endsWith(".autoWiden") || k.startsWith("seekStep")

    /** 20261223-D03 に足した保存の名前か（止めた後も点けておく時間） */
    private fun isNew1223(k: String) = k == "keepScreenAfterMin"

    /** 20261223-D05 に足した保存の名前か（画面の明るさ 1・2） */
    private fun isNewBrightness(k: String) = k.startsWith("screenBrightness")

    /** 20261223-D06 に足した保存の名前か（WP の音） */
    private fun isNewSound(k: String) = k.startsWith("wpSound")

    @Test
    fun dumpReadAndWriteBack() {
        val out = StringBuilder()
        val base = names()
        val modes = TravelMode.entries
        var i = 0
        out.appendLine(line("empty", emptyMap(), true))
        out.appendLine(line("empty-legacy", emptyMap(), false))
        for ((k, def) in base) {
            for (v in candidates(k, def)) {
                val mode = modes[i % modes.size]
                val (sk, sv) = savedPair(k, v)
                val m = mapOf(sk to sv, "travelMode" to mode.name)
                out.appendLine(line("$sk=$sv @${mode.name}", m, true))
                // 前の形（頭のない名前）でも読む（共通の値と、全体の値だった縮尺など）
                if ('.' !in sk) out.appendLine(line("legacy $sk=$sv", mapOf(sk to sv), false))
                i++
            }
        }
        // 2 つ以上の名前を一緒に変えた組（カスタムの元・コピー、同じ値に戻したもの）
        for (c in 1..3) for (b in listOf("CAR", "WALK", "AIR", "x")) {
            val m = mapOf("custom$c.base" to b, "custom$c.copied" to "true", "custom$c.reachRadiusM" to "50", "travelMode" to "CUSTOM$c")
            out.appendLine(line("custom$c base=$b", m, true))
        }
        out.appendLine(line("hold", mapOf("car.holdEnterKmh" to "9", "car.holdExitKmh" to "10", "walk.holdEnterKmh" to "3", "travelMode" to "WALK"), true))
        out.appendLine(line("old-wp-ring", mapOf("car.predictWpRing" to "true", "walk.predictWpCenterRing" to "true", "travelMode" to "WALK"), true))
        out.appendLine(line("legacy-custom", mapOf("travelMode" to "CUSTOM", "reachRadiusM" to "30", "rangeStepsKm" to "1,5,25"), false))
        out.appendLine(line("legacy-flat", mapOf("reachRadiusM" to "30", "rangeStepsKm" to "1,5,25", "colorTheme" to "AMBER"), false))
        // 20261219-D01 に足した名前（巡航時の広域拡張の ON / OFF・コマ送りの 2 つ）と、前の「広域を広げる速さ」の OFF の読み替え: 前の版の行とそろえるため、いちばん後ろ
        for ((k, def) in SettingsCodec.fullValues(NavSettings()).filterKeys(::isNew1219)) for (v in candidates(k, def)) {
            out.appendLine(line("$k=$v", mapOf(k to v, "travelMode" to (SettingsCodec.splitKey(k).first ?: TravelMode.CAR).name), true))
        }
        for ((pre, mode) in listOf("car." to "CAR", "walk." to "WALK", "air." to "AIR", "custom1." to "CUSTOM1")) for (v in listOf("0", "100")) {
            out.appendLine(line("${pre}autoWidenKmh=$v (1219)", mapOf("${pre}autoWidenKmh" to v, "travelMode" to mode), true))
        }
        for (added in listOf(::isNew1223, ::isNewBrightness, ::isNewSound)) for ((k, def) in SettingsCodec.fullValues(NavSettings()).filterKeys(added)) for (v in candidates(k, def)) {
            out.appendLine(line("$k=$v", mapOf(k to v, "travelMode" to TravelMode.CAR.name), true))
        }
        // 20261223-D06 の WP の音の枠の名前（読まずに捨てる）: いちばん後ろ
        for (k in SettingsCodec.OLD_SOUND_SLOT_KEYS) out.appendLine(line("$k=ON:1000:VOICE_1000", mapOf(k to "ON:1000:VOICE_1000", "travelMode" to "CAR"), true))
        val dir = File("build/settings_codec_dump").apply { mkdirs() }
        File(dir, "dump.txt").writeText(out.toString())
        println("settings codec dump: ${out.lines().size - 1} lines")
    }
    /**
     * 絞り込みのタグ・NEW の版・変えた項目で見る項目・項目ごとのプリセットの値の数・保存の名前の見分けを書き出す（structure.txt。
     * 設定の表（SettingsTable）から作るようにしたときに、前と同じかを比べる）
     */
    @Test
    fun dumpStructure() {
        val out = StringBuilder()
        for ((t, items) in SettingsFilter.TAG_ITEMS.toSortedMap()) out.appendLine("tag $t: ${items.map { it.name }.sorted()}")
        for ((k, v) in SettingsFilter.INTRODUCED.toSortedMap()) out.appendLine("since $k: $v")
        out.appendLine("values: ${SettingsFilter.VALUE_ITEMS.map { it.name }.sorted()}")
        for ((k, v) in SettingsFilter.PRESET_FIELDS.toSortedMap()) out.appendLine("preset $k: ${v.size}")
        out.appendLine("presetFields: ${PresetFields.ALL.size}")
        val names = SettingsCodec.fullValues(NavSettings()).keys + listOf(
            "colorTheme", "autoZoomInDistRatio", "holdEnterSpeedMps", "holdExitSpeedMps", "sourceMode", "maxGpsBearingAccDeg", "landmarks",
            "mapLineWidth", "mapLineBrightness", "ringBrightnessLevel", "ringLineBrightnessLevel", "rateWindowSec", "autoOpenLastList",
            "car.avgHeadingLine", "walk.predictWpRing", "settingsFormat", "travelMode", "mapItems", "landmarkItems", "lastLat", "nope",
            // 20261216-D09 でなくした標高プロファイル・20261216-D10 でなくした予測の線
            "profileSize", "car.profileSize", "walk.predictLine", "car.predictLengthSec",
        )
        for (n in names.sorted()) out.appendLine("key $n: ${SettingsCodec.isSettingsKey(n)} ${SettingsCodec.isObsoleteKey(n)}")
        val dir = File("build/settings_codec_dump").apply { mkdirs() }
        File(dir, "structure.txt").writeText(out.toString())
    }
}
