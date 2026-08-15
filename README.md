# LILO

LILO by PLAYCITY BLOCK

LILO publishes Minecraft player locations and activity state from a Paper
server to a configured receiving service. The receiving service is responsible
for storage, access control, and presentation.

## Requirements

- Paper 26.2
- Java 25

## Installation

1. Build or download `lilo-plugin-2.4.1.jar`.
2. Copy it into the server's `plugins` directory.
3. Restart Paper normally. Do not hot-reload the plugin.
4. Configure the receiving service URL and authentication outside source
   control, then run `/lilo reload`.
5. Run `/lilo status` and `/lilo test` to verify operation.

Existing installations are migrated conservatively. LILO 2.4.1 adds missing
non-secret defaults while preserving operator values and authentication data.

## Commands

| Command | Description | Permission |
|---|---|---|
| `/lilo reload` | Validate and reload configuration | `lilo.admin` |
| `/lilo status` | Show tracking and delivery status | `lilo.admin` |
| `/lilo pause` | Pause tracking and close tracked states | `lilo.admin` |
| `/lilo resume` | Resume tracking after validation | `lilo.admin` |
| `/lilo test` | Test the configured receiving service | `lilo.admin` |
| `/lilopos` | Show the current player position | `lilo.pos` |

`lilo.track` allows a player to be tracked. `lilo.bypass` excludes a player
from tracking.

## Privacy and security

Player locations contain identifiable in-server activity. Operators must
control access and retention on the receiving service. Do not commit live
configuration or authentication values. Header-based authentication and HTTPS
are recommended for non-loopback deployments.

## Build

```powershell
.\mvnw.cmd clean package
```

The distributable JAR is written to `target/lilo-plugin-2.4.1.jar`.

## License

LILO-owned code and project materials are licensed under the
[MIT License](LICENSE). Third-party components retain their upstream licenses.
Gson is bundled under the Apache License 2.0; dependency details and retained
notices are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
