# 交付ログ

## v0.14.0（versionCode 14）― 2026-12-07
- APK: `dist/WorldNews_14.apk`（68,239,936 bytes。前回 WorldNews_13.apk → 今回 14）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.13 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 14 / versionName 0.14.0 を確認
- テスト: 79件全合格（従来70件＋新規9件：SummaryLogicTest ＋8件＝
  番号付きプロンプト／番号＋ラベルはラベル段で拾う／JSON段／
  番号段／箇条書き段／**実機の生出力フィクスチャ（文分割段で
  2行を拾い、3行目は作らない）**／散文3文で全行埋まる／
  1文だけの散文は要約にしない、SummaryDiagnosticsTest ＋1件＝
  段の記録 "parsed via sentences" の永続化往復。
  Roborazzi ゴールデンは無変更で検証モード合格）
- 内容: 実機結果を受けた修正。2026-12-07 20:29 の実機スクショで
  **生成そのものは実機で動いている**ことが判明（Gemini Nano が
  文章を返した）。失敗は「形式が取れませんでした」で、診断行の
  生出力はラベルなしの散文だった（"Pakistan has accused India's
  spy agency of orchestrating an attack on a copper mine. This
  incident raises serious concerns about espionage and cr…"）。
  ラベル必須パーサの全損が真因のため、多段の寛容パースに変更
  - 段構成: ①ラベル形式（従来）→ ②JSON形式（出力中のJSONを
    自前スキャンで抽出）→ ③番号・箇条書き形式 → ④文分割
    フォールバック（1文目＝起きたこと／2文目＝なぜ大事／
    3文目＝影響。2文なら2行だけ、1文だけは不採用）
  - プロンプトは番号付き3行（1. 2. 3.、ラベルは行内に補助で
    残す）指定に変更し、段③の命中率を上げた
  - どの段で拾ったかを診断ストアに記録（"parsed via …"、
    失敗記録と同じファイル）。文分割で拾えた場合は成功として
    再生成リトライを打ち切る
  - 全段失敗のときだけ従来の「形式が取れませんでした」
  - 生成→翻訳→表示、キャッシュ、probe／再試行ポリシー、診断
    保全は維持。他の機能・デザインは無変更。R8 明示OFFも維持
  - ビルド注記: assembleRelease は既知の lintVital 問題のため
    lintVital のみ除外して実行。それ以外は全タスク成功
  - 未確認: 実機で3行（または2行）の要約が実際に表示されるか
    は再確認待ち

## v0.13.0（versionCode 13）― 2026-12-07
- APK: `dist/WorldNews_13.apk`（68,223,552 bytes。前回 WorldNews_12.apk → 今回 13。
  バイト数は v0.11／v0.12 と偶然一致するが md5 は相違し中身は別物）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.12 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 13 / versionName 0.13.0 を確認
- テスト: 70件全合格（従来60件＋新規10件：SummaryLogicTest ＋3件＝
  抜粋予算ラダー／トークン目安／フェイクの詳細受け渡し、
  SummaryDiagnosticsTest 新規3件＝診断の永続化往復・300字キャップ・
  記事ごとの最新保持と20件での追い出し、ScreenScreenshotTest ＋4件＝
  probe成功／probe失敗の静かな表示／パース再試行3周目で成功／
  失敗時の小さな診断行。既存のパース失敗テストは再生成2周に合わせて
  生成回数3回に更新。Roborazzi ゴールデンは無変更で検証モード合格）
