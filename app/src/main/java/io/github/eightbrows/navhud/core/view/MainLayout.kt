package io.github.eightbrows.navhud.core.view

import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.nav.DisplayMode
import io.github.eightbrows.navhud.core.nav.FixStatus
import io.github.eightbrows.navhud.core.nav.SourceKind

/**
 * メイン画面のボタンの置き場所（20261108-D02）。Android に依存しない。
 * 上部バー = 「今の移動のプリセット ｜ 設定ファイルの識別名 ｜（まん中: 位置の状態 FIX / WEAK / NO FIX。20261209-D06 からいつも）｜ ARC ｜ ⚙」
 * （20261121-D01 でコンパスを外し、左の「HDG ○○」のボタンをなくした。20261121-D05 で左に今のプリセットの名前。
 * 20261209-D05 からプリセットは押すと一覧を出し、その右に設定ファイルのボタン（識別名。押すと設定ファイルの一覧））、
 * 左の列（軌跡の操作。数値の欄の下）= LIVE は ⇄ だけ、REPLAY は ⇄ / FILE / スライダー / ▶ / ＋ / ×N / −、
 * WP ボタン列 = いつも出す（20261211-D02 から左端の「WP」はない）。
 */
object MainLayout {

    /** 上部バーの右のボタン（表示モード） */
    fun displayLabel(mode: DisplayMode): String = if (mode == DisplayMode.ARC) "ARC" else "N-UP"

    const val SETTINGS_LABEL = "⚙"

    /** まん中の位置の状態の枠の幅を決める文字（20261209-D06。FIX / WEAK / NO FIX のいちばん長い「NO FIX」。3 つとも同じ幅） */
    val NO_FIX_LABEL: String = FixStatus.LONGEST

    val LONGEST_DISPLAY: String = DisplayMode.entries.map(::displayLabel).maxBy { it.length }

    /**
     * 識別名の幅の見積もりに使う文字（20261209-D05）: 全角 4 文字（識別名は 4 文字までで、全角がいちばん幅が大きい）。
     * 上部バーの倍率はこれと今の識別名の幅の大きい方で決める（設定ファイルを切り替えても大きさを変えない）
     */
    const val SHORT_NAME_REFERENCE = "全角四字"

    /**
     * 上部バーの文字（左から）: 今の移動のプリセット・設定ファイルの識別名（20261209-D05）・まん中の NO FIX・表示モード・⚙
     * （20261121-D01 で左の方位ソースのボタンをなくし、20261121-D05 でそこにプリセットの名前を置いた）。
     * 文字の倍率（TopBarFit）は NO FIX があるものとして決める（NO FIX が出ても消えても、ボタンの大きさを変えない）。
     * プリセットの名前も、いちばん幅の大きい名前（longestBy）で決める（プリセットを切り替えても大きさを変えない）。
     * 識別名も SHORT_NAME_REFERENCE と今の識別名の幅の大きい方で決める
     */
    fun topBarLabels(display: DisplayMode, preset: String, shortName: String): List<String> =
        listOf(preset, shortName, NO_FIX_LABEL, displayLabel(display), SETTINGS_LABEL)

    /** names のうち、widthOf でいちばん幅の大きいもの（上部バーの文字の倍率の見積もりに使う） */
    fun longestBy(names: List<String>, widthOf: (String) -> Float): String = names.maxBy(widthOf)

    /**
     * まん中の NO FIX の左端 [dp か px]: 上部バーのまん中に置く。左右のボタンにかかるときは、その間のまん中に寄せる。
     * 20261209-D06 から位置の状態は statusStart（右寄せ）で置く。これは前の置き方（テストで比べる）
     * @param barW 上部バーの幅
     * @param leftEnd 左のもの（20261121-D05 から今のプリセットの名前）の右端
     * @param rightStart 右のボタン（表示モード）の左端
     * @param itemW NO FIX の枠の幅
     * @param gap ボタンとの間にあけるすき間
     */
    fun centerStart(barW: Float, leftEnd: Float, rightStart: Float, itemW: Float, gap: Float): Float {
        val lo = leftEnd + gap
        val hi = rightStart - gap - itemW
        val centered = (barW - itemW) / 2
        return if (lo <= hi) centered.coerceIn(lo, hi) else (lo + rightStart - gap - itemW) / 2
    }

    /**
     * 位置の状態（FIX / WEAK / NO FIX。20261209-D06）の枠の左端: 左（プリセット・識別名）と右（表示モード・⚙）の間で右に寄せる
     * （表示モードのすぐ左。すき間 gap）。入りきらないときは、その間のまん中（centerStart と同じ）
     */
    fun statusStart(leftEnd: Float, rightStart: Float, itemW: Float, gap: Float): Float {
        val lo = leftEnd + gap
        val hi = rightStart - gap - itemW
        return if (lo <= hi) hi else (lo + hi) / 2
    }

