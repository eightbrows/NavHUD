package io.github.eightbrows.navhud.core.sound

import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.ReachReason
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.PassDetector
import io.github.eightbrows.navhud.core.nav.SidePassDetector
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.activePreset

/**
 * WP までの直線距離で音を鳴らす決まり。Android に依存しない。NavEngine が Fix を 1 点入れるたびに、到達の判定のあとで呼ぶ。
 *
 * - 相手の WP: ふだんは次の WP。半径で到達にした WP は、通り過ぎるまで相手のまま（その間、新しい次の WP の音は鳴らさない）
 * - 鳴らす: 相手の WP に今までいちばん近づいた距離より近い枠の距離を越えて、今の点でその距離以下になったとき。
 *   いちばん近づいた距離で見るので、離れてまた近づいても、同じ枠は 1 つの WP で 1 回だけ
 * - 相手が変わったとき（起動・シーク・WP リストの変更も）は、そのときの距離から数え始める。もう距離の中にある枠は鳴らさない
 * - 1 点で複数の枠を越えたら、いちばん近い距離の枠だけ（通過は 0 m として比べる）。同じ距離の枠は番号の順に続けて
 *
 * 「通り過ぎた」は自動縮尺の待ちと同じ決まり（SidePassDetector.updatePassed）。これは走行中で GPS の方位が使えるときだけ働くので、
 * 方位のない記録・ごくゆっくり離れたときに待ちが終わらない。そこで音だけは、次のどちらかでも待ちを終える:
 * - 通過判定と同じ「いちばん近づいた距離から passDepartM 以上離れた状態が passHoldSec 続いた」（方位と速さを使わない。通過判定の ON / OFF と距離の上限によらない）
 * - あとで到達した WP を先に通り過ぎた
 */
class WpSoundCues {

    /** 到達したが、まだ通り過ぎていない WP */
    private class Held(val index: Int, val lat: Double, val lon: Double) {
        val key = Triple(index, lat, lon)
        private val side = SidePassDetector()
        private var closestM = Double.POSITIVE_INFINITY
        private var farSinceMs: Long? = null

        fun passed(fix: Fix, prev: Fix?, wp: Waypoint, s: NavSettings): Boolean {
            val bySide = side.updatePassed(fix, wp, key, s)
            val now = Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon)
            closestM = minOf(closestM, now, if (prev == null) now else PassDetector.segmentDistanceM(prev, fix, wp))
            val p = s.activePreset
            if (now < closestM + p.passDepartM) farSinceMs = null else if (farSinceMs == null) farSinceMs = fix.timeMs
            return bySide || farSinceMs?.let { fix.timeMs - it >= p.passHoldSec * 1000L } == true
        }
    }

    /** 到達した順。先頭が音の相手 */
    private val held = ArrayDeque<Held>()

    /** 音の相手の WP と、数え始めてからいちばん近づいた距離 [m]（点での距離） */
    private var targetKey: Any? = null
    private var minM = Double.POSITIVE_INFINITY

    /** 次の点で、その前の点の距離から数え直す */
    private var rebase = false

    fun reset() {
        held.clear()
        targetKey = null
        rebase = false
    }

    /** 次の WP を手で変えた: 通り過ぎるのを待たず、新しい次の WP に移る */
    fun stopHolding() = held.clear()

    /** 鳴らせる状態（LIVE か ×1 の再生中）が切り替わった: そのときの距離から数え直す */
    fun rebase() {
        rebase = true
    }

    /**
     * 1 点を入れて、鳴らす音（番号の順。なければ空）を返す。
     * @param prev 1 つ前の点（起動・シークの直後は null）
     * @param waypoints この点の到達の判定のあとのリスト
     * @param nextBefore この点の到達の判定の前の、次の WP の番号
     * @param next 判定のあとの、次の WP の番号
     * @param reached この点で到達にした WP と理由（到達した順）
     * @param audible 鳴らせる状態か。false の間は、いつも今の距離から数え直す
     */
    fun onFix(
        fix: Fix, prev: Fix?, waypoints: List<Waypoint>, nextBefore: Int?, next: Int?, reached: List<Pair<Int, ReachReason>>,
        s: NavSettings, audible: Boolean,
    ): List<WpSound> {
        // 消した・動かした・未到達に戻した・無効にした WP は待たない
        held.removeAll { h -> waypoints.getOrNull(h.index).let { it == null || !it.reached || !it.enabled || it.lat != h.lat || it.lon != h.lon } }

        val on = if (s.wpSound && audible) s.wpSoundSlots.filter { it.on } else emptyList()
        val hit = mutableListOf<WpSoundSlot>()
        aim(held.firstOrNull()?.index ?: nextBefore, waypoints, prev ?: fix)?.let { wp ->
            val now = Geo.distanceM(fix.lat, fix.lon, wp.lat, wp.lon)
            on.filterTo(hit) { it.distanceM != WpSoundSlot.PASSED && minM > it.distanceM && now <= it.distanceM }
            minM = if (audible) minOf(minM, now) else now
        }

        var passed = false
        for ((i, reason) in reached) when (reason) {
            ReachReason.SIDE, ReachReason.PASS -> {
                passed = true
                held.clear()
            }
            else -> waypoints.getOrNull(i)?.let { held.addLast(Held(i, it.lat, it.lon)) }
        }
        // どれも 1 点ずつ追いかけるので、途中で打ち切らない
        val done = held.toList().map { it.passed(fix, prev, waypoints[it.index], s) }.lastIndexOf(true)
        if (done >= 0) {
            passed = true
            repeat(done + 1) { held.removeFirst() }
        }
        if (passed) on.filterTo(hit) { it.distanceM == WpSoundSlot.PASSED }

        // 相手が変わったら、この点の距離から数え始める
        aim(held.firstOrNull()?.index ?: next, waypoints, fix)
        val nearest = hit.minOfOrNull { it.distanceM } ?: return emptyList()
        return hit.filter { it.distanceM == nearest }.map { it.sound }
    }

    /** 音の相手を i にする。変わったら（数え直すときも）from の距離から数え始める */
    private fun aim(i: Int?, waypoints: List<Waypoint>, from: Fix): Waypoint? {
        val wp = i?.let(waypoints::getOrNull)
        val key = wp?.let { Triple(i, it.lat, it.lon) }
        if (key != targetKey || rebase) {
            targetKey = key
            minM = if (wp == null) Double.POSITIVE_INFINITY else Geo.distanceM(from.lat, from.lon, wp.lat, wp.lon)
        }
        rebase = false
        return wp
    }
}
