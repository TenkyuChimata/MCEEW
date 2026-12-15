# MCEEW

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md)

MCEEW は、Wolfx が提供する緊急地震速報や地震情報、津波情報を Minecraft に配信するプラグインです。
単独のサーバーで利用でき、プロキシを経由してネットワーク全体に通知することもできます。

## 主な機能

- **緊急地震速報・地震早期警報**を、気象庁（JMA、予報・警報）、四川省、福建省、台湾中央気象署（CWA）、中国地震台網（CENC）、重慶市から受信します。CWA の速報は Wolfx から配信される場合に限り利用できます。
- **気象庁の地震情報と CENC の地震速報**をチャットで確認したり、コマンドで最新の情報を照会したりできます。JMA の観測震度や、CENC の自動判定・正式判定の区別も表示します。
- **気象庁の津波情報**では、警報・注意報や対象地域の変更、観測結果をお知らせします。**気象庁の特別地震情報**では、南海トラフと北海道・三陸沖に関する情報を扱います。
- **通知する震度の下限**を 7 種類の配信データごとに設定できます。判定には各配信元の予想値、観測値、参考値を使います。初期設定では下限を設けていません。
- **チャット表示**では配信元、発表状況、最大震度を先に示します。通常は 6～8 行で、方位付きの座標と現地時刻のほか、対象地域の概要や発表機関のコメントがあれば併記します。
- **ボスバー**で予想・観測・参考の最大震度を表示します。Spigot、Paper、Folia、Velocity で利用でき、続報が届くと同じバーを更新します。初期設定は 30 秒間、プレイヤー 1 人につき最大 3 本です。
- **通知方法**はチャット、タイトル、効果音、ボスバーから選べます。対応する通知方法は初期設定ですべて有効です。権限で配信先を絞り込めるほか、プロキシでは接続先サーバーやグループも指定できます。
- **表示言語**は英語、日本語、簡体字中国語、繁体字中国語から選べます。コマンドヘルプ、メニュー、照会画面、操作結果、設定ファイルのコメントに適用されます。通知や公式電文は元の言語のままです。

