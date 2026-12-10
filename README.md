# MCEEW

MCEEW brings earthquake and tsunami information from Wolfx into Minecraft. Run it on a
standalone server or send alerts across a proxy network.

## Features

- Receives JMA, CENC, Sichuan, Fujian and Chongqing earthquake warnings, plus CWA warnings where Wolfx supplies them
- Announces earthquake reports from JMA and CENC and lets players look up the latest report
- Announces JMA tsunami warnings, changes and observations, and new Nankai Trough or Hokkaido–Sanriku earthquake bulletins
- Filters earthquake warnings and reports by each feed's minimum predicted, observed or reference intensity
- Sends configurable chat messages, titles and, on supported platforms, sounds
- Filters alerts by player permission and, on proxies, by backend server or group

## Downloads and requirements

Get all three editions on [Modrinth](https://modrinth.com/plugin/mceew).
The standalone server edition is also on [SpigotMC](https://www.spigotmc.org/resources/mceew-earthquake-early-warning.104549/).

| Platform | Release JAR | Java | Warning channels |
| --- | --- | --- | --- |
| Spigot or Paper 1.13.2+, Folia 1.19.4+ | `MCEEW-2.10.0.jar` | 11+ | Chat, title, sound |
| Velocity | `MCEEW-Velocity-2.10.0.jar` | 17+ for 3.4.x, 21+ for 3.5.x, 25+ for 4.x | Chat, title, sound |
| BungeeCord or Waterfall 1.21 (final release) | `MCEEW-BungeeCord-2.10.0.jar` | 11+ for the plugin | Chat, title |

Use the Java version required by your server or proxy if it is higher. Velocity
sound requires a player on a backend server with a Minecraft Java client running
1.19.3 or newer.

## Installation

1. Put the matching JAR in your server or proxy's `plugins/` directory. **For network-wide alerts, install MCEEW on the proxy only.** A second copy on a backend can send duplicate alerts.
2. Start the server or proxy to generate `plugins/MCEEW/config.yml` (`plugins/mceew/config.yml` on Velocity).
3. Edit the file to choose your warning sources and messages, then run `/eew reload`. Run `/eew test alert` when ready to send a marked test to players.

On upgrade, MCEEW 2.10.0 backs up the Bukkit configuration and migrates 2.9.2
from schema 9 to 10 in one step. Earlier releases also upgrade automatically.
Velocity and BungeeCord/Waterfall keep schema 1. [Configuration upgrade details](docs/CONFIGURATION.md#upgrading-existing-templates)

If tests reach players but live reports seem quiet, check the console for
`Connected to WebSocket API.` and try `/eew info jma`. The first earthquake
list fills the cache silently. If the cache is populated, check the source
switch, minimum intensity and player permissions.

### Minimum intensity

All feeds start unfiltered. For example, these top-level settings on any edition
start JMA forecast notifications at shindo 5 lower and CENC earthquake report
notifications at reference intensity VI. Equality qualifies. Apply the change
with `/eew reload`.

```yaml
minimum_intensity:
  jma_eew: "5-"
  cenc_eqlist: 6
```

An official JMA warning or an unknown intensity can open an event. Once it
qualifies, later corrections, downgrades and cancellations can still reach
players. The configuration guide lists each supported feed and its intensity scale.
[Minimum intensity settings](docs/CONFIGURATION.md#minimum-intensity)

### JMA tsunami and special earthquake bulletins

Both feeds are enabled by default. A verified tsunami warning or advisory already in force
is announced when the server connects. Players can check the current verification status
with `/eew info tsunami`. Use `/eew info special` for dated reports by product. Routine
explanations use chat. Shaking thresholds apply independently to the earthquake feeds.
[Bulletin settings and delivery](docs/CONFIGURATION.md#jma-tsunami-and-special-earthquake-information)

## Commands and permissions

`/mceew` is an alias for `/eew`.

| Command | Who can use it | What it does |
| --- | --- | --- |
| `/eew` | Everyone | Shows the plugin version and command help |
| `/eew info jma`, `/eew info cenc` | Everyone | Shows the latest cached report from that source |
| `/eew info tsunami`, `/eew info special [product]` | Everyone | Shows tsunami status or the latest special earthquake reports. A product code opens its official text |
| `/eew test <source>` | Admins | Sends a test warning for `forecast`, `alert`, `sc`, `fj`, `cwa`, `cenc`, `cq`, `tsunami`, or `special` |
| `/eew reload` | Admins | Applies changes to `config.yml` |

On standalone servers, test and reload require operator status. On a proxy,
grant `mceew.admin` to administrators. Players receive alerts by default.
For source switches, message placeholders, notification permissions and proxy
targeting examples, see the [configuration guide](docs/CONFIGURATION.md).

## Building

With Maven and JDK 25, run `mvn clean verify` from the repository root. The three
release JARs are in `mceew-bukkit/target/`, `mceew-velocity/target/`, and
`mceew-bungeecord/target/`.

## Screenshots

![1.png](https://s2.loli.net/2024/02/29/IwmO7C4foXhk2ZP.png)
![2.png](https://s2.loli.net/2024/02/29/G9EjJDSUtwyVgMQ.png)
![3.png](https://s2.loli.net/2024/02/29/kUsoMQPlBz98DcW.png)
![4.png](https://s2.loli.net/2024/02/29/ncFAuWD4wEsqIah.png)
![5.png](https://s2.loli.net/2024/04/03/QltcV4RZfe8kwIm.png)
![6.png](https://s2.loli.net/2025/09/13/GNYrfU8JQTP7IdE.png)
![7.png](https://files.seeusercontent.com/2026/08/09/8gkT/2026-08-09_233526.png)
![8.png](https://s2.loli.net/2024/02/29/OSGKuyq9zE8ChTY.png)
![9.png](https://s2.loli.net/2024/02/29/tuXgnVqkrxQoYGJ.png)

## bStats

[![Bukkit usage](https://bstats.org/signatures/bukkit/MCEEW.svg)](https://bstats.org/plugin/bukkit/MCEEW/17261)

[![Velocity usage](https://bstats.org/signatures/velocity/MCEEW.svg)](https://bstats.org/plugin/velocity/MCEEW/33363)

[![BungeeCord and Waterfall usage](https://bstats.org/signatures/bungeecord/MCEEW.svg)](https://bstats.org/plugin/bungeecord/MCEEW/33371)
