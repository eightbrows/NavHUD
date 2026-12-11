package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning

/** 描く要素の役割。実際の色は ui 側（HudColors）で1か所で決める。 */
enum class Ink {
    /** 目盛り・距離環・文字（白〜グレー） */
    SCALE,

    /** 控えめなもの（標高プロファイルの標高の数字など） */
    SCALE_DIM,

    /** 距離環の数字（UI の色。不透明度はボタンと同じ） */
    RING_LABEL,

    /** 30° ごとの薄い方位線（暗いグレー） */
    BEARING_LINE,

    /** 次の WP とそこへの線（マゼンタ） */
    ACTIVE,

    /** 有効な WP（白） */
    WP,

    /** 無効な WP（グレーの破線） */
    WP_DISABLED,

    /** 到達済みの WP（暗め） */
    WP_REACHED,

    /** 自機・ラバーライン・機首方位の三角（白） */
    OWNSHIP,

    /** NO FIX 中の、最後の値（グレー） */
    STALE,

    /** REPLAY のトラック全体（暗いグレーの細線） */
    TRACK,

    /** REPLAY の再生済みの部分・LIVE の軌跡（テーマの薄い色） */
    TRACK_DONE,

    /** 背景地図の海岸線（暗い灰色の実線。§8） */
    COASTLINE,

    /** 背景地図の県境（海岸線よりさらに暗い点線。§8） */
    PREF_BOUNDARY,

    /** 背景地図の市区町村境（県境よりさらに暗い細かい点線） */
    MUNI_BOUNDARY,

    /** 背景地図の河川・湖沼の輪郭（暗い青） */
    MAP_WATER,

    /** 背景地図の道路: 県道（暗い茶色）・国道（落ち着いた赤）・高速道路（青）・その他の自動車専用道路（暗めの青） */
    MAP_ROAD,
    MAP_NATIONAL_ROAD,
    MAP_MOTORWAY,
    MAP_OTHER_MOTORWAY,

    /** 背景地図の鉄道（暗い紫がかった灰色の破線） */
    MAP_RAIL,
    MAP_SHINKANSEN,

    /** 背景地図のフェリーの航路（暗い青緑の長い破線） */
    MAP_FERRY,



    /** 背景地図の点: 空港（飛行機の記号） */
    MAP_AIRPORT,

    /** 背景地図の空港の敷地（半透明で塗る面）と、空港の ICAO の略号の文字（20261022-D01） */
    MAP_AIRPORT_AREA,
    MAP_AIRPORT_CODE,

    /** 背景地図の滑走路（空港より少し暗い黄緑の線）と、その延長線（さらに暗い黄緑の破線。20261024-D04） */
    MAP_RUNWAY,
    MAP_RUNWAY_EXT,

    /**
     * 背景地図の点: 山頂の三角の記号（20261022-D01 で 3 段とも三角）。高（目印になる山、1,500 m 以上）がいちばん明るく、
     * 中（目印になる山、1,500 m 未満）、低（目印になりにくい山）の順に暗い
     */
    MAP_PEAK_LOW,
    MAP_PEAK_MID,
    MAP_PEAK_HIGH,
}

/** 折れ線の線の種類（背景地図のレイヤの描き分け）。長さは Tuning.BASEMAP_*_DP */
enum class LineDash { SOLID, DOT, FINE_DOT, DASH, LONG_DASH, SHORT_DASH }

/**
 * 背景地図の点の記号の形: 飛行機（空港）・三角（山頂）。空港は 20261024-D01 で民間・軍用に分けた:
 * PLANE は塗りつぶしの飛行機（民間（小））、PLANE_RING はそのまわりに丸い輪（民間（大））、PLANE_HOLLOW は白抜きの飛行機（軍用）
 */
enum class MarkShape { PLANE, PLANE_RING, PLANE_HOLLOW, TRIANGLE }

/**
 * 背景地図の点（ランドマークの記号）。sizeDp は記号の幅 [dp]（飛行機は翼の端から端まで、三角は底辺）。
 * 画面上の大きさは縮尺・線の太さの段によらず同じ。色は線の明るさの段によらず、ランドマークの明るさの段（brightness。
 * Tuning.BASEMAP_BRIGHTNESS_FACTORS の値。HudColors.landmark で色に掛ける）だけで変わる（20261022-D01）。
 * - 飛行機: 上から見た塗った記号（白抜きは輪郭だけ）に黒のふち。機首が上で、向きは変えない
 * - 三角: 頂点が上の塗った三角に黒のふち。at は三角の中心（高さの真ん中）
 */
