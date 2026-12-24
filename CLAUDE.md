# NavHUD

地上ナビ用の ND/HSI 風 HUD アプリ（Android / Kotlin / Jetpack Compose）。
仕様は `docs/SPEC.md` が正。仕様と食い違う実装・テストを見つけたら、勝手に決めずに質問する。

## ビルド・テスト
- 単体テスト: `./gradlew test`（Windows では `gradlew.bat test`）
- 調べ用のテスト（20261213-D01）: `./gradlew testDebugUnitTest -Pstudy`。記録全体を細かく見る・調べの道具（tools/）のために書き出す・時間を測るテストで、JUnit の印 `@Category(StudyTest::class)`（app/src/test の core/StudyTest.kt）を付ける。ふだんの `test` では動かず、`-Pstudy` を付けると調べ用だけが動く（分け方は app/build.gradle.kts の testOptions）。今は PredictSampleTest・BaseMapSampleTest・HudDrawSampleTest・SettingsCodecDumpTest・AutoWidenSampleTest・AutoRangeNearSampleTest・WpSoundSampleTest・SeekBackSampleTest（どれも全部。HudDrawSampleTest は、計算に画面の大きさを渡さない・REPLAY の大きさを渡す・LIVE の大きさを渡すの 3 通り）と ReachDecouplingSampleTest の細かい形（WP 90 点ごと。ふだんは 270 点ごと）
- **リリース（R の版）の前は、ふだんのテストと調べ用のテストの両方を動かして、全部通ることを確かめる**
- テストでよく使う準備の関数（fixAt・fixSec・wpAt・stateAt など）は core/TestFixtures.kt、基準点と記録の読み込みは core/TestData.kt、背景地図の線を作る・ファイルを書く部品は core/io/BaseMapFixtures.kt（どれも app/src/test）。新しいテストではこれを使う
- テストで使う画面の大きさは core/TestData.kt の MeasuredScreen（NavHUD_Shots のメイン画面で測った HUD の描く範囲。20261216-D09 に測り直した）。AUTO の枠・矢印などの決まりを手で計算した値で確かめるテスト（HudViewportTest・OverlayFrameTest・OmegaCurveAutoRangeTest）は、前に測った画面 EarlierScreen のまま
- JDK が PATH にない場合は Android Studio 同梱のものを使う:
  `JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"`
- 組み立てには Android SDK Platform 37.1 が要る（compileSdk 37.1。Compose の版が求める。targetSdk は 37 のまま）。SDK になければ、Gradle が最初の組み立てのときに入れる

## 構成
この節は、今のファイルの分け方とそれぞれの役目だけを書く（どの版で変えたかは git とレポート、細かい決まりは各ファイルの先頭のコメントにある）。
パッケージは `app/src/main/java/io/github/eightbrows/navhud/` の下。
データは `source`（端末から受け取る）→ `core`（計算する）→ `ui`（描く）の順に流れる。`core` は Android の機能に頼らない（単体テストだけで確かめられる）。

### core（計算）
- `Tuning.kt` 調整値（設定画面で変えられないしきい値・時間・寸法）
- `geo` 距離・方位・角度の差、緯度・経度と東m・北m の変換
- `model` データ型（Fix、Waypoint、到達の理由）
- `sound` WP の音: WpSoundCues（鳴らす決まり。相手の WP・枠を越えたか・通り過ぎるまで待つ・待ちが終わらない場面の終わらせ方。NavEngine が 1 点ごとに呼び、鳴らす音は takeWpSounds で取り出す）、WpSounds（音 13 個・枠・枠の保存の形・距離の選択肢）、WavPcm（WAV を読む・無音を足してつなぐ）、WpSoundSilence（頭と終わりの無音の長さの選び方）
- `sensor` 端末の位置から Fix を作る。LIVE で画面を離れた後も位置を取り続ける時間の決まり（BackgroundGps。無制限も）、位置のサービスの通知の決まり（GpsNotice。上段は位置取得、下段は記録の状態）
- `record` 軌跡の記録の決まり（TrackRecording: 状態の移り方・一時停止の間は数えない時間・止めて保存するとき・ボタンの一覧と時間の文字・ファイルの名前）
- `replay` 再生の時間の進め方（LIVE / REPLAY の時計、Fix の送出、シーク、倍速）と、時計の tick を画面が前にある間だけ動かす決まり（TickLoop）、再生中に裏に回って止まったことを再生ボタンで知らせる決まり（AutoPauseNotice）、再生位置のスライダーを動かしている間の値（SeekDrag。いちばん新しい位置だけを持ち、離したときにシークする）、スライダーの長押しからのコマ送り（SeekSteps。長押しの時間と 8dp ごとの秒数は設定の「再生」の欄（初期値 0.8 秒・5 秒）・始めと終わりで止まる・シークは 80 ms に 1 回までにまとめ、最後のコマは必ずシークする。長押しかふつうのドラッグかは、指の動きの時刻で SeekPress が決める）
- `io` ファイルの読み書きと覚え
  - 軌跡・WP のファイル: TrackCsv・StepsCsv（見出しと行の読み方は共通の CsvTable）、RecordCsv（軌跡の記録のファイルの形。4 列）、WaypointCsv・WaypointGpx、CoordinateText（座標の貼り付け）、SessionZip・ZipIndex（GpsLogger の zip）、FileKind・FileKindException（種類の見分け）
  - assets のファイル: BaseMapFile（背景地図）、MaxElevFile（最高標高。地上高に使う）
  - 覚え: LastFileMemory（前回のファイル）、RecentFiles（最近のファイル）
  - 軌跡と WP を選ぶ画面: TrackWpPicks（選び方と「読み込む」ですること・確かめを出すか）、PickerSteps（選ぶ・✕・お気に入り・行を消したときの選びの変わり方）、FolderScan（フォルダのスキャン）、Favorites（お気に入りの組と favorites.json）、PickerCache（キャッシュのファイル・メモリの覚え StampMemo・開けるかの確かめ OpenChecks）・PickerMemory（画面の覚え）、AppFolder（保存フォルダ Documents/NavHUD）
