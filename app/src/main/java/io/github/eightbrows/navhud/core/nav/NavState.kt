package io.github.eightbrows.navhud.core.nav

import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.settings.NavSettings

/** 位置のもと。 */
enum class SourceKind { LIVE, REPLAY }

/** 画面が見る計算済みの値。画面はこれだけを見る。 */
data class NavState(
    /** 現在時刻（epoch ms）。LIVE は端末の時刻、REPLAY はトラックの時刻。まだ時刻がなければ null */
    val nowMs: Long? = null,
    /** 最後に受け取った Fix */
    val fix: Fix? = null,
    val noFix: Boolean = true,
    /**
     * 位置の状態（20261209-D06。上部バーの FIX / WEAK / NO FIX。見た目だけ）。noFix と、最後の位置の水平の精度・受け取ってからの時間で決める
     */
    val fixStatus: FixStatus = FixStatus.NO_FIX,
    val heading: Heading = Heading.NONE,
    /**
     * 予測の線（試験の表示。20261208-D01。PredictLine）: 自機からの点と目印の点。画面に線を描くだけに使う
     * （地図の向き・HDG の数値・到達の判定・GS・ETA には使わない）。設定がオフ・NO FIX・PAN 中・止まっているときは null。
     * 20261122-D03 の平均した方位（avgHeadingDeg）は外した。20261209-D01 から、線の長さは画面の上で決まった長さ（方位の目盛りのある環まで）
     */
    val predict: PredictPath? = null,
    /**
     * 予測の距離環（20261209-D01。PredictRings）: 自機を中心にした「速さ × 時間」の環。速さは ETA と同じ平均の速さ。
     * 全体が OFF・NO FIX・速さがない（ETA が出ない速さ）・ON の枠がないときは null。PAN 中も出す。見た目だけ
     */
    val predictRings: PredictRingsState? = null,
    /** 画面の対地速度 GS [m/s]（20261121-D01 から、直前の移動のプリセットの「GS の平均」秒の平均。1 秒なら今の点の速さ） */
    val groundSpeedMps: Float? = null,
    /** 標高（海抜高度）[m]: AltitudeConverter で求めた海抜高度（Fix.mslAltM）、なければ 楕円体高 − 標高オフセット（20261025-D08） */
    val altM: Double? = null,
    /**
     * 地上高 [m] = 海抜高度 − その場所の最高標高（maxelev.bin。20261025-D07）。海抜高度は Fix.mslAltM、なければ altM。
     * NO FIX・高さがない・範囲外・unknown・最高標高のファイルがまだないときは null。負になってもそのまま
     */
    val aglM: Double? = null,
    /**
     * V/S（昇降率）[m/min]（20261104-D03 で RATE を置き換えた）: 高さ（ALT と同じ）の点ごとの傾きを時定数 τ = 8 秒でなまらせた値（20261108-D01）。上りが正。
     * NO FIX・測り始め（測り直し）から τ 秒たっていないときは null（表示 "---"）
     */
    val verticalSpeedMpm: Double? = null,
    /**
     * 高度の表示（20261210-D03。AltTapeState）: 目盛りの幅・足元の地面の標高・次の WP の標高。全体が OFF なら null。
     * 高度・V/S・AGL は上の altM・verticalSpeedMpm・aglM（数値の欄と同じ値）を使う。見た目だけ
     */
    val altTape: AltTapeState? = null,
    val waypoints: List<Waypoint> = emptyList(),
    val nextWpIndex: Int? = null,
    /** 次WPへの方位（真北, 0..360） */
    val nextWpBearingDeg: Double? = null,
    val nextWpDistanceM: Double? = null,
    /** 次WPの到着予定（epoch ms） */
    val etaMs: Long? = null,
    /** 次WPの目標時刻までの秒数（過ぎたら負） */
    val targetCountdownSec: Long? = null,
    /** 次WPの締切時刻までの秒数（過ぎたら負） */
    val deadlineCountdownSec: Long? = null,
    val sourceKind: SourceKind = SourceKind.REPLAY,
    /** 再生中なら true、一時停止中なら false（LIVE では常に true） */
    val playing: Boolean = false,
    /** 表示に使う設定（表示モード、距離環など） */
    val settings: NavSettings = NavSettings(),
    /** 縮尺 [m]（ARC では基準の距離環が左右端に接する距離、North Up では縮尺の距離環。方位サークルはその1つ外側） */
    val rangeM: Double = 1_000.0,
    /** 縮尺の AUTO が ON */
    val rangeAuto: Boolean = true,
    /** PAN（ドラッグで地図を動かしている）なら、その表示。null なら通常（自機が基準） */
    val pan: PanView? = null,
    /** LIVE の軌跡（起動してからの分、間引き済み） */
    val liveTrail: List<TrackPoint> = emptyList(),
    /** REPLAY のトラック全体（間引き済み）。再生済みの部分は fix の時刻まで */
    val replayTrack: List<TrackPoint> = emptyList(),
    /**
     * 歩数（20261124-D01）: REPLAY で、歩数（steps.csv）のある軌跡を読み込んでいるとき、今の時刻（トラックの時計）までの歩数。
     * ほかは null。今は向き・到達の判定などには使わない
     */
    val steps: StepsState? = null,
    /**
     * 位置（Fix）がなく PAN でもないときに、地図の中心にする地点（緯度, 経度）（20261024-D04）。前回最後にいた位置（LIVE で覚えた位置）、
     * なければ皇居（Tuning.DEFAULT_MAP_CENTER_*）。null なら今までどおり地図を描かない
     */
    val idleCenter: Pair<Double, Double>? = null,
)

/**
 * PAN の表示: 地点 (lat, lon) を表示枠の中心に置き、画面の上を upDeg にする。
 * ARC ではドラッグを始めた時点の機首方位で向きを固定する（North Up は 0）。
 */
data class PanView(val lat: Double, val lon: Double, val upDeg: Double)

/**
 * 予測の線（20261208-D01。20261209-D01 で方位だけの予測にした）: points は自機からの東・北 [m]（0.5 秒ごとの向きを、環までの長さに
 * 等しい長さでつないだ点。最初は自機の (0, 0)）、marks は何秒先かの目印の点の番号（予測する秒数が 20 秒以下は 5 秒ごと、それより長いと 10 秒ごと）。
 * headingDeg は始まりの向き（カルマンで推定した速度の向き）、endHeadingDeg は先端（予測する秒数のあと）の向き、reachM は環の半径 [m]
 */
data class PredictPath(
    val points: List<EN>,
    val marks: List<Int>,
    val headingDeg: Double = 0.0,
    val endHeadingDeg: Double = 0.0,
    val reachM: Double = 0.0,
)
