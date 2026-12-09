# Project description (Modrinth / CurseForge)

Page bodies: Modrinth uses [`../media/DESCRIPTION-modrinth.md`](../media/DESCRIPTION-modrinth.md), without
images, because Modrinth's content rules (6.2) forbid images made with generative AI anywhere on a project page,
and the banner and feature images in `media/` were made with an AI assistant. Its gallery holds unedited in-game
screenshots only. CurseForge uses [`../media/DESCRIPTION.md`](../media/DESCRIPTION.md) with the images.
Modrinth also needs the "Contains AI-generated content" disclosure (code, assets, text). This file keeps the name, summary and metadata, and a plain-text description for places that do
not show images.

**Categories:** Modrinth *Utility*, *Social*; CurseForge *Utility & QoL*, *Server Utility*.
**Environment:** client required, server unsupported. **Loaders:** Fabric, NeoForge, Forge (from 1.1.0; 1.0.0 is Fabric only).
**Dependency:** Fabric API (required, Fabric only).

**Name:** Live Server Browser (no suffix on the platforms; see TECHNICAL_DECISIONS.md §6)

**Summary (one line):** Browse, compare and diagnose Minecraft servers from the multiplayer screen, with live data
by MCAPI.TR.

---

## Description

Live Server Browser adds a server browser to the multiplayer screen. Look up any Java or Bedrock server, see
who is online, how it did over the last day, week or month, and why it might not be reachable, without leaving
the game.

### Features

- **Discover and Trending**: servers known to MCAPI.TR, sorted by players or trend score.
- **Server page**: status, MOTD, version, icon, latency and history charts (24 h, 7 d, 30 d). Missing observations
  are shown as gaps, not as zero players.
- **Join or add to your server list** with Minecraft's own connect screen and server list.
- **Diagnostics**: DNS, SRV, port and protocol checks, also offered on the disconnect screen.
- **Compare** up to 5 servers side by side.
- **Favorites** stored on your computer, with optional online/offline notifications.
- **Optional HUD**: address, players, ping and session time from your own client.
- **Optional play history**, kept on your computer.
- English, Turkish, German and Spanish.

### What the numbers mean

Player counts, latency and history are measured by MCAPI.TR from its own location, not by your client. The
"observed online" figure is the share of MCAPI.TR's observations that found the server online; it is not an
uptime guarantee.

### Privacy

- Requests go only to `https://mcapi.tr/api/v1`, at most 30 per minute. No account or API key.
- Private, loopback and local addresses are never sent.
- Your player name, UUID and account data are never read or sent. Your server list is never uploaded.
- Notifications, HUD and play history are off until you turn them on.

### Requirements

Minecraft 1.21.6–1.21.11 and 26.1–26.3 (one file per version range and loader). Fabric (Loader 0.20.1 or newer and Fabric API), NeoForge or Forge. Java 21 (1.21.x) or 25 (26.x). Client side
only.

### Links

- Source code: https://github.com/Nexuby/mcapitr-mod (MIT License)
- MCAPI.TR: https://mcapi.tr
