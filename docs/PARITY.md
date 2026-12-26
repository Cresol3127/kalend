# Calendula Desktop parity inventory

Reference: Calendula for Android **v2.27.0** (`upstream/calendula`, commit
`ca1236fa`), including `floret-kit` `da968ebf` and nested `floret-core`
`fc5d99a7`. Desktop lives in `desktop/` and `core/`. Status values:

- **same** — verified against the upstream implementation at v2.27.0.
- **different** — implemented on desktop, but layout, wording, behaviour or
  mechanism differs from Android.
- **missing** — upstream feature has no desktop equivalent yet.
- **Android-only** — intentionally out of scope for desktop (allowed
  differences: system calendar provider, notifications, widgets, home screen).
- **unverified** — cannot be checked visually here (no Waydroid/APK).

Baseline `./gradlew clean check` at the start of parity work: **passed**
(`BUILD SUCCESSFUL`, core and desktop tests and ktlint all green).

## Screens and navigation

| Upstream file | Desktop file | Status | Notes |
| --- | --- | --- | --- |
| `ui/RootScreen.kt` | `desktop/.../Main.kt` | different | Root navigation exists; no Android permission flow. |
| `ui/CalendarHost.kt` | `desktop/.../Main.kt` | different | Compose host with drawer, top bar and views; shares single-window state. |
| `ui/CalendarHostViewModel.kt` | `desktop/.../DesktopCalendarSession.kt` | different | CalDAV + SQLite session instead of Android provider repository. |
| `ui/month/MonthScreen.kt` | `desktop/.../Month.kt` | different | Pages, Continuous, Dense, Split and Pop-up implemented. Split places the day panel to the right at 1120 dp of available calendar width and above, or below when it fits on narrower screens. Month drag still missing. |
| `ui/month/MonthViewStyle.kt` | `desktop/.../Preferences.kt`, `Settings.kt`, `Month.kt` | same | All five styles (Pages, Scrolling months, Seamless weeks, Split, Pop-up) with upstream labels. The Split summary describes both desktop panel positions. |
| `ui/month/MonthDayPopup.kt` | `desktop/.../Month.kt` | different | Pop-up card over the month grid lists a day's events with edit/create actions. |
| `ui/month/MonthDrag.kt` | `desktop/.../Month.kt` | missing | Dragging events in Month missing. |
| `ui/month/MonthChipGeometry.kt` | `desktop/.../Month.kt` | different | Approximated chip layout. |
| `ui/month/MonthChipTime.kt` | `desktop/.../Month.kt` | different | Start-time labels exist, setting wiring partial. |
| `ui/month/MonthStylePreview.kt` | `desktop/.../CalendarPreview.kt` | different | Scaled Month views with isolated example events. Split uses the same panel placement as the calendar at the current window width. |
| `ui/month/MonthMorph.kt` | `desktop/.../Motion.kt` | different | Motion approximated. |
| `ui/week/WeekScreen.kt` | `desktop/.../WeekDay.kt` | different | Day/Week/Multi-day timeline; trackpad/swipe paging, Fit whole day, visible hours and Ctrl+scroll zoom implemented. |
| `ui/week/ColumnGeometry.kt` | `desktop/.../TimedEventPlacement.kt` | different | Column overlap geometry implemented separately. |
| `ui/week/DayCountPinch.kt` | — | missing | Multi-day pinch count; desktop has setting only. |
| `ui/week/WeekPaging.kt` | `desktop/.../WeekDay.kt` | different | Trackpad horizontal scroll and horizontal drag page week/day/multi-day timelines; no Compose pager. |
| `ui/week/TimelineActions.kt` | `desktop/.../TimelineDrag.kt` | different | Drag-to-move/resize exists, including scoped recurring reschedules via a scope prompt. |
| `ui/week/WeekViewPreview.kt` | — | missing | Preview not ported. |
| `ui/agenda/AgendaScreen.kt` | `desktop/.../Agenda.kt` | different | Forward multi-day agenda implemented. |
| `ui/agenda/AgendaRange.kt` | `desktop/.../AgendaRange.kt` | same | Range model matches upstream values. |
| `ui/agenda/AgendaRows.kt` | `desktop/.../Agenda.kt` | different | Row visuals approximate Android; past-event handling partial. |
| `ui/agenda/AgendaViewPreview.kt` | — | missing | Preview not ported. |
| `ui/detail/EventDetailScreen.kt` | `desktop/.../Inspector.kt` | different | Detail + editor combined; many fields present. |
| `ui/detail/InvitationResponseCard.kt` | — | missing | Guest accept/maybe/decline response UI missing. |
| `ui/detail/PhoneLinks.kt` | — | missing | Phone links in description not detected. |
| `ui/detail/WebLinks.kt` | `desktop/.../Inspector.kt` | different | Web links partially handled. |
| `ui/edit/EventEditScreen.kt` | `desktop/.../Inspector.kt` | different | Editor is full-screen; scoped recurring save and conflict dialogs present; dedicated deleted-gone dialog missing. |
| `ui/edit/WhenCard.kt` | `desktop/.../Inspector.kt` | different | Schedule card approximated. |
| `ui/search/SearchScreen.kt` | `desktop/.../SearchScreen.kt` | different | Search with selection; no batch delete with partial results UI. |
| `ui/calendars/CalendarsScreen.kt` | `desktop/.../Settings.kt` | different | Local calendars listed under "Your calendars" with create/edit/delete dialog (name, palette colour, description, delete confirmation); synced CalDAV calendars grouped separately. Calendar groups are editable here; custom hex colour picker and hidden views remain partial. |
| `ui/calendars/CalendarGroupsUi.kt` | `desktop/.../CalendarGroupsUi.kt`, `CalendarGroups.kt` | different | Create, edit and delete named calendar groups in Settings; grouped by calendar owner and resolved by id or owner/name, persisted in desktop preferences. |
| `ui/calendars/BackupScreen.kt` | `desktop/.../BackupScreen.kt` | different | ICS export/restore, automatic backup and copy events between calendars exist; settings JSON export/import missing. |
| `ui/calendars/CopyEventsScreen.kt` | `desktop/.../CopyEventsUi.kt`, `CalendarCopy.kt` | different | Pick source and writable target, copy recurrence sets as groups, skip duplicate UIDs and cancelled series/occurrences, show progress, cancel/retry and copy-more states; the run is scoped to the open screen rather than a ViewModel. |
| `ui/calendars/SettingsBackupSection.kt` | `desktop/.../BackupScreen.kt` | missing | Settings JSON export/import missing. |
| `ui/imports/ImportScreen.kt` | `desktop/.../BackupScreen.kt` | different | Import/restore exists; dedup summary and warnings partial. |
| `ui/settings/SettingsScreen.kt` | `desktop/.../Settings.kt` | different | Two-pane hub covers Appearance, Views, Event form, Notifications, Calendars, Language, Licenses. |
| `ui/settings/AppearanceSettings.kt` | `desktop/.../Settings.kt` | different | Theme, GTK, bundled/custom fonts present in dropdown rows; no full-screen font picker/specimen, soften colors, app name/icon, dynamic color Android-only. |
| `ui/settings/ViewsSettings.kt` | `desktop/.../Settings.kt` | different | Default view, week start, time format, multi-day, timeline scale, visible hours (From/Until), hour grid, month style present; hidden/order/past events partial. |
| `ui/settings/MonthViewStylePicker.kt` | `desktop/.../MonthStylePreview.kt`, `Settings.kt` | different | Full-screen picker with preview beside the summary and choices from 900 dp, stacked below that width. |
| `ui/settings/EventFormSettings.kt` | `desktop/.../Settings.kt` | different | Field visibility, focus, default calendar/duration, per-calendar durations, event templates, + menu picker and Quick add bar preferences present. |
| `ui/settings/NotificationSettings.kt` | `desktop/.../NotificationSettings.kt` | different | Reminders, per-calendar defaults, snooze, reliable delivery; daily digest and fixed-time reminders partial; Android channels absent. |
| `ui/settings/CalendarReminderSettings.kt` | `desktop/.../NotificationSettings.kt` | different | Per-calendar overrides exist. |
| `ui/settings/SpecialDatesSettings.kt` | `SpecialDatesSettings.kt` | different | Contact special-dates settings with enable/type switches, title-format dialogs, all-day reminder picker, show-year toggle, sync-now, vCard file picker and disable confirmations; reads local vCard files instead of Android contacts permission. |
| `ui/settings/TaskSettings.kt` | — | missing | Tasks integration missing (Android task provider is platform-specific). |
| `ui/settings/WidgetSettings.kt` | — | Android-only | Home-screen widgets. |
| `ui/settings/WeekStartPicker.kt` | `desktop/.../Settings.kt` | same | Automatic + seven weekdays. |
| `ui/tasks/QuickAddBar.kt` | `desktop/.../QuickAddUi.kt` | different | One-line quick-add bar with live date/time/range and calendar chips, Enter/tick direct save and expand to editor; parser ported to core. Android task lists are provider-specific and remain desktop-absent. |
| `ui/tasks/TaskEditScreen.kt` | — | missing | Tasks not implemented. |
| `ui/tasks/TaskCheck.kt` | — | missing | Task check UI not implemented. |
| `ui/onboarding/OnboardingSteps.kt` (`OnboardingPlan.kt`) | `desktop/.../Onboarding.kt`, `OnboardingUi.kt` | different | Portable steps CALENDARS, REMINDERS, BACKUP, VIEW, MONTH_STYLE and DONE run as a full-screen first-launch wizard with per-step progress, back navigation that re-asks the previous step, and persisted answers; Android-only permission, hidden-system-calendar and provider visibility steps are omitted. |
| `ui/onboarding/BackupStep.kt` | `desktop/.../OnboardingUi.kt` | different | Offers automatic backups when only local writable calendars exist, chooses a folder through the desktop portal and enables the normal auto-backup setting; no Android document-tree URI. |
| `ui/onboarding/CalendarsStep.kt` | `desktop/.../OnboardingUi.kt`, `Settings.kt` | different | Reuses the local calendar editor, shows a created-calendar confirmation, offers CalDAV settings and skip; no DAVx5 link or system provider result. |
| `ui/onboarding/ReminderStep.kt` | `desktop/.../OnboardingUi.kt` | different | Explains reminder delivery and may turn the reminders preference on or off; no Android notification permission request. |
| `ui/onboarding/ViewStep.kt` | `desktop/.../OnboardingUi.kt`, `CalendarPreview.kt` | different | Setup uses two columns from 900 dp, with a centered completion screen. Default view and Month style show scaled calendar views beside the choices on wide windows and above them on small windows. |
| `ui/onboarding/VisibilityStep.kt` | — | Android-only | Hidden-system-calendar prompt is Android provider specific. |
| `ui/onboarding/DoneStep.kt` | `desktop/.../OnboardingUi.kt` | different | Closing screen with the branded desktop mark, check badge and Open my calendar action that stores completion. |
| `ui/licences/LicencesScreen.kt` | `desktop/.../OpenSourceLicenses.kt` | same | License rows and third-party notices matched previously. |
| `ui/reminders/ReminderAlertScreen.kt` | `desktop/.../ReminderDelivery.kt` | different | Linux notification delivery instead of full-screen activity. |
| `ui/crash/CrashReportActivity.kt` | `desktop/.../CrashReportDialog.kt` | different | Desktop crash dialog with clipboard report. |
| `ui/theme/Theme.kt` | `desktop/.../Theme.kt` | different | Portable GTK palette allowed instead of dynamic color. |
| `ui/theme/Color.kt` | `desktop/.../CalendulaColors.kt` | different | Palette ported but drift possible; light/dark unverified visually. |
| `ui/theme/Type.kt` | `desktop/.../TypographyTest.kt`, `DesignTokens.kt` | different | Headings/body font roles present. |
| `ui/theme/Fonts.kt` | `desktop/.../Preferences.kt`, `CustomFonts.kt`, `DesignTokens.kt` | same | Built-in and per-role custom fonts resolved; picked font copied to app storage, validated, and stamped so re-import refreshes; missing/corrupt custom files fall back to system. |
| `ui/common/CalendarDrawer.kt` | `desktop/.../Drawer.kt` | different | Drawer views/settings/sync/calendar groups; toggle a group's calendars together with a tri-state checkbox; no tasks. |
| `ui/common/CalendarChrome.kt` | `desktop/.../AppBar.kt` | different | Top bar approximated. |
| `ui/common/CalendarView.kt` | `desktop/.../Main.kt` | different | View enum includes Multi-day on desktop. |
| `ui/common/ViewSwitcherPill.kt` | `desktop/.../AppBar.kt` | different | Approximated. |
| `ui/common/CalendarTitle.kt` | `desktop/.../AppBar.kt` | different | Month/title formatting present. |
| `ui/common/CalendarPager.kt` | `desktop/.../Main.kt` | different | Paging via buttons/keyboard plus swipe/trackpad on timelines; month still has no swipe pager. |
| `ui/common/CalendarDatePickerDialog.kt` | `desktop/.../Inspector.kt` | different | Desktop date pickers used. |
| `ui/common/TimePickerAlert.kt` | `desktop/.../Inspector.kt` | different | Time picker implementation differs. |
| `ui/common/TimeZonePicker.kt` | `desktop/.../Inspector.kt` | different | Time zone field exists; search/catalog parity partial. |
| `ui/common/RecurringScopeDialog.kt` | `desktop/.../Inspector.kt` | different | Scope dialog used for edit, move and delete; wording/option cards approximated. |
| `ui/common/EventMoveHost.kt` | `desktop/.../TimelineDrag.kt`, `Main.kt` | different | Cross-calendar move on save; timeline drag supports this/following/series scope prompts. Month drag still missing. |
| `ui/common/EventDrag.kt` | `desktop/.../TimelineDrag.kt`, `Month.kt` | different | Timeline drag exists; Month drag missing. |
| `ui/common/TimelineZoom.kt` | `desktop/.../TimelineScale.kt`, `WeekDay.kt` | different | Ctrl+scroll zoom anchored at the pointer with the same fill/max clamp as upstream pinch. |
| `ui/common/TimelineHours.kt` | `desktop/.../TimelineScale.kt`, `Settings.kt` | different | Range clamp, start-hour scroll, settings wording and options match; visual unverified. |
| `ui/common/TimelineScale.kt` | `desktop/.../TimelineScale.kt`, `Preferences.kt` | different | Fit whole day, Compact/Regular/Comfortable, Custom and FitHours scales with upstream hour heights. |
| `ui/common/EventSelectionHost.kt` | `desktop/.../SearchScreen.kt` | different | Search selection exists; timeline selection missing. |
| `ui/common/EventTemplateUi.kt` | `desktop/.../EventTemplateUi.kt` | different | Template editor/picker dialogs, field summaries, pin/recent ordering; templates persist in desktop preferences rather than upstream DataStore. |
| `ui/common/RecurrenceText.kt` | `desktop/.../RecurrenceText.kt` | same | Localized rule descriptions (interval, weekdays, monthly position, UNTIL/COUNT) and next-occurrence previews; custom rules outside the simple shape are described generically. |
| `ui/common/ReminderFormatting.kt` | `desktop/.../EditorReminder.kt` | different | Reminder labels approximated. |
| `ui/common/FixedTimeReminderUi.kt` | — | missing | Fixed-time reminders missing. |
| `ui/common/PastEvents.kt` | `desktop/.../Agenda.kt` | different | Past-event display incomplete. |
| `ui/common/ViewHiddenCalendars.kt` | `desktop/.../Drawer.kt` | different | Hide-in-view setting approximated. |
| `ui/common/SnackChipHost.kt` | `desktop/.../Components.kt` | different | Snack/status messages differ. |
| `ui/common/ResultSummary.kt` | `desktop/.../BackupScreen.kt` | different | Import results simpler. |
| `ui/common/SyncAccessPicker.kt` | — | Android-only | Account sync-request permission picker. |
| `ui/common/SyncViewModel.kt` | `desktop/.../DesktopCalendarSession.kt` | different | Explicit CalDAV sync instead of Android account sync requests. |
| `ui/common/CalendarFailure.kt` | `desktop/.../Components.kt` | different | Error/empty states differ. |
| `ui/common/CustomColor.kt` | `desktop/.../Inspector.kt` | different | Color picker differs. |
| `ui/common/ColorSwatchRow.kt` | `desktop/.../Inspector.kt` | different | Color swatches approximate palette. |
| `ui/common/EventChipShape.kt` | `desktop/.../Month.kt` | different | Chip shapes approximated. |
| `ui/common/EventPaint.kt` | `desktop/.../CalendulaColors.kt` | different | Event tone implementation ported into core. |
| `ui/common/BlockPlacement.kt` | `desktop/.../TimedEventPlacement.kt` | different | Overlap placement implemented. |
| `ui/common/CalendarSpan.kt` | `desktop/.../Main.kt` | different | Multi-day span expansion approximated. |
| `ui/common/EventDisplayOrder` (`domain/EventDisplayOrder.kt`) | `desktop/.../Agenda.kt` | different | Sorting approximated. |
| `ui/common/WeekNumber.kt` | `desktop/.../Month.kt` | different | Week numbers setting exists; numbering mode partial. |
| `ui/common/OutOfViewEdges.kt` | — | missing | Off-screen event edge indicators missing. |
| `ui/common/EventTimeStyle.kt` | `desktop/.../Month.kt` | different | Start-time style approximated. |
| `ui/common/EventTitleOverflow.kt` | — | missing | Not ported. |
| `ui/common/PastEvents` / `TimelineScroll` | `desktop/.../WeekDay.kt` | different | Scroll behavior differs. |
| `ui/common/NowLine.kt` | `desktop/.../WeekDay.kt` | different | Current time indicator exists. |
| `ui/common/HourGrid.kt`, `HourGutter.kt` | `desktop/.../WeekDay.kt` | different | Grid exists; hour-lines setting partial. |
| `ui/common/EventActions.kt` | `desktop/.../Inspector.kt` | different | Edit/delete/duplicate/share actions exist in menu. |
| `ui/common/CopyToClipboard.kt` | `desktop/.../Inspector.kt` | same | Copy action present. |
| `ui/common/PageStateCache.kt` | `desktop/.../Main.kt` | different | View state kept in composable state. |
| `ui/common/CalendarTransitions.kt`, `ViewMorph.kt` | `desktop/.../Motion.kt` | different | Transitions approximate Android motion. |
| `ui/common/ViewFocus.kt` | `desktop/.../Main.kt` | different | Focus handling keyboard-first. |
| `ui/common/TodayAction.kt` | `desktop/.../AppBar.kt` | different | Today action present. |
| `ui/common/CalendarText.kt` | `desktop/.../DesignTokens.kt` | different | Text styles approximate. |
| `ui/ExternalRequests.kt` | `desktop/.../DesktopIpc.kt` | different | CLI deep links (`--date`, `--event`, `--new`, `--sync`) replace Android intents. |
| `data/launcher/LauncherDateReceiver.kt` | — | Android-only | Launcher date icon. |
| `widget/**` | — | Android-only | Home-screen widgets (allowed to skip unless requested). |

