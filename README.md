<h1 align="center">
  <picture>
    <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/artwork/compact-dark.png">
    <source media="(max-width: 600px)" srcset="docs/artwork/compact-light.png">
    <source media="(prefers-color-scheme: dark)" srcset="docs/artwork/calendula-dark.png">
    <img src="docs/artwork/calendula-light.png" width="100%" alt="Calendula Desktop — A Linux calendar for local events and CalDAV">
  </picture>
</h1>

<p align="center">
  <strong><a href="#try-it">Try it</a></strong> &nbsp; · &nbsp;
  <a href="GALLERY.md">Tour</a> &nbsp; · &nbsp;
  <a href="docs/README.md">Guides</a> &nbsp; · &nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

**See Wednesday without losing February.** Pick a date in Split view and the
day’s plans open beside it. Tile the window next to your work and the agenda
moves underneath.

<a href="GALLERY.md">
  <picture>
    <source media="(max-width: 600px) and (prefers-color-scheme: dark)" srcset="docs/screenshots/compact-dark.png">
    <source media="(max-width: 600px)" srcset="docs/screenshots/compact-light.png">
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/month-dark.png">
    <img src="docs/screenshots/month-light.png" width="100%" alt="February in Calendula Desktop with Wednesday’s agenda, from coffee with Jo to jazz rehearsal. Open the screenshot tour.">
  </picture>
</a>

Keep a calendar **on this computer** without an account, or connect your own
**CalDAV** server. You can edit offline. Calendula queues changes for sync and
asks you to resolve conflicting edits. No ads or telemetry.

## Try it

**Pre-release · Linux · JDK 21** (including `javac`). Build from source in a
graphical session. Keep a separate backup of important calendars.

```sh
git clone https://github.com/Cresol3127/calendula-desktop.git
cd calendula-desktop
./gradlew :desktop:run
```

Choose **Create a calendar on this computer** to start locally.

[Connect CalDAV](docs/START.md#connect-caldav) ·
[Build an AppImage](docs/START.md#appimage) ·
[Install for your user](docs/START.md#local-install)

## Put coffee on the calendar

Turn on **Settings → Views → Quick add bar**, click **+**, and type:

```text
Coffee with Jo @tomorrow@8:30-9:15
```

Add `+Friends` to send it to a calendar named Friends. For a regular catch-up,
open the full editor and set a repeat rule. If next week’s coffee moves, you
can change just that one.

<kbd>Ctrl+N</kbd> New event &nbsp; · &nbsp;
<kbd>Ctrl+F</kbd> Search &nbsp; · &nbsp;
<kbd>Ctrl+,</kbd> Settings

---

<img src="desktop/icons/calendula.png" alt="Calendula’s calendar and flower mark" width="48" align="left">

The little flower on the calendar comes from
[**Calendula for Android**](https://codeberg.org/jlmakiola/calendula) by **Jean-Luc Makiola**.
Thanks, Jean-Luc, for the original design and the code behind its colors.

Independent Linux app by [Cresol](https://github.com/Cresol3127) ·
[MIT](LICENSE) · [Credits](NOTICE) · [Contribute](CONTRIBUTING.md) · [Security](SECURITY.md)
