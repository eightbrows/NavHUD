# NavHUD

地上ナビ用の ND/HSI 風 HUD アプリ（Android / Kotlin / Jetpack Compose）。
仕様は `docs/SPEC.md` が正。仕様と食い違う実装・テストを見つけたら、勝手に決めずに質問する。

## ビルド・テスト
- 単体テスト: `./gradlew test`（Windows では `gradlew.bat test`）
- JDK が PATH にない場合は Android Studio 同梱のものを使う:
  `JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"`

## 構成
パッケージは `app/src/main/java/io/github/eightbrows/navhud/` の下。
データは `source`（端末から受け取る）→ `core`（計算する）→ `ui`（描く）の順に流れる。`core` は Android の機能に頼らない（単体テストだけで確かめられる）。
- `MainActivity`（直下） アプリの入口。画面の切り替え、ファイルの画面とファイル選び、権限のお願い（20261212-D04 から起動のときの WP リストのダイアログはない。前回のリストを開くかは core/io の StartupWaypoints）
- `core/Tuning.kt` 調整値（設定画面で変えられないしきい値・時間・寸法）
- `core/geo` 地理計算（距離、方位、角度の差、緯度・経度と東m・北m の変換）
- `core/io` ファイルの読み書き（WP リストの CSV・GPX、座標の貼り付け、track.csv、GpsLogger の zip、背景地図のファイル、最高標高のファイル（MaxElevFile。地上高に使う）、前回のファイルの覚えとクリア（LastFileMemory）、最近のファイル（RecentFiles。20261209-D06 から 10 件・zip のセッション・最初の点の時刻・コメント・WP の数）、軌跡と WP の組と選ぶ画面の決まり（TrackWpPicks。TrackWpPairs・WpChoice。20261209-D06。20261212-D03 から選び方のモード（PickMode・PickModes。履歴優先 / 選択優先））、選ぶ画面のフォルダの一覧とスキャンの結果（FolderScan。下の階層は見ない・新しい順に 100 行・前のスキャンの使い回し。20261209-D07）、zip の目次だけを読む（ZipIndex。SessionZip.peek で meta.json だけを読む。20261209-D07）、お気に入りの組と favorites.json・コピーの名前・元のファイルの組の覚え（Favorites。FavoritesJson・FavoriteSources。20261209-D07）、アプリの保存フォルダ Documents/NavHUD の決まり（AppFolder。名前・Documents 全体の許可から移すか・覚えている場所の書き換え。20261210-D01）、選ぶ画面のキャッシュ（PickerCache。cacheDir/picker に 200 件まで。20261209-D07）、選ぶ画面の覚え（PickerMemory。タブ・フォルダ / 履歴・フォルダ。20261209-D07。20261210-D01 から保存フォルダ（appTree）。20261212-D03 から選び方のモード（pickMode））、ファイルの種類の見分け（FileKind・FileKinds・FileKindException）、GpsLogger の歩数（steps.csv の StepsCsv・meta.json の歩数の状態の StepsMeta・読んだ結果の StepsLoad・counter の区間の CounterSegments。20261124-D01・20261125-D01）、設定ファイルの JSON と設定ファイル名・識別名・コメントの決まり（SettingsFiles。SettingsFileJson・SettingsFileNames。20261209-D04。20261209-D05 から形式 2・識別名））
- `core/model` データ型（Fix（海抜高度 mslAltM・経過時間 elapsedNs を含む）, Waypoint, 到達の理由, PositionSource）
- `core/nav` ナビ計算（NavEngine、NavState、位置の状態（FixStatus。FIX / WEAK / NO FIX。見た目だけ。20261209-D06。20261212-D04 から WEAK・NO FIX は入ってから 30 秒、0.5 秒ごとに点滅（FixBlink。NO FIX は赤地に黒の文字）・状態が変わるとまた 30 秒。時刻は端末の経過時間で、NavViewModel が持つので画面を離れても数え直さない）、設定（NavSettings。方位の出し方の HeadingMethod・移動のプリセットの TravelMode とプリセットの値の ReachProfile も）、設定の保存の形（SettingsCodec。初期値から変えた所だけを書く形 2 と前の形の読み替え。20261209-D04 から設定ファイルの違い・読めなかった項目も）、設定ファイルの一覧と切り替え（SettingsLibrary。自端末の設定を書き換えない決まり。20261209-D04）、次の WP の ETA の分（EtaMinutes。20261209-D04）、移動のプリセットの決まり（Presets。比べる初期値・変えた所の数・初期値に戻す / コピー・確かめの枠）、背景地図の項目と縮尺（MapItems。線の MapItem・ランドマークの LandmarkItem）、表示言語の選択、V/S（VerticalSpeed）、GS・ETA の平均の速さ（RateTracker）、方位（HeadingSelector）・位置から求める向き（TrackHeading。向きを変えてよいかの TurnGate も）、予測の線（PredictLine。試験の表示。カルマンで位置と速度を推定し、曲がり方から先の線の点を出す。見た目だけ。20261208-D01。20261209-D01 から方位だけの予測。20261209-D02 から線は 4 つ目の距離環まで・先端に三角印・HDG が HLD の間は描かない。20261209-D03 から North Up は 3 つ目の距離環まで。20261122-D03 の平均した方位（AvgHeading）は外した）、予測の距離環（PredictRings。速さ × 時間 × 進み具合の係数の環。速さは ETA と同じ。見た目だけ。20261209-D01。20261209-D03 から枠は 10 本、設定した環が全部画面の外のとき自動の時間で 1 本残す環（KeepRing。20261209-D04 から画面の長い方向の縁まで）（20261209-D03 の次の WP の環は 20261211-D02 から WP の環に移した。分は次の WP の文字のいちばん上の行）。20261210-D01 から形（PredictRingStyle。時間の環 / 距離環に分）と距離環に分の分（RangeMinutes）・文字の大きさ（predictTextPct。HudSceneBuilder.predictSp）。20261210-D02 から距離環に分のときは 1 本残す環を時間の環がないものとして決め、分の文字を書く上の端は数値の欄の下端。20261211-D02 から WP の環（WpRingMode。OFF / 自機中心 / WP 中心 / 中点中心のどれか 1 つ。前の次の WP の環と WP 中心の環（20261210-D02）をまとめた。予測の距離環の全体・形・速さによらない。設定画面は予測の距離環の囲みのすぐ下。HudSceneBuilder.wpRing・wpRingCircle）。20261210-D03 から 1 本残す環の文字も数値の欄の下端より下に置き、置けなければ省く。20261211-D01 から距離環に分の文字はいつも R1 の右（D03 の「テープを出すときは左」はやめた）で、左の列にかかる文字は書かない）、高度の表示（試験。AltTape。設定の AltTapeConfig・目盛りの自動の幅 AltTapeSpan（すぐ大きく・10 秒続いたら小さく）・地表面の線の色 GroundInk・NavState.altTape（幅・足元の地面の標高 = 高度 − AGL・次の WP の標高）。見た目だけ。20261210-D03）、歩数の時刻合わせ（StepsTimeline）、縮尺と AUTO、WP、ETA、カウントダウン、到達判定、PAN、軌跡（Trail。間引き・なめらかさ・走った跡の LiveTrail）、NO FIX）
- `core/replay` 再生の時間の進め方（LIVE / REPLAY の時計、Fix の送出、シーク、倍速）
- `core/sensor` センサーの値の下ごしらえ（端末の位置から Fix を作る。コンパスは 20261121-D01 で外した）
- `core/view` 画面に描くものの位置と文字の計算（HudScene、ARC / North Up、背景地図の線とランドマーク、距離環の数字（20261212-D01 から右の操作列のボタンにかかるものは書かない）、標高プロファイル、ピンチ・2 本指のタップの見分け方、文字の整形、数値の欄の並びと幅（NumberRows・NumberLayout）、上部バーの文字の倍率（TopBarFit）、メイン画面のボタンの置き場所（MainLayout。上部バーの並び（プリセット・識別名。20261209-D05）と位置の状態の右寄せ・縮める文字と縮めない幅（topBarWidths。⚙ は 1.5 倍。20261209-D06）・左の列の並び（20261211-D02 から LIVE も ⇄ と FILE）と左端（trackColumnLeft。20261209-D06）・右の操作列の上下（sideColumnSpan・sideButtons。20261211-D02 から右下の WP ボタン列のすぐ上。20261212-D01 から上から − / 縮尺、いちばん下の行に「現在地」（PAN 中だけ）と ＋ で、高度の表示が ON でも右端・PAN でも − / 縮尺 / ＋ は動かない。ボタンの地は少し透ける黒）・スライダーの「戻る」を外す範囲（seekExclusion）・地図の操作を受け付ける所・知らせの幅）、戻るを 2 回で閉じる（BackExit。20261209-D06）、選ぶ画面のプレビューの縮め方・間引き・縮尺の線（TrackPreview。見た目だけ。20261209-D07。20261211-D01 から出すもの（PreviewShow。軌跡＋WP・軌跡のみ・WP のみ。PickerMemory に覚える）と下の 1 行（TrackPreview.line））、設定ファイルの一覧の行のボタンと違いの画面のボタン（SettingsFilesLayout。20261209-D06）、WP ボタン列（WpStripLayout。20261211-D02 から左端の「WP」はない）、WP の操作（WpOps。20261211-D02 から FILE の画面の WP タブのいちばん上の「WP の操作」の行。一覧・編集（WP設定の画面。20261212-D01 から戻ると FILE の画面の WP タブ（backFrom））・貼り付け・読み込み・書き出し・クリア）、選ぶ画面の「今選んでいる」の文字（SelectionText。20261211-D02 からファイル名だけを折り返して全部）、円の画面にかかる弧（CircleClip。WP の環。20261210-D02）、高度の表示のテープの位置（AltTapeBuilder。20261211-D01 から画面の右端・20261211-D02 から幅 10dp・地表面は茶色の半透明の塗り・数値の欄の下端から右の操作列の上の端の少し上まで（20261212-D01。前は WP ボタン列の上まで）。目盛り（ラベルはテープの左）・中央の枠（左へ張り出す）・V/S のバー・矢印・WP の標高の印・地表面・海面・端の文字。20261210-D03。20261212-D02 から地表面・WP の標高・海面は印でテープの左から指す（20261212-D03 から印はいつも「AGL 80 ▶」「WP 410 ▶」と数字なしの「SEA ▶」（AltTapeBuilder.markText）。三角がテープに接する。20261212-D04 から三角は範囲の中なら ▶・上の端を越えたら ▲・下の端を越えたら ▼（AltMarkArrow。押し出した印は ▶）。印は地の四角なしで黒い縁取りの文字。地表面・海面の塗りは前の 60%（Tuning.ALT_TAPE_FILL_ALPHA_SCALE）。テープの外なら端に止める（WP は上・下、AGL は下、SEA は下・0 m 未満なら上）・重なると SEA を AGL のすぐ下に、WP は空いている行へ（下の端では下から SEA・AGL・WP）。中央の枠の近くの印は枠のすぐ上・すぐ下へ押し出し（▶ のまま）、その行の目盛りのラベルは書かない。AGL の値は設定「AGL のマイナス」に従う。D02 の ▲ / ▼・「MSL 20 ▶」はやめた）。右の操作列は ON でも右端（20261211-D01〜D02 の columnShiftPx はやめた）。下の端の文字は同じ高さの操作列のボタンの右まで（minLeft。20261211-D02））、読み込んだ結果のひとこと（LoadSummary）、設定画面の欄と項目の並び・閉じた欄の覚え・縮尺のマス・表のマス（SettingsOutline）、WP設定の一覧の行の折り返し（ItemWrap））
- `source` 端末の機能とつなぐ所（GPS、位置のサービス、リプレイの送出、ファイルの選択と記憶、ファイルの権限と開けるかの確かめ（FileAccess）、設定の保存（閉じた欄・スクロール位置も）、表示言語の切り替え、権限の状態、背景地図のファイルを読む、最高標高のファイルを読む（MaxElevStore）、AltitudeConverter で海抜高度を求める（MslAltitude）、軌跡と WP を選ぶ画面のファイル（PickerFiles。フォルダの一覧とスキャン・サムネイル・お気に入りのフォルダ（Documents/NavHUD/Favorites）のコピーと favorites.json。20261209-D07。20261210-D01 から許可は Documents/NavHUD だけで、Android 11 以降は MediaStore で NavHUD を先に作る（ensureAppDir））、設定ファイルの置き場所（SettingsFileStore。アプリの領域の files/settings_files。20261209-D04。20261209-D05 から書き出しは ACTION_CREATE_DOCUMENT でファイルに保存するだけで、FileProvider と cache/exports はない）、前回のファイルの覚えを SharedPreferences に置く（PrefsKeyValueStore））
- `ui` 画面（NavViewModel、メイン画面、HUD の Canvas、色、設定、WP設定、ファイルの画面（FileSheet。20261209-D06 から WP設定のインポート）、軌跡と WP を選ぶ画面（TrackPickerSheet・PickerUi。左の列の FILE。20261209-D06。20261209-D07 からプレビュー・タブ（お気に入り・軌跡・WP）・フォルダ・お気に入り。20261212-D03 から中央のブロックの上の行に選び方のモードと「読み込む」（いちばん下の「読み込む」はない。20261212-D04 から「読み込む」は右の端）・「ほかの場所から選ぶ…」はシアンの枠のボタン）、設定ファイルのまとまり・一覧・違いの画面（SettingsFilesUi。20261209-D04）、移動のプリセットの名前と色（PresetLabels）、開発用の画面）。`ui/theme` は配色
- 画面は Jetpack Compose の Canvas で描く。画面は `NavState`（計算済みの値）だけを見る。
  - 例外: 背景地図のデータ（`BaseMap`。大きいので）は NavState に入れず、`source/BaseMapStore` で読んで HUD の Canvas に直接渡す。