- `settings` 設定（値・保存・設定ファイル・設定画面の並びと絞り込み）
  - 値: NavSettings（共通の値と、プリセットごとの PresetValues。計算が使うのは選んでいるプリセットの activePreset。変えるのは editPreset）、Presets（移動のプリセットの初期値・変えた所の数・初期値に戻す・コピー。確かめの種類 ConfirmKind もここ）、LanguageMode
  - 設定の表: SettingsTable（設定の値 1 つを 1 行に: 保存の名前・設定画面の項目・読み方・書き方・タグ・入った版）。保存の読み書き（SettingsCodec）・変えた所の数（PresetFields）・絞り込みと変えた印（SettingsFilter）・違いの画面の項目名（ui の SettingTitles）は表から作る。表に入れないもの（地図とランドマークの表・プリセットの組み立て・前の版の名前の読み替え）は SettingsTable の先頭に書いてある
  - 保存: SettingsCodec（保存の形）、ChangeCounts（設定を変えた回数）、AppVersions（版の比べ方と版の覚え）
  - 設定ファイル: SettingsFiles（JSON と、名前・識別名・コメントの決まり）、SettingsFileDir（設定ファイルを置くフォルダの読み書き。書くのは渡された所で、アプリでは画面のスレッドの外）、SettingsLibrary（設定ファイルの一覧と切り替え。読んだ一覧を覚えておき、書いた分だけ直す）
  - 設定画面: SettingsOutline（欄と項目の並び）、SettingsFilter（絞り込みと NEW。「初期値から変えたか」の決まりもここだけ。項目の印も絞り込みも changedItems を使う）
- `nav` ナビ計算
  - 中心: NavEngine（Fix と tick から NavState を作る。REPLAY で後ろへシークしたときに到達を戻すのもここ: 自動で到達した WP に、どの軌跡の再生か・判定を始めた時刻を覚えておき（model の ReplayReach）、戻した先までの点を到達の判定だけにかけ直す）、NavState（画面が見る計算済みの値）
  - 地図: MapItems（地図とランドマークの項目と縮尺）
  - 方位と動き: HeadingSelector・TrackHeading（方位。位置から求める向き）、RateTracker（GS・ETA の平均）、VerticalSpeed（V/S）、Trail（軌跡）、StepsTimeline（歩数）、FixStatus・NoFix（位置の状態）、LastPosition
  - WP と到達: WaypointNav、PassDetector・SidePassDetector（到達の判定）、WaypointTimes（逆順・時刻の一括調整）、EtaMinutes、TemporaryWaypoints（開発用）
  - 縮尺と地図の操作: RangeSelector（段と AUTO。1 段詳細にするのは、1 段詳細でも画面に入るか、十分に近い（Tuning.AUTO_ZOOM_IN_NEAR_RATIO）とき。画面に入るかは view の HudViewport が決める）、AutoWiden（巡航時の広域拡張: 速いときに AUTO の広域の上限を、設定の段数まで 1 段ずつ広域側にする。GS が設定の速さ以上の状態が「広げるまでの時間」続くたびに 1 段。速さの 8 割を下回る状態が「戻すまでの時間」続く・OFF・手動・60 秒を超える NO FIX・シークで、一度に元に戻す。8 割と 100% の間は段を保つ。実際の段数は NavState.rangeWidenedSteps で、縮尺のボタンの ▲ に出す（PAN 中は出さないが、段数は動かす））、Pan
  - 見た目だけの計算: PredictRings（予測の距離環・距離環に分。前の並びの保存の ON の分を新しい初期値の 10 本に移す決まり fromOldOrder もここ。予測の線 PredictLine は 20261216-D10 になくした）、WpRingMode（WP の環）、AltTape（高度の表示）