ゲーム内の通知は配信元やサーバーの接続状況に左右されます。緊急時は公的機関の発表や地域の避難指示に従ってください。
[Wolfx のデータ利用上の注意](https://wolfx.jp/en/docs/open-api)

## ダウンロードと動作要件

通知を配信するサーバーまたはプロキシに合った JAR を選んでください。
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC（Bukkit 版）](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| プラットフォーム | 配布 JAR | Java | 対応する通知方法 |
| --- | --- | --- | --- |
| Spigot または Paper 1.13.2 以降、Folia 1.19.4 以降 | `MCEEW-2.11.0.jar` | プラグインは 11 以降 | チャット、タイトル、効果音、ボスバー |
| Velocity 3.4.x、3.5.x、4.x | `MCEEW-Velocity-2.11.0.jar` | 3.4.x は 17 以降、3.5.x は 21 以降、4.x は 25 以降 | チャット、タイトル、効果音、ボスバー |
| BungeeCord または Waterfall 1.21 最終版 | `MCEEW-BungeeCord-2.11.0.jar` | プラグインは 11 以降 | チャット、タイトル |

サーバーやプロキシがこれより新しい Java を必要とする場合は、そちらの要件に従ってください。
Velocity でボスバーを表示するには Minecraft Java Edition 1.9 以降が必要です。効果音を再生するには Java Edition 1.19.3 以降でバックエンドサーバーに接続している必要があります。

## インストールとアップグレード

1. サーバーまたはプロキシを停止し、対応する JAR を `plugins/` ディレクトリに入れます。更新時は古い JAR と入れ替えます。**ネットワーク全体に配信する場合はプロキシにだけ MCEEW を導入してください。** バックエンドにも導入すると通知が重複することがあります。
2. サーバーまたはプロキシを起動します。設定ファイルは Bukkit と BungeeCord/Waterfall では `plugins/MCEEW/config.yml`、Velocity では `plugins/mceew/config.yml` です。
3. 配信元と通知方法を選びます。[`language: auto`](docs/CONFIGURATION.ja.md#表示言語) のままなら JVM の既定のロケールに従い、対応する言語がない場合は英語で表示します。`language` に `en`、`ja`、`zh-CN`、`zh-TW` のいずれかを指定することもできます。
4. `/eew reload` で変更を反映します。`/eew info jma` で最新の地震情報を確認できます。`/eew test alert` ではテストと明記したサンプルをプレイヤーに送信します。

**2.10.0 から更新する場合**、Bukkit は変更前の設定を `config.yml.v10.bak` に保存し、設定バージョンを 10 から 11 に更新します。
Velocity と BungeeCord/Waterfall の設定バージョンは 1 のままです。どの環境でも `language: auto` が追加され、カスタムテンプレートは維持されます。

チャット通知を無効にしていた場合も、更新後はボスバーが有効になります。
既定で無効にするには、Bukkit では `Action` の下、Velocity では `notifications` 内の `defaults` の下に `bossbar: false` を指定します。Velocity では配信元やバックエンドごとの上書き設定も確認してください。
各環境の設定例は[設定とアップグレードのガイド](docs/CONFIGURATION.ja.md#ボスバー)をご覧ください。

## コマンドと権限

`/mceew` は `/eew` の別名です。初期設定では全プレイヤーが通知を受け取ります。

| コマンド | 利用者 | 機能 |
| --- | --- | --- |
| `/eew` | 全員 | プラグインのバージョンとコマンドヘルプを表示 |
| `/eew info jma`、`/eew info cenc` | 全員 | 気象庁の地震情報または CENC の地震速報の最新版を表示 |
| `/eew info tsunami` | 全員 | 津波の発表状況と対象の沿岸を表示。最新の情報を確認できない場合はその旨を表示 |
| `/eew info special [product]` | 全員 | 特別地震情報を発表日時付きで一覧表示。電文コードを付けると公式の本文を表示 |
| `/eew test <source>` | 管理者 | テストと明記したサンプルをプレイヤーに送信。`/eew test` で使用できるサンプルを一覧表示 |
| `/eew reload` | 管理者 | `config.yml` の変更を反映 |

Bukkit ではコンソールまたは OP 権限のあるアカウントでテストと再読み込みを実行します。
プロキシの管理者には `mceew.admin` を付与してください。配信元別の通知権限やプロキシでの配信先の指定方法は設定ガイドをご覧ください。

## スクリーンショット

Minecraft Java Edition 1.21.11 のシングルプレイ用デモワールドで、Wolfx の電文をローカルで再生し、チャット欄を閉じた状態で撮影しました。
バーの色と長さは各配信元の階級に沿った揺れの強さを示します。長さは次の更新まで変わりません。画像を選択すると原寸で表示されます。

| JMA 緊急地震速報 | CENC 地震速報 |
| --- | --- |
| [![JMA の警報最終報。最大予測震度 7、警報対象地域の概要と座標を表示](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![CENC の正式判定。参考烈度 5 度、発生時刻と発表時刻を個別に表示](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

<details>
<summary>その他の速報・観測結果・特別地震情報</summary>

| 四川省の地震早期警報 | 重慶市の地震早期警報 |
| --- | --- |
| [![四川の警報。予想烈度 6 度、深さの推定値なし](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) | [![重慶の警報。予想烈度 6 度、深さと座標を表示](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

| 福建省の地震早期警報 | CWA 地震早期警報 |
| --- | --- |
| [![福建の警報。マグニチュード 3.1、震度バーなし](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA の警報。予測震度 2 と警報 ID を表示](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC 地震早期警報 | JMA 地震情報 |
| --- | --- |
| [![CENC の警報。予想烈度 6 度、マグニチュード 4.4](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![JMA の観測震度 1 と津波に関する公式コメント](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) |

| JMA 津波警報 | JMA 特別地震情報 |
| --- | --- |
| [![津波警報。対象の沿岸と予想される高さ、第 1 波の到達予想時刻を表示](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![南海トラフの定例解説と全文を確認するコマンド](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

</details>

## bStats

[![Bukkit の利用統計](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity の利用統計](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord と Waterfall の利用統計](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)

## ビルド

Maven と JDK 25 を用意し、リポジトリのルートで `mvn clean verify` を実行します。
配布用 JAR は各プラットフォームのモジュールの `target/` ディレクトリに生成されます。

## ライセンス

[GNU General Public License バージョン 3.0](LICENSE)
