# Redesign decision: Android-parity Material 3 Expressive

Status: completed, 2026-11-24. Reference: Calendula for Android v2.24.2
(F-Droid), with the pinned `upstream/calendula` tree (v2.23.0) as the
source-level reference and the official store screenshots as the visual target.

## Decision

Calendula Desktop adopts the Android app's **shell, visual grammar, and design
tokens**, not a desktop-specific sidebar layout. Every width uses the same
navigation model as the phone:

- a modal navigation drawer opened by the hamburger;
- a full-width calendar canvas with no docked panels;
- a rounded-square FAB for event creation;
- full-screen detail, edit, and search surfaces with their own top bars.

The result is a laptop-sized rendering of the Android information architecture.
Behaviour, CalDAV safety rules, and tests are unchanged.

## Design tokens

- **Color**: dynamic-blue Light/Dark schemes sampled to match the F-Droid store
  screenshots (`#4C5E8B` primary / `#FAF8FE` background / `#EDEDF6`
  `surfaceContainer` in Light; `#B0C6FF` primary / `#0D0E12` background /
  `#17191F` `surfaceContainer` in Dark), with System (GTK), Light, and Dark
  modes.
- **Event tones**: the published Calendula swatches (Work `#3C74C8`, Personal
  `#35A06A`, Family `#E8743B`, Birthdays `#C94F8E`, Fitness `#9455B8`,
  Holidays `#19938C`, and the remaining palette entries) painted through the
  upstream event-tone helper with raw, vibrant containers and contrast-matched
  text (`harmonise = false` on fills), while surface accents (`Agenda` bars,
  overflow dots, calendar chips, detail underlines) soften in Dark mode for
  readability on `#17191F`.
- **Typography**: bundled Apache-2.0 Roboto (`Regular`, `Medium`, `Bold` in
  `desktop/src/main/resources/fonts/`, attributed in `NOTICE`) across all 15
  Material 3 type roles, with `labelMedium` and `labelSmall` tracking tightened
  to `0.1.sp` (matching upstream `ui/theme/Type.kt`), plus `LineHeightStyle`
  outer-leading trim on compact chips.
- **Shape**:
  - event chips and month bars: `4.dp` radius, squared on cut edges;
  - month cells: `12.dp` on `surfaceContainer` (`surfaceContainerLow` outside
    the current month, `primaryContainer` at 45% alpha over `surfaceContainer`
    on today);
  - grouped rows (agenda, drawer, search, detail/editor cards): `22.dp` outer
    corners, `6.dp` inner corners for contiguous grouped items (`2.dp` gap);
  - timeline container: `16.dp` rounded viewport clipping the scrolled grid;
  - drawer sheet and popup/context menus: `16.dp` rounded corners (`surfaceContainerHigh` on menus);
  - tooltips: `12.dp` rounded `PlainTooltip`;
  - top-bar view pill, title button, and dialog action buttons: `MaterialTheme.shapes.large`;
  - calendar identity chip: `40.dp` circle on `surfaceContainerHighest` with a
    tinted filled `CalendarMonth` glyph (`22.dp`);
  - FAB: `56.dp` rounded square, `16.dp` corners.
- **Motion**: standard Material 3 motion scheme (`MotionScheme.standard()`),
  driving `MaterialTheme.motionScheme.defaultEffectsSpec()` cross-fades across
  view switches, screen overlays, editor/detail mode switches, and top-bar
  state changes.

## Screen anatomy

- **Top bar**: flat surface, no elevation. Hamburger, wrap-content clickable
  view-dependent title with animated dropdown chevron (hidden in Agenda) opening
  a shared scrollable `DatePickerDialog`, animated Today button/icon when
  today is outside the current view range, search icon, and a tonal view pill
  that cycles Month → Week → Day → Agenda. Tooltips label all icon buttons and
  the view pill.
- **Drawer**: `"View"` grouped rows (`Week`, `Day`, `Agenda`, `Month`),
  `"Jump to date"`, `"Settings"`, `"Calendars"` grouped by account with `40.dp`
  circular glyph chips, read-only lock indicators, and M3 checkboxes, and a
  compact CalDAV status + sync button footer, paired with a pill-shaped vertical
  scrollbar.
