# Modrinth publishing information

This file is the publishing reference for LILO. It holds the exact project
metadata, the description text to paste, the version entry, and the checks to
run before submitting.

Modrinth rules and required disclosures change over time. Re-read the current
[Modrinth Content Rules](https://modrinth.com/legal/rules) immediately before
submission, and answer every disclosure question shown in the submission form
at that time, truthfully and in full. Do not rely on values recorded here for
any disclosure question.

## Project metadata

| Field | Value |
|---|---|
| Title | LILO |
| Project type | Plugin |
| Summary | Publishes live Paper player locations and activity events to an administrator-configured receiving service. |
| License | MIT |
| Client environment | Unsupported |
| Server environment | Required |
| Loader | Paper |
| Game version | Minecraft 26.2 and 26.3 |
| Java version | 25 |
| Source | https://github.com/tdbgo/lilo-minecraft-plugin |
| Issues | https://github.com/tdbgo/lilo-minecraft-plugin/issues |

Use `LILO by PLAYCITY BLOCK` only where a byline is needed. Do not add filler
to the project title.

Do not upload an icon, gallery image, screenshot, badge, or banner. Include the source, issue tracker, and official bStats dashboard in the appropriate fields.

## Dependencies

- Paper 26.2 or 26.3 is the required server platform.
- No separate plugin dependency is required.
- No dependency is downloaded at runtime.
- Gson 2.14.0 is bundled and relocated to `com.playcity.lilo.lib.gson` inside
  the LILO JAR. Users must not install it separately.
- No client mod is required.

## Project description

LILO publishes live Minecraft player locations and activity events from a Paper
server to a receiving service selected by the server operator. It is intended
for maps, activity displays, and other operator-managed integrations.

LILO only produces and delivers the data. It does not store it, display it, or
control who can read it. The server operator chooses the destination URL, runs
the service behind it, and decides how the data is stored, secured, and
retained.

Install the plugin on a Paper 26.2 or 26.3 server running Java 25. Configure the
receiving service URL and a shared secret of at least 32 characters, restart
Paper, then use `/lilo status` and `/lilo test` to verify delivery. No client
mod is required and no other plugin is required.

### Features

- Periodic location publishing on a configurable tick interval. Before each
  flush LILO retains the newest pending location per player, which reduces
  duplicate pending work, and batch sizes are capped.
- Join events and offline notices, including reasons such as `disconnect`,
  `tracking_paused`, and `server_shutdown`.
- Permission-based tracking control, with a track permission, a bypass
  permission, additional exclude permissions, and game mode exclusions.
- World selection by legacy world name or canonical world key, with optional
  aliases for custom worlds.
- Optional payload fields for rotation, canonical world key, server name,
  dimension, game mode, health, and metadata.
- HTTP delivery off the main server thread. Retryable join and offline requests
  use exponential backoff with jitter, and a numeric `Retry-After` header is
  parsed up to 300 seconds while the scheduled delay stays capped by the
  configured maximum retry delay. Periodic location pushes are not retried. A
  circuit breaker limits requests to a failing endpoint.

### Commands and permissions

| Command | Permission |
|---|---|
| `/lilo reload`, `status`, `pause`, `resume`, `test` | `lilo.admin` (default: op) |
| `/lilopos` | `lilo.pos` (default: everyone) |

`lilo.track` (default: everyone) allows a player to be tracked.
`lilo.bypass` (default: nobody) excludes a player from tracking.

### Network and data disclosure

Location and session data go to the operator's configured receiver. LILO
bundles bStats Bukkit 3.2.1. Standard server, player-count and version metrics go to the official
[playcity-lilo project](https://bstats.org/plugin/bukkit/playcity-lilo/35855) (ID 35855), honoring `enabled: false` in the shared
`plugins/bStats/config.yml`. No custom charts or location payloads are sent to bStats.

Requests are sent to `{api.url}/players/push`,
`{api.url}/players/{uuid}/offline`, and `{api.url}/players/current`.

Requests can contain player UUIDs, usernames, worlds, coordinates, timestamps,
sequence numbers, activity events, and disconnect state. The server name is
included in the push and offline payload envelopes.

Further player fields are optional and controlled by the operator. Rotation and
game mode are enabled by default. Canonical world key, per-player server name,
dimension, health, and metadata such as food level, experience level, and
flying state are disabled by default. The receiving service controls storage
and retention.

Authentication uses the `X-Secret-Key` request header. The secret is not
included in the JSON body by default; a body copy exists only as an opt-in for
legacy receivers. Plain HTTP to a non-loopback host is rejected unless the
operator explicitly enables it. Tracking permissions and bypass permissions are
controlled by the server operator.

LILO stores its settings in `plugins/LILO/config.yml`. LILO also uses the shared bStats settings.

## Version 2.5.0

| Field | Value |
|---|---|
| Version number | 2.5.0 |
| Version title | LILO 2.5.0 |
| Release channel | Release |
| Loader | Paper |
| Game version | Minecraft 26.2 and 26.3 |
| Java version | 25 |
| Primary file | `lilo-plugin-2.5.0.jar` |
| Dependencies | Paper is the required loader and server platform. There is no separate plugin dependency and no Modrinth project dependency to declare. Gson and bStats are bundled and relocated inside the JAR. |

Version changelog:

- Adds Paper 26.3 support while retaining Paper 26.2 compatibility.
- Adds standard bStats integration and displays its startup status in `/lilo status`.

## Pre-publication checklist

- Re-read the current Modrinth Content Rules, then complete every disclosure
  question presented in the submission form at that time, truthfully and in
  full.
- Confirm the project type, client and server environments, loader, Minecraft
  version, Java version, license, source link, and issue link against the table
  above.
- Keep the network and data disclosure visible in the main description.
- Recheck every data field, network destination, authentication behavior, and
  dependency claim against the exact JAR being uploaded.
- Declare all required and automatically loaded dependencies in the version
  metadata.
- Confirm ownership and licensing for every uploaded file.
- Do not upload an icon, gallery image, screenshot, or badge.
- Upload only the verified plugin JAR as the version file, unless Modrinth
  rules require another designated file type.
- Recheck the version changelog and the SHA-256 of the final build.
- Verify that all public text is free of credentials, local paths, internal
  notes, and unsupported compatibility, performance, or security claims.