## Dialogs and flows

| Upstream item | Desktop file | Status | Notes |
| --- | --- | --- | --- |
| Delete event confirmation | `Inspector.kt` | different | Single confirmation for non-recurring events; recurring events offer occurrence/following/series scope choices. |
| Delete recurring event (occurrence/following/series) | `DesktopCalendarSession.kt`, `Inspector.kt` | same | Single occurrence adds EXDATE, following truncates with UNTIL, series deletes resource; later overrides and unmodelled data preserved by codec. |
| Edit recurring event scope (occurrence/following/series) | `DesktopCalendarSession.kt`, `Inspector.kt`, `Main.kt` | different | Occurrence override, following-series split and whole-series shift implemented and prompted; split uses a new series UID on desktop. |
| Save conflict prompt (changed elsewhere / save mine / discard mine) | `Main.kt`, `DesktopCalendarSession.kt` | same | Conflicted entries show a dialog; keeping mine merges only locally edited fields onto the latest server ETag; discard drops the local change. |
| Event deleted elsewhere prompt | `DesktopCalendarSession.kt` | different | Saving after the event disappeared elsewhere throws an error; no dedicated dialog. |
| Unsaved changes discard/keep/save | `Inspector.kt` | different | Dialog exists with approximate wording. |
| Apply default reminder to imported event | — | missing | Import does not prompt. |
| Recurrence picker (presets + custom) | `desktop/.../RecurrencePicker.kt`, `Inspector.kt` | same | Two-step picker: presets or Custom with interval, weekday toggles, monthly weekday position, and never/date/count end conditions. |
| Recurrence end condition and monthly position | `core/.../SimpleRecurrence.kt`, `RecurrencePicker.kt` | same | Never/Until/Count, BYDAY weekday sets, and monthly ordinal weekday; new monthly positions realign the start date. |
| Time zone picker search/recent | `Inspector.kt` | different | Basic picker only. |
| Guest editor add/remove/required/optional | `Inspector.kt` | same | Guests editable with required/optional role toggle, per-guest response status/role labels, and role/status preserved through the codec. |
| Invitation response (accept/maybe/decline + scope) | `Inspector.kt`, `Main.kt`, `core/.../IcalendarCodec.kt` | same | Matching attendee sees Accept/Maybe/Decline card; updates PARTSTAT without touching other attendees or unmodelled attendee parameters; recurring replies prompt occurrence/series scope. |
| Template save/edit/delete/pin dialogs | `EventTemplateUi.kt`, `Settings.kt`, `Inspector.kt` | same | Save as template from the editor, apply templates, edit field selection, delete with confirmation, and pin up to three templates to the + menu or use recent templates. |
| Quick add bar | `QuickAddSyntax.kt`, `QuickAdd.kt`, `QuickAddUi.kt`, `Main.kt`, `Settings.kt` | same | Portable `@date`/`@time`/range and `+calendar` syntax with suggestions, direct create, wrap-past-midnight end handling and expand-to-editor; enabled in Events settings. |
| Calendar create/edit/delete (local) | `Settings.kt`, `DesktopCalendarSession.kt` | different | Create, rename, recolour and delete local calendars offline from the Calendars settings section; dialog instead of Android's full-screen editor, no arbitrary hex colour input. |
| Calendar groups create/edit/delete | `Settings.kt`, `CalendarGroupsUi.kt` | different | Groups have a name and selected calendars; deleting a group confirms and leaves calendars/events untouched. |
| Calendar colour custom picker | `Inspector.kt`, `Settings.kt` | different | Calendar palette swatches now editable for local calendars; event custom colour and arbitrary calendar hex picker partial. |
| Copy events flow | `CopyEventsUi.kt`, `CalendarCopy.kt`, `Main.kt`, `BackupScreen.kt` | different | Read-only synced calendars can be sources; writable targets exclude the source; existing target UIDs and cancelled events are skipped; progress, cancel and summary states present. Desktop has no attendee self identity, so invitations declined by the user cannot be filtered separately from other guest responses. |
| Settings export/import dialogs | — | missing | Missing. |
| Onboarding steps | `Onboarding.kt`, `OnboardingUi.kt`, `Main.kt`, `Settings.kt` | different | First-launch wizard with persisted answers, conditional calendar/backup offers, back navigation, live view/month-style previews and completion; Android permission/visibility/DAVx5 steps omitted or adapted. |
| Crash report dialog | `CrashReportDialog.kt` | same | Report/dismiss with clipboard. |
| License detail links | `OpenSourceLicenses.kt` | same | Verified in prior parity work. |

