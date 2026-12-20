# Design and architecture

## Product direction

Calendula Desktop is a laptop-first companion inspired by the Android
Calendula application's calm, color-coded, calendar-centric workflow. It is a
separate desktop reimplementation, not an official upstream port.

The desktop UI prioritizes:

- A persistent calendar sidebar and a compact month navigator.
- A wide Day/Week/Month/Agenda canvas.
- A docked event inspector that keeps context visible while editing.
- A split-style **New event** action rather than a floating action button.
- A compact, drawer-navigated shell below 1120 dp; timed events retain exact
  minute positions and use side-by-side lanes when they overlap.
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

View changes use a short fade/scale transition. The inspector slides in from
the side with a low-bounce spring, and selected controls/content animate size
instead of jumping. Motion should clarify state changes, not delay them:
respect reduced-motion preferences when platform support is available and keep
short transitions around 150–250 ms.

## Color and theme source

The light/dark fallback role tokens, Oklch conversion, and calendar swatch hues
follow the pinned Calendula Android source at `upstream/calendula`. Desktop
surface/container roles are explicitly filled from the same slate-blue identity,
so Material defaults do not introduce an unrelated lavender palette. System mode
follows the Linux desktop appearance setting. Event blocks preserve the source
calendar hue and choose contrasting ink; small calendar markers use the same hue.

Week and day grids use a minute-based timeline from 08:00 to 20:00. Events are
clipped to each day and visible range, then placed in the minimum number of
side-by-side lanes needed by each overlap cluster. Event height follows its
actual duration, with a minimum tap target for very short events.

## Current prototype status

The desktop shell still uses sample events when no local cache is available.
Its sidebar CalDAV action is wired to on-demand discovery/read and one-shot
outbox sync; cached events load from SQLite on startup. A basic event editor
supports title, date/time, all-day, calendar selection for local/new events,
location, and notes. Remote writes are restricted to the explicit development
collection, and stale event edits are rejected before queueing. Account
configuration and HTTP Basic credentials are supported, with passwords stored
through Linux Secret Service. OAuth, automatic sync scheduling,
conflict-resolution UI, recurrence editing, and reminder editing remain roadmap
work. The design document is intentionally the source for UI review; update it
when changing the primary navigation model.