- 内容: 「端末AI組み込みガイド」（アイデアホリホリで実機実績）の
  教訓を Kotlin ネイティブ実装へ移植
  - R8確認: release の isMinifyEnabled は**元から false（OFF）**で、
    今回の実機失敗の主因ではなかった。isShrinkResources = false の
    明示と理由コメントを追加（再有効化の防止）
  - probe: checkStatus が例外で失敗したら新状態 CHECK_FAILED とし、
    シートを開いた記事で生成を直接試行。成功で AVAILABLE へ昇格、
    失敗は静かな1行表示のまま
  - 生成例外は1秒待って1回だけ再試行（AICore 初回初期化失敗対策。
    従来の即時リトライを置き換え）
  - パース失敗は最大2周まで再生成し、周ごとに抜粋予算を縮小
    （1200→600→300字）。入力トークン上限の目安（3400）も明記
  - 診断保全: 失敗の生詳細（例外クラス＋メッセージ／パース不能
    出力の断片、300字まで）を端末内ストアに保全（記事ごと最新・
    最大20件）。シートはカテゴリ文言＋小さな「診断:」行のみ
  - 生成側がモデル未取得を返したら状態を取得可能へ戻し、シートが
    取得ボタンを出し直す
  - モデルDLはシート内の明示ボタンからのみ（従来どおり）。
    要約の基本形・他の機能・デザインは無変更。サーバー送信なし
  - ビルド注記: assembleRelease は既知の lintVital 問題のため
    lintVital のみ除外して実行。それ以外は全タスク成功
  - 未確認: 実機で要約が実際に生成されるか（probe が実機の
    checkStatus 挙動に効くか、生成の実挙動・日本語の質・所要時間）
    は再確認待ち

## v0.12.0（versionCode 12）― 2026-12-06
- APK: `dist/WorldNews_12.apk`（68,223,552 bytes。前回 WorldNews_11.apk → 今回 12。
  バイト数は v0.11 と偶然一致するが md5 は相違し中身は別物）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.11 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 12 / versionName 0.12.0 を確認
- テスト: 60件全合格（従来54件＋新規6件：SummaryLogicTest ＋3件＝
  英語プロンプト／英語3行パース／英語ブロブ＋小文字ラベル、
  SummaryCacheTest ＋1件＝旧形式（v1）キャッシュの破棄、
  ScreenScreenshotTest ＋2件＝形式失敗のカテゴリ表示／
  リトライ成功、既存の生成失敗テストはカテゴリ表示＋リトライ
  回数の検証に更新、インセットテスト＋1件＝後述）。
  Roborazzi ゴールデン7枚（従来6枚＋新規 today_insets）を
  撮り直し・目視確認し、検証モードで全合格
- 内容: 実機フィードバック（Pixel系スクリーンショット2枚）への対応
  - 確認できた正常動作: 実配信・機械翻訳・Guardian写真・AJ代替
    ドット絵・細密世界地図は実機で動作
  - 不具合1（要約）: AICore 対応判定を通過したのに生成が失敗し
    「要約を作れませんでした」になっていた。要約パイプラインを
    組み替え：英語の見出し＋抜粋を入力し、英語プロンプトで
    英語3行（What happened / Why it matters / Impact）を生成 →
    既存の ML Kit 翻訳で3行を日本語化して表示。パーサは英語
    ラベル対応（大文字小文字不問、日本語ラベルも別名として維持）。
    Summarizer の結果型を SummaryOutcome（成功／失敗カテゴリ）に
    変更し、失敗理由を モデル未取得／生成エラー／形式が
    取れなかった で出し分け（生の例外は出さない）。失敗した
    記事は1回だけ自動リトライ。要約キャッシュは形式バージョン2
    で保存し、v0.11 の旧キャッシュは読み込み時に破棄
  - 不具合2（下部バー）: 下部タブバーにジェスチャーバーが重なり
    「保存／ふりかえり」ラベルが隠れていた。WindowInsets の
    systemBars 下インセットをタブバーの高さと下パディングに
    反映し（コンテンツの下マージンも連動）、記事シートの
    パネル下部余白にも加算。ステータスバー側は従来の上部
    パディングで対応済みであることを再確認。インセット0では
    従来形状のまま。検証は Robolectric で下28dpの systemBars
    インセットを模して配信し、タブバーの高さ・パディング・
    ラベル位置（帯域より上）とシートパネルの余白を構造
    アサートし、ゴールデン today_insets を目視確認
    （ラベル2つとも帯域の上に完全に出ている）
  - 既存機能・デザインは無変更（3出典RSS・翻訳・写真・保存・
    フィルタ・H版ドット絵）。サーバー送信なし
  - ビルド注記: assembleRelease は既知の lintVital 問題のため
    lintVital のみ除外して実行。それ以外は全タスク成功
  - 未確認: 実機で要約が実際に生成されるか（英語生成→翻訳の
    実挙動・日本語の質・所要時間）と、実機でのジェスチャー
    バー重なりの解消は再確認待ち

