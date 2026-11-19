# Changelog

All notable changes to Calendula Desktop are documented here. This project
follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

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
- Desktop sidebar integration for cached events, on-demand CalDAV discovery,
  test-collection event queueing, and manual sync.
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

### Changed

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

## [0.1.0] - 2026-11-19

First published prototype. The desktop can read and write the isolated
`calendula-test` CalDAV collection; recurrence and reminder editing, background
sync, and the conflict-resolution UI are still pending. See
[docs/releases/0.1.0.md](docs/releases/0.1.0.md) for validation evidence and
known limitations.
