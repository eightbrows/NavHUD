package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.FIX_T0
import io.github.eightbrows.navhud.core.TestGeo
import io.github.eightbrows.navhud.core.fixAt
import io.github.eightbrows.navhud.core.model.HeadingSrc
import io.github.eightbrows.navhud.core.nav.AltTapeConfig
import io.github.eightbrows.navhud.core.nav.AltTapeState
import io.github.eightbrows.navhud.core.nav.EtaMinutes
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.Heading
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.nav.PredictPath
import io.github.eightbrows.navhud.core.nav.PredictRingM
import io.github.eightbrows.navhud.core.nav.PredictRingsState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.StepsState
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.geo.EN
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.editPreset
import io.github.eightbrows.navhud.core.wpAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * 画面に出す決まり・HUD を描き直す決まり（ShownKeys。20261216-D02）。
 * NavState の値を 1 つずつ変えて、比べる値なら鍵が変わる（出す・描き直す）こと、比べない値なら鍵が同じで HudScene も同じことを確かめる。
 * NavState に値が増えたら、下の CHANGES に足すまで everyFieldIsListed が通らない（比べる一覧の入れ忘れを防ぐ）
 */
class ShownKeysTest {

    /** 時刻 12:00:00.100（ETA の残りは 16 分 10 秒） */
    private val now = FIX_T0 + 100

    private val settings = NavSettings().editPreset { it.copy(altTape = AltTapeConfig.CAR.copy(on = true)) }

    /** HUD に描くものが多い状態: 自機・次の WP・ETA・高度の表示・軌跡 */
    private val base = NavState(
        nowMs = now,
        fix = fixAt(now - 400, speed = 10f, bearing = 0f, acc = 4f),
        noFix = false,
        fixStatus = FixStatus.FIX,
        heading = Heading(0f, HeadingSrc.GPS),
        groundSpeedMps = 10f,
        altM = 120.0,
        aglM = 40.0,
        verticalSpeedMpm = 0.0,
        altTape = AltTapeState(100, 80.0, 150.0),
        waypoints = listOf(wpAt("A", 800.0), wpAt("B", 1600.0)),
        nextWpIndex = 0,
        nextWpBearingDeg = 0.0,
        nextWpDistanceM = 800.0,
        etaMs = now + 970_000,
        targetCountdownSec = 600,
        deadlineCountdownSec = 900,
        sourceKind = SourceKind.LIVE,
        playing = true,
        settings = settings,
        rangeM = 2_000.0,
        rangeAuto = true,
        liveTrail = listOf(TrackPoint(TestGeo.lat(-200.0), TestGeo.lon(0.0), now - 20_000), TrackPoint(TestGeo.lat(-100.0), TestGeo.lon(0.0), now - 10_000)),
    )