## v0.11.0（versionCode 11）― 2026-12-06
- APK: `dist/WorldNews_11.apk`（68,223,552 bytes。前回 WorldNews_10.apk → 今回 11。
  +約1.3MB は GenAI ライブラリ分）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.10 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 11 / versionName 0.11.0 を確認
- テスト: 54件全合格（従来40件＋新規14件：SummaryLogicTest 9件＝
  プロンプト生成・出力パース（標準3行／全角コロン・箇条書き・番号／
  行欠け／1行ブロブ／ゴミ出力→null）・フェイク契約・表示選択、
  SummaryCacheTest 1件＝永続化往復、ScreenScreenshotTest ＋4件＝
  シートでの要約表示（生成は1回だけ・入力は日本語訳）／未対応時の
  静かな状態表示／モデル取得→生成の導線／生成失敗の静かな表示）。
  Roborazzi ゴールデン6枚（today / today_live / today_live_all /
  sheet / saved / 新規 sheet_live_summary）を撮り直し・目視確認し、
  検証モードで全合格
- 内容: 本人の決定「端末内要約で試す」による **端末内AI 3行要約の試行**
  - 生成は ML Kit GenAI Prompt API（Gemini Nano / AICore、
    genai-prompt 1.0.0-beta5＝ミラーで取得できた最新）＋
    kotlinx-coroutines-core 1.11.0。サーバー送信は一切なし
  - 要約は記事シート内だけに、既存のドット枠・パレットで表示し
    「端末内AIの要約（試行）」ラベル付き。入力は見出し＋抜粋
    （日本語訳キャッシュがあればそれを入力）。結果は端末内
    JSON キャッシュに保存し再生成しない
  - 未対応端末・モデル未DL時は要約欄を出さず、シートに静かな
    状態表示1行のみ（未対応／確認中／取得中／取得導線ボタン）。
    生成失敗・パース不能は「要約を作れませんでした」の一言のみで、
    作れた行だけを出す（無い行は作らない）
  - 出力パースはラベル（起きたこと／なぜ大事／影響）方式で、
    全角コロン・箇条書き・番号・太字・1行ブロブに耐性を持たせた
  - バナー NOTE_LIVE を「実配信（RSS）・要約なし」→「実配信（RSS）」
    に変更（試行要約の実態に合わせた正直表示の追随）
  - 既存機能は無変更（3出典RSS・翻訳・写真・保存・フィルタ・
    H版ドット絵）
  - ビルド注記: assembleRelease は既知の lintVital 問題
    （android-37.2 の版数文字列を旧 AGP lint が解釈できない、
    ANDROID_BUILD_NOTES 記載・アプリコード無関係）のため
    lintVital タスクを除外して成功
- 未確認: 実機での生成可否（AICore 対応・モデルDLの実挙動）、
  日本語出力の品質（端末AIの制約で英語混じり等になる可能性）、
  3行要約の質、生成の所要時間。JVM では実生成はできないため
  フェイク生成器で表示・キャッシュ・未対応時の挙動を検証した

## v0.10.0（versionCode 10）― 2026-12-05
- APK: `dist/WorldNews_10.apk`（66,901,273 bytes。前回 WorldNews_9.apk → 今回 10）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.9 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 10 / versionName 0.10.0 を確認
- テスト: 40件全合格（従来39件＋新規1件：PixelArtTest の細密グリッド
  ＆階調チェック。既存の世界地図テストは 80×30 の寸法固定に更新）。
  Roborazzi ゴールデン5枚（today / today_live / today_live_all /
  sheet / saved）を新デザインで撮り直し・目視確認し、検証モードで
  全合格
