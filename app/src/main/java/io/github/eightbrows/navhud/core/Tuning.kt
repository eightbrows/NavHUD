package io.github.eightbrows.navhud.core

/**
 * 調整値（設定画面では変えられないもの）の一覧。実機で使いながら、しきい値や時間・寸法を調整するためにここへ集めた。
 * - 設定画面で変えられる値は NavSettings の既定値を見る（ここには置かない）。
 * - 元の場所の定数名（RateTracker.BASE_MAX_LAG_MS など）は残して、ここを参照している。値はここだけで変える。
 * - dp / sp は画面の寸法（ui で .dp / .sp にする）。core の描画計算（HudMetrics・ProfileMetrics）は dp の数値のまま使う。
 * - 値を変えると挙動が変わるので、変えたら SPEC の該当の節とテストも確認する。
 */
object Tuning {

    /**
     * 位置がまだないときの地図の中心: 前回最後にいた位置を覚えていなければ、皇居（北緯 35.6852 度・東経 139.7528 度）。
     * 前回の位置は LIVE の Fix で、LAST_POSITION_SAVE_MIN_MS か LAST_POSITION_SAVE_MIN_M のどちらかを超えたら覚え直す（アプリを閉じるときも）
     */
    const val DEFAULT_MAP_CENTER_LAT = 35.6852
    const val DEFAULT_MAP_CENTER_LON = 139.7528
    const val LAST_POSITION_SAVE_MIN_MS = 30_000L
    const val LAST_POSITION_SAVE_MIN_M = 100.0

    /**
     * 位置がまだないとき（前回の位置か皇居を中心にしているあいだ）の縮尺 [km]: 20 km（R1 10 km）。
     * 位置が来たら、今までどおりの縮尺（AUTO なら AUTO が決める。AUTO が OFF なら起動したときの段）に移る
     */
    const val IDLE_RANGE_KM = 20.0

    // ---- 方位（§5.2）。方位は GPS と、位置から求める向き（コンパスは使わない） ----

    /**
     * 位置から求める向き（TRK。歩きの記録の調べで決めた 8 m）: 直前にこの距離 [m] を歩いた所（速さの積分で測る）と
     * 今の位置を結ぶ向き。点ごとに更新する
     */
    const val TRACK_HEADING_DISTANCE_M = 8.0

    /** 位置から求める向きの距離 [m] の範囲（移動のプリセットの値。1 m 刻み） */
    const val TRACK_HEADING_DISTANCE_MIN_M = 3
    const val TRACK_HEADING_DISTANCE_MAX_M = 20

    /** 位置から求める向き: この速さ [km/h] 未満の点では向きを変えない（止まっている間は変えない） */
    const val TRACK_HEADING_MIN_KMH = 1.0

    /** 位置から求める向き: 2 点の間の直線の距離が、歩いた距離のこの割合より短ければ使わない（その場で行ったり来たりしたとき） */
    const val TRACK_HEADING_MIN_CHORD_RATIO = 0.6

    /** 位置から求める向き: これより古い点とは結ばない [秒] */
    const val TRACK_HEADING_MAX_AGE_SEC = 90

    /**
     * 位置から求める向きの距離を水平精度に合わせて伸ばす（歩きの記録の調べで決めた「D = 水平精度 × 1.0（4〜15 m）」）:
     * その点の距離 = max(設定の「向きを求める距離」, min(TRACK_HEADING_ACC_MAX_M, 水平精度 × TRACK_HEADING_ACC_FACTOR))。
     * 水平精度がない点は設定の距離。設定には出さない
     */
    const val TRACK_HEADING_ACC_FACTOR = 1.0
    const val TRACK_HEADING_ACC_MAX_M = 15.0

    /**
     * 位置から求める向きを変えてよい点（TurnGate。止まっている間の向きの調べで決めた）: この秒数前の位置から、この速さ × 秒数
     * （3 km/h × 5 秒 = 4.2 m）以上離れているときだけ変える（止まっている間・止まりの前後のゆっくり動く所で、位置の揺れで向きが回らないように）。
     * 設定には出さない。どのプリセットにも同じ決まり
     */
    const val TRACK_HEADING_MOVE_KMH = 3.0
    const val TRACK_HEADING_MOVE_SEC = 5

    // ---- 測位・欠損（§5.5・§6.8） ----

    /** GPS の更新間隔 [ms] */
    const val GPS_INTERVAL_MS = 1_000L

    // ---- V/S・ETA（§5.3・§5.4） ----

    /**
     * ファイルの画面の「最近のファイル」の数（WP リストと軌跡で別々に、新しい順にこの数まで。
     * 軌跡と WP を選ぶ画面の上下の一覧も同じ数）
     */
    const val RECENT_FILES_MAX = 10

    /**
     * 位置の状態の表示（上部バーのまん中の FIX / WEAK / NO FIX。見た目だけ）: 位置は取れているが、
     * 水平の精度がこれより悪い [m]、または最後に位置を受け取ってからこれ以上たった [ms] ときは黄の「WEAK」
     */
    const val FIX_WEAK_ACC_M = 30f
    const val FIX_WEAK_AGE_MS = 3_000L

    /** 次の WP の文字のいちばん上の行の残り時間の上限 [分]（これより長くても「999 min」。「+」は付けない） */
    const val WP_ETA_MINUTES_MAX = 999

    /** ナビ画面の「戻る」: 1 回目で「もう一度戻ると閉じます」を出し、この時間 [ms] のうちにもう一度で閉じる */
    const val BACK_EXIT_WINDOW_MS = 2_000L

    /** 軌跡と WP を選ぶ画面: 軌跡の行の 2 行目に出すコメントの長さ（文字。長い分は「…」） */
    const val TRACK_COMMENT_PREVIEW_MAX = 40

    /** 軌跡と WP を選ぶ画面の中央のブロック: 「読み込む」の左右の余白（少し広め）・✕ の押せる四角の辺 */
    const val PICKER_LOAD_PAD_DP = 22f
    const val PICKER_CLEAR_DP = 36f

    /** 軌跡と WP を選ぶ画面の「フォルダ」: 出す行の数（新しい順） */
    const val PICKER_FOLDER_MAX = 100

    /** お気に入り: 組の数の上限 */
    const val FAVORITES_MAX = 100

    /** 軌跡と WP を選ぶ画面のキャッシュ（サムネイル・WP の点・フォルダのスキャンの結果）: 件数の上限（使っていない古いものから消す） */
    const val PICKER_CACHE_MAX = 200

    /** 軌跡と WP を選ぶ画面の、メモリの中だけの覚え（サムネイル・WP の点・開けるか）の件数。超えたら使っていない古いものから忘れる */
    const val PICKER_MEMO_MAX = 50

    /** プレビュー: サムネイルの点の数 */
    const val PREVIEW_POINTS = 300

    /** プレビュー: 1 点だけ・とても近い点だけのときに出す範囲 [m] */
    const val PREVIEW_MIN_SPAN_M = 200.0

    /** プレビュー: 高さ [dp] */
    const val PREVIEW_HEIGHT_DP = 90

    /** プレビューの左の、出すものを替えるボタンの幅 [dp]（高さはプレビューと同じ） */
    const val PREVIEW_SHOW_BUTTON_WIDTH_DP = 48

    /** WP のフォルダのスキャン: WP の数を数えるファイルの大きさの上限 [バイト]（大きいものは一覧に出さない） */
    const val PICKER_WP_MAX_BYTES = 4 * 1024 * 1024

    /**
     * V/S の時定数 τ [秒]。点ごとの傾き r を一次遅れ V ← V + (1 − e^(−間/τ))(r − V) でなまらせる（計器の針と同じ形）。
     * 測り始めから τ 秒たつまでは出さない。記録で比べて、遅れ約 8 秒・ずれがいちばん小さい値
     */
    const val VS_TAU_SEC = 8.0

    /**
     * REPLAY のシーク・REPLAY への切り替えのあと、V/S を作っておくために入れる、シーク先の前の記録の長さ [ms]。
     * τ の 10 倍（測り始めの値の影響が e^(−10) ≈ 0.005% まで小さくなる。5 倍（0.7%）では、続けて再生したときと 0.2 m/min ほど違い、
     * 5 m/min の丸めの境目で表示が変わることがあった）
     */
    const val VS_PRIME_MS = (VS_TAU_SEC * 10 * 1000).toLong()

    /** V/S の表示の丸め [m/min]（5 m/min 単位。数字のちらつきを抑える） */
    const val VS_DISPLAY_STEP_MPM = 5

