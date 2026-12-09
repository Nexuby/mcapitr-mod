# Live Server Browser - MCAPI.TR

![Live Server Browser](media/brand/banner.png)

A client mod for Fabric, NeoForge and Forge that adds a server browser to Minecraft's multiplayer screen. Find servers, see their
live status and player history, and check why a server does not connect, without leaving the game.

Live data comes from [MCAPI.TR](https://mcapi.tr), a free Minecraft server status API. No account and no API
key are needed.

## Features

Press **Server Browser** in the top-right corner of the multiplayer screen, or set a key for
*Open Live Server Browser* in Options > Controls > Key Binds (unbound by default).

- **Server icons** in every list, next to each server.
- **Overview**: look up any Java or Bedrock address, platform totals, the top trending servers, your favorites
  and the servers you opened in this session.
- **Discover**: servers from the MCAPI.TR catalog, most players first.
- **Trending**: the MCAPI.TR trend ranking, with score and query interest.
- **Favorites**: servers you saved, stored only on your computer.
- **Compare**: 2 to 5 servers side by side, with one colour per server in a 24-hour player chart.
- **Server details**: icon, status, players, version, MOTD, and a 24-hour, 7-day or 30-day player history chart.
  Join or add the server to your vanilla server list (Java), copy the address, add it to Compare, or open its
  page on mcapi.tr.
- **Connection check**: DNS, SRV, network connection and Minecraft status response, checked from MCAPI.TR. Also
  offered on the disconnect screen for the server you tried to join.
- **Settings** (top-left of every tab). Off by default:
  - **Notifications**: a toast when a favorite marked with *Notify* comes online or goes offline (up to 10
    servers, checked every 2 to 15 minutes while the game runs).
  - **HUD**: address, players in the tab list, your ping and session time, from your own client only.
  - **Play history**: when you joined and left servers and the total time per server.

Languages: English, Turkish, German and Spanish.

### Screenshots

| | |
|---|---|
| ![Discover](media/gallery/03-discover.png) | ![Server details](media/gallery/05-server-details.png) |
| ![Compare](media/gallery/06-compare.png) | ![Connection check](media/gallery/07-connection-check.png) |

More in [`media/gallery`](media/gallery). The mod icon is drawn in [`media/brand/icon.svg`](media/brand/icon.svg).

### What the numbers mean

- Player history and "online ratio" come from MCAPI.TR's own observations. The online ratio is the share of
  observations in which the server answered. It is not uptime.
- Latency is measured from MCAPI.TR's probe location, not from your computer.
- The connection check also runs from MCAPI.TR. It does not test login, authentication, whitelists or gameplay.
- "Interest" on the trending page compares MCAPI.TR queries over two days. It is not a player count.

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 (Java Edition) |
| Loader | Fabric Loader 0.20.1 or newer with Fabric API, NeoForge, or Forge |
| Java | 21 for 1.21.x, 25 for 26.x (the version Minecraft itself needs) |

The mod runs on the client only and does nothing on servers.

## Download

- Modrinth: https://modrinth.com/mod/live-server-browser
- CurseForge: https://www.curseforge.com/minecraft/mc-mods/live-server-browser
- GitHub: [Releases](https://github.com/Nexuby/mcapitr-mod/releases) (with SHA-256 checksums)

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/), [NeoForge](https://neoforged.net/) or
   [Forge](https://files.minecraftforge.net/) for your Minecraft version.
2. Put the matching mod JAR into your `mods` folder; on Fabric also [Fabric API](https://modrinth.com/mod/fabric-api).
   Each JAR is for one loader and one Minecraft version range and says so in its name:
   `liveserverbrowser-neoforge-<version>+1.21.6.jar` is the NeoForge build for 1.21.6–1.21.8. The ranges:
   `+1.21.6` for 1.21.6–1.21.8, `+1.21.9` for 1.21.9–1.21.10, `+1.21.11` for 1.21.11, `+26.1` for 26.1–26.1.2,
   `+26.2` for 26.2, `+26.3` for 26.3. (1.0.0 was Fabric only and its JARs have no loader in the name.)
3. Start the game and open **Multiplayer**.

## Privacy

- The mod only talks to `https://mcapi.tr/api/v1`, and only when you open a browser page or press a button.
- It sends the server addresses you view, and a User-Agent with the mod, loader and Minecraft versions. No
  player name, account or device identifier is sent.
- Addresses written as local, private or reserved IPs, and names such as `localhost` or `*.local`, are refused
  before any request is made. MCAPI.TR itself also refuses to check private networks.
- Settings, favorites and play history are saved in `config/liveserverbrowser/` (`config.json`,
  `favorites.json`, `sessions.json`) and never leave your computer. Play history keeps only server addresses and
  times, never your player name or UUID, and can be cleared in Settings.
- With notifications turned on, the addresses of the favorites you marked are checked in the background while
  the game runs (at most 10 servers, at least 2 minutes apart). The HUD sends no requests.
- The mod limits itself to 30 requests per minute and honours the API's rate limits. Server icons in lists are
  fetched separately (one small request per Java server you see, at most 120 per minute) and kept in memory only.

## Building

Requires JDK 25 (the 1.21.x JARs are still compiled for Java 21).

```sh
./gradlew build
```

One JAR per Minecraft version range and loader is written to `mod/versions/<minecraft>-<loader>/build/libs/`. To
start a development client for one of them:

```sh
./gradlew :mod:26.3-fabric:runClient
./gradlew :mod:26.3-neoforge:runClient
./gradlew :mod:26.3-forge:runClientClient   # Forge: one run task per source set; the mod is in client
```

`-Pmcapi.loaders=fabric` (or `neoforge`, `forge`, comma-separated) configures only those loaders, which is much
faster: ForgeGradle prepares every Forge version while Gradle configures the build.

One source tree serves every version and loader with [Stonecutter](https://stonecutter.kikugie.dev/): lines that
differ are wrapped in comments such as `//? if >=26.2 {` or `//? if neoforge {`, and each build uncomments its own
branch. Up to 1.21.10 `Identifier` is called `ResourceLocation`; `mod/build.gradle` swaps that name. The checked-in
source is in the 26.3 Fabric state. To edit another node in an IDE, run the Gradle task
`Set active project to <node>` and run `Reset active project` before committing. Version-specific calls are kept in
`mod/src/client/java/tr/mcapi/mod/client/compat/` and `screen/BrandedScreen.java`; loader-specific code only in
`bootstrap/` (`FabricClientMod`, `NeoForgeClientMod`, `ForgeClientMod`, each built only for its loader) and the
loader's metadata file. `ClientCore` holds everything the three entrypoints share.

To build and test only the platform-independent module (no Minecraft download):

```sh
./gradlew -Pmcapi.commonOnly=true :common:build
```

### Project layout

- `common/`: plain Java with no Minecraft code. API client, caching, rate limiting, address validation,
  favorites storage. Covered by unit tests.
- `mod/`: the client mod for all loaders. Screens, widgets, the multiplayer screen button and one entrypoint per
  loader. `mod/build.gradle` is shared; `mod/fabric.gradle`, `neoforge.gradle` and `forge.gradle` add each loader's
  Gradle plugin (Fabric Loom, ModDevGradle, ForgeGradle 7).
- `docs/TECHNICAL_DECISIONS.md`: chosen versions, API contract notes, architecture and test results.

## License

[MIT](LICENSE) © 2026 Nexuby Software Services