    /**
     * NavState の値ごとの変え方。比べる値は見た目が変わる変え方、比べない値（nowMs・etaMs）は同じ秒・同じ分の中で変える。
     * 名前は NavState の項目の名前
     */
    private val changes: Map<String, (NavState) -> NavState> = mapOf(
        "nowMs" to { s -> s.copy(nowMs = s.nowMs!! + 200) },
        "fix" to { s -> s.copy(fix = s.fix!!.copy(lat = TestGeo.lat(10.0))) },
        "noFix" to { s -> s.copy(noFix = true) },
        "fixStatus" to { s -> s.copy(fixStatus = FixStatus.WEAK) },
        "heading" to { s -> s.copy(heading = Heading(30f, HeadingSrc.GPS)) },
        "predict" to { s -> s.copy(predict = PredictPath(listOf(EN(0.0, 0.0), EN(0.0, 100.0)), listOf(1), reachM = 100.0)) },
        "predictRings" to { s -> s.copy(predictRings = PredictRingsState(10.0, listOf(PredictRingM(1, 600.0)))) },
        "groundSpeedMps" to { s -> s.copy(groundSpeedMps = 12f) },
        "altM" to { s -> s.copy(altM = 130.0) },
        "aglM" to { s -> s.copy(aglM = 50.0) },
        "verticalSpeedMpm" to { s -> s.copy(verticalSpeedMpm = 60.0) },
        "altTape" to { s -> s.copy(altTape = AltTapeState(200, 80.0, 150.0)) },
        "waypoints" to { s -> s.copy(waypoints = listOf(wpAt("A", 900.0), wpAt("B", 1600.0))) },
        "nextWpIndex" to { s -> s.copy(nextWpIndex = 1) },
        "nextWpBearingDeg" to { s -> s.copy(nextWpBearingDeg = 10.0) },
        "nextWpDistanceM" to { s -> s.copy(nextWpDistanceM = 790.0) },
        "etaMs" to { s -> s.copy(etaMs = s.etaMs!! + 300) },
        "targetCountdownSec" to { s -> s.copy(targetCountdownSec = 599) },
        "deadlineCountdownSec" to { s -> s.copy(deadlineCountdownSec = 899) },
        "sourceKind" to { s -> s.copy(sourceKind = SourceKind.REPLAY) },
        "playing" to { s -> s.copy(playing = false) },
        "settings" to { s -> s.copy(settings = s.settings.copy(buttonOpacityPct = s.settings.buttonOpacityPct - 10)) },
        "rangeM" to { s -> s.copy(rangeM = 5_000.0) },
        "rangeAuto" to { s -> s.copy(rangeAuto = false) },
        "pan" to { s -> s.copy(pan = PanView(TestGeo.lat(300.0), TestGeo.lon(0.0), 0.0)) },
        "liveTrail" to { s -> s.copy(liveTrail = s.liveTrail.drop(1)) },
        "replayTrack" to { s -> s.copy(replayTrack = s.liveTrail) },
        "steps" to { s -> s.copy(steps = StepsState(100, 10, s.nowMs)) },
        "idleCenter" to { s -> s.copy(idleCenter = TestGeo.lat(0.0) to TestGeo.lon(0.0)) },
    )

    /** NavState の項目の名前（data class のフィールド） */
    private val fields: Set<String> = NavState::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()

    private val rect = HudRect(0f, 0f, 720f, 1200f)

    private fun scene(s: NavState) = HudSceneBuilder.build(s, rect, HudMetrics(), wpMinutesFormat = "%d min")

    @Test
    fun everyFieldIsListed() {
        assertEquals("NavState の値の変え方（CHANGES）が全部の項目にある", fields, changes.keys)
        assertTrue(fields.containsAll(ShownKeys.SCREEN_NOT_COMPARED))
        assertTrue(fields.containsAll(ShownKeys.HUD_NOT_COMPARED))
        // 比べない値でも、時刻と ETA は秒・分に直して比べる
        assertTrue(ShownKeys.HUD_NOT_COMPARED.containsAll(ShownKeys.SCREEN_NOT_COMPARED))
        // 変える前と後が本当に違う
        for ((name, change) in changes) assertNotEquals(name, base, change(base))
    }

    @Test
    fun screenPublishesWhenAnyShownValueChanges() {
        for ((name, change) in changes) {
            val changed = change(base)
            if (name in ShownKeys.SCREEN_NOT_COMPARED) {
                // 同じ秒の中の時刻・ETA は出さない
                assertEquals(name, ShownKeys.screen(base), ShownKeys.screen(changed))
            } else {
                assertNotEquals(name, ShownKeys.screen(base), ShownKeys.screen(changed))
            }
        }
    }