    /** V/S の表示の上限 [m/min]（数値の欄の幅を「+999 m/min」で取るので、これを超える値はこの値で出す） */
    const val VS_DISPLAY_MAX_MPM = 999

    /**
     * ETA の平均速度を測る時間の、自動車の値 [秒]。
     * 移動のプリセットの値（歩行 60 秒。カスタムは NavSettings.ETA_AVERAGE_CHOICES_SEC から選ぶ）
     */
    const val CAR_ETA_AVERAGE_SEC = 10

    /** GS の平均の、自動車の値 [秒]（1 秒 = 今の点の速さ） */
    const val CAR_GS_AVERAGE_SEC = 1

    /** ETA: base が窓の起点よりこれを超えて古ければ欠損とみなす [ms] */
    const val RATE_BASE_MAX_LAG_MS = 2_000L

    /** ETA: この間隔を超える区間は欠損として直線距離で数える [ms] */
    const val RATE_GAP_SEGMENT_MS = 2_000L

    /** ETA: 履歴を窓より余分に持つ時間 [ms] */
    const val RATE_KEEP_MARGIN_MS = 3_000L

    /** ETA: 窓に足りない履歴で ETA を出すときの最低の長さ [秒] */
    const val ETA_MIN_HISTORY_SEC = 10

    /** ETA: これより遅い平均速度では ETA を出さない [m/s]（進み具合の係数を掛ける前の速さで見る） */
    const val ETA_MIN_SPEED_MPS = 0.5

    /**
     * 進み具合の係数（移動のプリセットの値）: WP の ETA（残り時間 = 直線距離 ÷（ETA の速さ × 係数））と、
     * 予測の距離環（半径 = ETA の速さ × 時間 × 係数）に掛ける。道の曲がりや信号・渋滞の分。1.0 は直線（飛行機・船）。
     * 選べる値は 0.3〜1.0 の 0.05 刻み。自動車 0.6・歩行 0.8
     */
    const val CAR_ETA_FACTOR = 0.6
    const val WALK_ETA_FACTOR = 0.8
    val ETA_FACTOR_CHOICES: List<Double> = (30..100 step 5).map { it / 100.0 }

    // ---- 縮尺（§6.1） ----

    /**
     * 選べる縮尺の全段 [km]（使う段は設定で選ぶ）。値は縮尺の段（R1 = 1つ目の距離環の距離の 2 倍）で、R1 25m〜100km の 12 段
     */
    val RANGE_ALL_STEPS_KM = listOf(0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0)

    /** 使う縮尺の段の初期値 [km]: 全部の 12 段（R1 25m〜100km。開発者の実機の設定に合わせた） */
    val RANGE_DEFAULT_STEPS_KM = RANGE_ALL_STEPS_KM

    /** 画面の大きさがまだ分からないときの AUTO: 次の WP が「縮尺 × これ」以内 */
    const val RANGE_DISTANCE_FIT_RATIO = 0.9

    /** AUTO の詳細の限度・広域の限度の既定 [km]（段。R1 = 1つ目の距離環はこの半分: 50m / 250m） */
    /** 起動時の縮尺 [km] の初期値（移動のプリセットの値） */
    const val INITIAL_RANGE_KM = 0.5

    /** 自動縮尺で詳細に切り替える待機時間 [秒] の初期値（移動のプリセットの値） */
    const val AUTO_RANGE_ZOOM_IN_DELAY_SEC = 5

    const val AUTO_MIN_RANGE_KM = 0.1
    const val AUTO_MAX_RANGE_KM = 0.5

    /** AUTO: 描画の枠の中に見えている隣り合う目標どうしの、画面上の最小の間隔 [dp]。これより近くなる段は使わない */
    const val AUTO_WP_MIN_SEP_DP = 40f

    /** AUTO: 1段詳細にするのは、次の WP を自機から 1 / これ 倍遠くに置いても1つ詳細側の段の枠に収まるとき（詳細にした直後に広域に戻さないための余裕） */
    const val AUTO_ZOOM_IN_FIT_RATIO = 0.8

    /** AUTO: 到達した WP を通り過ぎてから段を動かさない時間 [秒] の既定と範囲（通り過ぎるまでも動かさない） */
    const val AUTO_HOLD_AFTER_WP_SEC = 10


    /** AUTO: 詳細へ切り替える距離 = これ × 今の段の R1（1つ目の距離環。次の WP がこの距離以内のときだけ詳細にする）。既定と範囲・刻み */
    const val AUTO_ZOOM_IN_DIST_RATIO = 1.3
    const val AUTO_ZOOM_IN_DIST_RATIO_MIN = 1.0
    const val AUTO_ZOOM_IN_DIST_RATIO_MAX = 2.0
    const val AUTO_ZOOM_IN_DIST_RATIO_STEP = 0.1

    /**
     * AUTO: 次の WP に向けて一度詳細にしたあとは、到達するまで広域にしない。WP から離れたら広域にする:
     * 次の WP までの距離 > 「1つ広域側の段で詳細へ切り替える距離（詳細へ切り替える距離の倍率 × その段の R1）× これ」。
     * 既定（倍率 1.3）なら、R1 50m → 100m は 162.5m、100m → 250m は 406m、250m → 500m は 812m より遠いとき
     */
    const val AUTO_ZOOM_OUT_DIST_RATIO = 1.25

    /** ピンチ（§6.12）: 2本指の開き具合が、基準のこの倍以上で1段詳細へ（距離のレンジを小さく）、この倍以下で1段広域へ。1段変えたら基準を取り直す */
    const val PINCH_ZOOM_IN_RATIO = 1.25f
    const val PINCH_ZOOM_OUT_RATIO = 0.8f

    /** 2 本指のタップ: 最初の指を置いてから全部の指を離すまでが、この時間 [ms] 以内なら 2 本指のタップ（指の動きは端末のタッチのずれの許し方まで） */
    const val TWO_FINGER_TAP_MAX_MS = 300L

    // ---- WP の到達判定（§5.4）。移動のプリセット「自動車」の値 ----

    /** 到着半径 [m]（停車・目的地そのものへ行く場合）。入ったら到達 */
    const val CAR_ARRIVAL_RADIUS_M = 30.0
    /** 真横通過: ON / OFF、WP までの距離の上限 [m]、いちばん近づいた距離から離れたとみなす距離 [m] */
    const val CAR_SIDE_PASS = true
    const val CAR_SIDE_PASS_MAX_M = 150.0
    const val CAR_SIDE_PASS_DEPART_M = 10.0
    /**
     * 真横通過: 判定を始める速さ [km/h]（これ以上の速さで、GPS 方位があるときだけ判定する）。
     * 方位の値を変えても到達の判定が変わらないよう、方位の値とは別の到達判定の値にしている
     */
    const val CAR_SIDE_PASS_MIN_SPEED_KMH = 11
    /** 通過判定（予備。方位が取れない場面用）: ON / OFF、最接近距離の上限 [m]、離れたとみなす距離 [m]、離れた状態が続く時間 [秒] */
    const val CAR_PASS_DETECTION = true
    const val CAR_PASS_MAX_APPROACH_M = 300.0
    const val CAR_PASS_DEPART_M = 50.0
    const val CAR_PASS_HOLD_SEC = 5
    /** 方位精度の上限 [°]（移動のプリセットの値） */
    const val CAR_MAX_BEARING_ACC_DEG = 20f

    // ---- 移動のプリセット「歩行」（歩きの記録の調べで決めた値）。値は決まっていて変えられない ----

    /**
     * 位置から求める向きの距離 [m]（曲がり角を一番にし、建物の多い所の揺れに余裕を見て 3 m ではなく 4 m）。
     * 自動車は TRACK_HEADING_DISTANCE_M（8 m）
     */
    const val WALK_TRACK_DISTANCE_M = 4
    /** 方位を止める / 戻す速度 [km/h]（歩く速さ 4〜6 km/h より下に戻す速度を置く） */
    const val WALK_HOLD_ENTER_KMH = 1
    const val WALK_HOLD_EXIT_KMH = 3
    /** 方位精度の上限 [°]（歩くと方位精度が実際より悪く出るので、自動車より大きい） */
    const val WALK_MAX_BEARING_ACC_DEG = 30f
    /** 到着半径 [m]（30 m では近づく 15〜20 秒前に到達になる） */
    const val WALK_ARRIVAL_RADIUS_M = 15.0
    /** 真横通過: ON / OFF、判定を始める速さ [km/h]、WP までの距離の上限 [m]、離れたとみなす距離 [m] */
    const val WALK_SIDE_PASS = true
    const val WALK_SIDE_PASS_MIN_SPEED_KMH = 2
    const val WALK_SIDE_PASS_MAX_M = 50.0
    const val WALK_SIDE_PASS_DEPART_M = 5.0
    /** 通過判定: ON / OFF、最接近距離の上限 [m]、離れたとみなす距離 [m]、離れた状態が続く時間 [秒] */
    const val WALK_PASS_DETECTION = true
    const val WALK_PASS_MAX_APPROACH_M = 50.0
    const val WALK_PASS_DEPART_M = 10.0
    const val WALK_PASS_HOLD_SEC = 3
    /** GS の平均 [秒]・ETA の平均速度 [秒] */
    const val WALK_GS_AVERAGE_SEC = 5
    const val WALK_ETA_AVERAGE_SEC = 60