data class MapMark(val at: P, val ink: Ink, val sizeDp: Float, val shape: MarkShape = MarkShape.PLANE, val brightness: Float = 1f)

/**
 * 背景地図の文字（空港の ICAO の略号。20261022-D01）。at は空港の位置、offsetDp だけ右上にずらして、文字の左下を置く。
 * 黒のふちを付けて描く。大きさ（Tuning.BASEMAP_AIRPORT_CODE_SP）は縮尺によらず同じ。brightness はランドマークの明るさの段
 */
data class MapLabel(val text: String, val at: P, val offsetDp: Float, val ink: Ink, val brightness: Float = 1f)

/** 線。dashed は無効 WP の破線、longDash は次の WP への方位線の長い破線（Tuning.ACTIVE_DASH_*）。 */
data class Segment(val a: P, val b: P, val ink: Ink, val dashed: Boolean = false, val bold: Boolean = false, val longDash: Boolean = false)

/** 円弧。角度は画面上の角度（上が 0、時計回り）。 */
/** 距離環。brightness は色の RGB に掛ける数（設定「距離環の明るさ」。Tuning.BASEMAP_BRIGHTNESS_FACTORS。20261103-D01） */
data class Arc(val center: P, val radius: Float, val startDeg: Float, val sweepDeg: Float, val ink: Ink, val brightness: Float = 1f)

/** 文字。at は文字の中心。 */
data class Label(val text: String, val at: P, val ink: Ink, val small: Boolean = false)

/**
 * 画面内の WP。lines は印の近くに出す文字（次の WP は 名前・方位 の2行、ほかは名前だけ）。nameAt は文字の塊の中心
 * （自機の記号などと重なるなら null で、文字を描かない）。linePx は1行の高さ [px]。
 */
data class WpMark(
    val at: P,
    val name: String,
    val ink: Ink,
    val dashed: Boolean,
    val nameAt: P? = null,
    val lines: List<String> = listOf(name),
    val linePx: Float = 0f,
    /** 次の WP か（描く順番に使う。NO FIX 中は色がグレーになるので、色では見分けない） */
    val next: Boolean = false,
)

/**
 * 画面外の次の WP の文字（三角は描かない）。at は自機から WP への線が矢印の枠の縁に当たる点（文字の位置の基準）。
 * lines は上から 距離・名前・方位、textAt は文字の塊の中心、linePx は1行の高さ [px]。
 */
data class EdgeArrow(val at: P, val lines: List<String>, val textAt: P, val ink: Ink, val linePx: Float = 0f) {
    /** 1行にまとめた文字（テスト・ログ用） */
    val text: String get() = lines.joinToString(" ")
}

/**
 * 折れ線（軌跡・背景地図）。widthDp は線の太さ [dp]。dash は線の種類（背景地図のレイヤの描き分け）。
 * brightness は色の RGB に掛ける数（背景地図の設定の明るさ。Tuning.BASEMAP_BRIGHTNESS_FACTORS）。
 */
data class Polyline(val points: List<P>, val ink: Ink, val widthDp: Float, val dash: LineDash = LineDash.SOLID, val brightness: Float = 1f)

/** 三角形の印。tip の向きが angleDeg。 */
data class Pointer(val tip: P, val angleDeg: Float, val sizePx: Float, val ink: Ink)

/** 自機。angleDeg が null なら方位なし（丸で描く）。 */
data class OwnShip(val at: P, val angleDeg: Float?, val ink: Ink)

