# NavHUD（目標針路案内アプリ）

航空機の ND 風の画面で、WP（目標地点）までの方位・距離・時刻を案内する、地上用の Android アプリです。

<img src="docs/images/main.jpg" width="300" alt="メイン画面">

## できること

- 次の WP の方位・距離・到着予想と、目標時刻・締切までの残り時間を出す
- WP への到達を判定して、次の WP へ進む
- 次の WP が入る縮尺を自動で選ぶ
- 進行方向が上（ARC）と、北が上（North Up）を切り替える
- 海岸線・道路・鉄道・空港・山頂などの地図を、通信なしで描く
- 高度・昇降率・地上高と、何分後にどこまで進むかの予測の環を出す
- 走った軌跡を記録する。画面を離れた後も続けられる
- 軌跡を再生する（REPLAY）。速さの変更とコマ送りもできる
- WP をアプリの中で編集し、CSV に書き出す
- 自動車・歩行・航空機・カスタムのプリセットで、設定をまとめて替える
- 設定をファイルに書き出し、読み込む
- 数値の欄のタップで、画面の明るさを切り替える
- WP までの距離に合わせて、音や声で知らせる
- 日本語と英語で使える

航空機の航法の計器の代わりにはしないでください。

## 使い始め方

Android 8.0 以降の端末で、[Releases](../../releases) から APK をダウンロードしてインストールします。

## 資料

- [チートシート](docs/cheatsheet.pdf)：画面の見方と操作
- [仕様書](docs/SPEC.md)：動きの決まり
- [ファイル形式](docs/formats.pdf)：軌跡・WP・設定ファイルの形
- [飛行場の一覧](docs/airports.pdf)：地図に出す空港と略号
- [WP エディタ](https://eightbrows.github.io/navhud-wp-editor/)：ブラウザで WP のリストを作る

## データの出典

- 背景地図：「地球地図日本」（国土地理院）（https://www.gsi.go.jp/kankyochiri/gm_jpn.html）をもとに作成
- 山頂：「日本の主な山岳標高一覧（1003山）」（国土地理院）をもとに作成
- 空港：「国土数値情報（空港データ）」（国土交通省）（https://nlftp.mlit.go.jp/ksj/gml/datalist/KsjTmplt-C28-2021.html）をもとに作成
- 空港の略号、自衛隊・米軍の飛行場、滑走路：OurAirports（https://ourairports.com/data/）（パブリックドメイン）
- 地上高：国土数値情報（標高・傾斜度5次メッシュ）（国土交通省）を加工して作成
- WP の音の声：音声モデル Kokoro-82M（https://huggingface.co/hexgrad/Kokoro-82M）で作成（[Apache License 2.0](licenses/VOICE_LICENSE.txt)）

## ライセンス

[Apache License 2.0](LICENSE)
