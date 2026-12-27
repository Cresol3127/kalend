# Changelog

- Notable changes to **Kalend** (formerly Calendula Desktop).
- Desktop versions independently from Calendula for Android (reference parity target: Android `v3.0.1`).

## [Unreleased]

### Changed

- Rebranded the desktop app to **Kalend** with a new distinct app icon (`desktop/icons/kalend.svg`, `kalend.png`) and `.desktop` entry (`kalend.desktop`).
- Relicense from MIT to **GPL-3.0-or-later** with upstream Section 7 compliance and preserved attribution to **Calendula by Jean-Luc Makiola** in `NOTICE` and the About / Open Source Licenses screens.

### Added

- First-launch **Sync with your own server?** onboarding step (`SyncOfferStep`) matching Calendula `v3.0.1`, allowing users to connect a CalDAV account directly during setup.
- Top-level **Settings → Accounts** section consolidating CalDAV sync status, manual sync, automatic sync interval, account credentials, and sync configuration diagnostics.
- Server-side CalDAV calendar management (`MKCALENDAR`, `PROPPATCH`, `DELETE`) in **Settings → Calendars** to create, rename, recolour, and delete writable remote calendars directly from the desktop app.

## [0.1.0] - 2026-12-26

### Highlights

- First Linux pre-release (`v0.1.0`), referencing Calendula for Android `v2.27.0`.
- Ships as a standalone x86-64 AppImage alongside source builds.

### Fixed

- System (GTK) theming now reads `gtk-dark.css`, follows `@import` rules and `XDG_DATA_HOME/themes`, and skips pinned stylesheets whose light/dark polarity contradicts the desktop color scheme.
- Settings links now point to the desktop GitHub repository, MIT license, contribution guide, and bug form; the privacy policy opens offline and crash reports stay local.
- Wide Settings panes shorten both scrollbars slightly at top and bottom while keeping full scroll travel.
- Expanded `GALLERY.md` with light and dark screenshots covering every major view, Settings pane, setup wizard, and dialog.

- Setup and the Month style picker show previews beside their choices on
  wider windows. The previews now use the calendar views with example events,
  including Split's right-hand day panel on wide screens.

- Split Month now keeps the day panel to the right of the grid on wide
  windows, even when there is enough height to fit it underneath.

- Editing, deleting or dragging a recurring event now offers "Only this
  event", "This and all following events" and "All events in the series".
  Single-occurrence edits insert a `RECURRENCE-ID` override, following edits
  split the series with `UNTIL`, whole-series shifts carry existing overrides
  along, and all rewrites preserve master details and unmodelled iCalendar
  properties.
- Opening an expanded recurring occurrence for editing now starts from that
  occurrence's date and time instead of the master's first occurrence.
- CalDAV refresh now compares href/ETag listings and multigets only new or
  changed resources, removing cached resources the server no longer lists
  instead of re-downloading every event body on each refresh.
- A corrupt or undecodable CalDAV resource no longer aborts a refresh:
  valid resources still update and an existing cached copy is kept.
- Recurrence expansion caps the number of occurrences inside the requested
  window instead of counting from the series start; long-running daily events
  no longer disappear from far-future windows.
- Conflicted outbox entries no longer overlay cached server events; a dialog
  lets you save only your locally edited fields onto the current server
  version or discard your changes.
- Moving an event to another calendar now writes the whole recurrence set
  first, preserving overrides and unmodelled iCalendar data, and queues the
  source deletion only after a successful create.
- Deleting a recurring occurrence or `RECURRENCE-ID` override now updates the
  shared `.ics` resource (adds `EXDATE`, drops the override) instead of deleting
  the whole series and its unmodelled data.

### Parity

- Added a GitHub Actions workflow that runs `./gradlew check`, and replaced
  private test-account paths in the public docs with placeholders.

- Moved the upstream reference to Calendula v2.27.0 (including floret-kit and
  floret-core) and added `docs/PARITY.md` with the full screen, setting,
  dialog, behaviour and string inventory against Android 2.27.0.

### Added

- Copy events: the Backup & restore screen now offers copying events from one calendar into another. You can read from synced/read-only calendars into any writable target, recurrence sets stay together as one group, existing target events and cancelled series or occurrences are skipped, and the screen shows progress with cancel, retry and copy-more states.
- Calendar groups: create named sets of calendars in Settings with Calendars,
  show or hide them together from the drawer with a tri-state checkbox, and edit
  or delete groups without touching their calendars or events. Groups resolve
  their members by calendar id or owner/name and persist in desktop
  preferences, sharing a strict JSON codec with upcoming settings backups.