/** Canvas が描くものすべて（座標は計算済み）。 */
data class HudScene(
    val rect: HudRect,
    val arcs: List<Arc>,
    val segments: List<Segment>,
    val labels: List<Label>,
    val wpMarks: List<WpMark>,
    val arrows: List<EdgeArrow>,
    val pointers: List<Pointer>,
    /** 自機。PAN 中で Fix がなければ null */
    val ownShip: OwnShip?,
    /** 軌跡（WP より下に描く） */
    val trails: List<Polyline> = emptyList(),
    /** 背景地図の線（いちばん下に描く。レイヤの描く順に並んでいる。§8） */
    val baseMap: List<Polyline> = emptyList(),
    /** 背景地図の空港の敷地（線の上、記号の下に塗る。輪の折れ線。20261022-D01） */
    val baseMapAreas: List<Polyline> = emptyList(),
    /** 背景地図の滑走路と延長線（敷地の上、記号の下に描く。延長線が先、滑走路があと。20261024-D04） */
    val baseMapRunways: List<Polyline> = emptyList(),
    /** 背景地図の点（ランドマークの記号。敷地の上、距離環より下に描く） */
    val baseMapMarks: List<MapMark> = emptyList(),
    /** 背景地図の文字（空港の略号。記号の上、距離環より下に描く。20261022-D01） */
    val baseMapLabels: List<MapLabel> = emptyList(),
    /** PAN のときだけ、地図の中心（PAN の中心を描く点）に出す細い十字。PAN でなければ null（20261023-D01） */
    val crosshair: P? = null,
    /**
     * 予測の線（試験の表示。20261208-D01）: 自機からの折れ線（0.5 秒ごとの点）と、何秒先かの目印の点。
     * 設定がオフ・止まっている・PAN 中・NO FIX は null。方位線（ラバーライン）の上に描く。20261122-D03 の平均した方位線は外した
     */
    val predict: PredictDraw? = null,
    /**
     * 予測の距離環（20261209-D01）: 自機を中心にしたシアンの破線の円と、「何分後」の文字。全体が OFF・NO FIX・速さがないときは空。
     * 画面の外に出た環（画面と交わらない・画面を全部囲む）は入れない。PAN 中も自機を中心に描く。距離環の上、予測の線と同じ所に描く。
     * 20261209-D03 から、画面に 1 本残す環（設定した環が 1 本も入らないときだけ）と次の WP の環も入れる（PredictRingDraw.kind）
     */
    val predictRings: List<PredictRingDraw> = emptyList(),
    /**
     * 距離環に分（20261210-D01）: 距離環に書く「その環まで何分か」の文字（シアン）。形が「距離環に分」のときだけ。
     * 予測の距離環と同じく、全体が OFF・NO FIX・速さがないときは空。予測の距離環の文字と同じ所に描く
     */
    val rangeMinutes: List<RangeMinuteDraw> = emptyList(),
    /**
     * WP の環（20261211-D02。前の WP 中心の環 20261210-D02 を広げて、自機中心・WP 中心・中点中心のどれか 1 つ。見た目だけ）: 円の、画面にかかる弧の
     * 折れ線（WP の色の細い破線。文字なし）。設定が OFF・次の WP がない・NO FIX・画面と交わらないときは空。予測の距離環の全体・形・速さによらない。
     * PAN 中も描く。予測の距離環のすぐ下に描く
     */
    val wpRing: List<List<P>> = emptyList(),
    /**
     * 高度の表示（試験。20261210-D03。AltTapeBuilder）: 画面の右の縦の高度テープ。全体が OFF・高度がないときは null。
     * 地図のものより上（いちばん上）に描く。見た目だけ
     */
    val altTape: AltTapeDraw? = null,
) {
    // 描く順番（§6.1。下から）: 背景地図（線 → 点）→ 距離環 → 軌跡 → baseSegments → labels（方位目盛りの文字・距離環の数字）→ otherWpMarks
    // → pointers（方位の三角）→ nextWpSegments → nextWpMarks → arrows（画面外の次の WP の文字）→ 自機。
    // 次の WP の情報（線・印・文字）は、方位の三角・方位目盛りの文字・距離環の数字より上に描く

    /** 自機から次の WP への線（長い破線） */
    val nextWpSegments: List<Segment> get() = segments.filter { it.longDash }

    /** 次の WP への線を除いた線（方位目盛り・方位線・ラバーライン・WP を結ぶ線） */
    val baseSegments: List<Segment> get() = segments.filter { !it.longDash }

    /** 次の WP の印と文字 */
    val nextWpMarks: List<WpMark> get() = wpMarks.filter { it.next }

    /** 次の WP を除いた WP の印と名前 */
    val otherWpMarks: List<WpMark> get() = wpMarks.filter { !it.next }
}

/**
 * 予測の線の画面の点（points は自機から先へ。marks は目印の点の位置）。20261208-D01。
 * tip: 先端の三角印（20261209-D02。ラバーラインの三角と同じ形・大きさ。向きは最後の区間の向き）。先端が画面の外なら null
 */
data class PredictDraw(val points: List<P>, val marks: List<P>, val tip: Pointer? = null)

/**
 * 予測の距離環の 1 本（20261209-D01）: 中心（自機）・半径 [px]・何分後か・文字の中心（文字は描く側で「30分」「30 min」にする）。
 * 20261209-D03: 種類（設定した環・画面に 1 本残す環・次の WP の環）。文字が他の環の文字と重なるときは labelAt が null（文字を省く）
 */
data class PredictRingDraw(val center: P, val radiusPx: Float, val minutes: Int, val labelAt: P?, val kind: PredictRingKind = PredictRingKind.SET)

