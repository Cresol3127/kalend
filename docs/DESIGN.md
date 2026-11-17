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
- Keyboard-first navigation and efficient use of horizontal space.
- Material 3 Expressive typography, shape, color, and motion.

## Modules

- `desktop/`: Compose Multiplatform Desktop UI, window integration, and native
  Linux packaging.
- `core/`: platform-independent event domain, local persistence, CalDAV
  protocol, iCalendar parsing/serialization, and synchronization.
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

## Current prototype status

The desktop shell is interactive but its events are sample data. CalDAV
discovery, event persistence, CRUD, recurrence editing, and reminders remain
roadmap work. The design document is intentionally the source for UI review;
update it when changing the primary navigation model.
