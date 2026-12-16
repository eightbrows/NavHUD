package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.geo.Geo
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.model.Waypoint
import io.github.eightbrows.navhud.core.nav.EtaMinutes
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.PanView
import io.github.eightbrows.navhud.core.nav.PredictRingStyle
import io.github.eightbrows.navhud.core.nav.RangeMinutes
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.nav.TrackPoint
import io.github.eightbrows.navhud.core.nav.Trail
import io.github.eightbrows.navhud.core.nav.WpRingMode
import io.github.eightbrows.navhud.core.settings.DisplayMode
import io.github.eightbrows.navhud.core.settings.NavSettings
import io.github.eightbrows.navhud.core.settings.OwnshipPosition
import io.github.eightbrows.navhud.core.settings.activePreset
import kotlin.math.hypot

/**
 * NavState と描画領域から、Canvas が描くもの（HudScene）を座標つきで作る。Android に依存しない。
 * ARC（§6.2）と North Up（§6.3）をここで作り分ける。
 */
object HudSceneBuilder {

    /**
     * @param rect 描画の枠（地図の Canvas 全体）。距離環・方位線・トラック・WP の線と印はこの枠に描く
     * @param reserved 地図の上に重ねた表示（上: 上部バー・数値、右: 操作列、下: WP ボタン列・プロファイル、左: 再生の操作列）[px]。
     *   回避枠・矢印と AUTO の枠（TargetFrame）はここから作る
     * @param numberBands 数値の表示の上下の範囲 [px]（左右は画面いっぱい）。WP の名前・矢印の文字はここに重ねない
     * @param buttonBoxes ボタン類（上部バー・操作列・WP ボタン列・再生の操作列）の矩形 [px]。WP の名前・矢印の文字はここに重ねない
     */
    fun build(
        state: NavState,
        rect: HudRect,
        m: HudMetrics = HudMetrics(),
        reserved: HudInsets = HudInsets(),
        numberBands: List<ClosedFloatingPointRange<Float>> = emptyList(),
        buttonBoxes: List<HudRect> = emptyList(),
        /**
         * 背景地図（§8）。null なら描かない。線は設定（NavSettings.baseMap）が OFF なら描かない。描く線は NavSettings.mapItems。
         * ランドマーク（空港・山頂の記号。NavSettings.landmarks）は baseMap によらず描く
         */
        baseMap: BaseMap? = null,
        /**
         * 次の WP の文字のいちばん上の行（ETA の残り時間の分）の形。%d に分（Locale.US で入れる）。
         * 画面は日本語・英語とも「%1${'$'}d min」を渡す。分は 999 まで（EtaMinutes.label）
         */
        wpMinutesFormat: String = "%d min",
        /**
         * 左の列（軌跡の操作）の矩形 [px]。距離環に分の文字は、ここにかかるものを書かない。null なら見ない
         */
        trackColumn: HudRect? = null,
        /**
         * 右の操作列のボタンの矩形 [px]（− / 縮尺 / ＋ と PAN 中の「現在地」）。距離環の数字は、ここにかかるものを書かない。
         * 空なら見ない
         */
        sideButtons: List<HudRect> = emptyList(),
        /** 前に作った背景地図と軌跡の覚え（同じ条件なら作り直さない）。null なら毎回作る */
        cache: HudSceneCache? = null,
        /**
         * 予測の距離環の文字の形（%d に分を Locale.US で入れる）: 設定した環（「30分」「30 min」）・1 本残す環（「約30分」「≈30 min」）。
         * 画面の文字の一覧から渡す。文字の幅の見積もりと描く文字は、この同じ文字
         */
        ringMinutesFormat: String = "%d min",
        keepRingFormat: String = "≈%d min",
    ): HudScene {
        RebuildCounts.scene.incrementAndGet()
        val avoid = avoidFrame(rect, reserved)
        // 高度の表示が ON: 画面の右端にはテープがある。画面外の矢印と文字の枠だけをそれに合わせる
        // （AUTO の判定の枠 targetFrame は reserved のまま。高度の表示は AUTO 縮尺を変えない）。操作列は ON でも右端
        val tapeOn = AltTapeBuilder.isOn(state)
        val arrowFrame = tapeAware(arrowFrame(rect, reserved, m), tapeOn, m)
        val s = state.settings
        val headingDeg = state.heading.deg?.toDouble()
        val noFix = state.noFix
        val fix = state.fix
        val pan = state.pan
        // 縮尺と、距離環の間隔（縮尺の 1/2）
        val range = state.rangeM
        val ringInterval = range / 2

        val arcs = mutableListOf<Arc>()
        val segments = mutableListOf<Segment>()
        val labels = mutableListOf<Label>()
        val pointers = mutableListOf<Pointer>()

        val proj = projection(s, rect, avoid, range, headingDeg, m, pan)
        // 地図の基準の地点: 通常は自機（proj.origin に描く）、PAN は PAN の中心。位置がまだないときは、前回の位置か皇居（idleCenter）
        val ref = if (pan != null) pan.lat to pan.lon else fix?.let { it.lat to it.lon } ?: state.idleCenter
        val ownAt: P? = when {
            pan == null -> proj.origin
            fix != null -> proj.toScreen(Geo.toEN(pan.lat, pan.lon, fix.lat, fix.lon))
            else -> null
        }
        val ownShipAngle: Float? = when {
            headingDeg == null -> null
            pan != null -> proj.screenAngle(headingDeg).toFloat()
            s.displayMode == DisplayMode.ARC -> 0f
            else -> headingDeg.toFloat()
        }
        when {
            // 方位目盛りは上端は回避枠、左右は画面の縁に沿わせる。距離環は描画の枠の四隅まで
            pan != null -> buildPanScale(proj, tickFrame(rect, avoid), rect, ringInterval, ownAt, m, ringSp(s), arcs, segments, labels)
            s.displayMode == DisplayMode.ARC ->
                buildArcScale(proj, tickFrame(rect, avoid), rect, ringInterval, m, ringSp(s), arcs, segments, labels, pointers, headingDeg != null)
            else -> buildCompassCard(proj, rect, range, ringInterval, headingDeg, m, ringSp(s), arcs, segments, labels, pointers)
        }

        // 高度の表示: 出すときは、テープ（V/S のバー・中央の枠も）の所に WP の名前・矢印の文字・予測の距離環の文字を置かない
        // テープ（と V/S のバー）と中央の枠は別の箱（テープは細く画面の右端、中央の枠は左へ張り出す）。目盛りのラベルは操作列のボタンにかけない
        val altTape = AltTapeBuilder.build(state, rect, reserved, numberBands, m, avoid = buttonBoxes)
        val tapeBoxes = altTape?.let { t -> AltTapeBuilder.keepOut(t, m.density).map(::boxOf) }.orEmpty()
        // 高度の印の箱: 次の WP の文字だけが避ける（20261214-D02）
        val altMarkBoxes = altTape?.let { t -> AltTapeBuilder.markBoxes(t, m).map(::boxOf) }.orEmpty()
        // 数値の表示・ボタン類の範囲（WP の名前・矢印の文字も重ねない）
        val keepOut = numberBands.map { Box(P(rect.centerX, (it.start + it.endInclusive) / 2), rect.width / 2, (it.endInclusive - it.start) / 2) } +
            buttonBoxes.map(::boxOf) + tapeBoxes
        // North Up: 方位サークルの文字が数値・ボタン類に重なるなら出さない（目盛りの線は描く）
        if (pan == null && s.displayMode == DisplayMode.NORTH_UP) {
            labels.removeAll { l -> !l.small && keepOut.any { it.overlaps(labelBox(l, m)) } }
        }

        // 距離環の数字は、数値・ボタン・WP の文字・方位の文字と重なっても消さない（§6.1）。
        // ただし右の操作列のボタンにかかるものは書かない（ボタンの裏に隠れて読めないので）
        if (sideButtons.isNotEmpty()) {
            val sp = ringSp(s)
            labels.removeAll { l ->
                l.ink == Ink.RING_LABEL && textBlockBox(listOf(l.text), l.at, sp, m).let { b ->
                    sideButtons.any(b::overlaps)
                }
            }
        }

        // 上部の三角（機首方位の印）も文字を置かない所にする
        val pointerBoxes = pointers.map { Box(P(it.tip.x, it.tip.y + it.sizePx / 2), it.sizePx * 0.7f, it.sizePx * 0.7f) }
        val (wpMarks, arrows) = buildWaypoints(
            state, proj, ref, ownAt, arrowFrame, targetFrame(rect, reserved), rect, m, segments, labels, pointerBoxes,
            keepOut, tapeAware(textFrame(rect, reserved), tapeOn, m), wpMinutesFormat, altMarkBoxes,
        )

        // 背景地図: 今の R1（縮尺の 1/2）に合う、間引いた段を使う
        val map = if (baseMap != null && ref != null) {
            val items = if (s.baseMap) s.activePreset.mapItems else emptyMap()
            fun make(): BaseMapScene {
                RebuildCounts.map.incrementAndGet()
                return BaseMapBuilder.build(baseMap, items, s.activePreset.landmarks, ref.first, ref.second, proj, rect, range / 2, s.mapLineWidth, s.mapLineBrightness, s.landmarkBrightness, m)
            }
            cache?.map?.get(
                listOf(HudSceneCache.Same(baseMap), items, s.activePreset.landmarks, ref, proj, rect, range, s.mapLineWidth, s.mapLineBrightness, s.landmarkBrightness, m),
                ::make,
            ) ?: make()
        } else null
        val scene0 = HudScene(
            rect = rect,
            // 距離環の線だけ、設定「距離環の明るさ」の掛ける数（数字・方位の目盛りと文字は変えない）
            arcs = (s.ringBrightnessPct / 100f).let { k -> arcs.map { it.copy(brightness = k) } },
            segments = segments,
            labels = labels,
            wpMarks = wpMarks,
            arrows = arrows,
            pointers = pointers,
            ownShip = ownAt?.let { OwnShip(it, ownShipAngle, Ink.OWNSHIP) },
            trails = buildTrails(state, proj, ref, ownAt, cache, rect),
            baseMap = map?.lines.orEmpty(),
            baseMapAreas = map?.areas.orEmpty(),
            baseMapRunways = map?.runways.orEmpty(),
            baseMapMarks = map?.marks.orEmpty(),
            baseMapLabels = map?.labels.orEmpty(),
            // PAN のときだけ、地図の中心（PAN の中心 = 投影の原点）に十字
            crosshair = if (pan != null) proj.origin else null,
            predict = predictLine(state, proj, rect, m),
        )
        // 予測の距離環と距離環に分（文字の大きさは 予測の距離環の文字の大きさ × 距離環の数字の大きさ）
        val (rings, rangeMin) = predictRings(
            state, proj, ownAt, rect, m, predictSp(s), ringInterval, ringMinutesFormat, keepRingFormat,
            // 距離環に分の文字を書ける上下: 数値の欄（TIME〜AGL）の下端から、
            // 下の重ねた表示（WP ボタン列など）の上まで
            top = numberBands.maxOfOrNull { it.endInclusive } ?: rect.top, bottom = rect.bottom - reserved.bottom,
            // 高度の表示のテープ・中央の枠の所には文字を置かない。距離環に分はいつも R1 の右の縦の線
            // に書く。左の列にかかる分の文字は書かない
            tape = tapeBoxes, trackColumn = trackColumn,
        )
        val scene = scene0.copy(predictRings = rings, rangeMinutes = rangeMin, wpRing = wpRing(state, proj, ref, rect), altTape = altTape)
        return if (noFix) scene.stale() else scene
    }

