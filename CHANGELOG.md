# Changelog

All notable changes to Live Server Browser are listed here. Versions follow [Semantic Versioning](https://semver.org/).

## [1.1.0] - unreleased

### Added

- **NeoForge** and **Forge** builds for the same Minecraft versions as Fabric (1.21.6–1.21.11 and 26.1–26.3). Every
  feature is the same on all three loaders. NeoForge and Forge need no extra library.

### Changed

- JAR names now include the loader: `liveserverbrowser-<loader>-<version>+<minecraft>.jar`.
- The User-Agent names the loader the mod runs on (`Fabric`, `NeoForge` or `Forge`).

## [1.0.0] - 2026-12-09

First version, for Minecraft 1.21.6–1.21.11 and 26.1–26.3 with Fabric (one JAR per version range).

### Added

- **Server Browser** button on the multiplayer screen, and a key binding (unbound by default, set it in Controls).
- **Overview**: MCAPI.TR totals and a search box for any Java or Bedrock address.
- **Discover** and **Trending**: servers known to MCAPI.TR, sorted by players or by trend score.
- **Favorites**, stored only on your computer, with ordering and optional notifications.
- **Server page**: live status, MOTD, version, MCAPI.TR latency and 24 h / 7 d / 30 d history charts with
  gaps where nothing was observed. Join, add to the server list, copy the address, open on mcapi.tr.
- **Compare**: 2 to 5 servers side by side, with a 24 hour player chart in one colour per server.
- **Diagnostics**: DNS, SRV, port and protocol checks run by MCAPI.TR, started only by you. Also offered on the
  disconnect screen for the server you tried to join.
- **Notifications** (off by default): a toast when a favorite you marked comes online or goes offline, at most
  10 servers, checked every 2 minutes or less often while the game runs.
- **HUD** (off by default): server address, players in the tab list, your ping and session time. It uses only data
  your game already has and sends no requests.
- **Play history** (off by default): when you joined and left servers and the total time per server, stored only
  on your computer and clearable in Settings.
- **Server icons** on the server page and in every list (Discover, Trending, Favorites, Compare, Overview), loaded
  from MCAPI.TR at most 120 per minute, kept only in memory and size-checked before use. Bedrock servers show the
  default icon.
- **Settings** screen: General, Notifications, HUD, Privacy and About.
- English, Turkish, German and Spanish.

### Privacy

- Requests go only to `https://mcapi.tr/api/v1`, at most 30 per minute.
- Private, loopback and local addresses are refused before any request.
- No player name, UUID, session or account data is read, stored or sent.
