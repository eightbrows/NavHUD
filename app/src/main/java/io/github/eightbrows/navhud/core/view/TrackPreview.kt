package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.LatLon
import io.github.eightbrows.navhud.core.model.Fix
import java.util.Locale
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 軌跡のサムネイル（20261209-D07。軌跡と WP を選ぶ画面のプレビュー）: 間引いた点・距離 [m]・最初と最後の点の時刻
 */
data class TrackThumb(val points: List<LatLon>, val distanceM: Double, val startMs: Long?, val endMs: Long?) {
    val durationMs: Long? get() = if (startMs != null && endMs != null) endMs - startMs else null
}

/** 縮尺の線: 長さ [m]・画面の長さ [px]・文字 */
data class PreviewScaleBar(val meters: Double, val px: Float, val label: String)

/**
 * プレビューの置き方（北が上）: 中心の緯度経度から東・北 [m] に直し、scale [px/m] を掛けて (cx, cy) に中心を置く
 */
data class PreviewFrame(val originLat: Double, val originLon: Double, val scale: Double, val cx: Float, val cy: Float) {
    fun x(lat: Double, lon: Double): Float = cx + (Geo.toEN(originLat, originLon, lat, lon).e * scale).toFloat()
    fun y(lat: Double, lon: Double): Float = cy - (Geo.toEN(originLat, originLon, lat, lon).n * scale).toFloat()
}

/**
 * プレビューに出すもの（20261211-D01）: 軌跡＋WP・軌跡のみ・WP のみ。プレビューの左のボタンを押すたびにこの順に替わる（読み込む中身は変えない）
 */
enum class PreviewShow {
    BOTH, TRACK, WP;

    val track: Boolean get() = this != WP
    val wps: Boolean get() = this != TRACK

    fun next(): PreviewShow = entries[(ordinal + 1) % entries.size]
}

/**
 * プレビューの下の 1 行の中身（20261211-D01 から出している方だけ）: 距離 [m]・時間 [ms]（軌跡を出すとき）、
 * 軌跡を選んだのに読めない（trackMissing。出すとき）、WP の数（WP を出すとき）。どれもなければ空
 */
data class PreviewLine(val distanceM: Double? = null, val durationMs: Long? = null, val trackMissing: Boolean = false, val wpCount: Int? = null) {
    val empty: Boolean get() = distanceM == null && durationMs == null && !trackMissing && wpCount == null
}

/**
 * 軌跡と WP を選ぶ画面のプレビューの計算（20261209-D07。見た目だけ。HUD の計算には使わない）。Android に依存しない
 */
object TrackPreview {

    /** サムネイルを作る: 点を max まで間引き、距離（全部の点の間の和）と時間（最初と最後の点の差）を出す */
    fun thumb(fixes: List<Fix>, max: Int = Tuning.PREVIEW_POINTS): TrackThumb {
        var d = 0.0
        for (i in 1 until fixes.size) d += Geo.distanceM(fixes[i - 1].lat, fixes[i - 1].lon, fixes[i].lat, fixes[i].lon)
        return TrackThumb(thin(fixes.map { LatLon(it.lat, it.lon) }, max), d, fixes.firstOrNull()?.timeMs, fixes.lastOrNull()?.timeMs)
    }

    /** max 点まで間引く（同じ間隔で拾う。最初と最後の点は残す） */
    fun thin(points: List<LatLon>, max: Int): List<LatLon> {
        if (points.size <= max || max < 2) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return List(max) { i -> points[if (i == max - 1) points.size - 1 else (i * step).toInt()] }
    }