- リポジトリの一番上のフォルダ:
  - `art/` 空港の記号の SVG のひな形（アプリは読み込まない。形は `ui/HudCanvas` のコードで描く）
  - `tools/gm2basemap.ps1` 背景地図の変換（`mapdata/` の元のデータ → `app/src/main/assets/basemap.bin`）。使い方はスクリプトの先頭
  - `tools/gm2basemap_airportlist.ps1` 飛行場の一覧の資料を書く（gm2basemap.ps1 が読み込んで、毎回呼ぶ）
  - `tools/airport_ids.csv` 飛行場の番号（A001 など）の対応表。**番号は変えない・使い回さない**（新しい飛行場は続きの番号を変換が足す）
  - `tools/track2gpx.ps1` track.csv からエミュレータで再生する GPX を作る
  - `tools/hdg_walk_study.py` 歩くときの方位の出し方の調べ（20261121-D05-HDGWALK・20261122-HDGCORNER。歩きの track.csv をいくつでも渡すと、物差しの JSON と見比べの表を出す。アプリと同じく速さ・精度・方位を 32 ビットに丸めて読み、アプリの HDG と全点同じになる。曲がり角ごとの遅れ、精度が悪い所のあと落ち着くまでの物差し（20261122-D03）も書き出す。比べの表の「今の歩行の初期値」は D = 水平精度 × 1.0（4〜15 m）・5 秒前の位置から 4.2 m の形（20261124-D01。前の形も残す）。記録のフォルダに steps.csv があれば読む（20261124-D01）。歩きの記録 3 本（歩数なし）・4 本（歩数入り）で使う）。Python 3 の標準のライブラリだけ。記録・座標は入れない。使い方はスクリプトの先頭
  - `tools/smooth_study.py` 歩行の位置のなめらかさ・軌跡の線・予測の線の調べ（20261122-SMOOTH・WALK3。歩きの track.csv をいくつでも（車は --car）渡すと JSON を出す。歩きの記録 3 本（歩数なし）で使う。20261208-D01 からアプリの予測の線と同じ式の app_pred があり、--app-dump で点を書き出して PredictSampleTest の書き出し（app/build/predict_dump/）と比べる（20261209-D01 から方位だけの形。20261209-D02 から 4 つ目の距離環まで（環の半径は歩行 200 m・自動車 2000 m）・HDG が HLD の点は描かない（app_held）。20261209-D03 から --nup で North Up の線（3 つ目の距離環まで。歩行 150 m・自動車 1500 m）。位置の物差しは前の形の app_pred_speed で数える）。--pred-only で予測の線の物差しだけ）。Python 3 の標準のライブラリだけ。記録・座標は入れない。使い方はスクリプトの先頭
  - `tools/stop_hold_study.py` 止まっている間の向きの調べ（20261122-STOPHOLD。歩きの track.csv をいくつでも（車は --car）渡すと JSON を出す）。歩数を使う組、歩いている / 止まっているの判定と、それを TurnGate に入れた形（歩数入りの記録。20261124-D01・20261125-D01）も。tools/hdg_walk_study.py を読み込んで使う。Python 3 の標準のライブラリだけ。記録・座標は入れない。使い方はスクリプトの先頭
  - `tools/build_maxelev.py` 最高標高のファイルを作る（`mapdata/G04-d/` の国土数値情報 標高・傾斜度5次メッシュの ZIP 169 個 → `app/src/main/assets/maxelev.bin`。SPEC §8.10）。Python 3 と pyshp が要る（今の開発機には Python がない）。使い方はスクリプトの先頭
  - `docs/airports.html` 飛行場の一覧の資料（変換が basemap.bin と一緒に書き出す。**手で直さない**）
  - `docs/SPEC.md`（仕様）・`docs/cheatsheet.html` / `.pdf`（チートシート）・`docs/formats.html` / `.pdf`（ファイル形式の説明）・`docs/images/`（README の画像）

