# Technical Decisions

Research date: 2026-12-06. Every version below was read from an official source on that date.
Nothing here is a compatibility claim for versions that were not tested.

## 1. Toolchain versions

| Item | Chosen value | Source | Notes |
|---|---|---|---|
| Minecraft | `26.3` (release, 2026-09-15) | https://piston-meta.mojang.com/mc/game/version_manifest_v2.json | `latest.release` was `26.3`; `26.4` was only at `rc-1`. |
| Java | 25 | Same manifest, `26.3.json` → `javaVersion.majorVersion = 25` | Bytecode target `release = 25`. |
| Fabric Loader | `0.20.1` (stable) | https://meta.fabricmc.net/v2/versions/loader/26.3 | First stable loader listed for 26.3. |
| Fabric API | `0.169.0+26.3` | https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml and `gradle.properties` on the `26.3` branch of https://github.com/FabricMC/fabric-api | Latest build for 26.3 on the research date. |
| Fabric Loom | `1.19.7` | https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml | The official example mod (`26.3` branch) uses `1.19-SNAPSHOT`. The spec forbids snapshots unless required, so the newest non-snapshot, non-alpha release `1.19.7` is used. Not yet built with (see §5). |
| Loom plugin id | `net.fabricmc.fabric-loom` | `build.gradle` on the `26.3` branch of https://github.com/FabricMC/fabric-example-mod | 26.x is shipped unobfuscated; the template uses plain `implementation` instead of `modImplementation` and has no mappings line. |
| Mappings | none (official Mojang names in the jar) | `yarn` list for 26.3 at https://meta.fabricmc.net/v2/versions/yarn/26.3 is empty; intermediary is `0.0.0` | Code uses Mojang class names such as `GuiGraphicsExtractor`, `Gui#setScreen`. |
| Gradle | `9.9.1` | Installed locally (`~/.gradle/wrapper/dists/gradle-9.9.1-bin`) | The example mod pins `9.8.2`. `9.9.1` was used because it was already on disk and the owner did not allow downloads. Loom 1.19.7 + Gradle 9.9.1 together: verified by the builds since 2026-12-07. |
| Gson | compile `2.11.0`, runtime = Minecraft's `2.14.0` | `26.3.json` library list contains `com.google.code.gson:gson:2.14.0` | `2.11.0` is the newest Gson in the local Gradle cache. Only long-stable Gson API (`Gson`, `JsonParser`, `@SerializedName`) is used. Gson is not bundled in the mod jar. |
| JUnit | Jupiter `5.14.4`, Platform Launcher `1.14.4` | Local Gradle cache | Gradle 9 needs the launcher on the test runtime classpath. |

### Local verification of the game jar
`%APPDATA%/.minecraft/versions/26.3/26.3.jar` has SHA-1 `e877b6a07acd633fb3bb475002175cec036e7b87`
and size 41,483,720 bytes, identical to `downloads.client` in Mojang's `26.3.json`. All Minecraft
class and method names used by the Fabric module were checked with `javap` against that jar.

Notable API differences from older tutorials that were caught this way:
- `GuiGraphics` is now `net.minecraft.client.gui.GuiGraphicsExtractor`; drawing methods are `fill`, `text`, `centeredText`, `setTooltipForNextFrame`.
- `Screen#render` is now `Screen#extractRenderState(GuiGraphicsExtractor, int, int, float)`.
- `Minecraft#setScreen` no longer exists; screens are switched with `minecraft.gui.setScreen(screen)`.
- Mouse input uses `MouseButtonEvent` (`x()`, `y()`, `button()`); keys use `KeyEvent`.
- `Button.OnPress#onPress(Button)` and `Button.builder(Component, OnPress).bounds(...).build()` are unchanged.

### Fabric API surface used (read from the 26.3 branch source)
- `net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT` → `afterInit(Minecraft client, Screen screen, int scaledWidth, int scaledHeight)`
- `net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(Screen)` → mutable `List<AbstractWidget>`; documented as the preferred way to add widgets.
- `net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING` → `onClientStopping(Minecraft client)`

No mixins are needed for the vertical slice.

## 2. MCAPI.TR API contract

- Docs: https://mcapi.tr/api-docs
- OpenAPI: https://mcapi.tr/openapi.json (OpenAPI `3.1.0`, `info.version` `1.0.0`, ~105 KB on 2026-12-06)
- Only server: `https://mcapi.tr/api/v1` ("Production API"). `api.mcapi.tr` is never used.
- Authentication: none. Responses are JSON.

### Endpoints used by the vertical slice

| Method | Path | Parameters used | Rate limit (OpenAPI `x-rate-limit`) | Notes |
|---|---|---|---|---|
| GET | `/servers` | `limit` (1–100, default 50), `page` (≥1), `sort` (`id`/`players`/`recent`) | 60 / 60 s / IP | Response `SavedServersResponse`: `data[]` + `meta{limit,hasNext,nextCursor,page,nextPage,as_of,sort}`. Do not combine `page` and `cursor`. No favicon in this response. |
| GET | `/status/{address}` | path only | 120 / 60 s / IP | `ServerStatus` or `CompactServerStatus`. **404 means "no usable Minecraft status"** (offline / DNS / timeout) and still carries a JSON body with `reason_code`. 503 may carry `LOOKUP_DEADLINE`. Cached 60 s server-side. |
| GET | `/history/{address}` | `period` (`24h`/`7d`/`30d`) | 30 / 60 s / IP | Read-only, never probes. **404 means "address is not in the saved catalog"** (no history), not offline. Points: `maxItems 169`; empty buckets are unknown, not offline. `observed_online_percentage` is an observation ratio, not uptime. |
| GET | `/icon/dynamic` | `server` (Java address, default port omitted) | 5000 / 60 s / IP (images) | Added 2026-12-09 for list icons. 200 always: the stored favicon as `image/png` (64×64, `X-MCAPI-Icon-Source: stored`, `live` or `last-good`), or MCAPI.TR's logo as `image/webp` with `X-MCAPI-Icon-Source: brand-default`/`brand-fallback` when there is none (Bedrock servers never have one). The mod treats the WebP logo as "no icon". |

