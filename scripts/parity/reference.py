"""Repeat fixture-only reference flows. Start settings on Appearance; other flows on Day."""
import sys
from android import drive


def run(prefix, section):
    def go(*steps):
        drive([("save:" + prefix + "-" + a[1:]) if a.startswith("@") else a for a in steps])

    def choices(options):
        for name, label in options:
            go(label, "@" + name, "back")

    if section == "settings":
        go("@appearance")
        choices([("theme", "Theme"), ("headings", "Headings font"), ("body", "Body font"),
                 ("app-name", "App name")])
        go("back", "@settings", "Views", "@views")
        choices([("default-view", "Default view"), ("week-start", "Week starts on"),
                 ("time-format", "Time format"), ("tap", "Tapping an event opens")])
        go("down", "@views2")
        choices([("days", "Multi-day view"), ("hours", "Hour height"),
                 ("past", "Past events"), ("views-range", "Agenda range")])
        go("up")
        if prefix.startswith("w"):
            go("more")
        go("Month view style", "@month-style", "back", "back")
    elif section == "style":
        go("more", "Month view style", "@month-style", "back", "back")
    elif section == "form":
        go("New event form", "@form", "down", "@fields", "Default duration", "@duration",
           "back", "Per-calendar duration", "@per-duration", "parity-blue", "@per-duration-picker",
           "back", "back", "Notifications", "@notifications")
        choices([("default-reminder", "Default reminder"), ("all-reminder", "All-day events"),
                 ("reminder-time", "All-day reminder time"), ("snooze", "Snooze duration")])
        go("Per-calendar reminders", "down", "@per-reminder", "back")
    elif section == "data":
        go("Calendars", "@calendars", "More options for Your calendars", "@account", "back", "back")
        if prefix.startswith("w"):
            go("more")
        go("Contact special dates", "@contacts", "back", "Backup & restore", "@backup",
           "back", "down", "@about", "App language", "@language", "back",
           "Open source licenses", "@licenses", "back", "back")
    elif section == "language":
        go("date:10", "Open menu", "down", "Settings", "down", "App language", "@language",
           "back", "back")
    elif section == "detail":
        for name, title in (("timed", "Lunch"), ("all-day", "Workshop"), ("recurring", "Weekly review"),
                            ("detail", "Design review")):
            go("event:" + title, "@" + name)
        go("Delete", "@delete", "back", "Edit", "@edit", "Close")
    elif section in ("editor", "pickers"):
        if section == "editor":
            go("date:10", "New event")
            if prefix.startswith("w"):
                go("back")
        go("Calendar", "@calendar", "parity-blue", "@new",
           "Feb 10, 2027", "@start-date", "back", "9:00 AM", "@start-time", "back",
           "More fields", "@more", "Time zone", "Device time zone", "@time-zone", "back",
           "More fields", "Reminders", "Add reminder", "@reminder", "back",
           "More fields", "Recurrence", "Does not repeat", "@repeat", "back", "More fields",
           "Availability", "down", "@availability", "More fields", "Visibility", "down",
           "Visibility", "@visibility", "back", "More fields", "Color", "down",
           "Calendar color", "@colour", "back", "More fields", "Guests", "down", "@guests",
           "Close", "@discard", "Discard changes")
    elif section == "month":
        if prefix.startswith("n"):
            go("Show the whole month", "@month-collapsed",
               "xy:206,902", "xy:373,165", "@month-empty")
        else:
            go("Show the whole month", "@month-collapsed", "xy:640,787", "xy:1182,162", "@month-empty")
    elif section == "shell":
        go("date:10", "@day", "Open menu", "3 days", "@three", "Open menu", "Week", "@week",
           "Open menu", "up", "Month", "@bar", "@month", "@month-overflow", "February 2027", "@date", "back", "Open menu", "up",
           "@drawer", "Jump to date", "@jump", "back", "down", "@drawer-bottom", "back")
    elif section == "search":
        go("date:10", "Search", "back", "@search", "text:review", "@results", "back")
    elif section == "current":
        go("today", "@now", "Open menu", "Month", "@today")
    elif section == "agenda":
        go("date:10", "Open menu", "Agenda", "@agenda", "Next 30 days", "@agenda-range")
        for name, label in [("day", "Today"), ("week", "This week"), ("month", "This month"),
                            ("seven", "Next 7 days"), ("thirty", "Next 30 days")]:
            go(label, "@agenda-" + name, label)
        go("Custom…", "@agenda-custom", "back")
    else:
        raise ValueError(section)


if __name__ == "__main__":
    for flow in sys.argv[2:]:
        print(flow, flush=True)
        run(sys.argv[1], flow)