## Settings

At 840 dp and wider, the category list and detail pane scroll independently.
Each scrollbar is centered at 92% of the pane height. The single-column
layout keeps its original scroll track.

| Upstream setting (`SettingsUiState.kt` / `strings.xml`) | Desktop (`Preferences.kt` / `Settings.kt`) | Status | Notes |
| --- | --- | --- | --- |
| Theme (System/Light/Dark/Black) | `Settings.kt`, `Theme.kt` | different | Desktop also has GTK system option; no pure-black AMOLED theme. |
| Dynamic colour | — | Android-only | Portable GTK colors instead. |
| Harmonise calendar colours | — | missing | Soften colors not implemented. |
| Headings font / body font | `Preferences.kt`, `Settings.kt`, `CustomFonts.kt` | same | System default, bundled fonts and per-role custom font file import with stamp. |
| Default view | `Preferences.kt` | same | Day/Week/Multi-day/Month/Agenda. |
| External date view | — | different | Desktop has no external date intent; CLI opens day. |
| Week starts on (auto + 7 days) | `Preferences.kt` | same | Implemented with region default. |
| Week numbers | `Preferences.kt` | different | Toggle exists; ISO/US numbering mode partial. |
| Month start times | `Preferences.kt` | different | Setting exists and wired to Month. |
| Today button in toolbar | `Preferences.kt` | different | Setting exists; toolbar/floating behavior approximate. |
| App name / launcher icon | — | Android-only | Launcher concerns. |
| Time format (auto/12/24) | `Preferences.kt` | same | Explicit format locale passed. |
| Hour grid | `Preferences.kt` | different | Preference exists; grid rendering approximate. |
| Multi-day view count | `Preferences.kt` | different | Fixed preference; no pinch. |
| Timeline hour height | `Preferences.kt`, `TimelineScale.kt` | different | Fit whole day, Compact/Regular/Comfortable and Ctrl+scroll Custom; pinch replaced by Ctrl+scroll. |
| Visible hours | `Preferences.kt`, `TimelineScale.kt`, `Settings.kt` | different | Enable switch, From/Until hour pickers, open scroll and fit-to-screen; visual unverified. |
| Month view style | `Preferences.kt`, `MonthStylePreview.kt` | same | All five styles, persisted; picker shows a live preview and description. |
| Drawer view order | — | missing | Order fixed. |
| Past events in Agenda | `Preferences.kt` | different | Setting exists; behavior partial. |
| Event form default fields | `Preferences.kt` | different | Present; templates/autofocus/quick-add partial. |
| Default event duration / per calendar | `Preferences.kt` | same | Implemented. |
| Reminders enabled / defaults / all-day | `Preferences.kt` | different | Timed, all-day, per-calendar present; fixed-time missing. |
| All-day reminder time | `Preferences.kt` | same | Implemented. |
| Snooze duration | `Preferences.kt` | same | Implemented. |
| Per-calendar reminder overrides | `Preferences.kt` | same | Implemented. |
| Reminder alert style (notification/fullscreen) | — | Android-only | Linux notifications only. |
| Ring until dismissed | — | Android-only | Linux notification server dependent. |
| Daily summary | — | missing | Not implemented. |
| Reliable delivery | `ReminderAutostart.kt` | different | XDG autostart instead of battery exemption. |
| Notifications per calendar | `NotificationSettings.kt` | different | Mute/override map exists. |
| Contact special dates | `SpecialDatesSettings.kt`, `SpecialDatesSyncEngine.kt` | different | Mirrors birthdays/anniversaries/other dates from local vCard files into per-type local calendars with managed yearly events, user-field preservation, age titles and reminders; no CardDAV/Android contact provider yet. |
| Tasks | — | missing | Android task provider integration. |
| Quick-add bar | `QuickAddSyntax.kt`, `QuickAdd.kt`, `QuickAddUi.kt`, `Settings.kt` | same | Present behind the Quick add bar preference. |
| Templates | `EventTemplates.kt`, `EventTemplateUi.kt`, `Settings.kt`, `Inspector.kt` | same | Full template model/codec, defaults, capture/apply, durations, reminders/guests, JSON preference storage, recent/pinned + menu ordering and Settings management. |
| Language | `Settings.kt`, `Preferences.kt` | different | UI language choice exists for desktop labels partially; strings not moved to Compose resources, no translations/RTL yet. |
| Help translate | — | missing | Link absent. |
| Backup & restore (export/import ICS, auto backup) | `BackupScreen.kt`, `CalendarBackup.kt` | different | ICS export/import/auto backup present; settings JSON export/import missing. |
| Settings export/import JSON | — | missing | Missing. |
| Calendars manage / local calendars | `Settings.kt` | different | Local calendars can be created/edited/deleted and toggled; synced calendars grouped by account with visibility and CalDAV settings. |
| Calendar visibility / hide in views | `Settings.kt`, `Drawer.kt` | different | Visibility present; per-view hiding partial. |
| About license / source / privacy / support / report problem | `Settings.kt` | different | Version, licenses and links present; "Report a problem" says repository is not public and "Support development" disabled (needs links). |
| Open source licenses | `OpenSourceLicenses.kt` | same | Ported list. |

