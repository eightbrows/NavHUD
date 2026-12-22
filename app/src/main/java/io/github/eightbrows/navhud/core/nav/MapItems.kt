package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.AirportKind
import io.github.eightbrows.navhud.core.io.MapLayer
import io.github.eightbrows.navhud.core.io.MapPoint
import io.github.eightbrows.navhud.core.io.PeakKind

/**
 * 背景地図の項目を、どの縮尺まで描くか。R1（自機から 1 つ目の距離環の距離）がこの値以下のときに描く。
 * OFF は描かない。
 * UPTO_100KM はいちばん広域の段（R1 100 km）まで = どの縮尺でも描く。
 * 前の保存の ALL は UPTO_100KM として読む（[fromSavedName]）
 */
enum class MapRange(val maxR1Km: Double?) {
    OFF(null),
    UPTO_5KM(5.0),
    UPTO_10KM(10.0),
    UPTO_25KM(25.0),
    UPTO_50KM(50.0),
    UPTO_100KM(100.0);

    /** R1 [m] のときに描くか（段の値ちょうどは描く） */
    fun shows(r1M: Double): Boolean = maxR1Km != null && r1M <= maxR1Km * 1000.0 + 1e-6

    companion object {
        /** 保存の名前から読む。前の保存の ALL は UPTO_100KM（どの縮尺でも描く。意味は同じ）。読めない名前は null */
        fun fromSavedName(name: String): MapRange? =
            if (name == "ALL") UPTO_100KM else entries.firstOrNull { it.name == name }
    }
}

/**
 * 設定画面の背景地図の項目。1 つの項目が、ファイルのレイヤ（MapLayer）のどれを描くかを持つ。
 * - 道路は種類（高速道路・その他の自動車専用道路・国道・県道）ごとに分ける（どれも ROAD のレイヤ。描くときにレイヤの中の種類で分ける）
 * - 鉄道は新幹線と在来線に分ける（どちらも RAILWAY のレイヤ。種類の印で分ける。山形・秋田新幹線は在来線に入れる）
 * - 河川・湖沼は 1 つの項目（河川の線と、湖沼などの面の輪郭）
 * - 線だけ（なくした項目（港・駅・ダムと堰の点・都市・市街地の輪郭・ダム・堰の線）と、
 *   ランドマーク（[LandmarkItem]）に移した空港・山頂は、前の保存にあっても読めない名前として飛ばす）
 */
enum class MapItem(val layers: Set<MapLayer>) {
    COASTLINE(setOf(MapLayer.COASTLINE)),
    PREF_BOUNDARY(setOf(MapLayer.PREF_BOUNDARY)),
    MUNI_BOUNDARY(setOf(MapLayer.MUNI_BOUNDARY)),
    MOTORWAY(setOf(MapLayer.ROAD)),
    OTHER_MOTORWAY(setOf(MapLayer.ROAD)),
    NATIONAL_ROAD(setOf(MapLayer.ROAD)),
    PREF_ROAD(setOf(MapLayer.ROAD)),
    SHINKANSEN(setOf(MapLayer.RAILWAY)),
    RAILWAY(setOf(MapLayer.RAILWAY)),
    WATER(setOf(MapLayer.RIVER, MapLayer.INLAND_WATER)),
    FERRY(setOf(MapLayer.FERRY)),
}

/**
 * 設定画面の「ランドマーク」の項目。
 * 背景地図の空港・山頂を、どの縮尺まで描くか。
 * 背景地図のスイッチ（NavSettings.baseMap）と線の太さ・明るさの段は効かない（明るさはランドマークの明るさの段 NavSettings.landmarkBrightness）。
 * - 空港・民間（大・小）: 国土数値情報の空港（自衛隊との共用を含む）。塗りつぶしの飛行機（大は丸い輪付き）
 * - 空港・軍用（大・小）: OurAirports にだけある飛行場（自衛隊・米軍の専用。AirportKind.OURAIRPORTS）。白抜きの飛行機
 *   （大小はいちばん長い滑走路が 2,000 m 以上が大。AirportKind.LARGE）
 * - 空港の敷地: 空港の面を半透明で塗る（MapLayer.AIRPORT_AREA）
 * - 空港の略号: ICAO の略号の文字（空港の記号の右上）。記号が出ている空港にだけ出す
 * - 滑走路: 両端の座標がある滑走路の線（太さは実際の幅。MapLayer.RUNWAY）。記号が出ている空港の滑走路だけ描く
 * - 滑走路の延長線: 滑走路の両端の先の破線。記号が出ている空港の滑走路だけ描く
 * - 山頂（高）: 目印になる山（PeakKind.isLandmark）のうち、標高 Tuning.BASEMAP_PEAK_HIGH_M（1,500 m）以上
 * - 山頂（中）: 目印になる山のうち、それ未満
 * - 山頂（低）: 目印になりにくい山
 */
enum class LandmarkItem(val layer: MapLayer) {
    AIRPORT_CIVIL_LARGE(MapLayer.AIRPORT),
    AIRPORT_CIVIL_SMALL(MapLayer.AIRPORT),
    AIRPORT_MIL_LARGE(MapLayer.AIRPORT),
    AIRPORT_MIL_SMALL(MapLayer.AIRPORT),
    AIRPORT_AREA(MapLayer.AIRPORT_AREA),
    AIRPORT_CODE(MapLayer.AIRPORT),
    RUNWAY(MapLayer.RUNWAY),
    RUNWAY_EXT(MapLayer.RUNWAY),
    PEAK_HIGH(MapLayer.PEAK),
    PEAK_MID(MapLayer.PEAK),
    PEAK_LOW(MapLayer.PEAK);

    companion object {
        /** 空港の種類（AirportKind の値）から、その空港の記号の項目（民間・軍用 × 大・小） */
        fun airportMark(airportKind: Int): LandmarkItem {
            val large = AirportKind.isLarge(airportKind)
            return if (AirportKind.isOurAirportsOnly(airportKind)) (if (large) AIRPORT_MIL_LARGE else AIRPORT_MIL_SMALL)
            else (if (large) AIRPORT_CIVIL_LARGE else AIRPORT_CIVIL_SMALL)
        }

        /** 点の記号がどの項目に入るか（空港の民間・軍用と大小、山頂の高中低）。記号のない点（点のレイヤでないもの）は null */
        fun of(p: MapPoint): LandmarkItem? = when (p.layer) {
            MapLayer.AIRPORT -> airportMark(p.kind)
            MapLayer.PEAK -> when {
                !PeakKind.isLandmark(p.kind) -> PEAK_LOW
                PeakKind.elevationM(p.kind) >= Tuning.BASEMAP_PEAK_HIGH_M -> PEAK_HIGH
                else -> PEAK_MID
            }
            else -> null
        }
    }
}