    /**
     * 予測の線（試験の表示）: NavState.predict（自機からの東・北 [m]）を画面の点にする。ARC・North Up とも同じ投影で描く。
     * NavState.predict が null（設定がオフ・止まっている・HLD・NO FIX）・PAN 中・位置がないときは描かない。
     * 先端の三角印: ラバーラインの三角（Pointer）と同じ形・大きさで、向きは最後の区間の画面の向き。先端が画面の外なら付けない
     * （線の画面の外の分は、Canvas が画面の縁で切る）
     */
    private fun predictLine(state: NavState, proj: HudProjection, rect: HudRect, m: HudMetrics): PredictDraw? {
        val p = state.predict ?: return null
        if (state.pan != null || state.fix == null) return null
        val pts = p.points.map { proj.toScreen(it) }
        val tip = if (pts.size >= 2 && rect.contains(pts.last())) {
            val a = pts[pts.size - 2]
            val b = pts.last()
            val ang = Math.toDegrees(kotlin.math.atan2((b.x - a.x).toDouble(), (a.y - b.y).toDouble())).toFloat()
            Pointer(b, ang, m.pointerSize, Ink.OWNSHIP)
        } else null
        return PredictDraw(pts, p.marks.mapNotNull { pts.getOrNull(it) }, tip)
    }

    /**
     * 予測の距離環: NavState.predictRings の環を、自機（ownAt。PAN 中も自機）を中心に描く。
     * 画面の外に出た環（画面の枠と交わらない・画面を全部囲む）は描かない。
     * 文字（「30分」）は、環のいちばん上の点（画面の上）の右上に置く（距離環の数字は左上・右上・左下・右下の 45° の所なので重ならない。
     * ラバーライン・予測の線は自機から上へ伸びるので、その右に寄せる）。いちばん上の点が画面の外なら、距離環の数字と同じく、環に沿って画面の中へ回す。
     * 文字の大きさは距離環の数字と同じ（ringSp）。幅は描く文字（画面の言語の「30分」「30 min」）で見積もる。
     *
     * - 画面に 1 本残す環（NavState の keep）は、設定した環が 1 本も画面に入らないとき（全部が画面の外）だけ描く（距離環に分のときはいつも）。
     * - 1 本残す環の文字は数値の欄の下端より下で環に沿って置き、置けなければ省く（環は描く）。
     * - 次の WP の環（wp）は環だけ（文字はない。分は次の WP の文字のいちばん上の行）。
     * - 文字が重なるときは、短い時間の文字を省く（環は描く）。置く順は 1 本残す環 → 設定した環の長い順で、
     *   先に置いた文字と重なる文字を省く
     */
    private fun predictRings(
        state: NavState, proj: HudProjection, ownAt: P?, rect: HudRect, m: HudMetrics, ringSp: Float,
        ringIntervalM: Double, ringFormat: String, keepFormat: String, top: Float, bottom: Float, tape: List<Box> = emptyList(), trackColumn: HudRect? = null,
    ): Pair<List<PredictRingDraw>, List<RangeMinuteDraw>> {
        val none = emptyList<PredictRingDraw>() to emptyList<RangeMinuteDraw>()
        val pr = state.predictRings ?: return none
        val c = ownAt ?: return none
        if (state.fix == null) return none
        val s = state.settings
        val onRange = s.activePreset.predictRingStyle == PredictRingStyle.ON_RANGE
        val gap = Tuning.PREDICT_RING_LABEL_GAP_DP * m.density
        val corner = rect.farthestCornerPx(c)
        val nearest = HudGeometry.dist(c, P(c.x.coerceIn(rect.left, rect.right), c.y.coerceIn(rect.top, rect.bottom)))
        fun px(radiusM: Double) = (radiusM * proj.pxPerM).toFloat()
        // 画面の外: 枠と交わらない（枠がまるごと環の外か、環の中）
        fun onScreen(r: Float) = r > 0f && r >= nearest && r <= corner
        // 高度のテープ（出すときだけ）を先に置いておく: テープにかかる文字は省く
        val placed = tape.toMutableList()
        // 文字の中心。left = 環のいちばん上の点の左上（次の WP の環）、そうでなければ右上。先に置いた文字と重なれば null（省く）
        // belowNumbers（1 本残す環の文字）: 数値の欄の下端（top）より下の枠だけで環に沿って探し、置けなければ省く
        fun label(r: Float, text: String, left: Boolean, belowNumbers: Boolean = false): P? {
            val box = textBlockBox(listOf(text), P(0f, 0f), ringSp, m)
            val upper = if (belowNumbers) maxOf(top, rect.top) else rect.top
            // 文字の下の角を環の上の点に合わせる。画面からはみ出さないよう、文字の大きさだけ内側の枠で探す
            val frame = if (left) HudRect(rect.left + box.hw * 2 + gap, upper + box.hh * 2 + gap, rect.right, rect.bottom)
            else HudRect(rect.left, upper + box.hh * 2 + gap, rect.right - box.hw * 2 - gap, rect.bottom)
            if (frame.top >= frame.bottom) return null
            val at = RingLabelPlacement.anchor(c, r, 0.0, frame)
                ?: (if (belowNumbers) null else RingLabelPlacement.anchor(c, r, 0.0, rect)) ?: return null
            val p = P(
                (if (left) at.x - gap - box.hw else at.x + gap + box.hw).coerceIn(rect.left + box.hw, rect.right - box.hw),
                (at.y - gap - box.hh).coerceIn(upper + box.hh, maxOf(upper + box.hh, rect.bottom - box.hh)),
            )
            val b = Box(p, box.hw, box.hh)
            if (placed.any { it.overlaps(b) }) return null
            placed += b
            return p
        }
        val out = mutableListOf<PredictRingDraw>()
        // 距離環に分のときは、時間の環（1〜10 本目）がないものとして 1 本残す環を決める（いつも出す。画面の外なら描かない）
        val set = if (onRange) emptyList() else pr.rings.map { it to px(it.radiusM) }.filter { onScreen(it.second) }
        pr.keep?.takeIf { set.isEmpty() }?.let { k ->
            val r = px(k.radiusM)
            val text = String.format(java.util.Locale.US, keepFormat, k.minutes)
            if (onScreen(r)) out += PredictRingDraw(c, r, k.minutes, label(r, text, left = false, belowNumbers = true), PredictRingKind.KEEP, text)
        }
        // 距離環に分のときは時間の環を描かない（set は空）
        for ((ring, r) in set.sortedByDescending { it.first.minutes }) {
            val text = String.format(java.util.Locale.US, ringFormat, ring.minutes)
            out += PredictRingDraw(c, r, ring.minutes, label(r, text, left = false), text = text)
        }
        val minutes = if (onRange) {
            rangeMinutes(c, pr.speedMps, s.activePreset.etaFactor, ringIntervalM * proj.pxPerM, ringIntervalM, s.displayMode == DisplayMode.NORTH_UP, rect, top, bottom, m, ringSp, gap, placed, trackColumn)
        } else emptyList()
        return out to minutes
    }

