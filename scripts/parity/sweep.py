"""Capture a synthetic Desktop session. Start in Month on 10 February 2027."""
import datetime
import sys
from drive import drive


def run(prefix, section):
    wide = prefix.startswith("w")
    cx = 640 if wide else 206
    pill = "1215,32" if wide else "355,32"

    def go(*steps):
        drive(["@" + prefix + "-" + a[1:] if a.startswith("@") else a for a in steps if a])

    def menus(x, entries):
        for name, y in entries:
            go(f"{x},{y}", "@" + name, "Escape")

    def settings_hub():
        # A fresh IPC date closes nested settings and clears any prior hub scroll.
        go("date:2027-02-10", "28,32", "wait:0.35", "Escape", "wait:0.5",
           "ctrl+comma", "wait:0.65")

    if section == "shell":
        go("date:2027-02-10", "28,32", "@drawer", "move:153,552", "+10",
           "@drawer-bottom", "-12", "153,461", "@jump", "Escape", "Escape",
           "121,32", "@date", "Escape")
        day = f"{cx},163"
        empty = "1182,165" if wide else "372,165"
        go(empty, day, "@bar", "@month", "@month-overflow", f"{cx},356", "wait:1.0", "@month-collapsed",
           f"{cx},{787 if wide else 902}", "wait:1.0", empty, "@month-empty", day)
        go("ctrl+f", "@search", "text:review", "@results", "Escape",
           pill, "@week", pill, "@three", pill, "@day",
           "date:" + datetime.date.today().isoformat(), "@now", pill, "@agenda")
    elif section == "agenda":
        button = "1202,102" if wide else "315,108"
        go(button, "@agenda-range")
        for name, y in zip(("day", "week", "month", "seven", "thirty"), (156, 228, 302, 386, 460)):
            go(f"{cx},{y}", "@agenda-" + name, button)
        go(f"{cx},544", "@agenda-custom", "Escape", "Escape", pill, "@today", "date:2027-02-10")
    elif section == "detail":
        go("date:2027-02-10", "event:parity-5", "@timed", "Escape", "event:parity-0", "@all-day", "Escape",
           "date:2027-02-03", "event:parity-11", "@recurring", "Escape", "date:2027-02-10",
           "event:parity-2", "@detail", "1251,32" if wide else "383,32", "@delete", "Escape",
           "1203,32" if wide else "336,32", "@edit", "Escape", "Escape")
    elif section == "editor":
        go("new", "wait:0.5", "@new")
        menus(cx, [("calendar", 360)])
        go("333,237" if not wide else "1202,237", "@start-time", "Escape",
           "233,237" if not wide else "1110,237", "@start-date", "Escape", f"{cx},641", "@more")
        for index, name in enumerate(("time-zone", "reminder", "repeat", "availability",
                                      "visibility", "colour", "guests", "status")):
            if index:
                go("new", f"{cx},641")
            go(f"{cx},{108+74*index}", f"{cx},{435 if index == 0 else 630}", "@" + name, "Escape", "Escape")
        go("new", "350,183" if not wide else "1218,189", "Escape", "@discard")
    elif section == "settings" and wide:
        settings_hub()
        go("@settings", "@appearance")
        menus(1083, [("theme", 206), ("headings", 458), ("body", 532)])
        go("236,484", "@views")
        menus(1083, [("default-view", 246), ("week-start", 319), ("time-format", 393),
                     ("tap", 665)])
        go("move:770,377", "+5")
        menus(1083, [("month-style", 467)])
        go("move:770,377", "+28", "@views2")
        menus(1083, [("days", 302), ("hours", 378), ("past", 650), ("views-range", 577)])
        go("Escape", "Escape", "wait:0.6", "ctrl+comma", "wait:0.6", "252,558", "@form",
           "move:620,474", "+28", "@fields")
        menus(1083, [("duration", 575), ("default-calendar", 650)])
        go("990,744", "move:620,474", "+17", "@per-duration", "1080,593", "@per-duration-picker",
           "Escape", "256,628", "@notifications")
        menus(760, [("default-reminder", 300), ("all-reminder", 375), ("reminder-time", 450),
                    ("snooze", 620)])
        go("760,710", "@per-reminder", "244,750", "@calendars",
           "1117,263", "1070,360", "@caldav-settings", "1080,285", "@auto-sync",
           "Escape", "Escape", "move:229,539", "+25", "@about", "248,615", "@licenses", "248,102", "@backup",
           "968,399", "@backup-expanded", "561,550", "@backup-interval",
           "Escape", "Escape", "Escape")
    elif section == "settings":
        settings_hub()
        go("@settings")
        go("123,410", "@appearance")
        menus(325, [("theme", 194), ("headings", 487), ("body", 562)])
        go("Escape", "123,485", "@views")
        menus(327, [("default-view", 236), ("week-start", 308), ("time-format", 380),
                    ("tap", 696), ("month-style", 901)])
        go("move:170,610", "+24", "@views2")
        menus(324, [("days", 380), ("hours", 455), ("past", 748), ("views-range", 674)])
        settings_hub()
        go("123,561", "@form", "move:170,610", "+24", "@fields")
        menus(324, [("duration", 676), ("default-calendar", 752)])
        go("325,846", "move:182,619", "+15", "@per-duration", "318,703", "@per-duration-picker", "Escape")
        settings_hub()
        go("123,633", "@notifications")
        menus(164, [("default-reminder", 307)])
        menus(162, [("all-reminder", 386)])
        menus(126, [("reminder-time", 457)])
        menus(142, [("snooze", 646)])
        go("170,760", "@per-reminder", "Escape",
           "123,752", "@calendars", "369,244", "290,349", "@caldav-settings",
           "320,285", "@auto-sync", "Escape", "Escape", "Escape",
           "123,827", "@backup", "335,409", "@backup-expanded", "144,562", "@backup-interval",
           "Escape")
        settings_hub()
        go("move:208,574", "+24", "@about", "133,741", "@licenses", "Escape", "Escape")
    elif section == "dialogs":
        go("date:2027-02-10", "new", f"{cx},641", f"{cx},105", f"{cx},436",
           "@time-zone", "Escape", "Escape", "new", f"{cx},641", f"{cx},478", f"{cx},632",
           "@colour", "Escape", "Escape", "event:parity-2", "1251,32" if wide else "383,32",
           "@delete", "Escape", "Escape", "new", "350,183" if not wide else "979,182", "Escape", "@discard")
    else:
        raise ValueError(section)


if __name__ == "__main__":
    for section in sys.argv[2:]:
        print(section, flush=True)
        run(sys.argv[1], section)
