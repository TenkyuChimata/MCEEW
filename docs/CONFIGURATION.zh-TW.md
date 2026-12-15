# MCEEW 設定指南

[English](CONFIGURATION.md) · [日本語](CONFIGURATION.ja.md) · [简体中文](CONFIGURATION.zh-CN.md) · [繁體中文](CONFIGURATION.zh-TW.md)

編輯外掛程式為目前平台產生的 `config.yml`，然後執行 `/eew reload`。請將以下範例中的設定合併到現有檔案中，保留產生的版本號，並注意鍵名的拼寫和大小寫。

| 平台 | 設定檔 | 設定版本 | 完整預設值 |
| --- | --- | --- | --- |
| Spigot、Paper、Folia | `plugins/MCEEW/config.yml` | `config-version: 11` | [Bukkit config.yml](../mceew-bukkit/src/main/resources/config.yml) |
| Velocity | `plugins/mceew/config.yml` | `platform_config_version: 1` | [Velocity config.yml](../mceew-velocity/src/main/resources/config.yml) |
| BungeeCord、Waterfall | `plugins/MCEEW/config.yml` | `platform_config_version: 1` | [BungeeCord config.yml](../mceew-bungeecord/src/main/resources/config.yml) |

## 語言

所有平台都必須在設定檔的最上層指定 `language`，預設為 `language: auto`。MCEEW 根據 JVM 的預設地區設定選擇語言，無法辨識或不支援時使用英文。中文優先依文字系統標記（`Hans` 或 `Hant`）區分簡繁體。未指定時，臺灣、香港、澳門使用繁體中文，其他地區使用簡體中文。
如需手動指定，請將 `language` 設為 `en`（英文）、`ja`（日文）、`zh-CN`（簡體中文）或 `zh-TW`（繁體中文）。請依照上述大小寫填寫。若值或型別有誤，所有平台都會拒絕載入該設定檔。

執行 `/eew reload` 即可切換指令說明、選單、查詢畫面、操作結果與設定檔內建註解的語言。自訂註解和範本會保留。各資料來源原有的預設通知語言不變，官方電文以原文顯示。

## 資料來源與通知管道

十個資料來源預設全部開啟。Bukkit 的 `enable_*` 開關位於設定檔最上層，代理伺服器則位於 `global.sources` 下。JMA 緊急地震速報的警報和預報共用一個資料來源開關，通知方式可分別設定。JMA 地震資訊和 CENC 地震速報有獨立的通知設定，關閉自動通知後仍可查詢。

| 資料來源或電文 | 資料來源開關或報告通知設定 | Bukkit 訊息設定區段 | 代理伺服器資料來源鍵名 | 權限後綴 |
| --- | --- | --- | --- | --- |
| JMA 緊急地震速報（警報） | `enable_jp` | `Alert` | `jma_alert` | `jma.alert` |
| JMA 緊急地震速報（預報） | `enable_jp` | `Forecast` | `jma_forecast` | `jma.forecast` |
| 四川地震預警 | `enable_sc` | `Sichuan` | `sichuan` | `sc` |
| 福建地震預警 | `enable_fj` | `Fjea` | `fujian` | `fj` |
| CWA 地震預警 | `enable_cwa` | `Cwa` | `cwa` | `cwa` |
| CENC 地震預警 | `enable_cenceew` | `CencEEW` | `cenc_eew` | `cenc.eew` |
| 重慶地震預警 | `enable_cq` | `Chongqing` | `chongqing` | `cq` |
| JMA 地震資訊 | Bukkit 用 `Action.jma`，代理伺服器用該資料來源的 `broadcast`，Velocity 另有 `bossbar` | `Jma` | `jma_eqlist` | `jma.eqlist` |
| CENC 地震速報 | Bukkit 用 `Action.cenc`，代理伺服器用該資料來源的 `broadcast`，Velocity 另有 `bossbar` | `Cenc` | `cenc_eqlist` | `cenc.eqlist` |
| JMA 海嘯資訊 | `enable_jma_tsunami` | `Tsunami` | `jma_tsunami` | `jma.tsunami` |
| JMA 特別地震資訊 | `enable_jma_special_eq` | `SpecialEarthquake` | `jma_special_eq` | `jma.special` |