    /**
     * 距離環に分（見た目だけ）: いちばん内側の距離環（R1）の画面の右の点（自機の右 R1）を通る縦の線と、各距離環（R1〜描いている環）が
     * 交わる所に、その環まで何分か（RangeMinutes。環の距離 ÷（ETA の速さ × 進み具合の係数））を書く。文字は交わりの点のすぐ右（すき間は時間の環の文字と同じ）。
     * ARC は上の交わりだけ、North Up は上下の両方（R1 は右の点 1 つで、その上下に同じ分が並ぶ）。PAN 中も自機を中心に（距離環と同じ）。
     * 数値の欄の下端（top）より上・下の重ねた表示の上（bottom）より下にかかる文字、画面の右からはみ出す文字は書かない。
     * 文字どうし・1 本残す環の文字と重なるときは、時間の環の文字と同じく短い時間を省く（長い順に置く）。
     * 方位線・ラバーライン・予測の線とは重なってもよい（動かさない。描く順は時間の環の文字と同じで、方位線・ラバーラインの上、予測の線の下）
     * @param placed 先に置いた文字（1 本残す環の文字）。ここで置いた文字も足す
     * @param trackColumn 左の列（軌跡の操作）: ここにかかる文字は書かない（PAN で自機が左に寄ったときなど）。
     */
    private fun rangeMinutes(
        c: P, speedMps: Double, factor: Double, r1Px: Double, intervalM: Double, northUp: Boolean,
        rect: HudRect, top: Float, bottom: Float, m: HudMetrics, sp: Float, gap: Float, placed: MutableList<Box>,
        trackColumn: HudRect? = null,
    ): List<RangeMinuteDraw> {
        if (!(r1Px > 0.0) || !(intervalM > 0.0)) return emptyList()
        val x = (c.x + r1Px).toFloat()
        if (x < rect.left || x > rect.right) return emptyList()
        val maxPx = rect.farthestCornerPx(c)
        val cand = mutableListOf<RangeMinuteDraw>()
        var k = 1
        while (k <= MAX_RINGS) {
            val rPx = r1Px * k
            if (rPx > maxPx) break
            val min = RangeMinutes.of(intervalM * k, speedMps, factor) ?: return emptyList()
            val text = RangeMinutes.label(min)
            val dy = kotlin.math.sqrt(rPx * rPx - r1Px * r1Px).toFloat()
            val ys = when {
                k == 1 -> listOf(c.y)
                northUp -> listOf(c.y - dy, c.y + dy)
                else -> listOf(c.y - dy)
            }
            for (y in ys) {
                val box = textBlockBox(listOf(text), P(0f, 0f), sp, m)
                cand += RangeMinuteDraw(text, P(x + gap + box.hw, y), P(x, y), k)
            }
            k++
        }
        val out = mutableListOf<RangeMinuteDraw>()
        for (d in cand.sortedByDescending { it.ring }) {
            val box = textBlockBox(listOf(d.text), P(0f, 0f), sp, m)
            val b = Box(d.at, box.hw, box.hh)
            if (d.at.y - box.hh < top || d.at.y + box.hh > bottom || d.at.x + box.hw > rect.right || d.at.x - box.hw < rect.left) continue
            if (placed.any { it.overlaps(b) }) continue
            if (trackColumn != null && b.overlaps(trackColumn)) continue
            placed += b
            out += d
        }
        return out.sortedWith(compareBy({ it.ring }, { it.at.y }))
    }

    /**
     * WP の環（見た目だけ）: 設定（wpRing）の 1 つだけを描く。
     * 自機・次の WP は画面の点（地図の上の距離をそのまま縮尺で直したもの）。WP が画面の外でも、画面にかかる弧だけを折れ線にする（CircleClip）。
     * 設定だけで決める: 予測の距離環の全体の ON / OFF・形・速さによらない。OFF・次の WP がない・NO FIX・位置がないときは描かない。
     * PAN 中も描く（中心・自機とも PAN の地図の上の位置）
     */
    private fun wpRing(state: NavState, proj: HudProjection, ref: Pair<Double, Double>?, rect: HudRect): List<List<P>> {
        val mode = state.settings.activePreset.wpRing
        if (mode == WpRingMode.OFF || state.noFix) return emptyList()
        val fix = state.fix ?: return emptyList()
        val wp = state.nextWpIndex?.let { state.waypoints.getOrNull(it) } ?: return emptyList()
        val (refLat, refLon) = ref ?: return emptyList()
        val (wx, wy) = proj.toScreenD(Geo.toEN(refLat, refLon, wp.lat, wp.lon))
        val (ox, oy) = proj.toScreenD(Geo.toEN(refLat, refLon, fix.lat, fix.lon))
        val (cx, cy, r) = wpRingCircle(mode, ox, oy, wx, wy) ?: return emptyList()
        return CircleClip.polylines(cx, cy, r, rect)
    }

    /**
     * WP の環の中心と半径 [px]: 自機 (ox, oy)・次の WP (wx, wy) から。
     * 自機中心は半径 = 自機と WP の間、WP 中心も同じ半径、中点中心は 2 点の真ん中で半径はその半分（直径 = 自機と WP の間）。OFF は null
     */
    fun wpRingCircle(mode: WpRingMode, ox: Double, oy: Double, wx: Double, wy: Double): Triple<Double, Double, Double>? {
        val d = kotlin.math.hypot(wx - ox, wy - oy)
        return when (mode) {
            WpRingMode.OFF -> null
            WpRingMode.OWN -> Triple(ox, oy, d)
            WpRingMode.WP -> Triple(wx, wy, d)
            WpRingMode.MID -> Triple((ox + wx) / 2, (oy + wy) / 2, d / 2)
        }
    }