    /**
     * 上部バーの幅の見積もり（20261209-D06）。scaledTextDp は倍率で縮める文字（プリセット・位置の状態・表示モード）の幅の合計、
     * fixedDp は縮めない幅（縮める文字のボタンの余白と枠、識別名と ⚙ のボタン全部、すき間、上部バーの左右の余白）。
     * 入りきらないときに詰めるのは、プリセット・位置の状態・表示モードの文字だけ（識別名と ⚙ は縮めない。TopBarFit.textScale に渡す）
     */
    data class TopBarWidths(val scaledTextDp: Float, val fixedDp: Float) {
        /** 倍率 scale のときの全部の幅 */
        fun totalDp(scale: Float = 1f): Float = scaledTextDp * scale + fixedDp
    }

    /**
     * @param presetDp いちばん幅の大きいプリセットの名前の文字の幅
     * @param shortDp 識別名の文字の幅（全角 4 文字と今の識別名の大きい方）
     * @param statusDp 位置の状態の文字の幅（いちばん長い NO FIX）
     * @param displayDp 表示モードの文字の幅（いちばん長い N-UP）
     * @param gearDp ⚙ の文字の幅
     * @param buttonPadDp 1 つのボタンの文字のほかの幅（左右の余白と枠と丸めの分）
     */
    fun topBarWidths(
        presetDp: Float,
        shortDp: Float,
        statusDp: Float,
        displayDp: Float,
        gearDp: Float,
        buttonPadDp: Float,
        statusBorderDp: Float = Tuning.TOP_BAR_NO_FIX_BORDER_DP,
        gapDp: Float = Tuning.TOP_BAR_GAP_DP,
        barPadDp: Float = Tuning.TOP_BAR_PADDING_H_DP,
        gearScale: Float = Tuning.TOP_BAR_SETTINGS_WIDTH_SCALE,
    ): TopBarWidths = TopBarWidths(
        scaledTextDp = presetDp + statusDp + displayDp,
        fixedDp = buttonPadDp * 3 + statusBorderDp * 2 + (shortDp + buttonPadDp) + gearWidthDp(gearDp, buttonPadDp, gearScale) +
            gapDp * 4 + barPadDp * 2,
    )

    /** ⚙ のボタンの幅（20261209-D06。ほかのボタンと同じ決まりで出した幅の gearScale 倍。縮めない） */
    fun gearWidthDp(gearDp: Float, buttonPadDp: Float, gearScale: Float = Tuning.TOP_BAR_SETTINGS_WIDTH_SCALE): Float = (gearDp + buttonPadDp) * gearScale

    /**
     * 右の操作列（− / 縮尺 / ＋）の矩形: 画面の右端（20261212-D01 から高度の表示が ON でも右端。テープは操作列の上で止める。
     * 20261211-D01〜D02 は ON なら中央の枠の左）。幅は sideW、上下は top..bottom。PAN 中の「現在地」（＋ の左）は入れない（sideButtons）
     */
    fun sideColumn(width: Float, sideW: Float, top: Float, bottom: Float): HudRect =
        HudRect(width - sideW, top, width, bottom)

    /**
     * 右の操作列の上下 [px か dp]（20261211-D02 から右下）: 下の端は WP ボタン列の上端（stripTop。列の上下の余白の分だけボタンは離れる）。
     * 上の端は 3 行（− / 縮尺 / 現在地と ＋）の高さ（groupH）の上。20261212-D01 から PAN でも変わらない（「現在地」は ＋ の左に並べる。
     * D02 は ＋ の下に足して組が 1 つ分上がった）
     */
    fun sideColumnSpan(stripTop: Float, groupH: Float): ClosedFloatingPointRange<Float> = (stripTop - groupH)..stripTop

    /**
     * 右の操作列のボタンの矩形（20261212-D01）: 上から −・縮尺、いちばん下の行に「現在地」と ＋（現在地は ＋ の左。PAN 中だけ。
     * PAN でないときはその場所を空けておかず、地図にする）。− / 縮尺 / ＋ はどれも列の右寄せで、PAN でも動かない。
     * @param column 右の操作列の矩形（sideColumn）
     * @param button ボタンの一辺、gap ボタンのすき間、padV 列の上下の余白
     */
    data class SideButtons(val minus: HudRect, val range: HudRect, val plus: HudRect, val here: HudRect?) {
        val all: List<HudRect> get() = listOfNotNull(minus, range, plus, here)

        /** 列とボタンの全部を囲む矩形（PAN 中は「現在地」の分だけ左に伸びる）。margin はボタンの外の余白（列の左右の余白と同じ） */
        fun bounds(column: HudRect, margin: Float): HudRect =
            here?.let { column.copy(left = minOf(column.left, it.left - margin)) } ?: column
    }

    fun sideButtons(column: HudRect, button: Float, gap: Float, padV: Float, pan: Boolean): SideButtons {
        val margin = (column.width - button) / 2
        val right = column.right - margin
        fun row(i: Int, r: Float = right): HudRect {
            val top = column.top + padV + i * (button + gap)
            return HudRect(r - button, top, r, top + button)
        }
        val plus = row(2)
        return SideButtons(row(0), row(1), plus, if (pan) row(2, plus.left - gap) else null)
    }