    // ---- 航空機の初期値（PresetValues.AIR。空を飛ぶ・地上を走る前提）----
    /** 到着半径 [m]（選べる値のいちばん大きい値） */
    const val AIR_ARRIVAL_RADIUS_M = 1000.0
    /** 真横通過: WP までの距離の上限 [m]・離れたとみなす距離 [m]・判定を始める速さ [km/h]（地上を走る速さより上） */
    const val AIR_SIDE_PASS_MAX_M = 500.0
    const val AIR_SIDE_PASS_DEPART_M = 50.0
    const val AIR_SIDE_PASS_MIN_SPEED_KMH = 30
    /** 通過判定: 最接近距離の上限 [m]・離れたとみなす距離 [m]・続く時間 [秒] */
    const val AIR_PASS_MAX_APPROACH_M = 2000.0
    const val AIR_PASS_DEPART_M = 200.0
    const val AIR_PASS_HOLD_SEC = 3
    /** 方位を止める / 戻す速度 [km/h]（地上を走る（タキシング）速さに合わせる） */
    const val AIR_HOLD_ENTER_KMH = 8
    const val AIR_HOLD_EXIT_KMH = 12
    /** ETA の平均速度を測る時間 [秒]・進み具合の係数（まっすぐ飛ぶので 1.0） */
    const val AIR_ETA_AVERAGE_SEC = 30
    const val AIR_ETA_FACTOR = 1.0
    /** 予測の線の秒数 [秒]（線は OFF） */
    const val AIR_PREDICT_AHEAD_SEC = 60
    /** 軌跡の点の間隔 [m] */
    const val AIR_TRACK_STEP_M = 20
    /** 縮尺: 起動時 R1 2.5 km・自動縮尺の詳細の下限 R1 250 m・広域の上限 R1 100 km（いちばん広域の段） */
    const val AIR_INITIAL_RANGE_KM = 5.0
    const val AIR_AUTO_MIN_RANGE_KM = 0.5
    const val AIR_AUTO_MAX_RANGE_KM = 200.0
    /** 自動縮尺: 詳細に切り替える待機時間 [秒]・WP を過ぎてから縮尺を保つ時間 [秒] */
    const val AIR_AUTO_RANGE_ZOOM_IN_DELAY_SEC = 10
    const val AIR_AUTO_HOLD_AFTER_WP_SEC = 20

    // ---- 地図の描画（HudMetrics の既定値。dp） ----

    const val HUD_TICK_MINOR_DP = 8f
    const val HUD_TICK_MAJOR_DP = 16f
    /** 目盛りから方位の文字まで */
    const val HUD_LABEL_GAP_DP = 12f
    /** 矢印と AUTO の判定の枠（HudSceneBuilder.avoidFrame）の縁から、画面外の矢印・WP の印を置く所まで */
    const val HUD_EDGE_INSET_DP = 22f
    /** 矢印から、その文字まで（自機側） */
    const val HUD_ARROW_TEXT_GAP_DP = 34f
    /**
     * ARC の自機の位置（回避枠の下端 = WP ボタン列の上端から。LIVE・REPLAY とも）: 標準 / 高め / さらに高め（60dp ずつ）。
     * 上部の方位マーカーに自機の記号がかかるなら、かからない一番高い位置にする（HudSceneBuilder.projection）
     */
    const val HUD_ARC_ORIGIN_DP = 24f
    const val HUD_ARC_ORIGIN_HIGH_DP = 84f
    const val HUD_ARC_ORIGIN_HIGHER_DP = 144f

    /**
     * GPS 方位の保持に入る / 解く速度の既定 [km/h]（設定画面では km/h の整数で選ぶ）。
     * 止める / 戻す速度を記録で調べて決めた値
     */
    const val HOLD_ENTER_SPEED_DEFAULT_KMH = 4
    const val HOLD_EXIT_SPEED_DEFAULT_KMH = 6

    /** 保持を解く速度は、保持に入る速度よりこれ以上大きい [km/h]（差が 1 km/h だと保持と GPS の行き来が増えるため） */
    const val HOLD_SPEED_MIN_GAP_KMH = 2
    /** North Up: 縮尺の距離環と画面の端・回避枠の上下の間の余白（方位サークルはその1つ外側の距離環で、画面からはみ出してよい） */
    const val HUD_NORTH_UP_EDGE_MARGIN_DP = 8f
    /** 方位マーカー（三角）の大きさ */
    const val HUD_POINTER_DP = 14f
    /** 文字の1行の高さの目安（HUD_TEXT_METRICS_SP の文字で。大きい文字はその比で伸ばす） */
    const val HUD_ARROW_LABEL_LINE_DP = 16f
    /** 文字の1文字の幅の目安（等幅、HUD_TEXT_METRICS_SP の文字で。全角は2文字分） */
    const val HUD_LABEL_CHAR_WIDTH_DP = 7f
    /** 上の2つ（1行の高さ・1文字の幅）を測った文字の大きさ [sp] */
    const val HUD_TEXT_METRICS_SP = 11f
    /** AUTO 縮尺: 矢印の枠から、さらにこれだけ内側に収める */
    const val HUD_FIT_MARGIN_DP = 16f
    /** 自機の記号の大きさの目安（半幅・半高） */
    const val HUD_OWN_SHIP_CLEAR_DP = 16f
    /** WP の印の中心から、いちばん近い行（名前）の中心まで（WP の文字の大きさに合わせる） */
    const val HUD_WP_NAME_OFFSET_DP = 20f
    /** 方位目盛りの文字の大きさの目安（半幅・半高） */
    const val HUD_COMPASS_LABEL_HALF_DP = 10f

    // ---- 文字の重なりの避け方（§6.1） ----

    /** 矢印の文字をずらして探す最大の行数 */
    const val ARROW_TEXT_MAX_SHIFT_LINES = 3

    // ---- 標高プロファイル（§6.6） ----

    /** 縦軸の最小の幅 [m] */
    const val PROFILE_MIN_SPAN_M = 50.0

    /** 表示サイズ 小 / 中 / 大 の高さ [dp] */
    const val PROFILE_HEIGHT_SMALL_DP = 56f
    const val PROFILE_HEIGHT_MEDIUM_DP = 88f
    const val PROFILE_HEIGHT_LARGE_DP = 128f

    /** グラフの余白（左は縦軸の数字の分）[dp] */
    const val PROFILE_MARGIN_LEFT_DP = 40f
    const val PROFILE_MARGIN_RIGHT_DP = 14f
    const val PROFILE_MARGIN_TOP_DP = 10f
    const val PROFILE_MARGIN_BOTTOM_DP = 8f

    // ---- 軌跡（§6.7・§6.8） ----

    /**
     * REPLAY のトラック全体: この間隔未満の点を間引く [m]。移動のプリセットの値（軌跡の点の間隔）で、
     * これは自動車の初期値。LIVE の軌跡はその半分（自動車 5 m = LIVE_TRAIL_MIN_STEP_M）
     */
    const val TRACK_DECIMATE_M = 10.0

    /** 歩行の軌跡の点の間隔 [m]（角や細い道の形が見える細かさ。LIVE の軌跡はその半分の 1.5 m） */
    const val WALK_TRACK_STEP_M = 3

    /**
     * 軌跡のなめらかさ（移動のプリセットの値。歩きの記録の調べで決めた）: 前後の点の位置を、歩いた距離（速さの積分）の
     * ガウスの重み（σ [m]）で平均する。選べる値 [m]（0 = なし）と歩行の初期値。自動車はなし。画面に描く線だけに使う
     */
    val TRACK_SMOOTH_CHOICES_M = listOf(0, 2, 3, 4)
    const val WALK_TRACK_SMOOTH_M = 3

    /** 軌跡のなめらかさ: 前後 σ のこの倍まで（歩いた距離）の点を使う（走った跡は、その距離だけ遅れて決まる） */
    const val TRACK_SMOOTH_WINDOW_SIGMA = 3.0

