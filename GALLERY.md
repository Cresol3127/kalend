<div align="center">

<h1>Screenshot gallery</h1>

<p>Calendula Desktop on a Linux laptop, running against a throwaway demo calendar.<br>
The people, events, and <code>example.invalid</code> address are made up.</p>

<p><a href="README.md">Back to README</a></p>

</div>

Each picture has a light and a dark capture. GitHub picks one to match your
current theme, so if you switch between light and dark mode the gallery follows
along. The app has its own **Settings → Appearance** choice too: Light, Dark, or
System (GTK).

## Month

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/month-dark.png">
  <img src="docs/screenshots/month-light.png" alt="Month view with colored event pills and the selected day's agenda below" width="100%">
</picture>

The month grid keeps event pills compact, with colored overflow dots for busy
days. The panel underneath shows the selected day's agenda and can be dragged
open or collapsed.

## Week

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/week-dark.png">
  <img src="docs/screenshots/week-light.png" alt="Week timeline with timed events and overlapping events in separate lanes" width="100%">
</picture>

The week timeline places timed events by minute rather than snapping them to
hour slots. Events that overlap share the column in separate lanes.

## Day

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/day-dark.png">
  <img src="docs/screenshots/day-light.png" alt="Single day timeline with timed events spread across the day" width="100%">
</picture>

A single day gets the full width, which leaves plenty of room for longer event
titles and their time ranges.

## Agenda

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/agenda-dark.png">
  <img src="docs/screenshots/agenda-light.png" alt="Agenda view listing upcoming events grouped under centered day headings" width="100%">
</picture>

Agenda groups upcoming events under day headings and lets you switch the range
without leaving the screen.

## Event details

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/event-detail-dark.png">
  <img src="docs/screenshots/event-detail-light.png" alt="Event details for a design review, including time, calendar, location, description, guest, and reminder" width="100%">
</picture>

Event details bring the time, calendar, location, description, guests, and
reminders together in one full-screen view, with actions for duplicating,
editing, and deleting.

## New event

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/new-event-dark.png">
  <img src="docs/screenshots/new-event-light.png" alt="New event form with title, all-day switch, start and end times, calendar, location, and description" width="100%">
</picture>

The new-event form opens with sensible start and end times for the chosen
calendar. Less common fields stay tucked behind **More fields** until you need
them.
