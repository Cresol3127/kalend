<div align="center">

<img src="desktop/icons/calendula.png" width="112" alt="Calendula Desktop icon">

<h1>Calendula Desktop</h1>

<p><strong>A Material 3 Expressive calendar for Linux.</strong><br>
It connects to your own CalDAV server and keeps a local copy.</p>

<p>
<img src="https://img.shields.io/badge/Linux-Desktop-FCC624?logo=linux&logoColor=black" alt="Linux">
<img src="https://img.shields.io/badge/Kotlin-Compose%20Desktop-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
<img src="https://img.shields.io/badge/Material%203-Expressive-4285F4" alt="Material 3 Expressive">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-green" alt="MIT License"></a>
</p>

<p>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/week-dark.png">
    <img src="docs/screenshots/week-light.png" width="15%" alt="Week view">
  </picture>&nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/month-dark.png">
    <img src="docs/screenshots/month-light.png" width="15%" alt="Month view">
  </picture>&nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/day-dark.png">
    <img src="docs/screenshots/day-light.png" width="15%" alt="Day view">
  </picture>&nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/agenda-dark.png">
    <img src="docs/screenshots/agenda-light.png" width="15%" alt="Agenda view">
  </picture>&nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/event-detail-dark.png">
    <img src="docs/screenshots/event-detail-light.png" width="15%" alt="Event details">
  </picture>&nbsp;
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/new-event-dark.png">
    <img src="docs/screenshots/new-event-light.png" width="15%" alt="New event form">
  </picture>
</p>

<p><sub><a href="GALLERY.md">More screenshots</a> · they follow your GitHub light or dark theme</sub></p>

</div>

