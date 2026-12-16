package io.github.eightbrows.navhud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.eightbrows.navhud.core.Tuning
import io.github.eightbrows.navhud.core.io.BaseMap
import io.github.eightbrows.navhud.core.nav.FixBlink
import io.github.eightbrows.navhud.core.nav.NavState
import io.github.eightbrows.navhud.core.nav.SourceKind
import io.github.eightbrows.navhud.core.replay.AutoPauseNotice
import io.github.eightbrows.navhud.core.settings.ProfileSize
import io.github.eightbrows.navhud.core.settings.TravelMode
import io.github.eightbrows.navhud.core.settings.activePreset
import io.github.eightbrows.navhud.core.view.HudInsets
import io.github.eightbrows.navhud.core.view.HudRect
import io.github.eightbrows.navhud.core.view.HudViewport
import io.github.eightbrows.navhud.core.view.MainLayout
import io.github.eightbrows.navhud.core.view.ProfileKey
import io.github.eightbrows.navhud.core.view.SideValues
import io.github.eightbrows.navhud.core.view.TopBarValues
import io.github.eightbrows.navhud.core.view.WpStripValues
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * メイン画面（§6.1〜6.4）。NavState だけを見て描く。
 * 地図はステータスバーの下から画面の下端まで、左右いっぱいに描き、ほかの表示はすべて地図の上に重ねる:
 * 上から 上部バー（HDG ｜ まん中に NO FIX ｜ ARC ｜ ⚙）・数値（4行）、右に操作列（回避枠の縦中央）、
 * 左に軌跡の操作の列（数値の下。LIVE は ⇄ だけ、REPLAY は ⇄ / FILE / スライダー / 再生の操作で WP ボタン列の上まで）、
 * 下は WP ボタン列（いつも出す）・標高プロファイル。読み込みの知らせと NO FIX の案内は WP ボタン列のすぐ上。
 * ボタン類と標高プロファイルは半透明の地、数値は箱なしで文字に黒の縁取り。
 */
