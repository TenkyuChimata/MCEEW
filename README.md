# MCEEW

MCEEW brings earthquake early warnings, earthquake reports and tsunami information
from Wolfx into Minecraft. Run it on a standalone server or send notifications
across a proxy network.

## Features

- **Earthquake early warnings** from JMA (forecasts and warnings), Sichuan, Fujian, CWA, CENC and Chongqing. CWA delivery depends on availability from Wolfx.
- **Earthquake information** from JMA and CENC. Players can read reports in chat or look up the latest one, including JMA's observed shaking and CENC's automatic or reviewed determination.
- **JMA tsunami information** with warnings, advisories, area changes and observations. **JMA special earthquake information** covers Nankai Trough and Hokkaido–Sanriku bulletins.
- **Minimum intensity** for seven feeds. Choose the minimum predicted, observed or reference intensity for each feed that supplies it. All thresholds are off by default.
- **Configurable delivery** through chat, titles and supported sounds. Control who receives alerts with player permissions and, on proxies, backend servers or groups.

In-game notifications depend on the upstream feed and the server connection.
For emergency decisions, follow official warnings and local evacuation instructions.
[Wolfx data usage notes](https://wolfx.jp/en/docs/open-api)

## Downloads and requirements

Choose the JAR for the host that will send notifications.
[GitHub Releases](https://github.com/TenkyuChimata/MCEEW/releases) · [Modrinth](https://modrinth.com/plugin/mceew) · [SpigotMC (Bukkit edition)](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/)

| Platform | Release JAR | Java | Available channels |
| --- | --- | --- | --- |
| Spigot or Paper 1.13.2+, Folia 1.19.4+ | `MCEEW-2.10.0.jar` | 11+ for the plugin | Chat, title, sound |
| Velocity 3.4.x, 3.5.x or 4.x | `MCEEW-Velocity-2.10.0.jar` | 17+ for 3.4.x, 21+ for 3.5.x, 25+ for 4.x | Chat, title, sound |
| BungeeCord or the final Waterfall 1.21 release | `MCEEW-BungeeCord-2.10.0.jar` | 11+ for the plugin | Chat, title |

Use the Java version required by your server or proxy if it is higher. Velocity
sound requires a player connected to a backend with a Minecraft Java client
running 1.19.3 or newer.

## Installation and upgrade

1. Stop the server or proxy. Place the matching JAR in its `plugins/` directory, replacing the old JAR on upgrade. **For network-wide alerts, install MCEEW on the proxy only.** A second copy on a backend can send duplicate notifications.
2. Start the host. The configuration file is `plugins/MCEEW/config.yml` on Bukkit and BungeeCord/Waterfall, or `plugins/mceew/config.yml` on Velocity.
3. Choose your sources and notification settings, then run `/eew reload`. Use `/eew info jma` to read the latest report or `/eew test alert` to send players a marked example.

When upgrading from 2.9.2, Bukkit saves the original configuration as
`config.yml.v9.bak` and migrates it from version 9 to 10. Velocity and
BungeeCord/Waterfall keep configuration version 1 and load the new defaults
without rewriting the file. Custom message templates are preserved.
[Configuration and upgrade guide](docs/CONFIGURATION.md)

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

These screenshots show a vanilla Minecraft Java 1.21.11 replay of notifications
sent by MCEEW on Paper. The reports, dates and places are controlled examples.
Select an image to view it at its original pixel size.

| JMA tsunami information | JMA special earthquake information |
| --- | --- |
| [![A tsunami warning upgrade names the Okinawa Main Island area and gives wave details in chat](docs/screenshots/jma-tsunami.png)](docs/screenshots/jma-tsunami.png) | [![A corrected Nankai Trough bulletin shows the category 巨大地震注意 below the title](docs/screenshots/jma-special-earthquake.png)](docs/screenshots/jma-special-earthquake.png) |

<details>
<summary>Earthquake early warnings and earthquake reports (8 feeds)</summary>

| JMA early warning | Sichuan early warning |
| --- | --- |
| [![JMA warning with an assumed hypocenter and predicted intensity 6 lower](docs/screenshots/jma-eew.png)](docs/screenshots/jma-eew.png) | [![Sichuan warning with intensity 8 in the title and the full epicenter name in the subtitle](docs/screenshots/sichuan-eew.png)](docs/screenshots/sichuan-eew.png) |

The following four views show the in-game title and subtitle.

| Fujian early warning | CWA early warning |
| --- | --- |
| [![Fujian warning with the epicenter and estimated magnitude 3.1](docs/screenshots/fujian-eew.png)](docs/screenshots/fujian-eew.png) | [![CWA warning with the place name and predicted intensity 2 in Traditional Chinese](docs/screenshots/cwa-eew.png)](docs/screenshots/cwa-eew.png) |

| CENC early warning | Chongqing early warning |
| --- | --- |
| [![China Earthquake Networks Center warning with predicted intensity 6 and the epicenter](docs/screenshots/cenc-eew.png)](docs/screenshots/cenc-eew.png) | [![Chongqing warning with predicted intensity 6 and the epicenter](docs/screenshots/chongqing-eew.png)](docs/screenshots/chongqing-eew.png) |

Earthquake reports appear in chat only. Each view shows one complete report.

| JMA earthquake information | CENC earthquake information |
| --- | --- |
| [![JMA chat report with observed intensity 5 lower, long-period ground motion class 3 and the official comment](docs/screenshots/jma-earthquake-information.png)](docs/screenshots/jma-earthquake-information.png) | [![Reviewed CENC chat report with reference intensity 5 and separate origin and issue times](docs/screenshots/cenc-earthquake-information.png)](docs/screenshots/cenc-earthquake-information.png) |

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
