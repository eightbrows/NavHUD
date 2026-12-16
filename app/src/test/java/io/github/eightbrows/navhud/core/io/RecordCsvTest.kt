package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.model.Fix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 軌跡の記録のファイル（RecordCsv。20261216-D04）: 4 列（時刻・緯度・経度・高度）の CSV を、今の読み込み（TrackCsv）で読み直すと同じ点になる
 * （REPLAY で再生できる）。軌跡のファイルと見分けられる
 */
class RecordCsvTest {

    private fun fix(t: Long, lat: Double, lon: Double, alt: Double?) =
        Fix(timeMs = t, lat = lat, lon = lon, altRawM = alt, speedMps = 3.2f, bearingDeg = 45f, horizAccM = 4.5f, bearingAccDeg = 3f, elapsedNs = 123L)

    private val fixes = listOf(
        fix(1_797_000_000_000L, 35.68123456789, 139.76712345678, 40.123456789),
        fix(1_797_000_001_000L, 35.681240000001, 139.767130000001, null),
        fix(1_797_000_002_345L, -33.8688, 151.2093, -12.5),
        fix(1_797_000_003_000L, 0.000012, -0.0000034, 0.0),
    )

    private fun write(fs: List<Fix>) = (listOf(RecordCsv.HEADER) + fs.map(RecordCsv::line)).joinToString("\n", postfix = "\n")

    @Test
    fun columnsAndTimeLikeTrackCsv() {
        assertEquals("utc_iso8601,latitude,longitude,altitude_ellipsoid_m", RecordCsv.HEADER)
        assertEquals("2026-12-11T14:40:00.000Z,35.68123456789,139.76712345678,40.123456789", RecordCsv.line(fixes[0]))
        assertEquals("2026-12-11T14:40:01.000Z,35.681240000001,139.767130000001,", RecordCsv.line(fixes[1]))
        // 小さな値も指数の形にしない
        assertEquals("2026-12-11T14:40:03.000Z,0.000012,-0.0000034,0.0", RecordCsv.line(fixes[3]))
    }

    @Test
    fun readsBackAsTheSamePoints() {
        val r = TrackCsv.parse(write(fixes))
        assertEquals(0, r.skippedLines)
        assertEquals(fixes.size, r.fixes.size)
        for ((a, b) in fixes.zip(r.fixes)) {
            assertEquals(a.timeMs, b.timeMs)
            assertEquals(a.lat, b.lat, 0.0)
            assertEquals(a.lon, b.lon, 0.0)
            assertEquals(a.altRawM, b.altRawM)
            // 4 列のほかは入れない（速さ・方位・精度は読まない）
            assertNull(b.speedMps)
            assertNull(b.bearingDeg)
            assertNull(b.horizAccM)
            assertNull(b.elapsedNs)
        }
        // 概要（zip の一覧などに使う）も同じ点の数と時刻
        val sum = TrackCsv.summarize(write(fixes).lineSequence())
        assertEquals(TrackSummary(4, 0, fixes.first().timeMs, fixes.last().timeMs), sum)
    }

    @Test
    fun detectedAsTrack() {
        assertEquals(FileKind.TRACK, FileKinds.detect(write(fixes).toByteArray()))
        // 見出しだけ（点がない）でも軌跡
        assertEquals(FileKind.TRACK, FileKinds.detect((RecordCsv.HEADER + "\n").toByteArray()))
    }
}
