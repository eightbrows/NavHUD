package io.github.eightbrows.navhud.core.io

import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.NavEngine
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.SettingsCodec
import io.github.eightbrows.navhud.core.settings.SettingsFileJson
import io.github.eightbrows.navhud.core.settings.SettingsFileRead
import io.github.eightbrows.navhud.core.settings.SettingsLibrary
import io.github.eightbrows.navhud.core.settings.TravelMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * ファイル形式の資料（docs/formats.html）の見本を、資料から取り出して、アプリと同じ読み込みで読む。
 * 資料だけを直したときは Gradle がテストを省くことがあるので、`--rerun` を付けて動かす
 */
class FormatsDocTest {

    private fun repo(path: String): File = listOf(File(path), File("../$path")).first { it.exists() }

    private val html = repo("docs/formats.html").readText().replace("\r\n", "\n")

    /** <pre id="…"><code>…</code></pre> の中身 */
    private fun sample(id: String): String =
        Regex("<pre id=\"$id\"><code>(.*?)</code></pre>", RegexOption.DOT_MATCHES_ALL).find(html)!!.groupValues[1]
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    /** 16 進の見本（# から行の終わりまでは説明） */
    private fun hex(id: String): ByteArray = sample(id).lines().joinToString(" ") { it.substringBefore('#') }
        .trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun everySampleIsTested() {
        val ids = Regex("<pre id=\"([^\"]+)\"").findAll(html).map { it.groupValues[1] }.toSet()
        assertEquals(
            setOf(
                "sample-wp-csv", "sample-wp-gpx", "sample-track-csv", "sample-record-csv", "sample-steps-csv", "sample-meta-json",
                "sample-settings-json", "sample-favorites-json", "sample-basemap-hex", "sample-maxelev-hex",
            ),
            ids,
        )
    }

    @Test
    fun waypointCsv() {
        val bytes = sample("sample-wp-csv").toByteArray()
        assertEquals(FileKind.WAYPOINTS, FileKinds.detect(bytes))
        val r = WaypointCsv.parse(bytes)
        assertEquals(0, r.skippedLines)
        assertEquals(listOf("東京駅", "東京タワー, 正面", "大阪駅"), r.waypoints.map { it.name })
        assertEquals(listOf(true, true, false), r.waypoints.map { it.enabled })
        assertEquals(listOf(null, 100.0, null), r.waypoints.map { it.radiusM })
        assertEquals(LocalTime.of(10, 0), r.waypoints[0].deadlineTime)
        // 見出しは、書き出すときの 8 列と同じ
        assertEquals(WaypointCsv.HEADER.joinToString(","), sample("sample-wp-csv").lines().first())
        assertEquals(r.waypoints, WaypointCsv.parse(WaypointCsv.encode(r.waypoints)).waypoints)
    }

    @Test
    fun waypointGpx() {
        val bytes = sample("sample-wp-gpx").toByteArray()
        assertEquals(FileKind.WAYPOINTS, FileKinds.detect(bytes))
        val r = WaypointGpx.parse(bytes, ZoneId.of("Asia/Tokyo"))
        assertEquals(0, r.skippedLines)
        val wp = r.waypoints.single()
        assertEquals("東京駅", wp.name)
        assertEquals(4.0, wp.eleM!!, 0.0)
        assertEquals(LocalTime.of(9, 30), wp.targetTime)
        assertEquals(LocalTime.of(10, 0), wp.deadlineTime)
    }

    @Test
    fun trackCsv() {
        val text = sample("sample-track-csv")
        assertEquals(FileKind.TRACK, FileKinds.detect(text.toByteArray()))
        val r = TrackCsv.parse(text)
        assertEquals(0, r.skippedLines)
        assertEquals(3, r.fixes.size)
        for (f in r.fixes) {
            assertEquals(1.2f, f.speedMps!!, 0f)
            assertEquals(0f, f.bearingDeg!!, 0f)
            assertTrue(f.altRawM != null && f.horizAccM != null && f.bearingAccDeg != null && f.elapsedNs != null)
        }
    }