    /**
     * 地図 → 画面の変換。表示モードと ARC の自機の位置（設定）で決まる。AUTO 縮尺の判定（HudViewport）も同じものを使う。
     * ARC: 自機は描画の枠（画面）の横の中央、高さは arcOriginY（回避枠の下端 = WP ボタン列の上端から、設定の5段）。
     *   基準の距離環が描画の枠（画面）の左右端に接する。方位がなければ北を上にする。
     * North Up: 自機は、横は描画の枠（画面）の中央、縦は回避枠の中央。縮尺の距離環の半径は
     *   min(画面の幅の半分, 回避枠の高さの半分) − 余白。右の操作列と重なってよい（方位サークルはその1つ外側の距離環）。
     * PAN: 縮尺は同じで、PAN の中心を（横は画面の中央、縦は回避枠の中央）に置き、上を PAN の向きにする。
     * @param rect 描画の枠（地図の Canvas 全体）
     * @param avoid 回避枠（avoidFrame）
     */
    fun projection(
        s: NavSettings,
        rect: HudRect,
        avoid: HudRect,
        rangeM: Double,
        headingDeg: Double?,
        m: HudMetrics,
        pan: PanView? = null,
    ): HudProjection {
        val base = when (s.displayMode) {
            DisplayMode.ARC -> HudProjection(P(rect.centerX, arcOriginY(s.ownshipPosition, avoid, m)), rect.width / 2.0 / rangeM, headingDeg ?: 0.0)
            DisplayMode.NORTH_UP -> {
                val half = minOf(rect.width / 2, avoid.height / 2)
                val radius = (half - m.northUpEdgeMargin).coerceAtLeast(m.northUpEdgeMargin)
                HudProjection(P(rect.centerX, avoid.centerY), radius / rangeM, 0.0)
            }
        }
        return if (pan == null) base else HudProjection(P(rect.centerX, avoid.centerY), base.pxPerM, pan.upDeg)
    }

    /**
     * ARC の自機の高さ [px]: 回避枠の下端（WP ボタン列の上端）から、設定の段の分だけ上。5段:
     * 1〜3段目は決まった高さ（24 / 84 / 144dp）、5段目（中央）は回避枠の縦中央（North Up の自機と同じ高さ）、
     * 4段目は 3段目と 5段目のちょうど中間。回避枠が低くて中央が 3段目より下になるときは、4・5段目も 3段目と同じ高さにする
     * （上の段が下の段より下にならない）。
     * 自機の記号（半高 ownShipClear）が上部の方位マーカー（三角）にかかる高さなら、かからない一番高い位置にする
     * （上の数値・方位目盛りの文字はマーカーより上にある）。ただし標準より下にはしない（回避枠がとても低いとき）。
     */
    internal fun arcOriginY(position: OwnshipPosition, avoid: HudRect, m: HudMetrics): Float {
        val center = maxOf(avoid.height / 2, m.arcOriginFromBottomHigher)
        val up = when (position) {
            OwnshipPosition.STANDARD -> m.arcOriginFromBottom
            OwnshipPosition.HIGH -> m.arcOriginFromBottomHigh
            OwnshipPosition.HIGHER -> m.arcOriginFromBottomHigher
            OwnshipPosition.NEAR_CENTER -> (m.arcOriginFromBottomHigher + center) / 2
            OwnshipPosition.CENTER -> center
        }
        val highest = arcMarkerTipY(avoid.top, m) + m.pointerSize + m.ownShipClear
        return maxOf(avoid.bottom - up, minOf(highest, avoid.bottom - m.arcOriginFromBottom))
    }

    /** ARC の上部の方位マーカー（三角）の先端の高さ: 回避枠の上端から、方位目盛り・文字の分だけ下。三角は先端から下へ pointerSize */
    internal fun arcMarkerTipY(avoidTop: Float, m: HudMetrics): Float = avoidTop + m.tickMajor + m.labelGap * 2 + 4

    /**
     * 回避枠の上下: 描画の枠から、上の表示（上部バー・数値）と下の表示（WP ボタン列から下）を除いた部分。
     * 右の操作列は、それがある高さの範囲だけ欠く形で、TargetFrame の切り欠き（notch）で扱う。
     * ARC の自機の高さ、方位目盛りの上端、North Up・PAN の中心の高さと North Up の半径に使う。
     */
    fun avoidFrame(rect: HudRect, reserved: HudInsets): HudRect = HudRect(
        rect.left + reserved.left,
        rect.top + reserved.top,
        rect.right,
        rect.bottom - reserved.bottom,
    )

    /**
     * 画面外の矢印と AUTO の判定の枠（TargetFrame）: 上は数値の下端、左・下は描画の枠の左端・下端、
     * 右は操作列のある高さの範囲（reserved.rightSpan）だけ操作列の左端（それより上・下は描画の枠の右端）。
     */
    fun targetFrame(rect: HudRect, reserved: HudInsets): TargetFrame {
        val outer = HudRect(rect.left + reserved.left, rect.top + reserved.top, rect.right, rect.bottom)
        val notch = if (reserved.right > 0f) {
            val span = reserved.rightSpan ?: ((rect.top + reserved.top)..(rect.bottom - reserved.bottom))
            HudRect(rect.right - reserved.right, span.start, rect.right, span.endInclusive)
        } else {
            null
        }
        return TargetFrame(outer, notch)
    }

    /**
     * 画面外の矢印を置く枠: targetFrame の下端だけを WP ボタン列の上端（下に重ねた表示の上端）にして、edgeInset だけ内側。
     * 矢印と文字を WP ボタン列・標高プロファイル・再生の操作列の下に置かない。AUTO の判定の枠は targetFrame のまま。
     */
    fun arrowFrame(rect: HudRect, reserved: HudInsets, m: HudMetrics): TargetFrame = textFrame(rect, reserved).inset(m.edgeInset)

    /**
     * 文字が見える範囲: targetFrame の下端だけを WP ボタン列の上端（下に重ねた表示の上端）にしたもの。上は数値の下端、
     * 左右は描画の枠（左に重ねた操作があればその右）、操作列のある高さの範囲は操作列の左。次の WP の文字はここに必ず入れる（§6.1）。
     */
    /**
     * 高度の表示が ON のときの画面外の矢印・文字の枠: 右の縁をテープ（と V/S のバー）の左に。OFF ならそのまま。
     * 操作列の切り欠きはそのまま（操作列は ON でも右端で、テープはその上で止まる）
     */
    private fun tapeAware(f: TargetFrame, tapeOn: Boolean, m: HudMetrics): TargetFrame {
        if (!tapeOn) return f
        val d = m.density
        val strip = (Tuning.ALT_TAPE_EDGE_GAP_DP + Tuning.ALT_TAPE_WIDTH_DP + Tuning.ALT_TAPE_VS_BAR_GAP_DP + Tuning.ALT_TAPE_VS_BAR_DP) * d
        return TargetFrame(f.outer.copy(right = f.outer.right - strip), f.notch)
    }

    fun textFrame(rect: HudRect, reserved: HudInsets): TargetFrame {
        val t = targetFrame(rect, reserved)
        return TargetFrame(t.outer.copy(bottom = rect.bottom - reserved.bottom), t.notch)
    }

    /** 方位目盛りを沿わせる枠: 上は回避枠の上端（数値の下端）、左右は描画の枠（画面）の縁。操作列の下に入ってよい。 */
    private fun tickFrame(rect: HudRect, avoid: HudRect) = HudRect(rect.left, avoid.top, rect.right, rect.bottom)

