package io.github.eightbrows.navhud.core.io

import java.io.ByteArrayOutputStream

// 背景地図のテストの部品（20261213-D01 にアプリ側から移した）。アプリはファイル（assets/basemap.bin）を読むだけで、
// 線を度の値から作る・全部読んで比べる・ファイルの形で書くのはテストだけ

/** 度の配列から線を作る（座標は「度 × unit」の整数に丸める） */
fun mapLine(layer: MapLayer, lats: DoubleArray, lons: DoubleArray, kind: Int = 0, unit: Int = 10_000) = MapLine(
    layer, kind,
    IntArray(lats.size) { Math.round(lats[it] * unit).toInt() }, IntArray(lons.size) { Math.round(lons[it] * unit).toInt() }, unit.toDouble(),
)

/** 読み終わっているかたまり */
private fun mapSegment(layer: MapLayer, lines: List<MapLine>) = MapSegment(layer, lines.size) { lines }.also { it.load() }

/** 線から作る段（レイヤごとのかたまりに分ける。読み終わっている） */
fun mapLevel(minR1M: Double, lines: List<MapLine>) = MapLevel(minR1M, lines.groupBy { it.layer }.map { (layer, l) -> mapSegment(layer, l) })

/** 段が 1 つだけで点のない背景地図 */
fun baseMap(lines: List<MapLine>) = BaseMap(listOf(mapLevel(0.0, lines)))

/** 中身を読み終わっているか（読み終わるまで、画面の側からは空に見える） */
val MapSegment.isLoaded: Boolean get() = candidates(-90.0, -180.0, 90.0, 180.0).isNotEmpty()

/** 全部の線（まだ読んでいないかたまりは、ここで読む） */
val MapLevel.lines: List<MapLine> get() = segments.flatMap { it.load() }

/** レイヤごとの線（まだ読んでいないかたまりは、ここで読む） */
val MapLevel.byLayer: Map<MapLayer, List<MapLine>> get() = segments.groupBy { it.layer }.mapValues { (_, s) -> s.flatMap { it.load() } }

/** 間引いていない線（段 0） */
val BaseMap.lines: List<MapLine> get() = levels.firstOrNull()?.lines.orEmpty()

/** 滑走路の種類の値を作る（下から 空港の種類 2 ビット・幅の段 5 ビット・推定の印） */
fun runwayKind(airportKind: Int, widthM: Int, estimated: Boolean = false): Int =
    ((Math.round(widthM.toFloat() / RunwayKind.WIDTH_STEP_M)).coerceIn(0, 0x1F) shl 2) or
        (airportKind and RunwayKind.AIRPORT_MASK) or (if (estimated) RunwayKind.ESTIMATED else 0)

/** 推定した滑走路か（20261024-D06） */
fun isEstimatedRunway(kind: Int): Boolean = kind and RunwayKind.ESTIMATED != 0

/** 背景地図のファイル（版 2）を書く。アプリに入れるファイルは tools/gm2basemap.ps1 が作る */
object BaseMapWriter {
    fun encode(map: BaseMap, unit: Int = 10_000): ByteArray {
        val w = Writer()
        "NHBM".forEach { w.u8(it.code) }
        w.u8(2)
        w.i32(unit)
        val layers = (map.levels.flatMap { l -> l.segments.map { it.layer } } + map.points.map { it.layer }).distinct().sortedBy { it.code }
        w.u8(layers.size)
        for (l in layers) {
            val name = l.name.lowercase().toByteArray(Charsets.UTF_8)
            w.u8(l.code); w.u8(name.size); name.forEach { w.u8(it.toInt()) }
        }
        w.u8(map.levels.size)
        for (level in map.levels) {
            w.i32(level.minR1M.toInt())
            w.u8(level.segments.size)
            for (seg in level.segments) {
                val lines = seg.load()
                val s = Writer()
                var prevLat = 0L
                var prevLon = 0L
                for (line in lines) {
                    val lats = LongArray(line.size) { Math.round(line.lat(it) * unit) }
                    val lons = LongArray(line.size) { Math.round(line.lon(it) * unit) }
                    s.u8(line.kind)
                    s.uvarint(line.size.toLong())
                    val minLat = lats.min()
                    val minLon = lons.min()
                    s.svarint(minLat - prevLat); s.svarint(minLon - prevLon); s.uvarint(lats.max() - minLat); s.uvarint(lons.max() - minLon)
                    prevLat = minLat; prevLon = minLon
                    var pLat = minLat
                    var pLon = minLon
                    for (i in 0 until line.size) {
                        s.svarint(lats[i] - pLat); s.svarint(lons[i] - pLon)
                        pLat = lats[i]; pLon = lons[i]
                    }
                }
                val body = s.bytes()
                w.u8(seg.layer.code); w.i32(lines.size); w.i32(body.size); body.forEach { w.u8(it.toInt()) }
            }
        }
        w.i32(map.points.size)
        var pLat = 0L
        var pLon = 0L
        for (p in map.points) {
            val la = Math.round(p.lat * unit)
            val lo = Math.round(p.lon * unit)
            w.u8(p.layer.code); w.u8(p.kind)
            w.svarint(la - pLat); w.svarint(lo - pLon)
            pLat = la; pLon = lo
            val name = p.name.toByteArray(Charsets.UTF_8)
            w.uvarint(name.size.toLong()); name.forEach { w.u8(it.toInt()) }
        }
        return w.bytes()
    }

    private class Writer {
        private val out = ByteArrayOutputStream()
        fun u8(v: Int) = out.write(v and 0xFF)
        fun i32(v: Int) { u8(v); u8(v shr 8); u8(v shr 16); u8(v shr 24) }
        fun uvarint(value: Long) {
            var v = value
            while (v and 0x7FL.inv() != 0L) { u8(((v and 0x7F) or 0x80).toInt()); v = v ushr 7 }
            u8(v.toInt())
        }
        fun svarint(v: Long) = uvarint((v shl 1) xor (v shr 63))
        fun bytes(): ByteArray = out.toByteArray()
    }
}
