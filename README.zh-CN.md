# MCEEW

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md)

MCEEW 将 Wolfx 提供的地震预警、地震报告和海啸信息带入 Minecraft。可在单个服务器上运行，也可通过代理端向整个群组服发送通知。

## 功能

- **地震预警**来自日本气象厅（JMA 紧急地震速报，含预报和警报）、四川、福建、中央气象署（CWA）、中国地震台网（CENC）和重庆。能否收到 CWA 预警取决于 Wolfx 是否提供该数据。
- **JMA 地震信息和 CENC 地震速报**支持聊天通知和查询。玩家可通过最新一报了解 JMA 实测震度、CENC 自动测定或正式测定结果。
- **JMA 海啸信息**包括警报、注意报、区域变化和观测结果。**JMA 特别地震信息**涵盖南海海槽和北海道至三陆近海的通报。
- **最低震度或烈度**可按数据源分别设置。七个数据源支持按预估值、实测值或参考值过滤，默认均不过滤。
- **精简的聊天通知**优先显示来源、状态和最大震度或烈度。常规通知占六至八行，列出带方位的坐标、当地时间，以及可用的受影响地区摘要或官方说明。
- **Boss 栏**在 Spigot、Paper、Folia 和 Velocity 上显示预估、实测或参考的最大震度或烈度。后续报告会更新同一条 Boss 栏。默认显示 30 秒，每名玩家最多同时显示三条。
- **通知渠道**包括聊天、标题、音效和 Boss 栏，受支持的渠道默认全部开启。可用权限控制接收范围，代理端还可按后端服务器或服务器组指定接收对象。
- **界面语言**适用于命令帮助、菜单、查询、操作反馈和配置注释。支持英文、日文、简体中文和繁体中文。通知和官方电文保留原文。

游戏内通知受上游数据源和服务器连接状况影响。遇到紧急情况，请以官方预警和当地疏散指示为准。
[Wolfx 数据使用说明](https://wolfx.jp/en/docs/open-api)

## 下载与运行要求

请根据负责发送通知的服务端或代理端选择 JAR 文件。
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC（Bukkit 版）](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| 平台 | 发布文件 | Java 版本 | 支持的通知渠道 |
| --- | --- | --- | --- |
| Spigot 或 Paper 1.13.2+、Folia 1.19.4+ | `MCEEW-2.11.0.jar` | 插件要求 11+ | 聊天、标题、音效、Boss 栏 |
| Velocity 3.4.x、3.5.x 或 4.x | `MCEEW-Velocity-2.11.0.jar` | 3.4.x 要求 17+，3.5.x 要求 21+，4.x 要求 25+ | 聊天、标题、音效、Boss 栏 |
| BungeeCord 或 Waterfall 1.21 最终版 | `MCEEW-BungeeCord-2.11.0.jar` | 插件要求 11+ | 聊天、标题 |

如果服务端或代理端对 Java 版本的要求更高，请以其要求为准。Velocity 的 Boss 栏需要 Minecraft Java 版 1.9 或更高版本。播放音效需要 Java 版 1.19.3 或更高版本，且玩家须已连接到后端服务器。

## 安装与升级

1. 停止服务端或代理端。将对应的 JAR 文件放入 `plugins/` 目录，升级时替换旧文件。**如需全服通知，只在代理端安装 MCEEW。** 后端同时安装可能导致重复通知。
2. 启动服务端或代理端。Bukkit 和 BungeeCord/Waterfall 的配置文件为 `plugins/MCEEW/config.yml`，Velocity 为 `plugins/mceew/config.yml`。
3. 选择数据源和通知方式。保留 [`language: auto`](docs/CONFIGURATION.zh-CN.md#语言) 即可按 JVM 默认区域设置选择语言，无法匹配时使用英文。也可将 `language` 设为 `en`、`ja`、`zh-CN` 或 `zh-TW`。
4. 运行 `/eew reload` 应用更改。使用 `/eew info jma` 查看最新的 JMA 地震信息，或用 `/eew test alert` 向玩家发送标有测试字样的示例。

**从 2.10.0 升级时**，Bukkit 会将原文件备份为 `config.yml.v10.bak`，并将配置版本从 10 升至 11。Velocity 和 BungeeCord/Waterfall 的配置版本仍为 1。各平台都会添加 `language: auto` 并保留自定义模板。

升级后默认启用 Boss 栏，即使之前已关闭聊天通知。要改为默认关闭，请在 Bukkit 的 `Action` 下，或 Velocity 的 `notifications` → `defaults` 下设置 `bossbar: false`。在 Velocity 上还请检查各数据源和后端服务器的覆盖设置。示例见[配置与升级指南](docs/CONFIGURATION.zh-CN.md#boss-栏)。

## 命令与权限

`/mceew` 是 `/eew` 的别名。玩家默认接收通知。

| 命令 | 可用对象 | 作用 |
| --- | --- | --- |
| `/eew` | 所有人 | 显示插件版本和命令帮助 |
| `/eew info jma`、`/eew info cenc` | 所有人 | 显示最新的 JMA 地震信息或 CENC 地震速报 |
| `/eew info tsunami` | 所有人 | 显示海啸状态和受影响的沿岸地区，或提示当前信息不可用 |
| `/eew info special [product]` | 所有人 | 列出带发布日期的特别地震信息，附加电文代码可查看官方原文 |
| `/eew test <source>` | 管理员 | 向玩家发送标有测试字样的示例。使用 `/eew test` 列出可用示例 |
| `/eew reload` | 管理员 | 应用 `config.yml` 的更改 |

在 Bukkit 上，请通过控制台或使用 OP 账号执行测试和重载。代理端管理员需要 `mceew.admin` 权限。各数据源的通知权限及代理端接收范围规则见配置指南。

## 截图

以下截图来自 Minecraft Java 版 1.21.11，在单人演示世界中本地回放 Wolfx 报告时截取，聊天窗口处于关闭状态。彩色条按对应来源的震度或烈度标准显示震动强度，两次更新之间长度不变。点击截图可查看原图。

| JMA 紧急地震速报 | CENC 地震速报 |
| --- | --- |
| [![JMA 警报最终报，预估最大震度 7，附警报区域摘要和坐标](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![CENC 正式测定，参考烈度 5 度，分别列出发震和发布时间](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

<details>
<summary>其他预警、观测结果与特别通报</summary>

| 四川地震预警 | 重庆地震预警 |
| --- | --- |
| [![四川预警，预估烈度 6 度，无深度估计](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) | [![重庆预警，预估烈度 6 度，附深度和坐标](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

| 福建地震预警 | CWA 地震预警 |
| --- | --- |
| [![福建 3.1 级地震预警，无烈度条](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA 预警，预估震度 2，附预警 ID](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC 地震预警 | JMA 地震信息 |
| --- | --- |
| [![CENC 预警，预估烈度 6 度，震级 4.4](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![JMA 实测震度 1，附官方海啸说明](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) |

| JMA 海啸警报 | JMA 特别地震信息 |
| --- | --- |
| [![海啸警报列出受影响的沿岸地区、预计浪高和首波到达时间](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![南海海槽例行解说及查看完整电文的命令](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

</details>

## bStats

[![Bukkit 使用统计](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity 使用统计](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord 和 Waterfall 使用统计](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)

## 构建

使用 Maven 和 JDK 25，在仓库根目录运行 `mvn clean verify`。生成的 JAR 文件位于各平台模块的 `target/` 目录。

## 许可证

[GNU 通用公共许可证第 3 版](LICENSE)
