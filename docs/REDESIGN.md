# Redesign decision: Android-parity Material 3 Expressive

The original visual reference was Calendula for Android 2.23.0 in Waydroid.
The [current source comparison](PARITY.md) uses `upstream/calendula` at v2.27.0.

## Decision

Calendula Desktop uses the Android app's navigation model at every width:

- a modal navigation drawer opened by the hamburger;
- a full-width calendar canvas with no docked panels;
- a rounded-square FAB for event creation;
- full-screen detail, edit, and search surfaces with their own top bars.

The result is a laptop-sized rendering of the Android information architecture.
The CalDAV safety rules apply at every window size.

## Design tokens

- **Color**: static Android 2.23.0 roles with dynamic colour disabled:
  Light `#3B5364` primary / `#FBFCFE` background; Dark `#A3CBE2` primary /
  `#101316` background. System (GTK) can read a desktop palette.
- **Event tones**: the published Calendula swatches (Work `#3C74C8`, Personal
  `#35A06A`, Family `#E8743B`, Birthdays `#C94F8E`, Fitness `#9455B8`,
  Holidays `#19938C`, and the remaining palette entries) painted through the
  upstream event-tone helper with raw, vibrant containers and contrast-matched
  text. Appearance controls whether to harmonise calendar colours.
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
  a shared `DatePickerDialog`, a search icon and a tonal view button cycling
  Month → Week → 3 days (configurable) → Day → Agenda. Today floats above the
  create button when away from today, or can appear in the toolbar.
- **Drawer**: `360.dp` sheet with grouped views in the same order, Jump to date,
  account groups, calendar visibility, Hide in Month view and Settings.
- **Settings**: responsive full-screen overlay (`Ctrl+,` or drawer `"Settings"`).
  Wide windows (`≥ 840.dp`) center a container up to `1080.dp` with a `304.dp`
  category rail and a `720.dp` settings pane; narrow windows collapse to the
  Android-style category hub → detail flow. Sections cover Appearance (including
  System GTK `@define-color` palette syncing), Views, New event form,
  Notifications (including CalDAV), Calendars, Backup & restore, and About.
- **Week, multi-day and Day**: `48.dp` transparent time gutter outside a `16.dp` viewport-clipped
  rounded timeline container with `2.dp` `background` column gaps, an `8.dp`
  rounded week number badge in `secondaryContainer`, `28.dp` date slots
  (`primaryContainer` circle on today), and `20.dp` all-day continuation bars.
  The 24-hour timeline opens centered on noon,
  positions blocks by minute with overlap lanes and midnight continuation cuts,
  supports 250 ms press-and-hold 15-minute drag-to-reschedule (with floating
  preview, edge auto-scroll, `Esc`/right-click cancel, and popup block on
  recurring occurrences), and renders a centered `8.dp` primary now-line dot.
  Day view supports multi-day timed and all-day events and matches the `48.dp`
  gutter alignment.
- **Month**: a rounded grid with `22.dp` date slots. Split mode shows event
  dots and an overflow count above a draggable day panel. The expanded grid
  uses event bars when they fit. At 1120 dp of available calendar width or
  more, the day panel sits to the right of the grid regardless of height.
- **Agenda**: full-width list with range heading, interactive
  range selector (Today, This week, This month, Next 7 days, Next 30 days or Custom),
  a highlighted today header and `22.dp`/`6.dp`
  grouped day cards (`72.dp` minimum height) with `6x36.dp` accent bars.
- **Detail & Editor**: full-screen animated overlay. Detail shows the title in
  `headlineMedium` over a `48x3.dp` accent bar and `surfaceContainerHigh`
  cards. Editor uses frameless inputs and anchored menus for reminder and
  repeat presets, availability, status and visibility. Calendar, time zone,
  colour and guests have dedicated pickers.
- **Search**: full-screen with a back arrow, a focused search
  field, calendar-visibility filtering, and `22.dp`/`6.dp` grouped result rows
  spanning the content width. Closing search clears the query cleanly and does not
  filter the calendar canvas.
- **Desktop interactions**: cursor-anchored `16.dp` rounded right-click context
  menus on event cards/rows (`View details`, `Edit`, `Duplicate`, `Delete`) and
  empty day cells/slots (`New event` at clicked date/time), password visibility
  toggle and Enter-to-submit in the CalDAV account dialog, subtle vertical
  scrollbars across scrolling panes, `360 × 320 dp` minimum window size with
  application icon, and keyboard shortcuts (`Esc` to close overlays/drawer/drag,
  `Alt+Left`/`PageUp` and `Alt+Right`/`PageDown` to step dates, `Ctrl+F` to
  search, `Ctrl+N` for a new event, `Ctrl+,` for settings, `Ctrl+Enter` to save
  in the editor).

## Scope of this pass

In scope: theme tokens + System (GTK) palette sync, all five calendar views,
15-minute drag-to-reschedule (with recurring occurrence popup block), top bar,
drawer, FAB, responsive two-pane Settings screen, full-screen
detail/edit/search, agenda rows, and the demo fixture.

Out of scope: editing/splitting existing series, reminder delivery,
event duration resize handles and OAuth.

## Implementation shape

`desktop/src/main/kotlin/de/cresol/calendula/Main.kt` holds the app state,
session, shared models, shell, and CalDAV save/delete flow. Surfaces are split
into `Theme.kt`, `DesignTokens.kt`, `AppBar.kt` (top bar + search), `Drawer.kt`,
`WeekDay.kt`, `Month.kt`, `Agenda.kt`, `Inspector.kt`, `Components.kt`, and
`Chrome.kt`.