Calendula is named after the flower. This desktop app brings the same calm,
colorful approach to calendars to Linux, as an independent implementation
inspired by [Calendula for Android](https://codeberg.org/jlmakiola/calendula).
It talks to standard CalDAV servers such as Radicale, keeps a local SQLite
cache so the calendar opens offline, and doesn't need a browser or a cloud
account.

It is pre-release software. Please keep backups of anything important and don't
rely on it as your only copy of calendar data.

## Features

### Calendar

- Month, week and day views, plus a configurable 3-day timeline and an agenda
  view.
- Timed events positioned by minute, with overlapping events side by side in
  their own lanes.
- A month view with a selected-day agenda panel that you can drag open or
  collapse.
- Calendars grouped by account, with visibility toggles and color labels.
- Local SQLite cache and background sync: edits, creates and deletes push
  straight away, and polling defaults to every 30 seconds.
- No account? The app falls back to a small set of sample events so there is
  something to look at.

### Editing

- A full-screen event editor for titles, times, all-day events, calendars,
  location, description, guests, reminders, and repeat presets on new events.
- Event details for checking the time, calendar, location, description,
  guests, and reminders at a glance.
- Settings for the new-event form: choose which fields it opens with, set a
  default calendar and duration (including per-calendar overrides), and focus
  the title automatically if you like.
- Changing the rules of an existing repeat series and OAuth sign-in are still
  future work.

### Reminders

- Desktop notifications through `org.freedesktop.Notifications`, delivered by
  the app itself so they work without a separate reminder service.
- Android-like defaults, timed and all-day reminders, per-calendar overrides,
  and snooze. Notification actions such as snooze depend on what your
  notification server supports.
- The app needs to be running to deliver reminders. Optional **Reliable
  delivery** installs an XDG autostart entry that launches it with
  `--background`.

### Backup

- iCalendar export and import, plus scheduled automatic backups under
  **Settings → Backup & restore**.

### Design and privacy

- Material 3 Expressive throughout, with dynamic shapes, color roles, and
  motion. Choose **Light**, **Dark**, or **System (GTK)** in
  **Settings → Appearance** (`Ctrl+,` opens Settings). System mode follows the
  desktop portal or GNOME color preference, with `GTK_THEME` and GTK
  `settings.ini` fallbacks.
- Dates, times, and the first day of week follow the system locale, while the
  interface is English-only for now. See
  [Localization](#localization) below.
- No telemetry, analytics, ads, or crash-reporting service. Server passwords
  are stored in the Linux Secret Service, never in the app database.

## Install

There are no tagged releases, prebuilt downloads, or distro packages yet.
Calendula Desktop is built locally from source.

| Way to run it | Updates | Notes |
| --- | --- | --- |
| [Build and run](#build-and-run) | Whenever you build | Needs JDK 21; starts with `./gradlew :desktop:run` |
| [AppImage](#appimage) | Whenever you rebuild | Single-file portable build under `dist/` |
| [User-local install](#user-local-install) | Whenever you rerun the script | Unpacked app in `~/.local/opt` with an AppCDS startup archive |

### Build and run

You need JDK 21 (including `javac`), a Linux graphical session, and the
checked-in Gradle wrapper (8.14.4, downloaded on first run).

```sh
./gradlew clean check --rerun-tasks
./gradlew :desktop:run
```

Core tests use an in-process HTTP mock and never touch a real Radicale server.
The default suite skips `CalDavLiveIntegrationTest`. To run the authenticated
round trip against a throwaway Radicale instance on loopback:

```sh
CALDAV_LIVE_URL=http://127.0.0.1:5233 \
CALDAV_LIVE_USER=calendula-test \
CALDAV_LIVE_PASSWORD=... \
./gradlew :core:test --tests '*CalDavLiveIntegrationTest*'
```

That test refuses to run unless `/collection-root/<test-account>/calendula-test/` is
empty. It creates one event, updates it with a stale-ETag conflict check, and
deletes it again. Never point it at a collection holding real data.

### Connecting a server

Open **Calendars → account overflow menu → CalDAV account settings** (or the
direct row if no account is configured) to set a server origin and optional
HTTP Basic credentials. The default origin is `http://127.0.0.1:5232`; set
`CALENDULA_CALDAV_URL` to start with a different one. Saving credentials,
editing events, or pressing the sync control refreshes the cache. Unencrypted
HTTP is only meant for loopback servers; use HTTPS for remote CalDAV
connections.

Appearance lives under **Settings → Appearance**, and reminders under
**Settings → Notifications**.

### AppImage

```sh
scripts/build-appimage.sh            # dist/calendula-desktop-0.1.0-dev-x86_64.AppImage
scripts/build-appimage.sh 0.2.0      # explicit version
```

The script builds the Compose app image, assembles an AppDir with
`scripts/AppRun`, and downloads `appimagetool` into `.cache/` on first use.
`dist/` and `.cache/` are ignored by git. NixOS cannot run AppImages directly;
use `appimage-run ./calendula-desktop-*.AppImage`. Other distributions need
`libfuse2`.

### User-local install

```sh
scripts/install-local.sh
```

The script builds the app image, swaps `~/.local/opt/calendula-desktop` (keeping
a timestamped backup), and dumps an AppCDS archive next to the jars. That
archive plus C1-only JIT roughly halves the time to a visible window. It records
the installed jar paths, so rerun the script after every rebuild; a stale or
missing archive only costs startup time. Pass `--no-build` to install the
current build without rebuilding.

The desktop entry and icon still need installing by hand:

```sh
install -Dm644 desktop/calendula-desktop.desktop \
  ~/.local/share/applications/calendula-desktop.desktop
install -Dm644 desktop/icons/calendula.png \
  ~/.local/share/icons/hicolor/256x256/apps/calendula.png
update-desktop-database ~/.local/share/applications
```

`Exec=calendula-desktop` must resolve on `PATH`; change it to an absolute path
when the launcher script lives outside `~/.local/bin`.

## Documentation

- [Screenshot gallery](GALLERY.md): every view in light and dark
- [Design and architecture](docs/DESIGN.md): modules and state flow
- [Current navigation and UI](docs/REDESIGN.md): screens, rows and controls
- [CalDAV and sync safety](docs/SYNC.md): server rules, test targets and backups
- [Localization and locale behavior](docs/localization.md): formatting, Linux
  locale notes and the path to translated UI
- [Architecture decisions](docs/DECISIONS.md): why the project looks the way it
  does
- [Changelog](CHANGELOG.md): what has changed so far
- [Security policy](SECURITY.md): reporting a vulnerability
- [Contributing](CONTRIBUTING.md): checks, tests and screenshot rules

## Contributing

Bug reports, ideas, and small, focused pull requests are welcome. This is a
solo-maintained project, so reviews happen when time allows. Read
[CONTRIBUTING.md](CONTRIBUTING.md) before writing code; it covers the local
checks, the GUI parity harness, and the test-calendar rule.

## Localization

The interface is English-only for now. Dates, times, and the first day of week
follow the system locale, and changing the OS locale takes effect after
restarting the app. [docs/localization.md](docs/localization.md) explains the
current behavior, the Linux/JVM locale details, and the planned path using
Compose Multiplatform resources. Upstream Android translations are MIT-licensed
and can be used as a starting point later.

## Privacy

Calendula Desktop has no analytics, telemetry, ads, or crash-reporting service.
It only connects to the CalDAV server you configure. Events, settings, and the
local cache stay on your computer, and server passwords are kept in the Linux
Secret Service. Because this is pre-release software, keep backups of anything
important.

## Safety and server access

- Development and integration tests must use a dedicated `calendula-test`
  collection and never a calendar holding real data.
- The core client is read-only by default. Its opt-in write policy accepts only
  the exact `/collection-root/<test-account>/calendula-test/` collection and uses
  conditional requests. That guard is not a substitute for checking the target
  before a test run.
- Keep Radicale on loopback unless you have another authenticated, private way
  to reach it. Don't expose Radicale or test endpoints through a public tunnel.
- Make and verify a fresh backup before any operation that could modify an
  existing server collection.
- For GUI parity checks, use a private Xvfb display with disposable
  preferences, cache, and Radicale storage. See the
  [capture harness](scripts/parity/README.md) and keep test screenshots outside
  the repository under `/tmp/opencode/parity/`.

## Credits

Calendula Desktop is independently maintained by Cresol. Its name, visual
language, and reference implementation come from
[Calendula for Android](https://codeberg.org/jlmakiola/calendula) by Jean-Luc
Makiola, also licensed under MIT. The Android source is included as a
reference-only Git submodule pinned to v2.23.0; see [NOTICE](NOTICE). The
desktop app is a separate implementation and is not an official upstream
release.

## License

[MIT](LICENSE), Cresol3127, 2026
