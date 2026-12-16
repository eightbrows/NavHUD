package io.github.eightbrows.navhud.core.view

import java.util.concurrent.atomic.AtomicInteger

/**
 * 前に作った背景地図と軌跡の覚え（HudSceneBuilder.build に渡す。画面ごとに 1 つ）。
 * 作るのに使ったものが全部同じなら、前の結果をそのまま使う（LIVE は 0.2 秒ごとに時刻だけ進むので、位置・向き・縮尺・PAN・
 * 画面の大きさ・地図の設定が変わらない回は作らない）。結果は作ったときと同じなので、描くものは変わらない。
 * REPLAY の読み込んだ軌跡は、平面の座標（TrackPlane）を覚えて、位置・向きが変わっても作り直さない（20261216-D07）
 */
class HudSceneCache {
    internal val map = Memo<BaseMapScene>()
    internal val trails = Memo<List<Polyline>>()

    /** REPLAY の軌跡の平面の座標（20261216-D07）: 鍵（軌跡・縮尺・画面の大きさ）が同じで、基準点が地図の基準の地点から離れすぎていなければ前のもの */
    internal val plane = PlaneMemo()

    internal class PlaneMemo {
        private var key: List<Any?>? = null
        private var value: TrackPlane? = null

        fun get(key: List<Any?>, refLat: Double, refLon: Double, make: () -> TrackPlane): TrackPlane {
            value?.let { if (key == this.key && !it.rebaseNeeded(refLat, refLon)) return it }
            return make().also {
                this.key = key
                value = it
            }
        }
    }

    /** 鍵が前と同じなら前の値、違えば make で作って覚える */
    internal class Memo<T> {
        private var key: List<Any?>? = null
        private var value: T? = null

        @Suppress("UNCHECKED_CAST")
        fun get(key: List<Any?>, make: () -> T): T {
            if (key == this.key) return value as T
            return make().also {
                this.key = key
                value = it
            }
        }
    }

    /** 鍵の中で、中身ではなく同じものかで比べる（大きな一覧・背景地図。中身は変えないので、同じものなら同じ） */
    internal class Same(private val v: Any?) {
        override fun equals(other: Any?) = other is Same && other.v === v

        override fun hashCode() = System.identityHashCode(v)
    }
}

/**
 * 作り直しの回数（開発者モードのログ用）。HudScene・背景地図・軌跡を作るたびと、画面のいちばん上の部品を組み直すたび、
 * NavState を画面に出すたび（前と違う値を出したとき）、HUD を描くたびに 1 足す。画面の側が 1 秒ごとに読んで 0 に戻す（take）
 */
object RebuildCounts {
    val scene = AtomicInteger()
    val map = AtomicInteger()
    val trails = AtomicInteger()
    val screen = AtomicInteger()
    val state = AtomicInteger()
    val draw = AtomicInteger()

    /** メイン画面の部品を組み直した回数（20261216-D06）: 上部バー・数値の欄・右の操作列・WP ボタン列・標高プロファイル・左の列 */
    val topBar = AtomicInteger()
    val numbers = AtomicInteger()
    val side = AtomicInteger()
    val wpStrip = AtomicInteger()
    val profile = AtomicInteger()
    val track = AtomicInteger()

    /** 1 秒の回数（HudScene・背景地図・軌跡（REPLAY の読み込んだ軌跡は平面の座標を作った回数）・画面のいちばん上・NavState を出した・HUD を描いた・メイン画面の部品ごと） */
    data class Counts(
        val scene: Int, val map: Int, val trails: Int, val screen: Int, val state: Int, val draw: Int,
        val topBar: Int = 0, val numbers: Int = 0, val side: Int = 0, val wpStrip: Int = 0, val profile: Int = 0, val track: Int = 0,
    )

    /** 今までの回数を返して 0 に戻す */
    fun take(): Counts =
        Counts(
            scene.getAndSet(0), map.getAndSet(0), trails.getAndSet(0), screen.getAndSet(0), state.getAndSet(0), draw.getAndSet(0),
            topBar.getAndSet(0), numbers.getAndSet(0), side.getAndSet(0), wpStrip.getAndSet(0), profile.getAndSet(0), track.getAndSet(0),
        )
}