- `view` 画面に描くものの位置と文字
  - HUD: HudSceneBuilder → HudScene（描くもの）、HudSceneCache（背景地図と軌跡の覚え。条件が同じなら作り直さない。作り直し・NavState を出した・HUD を描いた回数 RebuildCounts もここ）、TrackPlane（REPLAY の読み込んだ軌跡の平面の座標。軌跡・縮尺・画面の大きさ・基準点が変わったときだけ作り、画面には平行移動と回転で置く）、PublishGate（速い再生（×2 以上）で、画面に NavState を出すのを 1 秒に 5 回までにする。計算は全部の点で、一時停止・終わり・シーク・倍速の切り替えはすぐ出す）、ShownKeys（画面に出る値・HUD に使う値が前と変わったかの比べ方。比べない値だけを一覧にする）、BaseMapBuilder（背景地図。地図の点を画面に移すのは MapProjector だけ）、AltTapeBuilder（高度の表示。目盛りの刻みと数字の置き方もここ）、RingLabelPlacement（距離環の数字）、CircleClip（環の弧）、TargetFrame（画面外の矢印と文字の枠。左右のボタン列を避ける。AUTO の判定の枠は HudSceneBuilder の autoFrame で、左右のボタン列の裏も使う）、HudViewport、HudGeometry（点・四角。重なりと隅の計算はここ）、HudFormat（文字と時刻の形はここ）
  - メイン画面の部品: MainParts（上部バー・右の操作列・WP ボタン列に渡す、NavState のうち使う値だけ）、MainLayout（ボタンの置き場所）、TopBarFit、NumberRows（数値の欄）、RangeButtonFace、WpStripLayout（WP ボタン列の並べ方と、ボタンの種類 face・見た目 look。次の WP は濃いマゼンタで不透明に塗り、文字は白の太字）、LoadSummary（読み込んだひとこと）、BackExit（戻るを 2 回で閉じる）、ScreenReading（画面が NavState を読む決まり。FILE の画面を開いている間はメイン画面が読まない）、KeepScreen（画面の常時点灯。LIVE と再生中のメイン画面だけで、離れたら設定の時間のあとでやめる）、ScreenBrightness（画面の明るさ 1・2・全点灯の切り替えと、窓の明るさの値。どれを使っているかは保存しない）
  - 指の操作: PinchSteps、TwoFingerTap
  - 設定画面: SettingsTopLayout（上の固定の部分の並び。1 行目の 3 つの置き場所と、その下の 2 つの札の中身・高さ）、SettingsFilesLayout（設定ファイルの欄の並び）
  - 選ぶ画面・WP設定: TrackPreview（プレビュー）、SelectionText、WpOps、ItemWrap

### source（端末の機能とつなぐ所）
- 位置: LiveGpsSource・NavLocationService（GPS とサービス。前にあるときに始め、裏に回ったら設定の時間だけ続ける。通知の文と「終了」のボタンも）、ReplayPositionSource（再生の送出。終わりまでシークしたら時計を止める）、MslAltitude（海抜高度）
- 音: WpSoundPlayer（WP の音を鳴らす。鳴るたびに AudioTrack と音声フォーカスを作り、終わりの無音まで流し終わったら放す。鳴らすたびに、出力先・無音・鳴った長さをログ（NavHUD-sound）に出す。音の WAV は res/raw）、SoundOutput（音が出る先が Bluetooth かの見分け）
- ファイル: TrackRecordFile（軌跡の記録のファイルを Documents/NavHUD に書く）、DocumentMemory（前回・最近・許可。軌跡と WP で共通）、TrackDocumentStore・WaypointDocumentStore（それぞれの読み書き）、FileAccess（許可・表示名・開けるか）、PickerFiles（フォルダ・サムネイル・お気に入りのコピー）、BaseMapStore・MaxElevStore（assets）
- 保存と端末: SettingsStore（設定の保存）、SettingsFileStore（設定ファイルの置き場所）、PrefsKeyValueStore、AppLanguage（表示言語）、AppPermissions、AppVersion（版の名前を読む）

### ui（画面）
- `MainActivity`（パッケージの直下） 入口。画面の切り替え、ファイルを選ぶ画面の呼び出し、権限のお願い、戻るの扱い。0.2 秒ごとに変わる NavState は画面ごとの部品（WithNavState）の中だけで読み（画面が見えていない間と、FILE の画面に隠れている間のメイン画面は読まない）、いちばん上は設定だけを見る。開発者モードのときは作り直しの回数（メイン画面の部品ごとの組み直しも）を 1 秒ごとにログ（NavHUD-rebuild）に出す
- `KeepScreenOn` 画面の常時点灯を窓に付ける・外す（決まりは core の KeepScreen。NavState は場面が変わったかだけを見る）
- `WindowBrightness` 画面の明るさを窓に付ける（決まりは core の ScreenBrightness）。ダイアログなどの別の窓は明るさを指定しないので、下のこの窓の値が効く
- `AppStartup` 起動のときの読み込み（保存の設定・設定ファイル）を画面のスレッドの外でする。済むまで最初の画面を出さない
- `NavViewModel` LIVE と INPUT の切り替え・時計の tick（画面が前にある間だけ。画面に出る値が変わらない tick では NavState を出さない）・位置のサービスを始める・止める（BackgroundGps）と通知の状態・軌跡の記録（TrackRecording。GPS が止まるときは止めて保存する）・縮尺と PAN。ほかは次の係に分ける
  - NavCore（係が共有するもの: NavEngine・NavState・知らせ・背景地図。NavState の出し方は、すぐ出す publish・再生の刻みの publishPaced・時計の publishTick）、OpenedFiles（前回・最近のファイルと許可を返す決まり）
  - ReplayController（軌跡の読み込みと再生）、WaypointController（WP の読み書きと編集）、SettingsController（設定と設定ファイル）、PickerController・PickerFavorites（軌跡と WP を選ぶ画面とお気に入り）