MCEEW 連線到 `wss://ws-api.wolfx.jp/all_eew`，僅在 Wolfx 透過此連線提供 CWA 預警時才能收到。Wolfx 另有文件說明供中國大陸使用的 CWA HTTP 介面。
[Wolfx 開放 API](https://wolfx.jp/zh/docs/open-api) · [WebSocket 指南](https://wolfx.jp/docs/websocket)

## 平台設定

### 獨立伺服器

- `Action.broadcast`、`Action.title` 和 `Action.alert` 分別控制地震預警的聊天通知（含主控台）、標題和副標題、音效，預設均為 `true`。`Action.bossbar` 單獨控制震度或烈度顯示。
- `Action.Tsunami` 和 `Action.SpecialEarthquake` 各有上述三個開關，預設均為 `true`。只有對應開關和全域開關同時開啟時，電文才會透過該管道傳送。部分電文只會透過聊天管道傳送。
- `Action.jma` 和 `Action.cenc` 分別控制 JMA 地震資訊和 CENC 地震速報的自動聊天通知和 Boss 血條，預設為 `true`。設定 `Action.list_broadcast: false` 可關閉這兩類報告的聊天和主控台訊息，同時保留 Boss 血條。與之前版本一樣，`Action.broadcast` 不影響這兩類報告。
- 在 `Message.<section>` 下編輯 `broadcast`、`title` 和 `subtitle`。兩個地震報告來源都只有 `broadcast` 訊息範本。音效的 `type`、`volume` 和 `pitch` 在對應的 `Sound.<section>` 下設定。

以下範例縮短了聊天欄中的 JMA 警報，並關閉所有預警來源的音效。

```yaml
Action:
  alert: false
Message:
  Alert:
    broadcast: "%status_color%JMA %flag%{? %type%}{? | %region%}{? | predicted intensity %shindo%}"
```

### Velocity、BungeeCord 和 Waterfall

`global.enabled` 預設為 `true`。設為 `false` 後，整個代理伺服器會中斷與 Wolfx 的連線，但指令說明和 `/eew reload` 仍可使用。請保留產生的 `global`、`targets`、`groups` 和 `servers` 設定區段。

- `notifications.defaults` 預設啟用所有支援的管道。`broadcast` 控制聊天通知，`title` 控制標題和副標題。Velocity 還可用 `alert` 控制音效、`bossbar` 控制 Boss 血條。
- 在 `notifications.sources.<key>` 下編輯 `message`、`title` 和 `subtitle`，在 `channels` 下覆寫各管道的設定。JMA 地震資訊和 CENC 地震速報使用 `message`，並在同一層級直接設定 `broadcast`。Velocity 的這兩個資料來源還可直接設定 `bossbar`。預設檔案中這兩項都設為 `broadcast: true`，優先於全域聊天設定。Boss 血條則繼承全域設定。
- Velocity 可在資料來源的 `sound` 下設定音效的 `key`、`volume` 和 `pitch`。播放音效時，玩家必須已連線至後端伺服器，且使用 Minecraft Java 版 1.19.3 或更高版本的用戶端。BungeeCord/Waterfall 支援聊天和標題，設定音效或 Boss 血條會導致驗證失敗。

Bukkit 和 Velocity 的預設音效均為 `block.note_block.pling`，音調為 `1.0`。地震預警的預設音量為 `1000.0`，JMA 海嘯資訊和特別地震資訊的預設音量為 `1.0`。

以下代理伺服器範例保留 CWA 聊天通知，關閉 CWA 標題，並關閉 JMA 地震資訊的聊天通知。在 Velocity 上，可在該來源的 `broadcast: false` 同一層新增 `bossbar: false` 來關閉兩個管道。

```yaml
notifications:
  sources:
    cwa:
      message: "%status_color%CWA 地震預警{? %type%}{? | %region%}{? | 規模 %mag%}"
      channels:
        broadcast: true
        title: false
    jma_eqlist:
      broadcast: false
```

## Boss 血條

在 Spigot、Paper、Folia 和 Velocity 上，Boss 血條會顯示來源、最大震度或烈度以及已知的簡短地名。**長度代表震度或烈度**，不會隨時間縮短。請僅在相同的分級標準內比較。不同標準中相同的數字可能對應不同的震動強度。

| 來源 | 測量值與長度 |
| --- | --- |
| JMA 緊急地震速報或地震資訊 | 預估或實測最大震度。JMA 共分十級，從 0（空）至 7（滿）。 |
| CWA 地震預警 | 預估最大震度。採用 CWA 的十級震度標準，範圍為 0 至 7。 |
| 四川、重慶或 CENC 地震預警 | 依中國地震烈度表預估的最大烈度。血條填滿的比例為四捨五入後的顯示度數除以 12。 |
| CENC 地震速報 | 參考最大烈度除以 12，保留小數精度。 |

隨著震度或烈度升高，顏色依次為白、藍、綠、黃、紅、紫。標題中顯示具體數值。若沒有可用的最大值，MCEEW 會撤下該事件之前的估計值。福建預警、海嘯資訊和特別地震資訊不顯示血條。規模、長週期地震動等級、浪高和電文類別都不能替代震度或烈度。

預設**每次更新後顯示 30 秒**，**每名玩家最多顯示三條**。兩項均須為正整數。將開關設為 `false` 可關閉此管道，不影響其他管道的設定。

**Spigot、Paper 和 Folia**

```yaml
Action:
  bossbar: true
BossBar:
  duration_seconds: 30
  max_per_player: 3
```

**Velocity** 需要 Minecraft Java 版 1.9 或更高版本才能顯示 Boss 血條。以下範例還個別停用了 JMA 預報和 CENC 地震速報的 Boss 血條。

```yaml
notifications:
  defaults:
    bossbar: true
  bossbar:
    duration_seconds: 30
    max_per_player: 3
  sources:
    jma_forecast:
      channels:
        bossbar: false
    cenc_eqlist:
      bossbar: false
```

- 每次有效更新都會調整同一條 Boss 血條的長度並重新計時。JMA 預報可在原位升級為警報。最終報依設定的時間顯示，取消報會立即移除對應的 Boss 血條。
- 不同事件或來源分別顯示。達到上限後，新報告會替換最久未更新的一條，優先移除測試和演練。標示為測試或演練的報告不會取代實際地震的血條。
- 顯示範圍受權限、[最低震度或烈度](#最低震度或烈度)和[代理伺服器的通知對象](#代理伺服器的通知對象)限制。玩家離開伺服器、在 Velocity 上切換後端或外掛程式成功重新載入後，現有 Boss 血條會清除。收到新報告後可再次顯示。
- 執行 `/eew test alert` 檢查滿格顯示，用 `/eew test fj` 檢查僅提供規模的預警。測試會傳送給符合條件的玩家，請事先通知社群成員。

## 代理伺服器的通知對象

`targets.default.mode` 預設為 `all`（所有線上玩家）。設為 `none` 可關閉玩家通知，設為 `selected` 可僅向列出的後端伺服器和伺服器群組傳送通知。
`targets.sources` 中的項目會完整取代該資料來源的預設接收範圍。`targets.sources`、`groups` 和 `servers` 預設均為空。參照的每個群組都需在 `groups` 下定義，成員名稱須與代理伺服器的後端伺服器名稱一致。

以下範例將一般通知傳送至大廳、生存與創造模式伺服器。所有玩家都會收到 JMA 警報，但大廳玩家不會看到該警報的標題。

```yaml
targets:
  default:
    mode: selected
    servers: [lobby]
    groups: [games]
  sources:
    jma_alert:
      mode: all

groups:
  games: [survival, creative]

servers:
  lobby:
    sources:
      jma_alert:
        title: false
```

各管道的設定優先順序由高至低為 `servers.<backend>.sources.<key>`、`servers.<backend>.notifications`、資料來源設定、全域預設值。省略的開關繼承下一層的值。後端覆寫設定只影響玩家通知。代理伺服器主控台遵循資料來源和全域聊天設定，不受玩家接收範圍或權限影響。

## 最低震度或烈度

所有平台均可編輯最上層 `minimum_intensity` 並執行 `/eew reload`。每個鍵對應一個 Wolfx 資料來源。省略鍵或填入 YAML 的 `null` 表示不過濾該來源的震度或烈度。七項預設值均為 `null`。

```yaml
minimum_intensity:
  jma_eew: "5-"      # JMA 預報，預估震度 5 弱
  jma_eqlist: "4"    # JMA 地震資訊，實測震度 4
  cwa_eew: "5強"     # CWA 預警，預估震度 5 強
  sc_eew: 6          # 四川預警，預估烈度 Ⅵ 度
  cenc_eqlist: 7     # CENC 地震速報，參考烈度 Ⅶ 度
```

| 資料來源鍵名 | 判定依據 | 允許的最低值 |
| --- | --- | --- |
| `jma_eew` | JMA 預估最大震度 | JMA 震度等級 |
| `jma_eqlist` | JMA 實測最大震度 | JMA 震度等級 |
| `cwa_eew` | CWA 預估最大震度 | CWA 震度等級 |
| `sc_eew`、`cq_eew`、`cenc_eew` | 四川、重慶和 CENC 依中國地震烈度表預估的最大烈度 | `1` 至 `12` 的整數 |
| `cenc_eqlist` | CENC 參考最大烈度 | `1` 至 `12` 的整數 |

JMA 和 CWA 各自採用獨立的震度標準，均接受 `0, 1, 2, 3, 4, 5弱, 5強, 6弱, 6強, 7`。分強弱的等級也可寫成 `5-, 5+, 6-, 6+`，或使用簡體的 `强`。兩種標準都不能單獨使用 `5` 或 `6` 作為門檻值。中國大陸資料來源可使用整數或純數字字串。預警顯示時會四捨五入，但預估值 `5.9` 仍低於門檻值 `6`。
福建預警依地震規模發布，請透過資料來源和通知管道開關控制。JMA 海嘯和特別地震資訊依官方分類處理。[CWA 震度分級](https://scweb.cwa.gov.tw/en-us/guidance/faqdetail/182)

### 哪些報告會通知玩家

- **首次通知。** 通過其他驗證且達到或超過門檻值的電文可觸發通知，也包括先前未達門檻的事件後來發出的更新。若缺少震度或烈度資料，或無法辨識其數值，電文仍會通過篩選。格式不正確的預警仍可能被捨棄。
- **JMA 例外。** 非演練的官方警報不受預估震度限制，演練電文遵循門檻值。JMA 地震資訊發生變化且實測長週期地震動等級達到 3 或 4 時，也不受震度限制。[JMA 警報標準](https://www.jma.go.jp/jma/kishou/know/jishin/eew/shikumi/shousai.html)
- **後續報告。** 某事件在一個資料來源上滿足條件後，後續有效的更正、降級、最終報和取消報仍可傳送。若伺服器僅收到過低於門檻值的報告，則不通知取消。若伺服器沒有該事件的歷史紀錄，則放行取消報。演練和真實事件分開追蹤。
- **地震報告。** 各地震清單的第一份報告只寫入快取，不傳送通知。後續若有變更，報告與預警會分開判定。已符合條件的報告即使更正後低於門檻值，仍可傳送。
- **適用範圍。** 過濾適用於自動聊天通知（含主控台）、標題、Boss 血條和受支援的音效。整個代理伺服器對同一資料來源共用一個門檻值。資料來源開關、管道、權限和接收範圍仍生效。`/eew info` 可顯示低於門檻值的最新快取報告，`/eew test` 使用固定範例。

## JMA 海嘯和特別地震資訊

兩個資料來源預設都已啟用，各自的資料來源開關控制自動通知。只要 MCEEW 正在執行，即使關閉某個來源的自動通知，也可查詢並傳送標示為測試的範例。

### 海嘯狀態

`/eew info tsunami` 顯示目前資訊的核實狀態。只有在資訊仍可核實時才會顯示核實期限，該期限與電文的官方有效期限不同。若資訊已核實，查詢結果會依等級列出所有已公布的沿岸地區，並提供具代表性的首波資訊、預估浪高、相關觀測結果及發布時間。
預設聊天訊息最多列出兩個最高等級的沿岸地區，註明同級其餘地區的數量，並分別彙整其他等級。海嘯警報、注意報或預報仍有效且已核實時，查詢結果還包含全國海嘯電文的完整說明。標題顯示警戒等級，副標題說明變化和一個代表性沿岸地區。

| 情況 | 預設通知 |
| --- | --- |
| 啟動時已核實有效的大海嘯警報、海嘯警報或注意報 | 通知一次，附標題和受支援的音效。啟動時若只有預報，或已有觀測結果，可透過查詢查看。 |
| 新發布、擴大至其他沿岸地區或某區域警戒等級升高 | 聊天、標題和受支援的音效。更正導致某區域等級升高時也可使用這些管道。 |
| 僅預報更新、降級、一般更正、撤回、官方解除或官方有效期結束 | 傳送附上日期的聊天訊息。電文撤回後，全國狀態為未知。僅官方解除會標記為「解除」。 |
| 新的沿岸或近海觀測 | 傳送聊天訊息，區分實測值和沿岸推算值。撤回觀測電文只影響該類觀測資訊。 |
| 連線中斷或超過核實期限 | 查詢時會提示連線中斷或正在等待新資料。若無法繼續核實已通知的災害狀態，MCEEW 會傳送一次狀態訊息。重新核實後若狀態相同，會在聊天欄告知。 |

重新連線後，MCEEW 會要求取得最新資訊。短暫重新連線時，仍有效且沒有變化的警報不會重複通知。預報保留官方提供的 `巨大`、`高い` 或 `１０ｍ超` 等原文。

### 特別地震資訊

`/eew info special` 列出每類電文的最新一報及其發布日期。加上代碼（例如 `/eew info special VYSE50`），即可在指令回應中閱讀官方正文、補充說明或撤回通知、下次發布安排及參照的附錄。

| 代碼 | 官方電文名稱 | 自動通知 |
| --- | --- | --- |
| `VYSE50` | 南海トラフ地震臨時情報 | 巨大地震警戒、巨大地震注意使用聊天、標題和受支援的音效。調査中、調査終了僅使用聊天。 |
| `VYSE51` | 南海トラフ地震臨時情報に関する解説情報 | 傳送聊天訊息，附可用的官方標題和類別。 |
| `VYSE52` | 南海トラフ地震関連解説情報 | 傳送聊天訊息。定例解説使用較低調的標題樣式。 |
| `VYSE60` | 北海道・三陸沖後発地震注意情報 | 聊天、標題和受支援的音效。 |

撤回通知透過聊天傳送。MCEEW 啟動後首次收到的資料僅用於建立歷史紀錄，不觸發通知。重新連線時，每類電文的最新一報可補發過去 24 小時內錯過的新訊息或修訂。短暫斷線後，即使 JMA 沿用原發布時間，已知電文的更正或撤回也可能觸發通知。查詢時可檢視更早的補發資訊。日期反映電文的發布歷史。
[JMA 南海海槽資訊分類](https://www.jma.go.jp/jma/kishou/know/jishin/nteq/info_criterion.html) · [JMA 北海道至三陸近海資訊](https://www.jma.go.jp/jma/kishou/know/jishin/nceq/info_guide.html)

## 訊息中的預留位置

預設通知用 Minecraft 原生顏色表示狀態和震動強度，地點用黃色，規模用水藍色，欄位標籤用灰色。一般報告佔六至八行，取消報或資訊較少的報告可能更短。聊天欄較窄、使用資源包或自訂範本較長時，自動折行會增加行數。請在關閉聊天視窗後檢查顯示效果。

可使用 `&` 顏色代碼，在 YAML 雙引號字串中用 `\n` 換行。Bukkit 使用 `time_format`，代理伺服器使用 `notifications.time_format`，預設為 `yyyy-MM-dd HH:mm:ss`。該格式適用於發震時間、預設範本中顯示的發布時間和 JMA 電文時間。自訂地震預警和 CENC 地震速報範本仍可用 `%report_time%` 取得原始發布時間。JMA 使用日本標準時間（JST，UTC+9），CWA 和中國大陸資料來源使用 UTC+8。若 JMA 僅提供到分鐘的時間，則只會顯示到分鐘。

將選用的標籤、值和分隔符號放入 `{?...}`。僅當其中的**每個**預留位置都有可顯示的值時，才會顯示該段。將換行字元也放在段內即可省略整行。例如，`{?\n&f最大長周期地震動階級 %max_lpgm%}` 會顯示實測等級 0 及 1 至 4，觀測值為空時省略整行。獨立欄位可分別放在相鄰的選用區段，不支援巢狀結構。一般預留位置可顯示 `不明` 或 `仮定値` 等在選用區段中會被省略的原文。

### 地震預警與地震報告

| 預留位置 | 適用範圍 | 含義 |
| --- | --- | --- |
| `%region%`、`%lat%`、`%lon%`、`%mag%` | 所有地震預警和報告 | 震央名稱、經緯度和規模 |
| `%region_summary%`、`%coordinates%` | 所有地震預警和報告 | 最長 24 個字元的地名和完整的座標對，如 `35.81°N 105.38°E`。缺少、無效、JMA 假定震源或僅提供震度時的座標會省略。 |
| `%warning_id%` | JMA 以外的地震預警 | 來源提供的 `ID`，與地震事件 ID 不同 |
| `%event_id%`、`%origin_time%` | 所有地震預警和報告 | 來源提供的事件 ID（如有）和發震時間 |
| `%depth%`、`%shindo%` | 上述來源，福建除外 | 含單位的深度，以及該來源預估、實測或參考的最大震度或烈度 |
| `%depth_separator%` | 上述來源，福建除外 | 深度緊隨規模時為空格，單獨成行時為換行字元，無深度時為空 |
| `%issued_time%`、`%report_time%` | 所有地震預警和 CENC 地震速報 | 分別為套用格式後的發布時間和原始發布時間 |
| `%num%` | 所有地震預警 | 報次 |
| `%flag%` | JMA 緊急地震速報和 CENC 地震速報 | JMA 警報或預報，CENC 自動測定或正式測定 |
| `%type%` | JMA、福建、CWA 地震預警 | JMA 演練、假定震源、最終報或取消狀態，福建的「最终报」或 CWA 的「取消」 |
| `%screen_title%` | 所有地震預警 | 精簡標題，標示為測試時進一步縮短。JMA 包含警報、預報、演練或取消狀態 |
| `%screen_subtitle%` | JMA 緊急地震速報 | 報告詳情和可用的預估震度。取消時顯示撤銷的類別和已知地區 |
| `%status_color%` | 所有地震預警 | 標題顏色。警報為紅色，JMA 預報為黃色，演練為水藍色，取消為灰色 |
| `%code_type%`、`%intensity_change%` | JMA 緊急地震速報 | 發布類別和預估最大震度的顯著變化 |
| `%warn_areas%`、`%forecast_areas%` | JMA 緊急地震速報 | 分別列出警報和預報區域，各自最多八個不重複的名稱，並註明剩餘數量 |
| `%area_summary%` | JMA 緊急地震速報 | 目前警報或預報最多兩個區域名稱及剩餘數量。名稱過長時可能僅顯示數量。 |
| `%all_warn_areas%`、`%all_forecast_areas%` | JMA 緊急地震速報 | 依來源順序列出所有不重複的區域名稱 |
| `%origin_label%` | JMA 緊急地震速報 | 發震（発生），或僅提供震度的電文中的偵測（検知） |
| `%info_summary%` | JMA 地震資訊 | 簡短的官方說明或檢視全文的提示。`/eew info jma` 中的同一欄位顯示完整說明。 |
| `%report_title%`、`%info%`、`%max_lpgm%` | JMA 地震資訊 | 官方標題（預設為「地震情報」）、官方說明（含可能的海嘯展望）和實測最大長週期地震動等級（0 至 4） |

請確保自訂標題能清楚顯示取消狀態。JMA 的 `%screen_title%` 已包含該狀態，CWA 的預設標題會追加 `{? %type%}`。取消後會撤下之前的震度或烈度、規模和深度的估計值。JMA 的預設聊天訊息會省略假定震源下的 M1 等固定假定值，一般的 10 km 深度估計仍會顯示。JMA 地震資訊依照 [JMA 深度分類](https://www.data.jma.go.jp/suishin/shiyou/pdf/no40101#page=2)將 `0km` 顯示為 `ごく浅い`，`700km` 顯示為 `700km以上`。
JMA 地震資訊和 CENC 地震速報範本同時用於自動聊天通知和 `/eew info jma`、`/eew info cenc` 的查詢結果。

### 海嘯和特別地震電文

| 適用範圍 | 預留位置 |
| --- | --- |
| 兩者通用 | `%headline%`、`%action%` 和 `%status_color%` 用於標題及修訂狀態，另有 `%source_label%`、`%time_label%`、`%product%`、`%report_id%`、`%report_title%`、`%report_time%`（JST）、`%event_ids%` 和可用的官方正文 `%text%` |
| 全國海嘯電文 | `%areas%`（分組摘要）、`%all_areas%`（依等級列出全部沿岸地區）、`%primary_areas%`（最多兩個最高等級沿岸地區及數量）、`%other_levels%`（其他等級的地區數量）、`%screen_action%` 和 `%screen_area%`（精簡副標題）、`%changes%`、`%first_wave%`、`%forecast_height%`、`%station%`（測站預報或滿潮時間）、`%comment%`、`%reason%`、`%valid_until%`（核實期限）、`%official_until%`（官方期限） |
| 海嘯觀測 | `%num%`（報次）、`%target_time%`（觀測時間，JST）、`%observed%`（代表性實測值）、`%estimated%`（沿岸推算值）、`%observed_first_wave%` 和 `%estimated_first_wave%`（各自的首波資訊）、`%station%`、`%comment%` |
| 特別地震電文 | `%screen_title%` 和 `%screen_subtitle%` 用於精簡顯示，另有 `%kind%`、`%code%`、`%label%`、`%notice%`、`%next%`、`%appendix%` |

使用 `%comment_summary%` 顯示簡短的海嘯說明，用 `%notice_summary%`、`%text_summary%` 和 `%next_summary%` 摘錄特別地震電文。預設範本在篇幅允許時保留完整句子。可用 `/eew info special <product>` 閱讀完整的特別地震電文。

選用內容應與標籤放在同一段內，如 `{?\n観測 %observed%}`。自訂廣播還可使用較長的官方正文及附錄。

## 指令

`/mceew` 支援與 `/eew` 相同的子指令。

| 指令 | 用途 |
| --- | --- |
| `/eew` | 顯示版本和指令說明。 |
| `/eew info jma`、`/eew info cenc` | 讀取快取中最新的 JMA 地震資訊或 CENC 地震速報。收到首份報告後即可查詢，即使尚未傳送過通知。 |
| `/eew info tsunami`、`/eew info special [product]` | 顯示海嘯狀態或附有發布日期的特別地震資訊。附加上表的電文代碼可檢視全文。 |
| `/eew test <source>` | 傳送標示為測試的範例。可選 `forecast`、`alert`、`sc`、`fj`、`cwa`、`cenc`、`cq`、`tsunami` 或 `special`。 |
| `/eew reload` | 讀取修改後的設定。Bukkit 會重新連線至 Wolfx。若代理伺服器在重新載入前後均啟用外掛程式，則保留連線和快取，並取消依舊設定等待傳送的通知。 |

測試不受單一資料來源開關和最低震度或烈度限制，不影響即時資料的快取。範例仍遵循管道開關、玩家權限和代理伺服器的通知對象。地震預警測試還會向主控台和所有線上玩家另行傳送測試公告。海嘯和特別地震資訊測試直接在範例中標記。檢查即時資料時，可在主控台尋找 `Connected to WebSocket API.` 或 `Reconnected to WebSocket API.`，再用 `/eew info jma` 或 `/eew info cenc` 查詢。

變更門檻值後，後續報告將使用新值。重新連線後會保留近期事件紀錄。停止 MCEEW 或在代理伺服器停用外掛程式會清除紀錄。若語言、門檻值、時間格式或 Boss 血條限制無效，請檢視主控台，修正後重新載入。驗證失敗時，原有設定繼續生效。

## 權限

所有人均可檢視指令說明和查詢資訊。在 Bukkit 上，測試和重新載入需要 OP 權限或透過主控台執行，在代理伺服器需要 `mceew.admin` 權限。各資料來源的玩家權限後綴見[資料來源表](#資料來源與通知管道)。

- **Bukkit 和 Velocity。** 玩家預設接收通知。拒絕 `mceew.notify.all` 可停用所有來源的通知，也可僅拒絕某一節點，例如 `mceew.notify.jma.forecast` 只停用 JMA 預報。
- **BungeeCord 和 Waterfall。** 授予 `mceew.suppress.all` 可停用所有通知，授予 `mceew.suppress.jma.forecast` 可停用 JMA 預報。請明確授予管理員 `mceew.admin`。支援展開 `mceew.*` 的權限外掛程式還可能同時授予停用通知的權限。

## 升級現有範本

**支援 Boss 血條的平台在升級後會預設啟用此功能**，即使先前已關閉聊天通知。要在 Velocity 上徹底關閉某個地震報告來源的通知，請同時關閉其 `broadcast` 和 `bossbar`。在 Bukkit 上，現有的 `Action.jma` 和 `Action.cenc` 仍控制這兩類報告的自動通知。測試前請檢查後端的覆寫設定。

**Bukkit。** 啟動或重新載入時，MCEEW 2.11.0 會將 2.10.0 的設定從 `config-version: 10` 升至 `11`，並將原檔案原樣備份至相同目錄下的 `config.yml.v10.bak`。受支援的舊版設定也能在一次載入時完成移轉，備份檔案以原版本號命名。可辨識的無版本設定會備份為 `config.yml.legacy.bak`。如需重新移轉，請停止伺服器，移走目前檔案，再將原始備份還原為 `config.yml`。

移轉會新增 `language: auto`，補齊缺少的開關、門檻值、管道、音效和範本。訊息、標題、副標題和時間格式僅在與該設定已發布過的預設值完全一致時才會更新為新的預設值。自訂文字、顏色、空格、預留位置和有效門檻值都會保留。要為自訂訊息採用新版版面配置，可複製上方所列預設設定檔中的對應項目，再重新套用自己做的修改。

對於版本 11 的設定檔，Bukkit 會在補齊必要項目或修正型別錯誤前儲存附版本號的備份。若缺少 `language`，會補上 `language: auto`。若已填寫 `language` 但設定無效，則需手動修正。
若 Bukkit 回報 YAML 語法錯誤，MCEEW 會儲存 `config.yml.invalid.bak` 並產生新的預設設定檔。標有更高版本號的相容檔案將以唯讀方式載入。不相容的更新版檔案或無法辨識的無版本設定需要管理員手動處理。

**Velocity 和 BungeeCord/Waterfall。** 兩者均使用 `platform_config_version: 1`。MCEEW 會在 2.10.0 的設定中補寫 `language: auto`。對於缺少的選用設定，載入時會補充預設值，並將與舊版預設範本和時間格式完全一致的內容替換為新版預設值。這些選用設定和預設值的調整僅在記憶體中生效。若要覆寫預設值，請在現有檔案中新增對應鍵。代理伺服器重新載入失敗時會保留上次生效的設定。
