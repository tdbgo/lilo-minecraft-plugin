# LILO

LILO by PLAYCITY BLOCK · [한국어 문서](README.ko.md)

LILO is a server-side Paper plugin that publishes live player positions and
session events from a Minecraft server to an HTTP endpoint of your choice. On
a timer, LILO collects the position of every eligible player and sends it as
JSON to the receiving service you configure. It also sends an event when a
player joins and an offline notice when a player leaves or stops being
tracked.

LILO only produces and delivers the data. It does not store it, display it, or
control who can read it. The receiving service is yours: you pick the URL, you
run the server behind it, and you decide how the data is stored, secured, and
retained.

The plugin handles the mechanics that are tedious to get right on a live
server. Before each flush LILO retains the newest pending location per player,
which reduces duplicate pending work, and batch sizes are capped. HTTP work
runs off the main server thread. Retryable join and offline requests back off
exponentially, while periodic location pushes are not retried, and a circuit
breaker stops hammering an endpoint that is down. Authentication uses a shared secret sent in a request
header, and plain HTTP to a remote host is refused unless you explicitly opt
in.

Typical uses are live maps, activity dashboards, and session records. No
client mod is required, no other plugin is required, nothing is downloaded at
runtime, and LILO never opens a database connection.

## Requirements

| Item | Requirement |
|---|---|
| Server | Paper 26.2 or 26.3 |
| Java | 25 |
| Receiving service | An HTTP or HTTPS endpoint you operate that accepts the requests described in [Network behavior](#network-behavior) |
| Client mod | None |
| Other plugins | None |
| Shared secret | At least 32 characters |

LILO is built against `paper-api` 26.3 build 273 and declares `api-version: '26.2'`. It
is compiled for Java 25, and the build enforces a Java 25 toolchain. No other
platform or version is claimed.

## Installation

1. Build `lilo-plugin-2.5.0.jar` using the wrapper below. Published versions are listed on [GitHub Releases](https://github.com/tdbgo/lilo-minecraft-plugin/releases).
2. Stop the server.
3. Copy the JAR into the server's `plugins` directory.
4. Start the server. LILO creates `plugins/LILO/config.yml` on first start.
5. Configure the receiving service (next section), then reload or restart.

To build from source, run the wrapper from the repository root:

```powershell
.\mvnw.cmd clean package
```

```bash
./mvnw clean package
```

The build writes `target/lilo-plugin-2.5.0.jar`.

## Quick start

This takes about five minutes.

**1. Start once and let LILO create its config.**

After the first start, `plugins/LILO/config.yml` exists. LILO ships with a
placeholder secret, so it will log a configuration error and will not start
tracking yet. That is expected.

```
LILO configuration error: api secret is missing or still uses the placeholder value
LILO HTTP client was not started; fix config.yml and run /lilo reload
```

**2. Set the secret.**

Generate a secret of at least 32 characters. The recommended way is an
environment variable, which keeps the secret out of the config file:

```bash
export LILO_SECRET_KEY="your-32-character-or-longer-secret"
```

Set it in the environment of the server process **before the server starts**;
the process environment cannot change while the server runs. The variable name
comes from `api.secret-env` (default `LILO_SECRET_KEY`). If that variable is
set and non-empty, it wins over `api.secret-key` in the config file. Otherwise
LILO uses `api.secret-key`.

**3. Point LILO at your receiving service.**

```yaml
api:
  url: "https://maps.example.com/api/lilo"

server:
  name: "survival"

players:
  tracked-worlds:
    - world
    - world_nether
    - world_the_end
```

Use `https` for any host that is not loopback. Plain `http` to a remote host is
rejected unless you set `api.allow-insecure-http: true`.

**4. Apply and verify.**

```
/lilo reload
/lilo status
/lilo test
```

`/lilo status` should report a valid configuration and `ENABLED` tracking.
`/lilo test` sends a single `GET` to your endpoint and reports the HTTP status.

**5. Confirm data is arriving.**

Move a player, then check that your receiving service is getting `POST`
requests on `/players/push`. In game, `/lilopos` shows the player's own
position for a quick sanity check.

## Core use

Once configured, LILO runs on its own. Understanding what it sends and when
makes the configuration easier to tune.

**The tracking loop.** A repeating server task runs every
`tracking.update-interval` ticks (default `20`, which is one second). Each pass
walks the online players, drops the ones that are not eligible, and takes a
position snapshot of the rest. Snapshots are queued. Before each flush LILO
retains the newest pending location per player, then sends them in batches of
at most `tracking.batch-size` players.

**Who gets tracked.** A player is tracked only if all of the following hold:

- The player's world matches `players.tracked-worlds` (an empty list means all
  worlds).
- If `players.require-track-permission` is `true` (the default), the player has
  `players.track-permission` (default `lilo.track`, granted to everyone by
  default).
- The player does **not** have `players.bypass-permission` (default
  `lilo.bypass`, granted to nobody by default).
- The player has none of the permissions in `players.exclude-permissions`.
- The player's game mode is not in `players.hidden-gamemodes`.
- The player is online, is not invisible, and does not carry the `vanished`
  metadata key.

With the shipped defaults, every online player in a tracked world is tracked,
and you exclude an individual player by granting them `lilo.bypass`.

**Movement filtering.** By default `tracking.send-stationary` is `true`, so a
snapshot is sent every interval regardless of movement. Set it to `false` to
send only when a player has moved at least `tracking.min-movement` blocks from
their last acknowledged position. That reduces traffic for idle players.

**Events.** Beyond the periodic snapshots, LILO sends:

| Situation | What is sent |
|---|---|
| Player joins | A location with `event: "join"` |
| Player quits | An offline request with reason `disconnect` |
| Player stops being eligible | An offline request with reason `tracking_excluded` |
| `/lilo pause` | Offline requests with reason `tracking_paused` |
| Server shutdown | Offline requests with reason `server_shutdown` |
| `/lilo reload` disables tracking | Offline requests with reason `tracking_disabled` |
| `/lilo reload` changes the receiver | Offline requests with reason `receiver_changed`, sent to the previous receiver |

Changing worlds or teleporting more than 100 blocks forces a fresh position on
the next pass instead of relying on the movement filter.

## Commands and permissions

All `/lilo` subcommands require `lilo.admin`. Tab completion is available for
the subcommands.

| Command | Description | Permission |
|---|---|---|
| `/lilo` | Show the command list | `lilo.admin` |
| `/lilo reload` | Re-read `config.yml`, revalidate, and rebuild the HTTP client | `lilo.admin` |
| `/lilo status` | Show tracking state, configuration validity, world selectors, and HTTP diagnostics | `lilo.admin` |
| `/lilo pause` | Stop the tracking loop and send tracked players offline | `lilo.admin` |
| `/lilo resume` | Restart the tracking loop if the configuration is valid | `lilo.admin` |
| `/lilo test` | Send one request to the receiving service and report the result | `lilo.admin` |
| `/lilopos` | Show your own coordinates and world | `lilo.pos` |

| Permission | Default | Effect |
|---|---|---|
| `lilo.admin` | op | Use `/lilo` and all subcommands |
| `lilo.pos` | everyone | Use `/lilopos` |
| `lilo.track` | everyone | Allows the player to be tracked, when `players.require-track-permission` is `true` |
| `lilo.bypass` | nobody | Excludes the player from tracking |

`/lilo status` reports the API URL, server name, update interval, whether the
configuration is valid (with the specific errors if not), eligible and actively
tracked player counts, world selector and alias counts, HTTP queue depth,
sent/failed/dropped/skipped counters, circuit breaker state, and the last
response code and error message.

## Configuration

The configuration file is `plugins/LILO/config.yml`. Run `/lilo reload` after
editing it.

### api

| Key | Default | Meaning |
|---|---|---|
| `api.url` | `http://localhost:3000/api/lilo` | Base URL of your receiving service. Trailing slashes are stripped. |
| `api.secret-key` | `your-secret-key-here` | Shared secret used when no environment variable is set. The placeholder value is rejected. |
| `api.secret-env` | `LILO_SECRET_KEY` | Environment variable checked first for the secret. |
| `api.include-secret-in-body` | `false` | Also place the secret in the JSON body. For legacy receivers only; logs a warning when enabled. |
| `api.allow-insecure-http` | `false` | Allow plain HTTP to non-loopback hosts. |
| `api.timeout` | `5000` | Connect and read timeout in milliseconds. Clamped to 100–120000. |

The configuration is rejected, and no HTTP client is created, if the URL is not
a valid `http`/`https` URI with a host, if the secret is blank, still the
placeholder, or shorter than 32 characters, or if `server.name` is blank.

### tracking

| Key | Default | Meaning |
|---|---|---|
| `tracking.enabled` | `true` | Master switch for the tracking loop. |
| `tracking.update-interval` | `20` | Interval in ticks. 20 ticks is one second. Minimum 1. |
| `tracking.batch-size` | `100` | Maximum players per push request. Minimum 1. |
| `tracking.send-stationary` | `true` | Send updates even when the player has not moved. |
| `tracking.min-movement` | `1.0` | Distance in blocks required to send an update when `send-stationary` is `false`. |

### payload

| Key | Default | Meaning |
|---|---|---|
| `payload.position-decimals` | `2` | Rounding for X/Y/Z. Clamped to -1–6; `-1` disables rounding. |
| `payload.rotation-decimals` | `1` | Rounding for yaw/pitch. Clamped to -1–6; `-1` disables rounding. |
| `payload.include-rotation` | `true` | Add `yaw` and `pitch`. |
| `payload.include-dimension` | `false` | Add `dimension` (`overworld`, `nether`, or `end`). |
| `payload.include-gamemode` | `true` | Add `gamemode`. |
| `payload.include-health` | `false` | Add `health` as an integer. |
| `payload.include-metadata` | `false` | Add `metadata` with `food`, `level`, and `flying`. |
| `payload.include-server-name` | `false` | Add `serverName` to each player entry. |
| `payload.include-world-key` | `false` | Add the canonical `worldKey` alongside the legacy `world` field. |

### server and players

| Key | Default | Meaning |
|---|---|---|
| `server.name` | `survival` | Server identifier included in the push and offline payload envelopes. Must not be blank. |
| `players.tracked-worlds` | `world`, `world_nether`, `world_the_end` | Worlds to track. Accepts legacy names or canonical keys such as `minecraft:overworld`. An empty list means all worlds. |
| `players.world-aliases` | `{}` | Maps a canonical key to the legacy world name used in the payload, for example `playcity:city: city_legacy`. |
| `players.require-track-permission` | `true` | Require the track permission. |
| `players.track-permission` | `lilo.track` | Permission that allows tracking. |
| `players.bypass-permission` | `lilo.bypass` | Permission that excludes a player. |
| `players.exclude-permissions` | `[]` | Any of these permissions excludes a player. |
| `players.hidden-gamemodes` | `[]` | Game modes to exclude, for example `SPECTATOR`. |

The three vanilla worlds are mapped by default: `minecraft:overworld` →
`world`, `minecraft:the_nether` → `world_nether`, `minecraft:the_end` →
`world_the_end`. A malformed `tracked-worlds` value matches no worlds rather
than expanding to all worlds.

### performance

| Key | Default | Meaning |
|---|---|---|
| `performance.thread-pool-size` | `2` | HTTP worker threads. |
| `performance.max-queued-requests` | `256` | Queue capacity. Requests beyond it are dropped with a throttled warning. |
| `performance.max-retries` | `3` | Retry attempts for retryable requests. |
| `performance.retry-delay` | `1000` | Base retry delay in milliseconds. |
| `performance.retry-max-delay` | `30000` | Upper bound for a retry delay in milliseconds. It is never lower than `retry-delay`, and a value above 300000 is reduced to 300000 unless `retry-delay` is itself larger. |
| `performance.retry-jitter` | `0.25` | Random fraction added to each retry delay. Clamped to 0.0–1.0. |
| `performance.circuit-breaker-failures` | `5` | Consecutive transient failures that open the circuit breaker. |
| `performance.circuit-breaker-open-ms` | `10000` | How long the breaker stays open. Clamped to 1000–300000. |

### logging and messages

`logging.debug`, `logging.log-success`, and `logging.log-failures` control
console output; only failure logging is on by default, and repeated failures
are throttled to one line per 10 seconds unless `debug` is enabled.

The `messages` section holds the chat strings, using `&` colour codes. Keys are
`prefix`, `reload-success`, `reload-error`, `status-enabled`, `status-disabled`,
`status-players`, `pause-success`, `resume-success`, `resume-error`,
`position-info`, and `no-permission`. `position-info` uses three `%.1f`
placeholders for X, Y, Z, plus `%world%`; an invalid format falls back to the
built-in text.

## Storage

LILO stores its settings in `plugins/LILO/config.yml`. When it adds missing default
keys on startup, it rewrites that file. LILO also uses the shared bStats configuration.

Everything else is in memory only. Last-known positions, active tracking state,
and the pause state are lost on restart, and the HTTP queue is not persisted to
disk. LILO does not open a database connection of any kind, and it keeps no
history or log of player data beyond the console lines you enable.

## Network behavior

Player location and session requests go to the operator's `api.url`.

### Usage statistics (bStats)

LILO reports standard Bukkit metrics to its official [playcity-lilo dashboard](https://bstats.org/plugin/bukkit/playcity-lilo/35855) (service ID `35855`). The dashboard shows reporting servers, concurrent online players,
and plugin and Minecraft version distributions. Counts include online players
regardless of LILO tracking eligibility. The dashboard shows aggregate charts.
LILO supplies no custom charts or player identities, positions, server names or API credentials to bStats.

To opt out server-wide, set `enabled: false` in `plugins/bStats/config.yml`
and restart Paper. Check the startup decision with `/lilo status`.
Maintainers can follow the [bStats project guide](docs/BSTATS.md).

### Requests

| Purpose | Method | Path | Retried |
|---|---|---|---|
| Location batches | POST | `{api.url}/players/push` | No |
| Join events | POST | `{api.url}/players/push` | Yes |
| Player offline | POST | `{api.url}/players/{uuid}/offline` | Yes |
| `/lilo test` | GET | `{api.url}/players/current` | No |

Requests to the location receiver carry these headers:

```
Content-Type: application/json; charset=utf-8
Accept: application/json
User-Agent: LILO/2.5.0
X-Secret-Key: <your secret>
```

Redirects are not followed and responses are not cached.

### Authentication

The shared secret is sent in the `X-Secret-Key` request header. By default it
is **not** duplicated in the JSON body; the body's `secretKey` field is null
unless `api.include-secret-in-body` is set to `true`, which exists only for
legacy receivers and logs a warning while enabled.

Plain HTTP to a non-loopback host is rejected by default. Only `localhost`,
`127.x.x.x`, and `::1` count as loopback. To send plain HTTP anywhere else you
must set `api.allow-insecure-http: true` deliberately.

### Data sent

Each push request is a JSON envelope with `schemaVersion` (2), a random
`requestId`, `sentAt`, `secretKey` (null by default), `serverName`, and a
`players` array. Offline requests carry `schemaVersion`, `requestId`,
`secretKey`, `serverName`, `uuid`, `disconnectReason`, `timestamp`, and
`sequence`. The `/lilo test` request is a `GET` with no body, so it carries no
envelope and no `server.name`.

Each player entry can contain:

| Field | Sent | Content |
|---|---|---|
| `uuid` | Always | Player UUID |
| `username` | Always | Player name |
| `world` | Always | Legacy world name |
| `x`, `y`, `z` | Always | Coordinates, rounded per `payload.position-decimals` |
| `timestamp` | Always | Server time in milliseconds |
| `sequence` | Always | Monotonic ordering number |
| `mode` | When spectating | `spectator` |
| `event` | On join | `join` |
| `worldKey` | `payload.include-world-key` | Canonical world key |
| `yaw`, `pitch` | `payload.include-rotation` | View rotation |
| `serverName` | `payload.include-server-name` | Value of `server.name` |
| `dimension` | `payload.include-dimension` | `overworld`, `nether`, or `end` |
| `gamemode` | `payload.include-gamemode` | Lower-case game mode name |
| `health` | `payload.include-health` | Health as an integer |
| `metadata` | `payload.include-metadata` | `food`, `level`, `flying` |

Optional fields that are turned off are omitted from the JSON rather than sent
as zero or null. Player UUIDs, names, and coordinates identify real accounts
and real in-game activity, so treat the receiving service as holding personal
data: restrict access to it and decide a retention policy before you turn
tracking on.

### Delivery, retries, and failure handling

HTTP work runs on `performance.thread-pool-size` daemon threads, never on the
main server thread. Before each flush LILO retains the newest pending location
per player, which reduces duplicate pending work.

Retryable requests (join events and offline notices) are retried up to
`performance.max-retries` times on connection errors and on HTTP 408, 425, 429,
and 5xx. The delay doubles each attempt, is capped by
`performance.retry-max-delay`, and has up to `performance.retry-jitter` of
random delay added. A numeric `Retry-After` response header is parsed up to 300
seconds, and the delay that is finally scheduled is still capped by
`performance.retry-max-delay`. Statuses such as 400, 401, 403, and 404 are not
retried.

After `performance.circuit-breaker-failures` consecutive transient failures,
the breaker opens for `performance.circuit-breaker-open-ms`. While it is open,
periodic location pushes are skipped, but join events, offline notices, and
`/lilo test` still go out. A single success closes the breaker.

If the queue is full, the request is dropped and counted. Dropped and skipped
requests are visible in `/lilo status`.

## Upgrades

Install a new version with the server stopped, then start it again.

1. Stop the server.
2. Replace the old JAR in `plugins` with the new one.
3. Start the server.
4. Run `/lilo status` and `/lilo test`.

Your `config.yml` is upgraded in place and conservatively. On startup LILO
checks a set of exactly 20 non-secret defaults and adds only the entries that
are missing from your file. Values you have already set are never overwritten,
unknown keys you added are preserved, and `api.secret-key` is never written or
filled in by the migration. If nothing is missing, the file is left alone. When
keys are added, the console reports how many. On a file that was missing all of
them, that line reads:

```
Migrated config.yml by adding 20 non-secret default key(s)
```

Missing keys are also listed in a startup warning, and LILO falls back to its
built-in defaults for anything absent.

## Limitations

- LILO is a publisher only. It provides no map, dashboard, storage, access
  control, or retention. All of that belongs to your receiving service.
- One location receiving endpoint per server. There is no fan-out to multiple URLs.
- Tracking state is in memory. `/lilo pause` is not written to `config.yml`, so
  a restart returns to the `tracking.enabled` value in the file.
- Nothing is buffered to disk. If the endpoint is down, updates for that period
  are lost, not replayed. Periodic location pushes are never retried; only join
  events and offline notices are.
- Requests dropped because the queue was full are counted, not resent.
- Vanish support depends on the `vanished` metadata key and the invisibility
  flag. A vanish plugin that uses neither will not hide players from LILO.
- Delivery is best effort. LILO reports what it sent and what failed; it does
  not guarantee that the receiver processed anything.
- Tested on Paper 26.2 and 26.3 with Java 25.

## Troubleshooting

| Symptom | Likely cause | What to do |
|---|---|---|
| `LILO HTTP client was not started` in the log | Configuration failed validation | Run `/lilo status`; it lists each error. Fix them and run `/lilo reload`. |
| `api secret is missing or still uses the placeholder value` | Secret not set, or left as `your-secret-key-here` | Set `LILO_SECRET_KEY` before starting the server, or set `api.secret-key`. |
| `api secret must contain at least 32 characters` | Secret too short | Use a secret of 32 characters or more. |
| `api.url must use https for non-loopback hosts` | Plain HTTP to a remote host | Switch to `https`, or set `api.allow-insecure-http: true` if you accept the risk. |
| `/lilo test` fails with 401 or 403 | Secret mismatch, or receiver expects the secret in the body | Confirm both sides use the same secret. For a legacy receiver, set `api.include-secret-in-body: true`. |
| `/lilo test` fails with 404 | Wrong base URL | `api.url` must be the base path; LILO appends `/players/push`, `/players/{uuid}/offline`, and `/players/current`. |
| `/lilo test` succeeds but no positions arrive | Nobody is eligible for tracking | Check `/lilo status` for the eligible player count, then check `players.tracked-worlds`, `lilo.bypass`, `exclude-permissions`, and `hidden-gamemodes`. |
| Tracking shows `DISABLED` | `tracking.enabled` is `false`, or tracking is paused | Run `/lilo resume`, or set `tracking.enabled: true` and reload. |
| Circuit breaker reported `OPEN` | Repeated failures against the endpoint | Fix the receiving service. The breaker closes after a success. |
| `HTTP queue is full; dropped request` | More requests than workers can send | Raise `performance.max-queued-requests` or `performance.thread-pool-size`, or lengthen `tracking.update-interval`. |
| Environment variable ignored | It was set after the server started, or the name does not match | Set it in the process environment before startup and confirm `api.secret-env`. |
| A player should not appear on the map | Player is eligible | Grant `lilo.bypass`, or add a permission to `players.exclude-permissions`. |
| Custom world not tracked | Selector does not match | Add the legacy name or the canonical key to `players.tracked-worlds`, and map it in `players.world-aliases` if the payload needs a specific legacy name. |

For more detail, set `logging.debug: true` and `logging.log-success: true`
temporarily. Debug logging removes the 10-second throttle on repeated failure
messages.

## Support

- Source: https://github.com/tdbgo/lilo-minecraft-plugin
- Issues: https://github.com/tdbgo/lilo-minecraft-plugin/issues
- Changelog: [CHANGELOG.md](CHANGELOG.md)
- Modrinth publishing reference: [docs/MODRINTH.md](docs/MODRINTH.md)

When reporting a problem, include the LILO version, the Paper and Java
versions, the relevant console lines, and the output of `/lilo status` with the
API URL redacted. Never paste your secret into an issue.

## License

LILO project code and materials are licensed under the
[MIT License](LICENSE), Copyright (c) 2026 Playcity. Third-party components
keep their own upstream licenses. Gson 2.14.0 is bundled and relocated to
`com.playcity.lilo.lib.gson` under the Apache License 2.0. Full details are in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [NOTICE](NOTICE).