- メイン画面: MainScreen（重ね方。部品の中の時計は、更新を止めている間（LocalScreenUpdating が false）は動かさない。上部バー・右の操作列・WP ボタン列には NavState を丸ごと渡さず、core の MainParts の値だけを渡す。値が変わらなければ組み直さない）、TopBar（3 番目に軌跡の記録のボタン。印は描く）、NumbersPanel（数値の欄。タップと長押しで画面の明るさを切り替える。上下の余白は、上部バーのボタンの押せる範囲を残すために受け取らない）、TrackColumn（左の列と再生のバー。自動で止まったときの再生ボタンの点滅も。スライダーを動かしている間は、スライダーだけを描き直す。長押しからはコマ送りで、棒とつまみを水色にし、再生中なら指を離すまで時計だけ止める（ReplayController の startSteps・endSteps））、SideColumn（右の操作列。縮尺のボタンの右上の ▲ も）、WpStrip（次の WP のボタンは濃いマゼンタで不透明に塗り、枠はマゼンタ、文字は白の太字。文字の大きさは Tuning.WP_STRIP_TEXT_SP）、MainNotices（知らせと案内）、HudCanvas（HUD の部品。指の操作も。HUD に使う値が変わらなければ描き直さない。HUD は描き終わった絵の層（Offscreen）に持ち、ほかの部品が描き直されても線や文字を描き直さない）、HudDraw（HUD に描く中身。線の描き方と背景地図・軌跡の道筋の作り置きは HudDrawCache。REPLAY の軌跡は平面の道筋を平行移動と回転で描く。WP の印は ◇。次の WP の ◇ はほかの 1.4 倍の大きさ）、HudPainter（描く先の決まり。アプリは Compose の Canvas、テストは描いたものを書き出す HudDrawRecorder）
- 設定画面: SettingsScreen（目次・絞り込み・欄の枠）、SettingsItems（欄ごとの項目）、SettingsParts（選ぶボタン・±・ON/OFF・表・囲み）、SettingsSound（音の欄・枠の行・試し聞き・音が途切れる時の調整。音量ボタンをダイアログの窓にも伝える MediaVolumeKeys も）、SettingsPresets（上の固定の部分（題・プリセットの一覧・閉じる／プリセットと共通の状態の札。「変えた所」の札の長押しで初期値に戻す）と確かめ）、SettingsInfo（権限・情報・データの出典）、SettingsLabels（欄と値の文字）、SettingTitles（設定の値の項目の名前。設定画面と設定ファイルの違いの画面の両方が使う）、SettingsFilesUi（設定ファイル）、PresetLabels
- 軌跡と WP を選ぶ画面（FILE）: TrackPickerSheet（上から 見出しの行（「読み込む」「閉じる」）・プレビュー・中央のブロック（選んでいる軌跡と WP・☆）・タブと一覧）、PickerUi（画面の状態と行の型）、ZipSessionDialog
- WP設定: WaypointSettingsScreen（FILE の WP タブのいちばん下から開く）
- 開発用: DebugScreen（開発者モードのときだけ、⚙ の長押しで開く）
- 共通の部品: HudText（文字の見た目）、HudButton、HudDialog（確かめのダイアログ）、HudSwitch、HudColors（HUD の色）、UiText（画面の言語で出す文字）、`theme`（配色）。新しい画面・ダイアログ・文字はこれを使い、直書きしない
- 文字の入力欄（WP の編集・時刻の一括調整・設定ファイル名など）は TextFieldState の形で持つ（20261216-D09 から。値と onValueChange の形は使わない）。長さの上限・改行を除くなどの直しは InputTransformation
- 画面は Jetpack Compose の Canvas で描く。画面は `NavState`（計算済みの値）だけを見る。
  - 例外: 背景地図のデータ（`BaseMap`。大きいので）は NavState に入れず、`source/BaseMapStore` で読んで HUD の Canvas に直接渡す。
- 保存の名前（SharedPreferences のキー・設定ファイルの項目）は、前の版の保存を読むために変えない。画面の言い方と違っていても直さない（例: 軌跡の欄は ringsTrack・数値の表示の欄は display・予測する秒数は predictLengthSec）。