- 内容: 本人が案ボード v3 から選んだ **H「細ドット・精密で綺麗」**
  方向へのドット絵の磨き上げ（正本：DESIGN_PIXEL_v1.md の v0.10 節）
  - 全14種を細密グリッドで描き直し：世界地図 40×15 → **80×30**
    （大陸を精密化、日本は淡ピンク／ピンク／濃ピンクの弧で列島の
    形が読める）、地球 24×24、しおり 20×22、更新 24×24、
    ロケット 24×30、星 18×18、旗 20×24、望遠鏡 28×21、
    人工衛星 28×16（サムネイルのプレースホルダも差し替え）、
    翻訳 28×18、原文 20×20、フロッピー 24×24、チェック 20×16、
    × 20×20
  - 陰影は2〜3階調：既存色を白／BG 方向へ45%混ぜた中間色
    （シアン淡 #90E8FA／シアン濃 #227A98／ピンク淡 #FF8CCA／
    ピンク濃 #911E68／紫濃 #481E99）と、小文字＝同じ色の半透明
    という陰ルール。新色相は追加なし
  - 枠は階段状コーナーを 2段→3段（1段 3dp→2dp、食い込み合計
    6dp は不変）に、区切りドットを 3dp＋間隔6dp → 2dp＋間隔4dp に
    細密化
  - 機能は完全無変更（3出典RSS・翻訳・保存・キャッシュ・
    フィルタ）。本文フォント・コントラスト（INK 17.64:1／
    MUTED 12.30:1）も無変更。煽り表現なし
  - **目視で発見した不具合を1件修正**: 細密グリッドでは
    PixelView のセル計算（整数割り算）が 0 に丸まり、表示枠より
    グリッドが大きいアイコン（星・地球・更新・翻訳・ボタン
    アイコン等）が描画されなくなっていた。小数割り算に修正し、
    修正後のゴールデンで全アイコンの表示を確認済み
- 未確認: 実機での細密ドットの見え方（ドットの粗さの体感、実機
  パネルでの階調の見え方）。JVM ゴールデンの目視確認までで、
  実機確認は待ち行列
- 備考: リリースビルドは従来どおり lintVital のみ除外（既知の環境問題）

## v0.9.0（versionCode 9）― 2026-12-05
- APK: `dist/WorldNews_9.apk`（66,901,277 bytes。前回 WorldNews_8.apk → 今回 9）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.8 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 9 / versionName 0.9.0 を確認
- テスト: 39件全合格（従来37件＋新規2件：FeedTest の Guardian パースと
  3出典マージ／フィルタ）。Roborazzi ゴールデンに未フィルタの3出典
  一覧 `today_live_all.png` を追加して撮り直し・目視確認済み
  （紫バッジ＋写真＋チップを確認）、検証モードで全合格
- 内容: 本人の決定「写真つきの出典を1つ足す」を実装
  - 実測（2026-12-05、curl 1回）: The Guardian World RSS
    （https://www.theguardian.com/world/rss）は HTTP 200、45件中
    45件全てに `<media:content>` 画像あり（付与率100%、同一写真の
    140/460/700px の3サイズ、type/medium 属性なし）。第一候補のまま
    採用し、代替候補（NPR／DW 等）の実測は不要になった
  - 統合: FeedSources に GUARDIAN を追加し、従来どおり時刻順
    マージ＋URL 重複除去で上位10件（10件の選び方は無変更、出典
    ごとの枠確保なし）。集約フィード（Google News 等）は使わない
  - 出典フィルタチップは実在する出典だけ出す現行仕様のまま
    「The Guardian」チップが追加（紫ドット）。出典バッジ／色バーは
    紫 #7B2FF7（既存パレット内の未使用色、新色なし）。バッジ文字は
    INK 色（紫地に BG 文字では 3.3:1 しかないため。INK で約5.7:1）
  - パーサ改善: media:content が複数ある場合は「700px 以下の最大幅」
    を選択（Guardian では 700px 版）。従来の優先順
    （media:content＞media:thumbnail＞画像 enclosure）は維持
  - 翻訳・保存・フィードキャッシュ・サムネイル表示は3出典目にも
    そのまま適用。他の機能・デザイン・コントラストは無変更
