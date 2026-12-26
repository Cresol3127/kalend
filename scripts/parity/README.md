# Visual checks against Calendula 2.23.0

For the desktop two-pane Settings check, capture Settings → Views at
1200 × 850 (1×) with both lists at the top, then scroll each to the end
and capture again. From the repository root run
`python3 scripts/parity/check_settings_scrollbars.py "$top" "$bottom"`
with the two paths. The check uses ImageMagick and reads only the captures.

Run from the repository root. Everything except Gradle build output goes under
`/tmp/opencode/parity` (including the ledger of Android fixture IDs). Use one
desktop session at a time. Never run these UI recipes on a personal calendar
profile. Use a private, English, UTC Waydroid test session with no other windows
or notifications, already connected via `adb connect <Waydroid-IP>:5555`.
The capture filters are specific to the test setup; they cannot anonymize an
arbitrary calendar, keyboard, overlay or account.

```sh
nix-shell -p android-tools xorg-server xdotool imagemagick radicale jdk21 \
  'python3.withPackages (p: [p.pillow p.numpy p.scikit-image p.pyyaml])'
out=/tmp/opencode/parity
mkdir -p "$out"
export PYTHONDONTWRITEBYTECODE=1
python3 scripts/parity/audit.py > "$out/before"
scripts/parity/build.sh check ktlintCheck
cd scripts/parity
python3 desktop.py DARK 412x915 MONTH --date 2027-02-10
```

The last command stays in the foreground. It uses a private Xvfb on an
unused display from `:100` to `:999`. It checks both Linux socket endpoints
against the Xvfb PID before starting Java or driving the display. Avoid
`Xvfb -displayfd`: it can select a display already used by Xwayland.
The session uses separate XDG
directories, JVM home, preferences, IPC socket, a stub for `secret-tool`, no
session bus and a disposable local Radicale on port 5299.
An occupied port is an error. The three `parity-*` calendars contain 12 events
in February 2027, including an excluded occurrence on the 9th. Wait for
`Isolated Xvfb ready`, emitted after all 12 events reach the sandbox database.
Use `LIGHT` or `SYSTEM` for the other modes; SYSTEM uses a synthetic GTK theme.

In a second shell with the same dependencies, in `scripts/parity`:

```sh
export PYTHONDONTWRITEBYTECODE=1
out=/tmp/opencode/parity
python3 drive.py 28,32 @nd-drawer Escape 204,163 @nd-month
python3 desktop.py stop
```

Before changing Android, record `wm size`, `wm density`, `settings get system
font_scale`, `cmd uimode night` and Appearance settings. With the correct
device selected, check `adb shell dumpsys package de.jeanlucmakiola.calendula`
for the version. Use `adb shell wm density 160`, `adb shell wm size 412x963`
(wide: `1280x848`) and `adb shell settings put system font_scale 1.0`.
These sizes include a 48 px bottom bar and assume no status bar. Choose
the matching static theme and turn off Dynamic colour and Harmonise.

```sh
python3 fixture.py android
python3 android.py date:10 'Open menu' up Month save:nd-month 'Open menu' up save:nd-drawer back
python3 compare.py nd-month nd-drawer
python3 compare.py nd-month --crop 8 90 396 256
```

Inspect the labeled previews and heatmaps. SSIM and the percentage of pixels
with CIEDE2000 above 3 are diagnostic; compare matching geometry and roles
directly. Avoid scoring GTK colours. `capture_android.sh NAME` also writes XML
bounds; `capture_desktop.sh NAME` checks the Xvfb PID before capture.
Capture `PREFIX-drawer` before `PREFIX-jump` and `PREFIX-calendars` before
`PREFIX-account` without scrolling between them. Dialogs may hide the underlying
accessibility tree, so these pairs reuse the first capture's label masks.

`states.yaml` lists manual paths. `python3 reference.py nl settings form data detail
editor shell month search current agenda` starts on Android Appearance. `python3 sweep.py nl
shell agenda detail settings editor` starts in a fresh desktop Month window.
Use `nd`/`nl` for narrow dark/light, `wd`/`wl` for wide and `ng` for GTK.
These are coordinate- and version-sensitive recipes, not assertions: check
each page, especially scroll positions, keyboard visibility and popups.
`android.py ls` lists accessible labels; `drive.py` supports keys, `x,y`,
`move:x,y`, `+5`/`-5` wheel steps, `text:review`, `event:parity-2`, `new`,
`date:2027-02-10` and `@NAME` captures. Never save an edit or approve a
deletion. Do not enable Android automatic backups or choose a folder.
Skip `current` if the current month is not synthetic. The Android editor
recipe assumes the keyboard opens on wide screens. Set `PARITY_HEADLESS=1`
to require a Waydroid session on the `parity-private` Wayland socket for each
UI action. `fixture.py` uses the IP from `waydroid status`; check that session
before creating or cleaning up calendars.

Always clean up, including after a failed run:

```sh
python3 fixture.py clean
# Stop the desktop if still running.
if test -f "$out/display"; then python3 desktop.py stop; fi
python3 audit.py > "$out/after"
diff -u "$out/before" "$out/after"
```

Restore all recorded Android settings and verify the remaining calendar IDs.
Use `wm size reset` / `wm density reset` only for values without an original
override; delete `font_scale` if it was originally null. Preserve `fixture.json`
until cleanup succeeds. The audit hashes metadata only, including the optional
`PARITY_RADICALE_STORAGE` directory if specified before both runs.
