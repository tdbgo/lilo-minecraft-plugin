# Modrinth publishing information

This file is a publishing reference for LILO. Recheck every field against the
current [Modrinth Content Rules](https://modrinth.com/legal/rules) immediately
before submission.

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
| Game version | Minecraft 26.2 only |
| Java version | 25 |
| Source | https://github.com/tdbgo/lilo-minecraft-plugin |
| Issues | https://github.com/tdbgo/lilo-minecraft-plugin/issues |

Use `LILO by PLAYCITY BLOCK` only where a byline is needed. Do not add filler to
the project title.

## Dependencies

- Paper 26.2 is the required server platform.
- No separate plugin dependency is required.
- Gson 2.14.0 is bundled and relocated inside the LILO JAR. Users must not
  install it separately.

## Project description

LILO publishes live Minecraft player locations and activity events from a
Paper server to a receiving service selected by the server operator. It is
intended for maps, activity displays, and other operator-managed integrations.

Install the plugin on a Paper 26.2 server running Java 25. Configure the
receiving service, restart Paper normally, then use `/lilo status` and
`/lilo test` to verify delivery. No client mod is required.

### Network and data disclosure

LILO makes outbound HTTP or HTTPS requests to the receiving service URL chosen
by the server operator. It does not send data to a fixed developer service and
does not connect directly to a database.

Requests can contain player UUIDs, usernames, worlds, coordinates, timestamps,
activity events, and disconnect state. Optional fields can include rotation,
canonical world keys, server name, dimension, game mode, health, and metadata.
The receiving service controls storage and retention.

Authentication uses the `X-Secret-Key` header. The secret is not included in
the JSON body by default. Non-loopback plain HTTP is rejected by default.
Tracking permissions and bypass permissions are controlled by the server
operator.

## Version 2.4.1

| Field | Value |
|---|---|
| Version number | 2.4.1 |
| Version title | LILO 2.4.1 |
| Release channel | Release |
| Loader | Paper |
| Game version | Minecraft 26.2 only |
| Primary file | `lilo-plugin-2.4.1.jar` |

Version changelog:

- Migrates existing `config.yml` files by adding 20 missing non-secret default
  keys while preserving explicit operator values and authentication settings.
- Includes the project and bundled third-party license notices in the plugin
  JAR.

## Pre-publication checklist

- Re-read the current Modrinth Content Rules and complete every applicable
  content disclosure truthfully.
- Confirm the project type, client and server environments, loader, Minecraft
  version, Java version, license, source link, and issue link.
- Keep the remote-data disclosure visible in the main description.
- Recheck all data fields, network destinations, authentication behavior, and
  dependencies against the exact uploaded JAR.
- Declare all required and automatically loaded dependencies in the version
  metadata.
- Confirm ownership and licenses for every uploaded file.
- Do not add an icon or gallery image without documented ownership and source
  provenance. Do not upload images prohibited by the current rules.
- Upload only the verified plugin JAR as the version file unless Modrinth rules
  require another designated file type.
- Recheck the version changelog and SHA-256 after the final build.
- Verify that public text contains no credentials, local paths, internal notes,
  or unsupported compatibility claims.
