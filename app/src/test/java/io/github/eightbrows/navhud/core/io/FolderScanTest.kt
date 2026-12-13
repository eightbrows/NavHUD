package io.github.eightbrows.navhud.core.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 軌跡と WP を選ぶ画面の「フォルダ」（20261209-D07）: 下の階層を見ない・新しい順・100 件・種類の見分け・前のスキャンの使い回し・
 * スキャンの結果を覚える形、zip の目次と meta.json だけを読むセッションの一覧
 */
class FolderScanTest {

    private val zone = ZoneId.of("Asia/Tokyo")
    private val trackCsv = "utc_iso8601,epoch_ms,latitude,longitude\n2026-11-22T03:14:30Z,1795230870000,34.7,135.5\n2026-11-22T03:14:31Z,1795230871000,34.7001,135.5\n"
    private val wpCsv = "name,lat,lon\nA,34.7,135.5\nB,34.8,135.6\nC,34.9,135.7\n"
    private val wpGpx = """<?xml version="1.0"?><gpx version="1.1"><wpt lat="34.7" lon="135.5"><name>A</name></wpt><wpt lat="34.8" lon="135.6"><name>B</name></wpt></gpx>"""
    private val trkGpx = """<?xml version="1.0"?><gpx version="1.1"><trk><trkseg><trkpt lat="34.7" lon="135.5"/></trkseg></trk></gpx>"""

    private fun meta(comment: String, start: String) = """{"schemaVersion":1,"comment":"$comment","start":"$start"}"""