    /**
     * PAN 中の目盛り: 自機を中心に全周の距離環（画面の一番遠い角まで）と、描画の枠の縁に置く方位目盛り
     * （PAN の中心から各方位へ引いた線と縁の交点。向きは PAN の向きで固定）。ラバーライン・方位線は描かない。
     */
    private fun buildPanScale(
        proj: HudProjection,
        frame: HudRect,
        rect: HudRect,
        ringIntervalM: Double,
        ownAt: P?,
        m: HudMetrics,
        ringSp: Float,
        arcs: MutableList<Arc>,
        segments: MutableList<Segment>,
        labels: MutableList<Label>,
    ) {
        if (ownAt != null) {
            val maxPx = rect.farthestCornerPx(ownAt)
            addRings(proj.copy(origin = ownAt), ringIntervalM, maxPx.toDouble(), rect, m, ringSp, arcs, labels)
        }
        val c = proj.origin
        for (b in 0 until 360 step 10) {
            val a = proj.screenAngle(b.toDouble())
            val edge = HudGeometry.rayToRect(c, a, frame)
            val major = b % 30 == 0
            segments += Segment(edge, HudGeometry.pointAt(edge, a + 180, if (major) m.tickMajor else m.tickMinor), Ink.SCALE)
            if (major) {
                labels += Label(HudFormat.compassLabel(b), HudGeometry.pointAt(edge, a + 180, m.tickMajor + m.labelGap), Ink.SCALE)
            }
        }
    }

    /**
     * ARC: 全周の距離環、描画の枠（画面）の縁に置く方位目盛り（1周分。自機の後ろ側も）、30° ごとの方位線、ラバーライン、
     * 上部中央の三角。距離環と後ろ側の目盛り・文字は、重ねた部品（WP 列・プロファイル・再生の操作列）の下にかかってよい。
     */
    private fun buildArcScale(
        proj: HudProjection,
        frame: HudRect,
        rect: HudRect,
        ringIntervalM: Double,
        m: HudMetrics,
        ringSp: Float,
        arcs: MutableList<Arc>,
        segments: MutableList<Segment>,
        labels: MutableList<Label>,
        pointers: MutableList<Pointer>,
        hasHeading: Boolean,
    ) {
        val o = proj.origin
        // 描画の枠の四隅に届くまで距離環を描く（はみ出す分は切れる）
        val maxPx = rect.farthestCornerPx(o)
        // 全周（後ろ側も。下に重ねた表示の下も地図として見えるため）
        addRings(proj, ringIntervalM, maxPx.toDouble(), rect, m, ringSp, arcs, labels)

        for (b in 0 until 360 step 10) {
            val a = proj.screenAngle(b.toDouble())
            val edge = HudGeometry.rayToRect(o, a, frame)
            val major = b % 30 == 0
            val inner = HudGeometry.pointAt(edge, a + 180, if (major) m.tickMajor else m.tickMinor)
            segments += Segment(edge, inner, Ink.SCALE)
            if (major) {
                segments += Segment(o, inner, Ink.BEARING_LINE)
                labels += Label(
                    HudFormat.compassLabel(b),
                    HudGeometry.pointAt(edge, a + 180, m.tickMajor + m.labelGap),
                    Ink.SCALE,
                )
            }
        }
        // ラバーライン（機首方位 = 画面の上。描画の枠の上端まで）と、回避枠の上端の三角マーカー（自機の真上）
        val pointerTip = P(o.x, arcMarkerTipY(frame.top, m))
        if (hasHeading) segments += Segment(o, P(o.x, rect.top), Ink.OWNSHIP)
        pointers += Pointer(pointerTip, 0f, m.pointerSize, Ink.OWNSHIP)
    }

    /**
     * North Up: 全周の距離環、方位サークル（縮尺の距離環の1つ外側の距離環）の内側の目盛りと文字（円から内側へ 長い目盛り・
     * 短い目盛り・文字の順。画面からはみ出した分は切れる）、30° ごとの方位線、描画の枠の端までのラバーライン、
     * 縮尺の距離環の上の機首方位の三角。
     */
    private fun buildCompassCard(
        proj: HudProjection,
        rect: HudRect,
        rangeM: Double,
        ringIntervalM: Double,
        headingDeg: Double?,
        m: HudMetrics,
        ringSp: Float,
        arcs: MutableList<Arc>,
        segments: MutableList<Segment>,
        labels: MutableList<Label>,
        pointers: MutableList<Pointer>,
    ) {
        val o = proj.origin
        val outer = (rangeM * proj.pxPerM).toFloat()
        // 方位サークル: 縮尺の距離環の1つ外側の距離環（AUTO の判定は縮尺の距離環のまま）
        val card = ((rangeM + ringIntervalM) * proj.pxPerM).toFloat()
        // 縮尺の距離環より外も、描画の枠の四隅に届くまで同じ間隔で描き足す
        addRings(proj, ringIntervalM, maxOf(outer + 0.5f, rect.farthestCornerPx(o)).toDouble(), rect, m, ringSp, arcs, labels)

        for (b in 0 until 360 step 10) {
            val a = b.toDouble()
            val major = b % 30 == 0
            // 目盛りと文字はサークルの内側
            val p0 = HudGeometry.pointAt(o, a, card)
            val p1 = HudGeometry.pointAt(o, a, card - if (major) m.tickMajor else m.tickMinor)
            segments += Segment(p0, p1, Ink.SCALE)
            if (major) {
                segments += Segment(o, p1, Ink.BEARING_LINE)
                labels += Label(HudFormat.compassLabel(b), HudGeometry.pointAt(o, a, card - m.tickMajor - m.labelGap), Ink.SCALE)
            }
        }
        if (headingDeg != null) {
            // ラバーラインは描画の枠の端まで。機首方位の三角は縮尺の距離環の上（位置は前のまま）
            segments += Segment(o, HudGeometry.rayToRect(o, headingDeg, rect), Ink.OWNSHIP)
            pointers += Pointer(HudGeometry.pointAt(o, headingDeg, outer), headingDeg.toFloat(), m.pointerSize, Ink.OWNSHIP)
        }
    }

    /**
     * interval ごとの全周の距離環を maxPx まで（中心は proj.origin）。距離環の数字は RingLabelPlacement の位置
     * （左上・右上・左下・右下の4か所。外なら距離環に沿って画面の中へ。文字が画面からはみ出さないよう、文字の半分だけ内側の枠で決める）。
     * @param ringSp 距離環の数字の文字の大きさ [sp]（Tuning.RING_LABEL_SP × 設定の大きさ）
     */
    private fun addRings(
        proj: HudProjection,
        intervalM: Double,
        maxPx: Double,
        rect: HudRect,
        m: HudMetrics,
        ringSp: Float,
        arcs: MutableList<Arc>,
        labels: MutableList<Label>,
    ) {
        if (intervalM <= 0) return
        var k = 1
        while (true) {
            val rM = intervalM * k
            val rPx = rM * proj.pxPerM
            if (rPx > maxPx || k > MAX_RINGS) break
            arcs += Arc(proj.origin, rPx.toFloat(), 0f, 360f, Ink.SCALE)
            // 25 / 250 / 1k / 2.5k。方位目盛りより小さく薄い色（small / SCALE_DIM）
            val text = HudFormat.ringLabel(rM)
            val box = textBlockBox(listOf(text), P(0f, 0f), ringSp, m)
            val frame = HudRect(rect.left + box.hw, rect.top + box.hh, rect.right - box.hw, rect.bottom - box.hh)
            for (p in RingLabelPlacement.anchors(proj.origin, rPx.toFloat(), frame)) {
                labels += Label(text, p, Ink.RING_LABEL, small = true)
            }
            k++
        }
    }

    /** 距離環の数字の文字の大きさ [sp]（Tuning.RING_LABEL_SP × 設定の大きさ）。 */
    fun ringSp(s: NavSettings): Float = Tuning.RING_LABEL_SP * s.ringLabelScalePct / 100f