Error body (`ErrorResponse`): `status`, `error`, `message`, `reason_code` (all optional).
Status codes: 400 invalid input, 404 see above, 429 rate limited (honor `Retry-After`), 500, 503 (honor `Retry-After`).

`reason_code` values (from the schema enum): `PRIVATE_TARGET`, `DNS_NO_RECORD`, `DNS_TIMEOUT`, `DNS_ERROR`,
`SRV_UNAVAILABLE`, `SRV_LOOKUP_ERROR`, `CONNECTION_REFUSED`, `CONNECTION_CLOSED`, `NETWORK_ERROR`,
`TIMEOUT`, `UDP_NO_RESPONSE`, `INVALID_RESPONSE`.

### Live sample check (2026-12-06, 2 requests from the browser)
`GET /servers?limit=3&sort=players` returned the documented shape plus a field `hostname` and headers
`x-ratelimit-limit: 60`, `x-ratelimit-remaining`, `x-ratelimit-reset`. `GET /history/{address}?period=24h`
returned `data.edition` (not in the OpenAPI schema), `bucket_seconds = 3600` and 25 points for 24h.
DTOs therefore ignore unknown fields and treat every documented field as optional.

### Client classification
The OpenAPI contract defines **no** header or parameter that marks requests as automated. The trends
description says "Automated checks do not count as user queries" without saying how. The mod therefore
sends no invented header, makes requests only on user actions in this slice, and records the gap in
`BACKEND_REQUIREMENTS.md`.

## 3. Architecture decisions

- Two Gradle projects: `common` (plain Java, compiled for Java 21 since §7 Phase 1, no Minecraft/Fabric imports) and `fabric` (Loom).
  `common` classes are copied into the Fabric jar (`jar { from project(':common').sourceSets.main.output }`).
- HTTP: `java.net.http.HttpClient`, redirects disabled (`Redirect.NEVER`), connect timeout 5 s, request
  timeout 10 s, body limit 1 MiB, bounded executor (4 threads, queue 32, rejection = error).
  GET retries: at most 2, only for I/O errors, timeouts and 503, exponential backoff with jitter, `Retry-After`
  honoured up to 30 s. 429 is never retried automatically; it blocks the client until `Retry-After`.
- Local budget: token bucket 30 requests/minute for all API calls (spec §20). Requests over budget fail fast
  with a "rate limited" state instead of waiting in an unbounded queue.
- Cache: bounded LRU (500 entries) with TTL, in-flight request de-duplication and stale-if-error.
  TTLs: status 60 s, discovery 5 min, history 5 min (spec §20; history is cached 60 s server-side, so 5 min
  only reduces load further).
- UI never calls HTTP directly: Screen → `ServerDataService` → cache → rate limiter → `McapiApiClient` → `HttpTransport`.
  Results are delivered to the client thread through `Minecraft#execute`; a generation counter drops callbacks
  from screens that were closed or re-initialised.
- Address validation: hostname / IPv4 / bracketed IPv6 with optional port. Loopback, private, link-local and
  unspecified IP literals and `localhost`, `*.local`, `*.lan`, `*.internal`, `*.home.arpa` names are not sent to
  the API. DNS-based private-address detection is **not** implemented yet; in this slice addresses only come
  from the API's own catalog.

## 4. Scope of the first vertical slice

Implemented: multiplayer screen button → Discover (numbered pages, 25 per page, sorted by players) →
server detail (`/status`) → 24 h history chart (`/history?period=24h`). English and Turkish translations.

Not implemented yet: Trending, Favorites, Compare, Diagnostics, Notifications, HUD, session tracking,
settings screen and config files, icons, join / add-to-list actions, de_de / es_es, CI/CD, release docs.
(Superseded by §6: several of these were added on 2026-12-07.)

## 5. Build environment limitation (2026-12-06)

The project owner did not allow downloads during this session. Consequences:
- `common` was built and tested offline with the cached Gradle 9.9.1, Gson 2.11.0 and JUnit 5.14.4
  (`gradlew -Pmcapi.commonOnly=true --offline build`).
- The `fabric` project (Loom 1.19.7, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3) could **not** be built,
  because none of those artifacts are on this machine. Its sources were type-checked with `javac` against the
  official 26.3 client jar, its libraries, and signature-only stand-ins for the four Fabric API types listed in
  §1 (copied from the 26.3 source). That check is not a substitute for a real Loom build.
- No release jar was produced and the game was not launched.

Verified results at the end of the session:
- `gradlew "-Pmcapi.commonOnly=true" --offline clean :common:build` → BUILD SUCCESSFUL, no compiler
  warnings, 128 tests in 13 classes, 0 failures, 0 errors, 0 skipped.
- Mutation checks: one deliberate logic change in `common` and one renamed translation key in `tr_tr.json` were each
  caught by the tests; both files were restored afterwards (the language file was hash-checked).
- Fabric `javac` type check (release 25, `-Xlint` defaults) → exit 0. A negative check (calling the pre-26.3
  `Minecraft#setScreen`) failed as expected, which shows the check really resolves against the 26.3 jar.

(§5 is superseded by §6: the Fabric module now builds.)

Still required before any release: allow the Loom / Fabric Loader / Fabric API / Minecraft asset downloads,
run `gradlew build`, launch the 26.3 client with `gradlew :fabric:runClient`, and test the three screens in game
(button placement, pagination, detail, chart, Turkish and English text, behaviour without network).

## 6. Live Server Browser (2026-12-07)