## 背景地図
- 仕様は SPEC §8。元のデータ（地球地図日本・山岳標高一覧の CSV・国土数値情報の空港データ・OurAirports の airports.csv と runways.csv）は `mapdata/`（git 管理外）に置き、`pwsh tools/gm2basemap.ps1` で変換する。
- 背景地図を作り直したら、`app/src/main/assets/basemap.bin`・`docs/airports.html`・`tools/airport_ids.csv` を一緒にコミットする（開発者がコミットする）。
- 線の項目・ランドマークの項目と初期値は `core/nav/MapItems.kt` と `NavSettings`（DEFAULT_MAP_ITEMS・DEFAULT_LANDMARKS）。見た目の寸法は `core/Tuning.kt`、色は `ui/HudColors`。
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
- 開発機の置き場所: `sample/session_20260814_075234/track.csv`（車の記録）、`sample/walk/session_20261121_132427/track.csv`（歩きの記録。WalkSampleTest と tools/hdg_walk_study.py で使う）、`sample/walk/session_20261122_121430/`・`session_20261122_132237/`（歩きの記録。20261122-WALK3 から。調べの道具と StopHoldAndStepsReplayTest で使う）、`sample/walk/session_20261122_213356/`・`session_20261125_164455/`・`session_20261125_165705/`・`session_20261125_170108/`（歩数（steps.csv）入りの歩きの記録。20261125-D01 から。調べの道具で使う）。PredictSampleTest（20261208-D01）は sample/walk の全部の記録と車の記録を使う（20261209-D01 から、予測の線の始まりの向きと画面の HDG の差も app/build/predict_dump/hdg_diff.csv に書く）
- track.csv を使うテストは、ファイルがなければ `Assume` でスキップする（失敗にしない）。
- 実機のリプレイは、左の列の FILE で出す「軌跡と WP」の画面の「軌跡」のタブから選ぶ。「フォルダ」は `ACTION_OPEN_DOCUMENT_TREE` で選んだフォルダの中（スキャンは手動）、「ほかの場所から選ぶ…」は Download フォルダの track.csv を `ACTION_OPEN_DOCUMENT` で選ぶ。どちらも許可を永続化（`takePersistableUriPermission`）して次回から再利用する。
- お気に入り（20261209-D07）は、軌跡と WP のファイルを Documents/NavHUD/Favorites にコピーし、組の一覧を同じフォルダの favorites.json に置く（元のファイルは動かさない）。20261210-D01 から読み書きの許可はアプリの保存フォルダ Documents/NavHUD だけ（Documents 全体の許可は、NavHUD を選び直したあと手放す）。エミュレータで試したファイル・フォルダは、試したあと消す。