- 未確認: 実機での見え方と3出典取得の実挙動（JVM ではフィクスチャ
  ＋ゴールデンで検証）。実機で最初に見る項目：Guardian 記事の写真
  表示と紫バッジの馴染み具合、朝の時間帯の出典バランス
- 備考: リリースビルドは従来どおり lintVital のみ除外（既知の環境問題）

## v0.8.0（versionCode 8）― 2026-12-05
- APK: `dist/WorldNews_8.apk`（66,901,277 bytes。前回 WorldNews_7.apk → 今回 8）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.7 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 8 / versionName 0.8.0 を確認
- テスト: 37件全合格（従来29件＋新規8件：FeedTest＋2、ThumbnailTest 5、
  画面テスト＋1）。Roborazzi ゴールデン today_live をサムネイル表示で
  撮り直し・目視確認済み、検証モードで全合格
- 内容: 本人の指示「記事からサムネ用の写真を持ってきて表示する」を実装
  - フィード実測（2026-12-05、curl で各1回）: BBC World は 32/32 件に
    `<media:thumbnail width="240" height="134" url="https://ichef.bbci.co.uk/…"/>`
    あり（付与率100%）。Al Jazeera は 25 件中、画像要素ゼロ
    （media:thumbnail／media:content／enclosure／description 内 img
    のいずれも無し）→ AJ 記事は常にドット絵プレースホルダになる
  - パーサは media:content（画像）＞ media:thumbnail ＞ 画像 enclosure
    の優先順で取得（AJ が将来配信を始めても拾える形）。記事ページの
    スクレイピングは一切しない
  - 画像読み込みは自前実装（`data/Images.kt`：HttpURLConnection＋
    BitmapFactory、ライブラリ不使用）。メモリ LRU 約12MB＋ディスク
    キャッシュ（filesDir/thumbs/、URL の SHA-256 名、上限80件・
    古い順に削除）。保存記事はスナップショットの URL で同じ
    キャッシュを引くため写真も一緒に残る
  - 表示: リスト各行に固定枠 96×72dp（ドット枠 PixelFrame＋中心
    切り抜き）、シートに全幅×190dp。画像なし／失敗時は人工衛星の
    ドット絵プレースホルダが同じ枠で静かに代替（行の高さ不変）。
    シートでは BBC ichef の同一画像を標準 640 幅で取得
  - 前回取得分表示中（オフライン）は allowNetwork=false で
    キャッシュ済み画像だけを表示し、取りに行かない
  - 出典バッジ・色バーの仕組みは無変更（写真の隣に常に出典が出る）
  - 他機能は無変更（RSS実配信・フィルタ・保存／既読・翻訳・正直表示）
- 未確認: 実機での画像表示速度・見え方（JVM ゴールデンはテスト用
  画像で確認）。実機で最初に見る項目：BBC 写真の読み込み体感と
  AJ プレースホルダの馴染み具合
- 備考: リリースビルドは従来どおり lintVital のみ除外（既知の環境問題）

## v0.7.0（versionCode 7）― 2026-12-05
- APK: `dist/WorldNews_7.apk`（66,901,277 bytes。前回 WorldNews_6.apk → 今回 7。
  ドット絵は全てコード描画のためサイズ増は最小限）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.6 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 7 / versionName 0.7.0 を確認
- テスト: 29件全合格（従来25件＋新規 PixelArtTest 4件）。Roborazzi
  ゴールデン4枚（today / today_live / sheet / saved）を新デザインで
  撮り直し、目視確認のうえ検証モードでも合格