    @Test
    fun recordCsv() {
        val text = sample("sample-record-csv")
        assertEquals(FileKind.TRACK, FileKinds.detect(text.toByteArray()))
        val r = TrackCsv.parse(text)
        assertEquals(0, r.skippedLines)
        // アプリが書く形と同じ
        assertEquals(text, (listOf(RecordCsv.HEADER) + r.fixes.map(RecordCsv::line)).joinToString("\n", postfix = "\n"))
        // 速さと向きの列がないので、GS と HDG は出ない
        val engine = NavEngine()
        val state = r.fixes.map { engine.onFix(it, it.timeMs) }.last()
        assertNull(state.groundSpeedMps)
        assertEquals(HeadingSrc.NONE, state.heading.src)
    }

    @Test
    fun gpsLoggerZip() {
        val folder = "session_20261118_212118"
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, id) in listOf("track.csv" to "sample-track-csv", "steps.csv" to "sample-steps-csv", "meta.json" to "sample-meta-json")) {
                z.putNextEntry(ZipEntry("$folder/$name"))
                z.write(sample(id).toByteArray())
                z.closeEntry()
            }
        }
        val bytes = out.toByteArray()
        assertEquals(FileKind.TRACK, FileKinds.detect(bytes))
        val listed = SessionZip.list(ByteArrayInputStream(bytes)).single()
        assertEquals("朝の散歩", listed.comment)
        val d = SessionZip.readSession(ByteArrayInputStream(bytes), "$folder/track.csv")!!
        assertEquals(3, d.track.fixes.size)
        assertEquals(StepsStatus.OK, d.steps.status)
        assertEquals(0, d.steps.csv!!.skippedLines)
        assertEquals(2, d.steps.csv!!.detector.size)
        assertEquals(2, d.steps.steps)
        val peek = SessionZip.peekStream(ByteArrayInputStream(bytes)).single()
        assertEquals(d.track.fixes.first().timeMs, peek.startMs)
    }

    @Test
    fun settingsFile() {
        val doc = (SettingsFileJson.read(sample("sample-settings-json").toByteArray()) as SettingsFileRead.Ok).doc
        assertEquals("山道", doc.name)
        assertEquals("山道", doc.shortName)
        assertEquals("峠を走るとき\n北を上にする", doc.comment)
        assertEquals("Pixel 8", doc.source.model)
        assertEquals(emptyList<SettingsCodec.ImportIssue>(), SettingsCodec.importIssues(doc.values))
        val s = SettingsLibrary.settingsOf(doc.values, TravelMode.CAR)
        assertEquals(DisplayMode.NORTH_UP, s.displayMode)
        assertEquals("200.0", SettingsCodec.fullValues(s)["car.reachRadiusM"])
        assertEquals("UPTO_50KM", SettingsCodec.fullValues(s)["car.mapItems.RAILWAY"])
    }

    @Test
    fun favorites() {
        val text = sample("sample-favorites-json")
        val list = (FavoritesJson.read(text) as FavoritesRead.Ok).list
        assertEquals(2, list.size)
        assertEquals("route.csv", list[0].wp)
        assertNull(list[1].session)
        // アプリが書く形と同じ
        assertEquals(text, FavoritesJson.write(list))
    }

    @Test
    fun baseMap() {
        val map = BaseMapFile.decode(hex("sample-basemap-hex"))
        val line = map.levels.single().segments.single().load().single()
        assertEquals(MapLayer.COASTLINE, line.layer)
        assertEquals(listOf(35.0 to 135.0, 35.01 to 135.02), (0 until line.size).map { line.lat(it) to line.lon(it) })
        val p = map.points.single()
        assertEquals("富士山", p.name)
        assertEquals(MapLayer.PEAK, p.layer)
        assertTrue(PeakKind.isLandmark(p.kind))
        assertEquals(3750, PeakKind.elevationM(p.kind))
        assertEquals(35.3606 to 138.7274, p.lat to p.lon)
    }

    @Test
    fun maxElev() {
        val asset = repo("app/src/main/assets/maxelev.bin").readBytes()
        assertArrayEquals(hex("sample-maxelev-hex"), asset.copyOf(20))
        assertEquals(10, MaxElevFile.decode(asset).step)
    }

    @Test
    fun layerNumbersAreListed() {
        for (l in MapLayer.entries) assertTrue("レイヤ ${l.code}", Regex("<(th|td)>${l.code}</\\1>").containsMatchIn(html))
    }
}
