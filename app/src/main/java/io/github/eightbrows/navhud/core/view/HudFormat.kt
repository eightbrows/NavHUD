package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.model.ReachInfo
import io.github.eightbrows.navhud.core.model.ReachReason
import io.github.eightbrows.navhud.core.settings.AglNegative
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** 画面に出す文字の整形。値がないときは "---"。 */
object HudFormat {
    const val NONE = "---"

    // 日付・時刻の書き方は、端末の言語によらず同じ
    private fun pattern(p: String): DateTimeFormatter = DateTimeFormatter.ofPattern(p, Locale.US)
    private val TIME = pattern("HH:mm:ss")
    private val DATE_TIME = pattern("yyyy-MM-dd HH:mm:ss")
    private val HM = pattern("H:mm")
    private val MONTH_DAY_HM = pattern("M/d H:mm")
    private val DATE_HM = pattern("yyyy-MM-dd H:mm")

    private fun format(ms: Long, zone: ZoneId, f: DateTimeFormatter): String = Instant.ofEpochMilli(ms).atZone(zone).format(f)

    /** 方位 "062°"。 */
    fun bearing(deg: Double?): String {
        if (deg == null) return NONE
        val d = deg.roundToInt().mod(360)
        return "%03d°".format(Locale.US, d)
    }

    fun bearing(deg: Float?): String = bearing(deg?.toDouble())

    /** 距離: 1km 未満は "850 m"、10km 未満は "1.17 km"、それ以上は "11.9 km"。 */
    fun distance(m: Double?): String = when {
        m == null -> NONE
        m < 1_000 -> "%.0f m".format(Locale.US, m)
        m < 10_000 -> "%.2f km".format(Locale.US, m / 1000)
        else -> "%.1f km".format(Locale.US, m / 1000)
    }

    /**
     * 距離環の文字: 1000m 未満は m の数字だけ（25 / 50 / 250）、以上は k（1k / 2.5k / 25k）。
     */
    fun ringLabel(m: Double): String =
        if (m < 1_000) plain(m) else plain(m / 1000) + "k"

    /** 距離の表示: "500m" / "1km" / "2.5km"。 */
    fun rangeStep(m: Double): String =
        if (m < 1_000) plain(m) + "m" else plain(m / 1000) + "km"

    /**
     * 縮尺の表示（操作列・設定画面）: 自機から1つ目の距離環の距離（縮尺の段の 1/2）。1km の段 → "500m"、5km → "2.5km"。
     * @param rangeM 縮尺の段（内部の値）[m]
     */
    fun rangeLabel(rangeM: Double): String = rangeStep(rangeM / 2)

    /** 小数点以下の余分な 0 を付けない数（12.50 → "12.5"、100.0 → "100"）。 */
    private fun plain(x: Double): String =
        java.math.BigDecimal.valueOf(x).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** 方位目盛りの文字: N / E / S / W、それ以外は 10 で割った数（ND の慣習）。 */
    fun compassLabel(deg: Int): String = when (deg.mod(360)) {
        0 -> "N"
        90 -> "E"
        180 -> "S"
        270 -> "W"
        else -> (deg.mod(360) / 10).toString()
    }

    fun speedKmh(mps: Float?): String = if (mps == null) NONE else "%.0f km/h".format(Locale.US, mps * 3.6)

    fun altitude(m: Double?): String = if (m == null) NONE else "%.0f m".format(Locale.US, m)

    /** 地上高の文字と、警告の色で出すか */
    data class AglText(val text: String, val warning: Boolean)

    /**
     * 地上高: m の整数（ALT と同じ書き方）。値がなければ "---"（どちらの設定でも）。m に丸めて 0 未満なら、
     * ZERO は "0 m"（ふつうの色）、SHOW は負の値のまま警告の色。0 ちょうど（-0.4 m などの丸めて 0 を含む）と正はふつうの色
     */
    fun agl(m: Double?, mode: AglNegative): AglText {
        if (m == null || !m.isFinite()) return AglText(NONE, false)
        val r = Math.round(m)
        return when {
            r >= 0 -> AglText("$r m", false)
            mode == AglNegative.ZERO -> AglText("0 m", false)
            else -> AglText("$r m", true)
        }
    }

    fun latLon(lat: Double?, lon: Double?): String =
        if (lat == null || lon == null) NONE else "%.5f, %.5f".format(Locale.US, lat, lon)

    fun time(ms: Long?, zone: ZoneId): String =
        if (ms == null) NONE else format(ms, zone, TIME)

    /** 日付と時刻 "2026-08-14 07:52:34" */
    fun dateTime(ms: Long, zone: ZoneId): String = format(ms, zone, DATE_TIME)

    /** 日付と時・分 "2026-11-04 9:30" */
    fun dateHm(ms: Long, zone: ZoneId): String = format(ms, zone, DATE_HM)

    /** 始まりと終わりの時・分: 同じ日なら "7:52"、日をまたぐなら "8/14 7:52" */
    fun span(startMs: Long, endMs: Long, zone: ZoneId): Pair<String, String> {
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val f = if (day(startMs) == day(endMs)) HM else MONTH_DAY_HM
        return format(startMs, zone, f) to format(endMs, zone, f)
    }

    private fun hms(sec: Long): String = "%d:%02d:%02d".format(Locale.US, sec / 3600, sec / 60 % 60, sec % 60)

    /** 長さ [ms] を H:MM:SS に */
    fun duration(ms: Long): String = hms(ms / 1000)

    /**
     * 到達の理由の 1 行（WP 一覧）の中身: 理由の種類・シークで飛ばした区間か・時刻・最接近の距離。
     * 文字（「真横 08:12:34 最接近 42 m」など）は画面の側で言語のリソースから組み立てる。
     * 手動は時刻だけ（最接近は null）。時刻は到達した Fix の時刻（REPLAY ではログの時刻）をローカル時刻で。
     */
    data class ReachLine(val reason: ReachReason, val viaSeek: Boolean, val time: String?, val closestM: String?)

    fun reach(r: ReachInfo, zone: ZoneId): ReachLine = ReachLine(
        reason = r.reason,
        viaSeek = r.viaSeek,
        time = r.timeMs?.let { time(it, zone) },
        closestM = r.closestM?.takeIf { r.reason != ReachReason.MANUAL && it.isFinite() }?.let { "%.0f".format(Locale.US, it) },
    )

    /** カウントダウン "+0:10:00" / "-0:05:00"。 */
    fun countdown(sec: Long?): String {
        if (sec == null) return NONE
        return (if (sec < 0) "-" else "+") + hms(abs(sec))
    }

    /**
     * V/S [m/min]: "+45 m/min"・"-15 m/min"・"0 m/min"。5 m/min 単位に丸め（Tuning.VS_DISPLAY_STEP_MPM。
     * 真ん中は 0 から遠い方。上りと下りで同じ丸め方）、上りは +、下りは - を付ける（0 は付けない）。
     * ±999 を超える値は ±999（数値の欄の幅）。値がなければ "---"
     */
    fun verticalSpeed(mpm: Double?): String {
        if (mpm == null || mpm.isNaN()) return NONE
        val max = Tuning.VS_DISPLAY_MAX_MPM.toLong()
        val step = Tuning.VS_DISPLAY_STEP_MPM
        val rounded = (abs(mpm) / step).roundToLong() * step
        val v = (if (mpm < 0) -rounded else rounded).coerceIn(-max, max)
        return when {
            v > 0 -> "+$v m/min"
            v < 0 -> "$v m/min"
            else -> "0 m/min"
        }
    }
}