- **Settings**: responsive full-screen overlay (`Ctrl+,` or drawer `"Settings"`).
  Wide windows (`≥ 840.dp`) center a `1040.dp` container with a `280.dp`
  category rail and a `720.dp` settings pane; narrow windows collapse to the
  Android-style category hub → detail flow. Sections cover Appearance (including
  System GTK `@define-color` palette syncing), Views, Event form, Sync &
  notifications, Calendars, and About, with immediate preference persistence.
- **Week/Day**: `48.dp` transparent time gutter outside a `16.dp` viewport-clipped
  rounded timeline container with `2.dp` `background` column gaps, an `8.dp`
  rounded week number badge in `secondaryContainer`, `28.dp` date slots
  (`primaryContainer` circle on today), and `20.dp` all-day continuation bars.
  The 24-hour timeline opens framed at `06:39`–`22:00` (`7 AM` unclipped),
  positions blocks by minute with overlap lanes and midnight continuation cuts,
  supports 250 ms press-and-hold 15-minute drag-to-reschedule (with floating
  preview, edge auto-scroll, `Esc`/right-click cancel, and popup block on
  recurring occurrences), and renders a centered `8.dp` primary now-line dot.
  Day view supports multi-day timed and all-day events and matches the `48.dp`
  gutter alignment.
- **Month**: a five- or six-week grid of `12.dp` rounded cells (`2.dp` gaps),
  `22.dp` day numbers (`primary` circle with bold `onPrimary` text on today,
  animated `1.5.dp` primary outline on selected non-today), full-width `20.dp`
  event pills with start times (`9:30 AM Team standup`) or all-day titles, and
  up to 5 pills plus deduplicated colored overflow dots (`6.dp`) and `+N`.
- **Agenda**: centered `840.dp` max-width list with range heading, interactive
  range selector (`7 days`, `14 days`, `Next 30 days`, `90 days`), blue
  wall-clock today header (`MutedInk` for other days), and `22.dp`/`6.dp`
  grouped day cards (`64.dp` minimum height) with `6x36.dp` accent bars.
- **Detail & Editor**: full-screen animated overlay. Detail shows the title in
  `headlineMedium` SemiBold over a `48x3.dp` accent bar, followed by `22.dp`
  grouped `surfaceContainer` cards. Editor uses frameless inputs, a clipped
  `22.dp` calendar picker card opening a `16.dp` rounded menu with calendar
  chips and checkmark, working local reminder presets (hidden on CalDAV events),
  and a `MaterialTheme.shapes.large` Save button.
- **Search**: full-screen with a back arrow, an always-focused rounded search
  field, calendar-visibility filtering, and `22.dp`/`6.dp` grouped result rows
  centered up to `840.dp`. Closing search clears the query cleanly and does not
  filter the calendar canvas.
- **Desktop interactions**: cursor-anchored `16.dp` rounded right-click context
  menus on event cards/rows (`View details`, `Edit`, `Duplicate`, `Delete`) and
  empty day cells/slots (`New event` at clicked date/time), password visibility
  toggle and Enter-to-submit in the CalDAV account dialog, subtle vertical
  scrollbars across all scrolling panes, `640x520` minimum window size with
  application icon, and keyboard shortcuts (`Esc` to close overlays/drawer/drag,
  `Alt+Left`/`PageUp` and `Alt+Right`/`PageDown` to step dates, `Ctrl+F` to
  search, `Ctrl+N` for a new event, `Ctrl+,` for settings, `Ctrl+Enter` to save
  in the editor).

## Scope of this pass

In scope: theme tokens + System (GTK) palette sync, all four calendar views,
15-minute drag-to-reschedule (with recurring occurrence popup block), top bar,
drawer, FAB, responsive two-pane Settings screen, full-screen
detail/edit/search, agenda rows, and the demo fixture.

Out of scope: 3-day view, recurrence editing/splitting, reminder scheduling,
event duration resize handles, month view style switching, and OAuth.

## Implementation shape

`desktop/src/main/kotlin/de/cresol/calendula/Main.kt` holds the app state,
session, shared models, shell, and CalDAV save/delete flow. Surfaces are split
into `Theme.kt`, `DesignTokens.kt`, `AppBar.kt` (top bar + search), `Drawer.kt`,
`WeekDay.kt`, `Month.kt`, `Agenda.kt`, `Inspector.kt`, `Components.kt`, and
`Chrome.kt`.
