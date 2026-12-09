package io.github.eightbrows.navhud.core.io

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 設定ファイル（20261209-D04。SPEC §5.7）。Android に依存しない。
 *
 * 「自分の設定」（今までの保存の設定）のほかに、設定ファイルを 10 個まで端末の中（アプリの領域）に持つ。
 * 中身は SettingsCodec.encode の形（初期値から変えた所だけ。プリセットの値と共通の値）と、名前・コメント。
 * 書き出し（JSON。共有メニューでファイルとして送る）と読み込み（Android のファイル選択で選んだファイル）も同じ形の JSON。
 */

/**
 * 書き出したときの情報（読み込んだファイルにだけある。端末の中で作った設定ファイル（複製）は空）。
 * travelMode は書き出したときに使っていた移動のプリセット（読み込んでも切り替えない。見るだけ）
 */
data class SettingsFileSource(
    val appVersion: String? = null,
    val exportedAt: String? = null,
    val travelMode: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val androidVersion: String? = null,
)

/** 設定ファイルの中身。values は保存の形 2 の名前と文字（初期値から変えた所だけ。settingsFormat・travelMode は入れない） */
data class SettingsFileDoc(
    val name: String,
    val comment: String,
    val values: Map<String, String>,
    val source: SettingsFileSource = SettingsFileSource(),
)

/** 読み込めなかった理由（読まずに止める） */
enum class SettingsFileError {
    /** 大きすぎる（SettingsFileJson.MAX_BYTES を超える） */
    TOO_LARGE,

    /** JSON でない（文字として読めない・JSON の形でない・いちばん外がオブジェクトでない） */
    NOT_JSON,

    /** NavHUD の設定ファイルでない・形式の番号が分からない */
    UNKNOWN_FORMAT,
}

sealed interface SettingsFileRead {
    data class Ok(val doc: SettingsFileDoc) : SettingsFileRead
    data class Error(val reason: SettingsFileError) : SettingsFileRead
}

/**
 * 設定ファイルの JSON（書き出し・読み込み・端末の中の保存で同じ形）:
 * ```
 * { "kind": "NavHUD-settings", "fileFormat": 1, "name": "…", "comment": "…",
 *   "appVersion": "20261209-D04", "exportedAt": "2026-12-09T13:05:00+09:00", "travelMode": "CAR",
 *   "device": { "manufacturer": "…", "model": "…", "androidVersion": "14" },
 *   "settings": { "settingsFormat": "2", "car.predictRings": "true", … } }
 * ```
 * 入れないもの: 最後の位置・最近開いたファイル・WP や記録のファイルの名前やパス・INPUT・設定画面の閉じた欄やスクロール位置・表示言語
 * （どれも NavSettings の外。settings に入るのは SettingsCodec.encode の名前だけ）
 */
object SettingsFileJson {
    const val KIND = "NavHUD-settings"
    const val FILE_FORMAT = 1L

    /** 読み込むファイルの大きさの上限 [バイト]（変えた所を全部入れても 20 KB ほど） */
    const val MAX_BYTES = 256 * 1024

    /** 先頭の BOM（読み飛ばす） */
    private val BOM = 0xFEFF.toChar().toString()

