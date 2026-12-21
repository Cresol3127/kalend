# Design and architecture

## Product direction

Calendula Desktop is a laptop-first companion inspired by the Android
Calendula application's calm, color-coded, calendar-centric workflow. It is a
separate desktop reimplementation, not an official upstream port.

The current interaction model is described in [REDESIGN.md](REDESIGN.md).

- A navigation drawer, a full-width calendar and a floating **New event** action.
- Month, Week, multi-day, Day and Agenda views down to a 360 × 320 dp window.
- Full-screen event details, editor, search and settings.
- Keyboard-first navigation and efficient use of horizontal space.
- Material 3 Expressive typography, shape, color, and motion.
- Persisted System (GTK), Light, and Dark appearance modes.
- Calendula Desktop's slate-blue fallback theme, launcher mark, calendar swatches, and
  event-tone rules are adapted from the pinned Android source; they are not a
  new desktop palette.

## Modules

- `desktop/`: Compose Multiplatform Desktop UI, window integration, and native
  Linux packaging.
- `core/`: platform-independent event domain, SQLite calendar/resource cache,
  durable outbox, CalDAV protocol, and iCalendar parsing/serialization.
- `upstream/calendula/`: read-only behavioral and attribution reference at
  upstream tag `v2.23.0`, matching the analyzed APK version.

The UI should depend on core interfaces rather than issuing HTTP or SQL
operations directly. Sync and storage must remain independently testable.

## Event model invariants

- Timed events preserve an IANA timezone and must have positive duration.
- All-day events use date-only, half-open intervals: start inclusive, end
  exclusive. Do not encode all-day events as midnight in the viewer's zone.
- Remote edits are guarded by ETag/sequence snapshots. A stale write becomes
  a visible conflict; it is never silently overwritten.
- Recurrence operations must distinguish one occurrence, this-and-following,
  and the entire series.

## Interaction and motion

View changes use short transitions. Full-screen destinations slide into place
and selected controls animate size. To keep navigation responsive,
respect reduced-motion preferences when platform support is available and keep
short transitions around 150–250 ms.

## Color and theme source

The light/dark fallback role tokens, Oklch conversion, and calendar swatch hues
follow the pinned Calendula Android source at `upstream/calendula`. Desktop
surfaces use the reference app's Material 3 container roles. System mode
follows the Linux desktop appearance setting. Event blocks preserve the source
calendar hue and choose contrasting ink; small calendar markers use the same hue.

Week, multi-day and day grids use a full 24-hour timeline. Events are
clipped to each day and visible range, then placed in the minimum number of
side-by-side lanes needed by each overlap cluster. Event height follows its
actual duration, with a minimum tap target for very short events.

## Current prototype status

The desktop shell still uses sample events when no local cache is available.
Cached events load from SQLite on startup. Sync runs automatically or on
demand. The app supports writes to writable calendars; integration tests have
stricter limits described in [SYNC.md](SYNC.md). HTTP Basic passwords live in
Linux Secret Service. The editor supports reminder offsets and new event
recurrence presets. OAuth, series editing and alarm delivery remain future work.