    @Test
    fun screenSeesTimeAndEtaBySecond() {
        val s = base.copy(nowMs = FIX_T0 + 800, etaMs = FIX_T0 + 970_500)
        // 時刻の秒が変わる（12:00:00.800 → 12:00:01.000）
        assertNotEquals(ShownKeys.screen(s), ShownKeys.screen(s.copy(nowMs = FIX_T0 + 1_000)))
        assertEquals(ShownKeys.screen(s), ShownKeys.screen(s.copy(nowMs = FIX_T0 + 999)))
        // ETA の秒が変わる（時刻の秒は同じ）
        assertNotEquals(ShownKeys.screen(s), ShownKeys.screen(s.copy(etaMs = FIX_T0 + 971_000)))
        // 次の WP の文字の分が変わる（ETA − 今 が 16.5 分をまたぐ。時刻・ETA の秒は同じ）
        val half = base.copy(nowMs = FIX_T0, etaMs = FIX_T0 + 990_000 - 1)
        assertEquals(16, EtaMinutes.label(half.etaMs, half.nowMs))
        val after = half.copy(etaMs = FIX_T0 + 990_000 + 1)
        assertEquals(17, EtaMinutes.label(after.etaMs, after.nowMs))
        assertNotEquals(ShownKeys.screen(half), ShownKeys.screen(after))
    }

    @Test
    fun screenSeesTheSeekBarPosition() {
        // 軌跡 1000 秒: スライダーを 2000 に分けると 0.5 秒ごと。同じ秒の中でも、つまみの位置が変われば出す
        val seek = FIX_T0..(FIX_T0 + 1_000_000)
        val s = base.copy(sourceKind = SourceKind.REPLAY, nowMs = FIX_T0 + 100_000, etaMs = null)
        assertNotEquals(ShownKeys.screen(s, seek), ShownKeys.screen(s.copy(nowMs = s.nowMs!! + 600), seek))
        assertEquals(ShownKeys.screen(s, seek), ShownKeys.screen(s.copy(nowMs = s.nowMs!! + 200), seek))
        // 範囲の外は端に収める（TrackColumn と同じ）
        assertEquals(ShownKeys.screen(s.copy(nowMs = FIX_T0 + 2_000_000), seek).seekStep, ShownKeys.screen(s.copy(nowMs = FIX_T0 + 3_000_000), seek).seekStep)
        // スライダーがない（LIVE）ときは見ない
        assertEquals(null, ShownKeys.screen(s).seekStep)
    }

    @Test
    fun hudRedrawsOnlyForValuesItUses() {
        for ((name, change) in changes) {
            val changed = change(base)
            if (name in ShownKeys.HUD_NOT_COMPARED) {
                assertEquals(name, ShownKeys.hud(base), ShownKeys.hud(changed))
            } else {
                assertNotEquals(name, ShownKeys.hud(base), ShownKeys.hud(changed))
            }
        }
    }

    @Test
    fun hudSceneIsTheSameForValuesNotCompared() {
        // 比べない値を変えても、HudScene は同じ（HUD に使っていない）。時刻だけが変わる tick は描き直さない
        val before = scene(base)
        for (name in ShownKeys.HUD_NOT_COMPARED) {
            assertEquals(name, before, scene(changes.getValue(name)(base)))
        }
        // 時刻が 1 秒・10 秒進んでも、次の WP の分が同じなら同じ（ETA は今 + 残りなので一緒に進む）
        for (dt in listOf(1_000L, 10_000L)) {
            val later = base.copy(nowMs = base.nowMs!! + dt, etaMs = base.etaMs!! + dt, targetCountdownSec = 600 - dt / 1000)
            assertEquals(ShownKeys.hud(base), ShownKeys.hud(later))
            assertEquals(before, scene(later))
        }
        // 分が変わると描き直す（文字が変わる）
        val minute = base.copy(etaMs = base.etaMs!! + 60_000)
        assertNotEquals(ShownKeys.hud(base), ShownKeys.hud(minute))
        assertNotEquals(before, scene(minute))
    }

    @Test
    fun hudSceneChangesWithValuesItUses() {
        // 比べる値のうち、この状態で見た目が変わるものは HudScene も変わる（鍵だけでなく、描くものが違う）
        val before = scene(base)
        val drawn = listOf("fix", "noFix", "heading", "predict", "altM", "aglM", "verticalSpeedMpm", "altTape", "waypoints", "nextWpIndex", "rangeM", "pan", "liveTrail")
        for (name in drawn) assertNotEquals(name, before, scene(changes.getValue(name)(base)))
    }
}