### リポジトリの一番上のフォルダ
- `art/` 空港の記号の SVG のひな形（アプリは読み込まない。形は `ui/HudDraw` のコードで描く）
- `tools/` 使い方は各スクリプトの先頭。記録・座標は入れない。`.py` は Python 3（build_maxelev.py だけ pyshp も要る。ほかは標準のライブラリだけ）
  - `gm2basemap.ps1` 背景地図の変換（`mapdata/` の元のデータ → `app/src/main/assets/basemap.bin`）
  - `gm2basemap_airportlist.ps1` 飛行場の一覧の資料を書く（gm2basemap.ps1 が読み込んで、毎回呼ぶ）
  - `airport_ids.csv` 飛行場の番号（A001 など）の対応表。**番号は変えない・使い回さない**（新しい飛行場は続きの番号を変換が足す）
  - `build_maxelev.py` 最高標高のファイルを作る（`mapdata/G04-d/` の国土数値情報 標高・傾斜度5次メッシュの ZIP 169 個 → `app/src/main/assets/maxelev.bin`。形は読む側の core/io/MaxElevFile.kt）
  - `track2gpx.ps1` track.csv からエミュレータで再生する GPX を作る
  - `hdg_walk_study.py` 歩くときの方位の出し方の調べ（track.csv をいくつでも渡す。アプリの HDG と全点同じになるよう、速さ・精度・方位を 32 ビットに丸めて読む。steps.csv があれば読む）
  - `smooth_study.py` 位置のなめらかさ・軌跡の線・予測の線の調べ（車は `--car`）。予測の線は 20261216-D10 にアプリからなくしたので、`--app-dump` で比べるアプリの書き出しはもうない（道具は前のまま残している）
  - `stop_hold_study.py` 止まっている間の向きの調べ（歩数を使う組も。hdg_walk_study.py を読み込んで使う）
- `licenses/` アプリに入れたもののライセンスの文（VOICE_LICENSE.txt: WP の音の声を作った音声モデル Kokoro-82M）
- `docs/airports.html` / `.pdf` 飛行場の一覧の資料（html は変換が basemap.bin と一緒に書き出す。**手で直さない**。pdf は html から作る）
- 文書の場所（書き方は下の「文書の書き方」）: `docs/SPEC.md`（仕様。図は Mermaid）・`docs/cheatsheet.html` / `.pdf`（チートシート）・`docs/formats.html` / `.pdf`（ファイル形式の説明）・`docs/images/`（README とチートシートの写真）

## 背景地図
- ファイルの形と変換の決まりは tools/gm2basemap.ps1 の先頭（読む側は core/io/BaseMapFile.kt。アプリの中だけで使うので、docs/formats.html には書かない）。元のデータ（地球地図日本・山岳標高一覧の CSV・国土数値情報の空港データ・OurAirports の airports.csv と runways.csv）は `mapdata/`（git 管理外）に置き、`pwsh tools/gm2basemap.ps1` で変換する。
- 背景地図を作り直したら、`app/src/main/assets/basemap.bin`・`docs/airports.html`・`docs/airports.pdf`・`tools/airport_ids.csv` を一緒にコミットする（開発者がコミットする）。
- 飛行場の一覧（`docs/airports.html`）を書き出し直したら、同じ版で `docs/airports.pdf` も作り直す（README は PDF にリンクしている）。作り方はチートシートと同じで、A4 縦。表の見出しが各ページに出ること、行の途中で切れないことを確かめる。
- 一覧の状態: 広域で略号が近くの飛行場と重なって出ないことは「注記」に書き、「一部に問題あり」にしない（略号の初期値に左右されない）。一覧だけを作り直すときは `pwsh tools/gm2basemap.ps1 -Out build/airports/basemap.bin` とし、できた basemap.bin が assets のものと同じことを確かめる。
- 線の項目・ランドマークの項目と初期値は `core/nav/MapItems.kt` と `core/settings/NavSettings`（DEFAULT_MAP_ITEMS・DEFAULT_LANDMARKS）。見た目の寸法は `core/Tuning.kt`、色は `ui/HudColors`。
- 地上高の最高標高のファイル（maxelev.bin）は `mapdata/G04-d/`（git 管理外）の ZIP から `tools/build_maxelev.py` で作る。作り直したら `app/src/main/assets/maxelev.bin` をコミットする（開発者がコミットする）。

## エミュレータ・実機
- エミュレータは **NavHUD_Shots** を使う（自由に起動してよい）。**使い終わったら毎回閉じる**（`adb -s emulator-5554 emu kill`）。レポートを作る前に、NavHUD_Shots が動いていないことを確かめる。
- NavHUD_Shots の端末の言語は **日本語（日本）**（20261025-D04 から）。アプリの言語は初期値の「端末に合わせる」のままにして、日本語の画面にする。
- 画面写真は、英語を求められたとき以外は **日本語の画面** で撮る。
- NavHUD_Shots は、保存された起動の状態（`snapshots/default_boot`。2026-11-21 20:12 に保存。タイムゾーン Asia/Tokyo）から始まる（`-no-snapshot-save` で起動するので、閉じても保存しない）。起動し直すと、その状態に戻る（20261121-D05-HDGWALK で確かめた。前は「毎回ディスクから起動する」と書いていた）。スナップショットの保存（`adb emu avd snapshot save`）は、試したときにエミュレータが落ちたので使わない。
- 時刻が写る写真を撮る前に、`adb shell date` で JST（Asia/Tokyo）を確かめる。位置情報をオフにすると、自動のタイムゾーンがエミュレータの通信の知らせの GMT になるので、オフにしたあとはエミュレータを起動し直してから撮る（20261121-D06 から）。
- 保存の設定を書き戻したら、`adb shell sync` してから閉じる（閉じる直前の書き込みは残らないことがある）。
- Small_Phone_A14 には触らない。
- アプリを入れるのは `adb -s emulator-5554` で、エミュレータだけ。
- USB でつないでいる実機には、何も入れない（アプリを入れる・入れ直す・消す・データを消す・設定を変えることはしない）。頼まれたときに読むだけは可（デバッグ版なので `run-as` で保存の設定を読める）。