## Behaviour, data and core

| Upstream feature | Desktop file | Status | Notes |
| --- | --- | --- | --- |
| Recurrence expansion (`domain/RecurrenceOccurrences.kt`, `Recurrence.kt`) | `core/.../RecurrenceExpander.kt` | same | Window-capped expansion honours EXDATE/overrides; simple-rule parsing/rendering and picker previews match. |
| Scoped recurring writes (`RecurrenceRealign.kt`) | `DesktopCalendarSession.kt` | same | Occurrence overrides, following-series splits, whole-series shifts, deletes and timeline drag scope prompts are implemented; unmodelled data is preserved. |
| Custom repeat rules | `core/.../SimpleRecurrence.kt`, `RecurrencePicker.kt` | same | Presets and custom interval/weekday/monthly-position/end rules can be authored; unmodelled rules are preserved on unrelated edits and shown as Custom. |
| Move event | `DesktopCalendarSession.kt` | different | Writes the recurrence set with preserved overrides/unmodelled data before deleting the source; failure keeps source. Scoped move UI choices missing. |
| Resize/move occurrence scopes | `TimelineDrag.kt` | missing | Recurring drag blocked. |
| ICS import/export | `CalendarBackup.kt`, `core/.../IcalendarCodec.kt` | different | Preserves unknown data on updates; upstream parser handles more warnings/dedup. |
| ICS writer model | `IcalendarCodec.kt` | different | Uses biweekly codec; preserves unmodelled props on update; backup/import restoration supported. |
| Open `.ics` files via MIME | `desktop/calendula-desktop.desktop`, `DesktopIpc.kt`, `Main.kt`, `BackupScreen.kt` | same | Desktop entry registers `text/calendar`, `text/x-vcalendar` and `application/ics` and forwards `%U`; `.ics`/`.vcs` paths or `file:` URIs open an import dialog targeting a writable calendar via the same deduplicating restore path. |
| Calendar provider sync | `core/.../CalDavClient.kt` | different | CalDAV replaces Android provider; discovery/REPORT/PUT/DELETE/ETag. |
| Incremental sync | `CalDavClient.kt`, `DesktopCalendarSession.kt`, `SqliteCalendarStore.kt` | different | Refresh uses an ETag-only listing plus calendar-multiget for changed resources and prunes removed ones; no persistent sync-token support. |
| Corrupt event isolation | `SqliteCalendarStore.kt` | different | Undecodable resources are skipped during a snapshot refresh, retaining any cached copy, while valid resources still apply. |
| Conflict handling | `SqliteCalendarStore.kt`, `CalDavSyncEngine.kt`, `DesktopCalendarSession.kt`, `Main.kt` | different | Conflicted entries stay out of the server cache and have keep-mine/discard-mine resolution; no re-queue action from the UI beyond saving. |
| Sync retry scheduling | `DesktopCalendarSession.kt` | different | Explicit/periodic refresh; no automatic retry backoff for failed outbox beyond next sync. |
| Local calendars | `SqliteCalendarStore.kt`, `DesktopCalendarSession.kt`, `Settings.kt` | different | Stored in the same SQLite cache (schema v3 with `is_local`, v1/v2 migrations tested); offline event create/edit/delete, recurring edits, moves and backup/restore work without a CalDAV account or outbox. No system calendar provider. |
| Calendar groups | `CalendarGroups.kt`, `Drawer.kt`, `Settings.kt` | different | Show all, hide all or toggle a mixed group from the drawer; member calendars stay live if their owner/name resolves. |
| Event colours / tone (Oklch) | `core/.../domain/color/Oklch.kt`, `EventTone.kt` | same | Ported and tested. |
| Colour palette names/custom picker | `CalendulaColors.kt` | different | Names/custom color UI partial. |
| Event details: availability/status/visibility/color | `Inspector.kt` | different | Fields editable; guards for unsupported calendars partial. |
| Event guests | `Inspector.kt`, `IcalendarCodec.kt` | same | ATTENDEE round-trips CN/ROLE/PARTSTAT and preserves unmodelled parameters; detail and editor show response status/role; self-response card updates PARTSTAT. |
| Reminders per event | `Inspector.kt`, `IcalendarCodec.kt` | different | VALARM editing/parsing; multiple alarms exist; custom/fixed-time UI partial. |
| Recurring reminder expansion | `ReminderScheduler.kt` | different | Desktop scheduler for Linux notifications. |
| Contact birthdays/anniversaries | `core/.../contacts/ContactSpecialDates.kt`, `SpecialDatesSyncEngine.kt` | different | Pure vCard parser and date/formatting model ported; deterministic managed UIDs, yearless/leap-day handling, per-occurrence age titles via `X-CALENDULA-AGE-TITLE`, idempotent local-calendar reconcile. Source is read-only local vCard files; optional CardDAV still pending. |
| Quick add parsing | `core/.../quickadd/QuickAddSyntax.kt` | same | Relative/weekday/locale short dates, times and ranges, quoted/prefix list matching, translated keyword hooks and collision handling ported from v2.27.0. |
| Event templates | `EventTemplates.kt`, `EventTemplateUi.kt`, `Settings.kt`, `Inspector.kt`, `Main.kt` | same | Template fields and JSON persistence, capture/apply, suggested fields, all-day/timed durations, pins/recent menu ordering, editor and Settings UI. |
| Tasks (`domain/tasks/*`) | — | missing | Android task app bridge. |
| Onboarding | `Onboarding.kt`, `OnboardingUi.kt`, `Main.kt`, `Preferences.kt` | different | Portable wizard model and UI with preference persistence, calendar creation confirmation, backup folder setup, reminders toggle, view and month-style selection, and done screen; Android-only permission/provider steps omitted. |
| Backup settings JSON | — | missing | Missing. |
| Event duplication/search | `Main.kt`, `SearchScreen.kt` | different | Basic search/duplicate present; desktop-only interactions allowed. |
| Time zone catalog | `Inspector.kt` | different | Basic zone list; no search/recent. |
| RTL / translations | — | missing | English strings hardcoded; no Compose resources or RTL audit. |
| Sample/demo data | `Main.kt` (`sampleCalendars`, `sampleEvents`) | different | Shown when cache empty; must use upstream empty/setup state instead. |