    /**
     * 予測の距離環の文字の大きさ [sp]: 距離環の数字の大きさ × 予測の距離環の文字の大きさ（80〜150%）。
     * 距離環に分・時間の環・1 本残す環の文字
     */
    fun predictSp(s: NavSettings): Float = ringSp(s) * s.activePreset.predictTextPct / 100f

    /**
     * 軌跡（§6.7）。REPLAY はトラック全体を暗い細線、再生済みの部分（今の Fix まで）をテーマの薄い色で重ねる。
     * LIVE は起動してからの軌跡を細線で。どちらも最後は自機の位置につなぐ。
     * 線の太さは、それぞれの太さに設定の倍率を掛ける（初期値 100% は今までの太さ）: トラック全体は「読み込んだ軌跡の太さ」（trackWidthPct）、
     * 再生済みの部分と LIVE の軌跡は「通った跡の太さ」（trailWidthPct。20261216-D04。D03 は 3 本とも 1 つの倍率）
     */
    private fun buildTrails(state: NavState, proj: HudProjection, ref: Pair<Double, Double>?, ownAt: P?, cache: HudSceneCache?, rect: HudRect): List<Polyline> {
        val (refLat, refLon) = ref ?: return emptyList()
        val tail = listOfNotNull(ownAt.takeIf { state.fix != null })
        val replay = state.sourceKind == SourceKind.REPLAY
        val points = if (replay) state.replayTrack else state.liveTrail
        // REPLAY は再生済みの点の数で変わる
        val played = if (replay) Trail.playedCount(state.replayTrack, state.fix?.timeMs) else 0
        val trackPct = state.settings.trackWidthPct
        val trailPct = state.settings.trailWidthPct
        fun width(dp: Float, pct: Int) = if (pct == 100) dp else dp * pct / 100f
        if (replay && points.size >= 2) {
            // REPLAY の読み込んだ軌跡（20261216-D07）: 平面の座標（TrackPlane）は、軌跡・縮尺・画面の大きさ・基準点が変わったときだけ作る。
            // 画面に置くのは平行移動と回転だけ（TrackPlane.View）。基準点は作ったときの地図の基準の地点
            fun makePlane(): TrackPlane {
                RebuildCounts.trails.incrementAndGet()
                return TrackPlane(points, refLat, refLon, proj.pxPerM)
            }
            val plane = cache?.plane?.get(listOf(HudSceneCache.Same(points), proj.pxPerM, rect), refLat, refLon, ::makePlane) ?: makePlane()
            fun make(): List<Polyline> {
                val done = TrackPlane.View(plane, played, tail.firstOrNull(), proj, refLat, refLon)
                return listOfNotNull(
                    Polyline(TrackPlane.View(plane, plane.size, null, proj, refLat, refLon), Ink.TRACK, width(Tuning.TRACK_LINE_DP, trackPct)),
                    done.takeIf { it.size >= 2 }?.let { Polyline(it, Ink.TRACK_DONE, width(Tuning.TRACK_DONE_LINE_DP, trailPct)) },
                )
            }
            return cache?.trails?.get(listOf(HudSceneCache.Same(plane), ref, proj, played, tail, trackPct, trailPct), ::make) ?: make()
        }
        fun make(): List<Polyline> {
            RebuildCounts.trails.incrementAndGet()
            fun screen(p: TrackPoint) = proj.toScreen(Geo.toEN(refLat, refLon, p.lat, p.lon))
            return if (replay) {
                // REPLAY で軌跡が 2 点未満: 描かない
                emptyList()
            } else {
                val pts = points.map(::screen) + tail
                listOfNotNull(pts.takeIf { it.size >= 2 }?.let { Polyline(it, Ink.TRACK_DONE, width(Tuning.LIVE_TRAIL_LINE_DP, trailPct)) })
            }
        }
        return cache?.trails?.get(listOf(replay, HudSceneCache.Same(points), ref, proj, played, tail, trackPct, trailPct), ::make) ?: make()
    }

