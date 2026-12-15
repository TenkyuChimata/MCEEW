# MCEEW 配置指南

[English](CONFIGURATION.md) · [日本語](CONFIGURATION.ja.md) · [简体中文](CONFIGURATION.zh-CN.md) · [繁體中文](CONFIGURATION.zh-TW.md)

编辑当前平台生成的 `config.yml`，然后运行 `/eew reload`。请将以下示例中的设置合并到现有文件中，保留生成的版本号，并注意键名的拼写和大小写。

| 平台 | 配置文件 | 配置版本 | 完整默认配置 |
| --- | --- | --- | --- |
| Spigot、Paper、Folia | `plugins/MCEEW/config.yml` | `config-version: 11` | [Bukkit config.yml](../mceew-bukkit/src/main/resources/config.yml) |
| Velocity | `plugins/mceew/config.yml` | `platform_config_version: 1` | [Velocity config.yml](../mceew-velocity/src/main/resources/config.yml) |
| BungeeCord、Waterfall | `plugins/MCEEW/config.yml` | `platform_config_version: 1` | [BungeeCord config.yml](../mceew-bungeecord/src/main/resources/config.yml) |

## 语言

所有平台都必须在配置文件顶层设置 `language`，默认为 `language: auto`。MCEEW 根据 JVM 的默认区域设置选择语言，无法识别或不支持时使用英文。中文优先按文字系统标记（`Hans` 或 `Hant`）区分简繁。未指定时，台湾、香港、澳门使用繁体中文，其他地区使用简体中文。
如需手动指定，请将 `language` 设为 `en`（英文）、`ja`（日文）、`zh-CN`（简体中文）或 `zh-TW`（繁体中文）。请按上述大小写填写。值或类型有误时，所有平台都会拒绝加载该配置。

运行 `/eew reload` 可切换命令帮助、菜单、查询界面标签、操作反馈和内置配置注释的语言。自定义注释和模板会保留。各数据源的默认通知语言不变，官方电文按原文显示。

## 数据源与通知渠道

十个数据源默认全部开启。Bukkit 的 `enable_*` 开关位于配置文件顶层，代理端则位于 `global.sources` 下。JMA 紧急地震速报的警报和预报共用一个数据源开关，通知方式可分别设置。JMA 地震信息和 CENC 地震速报有独立的通知设置，关闭自动通知后仍可查询。

| 数据源或电文 | 数据源开关或报告通知设置 | Bukkit 消息配置节 | 代理端数据源键名 | 权限后缀 |
| --- | --- | --- | --- | --- |
| JMA 紧急地震速报（警报） | `enable_jp` | `Alert` | `jma_alert` | `jma.alert` |
| JMA 紧急地震速报（预报） | `enable_jp` | `Forecast` | `jma_forecast` | `jma.forecast` |
| 四川地震预警 | `enable_sc` | `Sichuan` | `sichuan` | `sc` |
| 福建地震预警 | `enable_fj` | `Fjea` | `fujian` | `fj` |
| CWA 地震预警 | `enable_cwa` | `Cwa` | `cwa` | `cwa` |
| CENC 地震预警 | `enable_cenceew` | `CencEEW` | `cenc_eew` | `cenc.eew` |
| 重庆地震预警 | `enable_cq` | `Chongqing` | `chongqing` | `cq` |
| JMA 地震信息 | Bukkit 用 `Action.jma`，代理端用该数据源的 `broadcast`，Velocity 另有 `bossbar` | `Jma` | `jma_eqlist` | `jma.eqlist` |
| CENC 地震速报 | Bukkit 用 `Action.cenc`，代理端用该数据源的 `broadcast`，Velocity 另有 `bossbar` | `Cenc` | `cenc_eqlist` | `cenc.eqlist` |
| JMA 海啸信息 | `enable_jma_tsunami` | `Tsunami` | `jma_tsunami` | `jma.tsunami` |
| JMA 特别地震信息 | `enable_jma_special_eq` | `SpecialEarthquake` | `jma_special_eq` | `jma.special` |

