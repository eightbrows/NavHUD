package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.nav.TrackPoint
import kotlin.math.cos
import kotlin.math.sin

/**
 * REPLAY の読み込んだ軌跡の平面の座標（20261216-D07。20261216-A01 の G2）。
 * 軌跡の全部の点を一度だけ、基準点（baseLat, baseLon）からの東・北 [m]（Geo.toEN）に直して持つ。画面に置くときは、
 * 基準点の画面の位置への平行移動と、画面の上の向きの回転だけをする（View）。点ごとに緯度・経度から投影し直さない。
 *
 * 作り直すのは、軌跡・縮尺（pxPerM）・画面の大きさ・基準点が変わったときだけ（HudSceneBuilder の覚え）。基準点は作ったときの
 * 地図の基準の地点（自機・PAN の中心）で、そこから Tuning.TRACK_PLANE_REBASE_M より離れたら作り直す（rebaseNeeded）。
 *
 * ずれ: Geo.toEN は 2 点の中間の緯度の cos を東西に掛けるので、基準点と地図の基準の地点が違うと、画面の点がわずかにずれる。
 * ずれ [px] ≒ sin(緯度) / 2 × 地図の基準の地点からの画面の距離 [px] × 基準点までの距離 / 地球の半径
 * （縮尺によらない。3 km・画面の端 750 px・緯度 45° で約 0.12 px）。基準点が地図の基準の地点と同じなら、点は今までの投影と同じ値。
 */
class TrackPlane(
    val track: List<TrackPoint>,
    val baseLat: Double,
    val baseLon: Double,
    /** 縮尺 [px/m]。描く先の道筋（px）はこの縮尺で作る */
    val pxPerM: Double,
) {
    /** 基準点からの東・北 [m] */
    val es = DoubleArray(track.size)
    val ns = DoubleArray(track.size)

    init {
        for (i in track.indices) {
            val en = Geo.toEN(baseLat, baseLon, track[i].lat, track[i].lon)
            es[i] = en.e
            ns[i] = en.n
        }
    }

    val size: Int get() = es.size

    /** 基準点が地図の基準の地点から離れすぎたか（作り直す） */
    fun rebaseNeeded(refLat: Double, refLon: Double): Boolean =
        Geo.distanceM(baseLat, baseLon, refLat, refLon) > Tuning.TRACK_PLANE_REBASE_M

    /**
     * 平面の点を画面に置いたもの: 最初の count 点（と、あれば最後に tail）。点の値は HudProjection.toScreen と同じ式で求める
     * （画面の位置 = 基準点の画面の位置 at + 回転した平面の点 × 縮尺）。描く先は、平面の道筋（px。東 = +x、北 = −y）を
     * at へ平行移動し、rotateDeg だけ回して描く（点ごとに置き直さない）
     */
    class View(val plane: TrackPlane, val count: Int, val tail: P?, private val proj: HudProjection, refLat: Double, refLon: Double) : AbstractList<P>(), RandomAccess {
        /** 基準点の画面の位置 [px] */
        val atX: Double
        val atY: Double

        init {
            val at = proj.toScreenD(Geo.toEN(refLat, refLon, plane.baseLat, plane.baseLon))
            atX = at.first
            atY = at.second
        }

        /** 平面の道筋を画面の向きにする回転 [度]（Canvas の向き: 時計回り） */
        val rotateDeg: Float get() = (-proj.upDeg).toFloat()

        override val size: Int get() = count + (if (tail != null) 1 else 0)

        override fun get(index: Int): P {
            if (index == count && tail != null) return tail
            if (index !in 0 until count) throw IndexOutOfBoundsException("$index / $size")
            val s = Geo.toScreen(EN(plane.es[index], plane.ns[index]), proj.upDeg)
            return P((atX + s.right * proj.pxPerM).toFloat(), (atY - s.fwd * proj.pxPerM).toFloat())
        }

        /** tail を平面の道筋の座標 [px]（東 = +x、北 = −y）に戻したもの。tail がなければ null */
        fun tailOnPlane(): Pair<Float, Float>? = tail?.let { t ->
            val h = Math.toRadians(proj.upDeg)
            val dx = t.x - atX
            val dy = t.y - atY
            (dx * cos(h) - dy * sin(h)).toFloat() to (dx * sin(h) + dy * cos(h)).toFloat()
        }

        /** 同じ平面なら、点の数・tail・置き方で比べる（点を全部求めない）。ほかは点を順に比べる（一覧の決まりどおり） */
        override fun equals(other: Any?): Boolean =
            if (other is View && other.plane === plane) other.count == count && other.tail == tail && other.proj == proj && other.atX == atX && other.atY == atY
            else super.equals(other)

        override fun hashCode(): Int = super.hashCode()
    }
}