## String resources

Upstream has **1,095** `<string>`/`<plurals>` entries in
`app/src/main/res/values/strings.xml`, plus translations in `values-*`.
Desktop has no Compose resources and no translated string files; most visible
English text is hardcoded in Kotlin. Every upstream string resource is
therefore **different** (same concept, different resource/wording) or
**missing** where the feature is missing. String groups:

| Upstream string keys | Count | Desktop status | Where implemented / note |
| --- | --- | --- | --- |
| `state_*` | 18 | different | Loading/error strings in Main/Settings. |
| `field_copy*`, `dialog_*`, `back`, `app_*` | 8 | different | Hardcoded copy/cancel/ok strings. |
| `month_*`, `week_*`, `day_today`, `today_jump_action`, `timeline_*` | 26 | different | View navigation strings; timeline earlier/later missing. |
| `event_detail_*`, `event_untitled`, `calendar_unnamed`, `link_open_failed` | 24 | different | Detail labels in Inspector; some missing. |
| `event_edit_*` | 81 | different | Editor labels hardcoded; recurrence custom/conflict/gone/import reminder missing. |
| `event_delete_*`, `event_move_*`, `event_resize_*`, `event_selection_*`, `event_draft_*`, `event_action_*`, `event_share_*` | 38 | different | Single confirm; scoped/move/resize strings missing. |
| `event_attendee_*`, `event_status_*`, `event_availability_*`, `event_access_*`, `invitation_*` | 30 | different | Response/role labels and invitation card present as hardcoded English strings. |
| `recurrence_*`, `duration_*` | 26 | different | Preset labels only. |
| `reminder_*`, `digest_*`, `settings_digest_*`, `settings_fixed_reminder*`, `settings_allday_*` | 80 | different | Desktop reminder labels; daily digest/fixed time missing. |
| `onboarding_*` | 47 | different | Wizard copy adapted for desktop with hardcoded English strings; Android permission/DAVx5 wording replaced, resource migration pending Phase 3. |
| `permission_*` | 14 | Android-only | Android calendar permission flow. |
| `drawer_*` | 12 | different | Drawer labels; tasks/sync access missing. |
| `sync_*` | 13 | different | Sync status line; Android account sync requests Android-only. |
| `agenda_*` | 16 | different | Agenda labels implemented. |
| `search_*` | 17 | different | Search screen labels; batch delete partial. |
| `settings_*` | ~230 | different/missing | Settings labels: implemented sections hardcoded, missing features above have no strings. |
| `calendars_*`, `calendar_*`, `calendar_groups_*`, `filter_*`, `view_*`, `color_*` | ~140 | different/missing | Calendars/colors, local calendar editor, calendar groups and copy-events strings present in English; settings backup strings still missing. |
| `import_*`, `backup_*`, `special_dates_*`, `settings_special_dates_*` | 64 | different | ICS import/export and contact special-dates UI strings present as hardcoded English text. |
| `templates_*`, `quick_add_*`, `event_quick_add_*`, `fab_menu_*`, `task_*`, `qs_tile`, `settings_task*`, `settings_template*` | ~105 | different | Template UI and quick-add UI exist with hardcoded English strings; Android task provider and Quickshell tile remain Android/desktop-harness specific, and resource migration is pending. |
| `widget_*`, `settings_widget*` | ~130 | Android-only | Widgets skipped. |
| `licences_*`, `settings_about_*`, `settings_license*`, `settings_support*`, `settings_report*`, `crash_*`, `report_issue_*`, `about_*` | 41 | different | About/licenses partly ported; support/report links need decision. |
| `settings_week_*`, `settings_time_*`, `settings_multi_*`, `settings_timeline_*`, `settings_month_*`, `settings_app*`, `settings_font*`, `settings_theme*`, `settings_language*`, `settings_translate*`, `font_*` | ~80 | different/missing | Appearance/views settings exist; month styles, translate link missing. |
| `shortcut_*`, `process_text_*`, `reorder_drag*` | 4 | Android-only | Launcher/shortcut entry points. |