    /**
     * 全部の点が入るように置く（縦横の比はそのまま。上下左右に pad [px] の余白）。点がなければ null。
     * 1 点だけ・とても近い点だけのときは、minSpanM [m] の範囲を出す
     */
    fun fit(points: List<LatLon>, widthPx: Float, heightPx: Float, padPx: Float, minSpanM: Double = Tuning.PREVIEW_MIN_SPAN_M): PreviewFrame? {
        if (points.isEmpty() || widthPx <= 2 * padPx || heightPx <= 2 * padPx) return null
        val minLat = points.minOf { it.lat }
        val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }
        val maxLon = points.maxOf { it.lon }
        val oLat = (minLat + maxLat) / 2
        val oLon = (minLon + maxLon) / 2
        val en = points.map { Geo.toEN(oLat, oLon, it.lat, it.lon) }
        val minE = en.minOf { it.e }
        val maxE = en.maxOf { it.e }
        val minN = en.minOf { it.n }
        val maxN = en.maxOf { it.n }
        val spanE = max(maxE - minE, minSpanM)
        val spanN = max(maxN - minN, minSpanM)
        val scale = min((widthPx - 2 * padPx) / spanE, (heightPx - 2 * padPx) / spanN)
        // 東・北の範囲のまん中を画面のまん中に
        val cx = widthPx / 2 - ((minE + maxE) / 2 * scale).toFloat()
        val cy = heightPx / 2 + ((minN + maxN) / 2 * scale).toFloat()
        return PreviewFrame(oLat, oLon, scale, cx, cy)
    }

    /** 出しているものの点（20261211-D01）: 軌跡の点・WP の点。出さない方は空。縮め方（fit）はこの 2 つを合わせたもので決める */
    fun shown(show: PreviewShow, track: List<LatLon>, wps: List<LatLon>): Pair<List<LatLon>, List<LatLon>> =
        (if (show.track) track else emptyList()) to (if (show.wps) wps else emptyList())

    /**
     * プレビューの下の 1 行（20261211-D01）: 軌跡＋WP は前と同じ（距離・時間・WP の数。WP の数は軌跡を選んでいるか 1 個以上のとき）、
     * 軌跡のみは距離・時間、WP のみは WP の数（0 個も出す。WP を描かない = wpCount が null なら出さない）。
     * trackChosen は軌跡を選んでいるか（選んだのにサムネイルがなければ trackMissing）
     */
    fun line(show: PreviewShow, track: TrackThumb?, trackChosen: Boolean, wpCount: Int?): PreviewLine = PreviewLine(
        distanceM = track?.distanceM?.takeIf { show.track },
        durationMs = track?.durationMs?.takeIf { show.track },
        trackMissing = show.track && trackChosen && track == null,
        wpCount = when (show) {
            PreviewShow.BOTH -> wpCount?.takeIf { trackChosen || it > 0 }
            PreviewShow.WP -> wpCount
            PreviewShow.TRACK -> null
        },
    )

    /** 縮尺の線: maxPx [px] に入る、いちばん長い 1・2・5 × 10ⁿ [m] */
    fun scaleBar(pxPerM: Double, maxPx: Float): PreviewScaleBar? {
        if (pxPerM <= 0 || maxPx <= 0) return null
        val maxM = maxPx / pxPerM
        val p = 10.0.pow(floor(log10(maxM)))
        val m = listOf(5.0, 2.0, 1.0).map { it * p }.first { it <= maxM + 1e-9 }
        return PreviewScaleBar(m, (m * pxPerM).toFloat(), lengthLabel(m))
    }

    /** 縮尺の線の文字: 1 km 未満は「500 m」、以上は「2 km」 */
    fun lengthLabel(m: Double): String = if (m < 1000) "${m.toLong()} m" else {
        val km = m / 1000
        if (km == floor(km)) "${km.toLong()} km" else String.format(Locale.US, "%.1f km", km)
    }

    /** 時間の文字: 1 時間未満は「42 min」、以上は「3 h 09 min」 */
    fun duration(ms: Long): String {
        val min = (ms.coerceAtLeast(0) + 30_000) / 60_000
        return if (min < 60) "$min min" else "${min / 60} h ${(min % 60).toString().padStart(2, '0')} min"
    }

    // ---- 覚えておく形（アプリのキャッシュに置く） ----

    /** サムネイルの文字: 1 行目「距離 TAB 始まり TAB 終わり」、2 行目から「緯度 TAB 経度」 */
    fun encode(t: TrackThumb): String = buildString {
        append(t.distanceM.toString()).append('\t').append(t.startMs?.toString().orEmpty()).append('\t').append(t.endMs?.toString().orEmpty()).append('\n')
        for (p in t.points) append(p.lat.toString()).append('\t').append(p.lon.toString()).append('\n')
    }

    fun decode(text: String?): TrackThumb? {
        val lines = text?.split('\n')?.filter { it.isNotEmpty() } ?: return null
        val h = lines.firstOrNull()?.split('\t') ?: return null
        if (h.size != 3) return null
        val d = h[0].toDoubleOrNull() ?: return null
        return TrackThumb(points(lines.drop(1)) ?: return null, d, h[1].toLongOrNull(), h[2].toLongOrNull())
    }

    /** WP の点の文字: 1 行に「緯度 TAB 経度」（並びは WP の順） */
    fun encodePoints(points: List<LatLon>): String = points.joinToString("") { "${it.lat}\t${it.lon}\n" }

    fun decodePoints(text: String?): List<LatLon>? = text?.let { points(it.split('\n').filter { l -> l.isNotEmpty() }) }

    private fun points(lines: List<String>): List<LatLon>? = lines.map { l ->
        val p = l.split('\t')
        LatLon(p.getOrNull(0)?.toDoubleOrNull() ?: return null, p.getOrNull(1)?.toDoubleOrNull() ?: return null)
    }
}