    fun write(doc: SettingsFileDoc): String {
        val src = doc.source
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"kind\": ").append(q(KIND)).append(",\n")
        sb.append("  \"fileFormat\": ").append(FILE_FORMAT).append(",\n")
        sb.append("  \"name\": ").append(q(doc.name)).append(",\n")
        sb.append("  \"comment\": ").append(q(doc.comment)).append(",\n")
        src.appVersion?.let { sb.append("  \"appVersion\": ").append(q(it)).append(",\n") }
        src.exportedAt?.let { sb.append("  \"exportedAt\": ").append(q(it)).append(",\n") }
        src.travelMode?.let { sb.append("  \"travelMode\": ").append(q(it)).append(",\n") }
        if (src.manufacturer != null || src.model != null || src.androidVersion != null) {
            val dev = listOfNotNull(
                src.manufacturer?.let { "\"manufacturer\": ${q(it)}" },
                src.model?.let { "\"model\": ${q(it)}" },
                src.androidVersion?.let { "\"androidVersion\": ${q(it)}" },
            )
            sb.append("  \"device\": { ").append(dev.joinToString(", ")).append(" },\n")
        }
        sb.append("  \"settings\": {")
        val entries = (mapOf("settingsFormat" to "2") + doc.values).entries
        entries.forEachIndexed { i, (k, v) ->
            sb.append(if (i == 0) "\n" else ",\n").append("    ").append(q(k)).append(": ").append(q(v))
        }
        sb.append("\n  }\n}\n")
        return sb.toString()
    }

    /** バイト列を読む（大きさ・JSON・形式の番号を確かめる）。値の中身（知らない項目・範囲の外）は SettingsCodec.importIssues で見る */
    fun read(bytes: ByteArray): SettingsFileRead {
        if (bytes.size > MAX_BYTES) return SettingsFileRead.Error(SettingsFileError.TOO_LARGE)
        val text = runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString() }.getOrNull()
            ?.removePrefix(BOM) ?: return SettingsFileRead.Error(SettingsFileError.NOT_JSON)
        val root = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return SettingsFileRead.Error(SettingsFileError.NOT_JSON)
        if (root["kind"] != KIND || (root["fileFormat"] as? Long) != FILE_FORMAT) return SettingsFileRead.Error(SettingsFileError.UNKNOWN_FORMAT)
        val settings = root["settings"] as? Map<*, *> ?: return SettingsFileRead.Error(SettingsFileError.UNKNOWN_FORMAT)
        // 値は文字にする（数・true / false もそのまま文字に。null・配列・オブジェクトは読めない値として文字のまま渡す）
        val values = LinkedHashMap<String, String>()
        for ((k, v) in settings) {
            val key = k as? String ?: continue
            if (key == "settingsFormat") continue
            values[key] = when (v) {
                is String -> v
                null -> "null"
                else -> v.toString()
            }
        }
        val device = root["device"] as? Map<*, *>
        fun str(m: Map<*, *>?, k: String) = (m?.get(k) as? String)
        return SettingsFileRead.Ok(
            SettingsFileDoc(
                name = SettingsFileNames.cleanName(str(root, "name").orEmpty()),
                comment = SettingsFileNames.cleanComment(str(root, "comment").orEmpty()),
                values = values,
                source = SettingsFileSource(
                    appVersion = str(root, "appVersion"),
                    exportedAt = str(root, "exportedAt"),
                    travelMode = str(root, "travelMode"),
                    manufacturer = str(device, "manufacturer"),
                    model = str(device, "model"),
                    androidVersion = str(device, "androidVersion"),
                ),
            ),
        )
    }

    /** JSON の文字（" と \ と制御文字を逃がす） */
    private fun q(s: String): String {
        val b = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '"' -> b.append("\\\"")
                '\\' -> b.append("\\\\")
                '\n' -> b.append("\\n")
                '\r' -> b.append("\\r")
                '\t' -> b.append("\\t")
                else -> if (c < ' ') b.append(String.format(java.util.Locale.US, "\\u%04x", c.code)) else b.append(c)
            }
        }
        return b.append('"').toString()
    }
}

/** 設定ファイルの名前・コメントの決まり */
object SettingsFileNames {
    /** 「自分の設定」のほかに持てる設定ファイルの数 */
    const val MAX_FILES = 10

    /** 名前の長さの上限 [字]（改行は入れない） */
    const val NAME_MAX = 40

    /** コメントの長さの上限 [字]（改行は入れてよい） */
    const val COMMENT_MAX = 500

    /** 一覧に出すコメントの長さ [字]（最初の 1 行の初めから） */
    const val PREVIEW_CHARS = 30

    /** 名前: 改行・前後の空白を取り、NAME_MAX 字まで */
    fun cleanName(name: String): String = cut(name.replace(Regex("[\\r\\n\\t]+"), " ").trim(), NAME_MAX)

    /** コメント: COMMENT_MAX 字まで（改行はそのまま。\r\n は \n に） */
    fun cleanComment(comment: String): String = cut(comment.replace("\r\n", "\n").replace('\r', '\n'), COMMENT_MAX)

    /**
     * 一覧に出すコメント: 最初の 1 行の初めの PREVIEW_CHARS 字まで。省いた分がある（1 行目が長い・2 行目から先に文字がある）ときは「…」を付ける
     */
    fun preview(comment: String): String {
        val lines = comment.split('\n')
        val first = lines.first().trimEnd()
        val head = cut(first, PREVIEW_CHARS)
        val more = head.length < first.length || lines.drop(1).any { it.isNotBlank() }
        return if (more) head + "…" else head
    }

    /** 同じ名前がすでにあるときは「名前 (2)」「名前 (3)」…（空いているいちばん小さい番号） */
    fun unique(name: String, existing: Collection<String>): String {
        if (name !in existing) return name
        var n = 2
        while ("$name ($n)" in existing) n++
        return "$name ($n)"
    }

    /** 書き出すファイルの名前: NavHUD_settings_<名前>_<yyyyMMdd-HHmm>.json（名前のファイルに使えない文字・空白は _） */
    fun exportFileName(name: String, at: LocalDateTime): String {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\s\\p{Cntrl}]+"), "_").trim('_').ifEmpty { "settings" }
        return "NavHUD_settings_${cut(safe, NAME_MAX)}_${at.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.json"
    }

    /** n 字まで（サロゲートの組を分けない） */
    private fun cut(s: String, n: Int): String {
        if (s.codePointCount(0, s.length) <= n) return s
        return s.substring(0, s.offsetByCodePoints(0, n))
    }
}