    /** 軌跡のなめらかさ: 水平精度がこれを超える点は平均に使わない [m]（その点自身の位置は、前後の点から作る） */
    const val TRACK_SMOOTH_MAX_ACC_M = 15.0

    // ---- 予測の線（試験の表示。見た目だけで、HDG・地図の向き・到達の判定・GS・ETA には使わない） ----

    /** 予測の線: 点の間隔 [秒]（0.5 秒ごとの点を結ぶ折れ線。向きは間の真ん中の時刻の向き） */
    const val PREDICT_STEP_SEC = 0.5

    /**
     * 予測の線: 反応の速さ（5 段。1 = 落ち着き重視 〜 5 = 反応重視）ごとのカルマンの q（白色の加速度の強さ [m²/s³]）。
     * まん中（3）が調べの 0.5。段の間はおよそ 2 倍ずつ（5 の 2 は、調べで自動車に使った値）
     */
    val PREDICT_RESPONSE_Q = listOf(0.1, 0.2, 0.5, 1.0, 2.0)
    const val PREDICT_RESPONSE_DEFAULT = 3

    /** 予測の線: 曲がり方をならす時間 [秒]（1 秒ごとの向きの変わり方の一次遅れの時定数）。1〜10 秒・1 秒刻み、初期値 4 秒 */
    const val PREDICT_TURN_SMOOTH_MIN_SEC = 1
    const val PREDICT_TURN_SMOOTH_MAX_SEC = 10
    const val PREDICT_TURN_SMOOTH_DEFAULT_SEC = 4

