package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.model.Fix
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 軌跡の記録のファイルの形（20261216-D04）。列は時刻・緯度・経度・高度の 4 つだけで、列名と時刻の書き方は track.csv（GpsLogger の CSV）と同じ:
 * `utc_iso8601,latitude,longitude,altitude_ellipsoid_m`（時刻は「2026-12-16T00:41:05.000Z」の形。UTC・ミリ秒まで）。
 * 読むのは今の TrackCsv（緯度・経度と、epoch_ms か utc_iso8601 があれば読める）。Android に依存しない。
 *
 * 緯度・経度・高度は、Fix の値を読み直して同じ値になる一番短い 10 進の形で書く（丸めない。指数の形にしない）。高度がなければ空。
 * 区切りはカンマ、改行は LF
 */
object RecordCsv {

    const val HEADER = "utc_iso8601,latitude,longitude,altitude_ellipsoid_m"

    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    /** 1 点の行（改行なし） */
    fun line(fix: Fix): String =
        TIME.format(Instant.ofEpochMilli(fix.timeMs)) + "," + num(fix.lat) + "," + num(fix.lon) + "," + (fix.altRawM?.let(::num) ?: "")

    /** 読み直して同じ値になる一番短い 10 進の形（指数の形にしない） */
    private fun num(v: Double): String = BigDecimal(v.toString()).toPlainString()
}
