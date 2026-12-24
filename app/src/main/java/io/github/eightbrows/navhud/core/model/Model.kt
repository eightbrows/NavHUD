package io.github.eightbrows.navhud.core.model

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/** 位置1件。実機GPSとリプレイで共通。 */
data class Fix(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    /** 楕円体高（生値）。表示時に標高オフセットを引く。 */
    val altRawM: Double? = null,
    val speedMps: Float? = null,
    /** 進行方位（真北, 0..360）。null = 方位なし。 */
    val bearingDeg: Float? = null,
    val horizAccM: Float? = null,
    /** 方位の精度 [°]。端末が出さなければ null */
    val bearingAccDeg: Float? = null,
    /**
     * 海抜高度 [m]（Android の AltitudeConverter で楕円体高から求めた値。API 34 以上で求められたときだけ）。
     * null なら、地上高の計算は楕円体高 − 標高オフセットを使う
     */
    val mslAltM: Double? = null,
    /**
     * 端末の起動からの経過時間 [ns]（track.csv の elapsed_realtime_ns）。歩数（steps.csv）との時刻合わせだけに使う。
     * 列がない記録・LIVE では null
     */
    val elapsedNs: Long? = null,
)

data class Waypoint(
    val name: String,
    val lat: Double,
    val lon: Double,
    val eleM: Double? = null,
    val targetTime: LocalTime? = null,
    val deadlineTime: LocalTime? = null,
    val enabled: Boolean = true,
    val reached: Boolean = false,
    /** この WP の到達半径 [m]。null なら全体の設定（NavSettings.reachRadiusM） */
    val radiusM: Double? = null,
    /** 到達した理由・時刻・最接近（WP 一覧に出す）。未到達なら null。保存しない */
    val reach: ReachInfo? = null,
)

/** 到達の理由。 */
enum class ReachReason {
    /** WP ごとの半径 */
    RADIUS,

    /** 到着半径 */
    ARRIVAL,

    /** 真横通過 */
    SIDE,

    /** 通過判定（予備） */
    PASS,

    /** 手動（WP ボタン） */
    MANUAL,
}

/**
 * 到達した理由と、そのときの様子。
 * @param timeMs 到達した Fix の時刻（REPLAY ではログの時刻）。手動では、そのときの時刻（分からなければ null）
 * @param closestM その WP にいちばん近づいた距離 [m]。手動では null
 * @param viaSeek シークで飛ばした区間の判定で到達した
 * @param replay REPLAY で自動で到達したときだけ（LIVE・手動では null）
 */
data class ReachInfo(
    val reason: ReachReason, val timeMs: Long?, val closestM: Double? = null, val viaSeek: Boolean = false,
    val replay: ReplayReach? = null,
)

/**
 * REPLAY で自動で到達した WP を、後方へのシークで未到達に戻すための覚え。
 * @param track どの軌跡の再生か（読み込むたびに変わる番号。NavEngine が付ける）。時刻だけでは、ほかの軌跡での到達と見分けられない
 * @param fromMs その WP が次の WP になって、判定を始めた Fix の時刻
 * @param fromCheck その Fix で始めた判定（0 半径・1 真横通過・2 通過判定。前の WP に同じ Fix で到達したときは途中から）
 */
data class ReplayReach(val track: Int, val fromMs: Long, val fromCheck: Int)

/**
 * 実際に使われている方位ソース。GPS = GPS の方位（保持中は Heading.held）、TRACK = 位置から求める向き（画面の付記 TRK）。
 */
enum class HeadingSrc { GPS, TRACK, NONE }

/** Live GPS / Replay。 */
interface PositionSource {
    val fixes: Flow<Fix>
}