- First-launch onboarding: a desktop wizard walks through calendars, reminders,
  automatic backups, default view and Month style, ending on a branded
  completion screen. Answers persist, Back re-asks the previous step, the local
  calendar editor is reused with a created confirmation, and the view/month
  pickers show live previews while selections apply immediately. Android-only
  permission, hidden-system-calendar, visibility and DAVx5 steps are adapted to
  desktop (creating a local calendar, choosing a backup folder, opening CalDAV
  settings or skipping).
- Quick add: enable "Quick add bar" in Events settings and the + button opens
  a one-line event entry supporting `@date`, `@time`, `@14-15` ranges and
  `+calendar` names with live chips. Enter or the tick creates the event
  directly, past-midnight ranges end on the next day, and expanding opens the
  full editor with the typed values. The v2.27.0 parser and its syntax tests
  now live in the shared core module.
- Event templates: save an event editor's populated fields as a named template,
  apply templates to new or existing drafts, choose which fields a template
  carries, edit or delete templates in Settings, and pin up to three templates
  (or use recent ones) from the + menu. Templates persist as JSON in desktop
  preferences and preserve calendar references, durations, reminders,
  recurrence, availability, visibility, colour and guests.
- Opening `.ics` files: the desktop entry now registers iCalendar MIME types
  and forwards `%U`. Launches with a local `.ics`/`.vcs` path or `file:` URI,
  including through the single-instance IPC socket, parse the file and prompt
  for a writable target calendar before importing events, skipping duplicates.
- Custom fonts: headings and body font choices now include "Choose file…",
  which copies and validates a picked TTF/OTF/TTC font into per-role app
  storage so it keeps working if the original moves. Re-importing bumps a
  per-role stamp to refresh typography, and missing or unreadable files fall
  back to the system typeface.
- Guest responses: event attendees now round-trip iCalendar `ROLE` and
  `PARTSTAT` values while preserving unmodelled attendee parameters such as
  `RSVP`, `CUTYPE` and `MEMBER`. The detail screen shows each guest's response
  and required/optional role, the editor toggles required/optional, and when
  your CalDAV username matches a guest you can accept, tentatively accept or
  decline an invitation; recurring events prompt for occurrence or series
  scope.
- Contact special dates: mirror birthdays, anniversaries and other labelled
  dates from local vCard (`.vcf`) files into per-type local calendars. Dates
  are parsed read-only (folded lines, escaping, yearless and leap-day dates),
  managed yearly events are reconciled by deterministic UID while preserving
  user edits to location, notes, reminders and unmodelled iCalendar
  properties, `{name}`/`{label}`/`{year}`/`{age}` title formats and per-type
  all-day reminders are configurable, and disabling a type or the whole
  feature deletes only its managed calendars after confirmation.
- Local calendars: create, rename, recolour and delete device-only calendars
  from Calendars settings with a description and delete confirmation. Local
  events work without a CalDAV account or sync outbox, support recurring
  overrides/splits and moves between calendars, survive restarts, and are
  included in ICS backup/restore. The SQLite cache migrates to schema v3
  (`is_local`) with v1/v2 migration tests.
- Timeline views now support trackpad horizontal scrolling and horizontal drag
  paging across weeks, multi-day pages and days.
