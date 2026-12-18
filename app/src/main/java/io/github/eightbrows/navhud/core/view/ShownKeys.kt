package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.EtaMinutes
import io.github.eightbrows.navhud.core.nav.NavState

/**
 * 画面に出る値が前と変わったかの比べ方（20261216-D02）。比べるのは、この鍵が同じかどうか。
 *
 * 入れ忘れで表示が古いまま残らないように、比べない（または形を変えて比べる）値だけを一覧にし、NavState のほかの値はそのまま全部比べる
 * （NavState に値が増えたら、何もしなくても比べる側に入る）。一覧が NavState の項目の名前と合っていることは ShownKeysTest で確かめる。
 *
 * - screen: 0.2 秒ごとの tick で NavState を出すか（出さなければ画面を組み直さない）。時刻と ETA は表示の秒で、次の WP の文字の分は分で、
 *   再生位置のスライダーは軌跡の長さを Tuning.SEEK_KEY_STEPS に分けた位置で比べる
 * - hud: HUD の HudScene を作り直して描き直すか。HUD に使わない値（数値の欄・上部バー・左の列だけが使う値）は比べない。
 *   時刻は使わず、次の WP の文字の分だけを分で比べる
 */
object ShownKeys {

    /** 画面に出すかの鍵で、そのまま比べない NavState の値（下の値に直して比べる） */
    val SCREEN_NOT_COMPARED: Set<String> = setOf("nowMs", "etaMs")

    /**
     * 画面に出すかの鍵。rest は SCREEN_NOT_COMPARED を null にした NavState。
     * timeSec は時刻の秒（数値の欄の TIME）、etaSec は ETA の秒（数値の欄の ETA）、etaMinutes は次の WP の文字の分（HUD）、
     * seekStep は再生位置のスライダーの位置（REPLAY で軌跡があるときだけ。ほかは null）
     */
    data class Screen(val rest: NavState, val timeSec: Long?, val etaSec: Long?, val etaMinutes: Int?, val seekStep: Long?)

    /**
     * @param seek REPLAY の再生位置のスライダーの範囲（軌跡の最初と最後の時刻）。スライダーを出していないとき（LIVE・軌跡がない）は null
     */
    fun screen(s: NavState, seek: LongRange? = null): Screen = Screen(
        rest = s.copy(nowMs = null, etaMs = null),
        timeSec = s.nowMs?.let { Math.floorDiv(it, 1000L) },
        etaSec = s.etaMs?.let { Math.floorDiv(it, 1000L) },
        etaMinutes = EtaMinutes.label(s.etaMs, s.nowMs),
        seekStep = seekStep(s.nowMs, seek),
    )

    /** スライダーの位置（TrackColumn と同じく、今の時刻を範囲に収めて割合にする）を SEEK_KEY_STEPS に分けた番号 */
    private fun seekStep(nowMs: Long?, seek: LongRange?): Long? {
        if (seek == null || seek.last <= seek.first) return null
        val now = (nowMs ?: seek.first).coerceIn(seek.first, seek.last)
        return (now - seek.first) * Tuning.SEEK_KEY_STEPS / (seek.last - seek.first)
    }

    /**
     * HUD の鍵で比べない NavState の値: 時刻（nowMs。次の WP の文字の分は etaMinutes で見る）・ETA（etaMs。同じ）と、
     * HUD に使わない値（数値の欄の GS・WP の方位と距離・カウントダウン、上部バーの位置の状態、左の列の再生中か、AUTO の文字、縮尺のボタンの ▲、歩数）
     */
    val HUD_NOT_COMPARED: Set<String> = setOf(
        "nowMs", "etaMs", "fixStatus", "groundSpeedMps", "nextWpBearingDeg", "nextWpDistanceM",
        "targetCountdownSec", "deadlineCountdownSec", "playing", "rangeAuto", "rangeWidenedSteps", "steps",
    )

    /** HUD の鍵。rest は HUD_NOT_COMPARED を初めの値にした NavState、etaMinutes は次の WP の文字の分 */
    data class Hud(val rest: NavState, val etaMinutes: Int?)

    private val BLANK = NavState()

    fun hud(s: NavState): Hud = Hud(
        rest = s.copy(
            nowMs = BLANK.nowMs,
            etaMs = BLANK.etaMs,
            fixStatus = BLANK.fixStatus,
            groundSpeedMps = BLANK.groundSpeedMps,
            nextWpBearingDeg = BLANK.nextWpBearingDeg,
            nextWpDistanceM = BLANK.nextWpDistanceM,
            targetCountdownSec = BLANK.targetCountdownSec,
            deadlineCountdownSec = BLANK.deadlineCountdownSec,
            playing = BLANK.playing,
            rangeAuto = BLANK.rangeAuto,
            rangeWidenedSteps = BLANK.rangeWidenedSteps,
            steps = BLANK.steps,
        ),
        etaMinutes = EtaMinutes.label(s.etaMs, s.nowMs),
    )
}