MCEEW 连接到 `wss://ws-api.wolfx.jp/all_eew`，仅在 Wolfx 通过此连接提供 CWA 预警时才能收到。Wolfx 另有面向中国大陆的 CWA HTTP 接口说明。
[Wolfx 开放 API](https://wolfx.jp/zh/docs/open-api) · [WebSocket 指南](https://wolfx.jp/docs/websocket)

## 平台设置

### 独立服务器

- `Action.broadcast`、`Action.title` 和 `Action.alert` 分别控制地震预警的聊天通知（含控制台）、标题和副标题、音效，默认均为 `true`。`Action.bossbar` 单独控制震度或烈度显示。
- `Action.Tsunami` 和 `Action.SpecialEarthquake` 各有上述三个开关，默认均为 `true`。只有对应开关和全局开关同时开启时，电文才会通过该渠道发送。部分电文仅在聊天栏显示。
- `Action.jma` 和 `Action.cenc` 分别控制 JMA 地震信息和 CENC 地震速报的自动聊天通知和 Boss 栏，默认为 `true`。设置 `Action.list_broadcast: false` 可关闭这两类报告的聊天和控制台消息，同时保留 Boss 栏。与之前版本一样，`Action.broadcast` 不影响这两类报告。
- 在 `Message.<section>` 下编辑 `broadcast`、`title` 和 `subtitle`。两个地震报告来源都只有 `broadcast` 消息模板。音效的 `type`、`volume` 和 `pitch` 在对应的 `Sound.<section>` 下设置。

以下示例缩短了聊天栏中的 JMA 警报，并关闭所有预警来源的音效。

```yaml
Action:
  alert: false
Message:
  Alert:
    broadcast: "%status_color%JMA %flag%{? %type%}{? | %region%}{? | predicted intensity %shindo%}"
```

### Velocity、BungeeCord 和 Waterfall

`global.enabled` 默认为 `true`。设为 `false` 后，整个代理端会断开与 Wolfx 的连接，但命令帮助和 `/eew reload` 仍可使用。请保留生成的 `global`、`targets`、`groups` 和 `servers` 配置节。

- `notifications.defaults` 默认启用所有支持的渠道。`broadcast` 控制聊天通知，`title` 控制标题和副标题。Velocity 还可用 `alert` 控制音效、`bossbar` 控制 Boss 栏。
- 在 `notifications.sources.<key>` 下编辑 `message`、`title` 和 `subtitle`，在 `channels` 下覆盖渠道设置。JMA 地震信息和 CENC 地震速报使用 `message`，并在同一层级直接设置 `broadcast`。Velocity 的这两个数据源还可直接设置 `bossbar`。默认文件为两者都设置了 `broadcast: true`，优先于全局聊天设置。Boss 栏则继承全局设置。
- Velocity 可在数据源的 `sound` 下设置音效的 `key`、`volume` 和 `pitch`。播放音效需要玩家已连接后端服务器，且使用 Minecraft Java 版 1.19.3 或更高版本的客户端。BungeeCord/Waterfall 支持聊天和标题，配置音效或 Boss 栏会导致校验失败。

Bukkit 和 Velocity 的默认音效均为 `block.note_block.pling`，音调为 `1.0`。地震预警的默认音量为 `1000.0`，JMA 海啸信息和特别地震信息的默认音量为 `1.0`。

以下代理端示例保留 CWA 聊天通知，关闭其标题，并关闭 JMA 地震信息的聊天通知。在 Velocity 上，可在该数据源的 `broadcast: false` 同级添加 `bossbar: false` 来关闭两个渠道。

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

## Boss 栏

在 Spigot、Paper、Folia 和 Velocity 上，Boss 栏会显示来源、最大震度或烈度以及可用的地名简称。**长度代表震度或烈度**，不会随时间缩短。请仅在相同的分级标准内比较。不同标准中相同的数字可能对应不同的震动强度。

| 来源 | 测量值与长度 |
| --- | --- |
| JMA 紧急地震速报或地震信息 | 预估或实测最大震度。JMA 共分十档，从 0（空）至 7（满）。 |
| CWA 地震预警 | 预估最大震度。采用 CWA 自己的十档标准，范围为 0 至 7。 |
| 四川、重庆或 CENC 地震预警 | 按中国地震烈度表预估的最大烈度。长度占比为显示的四舍五入后度数除以 12。 |
| CENC 地震速报 | 参考最大烈度除以 12，保留小数精度。 |

随着震度或烈度增大，颜色依次为白、蓝、绿、黄、红、紫。标题中显示具体数值。若没有可用的最大值，MCEEW 会撤下该事件之前的估计值。福建预警、海啸信息和特别地震信息不显示此栏。震级、长周期地震动等级、浪高和电文类别都不能替代震度或烈度。

默认**每次更新后显示 30 秒**，**每名玩家最多显示三条**。两项均须为正整数。将开关设为 `false` 可关闭此渠道，不影响其他渠道的设置。

**Spigot、Paper 和 Folia**

```yaml
Action:
  bossbar: true
BossBar:
  duration_seconds: 30
  max_per_player: 3
```

**Velocity** 需要 Minecraft Java 版 1.9 或更高版本才能显示 Boss 栏。以下示例还单独关闭了 JMA 预报和 CENC 地震速报的 Boss 栏。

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

- 每次有效更新都会调整同一条 Boss 栏的长度并重新计时。JMA 预报可在原位升级为警报。最终报按设定时长显示，取消报会立即移除对应的 Boss 栏。
- 不同事件或来源分别显示。达到上限后，新报告会替换最久未更新的一条，优先移除测试和演练。标记为测试或演练的报告不会替换真实事件。
- 显示范围受权限、[最低震度或烈度](#最低震度或烈度)和[代理端接收范围](#代理端接收范围)限制。玩家离开服务器、在 Velocity 上切换后端或插件成功重载后，现有 Boss 栏会清除。收到新报告后可再次显示。
- 运行 `/eew test alert` 检查满格显示，用 `/eew test fj` 检查仅提供震级的预警。测试会发送给符合条件的玩家，请提前告知社区成员。

## 代理端接收范围

`targets.default.mode` 默认为 `all`（所有在线玩家）。设为 `none` 可关闭玩家通知，设为 `selected` 可仅向列出的后端服务器和服务器组发送通知。
`targets.sources` 中的条目会完整替换该数据源的默认接收范围。`targets.sources`、`groups` 和 `servers` 默认均为空。引用的每个组都需在 `groups` 下定义，成员名称须与代理端的后端服务器名称一致。

以下示例将常规通知发送给大厅、生存服和创造服。JMA 警报面向所有人，但大厅玩家不会看到该警报的标题。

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

每个渠道的设置按以下优先级生效，从高到低依次为 `servers.<backend>.sources.<key>`、`servers.<backend>.notifications`、数据源设置、全局默认值。省略的开关继承下一层的值。后端覆盖设置只影响玩家通知。代理端控制台遵循数据源和全局聊天设置，不受玩家接收范围或权限影响。

## 最低震度或烈度

所有平台均可编辑顶层 `minimum_intensity` 并运行 `/eew reload`。每个键对应一个 Wolfx 数据源。省略键或填写 YAML 的 `null` 表示不过滤该来源的震度或烈度。七项默认值均为 `null`。

```yaml
minimum_intensity:
  jma_eew: "5-"      # JMA 预报，预估震度 5 弱
  jma_eqlist: "4"    # JMA 地震信息，实测震度 4
  cwa_eew: "5強"     # CWA 预警，预估震度 5 强
  sc_eew: 6          # 四川预警，预估烈度 Ⅵ 度
  cenc_eqlist: 7     # CENC 地震速报，参考烈度 Ⅶ 度
```

| 数据源键名 | 判定依据 | 允许的最低值 |
| --- | --- | --- |
| `jma_eew` | JMA 预估最大震度 | JMA 震度等级 |
| `jma_eqlist` | JMA 实测最大震度 | JMA 震度等级 |
| `cwa_eew` | CWA 预估最大震度 | CWA 震度等级 |
| `sc_eew`、`cq_eew`、`cenc_eew` | 四川、重庆和 CENC 按中国地震烈度表预估的最大烈度 | `1` 至 `12` 的整数 |
| `cenc_eqlist` | CENC 参考最大烈度 | `1` 至 `12` 的整数 |

JMA 和 CWA 各自采用独立的震度标准，均接受 `0, 1, 2, 3, 4, 5弱, 5強, 6弱, 6強, 7`。分强弱的等级也可写成 `5-, 5+, 6-, 6+`，或使用简体的 `强`。两种标准都不能单独使用 `5` 或 `6` 作为阈值。中国大陆数据源可使用整数或纯数字字符串。预警显示时会四舍五入，但预估值 `5.9` 仍低于阈值 `6`。
福建预警以震级为依据，请通过数据源和通知渠道开关控制。JMA 海啸和特别地震信息按官方分类处理。[CWA 震度分级](https://scweb.cwa.gov.tw/en-us/guidance/faqdetail/182)

### 哪些报告会通知玩家

- **首次通知。** 通过其他校验且达到或超过阈值的电文可触发通知，也包括此前未达阈值的事件后来发出的更新。震度或烈度缺失、无法识别时会放行。格式错误的预警仍可能被丢弃。
- **JMA 例外。** 非演练的官方警报不受预估震度限制，演练电文遵循阈值。JMA 地震信息发生变化且实测长周期地震动等级达到 3 或 4 时，也不受震度限制。[JMA 警报标准](https://www.jma.go.jp/jma/kishou/know/jishin/eew/shikumi/shousai.html)
- **后续报告。** 某事件在一个数据源上满足条件后，后续有效的更正、降级、最终报和取消报仍可发送。若服务器仅收到过低于阈值的报告，则不通知取消。若服务器没有该事件的历史记录，则放行取消报。演练和真实事件分开跟踪。
- **地震报告。** 各地震列表的首份报告只写入缓存，不发送通知。此后最新报告有变化时会独立于预警判定。已满足条件的报告即使更正后低于阈值，也仍可发送。
- **适用范围。** 过滤适用于自动聊天通知（含控制台）、标题、Boss 栏和受支持的音效。整个代理端对同一数据源共用一个阈值。数据源开关、渠道、权限和接收范围仍生效。`/eew info` 可显示低于阈值的最新缓存报告，`/eew test` 使用固定示例。

## JMA 海啸和特别地震信息

两个数据源默认都已启用，各自的数据源开关控制自动通知。只要 MCEEW 正在运行，即使关闭某个来源的自动通知，也可查询并发送带测试标记的示例。

### 海啸状态

`/eew info tsunami` 显示当前信息的核实状态。仅在信息仍可核实时显示核实期限，该期限与电文的官方有效期不同。若有已核实的信息，查询结果会按级别列出所有已公布的沿岸地区，并给出有代表性的首波信息、预计浪高、相关观测结果及发布时间。
默认聊天消息最多列出两个最高级别的沿岸地区，注明同级其余地区的数量，并分别汇总其他级别。海啸警报、注意报或预报仍有效且已核实时，查询结果还包含全国海啸电文的完整说明。标题显示警戒级别，副标题说明变化和一个代表性沿岸地区。

| 情况 | 默认通知 |
| --- | --- |
| 启动时已核实有效的大海啸警报、海啸警报或注意报 | 通知一次，附标题和受支持的音效。启动时若只有预报，或已有观测结果，可通过查询查看。 |
| 新发布、扩大至其他沿岸地区或某区域警戒级别升高 | 聊天、标题和受支持的音效。更正导致某区域级别升高时也可使用这些渠道。 |
| 仅预报更新、降级、常规更正、撤回、官方解除或官方有效期结束 | 发送带日期的聊天消息。电文撤回后，全国状态为未知。仅官方解除会标记为「解除」。 |
| 新的沿岸或近海观测 | 发送聊天消息，区分实测值和沿岸推算值。撤回观测电文只影响该类观测信息。 |
| 连接中断或超过核实期限 | 查询时会提示连接中断或正在等待新数据。若已通知的灾害状态不再能核实，MCEEW 会发送一次状态消息。重新核实后若状态相同，会在聊天栏告知。 |

重新连接后，MCEEW 会请求最新信息。短暂重连时，仍有效且没有变化的警报不会重复通知。预报保留官方提供的 `巨大`、`高い` 或 `１０ｍ超` 等原文。

### 特别地震信息

`/eew info special` 列出每类电文的最新一报及其发布日期。附加代码（例如 `/eew info special VYSE50`），即可在命令回复中阅读官方正文、补充说明或撤回通知、下次发布安排及引用的附录。

| 代码 | 官方电文名称 | 自动通知 |
| --- | --- | --- |
| `VYSE50` | 南海トラフ地震臨時情報 | 巨大地震警戒、巨大地震注意使用聊天、标题和受支持的音效。調査中、調査終了仅使用聊天。 |
| `VYSE51` | 南海トラフ地震臨時情報に関する解説情報 | 发送聊天消息，附可用的官方标题和类别。 |
| `VYSE52` | 南海トラフ地震関連解説情報 | 发送聊天消息。定例解説使用较低调的标题样式。 |
| `VYSE60` | 北海道・三陸沖後発地震注意情報 | 聊天、标题和受支持的音效。 |

撤回通知通过聊天发送。MCEEW 启动后首次收到的数据仅用于初始化历史记录，不触发通知。重连时，每类电文的最新一报可补发过去 24 小时内错过的新消息或修订。短暂掉线后，即使 JMA 沿用原发布时间，已知电文的更正或撤回也可能触发通知。更早补录的信息可通过查询查看。日期反映电文的发布历史。
[JMA 南海海槽信息分类](https://www.jma.go.jp/jma/kishou/know/jishin/nteq/info_criterion.html) · [JMA 北海道至三陆近海信息](https://www.jma.go.jp/jma/kishou/know/jishin/nceq/info_guide.html)

## 消息占位符

默认通知用 Minecraft 原生颜色表示状态和震动强度，地点用黄色，震级用水蓝色，字段标签用灰色。常规报告占六至八行，取消报或信息较少的报告可能更短。聊天栏较窄、使用资源包或自定义模板较长时，自动折行会增加行数。请在关闭聊天窗口后检查显示效果。

可使用 `&` 颜色代码，在 YAML 双引号字符串中用 `\n` 换行。Bukkit 使用 `time_format`，代理端使用 `notifications.time_format`，默认为 `yyyy-MM-dd HH:mm:ss`。该格式适用于发震时间、默认模板中显示的发布时间和 JMA 电文时间。自定义地震预警和 CENC 地震速报模板仍可用 `%report_time%` 获取原始发布时间。JMA 使用日本标准时间（JST，UTC+9），CWA 和中国大陆数据源使用 UTC+8。若 JMA 只提供精确到分钟的时间，则保留该精度。

将可选的标签、值和分隔符放入 `{?...}`。仅当其中的**每个**占位符都有可显示的值时，才会显示该段。将换行符也放在段内即可省略整行。例如，`{?\n&f最大長周期地震動階級 %max_lpgm%}` 会显示实测等级 0 及 1 至 4，观测值为空时省略整行。独立字段可使用相邻的可选段，不支持嵌套。普通占位符可显示 `不明` 或 `仮定値` 等在可选段中会被省略的原文。

### 地震预警与地震报告

| 占位符 | 适用范围 | 含义 |
| --- | --- | --- |
| `%region%`、`%lat%`、`%lon%`、`%mag%` | 所有地震预警和报告 | 震中名称、经纬度和震级 |
| `%region_summary%`、`%coordinates%` | 所有地震预警和报告 | 最长 24 个字符的地名和完整的坐标对，如 `35.81°N 105.38°E`。缺失、无效、JMA 假定震源或仅提供震度时的坐标会省略。 |
| `%warning_id%` | JMA 以外的地震预警 | 来源提供的 `ID`，与地震事件 ID 不同 |
| `%event_id%`、`%origin_time%` | 所有地震预警和报告 | 来源提供的事件 ID（如有）和发震时间 |
| `%depth%`、`%shindo%` | 上述来源，福建除外 | 含单位的深度，以及该来源预估、实测或参考的最大震度或烈度 |
| `%depth_separator%` | 上述来源，福建除外 | 深度紧随震级时为空格，单独成行时为换行符，无深度时为空 |
| `%issued_time%`、`%report_time%` | 所有地震预警和 CENC 地震速报 | 分别为格式化后的发布时间和原始发布时间 |
| `%num%` | 所有地震预警 | 报次 |
| `%flag%` | JMA 紧急地震速报和 CENC 地震速报 | JMA 警报或预报，CENC 自动测定或正式测定 |
| `%type%` | JMA、福建、CWA 地震预警 | JMA 演练、假定震源、最终报或取消状态，福建的「最终报」或 CWA 的「取消」 |
| `%screen_title%` | 所有地震预警 | 精简标题，带测试标记时进一步缩短。JMA 包含警报、预报、演练或取消状态 |
| `%screen_subtitle%` | JMA 紧急地震速报 | 报告详情和可用的预估震度。取消时显示撤销的类别和已知地区 |
| `%status_color%` | 所有地震预警 | 标题颜色。警报为红色，JMA 预报为黄色，演练为水蓝色，取消为灰色 |
| `%code_type%`、`%intensity_change%` | JMA 紧急地震速报 | 发布类别和预估最大震度的显著变化 |
| `%warn_areas%`、`%forecast_areas%` | JMA 紧急地震速报 | 分别列出警报和预报区域，各最多八个不重复的名称，并注明剩余数量 |
| `%area_summary%` | JMA 紧急地震速报 | 当前警报或预报最多两个区域名称及剩余数量。名称过长时可能仅显示数量。 |
| `%all_warn_areas%`、`%all_forecast_areas%` | JMA 紧急地震速报 | 按来源顺序列出所有不重复的区域名称 |
| `%origin_label%` | JMA 紧急地震速报 | 发震（発生），或仅提供震度的电文中的检测（検知） |
| `%info_summary%` | JMA 地震信息 | 简短官方说明或查看全文的提示。`/eew info jma` 中的同一字段显示完整说明。 |
| `%report_title%`、`%info%`、`%max_lpgm%` | JMA 地震信息 | 官方标题（默认为「地震情報」）、官方说明（含可能的海啸展望）和实测最大长周期地震动等级（0 至 4） |

请确保自定义标题能清楚显示取消状态。JMA 的 `%screen_title%` 已包含该状态，CWA 的默认标题会追加 `{? %type%}`。取消后会撤下之前的震度或烈度、震级和深度估计值。JMA 的默认聊天消息会省略假定震源下的 M1 等固定假定值，普通的 10 km 深度估计仍会显示。JMA 地震信息按 [JMA 深度分类](https://www.data.jma.go.jp/suishin/shiyou/pdf/no40101#page=2)将 `0km` 显示为 `ごく浅い`，`700km` 显示为 `700km以上`。
JMA 地震信息和 CENC 地震速报模板同时用于自动聊天通知和 `/eew info jma`、`/eew info cenc` 的查询回复。

### 海啸和特别地震电文

| 适用范围 | 占位符 |
| --- | --- |
| 两者通用 | `%headline%`、`%action%` 和 `%status_color%` 用于标题及修订状态，另有 `%source_label%`、`%time_label%`、`%product%`、`%report_id%`、`%report_title%`、`%report_time%`（JST）、`%event_ids%` 和可用的官方正文 `%text%` |
| 全国海啸电文 | `%areas%`（分组摘要）、`%all_areas%`（按级别列出全部沿岸地区）、`%primary_areas%`（最多两个最高级别沿岸地区及数量）、`%other_levels%`（其他级别的地区数量）、`%screen_action%` 和 `%screen_area%`（精简副标题）、`%changes%`、`%first_wave%`、`%forecast_height%`、`%station%`（站点预报或满潮时间）、`%comment%`、`%reason%`、`%valid_until%`（核实期限）、`%official_until%`（官方期限） |
| 海啸观测 | `%num%`（报次）、`%target_time%`（观测时间，JST）、`%observed%`（代表性实测值）、`%estimated%`（沿岸推算值）、`%observed_first_wave%` 和 `%estimated_first_wave%`（各自的首波信息）、`%station%`、`%comment%` |
| 特别地震电文 | `%screen_title%` 和 `%screen_subtitle%` 用于精简显示，另有 `%kind%`、`%code%`、`%label%`、`%notice%`、`%next%`、`%appendix%` |

使用 `%comment_summary%` 显示简短的海啸说明，用 `%notice_summary%`、`%text_summary%` 和 `%next_summary%` 摘录特别地震电文。默认模板在篇幅允许时保留完整句子。可用 `/eew info special <product>` 阅读完整的特别地震电文。

可选内容应与标签放在同一段内，如 `{?\n観測 %observed%}`。自定义广播还可使用较长的官方正文及附录。

## 命令

`/mceew` 支持与 `/eew` 相同的子命令。

| 命令 | 用途 |
| --- | --- |
| `/eew` | 显示版本和命令帮助。 |
| `/eew info jma`、`/eew info cenc` | 读取缓存中最新的 JMA 地震信息或 CENC 地震速报。收到首份报告后即可查询，即使尚未发送过通知。 |
| `/eew info tsunami`、`/eew info special [product]` | 显示海啸状态或带发布日期的特别地震信息。附加上表的电文代码可查看全文。 |
| `/eew test <source>` | 发送带测试标记的示例。可选 `forecast`、`alert`、`sc`、`fj`、`cwa`、`cenc`、`cq`、`tsunami` 或 `special`。 |
| `/eew reload` | 读取修改后的配置。Bukkit 会重新连接 Wolfx。若代理端在重载前后均启用插件，则保留连接和缓存，并取消按旧配置排队等待发送的通知。 |

测试不受单个数据源开关和最低震度或烈度限制，不影响实时缓存。示例仍遵循渠道开关、玩家权限和代理端接收范围。地震预警测试还会向控制台和所有在线玩家单独发送测试公告。海啸和特别地震信息测试直接在示例中标记。检查实时数据时，可在控制台查找 `Connected to WebSocket API.` 或 `Reconnected to WebSocket API.`，再用 `/eew info jma` 或 `/eew info cenc` 查询。

更改阈值后，后续报告将使用新值。重连后会保留近期事件记录。停止 MCEEW 或在代理端禁用插件会清除记录。若语言、阈值、时间格式或 Boss 栏限制无效，请查看控制台，修正后重新加载。校验失败时，原有设置继续生效。

## 权限

所有人均可查看帮助和查询信息。在 Bukkit 上，测试和重载需要 OP 权限或通过控制台执行，在代理端需要 `mceew.admin` 权限。各数据源的玩家权限后缀见[数据源表](#数据源与通知渠道)。

- **Bukkit 和 Velocity。** 玩家默认接收通知。拒绝 `mceew.notify.all` 可屏蔽所有来源，也可仅拒绝某一节点，例如 `mceew.notify.jma.forecast` 只屏蔽 JMA 预报。
- **BungeeCord 和 Waterfall。** 授予 `mceew.suppress.all` 可屏蔽所有通知，授予 `mceew.suppress.jma.forecast` 可屏蔽 JMA 预报。请明确授予管理员 `mceew.admin`。支持展开 `mceew.*` 的权限插件还可能同时授予屏蔽通知的权限。

## 升级现有模板

**支持 Boss 栏的平台在升级后会默认启用此功能**，即使此前已关闭聊天通知。要在 Velocity 上彻底关闭某个地震报告来源的通知，请同时关闭其 `broadcast` 和 `bossbar`。在 Bukkit 上，现有的 `Action.jma` 和 `Action.cenc` 仍控制这两类报告的自动通知。测试前请检查后端的覆盖设置。

**Bukkit。** 启动或重载时，MCEEW 2.11.0 会将 2.10.0 的配置从 `config-version: 10` 升至 `11`，并将原文件原样备份至同目录下的 `config.yml.v10.bak`。受支持的更早版本也会在一次加载中完成迁移，备份文件以原版本号命名。可识别的无版本配置会备份为 `config.yml.legacy.bak`。如需重新迁移，请停服，移走当前文件，再将原始备份恢复为 `config.yml`。

迁移会添加 `language: auto`，补齐缺失的开关、阈值、渠道、音效和模板。消息、标题、副标题和时间格式仅在与该设置已发布过的默认值完全一致时才会更新为新默认值。自定义文字、颜色、空格、占位符和有效阈值都会保留。要为自定义消息采用新版布局，可复制上方默认配置文件中的对应条目，再重新应用自己的修改。

对于版本 11 的配置，Bukkit 会在补齐必填项或修复类型错误前保存带版本号的备份。若缺少 `language`，会补写 `language: auto`。若已填写 `language` 但设置无效，则需手动修正。
若 Bukkit 报告 YAML 语法错误，MCEEW 会保存 `config.yml.invalid.bak` 并生成新的默认配置。标有更高版本号的兼容文件将以只读方式加载。不兼容的更新版文件或无法识别的无版本配置需要管理员手动处理。

**Velocity 和 BungeeCord/Waterfall。** 两者均使用 `platform_config_version: 1`。MCEEW 会在 2.10.0 的配置中补写 `language: auto`。对于缺失的可选设置，加载时会补充默认值，并将与旧版默认模板和时间格式完全一致的内容替换为新版默认值。这些可选设置和默认值的调整仅在内存中生效。若要覆盖默认值，请在现有文件中添加对应键。代理端重载失败时会保留上次生效的配置。
