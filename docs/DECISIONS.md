# Architecture decision records

## ADR 0001 — Kotlin and Compose Multiplatform Desktop

**Status:** accepted

Use Kotlin/JVM and Compose Desktop to reuse the visual and domain language of
the source app while shipping a native Linux desktop window. Start with JDK 21
and test under Linux X11/XWayland, using a private high-numbered Xvfb display
for GUI parity checks; revisit Wayland-native AWT only as a separate
experiment.

## ADR 0002 — Independent desktop reimplementation

**Status:** accepted

The upstream Android app depends on Android `CalendarContract` and intentionally
does not implement CalDAV. The desktop project therefore implements its own
CalDAV transport, local store, and sync engine. The upstream repository is a
pinned submodule for behavior and attribution, not a build dependency.

## ADR 0003 — Laptop navigation

**Status:** superseded by [REDESIGN.md](REDESIGN.md). The following describes the original prototype.

Keep calendars visible in a left sidebar, switch Day/Week/Month/Agenda in the
main canvas, and use a docked right inspector for event details. Do not copy
the phone's full-screen editor/navigation stack as the desktop default.

## ADR 0004 — Fail-closed CalDAV tests

**Status:** accepted

Integration tests may mutate only the explicitly provisioned
`calendula-test` collection. Existing user collections remain read-only in all
development workflows. Back up and verify before any user-data write.