- Week and day timelines now offer "Fit whole day", visible-hours ("Fit a range
  of hours to the screen when week, multi-day or day view opens") with From and
  Until hour pickers, and Ctrl+scroll zoom anchored at the pointer. Pinched
  custom heights are stored as a custom scale unless visible hours are enabled.
- Month view now offers all five Android styles: Pages, Scrolling months
  (sticky month headings with gaps), Seamless weeks (unbroken week stream),
  Split and Pop-up (tap a day for an events card over the grid).
- The Month view style setting shows a live scaled preview of the chosen
  style and its description, applying each selection immediately.
- Custom repeat rules in the event editor: choose a preset or build a custom
  daily/weekly/monthly/yearly rule with interval, weekday picks, monthly
  weekday position and never/date/count end conditions, with localized
  descriptions and next-occurrence previews. Rules with parts the picker
  cannot model remain intact unless replaced.
- Settings hub with a two-pane layout on wide screens, collapsing headings,
  separate heading and body fonts, and inline preference menus.
- Backup & restore for iCalendar import, export and automatic backups.
  Calendars settings now group calendars by account with visibility controls.
- New event form preferences for field visibility, title focus, default
  calendar and duration, per-calendar durations and timed reminders.
- Configurable multi-day timeline (3 days by default) alongside Week and Day.
- Isolated Android/Desktop screenshot and measurement harness in `scripts/parity`.
- Notifications settings matching the Android screen: event reminders, timed
  and all-day defaults (including all-day reminder time), per-calendar
  overrides, snooze duration, and opt-in Reliable delivery via an XDG autostart
  entry launching `--background`.
- Linux reminder delivery through `org.freedesktop.Notifications`, with
  notification actions subject to the running server's support; an app instance
  must be running.
- CalDAV account controls moved under **Calendars → CalDAV account settings**.
- Theme-aware screenshots in `README.md` and `GALLERY.md`, with light and dark
  captures that follow the GitHub color scheme.

### Changed

- Rewrote `README.md` and `CONTRIBUTING.md` in a plainer, friendlier voice,
  arranged the README in the same centered style as Calendula for Android, and
  removed personal server and backup paths from the public docs.
- Regular-weight settings rows and account names, clearer event titles and
  lighter times in Month and timeline chips. Calendars now explains synced
  calendar visibility below Backup & restore.
- Open-source license rows open project source on click, with license links in
  the right-click menu, matching Android's compact list.
- Picker menus use regular-weight text for list choices. Font names follow
  the body font, with a separate sample of each face. Guest names in the
  editor use medium weight, and restore targets match the calendar picker.
- Matched the static Android 2.23.0 palettes, drawer glyphs, grouped rows,
  top bar, floating buttons and split Month grid. Drag the day-panel handle
  to collapse or expand the panel.
- Tuned timeline spacing, Agenda range selection, grouped search results,
  full-screen event details and editor pickers. Short choices use anchored menus.

### Earlier additions

- Initial laptop-oriented Compose Desktop prototype with Day, Week, Month, and
  Agenda views, calendar visibility controls, and a docked event inspector.
- Animated view transitions, inspector reveal, and calendar selection changes
  using Material 3 Expressive motion.
- Core event and schedule domain model with exclusive all-day end dates and
  ETag-based edit snapshots.
- RFC 5545 codec for all-day, floating, UTC, and IANA-zoned events, including
  recurrence metadata and preservation of unmodeled fields during updates.
- CalDAV discovery, calendar listing, event reads, and conditional writes with
  a fail-closed `calendula-test` collection policy.
- CalDAV account settings with challenge-based HTTP Basic authentication and
  password storage through the Linux Secret Service.
- SQLite-backed calendar/resource cache and durable create/update/delete
  outbox, including persisted retries, conflicts, and atomic acknowledgements.
- One-shot sync engine that flushes a calendar's pending outbox and persists
  ETags, retryable HTTP failures, and HTTP 412 conflicts.
- Desktop CalDAV sync across writable server collections (`CollectionOnly`
  write policy alongside `calendar-color` & privilege-set discovery), `lib-recur`
  recurrence expansion on calendar views, automatic 30s background sync +
  immediate push on mutation, and single-instance UNIX domain socket CLI flags
  (`--date`, `--new`, `--event`, `--sync`).
- Desktop sidebar integration for cached events, CalDAV discovery, event
  queueing, and automatic/manual sync.
- Persisted System (GTK), Light, and Dark appearance modes; System follows Linux
  desktop portal/GNOME preferences and GTK theme fallbacks.
- In-process mock-server tests for discovery, reads, write guards, ETags,
  conflicts, iCalendar round trips, SQLite restart/recovery, and appearance
  preference detection.
- Opt-in `CalDavLiveIntegrationTest` that runs discovery, create, update,
  stale-ETag conflict, and delete against an empty loopback `calendula-test`
  collection.
- CalDAV safety and UI test workspace policy documentation.
- A `.desktop` entry and launcher icon, with user-local install instructions in
  the README.
- `scripts/build-appimage.sh`, which packages the Compose app image as a
  single-file AppImage under `dist/` for local installs.

### Changed

- Restyled the entire desktop interface to mirror Calendula for Android's Material 3
  Expressive grammar and design tokens:
  - Extracted desktop UI surfaces from `Main.kt` into focused modules (`Theme.kt`,
    `DesignTokens.kt`, `AppBar.kt`, `Drawer.kt`, `WeekDay.kt`, `Month.kt`,
    `Agenda.kt`, `Inspector.kt`, `Components.kt`, `Chrome.kt`).
  - Bundled Apache-2.0 Roboto (`Regular`, `Medium`, `Bold` in
    `desktop/src/main/resources/fonts/`, attributed in `NOTICE`) across all 15
    Material 3 type roles with `0.1.sp` `labelMedium`/`labelSmall` tracking, and
    applied dynamic-blue Light/Dark palettes (`#4C5E8B` / `#B0C6FF`) paired
    with vibrant F-Droid-matched event swatches (`harmonise = false` by default).
  - Replaced the persistent sidebar with an M3 navigation drawer (`16.dp` end
    corners), `"View"` and `"Calendars"` `22.dp`/`6.dp` grouped rows with
    account headers, `40.dp` circular `surfaceContainerHighest` glyph chips,
    read-only lock badges, and M3 checkboxes, `"Jump to date"`, and aligned
    appearance/CalDAV controls in the footer.
  - Added an Android-style flat top bar with a wrap-content clickable
    date-picker title, animated Today button/icon when today is out of view,
    search icon, tooltips, and tonal view pill cycling Month → Week → Day → Agenda.
  - Built a `16.dp` viewport-clipped Week/Day timeline container outside a
    `48.dp` transparent time gutter with `2.dp` `background` column gaps, an
    `8.dp` `secondaryContainer` week number badge, `28.dp` date slots, `20.dp`
    multi-day all-day continuation bars, `06:39`–`22:00` initial scroll framing,
    midnight timed-block continuation cuts, and a centered `8.dp` primary now-line.
  - Upgraded Month view with `12.dp` rounded cells (`2.dp` gaps), `22.dp` day
    numbers (`primary` circle on today, animated `1.5.dp` primary outline on
    selected non-today), full-width `20.dp` event pills, and up to 5 pills plus
    deduplicated `6.dp` colored overflow dots and `+N`.
  - Redesigned Agenda rows to centered `22.dp`/`6.dp` grouped day cards
    (`64.dp` minimum height) with `6x36.dp` accent bars, wall-clock today
    headers, and an interactive range selector (`7`/`14`/`30`/`90` days).
  - Redesigned Event Detail, Edit, and Search as animated full-screen overlays
    with `headlineMedium` SemiBold titles over `48x3.dp` accent bars, `22.dp`
    grouped `surfaceContainer` cards, frameless editor inputs, `16.dp` rounded
    dropdown menus, and grouped search result rows.
  - Added desktop polish: cursor-anchored `16.dp` rounded right-click context
    menus on events and empty slots/cells, pill vertical scrollbars across
    scrolling panes, password visibility toggle and keyboard navigation in the
    CalDAV dialog, keyboard shortcuts (`Esc`, `Alt+Left`/`Right`, `PageUp`/`Down`,
    `Ctrl+F`, `Ctrl+N`), and `640x520` minimum window size with application icon.
  - Populated the sample dataset to match the F-Droid preview calendars and week/month.
- README and synchronization docs now distinguish core protocol support from
  the desktop's sample fallback, on-demand sync integration, and remaining
  account/authentication limitations.
- Account setup supports server origin and HTTP Basic credentials without
  storing the password in the app database or preferences.
- Theme fallback tokens, launcher mark, calendar swatches, and Oklch event tones
  now follow Calendula for Android's upstream identity rather than the earlier
  prototype palette.
- The desktop applies a complete slate-blue surface palette and preserves
  Calendula's published calendar hues in event blocks.
- Week and day timelines now position blocks by minute, show time ranges where
  space allows, and place overlapping events side by side.
- Event blocks scale their title and time text to the width of their lane, so
  overlapping and narrow-window events truncate cleanly instead of breaking
  words apart.
- Demo calendars use the blue, green, and orange hues shown in the Android
  reference screens.

### Fixed

- Dark appearance now applies readable foreground tokens across the window.
- Week and month grids use the user's locale for the first day of the week.
- Month view shows compact, calendar-colored event dots; Agenda shows a
  date-bounded upcoming range.
- Timed events no longer snap to the start of an hour or obscure another event
  that overlaps the same time.

### Removed

- Quickshell Notification Center IPC integration and its parity-harness `qs`
  stub.
- Debian installer packaging. The portable artifact is now a single-file
  AppImage.
- CI workflows, version tags, and release notes. The project is developed and
  checked locally for now.