- 内容: 本人の指示「全体を綺麗なドット絵でデザインし直して。ドットの
  イラストやアイコンをふんだんに使って楽しい感じに」を受け、デザインF
  の世界観のままドット絵を主役へ格上げ（正本 `design/DESIGN_PIXEL_v1.md`）
  - ドット絵は原則コード描画（`ui/PixelArt.kt`、グリッド定義→Canvas、
    アンチエイリアスなし）。画像生成イラストは不使用（色・粒度の統一と
    APKサイズのため）。アセット14種：世界地図／地球／しおり／更新／
    ロケット／星／旗／望遠鏡／人工衛星／翻訳吹き出し／原文を開く矢印／
    フロッピー／チェック／閉じる
  - ヘッダーに世界地図（大陸シアン、日本はピンク）、終了部にロケット
    ＋星、保存画面の空状態に望遠鏡、見出しに星、シート上部に星3つ、
    シートのボタンにアイコン（矢印／フロッピー／×）
  - 全ての枠（バッジ・チップ・ボタン・バナー・タブのピル）を階段状
    コーナーのドット枠（PixelFrameDrawable）に統一。区切りはドット
    点線、チップのドットは四角に
  - 機能は無変更（RSS実配信・出典フィルタ・保存／既読・キャッシュ・
    正直表示・ML Kit翻訳）。本文フォント・コントラスト（INK 17.64:1、
    MUTED 12.30:1）・minimal監査で消したノイズは維持。煽り表現なし
  - 副次修正: シートのパネルが下部タブバー（elevation 4dp）の裏に
    潜り「保存する」ボタンが隠れる不具合を発見し、オーバーレイに
    elevation 8dp を付けて修正（ゴールデンで両ボタンの表示を確認）
- 未確認: 実機での見え方（ドット絵の粗さの体感・色の見え方）は
  実機待ち行列。JVMゴールデンでの目視確認まで
- 備考: リリースビルドは既知の環境問題のため lintVital のみ除外

## v0.6.0（versionCode 6）― 2026-12-02
- APK: `dist/WorldNews_6.apk`（66,884,893 bytes。前回 WorldNews_5.apk → 今回 6。
  ML Kit の翻訳ネイティブライブラリ `libtranslate_jni.so` を4 ABI分同梱する
  ため v0.5 の約2.6MB から大幅に増加）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.5 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
  - aapt badging で versionCode 6 / versionName 0.6.0 を確認
- テスト: 25件全合格（従来16件＋新規9件：翻訳キャッシュ2＋表示選択
  ロジック／フェイク契約4＋画面3）。内訳は FeedTest 7＋ロジック4＋
  永続化1＋画面7＋TranslationCache 2＋TranslationDisplay 4。
  Roborazziゴールデンは today_live を新表示（フェイク訳文の日本語表示）
  で取り直し、検証モードでも合格。
- 内容: 本人の選択（ML Kitで実装）を受け、端末内自動翻訳（英→日）を追加。
  - 依存: `com.google.mlkit:translate:17.0.3`（ローカルミラー経由で
    取得可能であることを事前確認のうえ採用）。APIキー・課金なし、
    翻訳処理は端末内のみ
  - 表示切替: 実配信モードに日本語（訳文）／原文の小さなトグルを追加。
    既定はモデル準備ができていれば日本語。選択は SharedPreferences に保持
  - 初回導線: モデル未取得時は「日本語訳には翻訳モデルの取得が必要です
    （約30MB・Wi-Fi推奨）」＋「取得する」ボタンのみ。状態は
    未取得／取得中／準備完了／失敗を表示。DL前は原文表示のみで圧なし
  - キャッシュ: 訳文は端末内JSONストア（world-news-translations.json）に
    記事ID（URL）キーで保存し再翻訳しない。保存記事も同じIDで訳文が付く
  - 正直な明示: 訳文表示時は「機械翻訳」の注記（リストはトグル行に1回、
    シートはメタ行に表示）。3行要約とは別物と分かる文言に留めた
  - 失敗時: その記事だけ原文のまま＋小さな「原文」表示。全体は止めない
  - minimal方針: 追加UIはトグルと準備導線だけ。新色・新フォントなし
  - 翻訳処理は `Translator` インターフェース越し（実機=MlKitTranslator、
    JVMテスト=フェイク）。モデル状態の確認は RemoteModelManager で実施
