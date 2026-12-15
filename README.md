# MCEEW

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md)

MCEEW brings earthquake early warnings, earthquake reports and tsunami information
from Wolfx into Minecraft. Run it on a standalone server or send notifications
across a proxy network.

## Features

- **Earthquake early warnings** from JMA (forecasts and warnings), Sichuan, Fujian, CWA, CENC and Chongqing. CWA delivery depends on availability from Wolfx.
- **Earthquake information** from JMA and CENC. Players can read reports in chat or look up the latest one, including JMA's observed shaking and CENC's automatic or reviewed determination.
- **JMA tsunami information** with warnings, advisories, area changes and observations. **JMA special earthquake information** covers Nankai Trough and Hokkaido–Sanriku bulletins.
- **Minimum intensity** for seven feeds. Choose the minimum predicted, observed or reference intensity for each feed that supplies it. All thresholds are off by default.
- **Compact chat** puts the source, status and maximum shaking first. Typical reports use six to eight lines, with directional coordinates, local times and a short summary of affected areas or official comments when available.
- **Boss bars** on Spigot, Paper, Folia and Velocity show maximum predicted, observed or reference shaking. Each update refreshes the same bar. The defaults are 30 seconds and up to three bars per player.
- **Delivery controls** for chat, titles, sounds and boss bars. All supported channels start enabled. Use permissions and, on proxies, backend servers or groups to choose recipients.
- **Interface language** for command help, menus, queries, feedback and configuration comments. Choose English, Japanese, Simplified Chinese or Traditional Chinese. Notifications and official bulletins keep their original languages.

In-game notifications depend on the upstream feed and the server connection.
For emergency decisions, follow official warnings and local evacuation instructions.
[Wolfx data usage notes](https://wolfx.jp/en/docs/open-api)

## Downloads and requirements

Choose the JAR for the host that will send notifications.
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC (Bukkit edition)](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| Platform | Release JAR | Java | Available channels |
| --- | --- | --- | --- |
| Spigot or Paper 1.13.2+, Folia 1.19.4+ | `MCEEW-2.11.0.jar` | 11+ for the plugin | Chat, title, sound, boss bar |
| Velocity 3.4.x, 3.5.x or 4.x | `MCEEW-Velocity-2.11.0.jar` | 17+ for 3.4.x, 21+ for 3.5.x, 25+ for 4.x | Chat, title, sound, boss bar |
| BungeeCord or the final Waterfall 1.21 release | `MCEEW-BungeeCord-2.11.0.jar` | 11+ for the plugin | Chat, title |

Use the Java version required by your server or proxy if it is higher. Velocity
boss bars require Java Edition 1.9 or newer. Velocity sound requires Java Edition
1.19.3 or newer and a connection to a backend server.

## Installation and upgrade

1. Stop the server or proxy. Place the matching JAR in its `plugins/` directory, replacing the old JAR on upgrade. **For network-wide alerts, install MCEEW on the proxy only.** A second copy on a backend can send duplicate notifications.
2. Start the host. The configuration file is `plugins/MCEEW/config.yml` on Bukkit and BungeeCord/Waterfall, or `plugins/mceew/config.yml` on Velocity.
3. Choose your sources and notification settings. Leave [`language: auto`](docs/CONFIGURATION.md#language) to use the JVM locale with English as the fallback, or set `language` to `en`, `ja`, `zh-CN` or `zh-TW`.
4. Run `/eew reload` to apply changes. Use `/eew info jma` to read the latest report or `/eew test alert` to send players a marked example.

**Upgrading from 2.10.0.** Bukkit saves `config.yml.v10.bak` and migrates
the file from version 10 to 11. Velocity and BungeeCord/Waterfall keep version 1.
All editions add `language: auto` and preserve custom templates.

Boss bars are enabled on upgrade, even with chat muted. To turn them off by
default, set `bossbar: false` under `Action` on Bukkit or under `defaults`
inside `notifications` on Velocity. Check any Velocity source and backend
overrides too. See the [configuration examples](docs/CONFIGURATION.md#boss-bars).

## Commands and permissions

`/mceew` is an alias for `/eew`. Players receive notifications by default.

| Command | Who can use it | What it does |
| --- | --- | --- |
| `/eew` | Everyone | Shows the plugin version and command help |
| `/eew info jma`, `/eew info cenc` | Everyone | Shows the latest earthquake report from that source |
| `/eew info tsunami` | Everyone | Shows the tsunami status and affected coasts, or tells you when current information is unavailable |
| `/eew info special [product]` | Everyone | Lists dated special earthquake bulletins. Add a product code to read its official text |
| `/eew test <source>` | Admins | Sends a marked example to players. Use `/eew test` to list the available examples |
| `/eew reload` | Admins | Applies changes to `config.yml` |

Use the console or an operator account for test and reload on Bukkit. Grant
`mceew.admin` to proxy administrators. The configuration guide lists the
per-source notification permissions and proxy targeting rules.

## Screenshots

These Minecraft Java 1.21.11 screenshots show local replays of Wolfx reports
in a single-player demo world with the chat window closed. The colored bar
shows shaking on the named source’s scale. Its length stays steady between
updates. Select a screenshot to see it at full size.

| JMA early warning | CENC earthquake information |
| --- | --- |
| [![JMA final warning with the predicted maximum of 7, a summary of warning areas and coordinates](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![Reviewed CENC report with reference intensity 5 and separate origin and issue times](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

<details>
<summary>Other warnings, observations and special bulletins</summary>

| Sichuan early warning | Chongqing early warning |
| --- | --- |
| [![Sichuan warning with predicted intensity 6 and no depth estimate](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) | [![Chongqing warning with predicted intensity 6, depth and coordinates](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

| Fujian early warning | CWA early warning |
| --- | --- |
| [![Fujian magnitude 3.1 warning without an intensity bar](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA warning with predicted intensity 2 and the warning ID](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC early warning | JMA earthquake information |
| --- | --- |
| [![CENC early warning with predicted intensity 6 and magnitude 4.4](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![JMA report of observed shindo 1 with the official tsunami comment](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) |

| JMA tsunami warning | JMA special earthquake information |
| --- | --- |
| [![Tsunami warning naming affected coasts with forecast height and first wave time](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![Routine Nankai Trough explanation with the command for the full bulletin](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

</details>

## bStats

[![Bukkit usage](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity usage](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord and Waterfall usage](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)

## Building

With Maven and JDK 25, run `mvn clean verify` from the repository root. The
release JARs are in each platform module's `target/` directory.

## License

[GNU General Public License v3.0](LICENSE)
