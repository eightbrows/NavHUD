package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.model.Waypoint
import java.time.ZoneId
import java.util.Locale

/**
 * 読み込んだ結果のひとことの中身。文は画面の側で言語のリソースから組み立てる
 * （「WP 6 件（うち無効 1）を読み込みました（wp_profile.csv）」「軌跡 11,172 点・7:52〜11:01（track.csv）」）。Android に依存しない。
 */
object LoadSummary {

    /** WP の数と、そのうち無効の数 */
    data class Waypoints(val count: Int, val disabled: Int)

    /** 軌跡の点の数（3 桁ごとにカンマ）と、最初と最後の時刻（ローカル。同じ日なら "7:52"、日をまたぐなら "8/14 7:52"） */
    data class Track(val points: String, val start: String, val end: String)

    fun waypoints(wps: List<Waypoint>): Waypoints = Waypoints(wps.size, wps.count { !it.enabled })

    /** 点の数（3 桁ごとにカンマ） */
    fun points(n: Int): String = "%,d".format(Locale.US, n)

    /** 点がなければ null */
    fun track(fixes: List<Fix>, zone: ZoneId): Track? {
        if (fixes.isEmpty()) return null
        val (start, end) = HudFormat.span(fixes.minOf { it.timeMs }, fixes.maxOf { it.timeMs }, zone)
        return Track(points(fixes.size), start, end)
    }
}