    /** 予測の線: 曲がりが弱まる時間 [秒]（予測の中で、曲がり方が 0 に近づく時定数）。選べる値と初期値 2 秒 */
    val PREDICT_TURN_DECAY_CHOICES_SEC = listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)
    const val PREDICT_TURN_DECAY_DEFAULT_SEC = 2.0

    /**
     * 予測の線: 予測する秒数 [秒]（線の先端が何秒後の向きか。保存のキーは predictLengthSec）。
     * 5〜60 秒・5 秒刻み。初期値は自動車 30 秒・歩行 10 秒。線の長さは画面の上で決まった長さ（PredictLine.reachM）
     */
    const val PREDICT_AHEAD_MIN_SEC = 5
    const val PREDICT_AHEAD_MAX_SEC = 60
    const val PREDICT_AHEAD_STEP_SEC = 5
    const val CAR_PREDICT_AHEAD_SEC = 30
    const val WALK_PREDICT_AHEAD_SEC = 10

    /** 予測の線: 何秒先かの目印の点の間隔 [秒]。線の長さが PREDICT_MARK_SWITCH_SEC 以下なら 5 秒ごと、それより長いと 10 秒ごと */
    const val PREDICT_MARK_SHORT_SEC = 5
    const val PREDICT_MARK_LONG_SEC = 10
    const val PREDICT_MARK_SWITCH_SEC = 20

    /** 予測の線: 曲がり方の上限 [°/秒]（プリセットの元が歩行なら歩行の値、ほかは自動車の値） */
    const val WALK_PREDICT_MAX_TURN_DEG_S = 30.0
    const val CAR_PREDICT_MAX_TURN_DEG_S = 15.0

    /** 予測の線: 推定した速さがこれ未満なら描かない（止まっている）[m/s] */
    const val PREDICT_MIN_SPEED_MPS = 0.5

    /** 予測の線: 推定した速度の向きを変えるのは、推定した速さがこれ以上のときだけ [m/s]（GPS の速さも TRACK_HEADING_MIN_KMH 以上） */
    const val PREDICT_HEADING_MIN_SPEED_MPS = 0.3

    /** 予測の線のカルマン: GPS の速度（速さと方位）を測りに入れるのは、方位精度がこれ以内 [°] で、速さが PREDICT_VEL_MIN_SPEED_MPS 以上の点だけ */
    const val PREDICT_VEL_MAX_BEARING_ACC_DEG = 15.0
    const val PREDICT_VEL_MIN_SPEED_MPS = 0.5

    /** 予測の線のカルマン: 位置の測りの標準偏差は max(水平精度, これ) [m]（水平精度がない点は PREDICT_POS_NO_ACC_M） */
    const val PREDICT_POS_MIN_SIGMA_M = 2.0
    const val PREDICT_POS_NO_ACC_M = 5.0

    /** 予測の線のカルマン: 速度の測りの標準偏差は max(これ, 速さ × 方位精度[rad]) [m/s] */
    const val PREDICT_VEL_MIN_SIGMA_MPS = 0.3

    /** 予測の線のカルマン: 始めの速度の分散 [(m/s)²] */
    const val PREDICT_INIT_VEL_VAR = 4.0

    /** 予測の線のカルマン: 跳んだ点を割り引く。マハラノビスの距離² がこれの 2 乗を超える位置の測りは、分散を (d²/これ²) 倍にする */
    const val PREDICT_GATE = 3.0

    /** 予測の線: 点の間がこれを超えたら（または時刻が戻ったら）推定をやり直す [秒]。曲がり方も 0 から */
    const val PREDICT_GAP_SEC = 10.0

    /** 予測の線: 曲がり方の変わり方を足すのは、点の間がこれ以下のときだけ [秒] */
    const val PREDICT_TURN_MAX_DT_SEC = 2.0

    /** 予測の線の太さと、目印の点の半径 [dp] */
    const val PREDICT_LINE_DP = 2f
    const val PREDICT_MARK_DP = 3f

    /**
     * 予測の線: 線は、先端が環（PredictLine.reachM）に届くように形を大きさだけ合わせる。曲がりが大きく先端が自機の近くに戻る形
     * （ぐるっと回る）では、合わせる倍率を「線の道のりで環の半径のこの倍」までにする（線が画面の外へ伸びすぎないように。そのときは環に届かない）
     */
    const val PREDICT_MAX_PATH_TO_REACH = 2.0

    /**
     * 予測の線を届かせる距離環: ARC は自機から数えて 4 つ目の距離環（R4 = 距離環の間隔 × 4 = 縮尺の 2 倍）。
     * North Up は 3 つ目（R3 = 縮尺の 1.5 倍。方位サークル）
     */
    const val PREDICT_REACH_RING = 4
    const val PREDICT_REACH_RING_NORTH_UP = 3

    // ---- 予測の距離環（見た目だけで、HDG・GS・ETA・AUTO 縮尺・到達の判定には使わない） ----

    /** 予測の距離環: 本数（枠の数） */
    const val PREDICT_RING_SLOTS = 10

    /**
     * 予測の距離環: 何分後かの選べる値 [分]（1〜600 分。短い所を細かく: 1〜10 は 1 分、30 までは 5 分、60 までは 10 分、180 までは 30 分、
     * そこから 600 までは 60 分刻み）。範囲の外・選べない値を読んだら、そのプリセットの初期値
     */
    val PREDICT_RING_MIN_CHOICES: List<Int> = (1..10).toList() + listOf(15, 20, 25, 30, 40, 50, 60, 90, 120, 150, 180) + (240..600 step 60)

    /**
     * 予測の距離環の初期値: 自動車 30・60・120 分（ON）、240・480 分（OFF）。歩行 5・10・15 分（ON）、20・30 分（OFF）。
     * 6〜10 本目（どれも OFF）: 自動車 5・10・15・90・180 分、歩行 1・2・3・40・60 分
     * （1〜5 本目の間と外を埋める値。10 本を並べると 自動車 5〜480 分・歩行 1〜60 分）
     */
    val CAR_PREDICT_RING_MIN = listOf(30, 60, 120, 240, 480, 5, 10, 15, 90, 180)
    val WALK_PREDICT_RING_MIN = listOf(5, 10, 15, 20, 30, 1, 2, 3, 40, 60)
    val AIR_PREDICT_RING_MIN = listOf(5, 10, 20, 30, 60, 1, 2, 3, 15, 40)
    val PREDICT_RING_DEFAULT_ON = listOf(true, true, true) + List(PREDICT_RING_SLOTS - 3) { false }

    /** 予測の距離環の線の太さ [dp] と破線（線・すき間 [dp]）。WP の破線（6 / 5dp）・次の WP への長い破線（18 / 12dp）とは違う、短い線と長いすき間 */
    const val PREDICT_RING_LINE_DP = 1.5f
    const val PREDICT_RING_DASH_ON_DP = 3f
    const val PREDICT_RING_DASH_OFF_DP = 7f

    /** 予測の距離環の文字の大きさ [%]（プリセットの値。距離環の数字の大きさに掛ける）: 初期値と選べる値（80〜150 の 10 刻み） */
    const val PREDICT_TEXT_DEFAULT_PCT = 100
    val PREDICT_TEXT_CHOICES_PCT: List<Int> = (80..150 step 10).toList()

    /** 距離環に分: 分の上限（これより長くても「999 min」） */
    const val PREDICT_RANGE_MIN_MAX = 999

    /** 予測の距離環の文字と環のすき間 [dp]（文字は環のいちばん上の点の右上に置く。HudSceneBuilder.predictRings） */
    const val PREDICT_RING_LABEL_GAP_DP = 3f

    /**
     * 画面に 1 本残す環: 何分後かの切りのいい値 [分]。半径（速さ × 時間 × 進み具合の係数）が画面の端の手前
     * （ARC は基準の距離環、North Up は自機から地図の枠の左右の縁まで）に収まる、いちばん長い値を選ぶ。1 分でも収まらなければ描かない
     */
    val PREDICT_KEEP_RING_MIN = listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 300, 360, 480, 600)

    /**
     * 画面に 1 本残す環の切り替わりの幅（ヒステリシス）: 今の値が収まらなくなったらすぐ短い値にするが、長い値にするのは、
     * 長い値の半径が端の手前の (1 − この割合) 以内に収まる状態が PREDICT_KEEP_RING_UP_HOLD_SEC 秒続いたときだけ
     * （速さの揺れで値が行ったり来たりしないように。10%・10 秒。車の記録で、幅も待ちもない形の 4.6〜8.1 回/分 が 2.1〜3.7 回/分になる（PredictSampleTest.keepRingSwitches）。
     * 選んだ値は、いちばん長く収まる値より平均 0.2〜0.4 段短い）
     */
    const val PREDICT_KEEP_RING_UP_MARGIN = 0.10
    const val PREDICT_KEEP_RING_UP_HOLD_SEC = 10

    /** 画面に 1 本残す環の見た目: シアンの点線（丸い点。太さ 2dp・点の間 5dp）。設定した環の短い破線（3 / 7dp）と分かれる */
    const val PREDICT_KEEP_RING_LINE_DP = 2f
    const val PREDICT_KEEP_RING_DOT_GAP_DP = 5f

    /**
     * WP の環の見た目: WP の色（マゼンタ）の細い破線（太さ 1dp。線 5・すき間 4 [dp]）。
     * 自機中心・WP 中心・中点中心とも同じ
     */
    const val WP_RING_LINE_DP = 1f
    val WP_RING_DASH_DP = floatArrayOf(5f, 4f)

    /**
     * 地図の WP どうしをつなぐ線（まだ到達していない WP の間。色はマゼンタ HudColors.WpMap）: 太さ [dp] と、細かい破線の 線 / すき間 [dp]
     * （20261214-D01。前は細い線（LINE_THIN_DP）の実線）。自機から次の WP への長い破線（ACTIVE_DASH）・無効 WP の破線（DASH）と見分けられる細かさ。
     * 20261214-D02 から線 2・すき間 4（D01 は 3 / 2）
     */
    const val WP_LINE_DP = 1f
    const val WP_LINE_DASH_ON_DP = 2f
    const val WP_LINE_DASH_OFF_DP = 4f

    // ---- 高度の表示（AltTape・AltTapeBuilder）----

    /** テープ全体の幅の選べる値 [m]（自動の最小の幅・自動で選ぶ幅） */
    val ALT_TAPE_SPAN_CHOICES_M = listOf(20, 50, 100, 200, 500, 1000, 2000, 5000)

    /**
     * 手動の幅の選べる値 [m]（20261215-D01 から いちばん小さい値は 10 m。自動の幅の選べる値に 10 m を足したもの）。
     * 前の保存・設定ファイルに 10 m より小さい値があれば、読むときに 10 m にする
     */
    val ALT_TAPE_MANUAL_SPAN_CHOICES_M = listOf(10) + ALT_TAPE_SPAN_CHOICES_M

    /** 自動車の初期値: 最小の幅 50 m・自動の秒数 30 秒・手動の幅 100 m・V/S の振れ幅 2 m/s */
    const val CAR_ALT_TAPE_MIN_SPAN_M = 50
    const val CAR_ALT_TAPE_AUTO_SEC = 30
    const val CAR_ALT_TAPE_SPAN_M = 100
    const val CAR_ALT_TAPE_VS_FULL_MPS = 2.0

    /** 歩行の初期値: 最小の幅 20 m・自動の秒数 60 秒・手動の幅 50 m・V/S の振れ幅 0.5 m/s */
    const val WALK_ALT_TAPE_MIN_SPAN_M = 20
    const val WALK_ALT_TAPE_AUTO_SEC = 60
    const val WALK_ALT_TAPE_SPAN_M = 50
    const val WALK_ALT_TAPE_VS_FULL_MPS = 0.5

    /** 航空機の高度の表示の初期値 */
    const val AIR_ALT_TAPE_MIN_SPAN_M = 200
    const val AIR_ALT_TAPE_AUTO_SEC = 30
    const val AIR_ALT_TAPE_SPAN_M = 1000
    const val AIR_ALT_TAPE_VS_FULL_MPS = 10.0
    const val AIR_ALT_TAPE_WARN_M = 150

    /** 矢印の秒数の初期値 [秒]・警告の高さの初期値 [m]（どのプリセットも） */
    const val ALT_TAPE_ARROW_SEC = 10
    const val ALT_TAPE_WARN_M = 30

    /** V/S の振れ幅の選べる値 [m/s]（0.2〜20） */
    val ALT_TAPE_VS_FULL_CHOICES_MPS = listOf(0.2, 0.3, 0.5, 1.0, 2.0, 3.0, 5.0, 10.0, 15.0, 20.0)

    /** 警告の高さの選べる値 [m]（10〜500） */
    val ALT_TAPE_WARN_CHOICES_M = listOf(10, 20, 30, 50, 100, 150, 200, 300, 500)

    /** 目盛りの自動: 幅を小さくするのは、小さい幅で足りる状態がこの秒数続いたときだけ（大きくするのはすぐ） */
    const val ALT_TAPE_SHRINK_HOLD_SEC = 10

    /**
     * テープの寸法 [dp]（画面の右端に置く）: 幅・画面の右端とのすき間・上下のすき間・
     * V/S のバー（テープのすぐ左）の幅とテープとのすき間・目盛りのラベルとテープのすき間（ラベルはテープの左に右寄せ）
     */
    const val ALT_TAPE_WIDTH_DP = 15f
    const val ALT_TAPE_EDGE_GAP_DP = 3f
    const val ALT_TAPE_END_GAP_DP = 6f
    const val ALT_TAPE_VS_BAR_DP = 4f
    const val ALT_TAPE_VS_BAR_GAP_DP = 2f
    const val ALT_TAPE_LABEL_GAP_DP = 2f

    /**
     * 次の WP の文字（分・距離・名前・方位）と高度の印（「80 AGL ▶」など）のすき間 [dp]（20261214-D02）。次の WP の文字は、印がある高さの範囲を
     * このすき間をあけて避けて置く。印の幅の目安は 1 文字の幅の目安（HUD_LABEL_CHAR_WIDTH_DP。等幅の文字なので三角も 1 文字）
     */
    const val ALT_MARK_TEXT_GAP_DP = 2f

    /** 細かい目盛りの線の長さ [dp]（テープの左の縁から右へ） */
    const val ALT_TAPE_TICK_FINE_DP = 3f

    /** 主な目盛りの線の太さ [dp]（20261215-D01 から テープの幅いっぱいに引く。前は 9dp の長さで細い線） */
    const val ALT_TAPE_TICK_MAJOR_LINE_DP = 2f

    /** 間の目盛りの線の長さ（テープの幅に対する割合。20261215-D01。前は 6dp） */
    const val ALT_TAPE_TICK_MID_RATIO = 0.6f

    /**
     * 目盛りの数字とテープの上下の端の余裕 [dp] の下限（20261215-D01）: いちばん上の数字の上・いちばん下の数字の下に、細かい目盛り 1 つ分
     * （主な目盛りの間隔 ÷ 10）の余裕を取る。それがこれより小さいときはこの値
     */
    const val ALT_TAPE_LABEL_END_MIN_DP = 2f

    /**
     * 細かい目盛りの分け方（主な目盛りの間隔をいくつに分けるか）: 詰まっていなければ最初の値（10 等分）、
     * 線の間隔が ALT_TAPE_FINE_MIN_GAP_DP より詰まるなら次の値（2 = 間の目盛りだけ）、それも詰まるなら 1（細かい線なし）。core の AltTapeBuilder.tickPlan
     */
    val ALT_TAPE_FINE_DIVS = listOf(10, 2, 1)
    const val ALT_TAPE_FINE_MIN_GAP_DP = 4f

    /**
     * 間の数字（主な目盛りの間隔の半分の所。40 と 30 の間の 35）: 主な数字に対する大きさ・不透明度。
     * 隣の数字と ALT_TAPE_LABEL_MIN_GAP_DP 以上離れないとき（と細かい線を減らすとき）は出さない
     */
    const val ALT_TAPE_MID_LABEL_SCALE = 0.8f
    const val ALT_TAPE_MID_LABEL_ALPHA = 0.7f
    const val ALT_TAPE_LABEL_MIN_GAP_DP = 2f

    /** 文字の大きさ [sp]: 目盛りのラベル・中央の枠の高度・印（「80 AGL ▶」など）。ラベルと印は設定の % を掛ける（中央の枠には掛けない） */
    const val ALT_TAPE_LABEL_SP = 12f
    const val ALT_TAPE_VALUE_SP = 16f
    const val ALT_TAPE_MARK_SP = 12f

    /**
     * 中央の枠: 幅 [dp]（テープの右の縁から左へ。「-999」「12345」が入る幅。テープより左は地図の上に張り出す）・上下の余白 [dp]・
     * 文字と枠の右の縁のすき間 [dp]
     */
    const val ALT_TAPE_BOX_WIDTH_DP = 60f
    const val ALT_TAPE_BOX_PAD_DP = 3f
    const val ALT_TAPE_BOX_TEXT_PAD_DP = 4f

    /** 目盛りのラベル・印の文字の大きさ [%]（共通の値。選べる値は予測の距離環の文字の大きさと同じ）: 初期値 */
    const val ALT_LABEL_DEFAULT_PCT = 130
    const val ALT_MARK_DEFAULT_PCT = 100

    /**
     * 矢印: テープの左の縁から左への位置 [dp]（矢印の中心。テープの外で、V/S のバーの左）・矢じりの大きさ [dp]。
     * これより短い矢印は描かない [dp]
     */
    const val ALT_TAPE_ARROW_X_DP = 11f
    const val ALT_TAPE_ARROW_HEAD_DP = 5f
    const val ALT_TAPE_ARROW_MIN_DP = 4f

    /** WP の標高の印（マゼンタの三角）の大きさ [dp]（テープの幅に収める） */
    const val ALT_TAPE_WP_MARK_DP = 6f

    /** 地表面・海面の境目の線の太さ [dp]（地表面は茶色の半透明の塗り。HudColors.AltGroundFill） */
    const val ALT_TAPE_EDGE_LINE_DP = 2f

    /** LIVE の軌跡: 前の点からこれ以上動いたら点を足す [m] */
    const val LIVE_TRAIL_MIN_STEP_M = 5.0

    /** LIVE の軌跡: 点の上限（超えたら古い方から捨てる） */
    const val LIVE_TRAIL_MAX_POINTS = 5_000

    /** 背景地図（§8）の線の太さ [dp]: 海岸線 / 県境 / 市区町村境 / 河川 / 湖沼などの輪郭 / 道路 / 鉄道 / フェリー */
    const val BASEMAP_COAST_LINE_DP = 1.2f
    const val BASEMAP_PREF_LINE_DP = 2f
    const val BASEMAP_MUNI_LINE_DP = 0.8f
    const val BASEMAP_RIVER_LINE_DP = 1f
    const val BASEMAP_AREA_LINE_DP = 0.8f
    /** 道路の線の太さ: 国道（と、種類の分からない道路）。高速道路は太く、県道は細く（色は同じ茶。だいたい 2 倍ずつの差） */
    const val BASEMAP_ROAD_LINE_DP = 1.5f
    const val BASEMAP_MOTORWAY_LINE_DP = 3f
    const val BASEMAP_OTHER_MOTORWAY_LINE_DP = 1.5f
    const val BASEMAP_PREF_ROAD_LINE_DP = 0.7f
    const val BASEMAP_RAIL_LINE_DP = 1f
    /** 新幹線の線の太さ [dp]（在来線 1.0 より少し太く。仮の値） */
    const val BASEMAP_SHINKANSEN_LINE_DP = 1.6f
    const val BASEMAP_FERRY_LINE_DP = 1f

    /** 背景地図の線の種類: 点線（県境）・細かい点線（市区町村境）・破線（鉄道）・長い破線（フェリー）の 線 / すき間 [dp] */
    const val BASEMAP_PREF_DASH_ON_DP = 2f
    const val BASEMAP_PREF_DASH_OFF_DP = 4f
    const val BASEMAP_FINE_DOT_ON_DP = 1f
    const val BASEMAP_FINE_DOT_OFF_DP = 2f
    const val BASEMAP_DASH_ON_DP = 5f
    const val BASEMAP_DASH_OFF_DP = 3f
    const val BASEMAP_LONG_DASH_ON_DP = 8f
    const val BASEMAP_LONG_DASH_OFF_DP = 5f

    /**
     * 背景地図の空港の記号の大きさ（翼の端から端まで。機首から尾までもほぼ同じ）[dp]。画面上の大きさは縮尺・線の太さの段によらず同じ。
     * 民間（大）は塗りつぶしで 17dp、軍用（大）は白抜きで 16dp（仮）
     */
    const val BASEMAP_AIRPORT_CIVIL_LARGE_MARK_DP = 17f
    const val BASEMAP_AIRPORT_MIL_LARGE_MARK_DP = 16f

    /** 小さい空港（いちばん長い滑走路が 2,000 m 未満）の飛行機の記号の大きさ [dp]。民間・軍用とも（仮） */
    const val BASEMAP_AIRPORT_SMALL_MARK_DP = 11f

    /**
     * 民間（大）の空港の記号のまわりの丸い輪: 半径と線の太さ [dp]（仮。半径は記号の大きさに合わせる）。外側に黒のふち（BASEMAP_AIRPORT_OUTLINE_DP）
     */
    const val BASEMAP_AIRPORT_RING_RADIUS_DP = 12f
    const val BASEMAP_AIRPORT_RING_LINE_DP = 1.2f

    /** 軍用の空港の白抜きの飛行機の輪郭の線の太さ [dp]（仮）。内側は背景の黒で塗り、外側に黒のふち。形は胴体・翼を太くした飛行機（HudDraw） */
    const val BASEMAP_AIRPORT_HOLLOW_LINE_DP = 1f

    /**
     * 滑走路（仮）: 線の太さは実際の幅（OurAirports の width_ft）を今の縮尺で直した太さ。ただし BASEMAP_RUNWAY_MIN_DP より細くしない
     * （広域では細い実線になる。幅が分からない滑走路もこの太さ）。両端の先に、画面上の長さ BASEMAP_RUNWAY_EXT_DP の破線の延長線
     * （太さ BASEMAP_RUNWAY_EXT_LINE_DP、BASEMAP_RUNWAY_EXT_DASH_DP 描いて同じだけ空ける）を描く（どの縮尺でも滑走路の向きが分かるように）
     */
    const val BASEMAP_RUNWAY_MIN_DP = 1.5f
    const val BASEMAP_RUNWAY_EXT_DP = 40f
    const val BASEMAP_RUNWAY_EXT_LINE_DP = 1.5f
    const val BASEMAP_RUNWAY_EXT_DASH_DP = 3f

    /**
     * 設定画面（仮）: 初期値のボタンの塗りの明るさ（テーマの色に掛ける。選んだボタンより控えめに）
     */
    const val SETTINGS_DEFAULT_FILL_FACTOR = 0.6f

    /** 空港の ICAO の略号の文字の大きさ [sp]。画面上の大きさは縮尺によらず同じ（仮） */
    const val BASEMAP_AIRPORT_CODE_SP = 10f

    /** 空港の記号の黒のふちの幅（記号の外側）[dp]。背景の線の上でも形が分かるように（仮） */
    const val BASEMAP_AIRPORT_OUTLINE_DP = 1.5f

    /**
     * 山頂の三角の記号の幅（底辺。高さは正三角形の高さ）[dp]。山頂（高）・（中）・（低）。縮尺・線の太さの段によらず同じ（仮）
     */
    const val BASEMAP_PEAK_HIGH_MARK_DP = 12f
    const val BASEMAP_PEAK_MID_MARK_DP = 10f
    const val BASEMAP_PEAK_LOW_MARK_DP = 8f

    /** 山頂の三角の記号の黒のふちの幅（記号の外側）[dp]（仮） */
    const val BASEMAP_PEAK_OUTLINE_DP = 1f

    /** 目印になる山の、山頂（高）と山頂（中）の境の標高 [m]: これ以上が高、未満が中（仮） */
    const val BASEMAP_PEAK_HIGH_M = 1500

    /**
     * 背景地図の線の明るさ（設定。地図全体で 1〜6。1 がいちばん暗い）ごとに、線の色の RGB に掛ける数（1 を超えた分は 255 で止まる）。
     * 段 4 = 1.0 が今の色（初期値）。項目どうしの比率は変わらない（仮の値）
     */
    val BASEMAP_BRIGHTNESS_FACTORS = listOf(0.4f, 0.6f, 0.8f, 1f, 1.3f, 1.6f)

    /**
     * 距離環の明るさ [%] の初期値（選べる値は PCT_CHOICES）。
     * 下の 2 つは、前の保存の段（ringBrightnessLevel・ringLineBrightnessLevel）を % に読み替えるときに掛ける数
     */
    const val RING_BRIGHTNESS_DEFAULT_PCT = 80
    val RING_BRIGHTNESS_D01_FACTORS = listOf(0.4f, 0.6f, 0.8f, 1f, 1.3f, 1.6f)
    val RING_BRIGHTNESS_D02_FACTORS = listOf(0.2f, 0.3f, 0.4f, 0.6f, 0.8f, 1f)

    /**
     * 背景地図の線の太さ（設定。地図全体で 1〜6。1 がいちばん細い）ごとに、全部の線の太さに掛ける数。
     * 段 4 = 1.0 が今の太さ（初期値）。項目どうしの比率は変わらない（仮の値。点線の長さは変えない）
     */
    val BASEMAP_WIDTH_FACTORS = listOf(0.4f, 0.6f, 0.8f, 1f, 1.4f, 1.8f)

    /** 背景地図: 幅のある川を、R1 がこれ以上では川の中心の線 1 本で、未満では川の面の輪郭（両岸）で描く [m] */
    const val BASEMAP_WIDE_RIVER_R1_M = 10_000.0

    /** 背景地図: 画面の上で、前に残した点からこれより近い点は飛ばす [px]（広域で点の数を減らす） */
    const val BASEMAP_MIN_STEP_PX = 1f

    /** 背景地図: 描画の枠の外もこれだけ含めて線を選ぶ [px]（枠の縁で線が途切れて見えないように） */
    const val BASEMAP_MARGIN_PX = 8f

    /** 線の太さ [dp]: トラック全体 / 再生済み / LIVE の軌跡 */
    const val TRACK_LINE_DP = 1f
    const val TRACK_DONE_LINE_DP = 2f
    const val LIVE_TRAIL_LINE_DP = 1.5f

    // ---- 画面の配置（§6.1・§6.4・§6.7。dp） ----

    /**
     * 右の操作列（− / 縮尺 / ＋。右下の WP ボタン列のすぐ上）: 幅、ボタンの大きさ、ボタンの間隔、上下の余白
     */
    const val SIDE_COLUMN_WIDTH_DP = 60f
    const val SIDE_BUTTON_DP = 52f
    const val SIDE_BUTTON_GAP_DP = 6f
    const val SIDE_COLUMN_PADDING_V_DP = 6f

    /**
     * 右の操作列のボタンの地: 地の色（黒）の不透明度 = ボタンの不透明度 × これ。
     * 地図の線を少し沈めて、ボタンの文字を読みやすくする（裏はまだ透けて見える）
     */
    const val SIDE_BUTTON_BG_ALPHA = 0.45f

    /**
     * 左の列（軌跡の操作。数値の欄の下。LIVE は ⇄ だけ、REPLAY は WP ボタン列の上まで）:
     * 幅は右の操作列と同じ（SIDE_COLUMN_WIDTH_DP）。ナビゲーションバー（tappableElement）と切り欠き（displayCutout）の
     * 左の大きい方からこれだけ内側に置く（「戻る」ジェスチャーの範囲は使わない）、
     * 倍速の ＋ / − の高さ、⇄・FILE の高さ、縦のスライダーの線の太さ・つまみの直径
     */
    const val REPLAY_COLUMN_EDGE_MARGIN_DP = 8f
    const val REPLAY_SPEED_BUTTON_HEIGHT_DP = 44f
    const val TRACK_BUTTON_HEIGHT_DP = 40f
    const val REPLAY_SEEK_TRACK_DP = 8f
    const val REPLAY_SEEK_THUMB_DP = 26f

    /**
     * 左の列のスライダーで「戻る」ジェスチャーを止める範囲の上限 [dp]（systemGestureExclusion）。Android が受け付けるのは
     * 片側の縦 200dp まで（超えた分は効かない）なので、スライダーがこれより長いときは、つまみを中心にこの長さだけ止める
     */
    const val SEEK_GESTURE_EXCLUSION_MAX_DP = 200f

    /** 横並びの WP ボタン列（いつも出す）: 高さ、ボタンの間隔 */
    const val WP_STRIP_HEIGHT_DP = 40f
    const val WP_BUTTON_GAP_DP = 6f

    /** WP ボタン列の上下の余白（ボタンの高さ = 列の高さ − 2 × これ） */
    const val WP_STRIP_PADDING_V_DP = 3f

    /**
     * 読み込んだ結果のひとこと: 出しておく時間 [ms]、WP ボタン列の上の余白 [dp]、左の列・画面の右端との間 [dp]、
     * NO FIX のときの案内（同じ所に出す）との間 [dp]
     */
    const val NOTICE_MS = 4_000L
    const val NOTICE_MARGIN_BOTTOM_DP = 8f
    const val NOTICE_MARGIN_H_DP = 8f
    const val NOTICE_GAP_DP = 4f

    /** 上部バー: 左右の余白 [dp]、ボタンの間 [dp]、ボタンの内側の左右の余白の倍率（ほかの画面のボタンに対して） */
    const val TOP_BAR_PADDING_H_DP = 8f
    const val TOP_BAR_GAP_DP = 4f
    const val TOP_BAR_BUTTON_PAD_SCALE = 0.6f

    /** 上部バーのボタンと、まん中の NO FIX の枠の高さ [dp]（全部そろえる）。NO FIX の枠の太さ [dp] */
    const val TOP_BAR_BUTTON_HEIGHT_DP = 30f
    const val TOP_BAR_NO_FIX_BORDER_DP = 2f

    /** 上部バーの ⚙ の幅の倍率（ほかのボタンと同じ決まりで出した幅に掛ける。高さはそのまま） */
    const val TOP_BAR_SETTINGS_WIDTH_SCALE = 1.5f

    /** 数値の表示（上部バーの下、4行）: 上下の余白と、行の間隔 */
    const val NUMBERS_PADDING_V_DP = 4f
    const val NUMBERS_ROW_GAP_DP = 2f

    /** 標高プロファイルの地の不透明度（0〜1）。ボタン類は地を塗らない（枠と、縁取りした文字だけ） */
    const val OVERLAY_ALPHA = 0.6f

    /**
     * 地図に重ねるボタン（上部バー・操作列・WP ボタン列・再生の操作列）と数値の不透明度 [%]（設定で変える。既定値と選べる値）。
     * 設定画面・WP 設定画面・案内の枠のボタンには使わない。選べる値は PCT_CHOICES
     */
    const val BUTTON_OPACITY_DEFAULT_PCT = 80
    const val NUMBERS_OPACITY_DEFAULT_PCT = 100

    /**
     * 不透明度・読み込んだ軌跡の明るさ・距離環の明るさ [%] の選べる値（20% 刻み）。保存に選べる値にない値があれば、
     * 20〜100 の中なら一番近い値（ちょうど真ん中なら大きい方）、外なら初期値（PCT_MIN・PCT_MAX）
     */
    val PCT_CHOICES = listOf(20, 40, 60, 80, 100)
    const val PCT_MIN = 20
    const val PCT_MAX = 100

    /**
     * 読み込んだ軌跡（REPLAY のトラック全体の線）の明るさ [%] の既定と選べる値。色（設定。既定は白）の RGB に p / 100 を掛ける
     * （白なら 25% = 0x40、50% = 0x80 のグレー）。初期値は開発者の実機の設定に合わせた。選べる値は PCT_CHOICES
     */
    const val TRACK_BRIGHTNESS_DEFAULT_PCT = 100

    /**
     * 地図上の到達済みの WP（印・名前・そこへの線）のグレーの明るさ（0〜255）。
     * 次の WP（マゼンタ）・まだ到達していない WP（テーマの色）・無効の WP（0x7A の破線）より目立たないように
     */
    const val WP_REACHED_MAP_GRAY = 0x68

    /** ON（反転）のボタンの塗りの不透明度 = ボタンの不透明度 × これ（裏の地図の線が透けて見える） */
    const val BUTTON_ON_FILL_ALPHA = 0.5f

    /** ON（反転）のボタンの黒の文字に付ける、ボタンの色の細い縁取りの線の太さ [dp]（外に見えるのは半分） */
    const val BUTTON_ON_TEXT_OUTLINE_DP = 2f

    // ---- 線の太さ・文字の大きさ（地図・プロファイル） ----

    /** 地図の線: 細（距離環・目盛り・WP の線）/ 太（次の WP への線・WP の印・自機） [dp] */
    const val LINE_THIN_DP = 1.2f
    const val LINE_BOLD_DP = 2.2f

    /** 破線（無効 WP）: 線 / すき間 [dp] */
    const val DASH_ON_DP = 6f
    const val DASH_OFF_DP = 5f

    /**
     * 次の WP への方位線（マゼンタ）の長い破線: 線 / すき間 [dp]。自機の方位線（ラバーライン）と重なっても、
     * すき間から自機の線が見えるように
     */
    const val ACTIVE_DASH_ON_DP = 18f
    const val ACTIVE_DASH_OFF_DP = 12f

    /** 数値の表示の文字の黒の縁取りの太さ [dp] */
    const val TEXT_OUTLINE_DP = 2.5f

    /** 位置の状態の点滅: WEAK・NO FIX になってから点滅する時間 [ms]（そのあとは点灯のまま）と、点く・消えるそれぞれの時間 [ms] */
    const val FIX_BLINK_DURATION_MS = 30_000L
    const val FIX_BLINK_HALF_MS = 500L

    /** 位置の状態の点滅の「消えている」間の WEAK の文字の明るさ（明るい黄色に対する割合。暗い黄色） */
    const val FIX_BLINK_WEAK_DIM = 0.4f

    /**
     * PAN のときの地図の中心の十字（仮）: 腕の外の端までの長さ（中心から）・中心のすき間（中心から）・線の太さ・黒のふちの幅 [dp]。
     * 十字の全体の長さは 2 × CROSSHAIR_ARM_DP = 14dp
     */
    const val CROSSHAIR_ARM_DP = 7f
    const val CROSSHAIR_GAP_DP = 2.5f
    const val CROSSHAIR_LINE_DP = 1f
    const val CROSSHAIR_OUTLINE_DP = 1f

    /** 縮尺のボタン（操作列の真ん中）: 距離の文字の大きさの上限 [sp]（ボタンの幅に収まるよう縮める）と、文字の左右の余白 [dp] */
    const val RANGE_BUTTON_MAX_SP = 22f
    const val RANGE_BUTTON_TEXT_PAD_DP = 4f

    /** 数値の表示: 欄の間のすき間 [dp]、見出しと値の間 [dp] */
    const val NUMBERS_CELL_GAP_DP = 10f
    const val NUMBERS_CAPTION_PAD_DP = 4f

    /** 文字の大きさ [sp]: 方位目盛り / 距離環（距離環の数字は、これに設定の大きさ ringLabelScalePct を掛ける） */
    const val LABEL_SP = 13f
    const val RING_LABEL_SP = 10f

    /** 距離環の数字の大きさ [%]（RING_LABEL_SP を 100% として）の既定と選べる値（保存値が選べる値にない数なら、一番近い段に読み替える） */
    const val RING_LABEL_SCALE_DEFAULT_PCT = 125
    val RING_LABEL_SCALE_CHOICES_PCT = listOf(100, 125, 150, 175, 200)

    /** WP の文字の大きさ [sp]: 地図上の名前・方位 / 画面外の矢印の距離・名前・方位 */
    const val WP_LABEL_SP = 15f
    const val WP_ARROW_LABEL_SP = 13f

    /** 図形の大きさ [dp]: WP の印（ひし形の半径）/ 自機（三角の基準 / 方位なしの丸の半径） */
    const val WP_MARK_DP = 6f
    const val OWN_SHIP_DP = 11f
    const val OWN_SHIP_CIRCLE_DP = 7f

    /** 標高プロファイル: 線の太さ [dp]、点の半径 [dp]、文字 [sp] */
    const val PROFILE_LINE_DP = 1.8f
    const val PROFILE_POINT_RADIUS_DP = 3.5f
    const val PROFILE_TEXT_SP = 10f

    /** 標高プロファイル: 破線（標高のない WP を飛ばしてつないだ線）の線の長さ・すき間 [dp] */
    const val PROFILE_DASH_ON_DP = 5f
    const val PROFILE_DASH_OFF_DP = 4f

    /** 標高プロファイル: WP の名前を点の上に置く距離 [dp]（文字の中心まで） */
    const val PROFILE_NAME_OFFSET_DP = 10f

    // ---- リプレイ（§6.7） ----

    /** 倍速の選択肢（タップで順に切り替える） */
    val REPLAY_SPEEDS = listOf(1, 2, 5, 10, 30)

    /**
     * REPLAY を再生中に画面が裏に回って一時停止になったとき、前に戻ったあと再生ボタンを点滅させる時間 [ms]（20261216-D03。core の AutoPauseNotice）。
     * 点滅は REPLAY_AUTO_PAUSE_FLASH_PERIOD_MS ごとに REPLAY_AUTO_PAUSE_FLASH_MS だけ光る（控えめに、数秒に 1 回短く）
     */
    const val REPLAY_AUTO_PAUSE_NOTICE_MS = 120_000L
    const val REPLAY_AUTO_PAUSE_FLASH_PERIOD_MS = 3_000L
    const val REPLAY_AUTO_PAUSE_FLASH_MS = 400L

    /** 再生ボタンが光っている間の塗りの不透明度（ボタンの不透明度に掛ける。ON のボタンの塗りより薄い） */
    const val REPLAY_AUTO_PAUSE_FLASH_ALPHA = 0.35f

    /** 位置のサービスの通知の「01:45後に停止」の刻み [秒]（20261216-D04。残りをこの刻みに切り上げ、変わるときだけ通知を直す） */
    const val GPS_NOTICE_STEP_SEC = 15

    /** 上部バーの記録のボタンの印の大きさ（文字の大きさに掛ける）と、印と時間の間 [dp]（20261216-D05） */
    const val REC_ICON_SCALE = 0.85f
    const val REC_ICON_GAP_DP = 4f

    /** 一時停止の印の縦線の太さと間（印の幅に掛ける。間は線の太さ以上。20261216-D05） */
    const val REC_PAUSE_BAR = 0.3f
    const val REC_PAUSE_GAP = 0.4f

    /** リプレイの刻み（この間に来た Fix をまとめて入れ、画面を1回更新する）[ms]。再生していない間は刻まない */
    const val REPLAY_POLL_MS = 50L

    /**
     * 速い再生（×2 以上で再生中）のとき、HUD を描き直す回数の上限 [回/秒]（20261216-D07。core の HudDrawPace）。
     * 位置の計算（NavState）は全部の点で行い、HUD に出す回数だけを抑える
     */
    const val FAST_REPLAY_DRAWS_PER_SEC = 5

    /**
     * REPLAY の軌跡の平面の座標（core の TrackPlane）の基準点を作り直す距離 [m]（20261216-D07）。地図の基準の地点（自機・PAN の中心）が
     * 基準点からこれより離れたら作り直す。画面の点のずれは 3 km で 0.1 px ほど（TrackPlane の説明）
     */
    const val TRACK_PLANE_REBASE_M = 3_000.0

    /**
     * 時刻だけを進める刻み（NO FIX・カウントダウンの更新）[ms]。画面が前にある間だけ刻む（core の TickLoop）。
     * 計算は刻むたびにするが、画面に出る値が前と同じなら NavState を出さない（core/view の ShownKeys.screen）
     */
    const val TICK_MS = 200L

    /**
     * 再生位置のスライダーの位置を比べる細かさ（軌跡の長さをこの数に分ける。ShownKeys.screen）。スライダーの長さ（画面の点）より細かい数にして、
     * tick で NavState を出さなくても、つまみの動きが出すときと変わらないようにする
     */
    const val SEEK_KEY_STEPS = 2000L

    /**
     * HUD の文字の形を覚えておく数（1 枚に描く文字の種類が入る数。Compose の初めは 8）。
     * 初期値の地図では 1 枚に 21〜36 種類、R1 100 km・地図の項目を全部 ON では 75 種類あるので、それが入る数
     */
    const val HUD_TEXT_CACHE = 128
}