## 保留中
- 画像の背景（SPEC §8.9 の保留の案）は使っていない（レポートの「次の作業」には挙げない）。
- 調整値（設定画面で変えられないしきい値・時間・寸法）は `core/Tuning.kt` に集めてある。設定画面で変えられる値の初期値は、プリセットの値（方位・到達の判定・縮尺・地図とランドマークの表・標高プロファイル・GS / ETA の平均・進み具合の係数）が `ReachProfile.CAR` / `ReachProfile.WALK`、共通の値が `NavSettings` の既定値（20261025-D01 に開発者の実機の設定に合わせた。表示モードだけは 20261025-D03 で ARC に戻した。ボタンの不透明度は 20261104-D01 で 80%、方位を止める / 戻す速度は 20261119-D01 で 4 / 6 km/h（調べ 20261108-R03-HOLD-SPEED）、歩行は 20261121-D06 で位置だけ・20261122-D01 で向きを求める距離 4 m・20261122-D03 で軌跡の点の間隔 3 m・20261122-D04 で軌跡のなめらかさ 3 m）。設定に出さない決まり: 20261122-D04 から向きを求める距離を水平精度に合わせて伸ばす（× 1.0・最長 15 m）、20261124-D01 から向きを変えるのは 5 秒前の位置から 4.2 m 離れたときだけ（どちらも全プリセット）。予測の線（試験）は 20261208-D01 からどのプリセットも初期値 OFF（曲がり方の上限 歩行 30°/秒・自動車 15°/秒は Tuning）。20261209-D01 に「線の長さ」を「予測する秒数」に替えた（保存の名前は前の predictLengthSec のまま）。予測の距離環は 20261209-D01 からどのプリセットも初期値 OFF（20261209-D03 から 10 本の枠。自動車 30・60・120 分・歩行 5・10・15 分が ON、4〜10 本目は OFF。画面に 1 本残す ON。20261211-D02 の WP の環も OFF）。高度の表示（試験。20261210-D03）はどのプリセットも全体 OFF（部品は地面に近づいたときの色のほか ON・目盛り 自動・最小の幅 自動車 50 m / 歩行 20 m・自動の秒数 30 / 60 秒・手動の幅 100 / 50 m・矢印 10 秒・V/S の振れ幅 2 / 0.5 m/s・警告の高さ 30 m）。進み具合の係数（WP の ETA と予測の距離環に掛ける）は 20261209-D02 から自動車 0.6・歩行 0.8。平均した方位線（20261122-D03〜20261125-R03。歩行 ON）は 20261208-D01 で外し、保存してある 2 つの値は読み込みのときに消す。
- 歩数（GpsLogger の steps.csv）は、zip から読み込んで知らせに合計を出し、REPLAY で流すだけで、今は向き・到達の判定などの計算には使っていない（SPEC §6.7。LIVE の歩数のセンサーはまだ作っていない）。
- 設定は、初期値から変えた所だけを保存する（SettingsCodec の形 2。`settingsFormat=2`）。初期値を変えると、変えていない端末はその値に付いていく（SPEC §5.6）。
- 設定ファイル（20261209-D04。SPEC §5.7）: 今までの保存の設定が「自端末の設定」（20261209-D06 に「自分の設定」から呼び方を替えた）で、ほかの設定ファイル（10 個まで）はアプリの領域の files/settings_files に JSON で置く。自端末の設定はどの操作でも書き換えない（自端末の設定を使っているときの設定画面の変更だけ。識別名・コメントは値ではないので変えられる）。書き出しの JSON に入るのは変えた所・設定ファイル名・識別名・コメント・アプリの版・端末の機種・Android の版だけ（位置や記録は入れない。docs/formats.html）。20261209-D05 から形式 2（識別名 shortName が要る）。まだ公開前なので前の形式（1）の読み込みはしない（アプリの領域に残っている形式 1 だけ書き直す）。上部バーのプリセットと識別名のボタンから、一覧で切り替えられる。書き出し・複製は 20261209-D06 から一覧の行の操作（その行の設定ファイル）。
- 画面は縦だけ（20261209-D06 に決めた）。

