# MCEEW

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md)

MCEEW 將 Wolfx 提供的地震預警、地震報告和海嘯資訊帶入 Minecraft。可在單一伺服器上執行，也可透過代理伺服器向整個伺服器群組傳送通知。

## 功能

- **地震預警**來自日本氣象廳（JMA 緊急地震速報，含預報和警報）、四川、福建、中央氣象署（CWA）、中國地震台網（CENC）和重慶。能否收到 CWA 預警取決於 Wolfx 是否提供該資料。
- **JMA 地震資訊和 CENC 地震速報**支援聊天通知和查詢。玩家可透過最新一報瞭解 JMA 實測震度、CENC 自動測定或正式測定結果。
- **JMA 海嘯資訊**包括警報、注意報、區域變化和觀測結果。**JMA 特別地震資訊**涵蓋南海海槽和北海道至三陸近海的通報。
- **最低震度或烈度**可依資料來源分別設定。七個資料來源可依預估值、實測值或參考值過濾，預設均不過濾。
- **精簡的聊天通知**優先顯示來源、狀態和最大震度或烈度。一般通知佔六至八行，列出附方位的座標、當地時間，以及可用的受影響地區摘要或官方說明。
- **Boss 血條**在 Spigot、Paper、Folia 和 Velocity 上顯示預估、實測或參考的最大震度或烈度。後續報告會更新同一條 Boss 血條。預設顯示 30 秒，每名玩家最多同時顯示三條。
- **通知管道**包括聊天、標題、音效和 Boss 血條，受支援的管道預設皆已啟用。可用權限控制接收範圍，代理伺服器還可依後端伺服器或伺服器群組指定接收者。
- **介面語言**適用於指令說明、選單、查詢、操作結果與設定檔註解。支援英文、日文、簡體中文和繁體中文。通知與官方電文皆保留原文。

