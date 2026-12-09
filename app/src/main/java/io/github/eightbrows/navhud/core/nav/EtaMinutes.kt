package io.github.eightbrows.navhud.core.nav

/**
 * 次の WP の ETA の残り時間 [分]（20261209-D03 の次の WP の環の文字。20261209-D04 から次の WP の文字のいちばん上の行）。
 * 画面の ETA と同じ値（進み具合の係数を掛けた etaMs）から、(ETA − 今の時刻) を分に四捨五入する（0 より小さくしない）。
 * 60 分以上も分のまま（「125分」）。ETA か今の時刻がないときは null（出さない）
 */
object EtaMinutes {
    /**
     * 次の WP の文字のいちばん上の行の分（20261209-D06）: of の分を Tuning.WP_ETA_MINUTES_MAX（999）で止める（それより長くても 999。「+」は付けない）。
     * 文字は日本語・英語とも「16 min」
     */
    fun label(etaMs: Long?, nowMs: Long?): Int? = of(etaMs, nowMs)?.coerceAtMost(io.github.eightbrows.navhud.core.Tuning.WP_ETA_MINUTES_MAX)

    fun of(etaMs: Long?, nowMs: Long?): Int? {
        if (etaMs == null || nowMs == null) return null
        return kotlin.math.max(0L, kotlin.math.round((etaMs - nowMs) / 60_000.0).toLong()).toInt()
    }
}