- 未確認: 実機での言語モデルダウンロード（Play services 経由）と
  実際の翻訳品質は未確認。JVMでは実翻訳不可のためフェイクで検証した。
  実機で最初に確かめる項目: 初回DLの所要時間と、見出し訳の自然さ。
- 備考: リリースビルドは既知の lintVital（android-37.2 環境問題）のみ除外。

## v0.5.0（versionCode 5）― 2026-12-02
- APK: `dist/WorldNews_5.apk`（2,566,705 bytes。前回 WorldNews_4.apk → 今回 5）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.4 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
- テスト: 16件全合格（FeedTest 7＋ロジック4＋永続化1＋画面4、
  Roborazziゴールデンを新表示で取り直し→検証モードでも合格。
  today／today_live／sheet／saved の4枚を目視確認済み）
- 内容: 本人の実機スクショ指摘（見づらい）を受け、minimal スキルの
  第2次監査（正本 `design/NOISE_AUDIT_v2.md`）で文字を形へ置換。
  出典は「出典：」テキスト行を全廃し左端の出典色バー＋短名バッジ
  （BBC=ピンク／AJ=シアン）へ、STAGEは数字チップへ、記事の区切りは
  線→バー＋余白へ、抜粋はリストで最大2行・14sp化、下部タブは全面
  ピンクベタ（白文字 3.42:1）を廃しアイコン＋ピル型インジケーターへ、
  更新はリフレッシュアイコン付きボタン形へ、チップは字形統一＋
  出典色ドット追加。MUTED を #A6B0DE（9.12:1）→ #C3CDF2（12.30:1）に
  引き上げ、ピクセルフォントは画面タイトルだけに削減。機能は
  v0.4.0 から変更なし。
- BBC 偏りの確認: 不具合ではない。2026-12-02 13:41 JST の実測で
  BBC World の最新記事が 12/1 22:32 UTC と古く、時刻順マージの
  上位10件が全て Al Jazeera になるのが必然だった。チップは今日の
  10件に実在する出典だけを出す仕様どおり。詳細は監査 v2 に記録。
- 備考: リリースビルドは既知の lintVital（android-37.2 環境問題）のみ
  除外。人間の初見テスト（3秒テスト／無読テスト等）は未実施＝仮判定。

## v0.4.0（versionCode 4）― 2026-12-02
- APK: `dist/WorldNews_4.apk`（2,564,221 bytes。前回 WorldNews_3.apk → 今回 4）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1〜v0.3 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （従来と同一＝上書きインストール可能）
- テスト: 16件全合格（FeedTest 7＋ロジック4＋永続化1＋画面4、
  Roborazziゴールデンを新表示で取り直し→検証モードでも合格。
  today／saved を目視確認済み）
- 内容: minimal_information_design スキルでノイズ監査を実施し反映
  （正本 `design/NOISE_AUDIT_v1.md`）。全39項目を必須14／支援11／
  ノイズ14に仕分けし、ノイズ率 35.9% → 0%。バナーは短ラベル化
  （LIVE 64字→13字、正直明示は維持）、終了表現は「今日はここまで」
  1本化＋星装飾削除、時刻はシートを正本に（リストから削除）、
  過去記事はコンパクト行化（保存画面の同時表示TextView 188→47）、
  ピクセルフォントは3か所（タイトル／STAGE／タブ）に限定。
  機能は v0.3.0 から変更なし。
- 備考: リリースビルドは既知の lintVital（android-37.2 環境問題）のみ
  除外。人間の初見テスト（3秒テスト等）は未実施＝仮判定の範囲。

## v0.3.0（versionCode 3）― 2026-12-02
- APK: `dist/WorldNews_3.apk`（2,564,213 bytes。前回 WorldNews_2.apk → 今回 3）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1・v0.2 と同じプロジェクト専用鍵 `.local/worldnews.keystore`
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （v0.2 と同一＝上書きインストール可能）
- テスト: 16件全合格（FeedTest 7＋ロジック4＋永続化1＋画面4、
  Roborazziゴールデンを新デザインで取り直し→検証モードでも合格。
  today／today_live／sheet／saved の4枚を目視確認済み）
