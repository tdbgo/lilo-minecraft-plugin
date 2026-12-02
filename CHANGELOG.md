# Changelog

This file records released versions of LILO. Dates use the ISO format.

## 2.5.0 - 2026-12-02

- Adds Paper 26.3 build 273 support on Java 25, retaining the 26.2 API minimum.
- Integrates standard bStats Bukkit metrics and exposes the startup state in
  `/lilo status`. Reporting requires a verified LILO project ID and respects the
  shared server opt-out. The official [playcity-lilo dashboard](https://bstats.org/plugin/bukkit/playcity-lilo/35855) uses ID `35855`.

## 2.4.1 - 2026-08-16

First published release in this repository.

### Changed

- Migrates an existing `config.yml` on startup by checking a set of exactly 20
  non-secret defaults and adding only the entries that are missing from the
  file. Explicit operator values, unknown keys, and authentication settings are
  preserved, and `api.secret-key` is never written by the migration.

### Packaging

- Packages the project license, notice, third-party notices, and the Gson
  Apache License 2.0 text in the distributable JAR.

LILO 2.4.1 requires Paper 26.2 and Java 25.