Strings are to be moved to Compose Multiplatform resources with upstream
translations, plurals, RTL and a language setting in Phase 3.

## Open questions / decisions requested

- **About links**: where should "Report a problem" and "Support development"
  point for the desktop fork? Currently proposed: keep upstream's issue tracker
  only if desktop issues are accepted there, otherwise this repository's
  issues; support could point to the desktop maintainer's chosen page or stay
  hidden until provided. Work continues on unblocked items meanwhile.
- **Contact special dates source (vCard implemented)**: read-only local vCard
  files are implemented first via the settings file picker; optional CardDAV
  reusing CalDAV account credentials is still open for follow-up.
- **Local calendar storage (implemented)**: kept in the same SQLite cache as
  CalDAV-backed calendars via schema version 3 (`calendars.is_local`, with
  tested v1→v3 and v2→v3 migrations); local calendars use synthetic
  `https://calendula.local/...` collection URLs and never enter the outbox.
- **Stored-format changes**: schema v3 adds `is_local` for local calendars
  with migration tests. Any future sync-token persistence will likewise need
  a migration and test.

## Unverified items

- Visual parity in light/dark and narrow/wide is **unverified** until
  `scripts/parity` captures are refreshed for v2.27.0; no Waydroid/APK was
  available in this environment.
- Linux notification and autostart behavior depends on the running desktop
  notification server and is only unit-tested.