### Name
The owner decided that MCAPI.TR is the second name, not the first: the mod is called **Live Server Browser**
(mod id `liveserverbrowser`, jar `liveserverbrowser-<version>.jar`) and will be published as
"Live Server Browser - MCAPI.TR". The name describes what the mod does instead of trying to be a brand.
On 2026-12-09 the platform name became just **Live Server Browser**: Modrinth's content rules (5.2) allow only
the project's name in the title, and an earlier project of the owner was sent back for a suffix like this.
CurseForge asks the same. MCAPI.TR stays in the summary, the description and the in-game footer.
The Modrinth search API returned no project with that name or slug on 2026-12-07; CurseForge could not be
checked (Cloudflare challenge). Check both again right before publishing.

MCAPI.TR stays visible as the data source: the User-Agent is
`LiveServerBrowser/<version> (MCAPI.TR; Fabric; Minecraft/<mc>)`, every screen has a clickable footer
"Live data by MCAPI.TR · free server status API · mcapi.tr" (opens through Minecraft's link confirmation),
the overview has a short MCAPI.TR card, and server details have "Open on web" (`https://mcapi.tr/<address>`).
License: MIT, copyright Nexuby Software Services (owner's decision, 2026-12-07). The text is in `LICENSE`
and is packed into the jar as `LICENSE_liveserverbrowser`; `fabric.mod.json` says `"license": "MIT"`.
The source is public at https://github.com/Nexuby/mcapitr-mod.

### Build
`./gradlew build` (with network) builds `common` and `fabric` with Loom 1.19.7 + Gradle 9.9.1 and produces
`fabric/build/libs/liveserverbrowser-1.0.0.jar` (common classes, four language files, icon). Minecraft 26.3
method names used by the new screens were checked with `javap` against Loom's
`minecraft-client.jar` (for example `ConnectScreen.startConnecting`, `ServerList#add/save`,
`ConfirmLinkScreen.confirmLinkNow`, `SystemToast.addOrUpdate`, `EditBox#setHint`).

Verified on 2026-12-07: `./gradlew build` → BUILD SUCCESSFUL; 143 common tests, 0 failures, 0 skipped.

### In-game test (2026-12-07, `./gradlew :fabric:runClient`, Windows, offline dev account)
Tried by clicking through the dev client at GUI scale 3 (about 510×250 scaled pixels), in English and Turkish:
multiplayer button, overview (stats, top trends, favorites, opened this session), trending, discover, favorites,
server detail for Java and Bedrock (`geo.hivebedrock.network:19132`), 24h and 7d charts with hover, diagnostics,
favorite toggle (file written to `run/config/liveserverbrowser/favorites.json`), add to server list (entry shown in
the vanilla list), "Open on web" link confirmation (cancelled), private address refused before any request.
**Not tried:** joining a server (would connect a dev account to a third-party server), copy to clipboard result,
30d chart, favorites reorder/remove buttons, de_de/es_es, very small or very large windows, no network.

Bugs found and fixed in that session:
- Minecraft 26.3 uses SDL mouse numbering: left click is `InputConstants.MOUSE_BUTTON_LEFT` = 1, not 0. Every
  custom click handler (overview links, list rows, favorites, footer link) ignored clicks.
- The multiplayer-screen button did not react; it is now inserted first in the screen's widget list.
- Server detail: the info lines left no room, so the chart was silently skipped. Wide screens now use two columns
  (info left, history right) and long lines wrap.
- Long tooltips ran past both screen edges; tooltips are wrapped at 220 px.
- Cut text now ends with "…" (a cut address looked like a real port, e.g. `…serverpit.com:19`).
- Trend rows: "Interest" was cut off; it now follows the player count and uses the language's percent format.
- Padded version names from servers are collapsed to single spaces (`DtoMapper.cleanText`).
Known: on narrow layouts the history title cuts the time zone name ("Player history (local time, E…").

### Screens
All screens share a tab bar (Overview / Discover / Trending / Favorites / Compare, plus Settings) and the MCAPI.TR footer.

| Screen | API | Notes |
|---|---|---|
| Overview | `/stats`, `/trends` (first page) | Address box with Java/Bedrock toggle (port 19132 is always Bedrock; Bedrock without a port uses 19132). Private/local addresses are refused before any request. Platform totals, top 5 trends, favorites and servers opened in this session. |
| Discover | `/servers?sort=players` | Unchanged behaviour, now on the shared paged list. |
| Trending | `/trends?limit=25&page=` | API order and score are shown as given. `daily_growth` is labelled "Interest" (query interest, not players); `uptime_percentage` is shown as the online ratio of observations, never as uptime. |
| Favorites | local only | `config/liveserverbrowser/favorites.json`, schema 2 (1 + `notify`), at most 100, atomic writes on a single background thread; a corrupt or newer-schema file is renamed to `.corrupt-<epoch>` and the list starts empty. Reorder and remove. |
| Server detail | `/status`, `/history` | Join (Java only, `ConnectScreen`), add to the vanilla server list (duplicates detected with default-port normalisation), favorite, copy address, diagnose, open on web, refresh, 24h/7d/30d history. |
| Diagnostics | `/diagnostics/{address}?edition=` | Runs only when the player presses the button; local limit 4/minute (API: 6/minute). Step and code texts are the site's own `lib/insightsCopy.js` texts in all four languages, with the scope note that the check runs from MCAPI.TR's probe location only. |

Languages: `en_us`, `tr_tr`, `de_de`, `es_es` (290 keys each since the second part; `TranslationParityTest` checks every used key and
equal key sets). Cache TTLs added: trends 5 min, stats 10 min, diagnostics 60 s.

### Second part (2026-12-07)

| Feature | Where | Notes |
|---|---|---|
| Settings | `config/ModSettings`, `config/SettingsRepository`, `screen/SettingsScreen` | `config/liveserverbrowser/config.json`, schema 1. Missing keys use defaults, numbers are clamped (interval 120–900 s, HUD scale 50–150 %, opacity 0–100 %), unknown enum values fall back; invalid JSON or a newer schema is renamed to `.corrupt-<epoch>`. Sections: General (buttons, clear cache, reset, key and fixed network limits), Notifications, HUD, Privacy (play history), About. The folder stays `config/liveserverbrowser/` (the spec's `config/mcapitr/` predates the rename). |
| Key binding | `bootstrap/McapiClientMod` | `key.liveserverbrowser.open`, own category, **unbound by default** to avoid clashes. Opened in a world, the root screen is the game; Join is disabled there (tooltip) because vanilla's connect flow expects the player to leave first. |
| Disconnect diagnosis | `integration/DisconnectScreenIntegration`, `mixin/ConnectScreenMixin`, `integration/LastServer` | The only mixin: `@Inject(HEAD)` into static `ConnectScreen.startConnecting`, read-only, to remember the address (Fabric has no event for a failed connection attempt and `getCurrentServer()` is null on the disconnect screen). LAN and Realms entries are not kept. The button only opens the diagnostics screen; the check runs when the player presses Run. Private addresses get no button. |
| Notifications | `domain/service/StatusChangeDetector`, `integration/NotificationPoller`, favorites schema 2 (`notify`) | Off by default; per-favorite flag, at most 10. Every interval (min 120 s) one round of `/status` calls through the shared 60 s cache; a new round starts only after the previous finished. First answer is a baseline; stale-if-error, STALE and UNKNOWN answers are ignored; 10-minute cooldown per server. Offline confirmation is MCAPI.TR's (3 probes). Uses single `/status` calls, not `/status/bulk`: the transport is GET-only and 10 calls per 2 minutes is 5/min of the 30/min budget. A player-count threshold is **not** implemented. |
| HUD | `hud/ServerHud` (Fabric `HudElementRegistry.addLast`) | Off by default. Address (follows vanilla's *hide server address*), tab-list player count, own latency from `PlayerInfo`, session time. No API requests. Hidden in singleplayer and with F3 open. Position, scale, background opacity, per-line toggles. |
| Play history | `domain/repository/SessionHistoryRepository`, `integration/PlaySessionTracker` | Off by default; `sessions.json`, last 50 sessions, totals for 100 servers, sessions under 5 s dropped. Only address + times; no name/UUID. Clear button with confirmation. |
| Compare | `domain/service/CompareSet` (in memory, 2–5), `screen/CompareScreen` (5th tab) | `/status` + `/history?period=24h` per server through the cache. Missing values show "-". Chart: average players, five fixed colours matching the header swatches, gaps where buckets are missing. Header click opens the server, "x" removes it. |
| Server icons | `domain/model/ServerIcon`, `rendering/IconTextures` | `favicon` from `/status` (no extra request). Checked before Minecraft sees it: PNG data URL, ≤ 64 KB text, PNG signature, IHDR size ≤ 128×128. Decoded by `NativeImage` on the render thread (64×64), at most 32 textures, LRU release; a broken image is not retried. Since 2026-12-09 also in lists; see "Server icons in lists" below. |
| CI | `.github/workflows/ci.yml`, `release.yml` | Wrapper validation, Temurin 25, Gradle cache, `./gradlew build`, JAR artifact. Release: tag `v*` or manual, SHA256SUMS, **draft** GitHub release; no Modrinth/CurseForge upload. |
| Docs | `CHANGELOG.md`, `docs/RELEASE.md`, `docs/PROJECT_DESCRIPTION.md` | |

### Still not done

- Player-count threshold notifications; `/status/bulk` (needs POST in the transport).
- Mod Menu integration (settings are reachable from every tab instead).
- Icon disk cache (list icons, added 2026-12-09, are kept in memory only).
- Docs from the spec not written: ARCHITECTURE, API_INTEGRATION, PERFORMANCE, TESTING, COMPATIBILITY,
  BACKEND_REQUIREMENTS (much of it is in this file).
- The untested items listed above, and the in-game checks listed as not tried below.

### Second part: in-game test (2026-12-07, dev client, Turkish)

`./gradlew build`: 162 tests, 0 failures.

Tried and working: the Compare tab and Settings button on every tab; all five settings sections (toggles save to
`config.json` at once); the Notify toggle on Favorites (row shows "bildirim açık", `favorites.json` gets
`"notify": true`); the server icon on the server page; Compare with a Java and a Bedrock server (table and two
coloured lines, gaps visible); the disconnect-screen button after a direct connect to a non-existent
`*.mcapi.tr` name, then Run on the diagnostics screen (DNS warning, SRV/connection skipped); the key binding (set
to B in the dev `options.txt`) opens the browser inside a singleplayer world, Join is disabled there with the
tooltip, Escape returns to the game. Fixed after the test: the label column of Compare was too narrow, and long
"remove from comparison" button texts were shortened.

Not tried: a notification toast (needs a watched server to change state), the HUD and play history (both need a
multiplayer server and the dev account was not connected to third-party servers), the Compare label fix on
screen, de_de/es_es for the new texts, the Controls screen entry of the key binding, other window sizes.

## 7. Multi-version support (started 2026-12-07)

Goal (owner's decision, 2026-12-07): Minecraft **1.21.6 to 26.3**, one JAR per API range. 1.21.4–1.21.5 were
dropped from the plan: they use the older GUI renderer (PoseStack, RenderType blits, `renderTooltip`, the old
Fabric HUD callback) and would have cost about a third of the work for two more JARs.

Planned JARs: 1.21.6–1.21.8, 1.21.9–1.21.10, 1.21.11 (Java 21, obfuscated, Mojang mappings) and 26.1–26.1.2, 26.2,
26.3 (Java 25, unobfuscated). Built from one source tree with Stonecutter 0.10.1.

### API differences inside the range (measured 2026-12-07)

Read from Mojang's `client_mappings` for 1.21.x, `javap` on the 26.x client jars and the class lists of the
Fabric API jars, not from memory.

| Area | 1.21.6–8 | 1.21.9–10 | 1.21.11 | 26.1 | 26.2 | 26.3 |
|---|---|---|---|---|---|---|
| Draw class / screen render method | `GuiGraphics.render` | same | same | `GuiGraphicsExtractor.extractRenderState` | same | same |
| Text / line / outline | `drawString`, `drawCenteredString`, `hLine`, `renderOutline` | same, `submitOutline` | same, `renderOutline` | `text`, `centeredText`, `horizontalLine`, `outline` | same | same |
| Mouse / key events | `(x, y, button)` | `MouseButtonEvent` / `KeyEvent` | same | same | same | same |
| Key mapping category | String | `KeyMapping.Category` | same | same | same | same |
| Resource id class | `ResourceLocation` | same | `Identifier` | same | same | same |
| Open screen | `Minecraft.screen` | same | same | same | `Gui.screen()` | same |
| Fabric key API | `KeyBindingHelper` | same | same | `KeyMappingHelper` | same | same |
| Fabric `Screens` widget list | `getButtons` | same | same | `getWidgets` | same | same |
| Input numbering | GLFW | same | same | same | same | SDL (left button 1, Escape 41) |

The same in the whole range: `Matrix3x2fStack` pose, `blit(RenderPipeline, …)`, `setTooltipForNextFrame`,
`HudElementRegistry`, `DynamicTexture(Supplier, NativeImage)`, `ConnectScreen.startConnecting` (the mixin target).
26.3 moved `RenderPipeline` to `com.mojang.renderpearl.api.pipeline`; the mod only uses `RenderPipelines`, so it is
not affected.

### Phase 1 (done 2026-12-07, still 26.3 only)

- `common` targets Java 21 (`options.release = 21`); the fabric module reads `java_version` from
  `gradle.properties` (25 for now). The Java 22 unnamed pattern `_` was removed from the screens.
- Version-specific calls live in `fabric/.../compat/` and `screen/BrandedScreen`:
  - `Ui` wraps the draw class; screens, widgets, the HUD and `IconTextures` draw through it.
  - `BrandedScreen` overrides the render method and the mouse/key events (final) and forwards them to `draw`,
    `onClick(x, y, button, doubleClick)` and `onKey(key)`.
  - `Compat`: mod id, open/set screen, toast, left-button and Enter checks, key mapping and HUD registration.
- Checked: `./gradlew build` (162 tests), and in the dev client: overview, address lookup with Enter, server page
  with icon and chart tooltip, trend link click, favorites select and double-click, compare tab, footer link
  confirmation, settings with the key hint. No mod errors in the log.
- Spike in a separate scratch project: Stonecutter 0.10.1 with Gradle 9.9.1, `net.fabricmc.fabric-loom` (26.3) and
  `net.fabricmc.fabric-loom-remap` 1.19.7 with `officialMojangMappings()` (1.21.11) chosen per version in one
  build script; both JARs built, the 1.21.11 class file is Java 21 (major 65) and uses intermediary names. The
  loom-back-compat plugin was not needed.

### Phase 2 (done 2026-12-07): Stonecutter, 26.1 and 26.2

- `settings.gradle` applies Stonecutter 0.10.1 and creates the tree on `:fabric` (`create('fabric')`; passing the
  project descriptor put the tree on the root project instead). Nodes `:fabric:26.1`, `:fabric:26.2`,
  `:fabric:26.3`; `vcsVersion` and the active version are 26.3, so the checked-in source is the 26.3 state.
- `fabric/stonecutter.gradle` puts both Loom plugins on the classpath; `fabric/build.gradle` (run once per node)
  applies `fabric-loom` for 26.x and `fabric-loom-remap` + Mojang mappings below 26. Per-node values in
  `fabric/versions/<v>/gradle.properties`: `minecraft_version`, `minecraft_dependency` (written into
  `fabric.mod.json`), `fabric_api_version`, `java_version` (also the mixin `compatibilityLevel`).
- JARs: `fabric/versions/<v>/build/libs/liveserverbrowser-<mod>+<v>.jar`. The mod version string now carries the
  Minecraft range (`1.0.0+26.1`), and so does the User-Agent.
- Differences found by compiling: 26.1 has the open screen and `setScreen` on `Minecraft` and
  `Minecraft.getToastManager()`; 26.2 moved them to `Gui` (`screen()`, `setScreen`, `toastManager()`). Handled
  with `//? if >=26.2` in `Compat`; nothing else needed a change.
- The 26.1 JAR is built against 26.1 and also compiled against 26.1.1 and 26.1.2, locally and in the CI job
  `patch-versions` (since Phase 3 with `-Ppatch_node=26.1 -Ppatch_minecraft=… -Ppatch_fabric_api=…`; a plain
  `-Pminecraft_version` changes every node).
- CI and release collect `fabric/versions/*/build/libs/*.jar` into `dist/`.
- `-Pmcapi.commonOnly=true` still skips Minecraft, but Gradle now needs the Stonecutter plugin (cached after the
  first online build).
- In-game (dev client, English, fresh run folders): 26.1: multiplayer button, overview, trend link, Bedrock server
  page, copy address toast (the 26.1 toast path), Enter lookup, Java server page with icon and chart. 26.2:
  multiplayer button, overview, Favorites tab. 26.3: multiplayer button with tooltip. No mod errors in the logs.
- Not explained: in the first run of 26.1 and of 26.2 the multiplayer "Server Browser" button was drawn but took
  no hover or clicks. It did not happen again in five later runs (26.1 twice, one of them with an empty run folder;
  26.2 three times, one with the options reset, one without any debug code); a debug log of that screen showed the
  button first in the click order. If players report it, look at the order of `Screen.children()` after other
  mods add widgets.

### Phase 3 (done 2026-12-08): 1.21.9–1.21.10 and 1.21.11

- New nodes `:fabric:1.21.9` (built against 1.21.9, `minecraft_dependency` `>=1.21.9 <1.21.11`, Fabric API
  0.134.1+1.21.9) and `:fabric:1.21.11` (`~1.21.11`, Fabric API 0.141.7+1.21.11), both `java_version=21`. They use
  `fabric-loom-remap` with Mojang mappings; the JARs have Java 21 class files (major 65), intermediary names, and
  the mixin target remapped in place (`method_36877`), so no refmap is needed.
- Code changes, all inside `compat/` and `BrandedScreen`: `//? if >=26.1` for the draw class and the render
  method, text/line method names, the Fabric key API and `Screens.getButtons`/`getWidgets` (new
  `Compat.addWidgetFirst`); `//? elif >=1.21.11` for `renderOutline` vs `submitOutline`. `Identifier` is renamed to
  `ResourceLocation` below 1.21.11 by a Stonecutter string replacement in `fabric/build.gradle`.
- The `patch_node`/`patch_minecraft`/`patch_fabric_api` properties limit a patch-version build to one node; CI
  compiles `1.21.9` against 1.21.10 (Fabric API 0.138.4+1.21.10). Done locally too.
- Checked: `./gradlew build` (5 JARs, 162 tests). In-game (dev client, English, window 522 px wide so GUI scale 1):
  - 1.21.11: multiplayer button with tooltip, overview, Enter lookup, server page with icon and chart tooltip,
    copy address and favorite toasts, Favorites tab with double-click, Compare tab, Settings (key hint), footer
    link confirmation.
  - 1.21.9: multiplayer button, overview (outlined box), Enter lookup, server page with icon and chart, copy
    address toast, diagnostics run.
  - No mod errors in either log. Not tried on 1.21.x: HUD, notifications, joining a server, the disconnect-screen
    button.

### Phase 4 (done 2026-12-08): 1.21.6–1.21.8

- New node `:fabric:1.21.6` (`minecraft_dependency` `>=1.21.6 <1.21.9`, Fabric API 0.128.2+1.21.6, Java 21). For
  the mod's calls 1.21.6 and 1.21.8 have the same API (compared in the mappings), so one JAR covers the three.
- Code changes: `//? if >=1.21.9` in `BrandedScreen` for the old input methods `mouseClicked(x, y, button)` and
  `keyPressed(key, scanCode, modifiers)`. These versions do not report double clicks, so `BrandedScreen` detects them
  like 1.21.9's `MouseHandler` (same button within 250 ms, `DOUBLE_CLICK_THRESHOLD_MS` read from the 1.21.9 jar).
  `Compat.registerKey` passes the category as the string `key.category.liveserverbrowser.main`, the same
  translation key `KeyMapping.Category` produces later, so no new text. `Ui.outline` is `renderOutline` again
  below 1.21.9.
- Compiled against 1.21.7 (Fabric API 0.129.0+1.21.7) and 1.21.8 (0.136.1+1.21.8) locally; both added to the CI
  job `patch-versions`.
- Checked: `./gradlew build` (6 JARs, 162 tests). In-game on 1.21.6 (dev client, English): multiplayer button
  with tooltip, overview, Enter lookup, server page with icon and chart, favorite toast, Compare button, Favorites
  tab double-click opens the server, Settings, and the key in Options > Controls > Key Binds under "Live Server
  Browser". No mod errors in the log. 1.21.7 and 1.21.8 were only compiled, not started.

### Phase 5 (done 2026-12-08): CI and release

- `patch-versions` compiles 1.21.6 against 1.21.7 and 1.21.8, 1.21.9 against 1.21.10 and 26.1 against 26.1.1 and
  26.1.2. The release workflow fails if the number of JARs differs from the number of `fabric/versions/` folders.
- Actions moved off Node 20 (GitHub's deprecation warning): `actions/setup-java@v6`, `actions/upload-artifact@v7`,
  `gradle/actions/*@v5`. Not `gradle/actions@v6`: its caching part is a separate proprietary component, and
  upgrading means accepting Gradle's Terms of Use. That is the owner's decision; v5 has the same Node 24 runtime.
- `docs/RELEASE.md` lists the six JARs and says which versions are only compiled, not started.


### Phase 6 (2026-12-08): Lunar Client and a real server

Tried in Lunar Client v2.23.32 (Fabric, Turkish, the owner's online account), with the built JARs copied into
Lunar's profile mods folders, against a temporary vanilla server on the owner's backup server (reached only over
Tailscale, whitelist with the owner's account, stopped after the test). Lunar loaded the mod next to its own
Sodium, Iris, Lithium, More Culling and Mod Menu; no mod errors in either log.

- **26.3** (`+26.3` JAR, server 26.3): multiplayer button, overview with live data, settings (HUD and play history
  switched on, saved to `config.json`); a Tailscale address (100.64.0.0/10) typed into the search is refused
  before any request ("Yerel ve özel ağ adresleri MCAPI.TR'ye gönderilmez"); join by direct connect; HUD in game
  (address, players 1, ping updates from 0 to 14 ms, session time, top left); disconnect from the menu; play
  history shows the session (`sessions.json`: address and times only; the earlier whitelist rejection was not
  recorded).
- **1.21.11** (`+1.21.11` JAR, server 1.21.11): multiplayer button, join by direct connect, HUD in game, second
  session added to the history. Stopping the server while connected shows the vanilla "connection lost" screen
  **without** the diagnose button, as designed (`DisconnectScreenIntegration` adds none for private addresses). A
  direct connect to `example.com` (public, nothing on 25565) timed out and showed "Tanıla (MCAPI.TR)"; its
  diagnostics run gave DNS OK, no SRV, connection unanswered, "no definite result".

Not tried in Lunar: 1.21.6–1.21.10 and 26.1–26.2 (no matching Lunar profile was set up), a notification toast,
de_de/es_es. Lunar note: its recording bar sits in the top right corner over the mod's Settings button while a
recording runs (a stray click started one; it ended when the game was closed and no video file was found).

### Phase 6, continued (2026-12-08/09): notifications, languages, the other versions

- **Notifications** (26.3, one watched favorite, 2 minute interval): both toasts were seen and captured,
  "<test server> went offline" and "<test server> is online". The mod polled every ~2 minutes (seen as HTTPS
  connections to mcapi.tr). Delays come from MCAPI, not the mod: after a stop MCAPI answered `online` for ~2 minutes,
  then `stale`, then `404 offline` (~2.5 minutes in all). After the server had been down for a while, MCAPI kept the
  offline answer cached for up to 16 minutes (`cache_expires_at` grows after repeated failures), so the "is online"
  toast came ~15 minutes after the server started. The 10 minute per-server cooldown also silently swallows a
  change that follows a toast too soon; turning notifications off and on clears it.
- **Languages:** en_us, tr_tr, de_de and es_es screens rendered without overflow at GUI scale 2 (1920×1080).
- **Other versions in Lunar** (the profile's own Fabric, fabric-api from the Gradle cache): 1.21.6 and 1.21.8
  (`+1.21.6` JAR), 1.21.10 (`+1.21.9` JAR) and 26.2 (`+26.2` JAR) loaded the mod; multiplayer button, overview,
  Discover, server detail with chart and settings worked. HUD and joining were not tried on these. **26.1 was not
  tried:** Lunar's launcher stalled twice downloading its own 26.1 modpack (`lunar-modpack-fabric-26.1.mrpack`),
  before the game started. The only exception in the 1.21.10 log is vanilla's debug profile JSON
  (`Unknown element name:inOverlay`), not the mod.
- **GUI scale and window size** (1.21.10): GUI scale 4 at 1920×1080 and an 854×480 window: overview, server detail,
  settings and compare fit; the chart title is shortened with "…". Lunar's own version text and logo overlap the
  bottom footer line on every screen.
- **Lunar notes:** the first click after Lunar or another window takes focus is sometimes swallowed (a second
  click works). Lunar now offers 26.4, which this mod does not support.
- **Settings button moved to the top left (2026-12-09):** on every tab page it was in the top right corner, where
  vanilla toasts appear (a notification covered it) and where Lunar draws its recording bar (a click meant for
  Settings started a recording). `TabbedScreen` now places it at x = 4. Checked in Lunar 1.21.10 in a small window
  at GUI scale 4: it does not touch the centred title and opens Settings. The Server Browser button on the vanilla
  multiplayer screen is still in the top right corner.
- **Server icons in lists (2026-12-09):** the owner found the lists too plain. Discover, Trending and Favorites rows
  now start with a 20 px server icon, the Overview quick lists and the Compare column headers with a 9 px one, and
  the server page always has its icon square. A server without an icon, a Bedrock server and an icon that is still
  loading show vanilla's `textures/misc/unknown_server.png` (present in all six Minecraft versions' client JARs).
  - `/servers` and `/trends` carry no favicon (`/trends` has a `favicon` field, but it is the stored hash and was
    `null` for every server checked), so each icon is one `GET /icon/dynamic?server=` request (`ServerIconService`).
  - It asks only for rows that are drawn, once per address. A found icon is kept 1 hour, "no icon" 15 minutes, a
    failure 1 minute (a 429 or the local budget: until it allows again). At most 300 addresses in memory. An icon
    that came with `/status` (server page) is remembered and costs no request. Bedrock is never asked.
  - Separate transport (2 at a time, no retries, 64 KiB body limit) and its own budget of 120 per minute, so a page
    of 25 icons neither waits behind nor uses up the 30-per-minute budget of the player's own requests. The API's
    image limit is 5000 per minute.
  - `IconTextures` keeps up to 128 textures (was 32): a list at GUI scale 1 shows about 40 rows, and with 32 the
    LRU would have re-uploaded textures every frame.

## 8. NeoForge and Forge (2026-12-09)

The owner asked for NeoForge and Forge builds next to Fabric. Paths in §6 and §7 that start with `fabric/` are now
under `mod/` (`fabric/versions/<v>` → `mod/versions/<v>-fabric`).

### Layout
- One Stonecutter tree `mod` with 18 nodes: `<mc>-<loader>` for the six Minecraft ranges × `fabric`, `neoforge`,
  `forge`. `vcsVersion` is `26.3-fabric`; Fabric is always configured, also with `-Pmcapi.loaders=forge`.
  `sc.constants` makes `fabric`, `neoforge` and `forge` usable in conditions (`//? if >=1.21.9 && neoforge {`).
- `mod/build.gradle` is shared and applies `mod/<loader>.gradle`: Loom 1.19.7, ModDevGradle 2.0.150,
  ForgeGradle 7.0.41. Every build leaves out the other loaders' entrypoints and metadata (`loaderFiles`).
- Per-node values are in `mod/versions/<mc>-<loader>/gradle.properties`:

| Minecraft range | NeoForge | Forge |
|---|---|---|
| 1.21.6–1.21.8 | 21.6.20-beta | 1.21.6-56.0.9 |
| 1.21.9–1.21.10 | 21.9.16-beta | 1.21.9-59.0.5 |
| 1.21.11 | 21.11.48 | 1.21.11-61.2.5 |
| 26.1.x | 26.1.0.19-beta | 26.1-62.0.9 |
| 26.2 | 26.2.0.95 | 26.2-65.1.7 |
| 26.3 | 26.3.0.119 | 26.3-66.1.11 |

  Each is the oldest build of that range the JAR is compiled against, so newer loader builds of the range are
  allowed (`loader_range`). CI also compiles against the newest NeoForge and Forge of every other version in a
  range (`patch-versions` in `ci.yml`).
- `ClientCore` holds everything that does not depend on the loader; `FabricClientMod`, `NeoForgeClientMod` and
  `ForgeClientMod` only connect it to the loader's events. The User-Agent names the loader
  (`LiveServerBrowser/<version> (MCAPI.TR; NeoForge; Minecraft/<mc>)`).
- JAR names carry the loader: `liveserverbrowser-<loader>-<version>+<mc>.jar` (1.0.0 had no loader in the name).

### API differences (read from each loader's sources, 2026-12-09)

| Need | NeoForge | Forge 1.21.6 | Forge 1.21.9+ | Forge 26.1+ |
|---|---|---|---|---|
| Key mapping | `RegisterKeyMappingsEvent` on the mod bus; from 1.21.9 also `registerCategory` | `RegisterKeyMappingsEvent.getBus(modBusGroup)` | `RegisterKeyMappingsEvent.BUS` | same |
| HUD | `RegisterGuiLayersEvent.registerAboveAll` | none: mixin `ForgeGuiMixin` on `Gui.render` (TAIL) | `AddGuiOverlayLayersEvent` | same (`ForgeLayer.extract`) |
| Screen button | `ScreenEvent.Init.Post` | `ScreenEvent.Init.Post.BUS` | same | same |
| Mod version | `ModList.get()` | `ModList.get()` | `ModList.get()` | static `ModList.getModContainerById` |

- NeoForge deprecates `KeyMapping.Category.register` (it registers the category itself), so on NeoForge
  `Compat.KEY_CATEGORY` is a plain `new KeyMapping.Category(id)`.
- The button is moved to the front of `screen.children()` (`ClientCore.moveFirst`) so it gets the click before the
  vanilla server list, as on Fabric.
- Mixins: NeoForge ships Fabric's sponge-mixin; Forge ships SpongePowered Mixin 0.8.7, whose highest
  `compatibilityLevel` is `JAVA_21`. The Forge 1.21.x builds say `JAVA_21`; the Java 25 Forge builds leave the level
  out, as Forge's own example does. Without the level, Mixin 0.8.7 refused the Java 21 `ForgeGuiMixin` class
  (class version 65 > JAVA_16's 60) in the Forge 1.21.6 dev client. Forge reads the mixin config from the JAR
  manifest (`MixinConfigs`).
- Forge loads no mod assets (language files, textures) without `pack.mcmeta`; the 26.3 dev client logged
  "Missing metadata in pack mod:liveserverbrowser" and left the mod out of the resource reload. A Forge-only
  `pack.mcmeta` gets the pack formats of the range from `pack_formats` in the node's properties (read from each
  client JAR's `version.json`). NeoForge and Fabric do not need it.
- `neoforge.mods.toml` has both `logoFile` and `iconFile` (same image). FancyModLoader 9.0.2–12.0.17 reads only
  `logoFile`; from NeoForge 26.2 a mod with `logoFile` but neither `iconFile` nor `bannerFile` gets a warning screen
  at start (`LogoFileWarningsHandler`). The 26.3 dev client showed it until `iconFile` was added.

### Forge development client
ForgeGradle 7 starts the dev client with each classpath folder as its own mod file, so `mods.toml`, the classes and
the assets must be in one folder. On Forge the `main` resources are built into the `client` source set (main stays
empty), `net.minecraftforge.gradle.merge-source-sets=true` merges client's classes and resources into
`build/sourceSets/client`, and the run is `runClientClient` (ForgeGradle makes one run task per source set; plain
`runClient` uses `main`). Example: `./gradlew -Pmcapi.loaders=forge :mod:26.3-forge:runClientClient`.

### Tested (2026-12-09, Windows, dev clients)
- `./gradlew build`: all 18 JARs; each holds only its own loader's entrypoint and metadata.
- NeoForge 26.3 and 1.21.6, Forge 26.3 and 1.21.6 dev clients started to the title screen without errors: the mod
  was found, its resources were part of the reload (`mod:liveserverbrowser` / `mod/liveserverbrowser`), the key
  `key.liveserverbrowser.open` was written to `options.txt`. On Forge 1.21.6 the mixin config was applied and
  `ForgeGuiMixin` was mixed into `Gui` (after the `JAVA_21` fix).
- Clicked by hand (1600×900 window), in English:
  - **NeoForge 26.3:** no warning screen; Server Browser button; Overview with live data; server page with the
    history chart and its tooltip; Settings (HUD tab, HUD turned on); direct connection to a local vanilla 26.3
    server (offline mode) with the HUD showing address, players, ping and session time; Join on a public server
    ended on "Invalid session" (the dev client has no account) and the disconnect screen offered
    "Diagnose (MCAPI.TR)", whose check ran (DNS, SRV, TCP, protocol passed).
  - **Forge 26.3:** title screen ("3 mods loaded"); Mods list with icon, `1.1.0+26.3` and MIT; Server Browser
    button; Overview; HUD turned on; HUD in game on a local Forge 26.3 server; disconnect screen button after Join
    on a public server.
  - **Forge 1.21.6:** Server Browser button; Overview; server page with chart and tooltip; HUD turned on; HUD in
    game on a local Forge 1.21.6 server (drawn through `ForgeGuiMixin`).
- A Forge 26.3 dev client joining a **vanilla** server crashed in `Level.guardEntityTick` with "Cannot get config
  value before config is loaded" (Forge's own config, which the vanilla server does not send; no mod frame in the
  stack; Forge throws this only in the development environment). On a Forge server it did not happen.
- Local servers bound only to 127.0.0.1; the Forge dev servers came from a temporary `runs { register('server') }`
  block that was removed again.
- **Not tested:** notifications, adding to the server list, Compare and play history on NeoForge and
  Forge; NeoForge 1.21.6 beyond the title screen; the middle versions (1.21.9, 1.21.11, 26.1, 26.2) of NeoForge and
  Forge were only compiled.
- Seen on NeoForge 26.3 (shared screen code, so probably on every loader), not fixed in 1.1.0: with a 1280×720 window and GUI scale 3 the server page leaves out the
  history chart (less than 36 px of height); the grey hint text in Settings is hard to read on light backgrounds;
  after resizing the window while the browser was open, the Server Browser button on the multiplayer screen kept
  its old x position until the screen was opened again.