@Composable
fun MainScreen(
    state: NavState,
    /** 位置の状態の点滅（NavViewModel が状態の変わった時刻を覚える。設定画面などから戻っても数え直さない） */
    fixBlink: FixBlink,
    replay: ReplayUiState,
    /** REPLAY の自動停止の知らせ（20261216-D03）: 決まりと、知らせ始めた時刻（知らせていなければ null）。再生ボタンが点滅する */
    autoPause: AutoPauseNotice?,
    autoPauseSince: Long?,
    /** 上部バーの軌跡の記録のボタン（20261216-D04） */
    rec: RecButtonUi,
    onPickTrack: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleDisplay: () -> Unit,
    /** ⚙ の長押し（開発者モードのときだけ。null なら長押しでは何も起きない） */
    onOpenDebug: (() -> Unit)?,
    onToggleReached: (Int) -> Unit,
    onPanToWaypoint: (Int) -> Unit,
    live: LiveUiState,
    onToggleSourceKind: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggleAutoRange: () -> Unit,
    onPan: (Float, Float) -> Unit,
    onPinch: (Int) -> Unit,
    onSlower: () -> Unit,
    onFaster: () -> Unit,
    onSeek: (Long) -> Unit,
    onEndPan: () -> Unit,
    onOpenSettings: () -> Unit,
    onViewport: (HudViewport) -> Unit,
    modifier: Modifier = Modifier,
    /** 背景地図（§8）。読み終わるまでは null */
    baseMap: BaseMap? = null,
    /** 地図のダブルタップ: タップした所 [px] を基準に 1段詳細にする */
    onDoubleTap: (Float, Float) -> Unit = { _, _ -> },
    /** 地図の 2 本指のタップ: − と同じ */
    onTwoFingerTap: () -> Unit = {},
    /** 読み込んだ結果などのひとこと。数秒で消える。重なったら行を分けて全部出す。空なら出さない */
    notices: List<UiText> = emptyList(),
    /** 上部バーの移動のプリセットの一覧で選んだとき（設定画面の帯のボタンと同じ） */
    onSelectTravelMode: (TravelMode) -> Unit = {},
    /** 設定ファイル（上部バーのボタンの識別名と一覧） */
    files: SettingsFilesUi = SettingsFilesUi(),
    /** 上部バーの設定ファイルの一覧で選んだとき（一覧の「切り替える」と同じ） */
    onSwitchFile: (String) -> Unit = {},
    /** ナビ画面の「戻る」の 1 回目のあと: 「もう一度戻ると閉じます」。null なら出さない */
    backHint: String? = null,
) {
    val zone = ZoneId.systemDefault()
    // NO FIX 中は最後の値をグレーで出し続ける
    val valueColor = if (state.noFix) HudColors.Stale else HudColors.Scale
    // 左の列が WP ボタン列の上までの高さを使うか（REPLAY）
    val trackFills = MainLayout.trackColumnFillsHeight(state.sourceKind)

    // 重ねた表示の大きさ [px]（上: 上部バー・数値、下: WP ボタン列から下 = WP ボタン列・標高プロファイル・ナビゲーションバー）
    var boxW by remember { mutableIntStateOf(0) }
    var boxPx by remember { mutableIntStateOf(0) }
    var topPx by remember { mutableIntStateOf(0) }
    var topBarPx by remember { mutableIntStateOf(0) }
    var bottomPx by remember { mutableIntStateOf(0) }
    var stripPx by remember { mutableIntStateOf(0) }
    var trackPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val topDp = with(density) { topPx.toDp() }
    val bottomDp = with(density) { bottomPx.toDp() }
    // 右の操作列は右下（WP ボタン列のすぐ上）。上から − / 縮尺、
    // いちばん下の行に「現在地」と ＋（現在地は PAN 中だけ ＋ の左）。PAN でも − / 縮尺 / ＋ は動かない（core の MainLayout.sideButtons）
    val sidePx = with(density) { SideColumnWidth.toPx() }
    val groupPx = with(density) { SideGroupHeight.toPx() }
    val sideSpan = MainLayout.sideColumnSpan((boxPx - bottomPx).toFloat(), groupPx)
    val sideTop = sideSpan.start
    val sideBottom = sideSpan.endInclusive
    // 左の列（軌跡の操作）: ナビゲーションバー（tappableElement）と切り欠き（displayCutout）の左の大きい方から
    // さらに内側（「戻る」ジェスチャーの範囲は使わない。ジェスチャーの端末でも 3 ボタンの端末と同じく左端から 8dp。core の MainLayout.trackColumnLeft）。
    // 幅は右の操作列と同じ。REPLAY では地図は左の列の右から（矢印の文字・AUTO の判定の枠の左端）
    val dir = LocalLayoutDirection.current
    val trackLeftPx = MainLayout.trackColumnLeft(
        WindowInsets.tappableElement.getLeft(density, dir).toFloat(),
        WindowInsets.displayCutout.getLeft(density, dir).toFloat(),
        with(density) { Tuning.REPLAY_COLUMN_EDGE_MARGIN_DP.dp.toPx() },
    )
    val trackRightPx = trackLeftPx + sidePx
    val w = boxW.toFloat()
    val stripTop = (boxPx - bottomPx).toFloat()
    val trackRect = HudRect(trackLeftPx, topPx.toFloat(), trackRightPx, if (trackFills) stripTop else (topPx + trackPx).toFloat())
    // 高度の表示が ON でも右の操作列は右端（テープは操作列の上で止める）
    val sideRect = MainLayout.sideColumn(w, sidePx, sideTop, sideBottom)
    val sideButtons = MainLayout.sideButtons(
        sideRect, with(density) { SideButtonSize.toPx() }, with(density) { SideButtonGap.toPx() }, with(density) { SidePaddingV.toPx() }, state.pan != null,
    )
    // PAN 中は「現在地」の分だけ左に伸びた矩形（画面外の矢印・AUTO の判定の切り欠き、知らせの幅）
    val sideBounds = sideButtons.bounds(sideRect, (sidePx - with(density) { SideButtonSize.toPx() }) / 2)
    // 地図は描画の枠（この画面の全体）に描く。回避枠 = 上（上部バー・数値）と下（WP ボタン列から下）を除き、
    // 右は操作列のある高さの範囲だけ欠いた部分。左は REPLAY のとき左の列の右から（LIVE の ⇄ は数値のすぐ下の 1 つだけなので欠かない）
    val reserved = HudInsets(left = if (trackFills) trackRightPx else 0f, top = topPx.toFloat(), right = w - sideBounds.left, bottom = bottomPx.toFloat(), rightSpan = sideTop..sideBottom)
    // WP の名前・矢印の文字を重ねない所: 数値の表示（上下の範囲）と、ボタン類（上部バー・右の操作列・WP ボタン列・左の列）
    val numberBands = listOf(topBarPx.toFloat()..topPx.toFloat())
    val buttonBoxes = listOfNotNull(
        HudRect(0f, 0f, w, topBarPx.toFloat()),
        sideRect,
        sideButtons.here,
        HudRect(0f, stripTop, w, stripTop + stripPx),
        trackRect,
    )
    // 地図の操作（PAN・ピンチ・ダブルタップ・2 本指のタップ）を受け付ける所: 上部バーと数値の欄（4 行）より下、WP ボタン列より上。
    // 左の列と右の操作列の所では、地図の操作を始めない（core の MainLayout）
    val gestures = MainLayout.gestures(w, topPx.toFloat(), stripTop, trackRect, sideRect, listOfNotNull(sideButtons.here))

    // 部品に渡す値（20261216-D06。効率の E3）: NavState のうち、その部品が使う値だけ。値が前と同じなら前のものを渡すので、
    // 時刻だけが進む tick では上部バー・右の操作列・WP ボタン列・標高プロファイルを組み直さない
    val topValues = rememberEqual(TopBarValues.of(state))
    val sideValues = rememberEqual(SideValues.of(state))
    val wpValues = rememberEqual(WpStripValues.of(state))
    val profileKey = rememberEqual(ProfileKey.of(state))
    Box(modifier.fillMaxSize().background(HudColors.Background).onSizeChanged { boxW = it.width; boxPx = it.height }) {
        HudCanvas(state, Modifier.fillMaxSize(), reserved, onViewport, onPan, onPinch, numberBands, buttonBoxes, baseMap, onDoubleTap = onDoubleTap, onTwoFingerTap = onTwoFingerTap, gestureArea = gestures.area, gestureBlocked = gestures.blocked, trackColumn = trackRect, sideButtons = sideButtons.all,
            fastReplay = state.sourceKind == SourceKind.REPLAY && state.playing && replay.speed > 1,
        )
        // 上: 上部バーと数値（4行）
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth().onSizeChanged { topPx = it.height }) {
            Box(Modifier.onSizeChanged { topBarPx = it.height }) {
                TopBar(topValues, fixBlink, onToggleDisplay, onOpenSettings, onOpenDebug, onSelectTravelMode, files, onSwitchFile, rec)
            }
            NumbersPanel(state, zone, valueColor)
        }
        // 下: WP ボタン列（いつも出す）・標高プロファイル・ナビゲーションバー
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().onSizeChanged { bottomPx = it.height }) {
            Box(Modifier.onSizeChanged { stripPx = it.height }) { WpStrip(wpValues, onToggleReached, onPanToWaypoint) }
            profileHeight(state.settings.activePreset.profileSize)?.let { h ->
                ProfileView(profileKey, Modifier.fillMaxWidth().height(h))
            }
            Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        // 右の操作列: − / 縮尺 / ＋（PAN 中は ＋ の左に「現在地」）。右下（WP ボタン列のすぐ上）
        SideColumn(
            sideValues, onZoomIn, onZoomOut, onToggleAutoRange, onEndPan,
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, sideTop.roundToInt()) },
        )
        // 左の列（軌跡の操作）: 数値の下から。REPLAY は WP ボタン列の上まで
        TrackColumn(
            state, replay, onToggleSourceKind, onPickTrack, onTogglePlay, onSlower, onFaster, onSeek,
            autoPause, autoPauseSince,
            Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(trackLeftPx.roundToInt(), topPx) }
                .width(SideColumnWidth)
                .then(if (trackFills) Modifier.height(with(density) { (boxPx - bottomPx - topPx).coerceAtLeast(0).toDp() }) else Modifier)
                .onSizeChanged { trackPx = it.height },
        )
        // 位置情報の権限の案内: 回避枠の中央に置き、その幅で折り返す
        val permissionMissing = state.sourceKind == SourceKind.LIVE &&
            (live.permission == LocationPermission.DENIED || live.permission == LocationPermission.APPROXIMATE_ONLY)
        if (permissionMissing) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(top = topDp, end = SideColumnWidth, bottom = bottomDp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                PermissionBox(live.permission, onRequestPermission, onOpenAppSettings, onToggleSourceKind)
            }
        }
        // WP ボタン列のすぐ上: NO FIX のときの案内と、読み込んだ結果などのひとこと。
        // ひとことと同じ文の案内は、ひとことが出ている間は出さない（同じ文を 2 つ並べない）
        val noticeTexts = notices.map { it.asString() }
        val hint = if (state.noFix && !permissionMissing) noFixHint(state, replay, live)?.takeIf { it !in noticeTexts } else null
        val boxes = listOfNotNull(
            hint?.let { it to HudColors.Caution },
            // 「もう一度戻ると閉じます」
            backHint?.let { it to HudColors.Scale },
            noticeTexts.takeIf { it.isNotEmpty() }?.let { it.joinToString("\n") to HudColors.Scale },
        )
        if (boxes.isNotEmpty() && boxW > 0) {
            NoticeArea(boxes, left = trackRightPx, width = w, bottom = stripTop, sideRect = sideBounds)
        }
    }
}

/** 標高プロファイルの高さ（OFF なら null） */
private fun profileHeight(size: ProfileSize): Dp? = when (size) {
    ProfileSize.OFF -> null
    ProfileSize.SMALL -> Tuning.PROFILE_HEIGHT_SMALL_DP.dp
    ProfileSize.MEDIUM -> Tuning.PROFILE_HEIGHT_MEDIUM_DP.dp
    ProfileSize.LARGE -> Tuning.PROFILE_HEIGHT_LARGE_DP.dp
}

/** 値が前と（equals で）同じなら前のものを返す（20261216-D06。部品が、中身の同じ値で組み直さないように） */
@Composable
private fun <T> rememberEqual(value: T): T = remember(value) { value }
