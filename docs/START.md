# Getting started

[← All guides](README.md) · [CalDAV](#connect-caldav) · [Calendar files](#calendar-files) ·
[Shortcuts](#shortcuts-and-commands) · [AppImage](#appimage) · [Local install](#local-install)

## Run from source

You need Git, a Linux graphical session and a **JDK 21** with `javac`.
Check `java -version` and `javac -version` if the build fails. The Gradle
wrapper downloads Gradle and dependencies on the first run. The Android
submodule is optional.

```sh
git clone https://github.com/Cresol3127/calendula-desktop.git
cd calendula-desktop
./gradlew :desktop:run
```

On first launch, choose **Create a calendar on this computer**. You can also
use **Settings → Calendars → New calendar** later. Give it a name and color,
then press **Ctrl+N** to add an event. If you see sample events, create your
own calendar before relying on it to save anything.

Local calendars stay on this computer. **Keep a separate backup**, especially
while the app is in pre-release.

## Connect CalDAV

1. Back up your existing calendars first. Edits to writable calendars can
   go straight to the server.
2. Open **Settings → Calendars → CalDAV account settings**. For a configured
   account, look in its **⋮** menu.
3. Enter the server origin and, if needed, your HTTP Basic credentials.
   Use **HTTPS** for remote connections. OAuth sign-in isn’t available.
4. Save, then check that the calendars you want are visible in the drawer.

The default origin is `http://127.0.0.1:5232`. Before first launch you can
override it with `CALENDULA_CALDAV_URL`. Keep unencrypted HTTP on loopback.
See [server access and sync safety](SYNC.md) for Radicale setup and testing.

**Where does it go?** Calendula caches events locally in SQLite. Changes
made offline wait for sync. A conflicting server edit needs your attention.
The server URL and username live in Java Preferences. Saving a password
requires `secret-tool` and an unlocked Linux Secret Service keyring.

## Calendar files

Open **Settings → Backup & restore**:

- **Export as .ics file** saves calendar events. Keep a copy on another device.
- **Restore from .ics file** imports events into a writable calendar. To
  inspect an unfamiliar export, create a fresh local calendar first.
- **Copy events** transfers events between calendars and skips matching UIDs.
- For scheduled exports, choose a **Backup folder** and interval. The app
  needs to be running.

With the desktop entry installed, opening an `.ics` or `.vcs` file from the
file manager lets you choose the destination calendar.

## Reminders

In **Settings → Notifications**, choose defaults for timed and all-day
events. Calendula needs to be running to send notifications. **Reliable
delivery** adds an XDG autostart entry that launches it with `--background`
at login. Snooze actions depend on your desktop’s notification service.

## Appearance and language

**Settings → Appearance** offers Light, Dark and System (GTK), plus separate
fonts for headings and body text. **Settings → Views** controls the week
start, time format, visible hours and Month layout. Choose **Split** for
the day panel shown in the [tour](../GALLERY.md#month).

The interface is in English. Dates and times follow your system locale by
default. Restart after changing the [system locale](localization.md).

## Shortcuts and commands

| From the calendar | Action |
| --- | --- |
| `Ctrl+N` / `Ctrl+F` / `Ctrl+,` | New event / search / settings |
| `Page Up` / `Page Down` | Previous / next period |
| `Alt+←` / `Alt+→` | Same navigation on a compact keyboard |
| `Ctrl` + scroll | Zoom the timeline |
| `Esc` | Dismiss the current overlay or go back |

Once `calendula-desktop` is on your `PATH`, these commands also work
with an existing window:

```sh
calendula-desktop --date 2027-02-10
calendula-desktop --date 2027-02-10 --new
calendula-desktop --event 'event-uid'
calendula-desktop --sync
```

## AppImage

Build a single file on x86-64 Linux from the checkout. There’s no prebuilt
release. The script downloads `appimagetool` into `.cache/` on first use.

```sh
scripts/build-appimage.sh
./dist/calendula-desktop-0.1.0-dev-x86_64.AppImage
```

On NixOS, use `appimage-run ./dist/calendula-desktop-0.1.0-dev-x86_64.AppImage`
for the second command. Other distributions may need `libfuse2`. Pass a
version to the script to change the filename. Rebuild to update.

## Local install

For a first install on a desktop that runs the bundled Java runtime, use
the packaged launcher. Run these commands from the checkout with Bash.
They stop if the install directory or launcher already exists.

```bash
(
  set -eu
  app="$HOME/.local/opt/calendula-desktop"
  launcher="$HOME/.local/bin/calendula-desktop"
  for path in "$app" "$launcher"; do
    if [ -e "$path" ] || [ -L "$path" ]; then
      echo "Already installed: $path" >&2
      exit 1
    fi
  done
  ./gradlew :desktop:createDistributable
  mkdir -p "$HOME/.local/opt" "$HOME/.local/bin"
  cp -a desktop/build/compose/binaries/main/app/calendula-desktop "$app"
  ln -s "$app/bin/calendula-desktop" "$launcher"
)
```

Make sure your desktop session includes `~/.local/bin` on `PATH`. To add
the application menu entry and file associations:

```sh
install -Dm644 desktop/calendula-desktop.desktop \
  ~/.local/share/applications/calendula-desktop.desktop
install -Dm644 desktop/icons/calendula.png \
  ~/.local/share/icons/hicolor/512x512/apps/calendula-desktop.png
update-desktop-database ~/.local/share/applications
```

**Existing installations:** save your edits and quit the app before running
`scripts/install-local.sh`. It expects a working launcher at
`~/.local/bin/calendula-desktop` (override with `CALENDULA_LAUNCHER`).
The script backs up the installed application, replaces it and starts the UI
to train an AppCDS archive for compatible launchers. This backs up program
files only. [Export your events](#calendar-files) separately.
Use `--no-build` to reuse a current distributable.
