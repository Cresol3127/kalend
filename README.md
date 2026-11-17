# Calendula Desktop

A laptop-first calendar client for CalDAV servers, inspired by the workflow and
visual language of [Calendula for Android](https://codeberg.org/jlmakiola/calendula).
This is an independent desktop reimplementation; it is not an Android build or
an official upstream project.

**Status: early development.** The current build is a UI prototype with sample
events. CalDAV account discovery, persistence, sync, and real event editing are
not yet implemented. Do not use it as the only copy of important calendar data.

## Goals

- Preserve Calendula's calm, colorful calendar-first workflow while using the
  available width of a laptop.
- Use Material 3 Expressive components, shapes, colors, and motion.
- Sync with standards-based CalDAV servers such as Radicale.
- Make conflict handling and offline changes understandable and recoverable.
- Keep existing server collections untouched during development and testing.

## Development

### Requirements

- JDK 21 (including `javac`)
- Gradle 8.14.4 (the checked-in wrapper downloads it on first run)
- Linux with a graphical session for the desktop app

Build and run tests:

```sh
./gradlew check
```

Run the desktop prototype:

```sh
./gradlew :desktop:run
```

The project is split into:

- `desktop/` — Compose Multiplatform desktop UI and packaging.
- `core/` — JVM domain, CalDAV, storage, and iCalendar code with unit tests.
- `upstream/calendula/` — source reference pinned to the Android v2.23.0 tag.
- `docs/` — design, synchronization, decision, and release documentation.

## Safety and server access

Development and integration tests must use a newly created collection named
`calendula-test`. They must not write to, rename, or delete any existing
Radicale collection. The app should use the local loopback URL
`http://127.0.0.1:5232` on the laptop and the tailnet-only URL
`https://nixbook.tailda9e14.ts.net:8443` when connecting from another device.
Do not expose Radicale or test endpoints through a public tunnel.

The Radicale data and config backup is stored in the `official:` rclone remote
under `backups/radicale/2026-11-17T2001`. Verify a fresh backup before any
future operation that could mutate existing server data.

GUI smoke tests run in Hyprland workspace 6 (or a numeric workspace greater
than 5) and capture screenshots outside the repository under `/tmp/opencode/`.
Do not move or close the user's existing windows.

## Upstream attribution and license

The Android application is by Jean-Luc Makiola and is licensed under MIT. Its
source is included as a Git submodule for reference only; see
[`NOTICE`](NOTICE) and [`upstream/calendula`](upstream/calendula). This desktop
reimplementation is separately maintained and licensed under MIT.

## Project documentation

- [Design and architecture](docs/DESIGN.md)
- [CalDAV and sync safety](docs/SYNC.md)
- [Architecture decisions](docs/DECISIONS.md)
- [Changelog](CHANGELOG.md)
- [Release notes](docs/releases/)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)