    private fun zip(vararg entries: Pair<String, String>, stored: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, text) in entries) {
                val bytes = text.toByteArray(Charsets.UTF_8)
                val e = ZipEntry(name)
                if (stored) {
                    e.method = ZipEntry.STORED
                    e.size = bytes.size.toLong()
                    e.compressedSize = bytes.size.toLong()
                    e.crc = java.util.zip.CRC32().apply { update(bytes) }.value
                }
                z.putNextEntry(e)
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val twoSessions = zip(
        "session_20261122_121430/track.csv" to trackCsv,
        "session_20261122_121430/meta.json" to meta("駅から峠へ", "2026-11-22T12:14:30+09:00"),
        "session_20261122_121430/sats.csv" to "x\n".repeat(1000),
        "session_20261122_132237/track.csv" to trackCsv,
        "session_20261122_132237/meta.json" to meta("", "2026-11-22T13:22:37+09:00"),
    )

    @Test
    fun zipIndexReadsOnlyTheDirectoryAndMeta() {
        val src = ByteArrayAccess(twoSessions)
        val names = ZipIndex.entries(src).map { it.name }
        assertEquals(5, names.size)
        val peeks = SessionZip.peek(src)
        // 始まりの新しい順。コメントは meta.json から
        assertEquals(listOf("session_20261122_132237/track.csv", "session_20261122_121430/track.csv"), peeks.map { it.entryName })
        assertEquals(listOf("", "駅から峠へ"), peeks.map { it.comment })
        assertEquals(java.time.OffsetDateTime.parse("2026-11-22T12:14:30+09:00").toInstant().toEpochMilli(), peeks[1].startMs)
        // 流し読みでも同じ
        assertEquals(peeks, SessionZip.peekStream(twoSessions.inputStream()))
        // しまっただけの zip も読める
        val stored = zip("session_20261122_121430/track.csv" to trackCsv, "session_20261122_121430/meta.json" to meta("c", "2026-11-22T12:14:30+09:00"), stored = true)
        assertEquals("c", SessionZip.peek(ByteArrayAccess(stored)).single().comment)
    }

    @Test
    fun zipIndexCountsReadsAndRejectsBrokenZip() {
        // 読んだ所を数える: track.csv の中身（ここでは大きくする）は読まない
        val rnd = java.util.Random(1)
        val body = buildString { append("a,b\n"); repeat(100_000) { append(rnd.nextInt()).append(',').append(rnd.nextInt()).append('\n') } }
        val big = zip("s/track.csv" to body, "s/meta.json" to meta("m", "2026-11-22T12:14:30+09:00"))
        var read = 0L
        val counting = object : RandomAccessBytes {
            val inner = ByteArrayAccess(big)
            override val size get() = inner.size
            override fun read(pos: Long, len: Int): ByteArray = inner.read(pos, len).also { read += it.size }
        }
        assertEquals("m", SessionZip.peek(counting).single().comment)
        assertTrue("read $read of ${big.size}", read < big.size / 4)
        // 目次のない zip は IOException（呼んだ側は流し読みに戻る）
        val cut = twoSessions.copyOf(twoSessions.size - 30)
        assertTrue(runCatching { ZipIndex.entries(ByteArrayAccess(cut)) }.exceptionOrNull() is IOException)
        assertTrue(runCatching { ZipIndex.entries(ByteArrayAccess(ByteArray(10))) }.exceptionOrNull() is IOException)
    }

    private fun doc(name: String, mod: Long, dir: Boolean = false, size: Long = 100) = FolderDoc("content://t/$name", name, size, mod, dir)

    @Test
    fun candidatesSkipFoldersAndOtherNamesNewestFirst() {
        val docs = listOf(
            doc("old.csv", 1), doc("new.zip", 9), doc("sub", 10, dir = true), doc("route.gpx", 5), doc("photo.jpg", 8), doc("mid.CSV", 5),
        )
        // 下の階層（フォルダ）は見ない。軌跡は zip・csv、WP は csv・gpx（大文字の拡張子も）
        assertEquals(listOf("new.zip", "mid.CSV", "old.csv"), FolderScan.candidates(docs, FileKind.TRACK).map { it.name })
        assertEquals(listOf("mid.CSV", "route.gpx", "old.csv"), FolderScan.candidates(docs, FileKind.WAYPOINTS).map { it.name })
    }

    @Test
    fun kindsAreTellApartByContent() {
        val d = doc("x.csv", 1)
        assertEquals(1, FolderScan.trackCsv(d, trackCsv.toByteArray()).size)
        assertEquals(1795230870000L, FolderScan.trackCsv(d, trackCsv.toByteArray()).single().timeMs)
        assertTrue(FolderScan.trackCsv(d, wpCsv.toByteArray()).isEmpty())
        assertEquals(3, FolderScan.waypoints(d, wpCsv.toByteArray(), zone).single().count)
        assertEquals(2, FolderScan.waypoints(doc("x.gpx", 1), wpGpx.toByteArray(), zone).single().count)
        // 軌跡の CSV・<trk> だけの GPX・どちらでもない CSV は WP にしない
        assertTrue(FolderScan.waypoints(d, trackCsv.toByteArray(), zone).isEmpty())
        assertTrue(FolderScan.waypoints(doc("x.gpx", 1), trkGpx.toByteArray(), zone).isEmpty())
        assertTrue(FolderScan.waypoints(d, "a,b\n1,2\n".toByteArray(), zone).isEmpty())
        // zip はセッションごとに 1 行
        val rows = FolderScan.trackZip(doc("g.zip", 1), SessionZip.peek(ByteArrayAccess(twoSessions)))
        assertEquals(2, rows.size)
        assertEquals(listOf(null, "駅から峠へ"), rows.map { it.comment })
    }

    @Test
    fun scanKeepsAtMostMaxRowsNewestFirstAndReusesUnchangedFiles() {
        val docs = (1..130).map { doc("t$it.csv", it.toLong()) }
        var inspected = 0
        val inspect = { d: FolderDoc -> inspected++; listOf(ScanItem(d.uri, d.name, d.size, d.modifiedMs)) }
        val r1 = FolderScan.scan("tree", "Download", docs, FileKind.TRACK, null, 1000, max = 100, inspect = inspect)
        assertEquals(100, r1.items.size)
        assertEquals("t130.csv", r1.items.first().name)
        assertEquals("t31.csv", r1.items.last().name)
        assertEquals(100, inspected)
        // 同じ（場所・大きさ・更新日時）なら読み直さない。変わったものだけ読む
        inspected = 0
        val changed = docs.map { if (it.name == "t120.csv") it.copy(size = 999) else it }
        val r2 = FolderScan.scan("tree", "Download", changed, FileKind.TRACK, r1, 2000, max = 100, inspect = inspect)
        assertEquals(1, inspected)
        assertEquals(2000, r2.scannedAtMs)
        assertEquals(999L, r2.items.first { it.name == "t120.csv" }.size)
        // 違う種類だったファイルも覚えて、読み直さない
        inspected = 0
        val r3 = FolderScan.scan("tree", "D", docs.take(3), FileKind.TRACK, null, 1, inspect = { inspected++; emptyList() })
        assertEquals(3, r3.skipped.size)
        FolderScan.scan("tree", "D", docs.take(3), FileKind.TRACK, r3, 2, inspect = { inspected++; emptyList() })
        assertEquals(3, inspected)
        // ほかのフォルダの結果は使わない
        inspected = 0
        FolderScan.scan("other", "D", docs.take(3), FileKind.TRACK, r1, 3, inspect = inspect)
        assertEquals(3, inspected)
    }

    @Test
    fun sessionTimeLabelComesFromTheFolderName() {
        assertEquals("2026-11-22 12:14", SessionZip.sessionTimeLabel("session_20261122_121430/track.csv"))
        assertNull(SessionZip.sessionTimeLabel("walk/track.csv"))
        assertNull(SessionZip.sessionTimeLabel(null))
    }

    @Test
    fun scanResultIsRemembered() {
        val r = FolderScanResult(
            "content://tree/primary%3ADownload", "Download", 1_795_230_870_000,
            listOf(
                ScanItem("content://t/a.zip", "a.zip", 123, 456, "session_1/track.csv", 789, "タブ\tと改行\nのコメント", null),
                ScanItem("content://t/w.csv", "w.csv", 10, 20, count = 6),
            ),
            listOf(FileStamp("content://t/x.csv", 1, 2)),
        )
        val back = FolderScan.decode(FolderScan.encode(r))!!
        assertEquals(r.copy(items = r.items.mapIndexed { i, it -> if (i == 0) it.copy(comment = "タブ と改行 のコメント") else it }), back)
        assertEquals(2, back.fileCount)
        assertNull(FolderScan.decode(null))
        assertNull(FolderScan.decode("garbage"))
    }
}

/** バイト列をそのまま読む（アプリでは端末のファイルを読む） */
private class ByteArrayAccess(private val bytes: ByteArray) : RandomAccessBytes {
    override val size: Long get() = bytes.size.toLong()
    override fun read(pos: Long, len: Int): ByteArray {
        if (pos >= bytes.size) return ByteArray(0)
        return bytes.copyOfRange(pos.toInt(), minOf(bytes.size.toLong(), pos + len).toInt())
    }
}