    /** WP の線・印・画面外の矢印と、自機から次の WP への線。labels（方位目盛り・距離環の文字）には文字を重ねない。 */
    private fun buildWaypoints(
        state: NavState,
        proj: HudProjection,
        ref: Pair<Double, Double>?,
        ownAt: P?,
        inner: TargetFrame,
        seen: TargetFrame,
        drawFrame: HudRect,
        m: HudMetrics,
        segments: MutableList<Segment>,
        labels: List<Label>,
        pointerBoxes: List<Box> = emptyList(),
        numberBoxes: List<Box> = emptyList(),
        visibleFrame: TargetFrame = TargetFrame(drawFrame, null),
        wpMinutesFormat: String = "%d min",
        /** 高度の印の箱（次の WP の文字はここを避ける。20261214-D02） */
        altMarks: List<Box> = emptyList(),
    ): Pair<List<WpMark>, List<EdgeArrow>> {
        // ref: 地図の基準の地点（通常は自機、PAN は PAN の中心、位置がまだないときは前回の位置か皇居）。矢印の距離は自機から。
        // 位置がまだないとき（NO FIX・起動直後）も WP の印・線・名前は描く。自機から次の WP への線と、
        // 次の WP の距離・方位は、自機の位置がないので出さない（次の WP の文字は名前だけ）
        val fix = state.fix
        val (refLat, refLon) = ref ?: return emptyList<WpMark>() to emptyList()
        val wps = state.waypoints
        val next = state.nextWpIndex
        val pts = wps.map { proj.toScreen(Geo.toEN(refLat, refLon, it.lat, it.lon)) }

        // 描く WP: 次の WP から先の hudWpCount 個と、直前に到達した WP を1つ（薄く）
        val shown = visibleWaypoints(wps, next, state.settings.hudWpCount)

        // 描く WP どうしを登録順に結ぶ。無効 WP に触れる区間はグレーの破線、到達済みへの区間は暗めの実線、
        // ほかは WP の色（地図ではマゼンタ）の細い細かい破線（20261214-D01。前は実線）
        for ((i, j) in shown.zipWithNext()) {
            val a = wps[i]
            val b = wps[j]
            segments += when {
                !a.enabled || !b.enabled -> Segment(pts[i], pts[j], Ink.WP_DISABLED, dashed = true)
                a.reached || b.reached -> Segment(pts[i], pts[j], Ink.WP_REACHED)
                else -> Segment(pts[i], pts[j], Ink.WP, fineDash = true)
            }
        }
        // 自機から次の WP への方位線（マゼンタの長い破線。ラバーラインと重なっても、すき間から自機の線が見える）
        if (next != null && ownAt != null && fix != null) segments += Segment(ownAt, pts[next], Ink.ACTIVE, bold = true, longDash = true)
        // 次の WP の距離と方位（自機から。方位は HDG と同じ真北基準の3桁）。位置がなければ出さない
        val nextBearing = if (fix == null) null else next?.let { HudFormat.bearing(Geo.bearingDeg(fix.lat, fix.lon, wps[it].lat, wps[it].lon)) }
        val nextDistance = if (fix == null) null else next?.let { HudFormat.distance(Geo.distanceM(fix.lat, fix.lon, wps[it].lat, wps[it].lon)) }
        // 次の WP の ETA の残り時間の分: 文字の塊のいちばん上の行。ETA が出ていないときは空の行にして、
        // ほかの行（距離・名前・方位）の位置が ETA の出る / 出ないで動かないようにする。位置がなければ行を作らない（名前だけ）
        val nextMinutes = if (fix == null || next == null) null
        else EtaMinutes.label(state.etaMs, state.nowMs)?.let { String.format(java.util.Locale.US, wpMinutesFormat, it) } ?: ""

        // inner: 矢印を置く枠（TargetFrame の縁から edgeInset 内側）
        // 文字を置かない所: 自機の記号、方位目盛り・距離環の文字、画面内の WP の印と名前、数値の表示、操作列
        // （先に置いた矢印の文字も加えていく）。自機が見えていなければ（PAN）、自機の記号は避けなくてよい
        val ownShipBox = Box(ownAt ?: P(-1e6f, -1e6f), m.ownShipClear, m.ownShipClear)
        val obstacles = mutableListOf(ownShipBox)
        // 距離環の数字（small）は縦の線の上に並ぶので避けない（重なってよい）。方位目盛りの文字と上部の三角は避ける
        obstacles += labels.filter { !it.small }.map { labelBox(it, m) } + pointerBoxes
        obstacles += numberBoxes
        inner.notch?.let { obstacles += boxOf(it) }
        // 先に画面内の WP（印と名前）を置き、矢印の文字はそれも避ける
        val marks = mutableListOf<WpMark>()
        // 印は描画の枠の中なら描く（重ねた表示の下でも）
        val inFrame = shown.filter { drawFrame.contains(pts[it]) }
        // 文字: 次の WP は 距離・名前・方位 の3行（画面内でも矢印でも同じ）、ほかは名前だけ。重ねた数値の表示・ボタン類と重なるなら出さない。
        // ただし次の WP の文字は消さない: 置ける所がなければ基準の位置（印の上）に重ねて出し、見える範囲（visibleFrame）に寄せる。
        // 矢印を出す次の WP（重ねた表示の下・描画の枠の外）は、矢印の文字で出す
        // 次の WP の文字は、高度の印がある高さの範囲も避ける（avoidAltMarks。置ける所がなければ印と重なる。20261214-D02）
        // 文字どうしが重なるなら、次の WP の文字を残し、ほかはルートの順に先に置いた文字を残す（もう一方は印と線だけ）。
        // 重なりは行数分の高さの箱で判定する
        fun linesOf(i: Int) = if (i == next) listOfNotNull(nextMinutes, nextDistance, wps[i].name, nextBearing) else listOf(wps[i].name)
        val names = HashMap<Int, P?>()
        val nameBoxes = mutableListOf<Box>()
        for (i in inFrame.sortedBy { if (it == next) -1 else inFrame.indexOf(it) }) {
            val wp = wps[i]
            val lines = linesOf(i)
            val placed = placeWpLines(lines, pts[i], ownShipBox, m, allowBelow = !wp.reached)
                ?.takeIf { p -> (numberBoxes + nameBoxes).none { it.overlaps(wpTextBox(lines, p, m)) } }
            val nameAt = when {
                i == next && seen.contains(pts[i]) -> {
                    val at = keepVisible(wpTextBox(lines, placed ?: wpLinesAbove(lines, pts[i], m), m), visibleFrame)
                    // ずらすときは、自分の印（ひし形）にもかけない
                    avoidAltMarks(wpTextBox(lines, at, m), altMarks, visibleFrame, numberBoxes + ownShipBox + Box(pts[i], m.pointerSize * 0.6f, m.pointerSize * 0.6f), m)
                }
                // 矢印を出す次の WP: 文字は矢印の文字だけ（印の文字と2つ出さない）
                i == next -> null
                else -> placed
            }
            names[i] = nameAt
            if (nameAt != null) nameBoxes += wpTextBox(lines, nameAt, m)
        }
        val wpLinePx = lineHeight(Tuning.WP_LABEL_SP, m)
        for (i in inFrame) {
            val wp = wps[i]
            val nameAt = names[i]
            val lines = linesOf(i)
            marks += WpMark(pts[i], wp.name, wpInk(wp, i == next), dashed = !wp.enabled, nameAt = nameAt, lines = lines, linePx = wpLinePx, next = i == next)
            obstacles += Box(pts[i], m.pointerSize * 0.6f, m.pointerSize * 0.6f)
            if (nameAt != null) obstacles += wpTextBox(lines, nameAt, m)
        }
        val arrows = mutableListOf<EdgeArrow>()
        for (i in shown) {
            val wp = wps[i]
            val ink = wpInk(wp, i == next)
            // 矢印は次の WP（マゼンタ）の分だけ。見えている所（TargetFrame の中。下に重ねた表示の下も含む）なら印だけで、
            // 上の重ねた表示・操作列の下か、描画の枠の外にあるときだけ矢印を出す
            if (seen.contains(pts[i])) {
                continue
            } else if (i == next) {
                // 矢印の枠の縁の、方位方向の点（三角は描かない）。文字はその内側（自機側）
                val a = HudGeometry.angleOf(proj.origin, pts[i])
                val at = inner.rayHit(proj.origin, a)
                // 3行: 距離・名前・方位（画面内の次の WP と同じ）
                val lines = linesOf(i)
                val box0 = arrowTextBox(lines, P(0f, 0f), m)
                // 自機への線（マゼンタ）と重ならないよう、線と直角に、文字の塊が線にかからない所までずらす
                val r = Math.toRadians(a)
                val clear = box0.hw * kotlin.math.abs(kotlin.math.cos(r)).toFloat() + box0.hh * kotlin.math.abs(kotlin.math.sin(r)).toFloat() +
                    m.arrowLabelLine * 0.25f
                // 置ける所がなければ、基準の位置（線の上の縁の点）に重ねて出す。どちらも見える範囲に寄せる
                val placed = placeArrowText(
                    lines,
                    HudGeometry.pointAt(HudGeometry.pointAt(at, a + 180, m.arrowTextGap), a + 90, clear),
                    a, inner.outer, obstacles, m,
                )
                val textAt = keepVisible(arrowTextBox(lines, placed ?: at, m), visibleFrame)
                    .let { p -> avoidAltMarks(arrowTextBox(lines, p, m), altMarks, visibleFrame, numberBoxes + ownShipBox, m) }
                obstacles += arrowTextBox(lines, textAt, m)
                arrows += EdgeArrow(
                    at = at, lines = lines, textAt = textAt, ink = ink,
                    linePx = lineHeight(Tuning.WP_ARROW_LABEL_SP, m),
                )
            }
        }
        return marks to arrows
    }

    /** 方位目盛り・距離環の文字の占める矩形の目安。 */
    private fun labelBox(l: Label, m: HudMetrics) =
        Box(l.at, textHalfWidth(l.text, m) * (if (l.small) 1f else LABEL_WIDTH_RATIO) + 2f, m.compassLabelHalf)

    /** 文字などの占める矩形（中心と半幅・半高）[px]。 */
    internal data class Box(val c: P, val hw: Float, val hh: Float) {
        fun overlaps(o: Box): Boolean =
            kotlin.math.abs(c.x - o.c.x) < hw + o.hw && kotlin.math.abs(c.y - o.c.y) < hh + o.hh

        fun overlaps(r: HudRect): Boolean = r.overlaps(HudRect(c.x - hw, c.y - hh, c.x + hw, c.y + hh))
    }

    private fun boxOf(r: HudRect) = Box(P(r.centerX, r.centerY), r.width / 2, r.height / 2)

    /**
     * WP の文字の塊（lines）の中心: 印の上（いちばん下の行の中心が印から wpNameOffset）。自機の記号と重なるなら下
     * （いちばん上の行が印から wpNameOffset）、それでも重なるなら null（文字を描かない）。
     * 到達済みの WP（allowBelow = false）は下へ逃がさず、重なるなら描かない（PAN 中も同じ）。
     */
    internal fun placeWpLines(lines: List<String>, at: P, ownShip: Box, m: HudMetrics, allowBelow: Boolean = true): P? {
        val d = wpLinesOffset(lines, m)
        return listOfNotNull(P(at.x, at.y - d), P(at.x, at.y + d).takeIf { allowBelow })
            .firstOrNull { !wpTextBox(lines, it, m).overlaps(ownShip) }
    }

    /** WP の文字の塊の中心と印の縦の距離（いちばん下の行（上に置くとき）の中心が印から wpNameOffset） */
    private fun wpLinesOffset(lines: List<String>, m: HudMetrics): Float = m.wpNameOffset + (lines.size - 1) * lineHeight(Tuning.WP_LABEL_SP, m) / 2

    /** WP の文字の基準の位置: 印の上（placeWpLines の最初の候補） */
    internal fun wpLinesAbove(lines: List<String>, at: P, m: HudMetrics): P = P(at.x, at.y - wpLinesOffset(lines, m))