    /**
     * 左の列の左端 [px か dp]（20261209-D06）: ナビゲーションバー（tappableElement）と切り欠き（displayCutout）の左の大きい方 + margin。
     * 「戻る」ジェスチャーの範囲（systemGestures）は使わない（ジェスチャーの端末でも 3 ボタンの端末と同じく左端から margin）
     */
    fun trackColumnLeft(tappableLeft: Float, cutoutLeft: Float, margin: Float): Float = maxOf(tappableLeft, cutoutLeft, 0f) + margin

    /**
     * 左の列のスライダーで「戻る」ジェスチャーを止める縦の範囲（20261209-D06。systemGestureExclusion）。スライダーが maxLen 以下なら全部。
     * 長いときは、つまみ（thumbY）を中心に maxLen だけ（スライダーの中に収める）。Android が受け付けるのは片側の縦 200dp まで
     */
    fun seekExclusion(top: Float, bottom: Float, thumbY: Float, maxLen: Float): ClosedFloatingPointRange<Float> {
        if (bottom - top <= maxLen) return top..bottom
        val start = (thumbY - maxLen / 2).coerceIn(top, bottom - maxLen)
        return start..(start + maxLen)
    }

    /** 左の列（軌跡の操作）のボタンなど */
    enum class TrackControl {
        /** ⇄ LIVE / ⇄ REPLAY（タップで切り替え） */
        SOURCE,
        /** ファイルの画面を開く */
        FILE,
        /** 縦の再生位置のスライダー（残りの高さいっぱい） */
        SEEK,
        /** 再生 / 一時停止（▶ / ❚❚ / END） */
        PLAY,
        /** 倍速を 1 段速く */
        FASTER,
        /** 今の倍速（×1 など。表示だけ） */
        SPEED,
        /** 倍速を 1 段遅く */
        SLOWER,
    }

    /**
     * 左の列の上からの並び。LIVE は ⇄ と FILE（20261211-D02 から。WP の操作を FILE の WP タブに移したので、LIVE でも FILE を出す。前は ⇄ だけ）、
     * REPLAY は ⇄ の下に FILE、その下は前の再生の操作列と同じ
     */
    fun trackControls(kind: SourceKind): List<TrackControl> = when (kind) {
        SourceKind.LIVE -> listOf(TrackControl.SOURCE, TrackControl.FILE)
        SourceKind.REPLAY -> TrackControl.entries.toList()
    }

    /** 左の列が数値の下から WP ボタン列の上までの高さを使うか（REPLAY。スライダーで残りの高さを使う） */
    fun trackColumnFillsHeight(kind: SourceKind): Boolean = TrackControl.SEEK in trackControls(kind)

    /**
     * 地図の操作（PAN・ピンチ・ダブルタップ・2 本指のタップ）を受け付ける所。
     * area の中で、blocked のどれかで指を置いたタッチは地図の操作にしない。
     */
    data class Gestures(val area: HudRect, val blocked: List<HudRect>) {
        /** この所で指を置いたら、地図の操作になるか */
        fun accepts(x: Float, y: Float): Boolean {
            val p = P(x, y)
            return area.contains(p) && blocked.none { it.contains(p) }
        }
    }

    /**
     * 地図の操作を受け付ける所: 上部バーと数値の欄より下、WP ボタン列より上。その中で、左の列（軌跡の操作）と
     * 右の操作列（− / 縮尺 / ＋）の所では始めない（ボタンの間のすき間で地図が動かないように）。
     * @param width 画面の幅 [px]
     * @param top 数値の欄の下端 [px]
     * @param stripTop WP ボタン列の上端 [px]
     * @param trackColumn 左の列の矩形 [px]（LIVE は ⇄ だけの高さ、REPLAY は WP ボタン列の上まで）
     * @param sideColumn 右の操作列の矩形 [px]
     * @param extra ほかに地図の操作を始めない所 [px]（20261212-D01: PAN 中の「現在地」。＋ の左）
     */
    fun gestures(width: Float, top: Float, stripTop: Float, trackColumn: HudRect, sideColumn: HudRect, extra: List<HudRect> = emptyList()): Gestures =
        Gestures(HudRect(0f, top, width, stripTop), listOf(trackColumn, sideColumn) + extra)

    /**
     * 読み込みの知らせの右端 [px]: 知らせは WP ボタン列のすぐ上に、左の列の右から画面の右端までの幅で出す。
     * その幅で折り返した高さで、右の操作列（− / 縮尺 / ＋）の下端より上まで届くなら、右の操作列の左までにする（重ねない）。
     * @param heightAt 幅 [px] で折り返したときの知らせの高さ [px]
     */
    fun noticeRight(
        left: Float,
        width: Float,
        bottom: Float,
        sideColumn: HudRect,
        heightAt: (Float) -> Float,
    ): Float {
        val full = width
        return if (bottom - heightAt(full - left) >= sideColumn.bottom) full else minOf(full, sideColumn.left)
    }
}