## 結果レポート（恒久ルール）
各ステップの作業完了時に、結果レポートを HTML で作成する。
- 出し方（20261211-D02 から）: HTML レポートは artifact として出すだけにし、ローカルのファイル（前の `docs/reports/<バージョン>.html`）には保存しない。作業用に作ったファイル（レポートの HTML・写真など）は、レポートを出したあと消す。記録は開発者が別途保管する。
- 確かめのためにレポートをブラウザで開くのは 1 つだけにする（同じものを 2 つのブラウザで開かない）。
- 1ファイルで完結させる。CSS はインライン、外部フォント・CDN・外部画像は使わない（フォントはシステムフォント指定のみ）。ブラウザで直接開いて読めること。
- 内容:
  1. 概要（今回やったことを2〜3行、バージョン、日付）
  2. テスト結果（`./gradlew test` の件数・成功・失敗・スキップ、クラスごとの表）
  3. 仕様の節ごとの状況（完了 / 一部 / 未着手 / 回答待ち）と §9 受け入れテストの達成状況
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
- 文書の更新は止めている（20261209-D07 から。仕様や動きの変更が多い間）。SPEC・README・チートシート・formats（html と pdf）は直さない。再開はユーザーが指示する。
  - CLAUDE.md だけは、作業の決まり・構成が変わったときに直す。
  - レポートの「直す所の一覧」には、文書の古い所は数えない。

