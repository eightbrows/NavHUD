package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.model.Fix
import java.io.InputStream
import java.time.Instant

/**
 * 読んだ track.csv。resumeElapsedNs は一時停止からの再開点（gap_before=true の点）の経過時間 [ns]（歩数の区間の境目。
 * 列がない・経過時間がない点は入れない）
 */
data class TrackParseResult(val fixes: List<Fix>, val skippedLines: Int, val resumeElapsedNs: List<Long> = emptyList())

/**
 * GPSロガーのトラックCSV（track.csv 形式）を読む。
 * 列はヘッダ名で引くので、列順の違い・追加列・末尾列の欠けに強い。
 * 必須項目が読めない行はスキップして数える。空行は数えない。
 */
object TrackCsv {

    fun parse(input: InputStream): TrackParseResult =
        input.bufferedReader(Charsets.UTF_8).useLines { parse(it) }

    fun parse(text: String): TrackParseResult = parse(text.lineSequence())

    fun parse(lines: Sequence<String>): TrackParseResult {
        val csv = CsvTable.of(lines) ?: return TrackParseResult(emptyList(), 0)
        val point = PointColumns(csv)
        val iAlt = csv.column("altitude_ellipsoid_m")
        val iSpeed = csv.column("speed_mps")
        val iBearing = csv.column("bearing_deg")
        val iBearingAcc = csv.column("bearing_acc_deg")
        val iHorizAcc = csv.column("horizontal_acc_m")
        // 歩数との時刻合わせに使う。列がない・読めない点は null
        val iElapsed = csv.column("elapsed_realtime_ns")
        // 一時停止からの再開点（歩数の区間の境目）
        val iGap = csv.column("gap_before")

        val fixes = ArrayList<Fix>()
        val resumes = ArrayList<Long>()
        var skipped = 0
        for (r in csv.rows()) {
            val lat = point.lat(r)
            val lon = point.lon(r)
            val time = point.timeMs(r)
            if (lat == null || lon == null || time == null) {
                skipped++
                continue
            }

            val speed = r.float(iSpeed)
            val bearingValid = if (iBearingAcc != null) {
                r.float(iBearingAcc)?.let { it > 0f } ?: false
            } else {
                speed == null || speed > 0f
            }

            val elapsedNs = r.long(iElapsed)
            fixes += Fix(
                timeMs = time,
                lat = lat,
                lon = lon,
                altRawM = r.double(iAlt),
                speedMps = speed,
                bearingDeg = if (bearingValid) r.float(iBearing) else null,
                horizAccM = r.float(iHorizAcc),
                bearingAccDeg = if (bearingValid) r.float(iBearingAcc) else null,
                elapsedNs = elapsedNs,
            )
            if (r.str(iGap).equals("true", ignoreCase = true)) elapsedNs?.let { resumes += it }
        }
        return TrackParseResult(fixes, skipped, resumes)
    }

    /**
     * 概要だけを数える（zip のセッション一覧用）。Fix は作らない。
     * 読める行の決まりは parse と同じ（緯度・経度・時刻が読める行だけを数える）。
     */
    fun summarize(lines: Sequence<String>): TrackSummary {
        val csv = CsvTable.of(lines) ?: return TrackSummary(0, 0, null, null)
        val point = PointColumns(csv)
        var points = 0
        var skipped = 0
        var start: Long? = null
        var end: Long? = null
        for (r in csv.rows()) {
            val time = point.timeMs(r)
            if (point.lat(r) == null || point.lon(r) == null || time == null) {
                skipped++
                continue
            }
            points++
            start = start?.let { minOf(it, time) } ?: time
            end = end?.let { maxOf(it, time) } ?: time
        }
        return TrackSummary(points, skipped, start, end)
    }

    /** どの点にも要る値（緯度・経度・時刻）の列 */
    private class PointColumns(csv: CsvTable) {
        private val iLat = csv.column("latitude")
        private val iLon = csv.column("longitude")
        private val iEpoch = csv.column("epoch_ms")
        private val iIso = csv.column("utc_iso8601")

        fun lat(r: CsvTable.Row): Double? = r.double(iLat)
        fun lon(r: CsvTable.Row): Double? = r.double(iLon)

        /** epoch_ms、読めなければ utc_iso8601 */
        fun timeMs(r: CsvTable.Row): Long? =
            r.long(iEpoch) ?: r.str(iIso)?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    }
}

/** track.csv の概要: 読めた点の数、スキップした行の数、最初と最後の時刻（点がなければ null）。 */
data class TrackSummary(val points: Int, val skippedLines: Int, val startMs: Long?, val endMs: Long?)