/**
 * 距離環に分の 1 つ（20261210-D01）: 文字（「<1 min」「2 min」。日本語も同じ）と文字の中心。
 * point は距離環と縦の線の交わりの点（文字はこの点のすぐ右）、ring は何本目の距離環か（1 = R1）
 */
data class RangeMinuteDraw(val text: String, val at: P, val point: P, val ring: Int)

/**
 * 予測の距離環の種類（20261209-D03）: SET 設定した環（シアンの短い破線・「30分」）、KEEP 画面に 1 本残す環（シアンの点線・「約30分」）、
 * WP 次の WP の環（WP の色の一点鎖線・「WP 42分」）
 */
enum class PredictRingKind { SET, KEEP }

/** 描画の寸法 [px]。画面密度に合わせて ui 側で作る。 */
data class HudMetrics(
    val tickMinor: Float = Tuning.HUD_TICK_MINOR_DP,
    val tickMajor: Float = Tuning.HUD_TICK_MAJOR_DP,
    val labelGap: Float = Tuning.HUD_LABEL_GAP_DP,
    val edgeInset: Float = Tuning.HUD_EDGE_INSET_DP,
    val arrowTextGap: Float = Tuning.HUD_ARROW_TEXT_GAP_DP,
    /** ARC の自機の位置（回避枠の下端 = WP ボタン列の上端からの距離）: 標準 */
    val arcOriginFromBottom: Float = Tuning.HUD_ARC_ORIGIN_DP,
    /** ARC の自機の位置: 高め。後方の WP・矢印に余裕を持たせる */
    val arcOriginFromBottomHigh: Float = Tuning.HUD_ARC_ORIGIN_HIGH_DP,
    /** ARC の自機の位置: さらに高め */
    val arcOriginFromBottomHigher: Float = Tuning.HUD_ARC_ORIGIN_HIGHER_DP,
    /** North Up: 縮尺の距離環と画面の端・回避枠の上下の間の余白 */
    val northUpEdgeMargin: Float = Tuning.HUD_NORTH_UP_EDGE_MARGIN_DP,
    val pointerSize: Float = Tuning.HUD_POINTER_DP,
    /** 矢印の文字の1行の高さ（重なったときにずらす量） */
    val arrowLabelLine: Float = Tuning.HUD_ARROW_LABEL_LINE_DP,
    /** 矢印の文字の1文字の幅の目安（等幅 11sp） */
    val labelCharWidth: Float = Tuning.HUD_LABEL_CHAR_WIDTH_DP,
    /** AUTO 縮尺: 次の WP を、矢印の枠からさらにこれだけ内側に収める（名前の文字の分） */
    val fitMargin: Float = Tuning.HUD_FIT_MARGIN_DP,
    /** 自機の記号の大きさの目安（半幅・半高）。WP の名前・矢印の文字はここを避ける */
    val ownShipClear: Float = Tuning.HUD_OWN_SHIP_CLEAR_DP,
    /** WP の印の中心から名前の中心まで（上、入らなければ下） */
    val wpNameOffset: Float = Tuning.HUD_WP_NAME_OFFSET_DP,
    /** 方位目盛りの文字の大きさの目安（矢印の文字を避けるときに使う）: 半幅・半高 */
    val compassLabelHalf: Float = Tuning.HUD_COMPASS_LABEL_HALF_DP,
    /** AUTO: 見えている隣り合う目標どうしの、画面上の最小の間隔 */
    val wpMinSep: Float = Tuning.AUTO_WP_MIN_SEP_DP,
    /** 1dp の画面の長さ [px]（dp で決めた大きさを px に直す。20261023-D02 で空港の略号の重なりの判定に足した） */
    val density: Float = 1f,
) {
    fun scaled(k: Float) = HudMetrics(
        tickMinor * k, tickMajor * k, labelGap * k, edgeInset * k, arrowTextGap * k,
        arcOriginFromBottom * k, arcOriginFromBottomHigh * k, arcOriginFromBottomHigher * k, northUpEdgeMargin * k, pointerSize * k,
        arrowLabelLine * k, labelCharWidth * k, fitMargin * k, ownShipClear * k, wpNameOffset * k, compassLabelHalf * k,
        wpMinSep * k, density * k,
    )
}

/**
 * 地図の上に重ねた表示の大きさ [px]。上: 上部バー・数値、右: 操作列の幅、下: WP ボタン列から下（プロファイル・
 * ナビゲーションバー）、左: 再生の操作列の右端（REPLAY のときだけ）。rightSpan は操作列のある高さの範囲（描画の枠の座標）。null なら上の表示の下端から下の表示の上端まで。
 */
data class HudInsets(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    val rightSpan: ClosedFloatingPointRange<Float>? = null,
)