遊戲內的通知會受到上游資料來源及伺服器連線狀況影響。遇到緊急情況，請以官方預警和當地疏散指示為準。
[Wolfx 資料使用說明](https://wolfx.jp/en/docs/open-api)

## 下載與系統需求

請根據負責傳送通知的伺服器或代理伺服器選擇 JAR 檔案。
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC（Bukkit 版）](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| 平台 | 發布檔案 | Java 版本 | 支援的通知管道 |
| --- | --- | --- | --- |
| Spigot 或 Paper 1.13.2+、Folia 1.19.4+ | `MCEEW-2.11.0.jar` | 外掛程式需要 11+ | 聊天、標題、音效、Boss 血條 |
| Velocity 3.4.x、3.5.x 或 4.x | `MCEEW-Velocity-2.11.0.jar` | 3.4.x 需要 17+，3.5.x 需要 21+，4.x 需要 25+ | 聊天、標題、音效、Boss 血條 |
| BungeeCord 或 Waterfall 1.21 最終版 | `MCEEW-BungeeCord-2.11.0.jar` | 外掛程式需要 11+ | 聊天、標題 |

如果伺服器或代理伺服器對 Java 版本的要求更高，請依照該平台的需求安裝。Velocity 的 Boss 血條需要 Minecraft Java 版 1.9 或更高版本。播放音效需要 Java 版 1.19.3 或更高版本，且玩家須已連線到後端伺服器。

## 安裝與升級

1. 停止伺服器或代理伺服器。將對應的 JAR 檔案放入 `plugins/` 目錄，升級時替換舊檔案。**如需全服通知，只在代理伺服器安裝 MCEEW。** 後端同時安裝可能導致重複通知。
2. 啟動伺服器或代理伺服器。Bukkit 和 BungeeCord/Waterfall 的設定檔為 `plugins/MCEEW/config.yml`，Velocity 為 `plugins/mceew/config.yml`。
3. 選擇資料來源和通知方式。保留 [`language: auto`](docs/CONFIGURATION.zh-TW.md#語言) 即可依 JVM 的預設地區設定選擇語言，找不到對應語言時使用英文。也可將 `language` 設為 `en`、`ja`、`zh-CN` 或 `zh-TW`。
4. 執行 `/eew reload` 套用變更。使用 `/eew info jma` 檢視最新的 JMA 地震資訊，或用 `/eew test alert` 向玩家傳送標示為測試的範例。

**從 2.10.0 升級時**，Bukkit 會將原檔案備份為 `config.yml.v10.bak`，並將設定版本從 10 升至 11。Velocity 和 BungeeCord/Waterfall 的設定版本仍為 1。各平台都會新增 `language: auto` 並保留自訂範本。

升級後預設啟用 Boss 血條，即使之前已關閉聊天通知。要改為預設關閉，請在 Bukkit 的 `Action` 下，或 Velocity 的 `notifications` → `defaults` 下設定 `bossbar: false`。在 Velocity 上也請檢查各資料來源和後端伺服器的覆寫設定。範例見[設定與升級指南](docs/CONFIGURATION.zh-TW.md#boss-血條)。

## 指令與權限

`/mceew` 是 `/eew` 的別名。玩家預設接收通知。

| 指令 | 可用對象 | 作用 |
| --- | --- | --- |
| `/eew` | 所有人 | 顯示外掛程式版本和指令說明 |
| `/eew info jma`、`/eew info cenc` | 所有人 | 顯示最新的 JMA 地震資訊或 CENC 地震速報 |
| `/eew info tsunami` | 所有人 | 顯示海嘯狀態和受影響的沿岸地區，或提示目前無法取得資訊 |
| `/eew info special [product]` | 所有人 | 列出附有發布日期的特別地震資訊，加上電文代碼可檢視官方原文 |
| `/eew test <source>` | 管理員 | 向玩家傳送標示為測試的範例。使用 `/eew test` 列出可用範例 |
| `/eew reload` | 管理員 | 套用 `config.yml` 的變更 |

在 Bukkit 上，請透過主控台或使用 OP 帳號執行測試和重新載入。代理伺服器管理員需要 `mceew.admin` 權限。各資料來源的通知權限及代理伺服器通知對象的指定方式見設定指南。

## 螢幕截圖

以下螢幕截圖來自 Minecraft Java 版 1.21.11，拍攝時在單人試玩世界中以本機重播 Wolfx 報告，並關閉聊天視窗。彩色條依各來源的震度或烈度標準顯示震動強度，兩次更新之間長度不變。點選螢幕截圖可檢視原圖。

| JMA 緊急地震速報 | CENC 地震速報 |
| --- | --- |
| [![JMA 警報最終報，預估最大震度 7，附警報區域摘要和座標](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![CENC 正式測定，參考烈度 5 度，分別列出發震和發布時間](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

<details>
<summary>其他預警、觀測結果與特別通報</summary>

| 四川地震預警 | 重慶地震預警 |
| --- | --- |
| [![四川預警，預估烈度 6 度，無深度估計](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) | [![重慶預警，預估烈度 6 度，附深度和座標](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

| 福建地震預警 | CWA 地震預警 |
| --- | --- |
| [![福建規模 3.1 地震預警，無烈度條](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA 預警，預估震度 2，附預警 ID](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC 地震預警 | JMA 地震資訊 |
| --- | --- |
| [![CENC 預警，預估烈度 6 度，規模 4.4](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![JMA 實測震度 1，附官方海嘯說明](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) |

| JMA 海嘯警報 | JMA 特別地震資訊 |
| --- | --- |
| [![海嘯警報列出受影響的沿岸地區、預估浪高和首波到達時間](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![南海海槽例行解說及檢視完整電文的指令](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

</details>

## bStats

[![Bukkit 使用統計](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity 使用統計](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord 和 Waterfall 使用統計](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)

## 建置

使用 Maven 和 JDK 25，在儲存庫根目錄執行 `mvn clean verify`。產生的 JAR 檔案位於各平台模組的 `target/` 目錄。

## 授權條款

[GNU 通用公共授權條款第 3 版](LICENSE)