    /**
     * 文字の塊 b を、見える範囲 frame（数値の下・WP ボタン列の上・画面の左右の中。操作列の所は除く）に入るよう寄せた中心。
     * 次の WP の文字を消さないために使う（§6.1）。中に入っていれば動かさない。枠より大きい文字は枠の左上に合わせる。
     */
    internal fun keepVisible(b: Box, frame: TargetFrame): P {
        val o = frame.outer
        var x = b.c.x.coerceIn(o.left + b.hw, maxOf(o.left + b.hw, o.right - b.hw))
        val y = b.c.y.coerceIn(o.top + b.hh, maxOf(o.top + b.hh, o.bottom - b.hh))
        // 操作列（右の切り欠き）にかかるなら、その左へ
        frame.notch?.let { n ->
            if (x + b.hw > n.left && y + b.hh > n.top && y - b.hh < n.bottom) x = maxOf(o.left + b.hw, n.left - b.hw)
        }
        return P(x, y)
    }

    /**
     * 次の WP の文字の塊 b が高度の印の箱（marks）にかかるなら、かからない所へずらした中心（20261214-D02）。かからなければ b の中心のまま。
     * 候補は、印ごとの 印の左・印の上・印の下（すき間 ALT_MARK_TEXT_GAP_DP。印がある高さの範囲だけを避ける）と、左と上・下を合わせた所。
     * 見える範囲 frame に入り、どの印にも、ほかの避ける箱（others: 数値の欄・ボタン類・テープ・自機・その WP の印）にもかからない候補のうち、いちばん近いもの。
     * 置ける所がなければ動かさない（文字は印と重なる。印が前に描かれる）
     */
    internal fun avoidAltMarks(b: Box, marks: List<Box>, frame: TargetFrame, others: List<Box>, m: HudMetrics): P {
        if (marks.none { it.overlaps(b) }) return b.c
        val gap = Tuning.ALT_MARK_TEXT_GAP_DP * m.density
        val at = b.c
        fun ok(p: P): Boolean {
            val bb = b.copy(c = p)
            val v = keepVisible(bb, frame)
            return kotlin.math.abs(v.x - p.x) < 0.5f && kotlin.math.abs(v.y - p.y) < 0.5f &&
                marks.none { it.overlaps(bb) } && others.none { it.overlaps(bb) }
        }
        val xs = listOf(at.x) + marks.map { k -> k.c.x - k.hw - gap - b.hw }
        val ys = listOf(at.y) + marks.flatMap { k -> listOf(k.c.y - k.hh - gap - b.hh, k.c.y + k.hh + gap + b.hh) }
        return xs.flatMap { x -> ys.map { y -> P(x, y) } }
            .filter(::ok).minByOrNull { (it.x - at.x) * (it.x - at.x) + (it.y - at.y) * (it.y - at.y) } ?: at
    }

    /**
     * 矢印の文字の塊の位置。枠からはみ出さないよう詰め、文字を置かない所（自機・方位目盛り・先に置いた文字）と重なるなら、
     * 自機側・線と直角の両側へ、塊の高さずつずらした候補を順に試す（最大3つ分）。どれも重なるなら null（呼ぶ側が基準の位置に置く）。
     */
    private fun placeArrowText(lines: List<String>, start: P, angleDeg: Double, frame: HudRect, obstacles: List<Box>, m: HudMetrics): P? {
        val b = arrowTextBox(lines, start, m)
        fun clamp(p: P) = P(
            p.x.coerceIn(frame.left + b.hw, maxOf(frame.left + b.hw, frame.right - b.hw)),
            p.y.coerceIn(frame.top + b.hh, maxOf(frame.top + b.hh, frame.bottom - b.hh)),
        )
        val step = b.hh * 2
        val candidates = sequence {
            yield(start)
            for (n in 1..Tuning.ARROW_TEXT_MAX_SHIFT_LINES) {
                yield(HudGeometry.pointAt(start, angleDeg + 180, step * n))
                yield(HudGeometry.pointAt(start, angleDeg + 90, step * n))
                yield(HudGeometry.pointAt(start, angleDeg - 90, step * n))
            }
        }.map(::clamp)
        return candidates.firstOrNull { p -> obstacles.none { it.overlaps(b.copy(c = p)) } }
    }

    /** 文字の幅の半分の目安（HUD_TEXT_METRICS_SP の文字で）。全角（日本語など）は半角2文字分として数える。 */
    internal fun textHalfWidth(text: String, m: HudMetrics): Float =
        text.sumOf { c -> if (c.code >= 0x2E80) 2 else 1 } * m.labelCharWidth / 2

    /** 文字の大きさ sp の1行の高さ [px]。 */
    internal fun lineHeight(sp: Float, m: HudMetrics): Float = m.arrowLabelLine * sp / Tuning.HUD_TEXT_METRICS_SP

    /** 文字の大きさ sp の複数行の塊（中心 at）の箱。幅はいちばん長い行、高さは行数分。 */
    internal fun textBlockBox(lines: List<String>, at: P, sp: Float, m: HudMetrics): Box {
        val k = sp / Tuning.HUD_TEXT_METRICS_SP
        val hw = (lines.maxOfOrNull { textHalfWidth(it, m) } ?: 0f) * k
        return Box(at, hw, lines.size * lineHeight(sp, m) / 2)
    }

    /** 地図上の WP の文字（名前・方位）の箱。 */
    internal fun wpTextBox(lines: List<String>, at: P, m: HudMetrics) = textBlockBox(lines, at, Tuning.WP_LABEL_SP, m)

    /** 画面外の矢印の文字（距離・名前・方位）の箱。 */
    internal fun arrowTextBox(lines: List<String>, at: P, m: HudMetrics) = textBlockBox(lines, at, Tuning.WP_ARROW_LABEL_SP, m)

    /**
     * HUD に描く WP の番号（登録順）。次の WP から先の目標（有効かつ未到達）count 個と、その直前に到達した WP を1つ。
     * 目標の間にある無効・到達済みの WP は数えずに描く（グレー・暗め）。次の WP がなければ（全部到達）、最後に到達した WP だけ。
     */
    fun visibleWaypoints(wps: List<Waypoint>, next: Int?, count: Int): List<Int> {
        val end = next ?: wps.size
        val prev = (end - 1 downTo 0).firstOrNull { wps[it].enabled && wps[it].reached }
        val ahead = mutableListOf<Int>()
        if (next != null) {
            var targets = 0
            for (i in next until wps.size) {
                if (targets >= count.coerceAtLeast(1)) break
                ahead += i
                if (wps[i].enabled && !wps[i].reached) targets++
            }
        }
        return listOfNotNull(prev) + ahead
    }

    private fun wpInk(wp: Waypoint, isNext: Boolean): Ink = when {
        isNext -> Ink.ACTIVE
        !wp.enabled -> Ink.WP_DISABLED
        wp.reached -> Ink.WP_REACHED
        else -> Ink.WP
    }

    /** NO FIX 中: 自機と位置に依存するもの（次の WP、自機の線）をグレーにする。 */
    private fun HudScene.stale(): HudScene {
        fun Ink.s() = if (this == Ink.ACTIVE || this == Ink.OWNSHIP) Ink.STALE else this
        return copy(
            segments = segments.map { it.copy(ink = it.ink.s()) },
            wpMarks = wpMarks.map { it.copy(ink = it.ink.s()) },
            arrows = arrows.map { it.copy(ink = it.ink.s()) },
            pointers = pointers.map { it.copy(ink = it.ink.s()) },
            ownShip = ownShip?.copy(ink = Ink.STALE),
        )
    }

    /** 距離環の数の上限（描画の枠の四隅まで描くときの安全のため） */
    private const val MAX_RINGS = 200

    /** 方位目盛りの文字（13sp）と、labelCharWidth を測った文字（11sp）の幅の比 */
    private const val LABEL_WIDTH_RATIO = Tuning.LABEL_SP / Tuning.HUD_TEXT_METRICS_SP
}
