<p align="center">
  <img src="desktop/icons/kalend.png" alt="Kalend icon" width="88">
</p>

<h1 align="center">Kalend</h1>

<p align="center">
  An unofficial Linux desktop port of <a href="https://codeberg.org/jlmakiola/calendula"><strong>Calendula for Android</strong></a> by Jean-Luc Makiola.
</p>

<p align="center">
  <strong><a href="#try-it">Try it</a></strong> &nbsp; · &nbsp;
  <a href="GALLERY.md">UI Gallery</a> &nbsp; · &nbsp;
  <a href="https://github.com/Cresol3127/kalend/releases">Releases</a> &nbsp; · &nbsp;
  <a href="docs/README.md">Guides</a> &nbsp; · &nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

- **Responsive Split Month:** Pick a date to open the day’s agenda beside the grid, or underneath on narrow windows.
- **Local or CalDAV, offline-first:** Keep calendars on this computer without an account, or sync via CalDAV with queued edits and conflict prompts.
- **Full UI tour:** Browse every view, dialog, and Settings screen in the [**UI Gallery**](GALLERY.md).

<a href="GALLERY.md">
  <picture>
    <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/screenshots/compact-dark.png">
    <source media="(max-width: 600px)" srcset="docs/screenshots/compact-light.png">
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/month-dark.png">
    <img src="docs/screenshots/month-light.png" width="100%" alt="February in Kalend with Wednesday’s agenda. Open the full UI gallery.">
  </picture>
</a>

## Try it

- **One-line Linux install (x86-64, no FUSE required):**

```sh
curl -fsSL https://raw.githubusercontent.com/Cresol3127/kalend/main/scripts/install.sh | sh
```

- **Uninstall:**

```sh
curl -fsSL https://raw.githubusercontent.com/Cresol3127/kalend/main/scripts/uninstall.sh | sh
```

- **Run from source:** Requires Linux with a graphical session and **JDK 21** (including `javac`). On NixOS, `./scripts/run.sh` (or `nix develop`) wires `libGL.so.1` automatically.

```sh
git clone https://github.com/Cresol3127/kalend.git
cd kalend
./scripts/run.sh
```

- Connect a CalDAV server or choose **Create a calendar on this computer** on first launch.
- [Connect CalDAV](docs/START.md#connect-caldav) · [Build a tarball](scripts/build-tarball.sh) · [Local install](docs/START.md#local-install)

## Highlights

- **Quick add & templates:** Enable **Settings → Views → Quick add bar** to type `Coffee with Jo @tomorrow@8:30-9:15 +Friends`, or pin reusable templates to the **+** menu.
- **Recurring & `.ics` support:** Edit or delete single occurrences, following events, or full series, and open `.ics`/`.vcs` files directly.
- **GTK & font theming:** Follow your desktop’s Light, Dark, or **System (GTK)** palette and pick custom heading and body fonts.
- **Shortcuts:** <kbd>Ctrl+N</kbd> New event · <kbd>Ctrl+F</kbd> Search · <kbd>Ctrl+,</kbd> Settings · <kbd>Ctrl+Scroll</kbd> Zoom timeline.

## Contributing

Contributions, bug reports, and UI/parity improvements are welcome — see [**CONTRIBUTING.md**](CONTRIBUTING.md) for the full guide:

- Use a focused branch with clear commits, add a test for the behavior, and run `./gradlew ktlintFormat check` before opening a PR.
- Keep UI changes aligned with the desktop/Android reference in [`docs/PARITY.md`](docs/PARITY.md) and update [`CHANGELOG.md`](CHANGELOG.md) for user-visible changes.
- Never use real CalDAV accounts or personal calendars as test fixtures; default tests run against mock HTTP.
- Report security vulnerabilities privately via [**SECURITY.md**](SECURITY.md).

## AI Usage Disclosure

Kalend is built and maintained with the assistance of AI coding tools under human direction, review, and testing by [Cresol](https://github.com/Cresol3127). AI-assisted contributions are welcome as long as you understand, review, and verify every change you submit.

## Credits & License

A big salute to **Jean-Luc Makiola**, creator of [**Calendula for Android**](https://codeberg.org/jlmakiola/calendula) — Kalend exists because of the thoughtful design, color system, and architecture of Calendula (current parity target: Android `v3.0.1`).

- **License:** [**GNU GPL v3.0 or later**](LICENSE) (`GPL-3.0-or-later`), including upstream Section 7 additional terms.
- **Notices & Branding:** Kalend is an independent, unofficial desktop port using its own name and icon in compliance with upstream Section 7 terms. See [**NOTICE**](NOTICE) for full copyright, attribution, and font notices.