## サンプルデータ（track.csv）
- track.csv は**意図的に git 管理外**。`/sample` は `.gitignore` で除外したまま、コミットしない。
- 開発機の置き場所: `sample/session_20260814_075234/track.csv`（車の記録）、`sample/walk/session_20261121_132427/track.csv`（歩きの記録。WalkSampleTest と tools/hdg_walk_study.py で使う）、`sample/walk/session_20261122_121430/`・`session_20261122_132237/`（歩きの記録。20261122-WALK3 から。調べの道具と StopHoldAndStepsReplayTest で使う）、`sample/walk/session_20261122_213356/`・`session_20261125_164455/`・`session_20261125_165705/`・`session_20261125_170108/`（歩数（steps.csv）入りの歩きの記録。20261125-D01 から。調べの道具で使う）。PredictSampleTest（20261208-D01。20261213-D01 から調べ用）は車の記録で、画面に 1 本残す予測の距離環の切り替わりを数える（20261216-D10 に予測の線の書き出しと hdg_diff.csv は外した）
- track.csv を使うテストは、ファイルがなければ `Assume` でスキップする（失敗にしない）。
- 実機のリプレイは、左の列の FILE で出す「軌跡と WP」の画面の「軌跡」のタブから選ぶ。「フォルダ」は `ACTION_OPEN_DOCUMENT_TREE` で選んだフォルダの中（スキャンは手動）、「ほかの場所から選ぶ…」は Download フォルダの track.csv を `ACTION_OPEN_DOCUMENT` で選ぶ。どちらも許可を永続化（`takePersistableUriPermission`）して次回から再利用する。
- お気に入り（20261209-D07）は、軌跡と WP のファイルを Documents/NavHUD/Favorites にコピーし、組の一覧を同じフォルダの favorites.json に置く（元のファイルは動かさない）。20261210-D01 から読み書きの許可はアプリの保存フォルダ Documents/NavHUD だけ（Documents 全体の許可は、NavHUD を選び直したあと手放す）。エミュレータで試したファイル・フォルダは、試したあと消す。