- 内容: デザイン F「ネオ・レトロゲーム」を全画面に適用（正本
  `design/DESIGN_F_NEO_RETRO.md`）。濃紺 `#0A0A26` 基調、ネオンピンク
  `#FF2E9E`／シアン `#35D6F5`、STAGEラベル、ブラケット囲みチップ、
  選択タブはピンクブロック＋▶。機能は v0.2.0 から変更なし。
- フォント: DotGothic16（ドット絵風日本語フォント、SIL OFL 1.1）を
  google/fonts から取得し `res/font/dotgothic16.ttf` に同梱。装飾
  ラベル専用（タイトル／日付／STAGE／チップ／タブ／ボタン）で、
  見出し・抜粋・バナーは通常フォント。ライセンス文は
  `FONT_LICENSE_DotGothic16.txt`。
- 煽り要素は入れていない: ポイント・スコア表示なし（ボード絵の
  +100 POINTS 等は不採用）。バナー文言は v0.2 のまま。
- 備考: リリースビルドは従来どおり lintVital のみ除外（既知の環境問題）。

## v0.2.0（versionCode 2）― 2026-12-02
- APK: `dist/WorldNews_2.apk`（1,755,385 bytes。前回 WorldNews_1.apk → 今回 2）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: v0.1 と同じプロジェクト専用鍵 `.local/worldnews.keystore` を継続使用
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （v0.1 と同一＝上書きインストール可能）
- テスト: 16件全合格（従来8件＋新規 FeedTest 7件＋画面テスト1件追加、
  Roborazziゴールデン検証モードで最終確認。新規ゴールデン today_live.png）
  - FeedTest: BBC／Al Jazeera形式フィクスチャのパース、pubDate解釈、
    時刻順マージ＋重複除去＋10件選定、フィードキャッシュ往復、
    保存したRSS記事がフィードから消えても残ること、出典フィルタ
  - 画面: 実配信モードで要約ラベル（起きたこと等）を出さないことも検証
- 実フィード疎通確認（2026-12-02、curlで各1回）:
  BBC World HTTP 200・25件、Al Jazeera HTTP 200・25件
- 内容: 実RSS取得を追加（起動時＋更新ボタン、端末側取得）。
  本人の選択どおり要約なし：見出し（原文）／出典／公開時刻／RSS説明文
  （原文抜粋）のみ。バナーは状態に応じて「実配信（RSS）・要約なし版」／
  「前回取得分を表示中」／サンプル明示を切替。
- 地域フィルタの扱い: RSSに地域情報が無いため、実配信中は出典フィルタ
  （すべて／BBC／Al Jazeera）に置き換え。サンプル中は地域フィルタのまま。
- INTERNET権限を追加。取得は公式RSSのHTTPS GETのみ。
- 備考: リリースビルドは v0.1 と同じく lintVital のみ除外（既知の環境問題）。

## v0.1.0（versionCode 1）― 2026-12-02
- APK: `dist/WorldNews_1.apk`（1,746,541 bytes）
- パッケージ: com.taigashinohara.worldnews / 表示名「今日の世界」
- 署名: プロジェクト専用鍵 `.local/worldnews.keystore`（debug/release共通）
  - apksigner verify 成功、証明書 SHA-256:
    6dcca93926f88533915a9fe8f45216e10115c7b14b32714254115d0be19751b6
    （keystore の指紋と一致を確認）
- テスト: 8件全合格（ロジック4＋永続化1＋画面スクリーンショット3、
  Roborazziゴールデン検証モードで最終確認）
- 内容: 同梱サンプル版（今日＋過去2日×10件）。実ニュース配信・自動要約は
  未接続で、画面上部にその旨を明示。
- 備考: リリースビルドは既知の lintVital（android-37.2 のバージョン文字列を
  旧lintが読めない環境問題）のみ除外して実行。それ以外は全タスク成功。
