![Live Server Browser](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/brand/banner.png)

**Live Server Browser** adds a server browser to Minecraft's multiplayer screen. Find popular servers, see their
live status and player history, compare them, and check why a server does not connect, without leaving the game.

Live data comes from [MCAPI.TR](https://mcapi.tr), a free Minecraft server status API. No account, no API key, no
server plugin.

## Features

![One click from the multiplayer screen](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/01-one-click.png)

- **Server Browser button** above your server list, or a key you bind yourself (unbound by default).
- **Overview**: look up any Java or Bedrock address, see live MCAPI.TR totals, the top trending servers, your
  favorites and the servers you opened this session.

![Discover popular servers](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/03-discover.png)

- **Discover**: servers from the MCAPI.TR catalog, most players first, each with its icon, version and status.
- **Trending**: the MCAPI.TR trend ranking with score and change in interest.

![Details and player history](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/05-server-details.png)

- **Server details**: status, players, version, MOTD and latency, with a 24-hour, 7-day or 30-day player chart.
  Join, add to your vanilla server list, copy the address, or open it on mcapi.tr.

![Compare side by side](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/06-compare.png)

- **Compare** 2 to 5 servers side by side, with one colour per server in a shared 24-hour chart.

![Find out why you can't connect](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/07-connection-check.png)

- **Connection check**: DNS, SRV, network and Minecraft status checks from MCAPI.TR. Also offered on the
  disconnect screen for the server you tried to join.

![Favorites and alerts](https://raw.githubusercontent.com/Nexuby/mcapitr-mod/main/media/gallery/08-favorites-alerts.png)

- **Favorites**, stored only on your computer.
- **Optional extras, off by default**: a toast when a favorite comes online or goes offline (up to 10 servers), a
  small HUD with your own connection info, and a local play history.

Available in **English, Turkish, German and Spanish**.

## Compatibility

| | |
|---|---|
| Minecraft | 1.21.6 – 1.21.11, 26.1 – 26.3 (Java Edition) |
| Loader | Fabric Loader 0.20.1+ with [Fabric API](https://modrinth.com/mod/fabric-api), NeoForge or Forge |
| Side | Client only |
| Also tested with | Lunar Client (Fabric) |

Each file covers one Minecraft version range and one loader; pick the one that matches your game.

## What the numbers mean

- Player history and the online ratio come from MCAPI.TR's own observations. The online ratio is the share of
  checks in which the server answered; it is not uptime.
- Latency is measured from MCAPI.TR's probe location, not from your computer.
- The connection check does not test login, whitelists or gameplay.

## Privacy

- The mod talks only to `https://mcapi.tr/api/v1`, and only while the browser is open or a favorite is being
  watched.
- It sends the server addresses you view and a User-Agent with the mod and Minecraft versions. No player name,
  account or device identifier is sent.
- Private, local and reserved addresses are refused before any request is made.
- Settings, favorites and play history stay in `config/liveserverbrowser/` on your computer.

## Links

- Website and API: [mcapi.tr](https://mcapi.tr)
- Source code (MIT): [github.com/Nexuby/mcapitr-mod](https://github.com/Nexuby/mcapitr-mod)
- Support: [Discord](https://discord.gg/vf4MFXMRag)
