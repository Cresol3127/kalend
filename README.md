# Calendula Desktop

A laptop-first calendar client for CalDAV servers, inspired by the workflow and
visual language of [Calendula for Android](https://codeberg.org/jlmakiola/calendula).
This is an independent desktop reimplementation; it is not an Android build or
an official upstream project.

**Status: active development.** The desktop app loads a local SQLite cache,
syncs CalDAV collections automatically (pushing edits/creates/deletes
immediately and polling every 30 seconds), and falls back to sample events when
no cache or server connection is available. Sync defaults to
`http://127.0.0.1:5232`; set `CALENDULA_CALDAV_URL` to another server origin if
needed. Account settings and HTTP Basic authentication are available; passwords
are stored in the Linux Secret Service. A basic event editor supports title,
date/time, all-day, calendar, location, and notes, while recurring events expand
across calendar views. The week and day grids place events by their actual
minutes and separate overlapping events into lanes. The layout adapts to narrow
windows, and the slate-blue theme and calendar swatches follow the pinned
Android reference (preferring collection colors reported by the server). OAuth,
recurrence rule editing, and `VALARM` reminders remain future work. Do not use
this build as the only copy of important calendar data without backups.

There is no published release: this is a single local repository. Packaged
builds are single-file AppImages, built locally for the author's dotfiles
repository.

## Goals

- Preserve Calendula Desktop's calm, colorful calendar-first workflow while using the
  available width of a laptop.
- Preserve event times and overlaps visually instead of snapping blocks to
  whole-hour slots.
- Use Material 3 Expressive components, shapes, colors, and motion.
- Offer light and dark palettes, with a System option that follows the Linux
  desktop's GTK color preference.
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
./gradlew clean check --rerun-tasks
```

Core tests use an in-process HTTP mock. They do not write to the local Radicale
server or to any existing collection.

The default suite skips `CalDavLiveIntegrationTest`. To run the authenticated
round trip against a throwaway Radicale instance on loopback:

```sh
CALDAV_LIVE_URL=http://127.0.0.1:5233 \
CALDAV_LIVE_USER=calendula-test \
CALDAV_LIVE_PASSWORD=... \
./gradlew :core:test --tests '*CalDavLiveIntegrationTest*'
```

The check refuses to run unless `/collection-root/cresol/calendula-test/` is
empty, creates one event, updates it with a stale-ETag conflict check, and
deletes it again. Never point it at a collection that holds real data.

Run the desktop prototype:

```sh
./gradlew :desktop:run
```

Use the settings gear next to CalDAV at the bottom of the sidebar to configure a
server origin and optional HTTP Basic credentials. Passwords are stored using
`secret-tool` in the desktop Secret Service, never in the app database. Use the
adjacent sync control to trigger an immediate refresh; saving credentials or
editing events also syncs automatically and notifies the Quickshell Notification
Center over IPC. Collections marked writable by the server allow full two-way
edits, while automated integration tests remain locked to
`/collection-root/cresol/calendula-test/`. Unencrypted HTTP is permitted only for
loopback servers; use HTTPS for remote CalDAV connections.

Choose **System (GTK)**, **Light**, or **Dark** from the Appearance control in
the sidebar. System mode follows the desktop portal or GNOME color preference,
with `GTK_THEME` and GTK `settings.ini` fallbacks; the selection is saved
between launches.

## Packaging

There is no distro package. The portable artifact is a single-file AppImage:

```sh
scripts/build-appimage.sh            # dist/calendula-desktop-0.1.0-dev-x86_64.AppImage
scripts/build-appimage.sh 0.2.0      # explicit version
```

The script builds the Compose app image, assembles an AppDir with
`scripts/AppRun`, and downloads `appimagetool` into `.cache/` on first use.
`dist/` and `.cache/` are ignored by git; copy the AppImage into the dotfiles
repository that publishes the custom apps.

NixOS cannot execute AppImages directly; run
`appimage-run ./calendula-desktop-*.AppImage`. Other distributions need
`libfuse2`.

For a manual user-local install of the unpacked app image:

```sh
scripts/install-local.sh
```

The script builds the app image, swaps `~/.local/opt/calendula-desktop` (keeping
a timestamped backup), and dumps an AppCDS archive next to the jars. That
archive plus C1-only JIT roughly halves the time to a visible window; it records
the installed jar paths, so rerun the script after every rebuild (a stale or
missing archive only costs startup time). To install a copy without rebuilding,
pass `--no-build`.

The desktop entry and icon still need installing by hand:

```sh
install -Dm644 desktop/calendula-desktop.desktop \
  ~/.local/share/applications/calendula-desktop.desktop
install -Dm644 desktop/icons/calendula.png \
  ~/.local/share/icons/hicolor/256x256/apps/calendula-desktop.png
update-desktop-database ~/.local/share/applications
```

`Exec=calendula-desktop` must resolve on `PATH`; change it to an absolute path
when the launcher script lives outside `~/.local/bin`.

The project is split into:

- `desktop/` — Compose Multiplatform desktop UI and app-image packaging.
- `core/` — JVM domain, CalDAV, storage, and iCalendar code with unit tests.
- `upstream/calendula/` — source reference pinned to the Android v2.23.0 tag.
- `docs/` — design, synchronization, and decision documentation.

## Safety and server access

Development and integration tests must use a newly created collection named
`calendula-test`. They must not write to, rename, or delete any existing
Radicale collection. The app should use the local loopback URL
`http://127.0.0.1:5232` on the laptop and the tailnet-only URL
`https://nixbook.tailda9e14.ts.net:8443` when connecting from another device.
Do not expose Radicale or test endpoints through a public tunnel.

The CalDAV core client is read-only by default. Its opt-in write policy accepts
only the exact `/collection-root/cresol/calendula-test/` collection and uses
conditional requests; this safety guard is not a substitute for reviewing
every integration-test target before running it.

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
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)
