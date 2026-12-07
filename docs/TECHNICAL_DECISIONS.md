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
| Gradle | `9.9.1` | Installed locally (`~/.gradle/wrapper/dists/gradle-9.9.1-bin`) | The example mod pins `9.8.2`. `9.9.1` was used because it was already on disk and the owner did not allow downloads. Loom 1.19.7 + Gradle 9.9.1 together are **not yet verified**. |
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

- Two Gradle projects: `common` (plain Java 25, no Minecraft/Fabric imports) and `fabric` (Loom).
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

Still required before any release: allow the Loom / Fabric Loader / Fabric API / Minecraft asset downloads,
run `gradlew build`, launch the 26.3 client with `gradlew :fabric:runClient`, and test the three screens in game
(button placement, pagination, detail, chart, Turkish and English text, behaviour without network).
