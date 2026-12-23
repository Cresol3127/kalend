# Calendula Desktop

Calendula Desktop is a calendar app for Linux laptops, built with Kotlin and
Compose Multiplatform. It syncs with standard CalDAV servers such as Radicale
and takes its visual cues from
[Calendula for Android](https://codeberg.org/jlmakiola/calendula). It is an
independent desktop app — not an Android build or an official upstream project.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/month-dark.png">
  <img src="docs/screenshots/month-light.png" alt="Calendula Desktop month view with a day agenda underneath" width="100%">
</picture>

*Month view with the selected day's agenda open below the grid. The screenshots
switch with your GitHub light or dark theme.*

<table>
  <tr>
    <td width="50%">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/week-dark.png">
        <img src="docs/screenshots/week-light.png" alt="Week view with overlapping events placed in separate columns" width="100%">
      </picture>
    </td>
    <td width="50%">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/agenda-dark.png">
        <img src="docs/screenshots/agenda-light.png" alt="Agenda view listing upcoming events grouped by day" width="100%">
      </picture>
    </td>
  </tr>
</table>

There are more views — Day, event details, and the new-event form — in the
[screenshot gallery](GALLERY.md).

## What's in the app

Calendula Desktop is early software, but usable day to day. It keeps a local
SQLite cache, syncs CalDAV collections automatically (pushing edits, creates,
and deletes right away and polling every 30 seconds by default), and falls back
to sample events when no cache or server is available.

- **Views:** Month, Week, a configurable 3-day view, Day, and Agenda. Timed
  events are positioned by minute, and overlapping events sit side by side in
  their own lanes. The window can shrink to 360 × 320 dp.
- **Editing:** a full-screen editor for titles, times, all-day events,
  location, description, guests, reminders, and repeat presets on new events.
  Changing an existing repeat series and OAuth sign-in are still on the list.
- **CalDAV:** account setup and HTTP Basic credentials under **Calendars →
  CalDAV account settings**. Passwords are kept in the Linux Secret Service,
  never in the app database. Collections the server marks writable support
  two-way edits.
- **Reminders:** desktop notifications through `org.freedesktop.Notifications`,
  with Android-like defaults, timed and all-day reminders, per-calendar
  overrides, snooze, and optional background delivery. Whether notification
  actions like snooze appear depends on what your notification server supports.
  The app needs to be running to deliver reminders; **Reliable delivery**
  installs an XDG autostart entry that launches it with `--background`.
- **Backup:** iCalendar export and import plus scheduled backups under
  **Settings → Backup & restore**.
- **Appearance:** Light, Dark, or System (GTK), using Material 3 Expressive
  shapes, colors, and motion. System mode follows the desktop portal or GNOME
  color preference, with `GTK_THEME` and GTK `settings.ini` fallbacks. Your
  choice is saved between launches.
- **Locale:** dates, times, and first day of week follow your system locale; the
  interface itself is English-only for now. See
  [Localization and locale behavior](docs/localization.md).

The default server origin is `http://127.0.0.1:5232`. Set `CALENDULA_CALDAV_URL`
to start with a different one. This is still pre-release software, so please
don't rely on it as the only copy of calendar data you care about.

## Getting started

You'll need JDK 21 (including `javac`), a Linux graphical session, and Gradle
via the checked-in wrapper (8.14.4, downloaded on first run).

Build and run the tests:

```sh
./gradlew clean check --rerun-tasks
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

That test refuses to run unless `/collection-root/cresol/calendula-test/` is
empty. It creates one event, updates it with a stale-ETag conflict check, and
deletes it again. Never point it at a collection holding real data.

To start the app:

```sh
./gradlew :desktop:run
```

Open **Calendars → account overflow menu → CalDAV account settings** (or the
direct row if no account is configured) to set a server origin and optional
HTTP Basic credentials. Saving credentials, editing events, or pressing the
sync control refreshes the cache. Unencrypted HTTP is only meant for loopback
servers; use HTTPS for remote CalDAV connections.

`Ctrl+,` opens Settings. Appearance is under **Settings → Appearance**, and
notifications are under **Settings → Notifications**.

## Packaging

There are no tagged releases, prebuilt downloads, or distro packages yet. The
portable artifact is a single-file AppImage built locally:

```sh
scripts/build-appimage.sh            # dist/calendula-desktop-0.1.0-dev-x86_64.AppImage
scripts/build-appimage.sh 0.2.0      # explicit version
```

The script builds the Compose app image, assembles an AppDir with
`scripts/AppRun`, and downloads `appimagetool` into `.cache/` on first use.
`dist/` and `.cache/` are ignored by git; copy the finished AppImage wherever
you keep local applications. NixOS cannot run AppImages directly; use
`appimage-run ./calendula-desktop-*.AppImage`. Other distributions need
`libfuse2`.

For a user-local install of the unpacked app image:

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
  ~/.local/share/icons/hicolor/256x256/apps/calendula-desktop.png
update-desktop-database ~/.local/share/applications
```

`Exec=calendula-desktop` must resolve on `PATH`; change it to an absolute path
when the launcher script lives outside `~/.local/bin`.

## Project layout

- `desktop/` — Compose Multiplatform desktop UI and app-image packaging.
- `core/` — JVM domain, CalDAV, storage, and iCalendar code with unit tests.
- `upstream/calendula/` — source reference pinned to Android v2.23.0.
- `docs/` — design, synchronization, and decision notes, plus
  `docs/screenshots/` for the gallery.
- `scripts/parity/` — isolated Android/Desktop screenshot and measurement
  harness.

## Safety and server access

- Use a dedicated collection named `calendula-test` for tests and experiments.
  Never run them against calendars holding real data.
- The CalDAV core client is read-only by default. Its opt-in write policy
  accepts only the exact `/collection-root/cresol/calendula-test/` collection
  and uses conditional requests. That guard is not a substitute for checking
  the target before a test run.
- Keep Radicale bound to loopback unless you have another authenticated,
  private way to reach it. Don't expose Radicale or test endpoints through a
  public tunnel.
- Make and verify a fresh backup before any operation that could modify an
  existing server collection.
- Run GUI parity checks in a private Xvfb display with disposable preferences,
  cache, and Radicale storage; see [the capture harness](scripts/parity/README.md).
  Keep test screenshots outside the repository under `/tmp/opencode/parity/` so
  they don't show up in commits.

## Credits and license

Calendula Desktop is independently maintained by Cresol and released under the
MIT License. Its name, visual language, and reference implementation come from
[Calendula for Android](https://codeberg.org/jlmakiola/calendula) by Jean-Luc
Makiola, also licensed under MIT. The Android source is included as a
reference-only Git submodule pinned to v2.23.0; see [NOTICE](NOTICE) and
[LICENSE](LICENSE). The desktop app is a separate implementation and is not an
official upstream release.

## Documentation

- [Screenshot gallery](GALLERY.md)
- [Design and architecture](docs/DESIGN.md)
- [Current navigation and UI](docs/REDESIGN.md)
- [CalDAV and sync safety](docs/SYNC.md)
- [Localization and locale behavior](docs/localization.md)
- [Architecture decisions](docs/DECISIONS.md)
- [Changelog](CHANGELOG.md)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)