## 保留中
- 画像の背景（SPEC の「検討中」）は使っていない（レポートの「次の作業」には挙げない）。
- 調整値（設定画面で変えられないしきい値・時間・寸法）は `core/Tuning.kt` に集めてある。設定画面で変えられる値の初期値は、プリセットの値（方位・到達の判定・縮尺・地図とランドマークの表・GS / ETA の平均・進み具合の係数・予測・高度の表示）が `PresetValues.CAR` / `WALK` / `AIR`（カスタム1〜3 も）、共通の値が `NavSettings` の既定値（開発者の実機の設定に合わせてある）。前の保存・設定ファイルにプリセットの値がなければ初期値にする。
- 設定に出さない決まり（全プリセット）: 向きを求める距離を水平精度に合わせて伸ばす（× 1.0・最長 15 m）、向きを変えるのは 5 秒前の位置から 4.2 m 離れたときだけ。
- 20261216-D11 に、開発者の実機の保存の値を初期値にした（共通の値と自動車・歩行・航空機。カスタムと端末ごとの値は入れない）。予測の距離環はどのプリセットも初期値 ON、高度の表示は自動車と航空機が ON（予測の線は 20261216-D10 になくした。前の保存・設定ファイルの値は読み飛ばす）。
- 20261217-D01 に初期値を見直した: 予測の距離環の 10 本はどのプリセットも 1・2・3・5・10・15・20・30・40・60 分で、5・10 分だけ ON（文字 120%・画面に 1 本残す ON）。WP の環はどのプリセットも中点中心。巡航時の広域拡張（速いときに AUTO の広域の上限を広域側にする。20261219-D01 からの名前）は、速さが 自動車 60・歩行 15・航空機 150 km/h で、どのプリセットも 1 段・広げるまで 20 秒（1 段ごと。20261218-D02 から 1 段ずつ）・戻すまで 10 秒（段数と戻すまでの時間は 20261218-D01 から。保存の名前は autoWidenKmh・autoWidenSteps・autoWidenSec・autoWidenBackSec）。ON / OFF は 20261219-D01 から（保存の名前は autoWiden。どのプリセットも ON。それがない前の保存で速さが 0（OFF）なら、機能を OFF・速さを初期値に読む）。戻す速さの 8 割と、NO FIX でも広域側のままにする 60 秒は Tuning。
- 予測の距離環の並びの印（保存・設定ファイルの predictRingOrder=2。20261217-D01 から書く）がない前の保存・設定ファイルは、20261216-D11 までの初期値と枠の並びで 10 本を組み立ててから、ON の分だけを新しい初期値の 10 本に移して読む（20261218-D01 から。新しい 10 本にない分は、いちばん大きい OFF の枠と入れ替える。描く分は前と同じ）。カスタムは元のプリセットの前の並び。端末の保存は読んだときに新しい並びで書き直す。印のある保存（20261217-D01 が 10 本の分をそのまま並べて書き直したものも）はそのまま読む
- WP の音（20261223-D06）は共通の値で、初期値は OFF。保存の名前は wpSound・wpSoundVolumePct（0 は端末と同じ）・wpSoundDuck・wpSoundBackground・wpSoundRow1〜10（「ON:1000:VOICE_1000」の形。通過は PASSED。変えた枠だけ保存。20261223-D07 から）。10 枠の初期値は 5 km から通過までの読み上げと和音で、どれも OFF（全体と枠の両方を ON にすると鳴る）。20261223-D06 の枠の名前 wpSoundSlot1〜10 は、並びの初期値が違うので読まずに消す（ほかの音の値はそのまま読む）。枠の初期値の並びを変えるときは、番号で覚えた保存がずれるので、保存の名前も変える。無音の長さ [ms] は wpSoundLeadBluetoothMs・wpSoundLeadSpeakerMs・wpSoundTailMs（20261223-D08 から。初期値は 20261223-D09 からどれも 0。途切れる機器でだけ使う。Tuning の値は初期値としてだけ使う）。音の部品を放すのは、時計ではなく流した所を見て決める（Bluetooth は流し始めが遅れるので）。音の WAV（res/raw の snd_*.wav）は加工しない。画面を離れている間に鳴らすのは、画面が前にあるときに始めた位置のサービスが動いている間だけ（Android 17 の裏での音の決まり）。
- 歩数（GpsLogger の steps.csv）は、zip から読み込んで知らせに合計を出し、REPLAY で流すだけで、今は向き・到達の判定などの計算には使っていない（LIVE の歩数のセンサーはまだ作っていない）。
- 設定は、初期値から変えた所だけを保存する（SettingsCodec の形 2。`settingsFormat=2`）。初期値を変えると、変えていない端末はその値に付いていく。
- 設定ファイル: 端末の保存の設定が「自端末の設定」で、ほかの設定ファイル（10 個まで）はアプリの領域の files/settings_files に JSON で置く。自端末の設定はどの操作でも書き換えない（自端末の設定を使っているときの設定画面の変更だけ。識別名・コメントは値ではないので変えられる）。書き出しの JSON に入るのは変えた所・設定を変えた回数・設定ファイル名・識別名・コメント・アプリの版・端末の機種・Android の版だけ（位置や記録は入れない。docs/formats.html）。形式は 2（識別名 shortName が要る）。まだ公開前なので形式 1 の読み込みはしない（アプリの領域に残っている形式 1 だけ書き直す）。
- Android のバックアップと端末間の移行に含めるのは、設定の保存（shared_prefs/settings.xml）と設定ファイル（files/settings_files）だけ（res/xml の backup_rules.xml・data_extraction_rules.xml。20261216-D09）。共有の場所（Documents/NavHUD）の記録・お気に入りはアプリのバックアップの外
- 標高プロファイルは 20261216-D09 になくした（前の保存・設定ファイルの profileSize は読み飛ばす）
- 画面は縦だけ（20261209-D06 に決めた）。

## 結果レポート（恒久ルール）
各ステップの作業完了時に、結果レポートを HTML で作成する。
- 出し方（20261211-D02 から）: HTML レポートは artifact として出すだけにし、ローカルのファイル（前の `docs/reports/<バージョン>.html`）には保存しない。作業用に作ったファイル（レポートの HTML・写真など）は、レポートを出したあと消す。記録は開発者が別途保管する。
- 確かめのためにレポートをブラウザで開くのは 1 つだけにする（同じものを 2 つのブラウザで開かない）。
- 1ファイルで完結させる。CSS はインライン、外部フォント・CDN・外部画像は使わない（フォントはシステムフォント指定のみ）。ブラウザで直接開いて読めること。
- 内容:
  1. 概要（今回やったことを2〜3行、バージョン、日付）
  2. テスト結果（`./gradlew test` の件数・成功・失敗・スキップ、クラスごとの表）
  3. 仕様の節ごとの状況（完了 / 一部 / 未着手 / 回答待ち）と、「テストで守っている所」の達成状況
  4. 追加・変更したファイル一覧（新規 / 変更、1行説明）
  5. 仕様にない部分で自分が決めたこと
  6. 決めてほしいこと（作業を止めているものを先頭に、提案つきで）
  7. 動作確認の手順（画面のあるステップのみ。エミュレータで何をどう確認するか）
  8. 次の作業
  9. コミットのコメント（20261209-D03 から。いつも最後の節に付ける）: `pre` の囲みに、そのまま写せる形で書く。
     - 1 行目は「版:この回の題」（例: `20261209-D03:予測の距離環を 10 本にし、画面に 1 本残す環と次の WP の環を足す`。コロンのあとに空白を入れない。.githooks の prepare-commit-msg は、この形の 1 行目には版を二重に入れない）。
     - 2 行目から「- 」で始まる行を 3〜6 行。使う人に見える変化を先に書き、文書・テストは最後の 1 行にまとめる。
     - 署名に関することは書かない。