## 回答の形式（恒久ルール）
- チャットでの回答はすべて日本語で書く。
- 実装前の確認のお願い（方針・レイアウト案など）も、HTML の artifact として出し（ローカルには保存しない）、チャットには要点とリンクだけを書く。
  HTML の形式は結果レポートと同じ規定（1ファイル完結、外部リソースなし）。

## 言葉（恒久ルール）
- 縮尺は「広域・詳細」で言う（「広い・狭い」「広げる・狭める」「拡大・縮小」は使わない。英語は Wide / Detail）。画面の文字・仕様書・README・チートシート・レポートとも同じ。

## チートシート（恒久ルール）
- 20261209-D07 から文書の更新は止めている（結果レポートの決まりを見る）。再開したら、次の決まりに従う。
- 画面や初期値が変わる作業のときは、同じ作業の中で `docs/cheatsheet.html` を直し、`docs/cheatsheet.pdf` も作り直す。
  PDF は Edge のヘッドレス印刷（`--headless --no-pdf-header-footer --print-to-pdf=...`）で作り、A4 縦・1ページであることを確かめる。

## ファイル形式の資料（恒久ルール）
- 20261209-D07 から文書の更新は止めている（結果レポートの決まりを見る）。再開したら、次の決まりに従う。
- ファイルの読み書き（WP リストの CSV・GPX、軌跡の track.csv・zip）を変えたときは、同じ作業の中で `docs/formats.html` を直し、`docs/formats.pdf` も作り直す。
  中身は今のコードで実際に読み書きしている内容に合わせる（推測で書かない）。PDF の作り方はチートシートと同じ（A4 縦。1ページに収まらなくてよい）。

## バージョン・コミット
- `app/build.gradle.kts` の `appVersionName`（`yyyyMMdd-Xnn`）だけを変える。versionCode は自動計算。
- `.githooks/` のフックがコミットメッセージの先頭にバージョンを入れる（`git config core.hooksPath .githooks`）。
- **コミットは開発者が自分で行う。** Claude はコミットしない。フックの確認などは一時リポジトリで行う。
