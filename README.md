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
    <img src="docs/screenshots/month-light.png" width="100%" alt="February in Calendula Desktop with Wednesday’s agenda. Open the full UI gallery.">
  </picture>
</a>

## Try it

- **Pre-release AppImage (x86-64 Linux):** Download the latest build from [**GitHub Releases**](https://github.com/Cresol3127/kalend/releases).
- **Run from source:** Requires Linux with a graphical session and **JDK 21** (including `javac`).

```sh
git clone https://github.com/Cresol3127/kalend.git
cd kalend
./gradlew :desktop:run
```

- Choose **Create a calendar on this computer** on first launch, or connect CalDAV later.
- [Connect CalDAV](docs/START.md#connect-caldav) · [Build an AppImage](docs/START.md#appimage) · [Local install](docs/START.md#local-install)

## Highlights

- **Quick add & templates:** Enable **Settings → Views → Quick add bar** to type `Coffee with Jo @tomorrow@8:30-9:15 +Friends`, or pin reusable templates to the **+** menu.
- **Recurring & `.ics` support:** Edit or delete single occurrences, following events, or full series, and open `.ics`/`.vcs` files directly.
- **GTK & font theming:** Follow your desktop’s Light, Dark, or **System (GTK)** palette and pick custom heading and body fonts.
- **Shortcuts:** <kbd>Ctrl+N</kbd> New event · <kbd>Ctrl+F</kbd> Search · <kbd>Ctrl+,</kbd> Settings · <kbd>Ctrl+Scroll</kbd> Zoom timeline.

---

<img src="desktop/icons/kalend.png" alt="Kalend app icon" width="48" align="left">

**Kalend** is an independent Linux desktop calendar based on [**Calendula for Android**](https://codeberg.org/jlmakiola/calendula) by **Jean-Luc Makiola** (reference parity target: Android `v3.0.1`). Kalend uses its own name and icon in compliance with upstream Section 7 terms.

Independent Linux app by [Cresol](https://github.com/Cresol3127) ·
[GPL-3.0-or-later](LICENSE) · [Credits & Notice](NOTICE) · [Contribute](CONTRIBUTING.md) · [Security](SECURITY.md)