- 画面のあるステップでは、エミュレータのスクリーンショット（`adb exec-out screencap -p`）を base64 で HTML に埋め込む。
- チャットでの報告は、要点と artifact のリンクだけでよい。
- 文書の更新（20261219-D04 から）: 動きや画面を変えた版では、同じ版で、仕様書・formats・チートシート・README のうち関係する所を直す。直した文書と所を、レポートに書く。
  - CLAUDE.md は、作業の決まり・構成が変わったときに直す。

## 回答の形式（恒久ルール）
- チャットでの回答はすべて日本語で書く。
- 実装前の確認のお願い（方針・レイアウト案など）も、HTML の artifact として出し（ローカルには保存しない）、チャットには要点とリンクだけを書く。
  HTML の形式は結果レポートと同じ規定（1ファイル完結、外部リソースなし）。

## 言葉（恒久ルール）
- 縮尺は「広域・詳細」で言う（「広い・狭い」「広げる・狭める」「拡大・縮小」は使わない。英語は Wide / Detail）。画面の文字・仕様書・README・チートシート・レポートとも同じ。

## 文書の書き方（恒久ルール）
- 文書は日本語だけ。SPEC と formats は 20261219-D03、README とチートシートは 20261219-D04 に書き直した。formats の見本は FormatsDocTest がアプリと同じ読み込みで読む（formats だけを直したときは `./gradlew test --rerun`）。
- 文字はできるだけ少なく。箇条書きと表を先に、文は短く。図は Mermaid（画像は使わない。README とチートシートの画面の写真は除く）。
- やさしい言葉で書く。ふつうの技術用語は言い換えない。言葉は画面の文字（strings.xml）に合わせる。
- 書かないもの: 初期値と選べる値の一覧（SettingsTable が正）、色の値・寸法・余白・並び順などの細かい画面の決まり、画面の文の全文、クラスや関数の名前（仕様書の「テストで守っている所」を除く）、作業の履歴、開発の決まり（この CLAUDE.md に書く）。
- 公開の文書なので、セキュリティの仕組みと、別の資料があることを示す書き方は書かない。
- formats に書くのは、ほかの人がファイルを作る・読むのに要る形だけ。見本に個人の場所が分かる値を入れない。
- README は簡単な紹介だけ（1,000 字ほど。出典の URL は除く）。使い方はチートシート、動きの決まりは仕様書に書く。
- 仕様書の章の番号を、コードのコメントから指さない。コードのコメントに作業の経緯（どの版で変えたか）を書かない（前の保存・設定ファイルの形を見分けるのに要る版の名前だけは書く）。

## チートシート（恒久ルール）
- 画面が変わる版では、同じ版で `docs/cheatsheet.html` と写真を直し、`docs/cheatsheet.pdf` も作り直す。ファイル名は変えない（アプリと README からリンクしている）。
  PDF は Edge のヘッドレス印刷（`--headless --no-pdf-header-footer --print-to-pdf=...`）で作り、A4 縦で、表と写真がページの境で切れないことを確かめる。
- 中身は画面の説明。画面ごとに、番号を入れた写真・番号の表（番号・名前・できること。1 行ずつ）・こつ 2〜3 行まで。
- 写真は NavHUD_Shots で撮り、`docs/images/` に JPEG で置く（横 400〜520 px・1 枚 100 KB まで）。番号を書き込む道具はリポジトリに入れない。
- 「地図の記号」の表の写真は、画面から切り出した `docs/images/sym_*.png`（1 枚 3 KB まで。表では半分の大きさで出す）。地図の記号・色・線の種類を変えた版で撮り直す。
- 写真に実際の記録を使わない。背景地図の道に沿って作った軌跡と、IC・PA などの公共の場所の WP を使う。

## ファイル形式の資料（恒久ルール）
- ファイルの読み書き（WP リストの CSV・GPX、軌跡の track.csv・zip）を変えたときは、同じ作業の中で `docs/formats.html` を直し、`docs/formats.pdf` も作り直す。
  中身は今のコードで実際に読み書きしている内容に合わせる（推測で書かない）。PDF の作り方はチートシートと同じ（A4 縦。1ページに収まらなくてよい）。

## バージョン・コミット
- `app/build.gradle.kts` の `appVersionName`（`yyyyMMdd-Xnn`）だけを変える。versionCode は自動計算。
- 版の番号は、`git log` と `git tag` の両方で今日の最後の番号を確かめ、その次にする（D と R は同じ通し番号。例: R02 の次は D03）。
- `.githooks/` のフックがコミットメッセージの先頭にバージョンを入れる（`git config core.hooksPath .githooks`）。
- **コミットは開発者が自分で行う。** Claude はコミットしない。フックの確認などは一時リポジトリで行う。
