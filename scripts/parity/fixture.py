"""One deterministic UTC fixture for CalendarContract and a disposable Radicale."""
import datetime as dt
import functools
import json
from pathlib import Path
import re
import shlex
import subprocess as sp
import sys
import urllib.request as http

OUT = Path("/tmp/opencode/parity")
URL = "http://127.0.0.1:5299/"
PKG = "de.jeanlucmakiola.calendula"
PROVIDER = "content://com.android.calendar/"
SYNC = "?caller_is_syncadapter=true&account_name=Calendula&account_type=LOCAL"
CALENDARS = {"parity-blue": "4285F4", "parity-green": "16A06D", "parity-red": "DF545B"}
RECORD = OUT / "fixture.json"
# Calendar index, summary, start, exclusive end, optional recurrence.
EVENTS = [
    (0, "Workshop", "10", "11"),
    (1, "Field trip", "09", "12"),
    (2, "Design review", "10T0900", "10T1045"),
    (1, "Pairing", "10T0915", "10T1030"),
    (0, "Coffee", "10T0930", "10T1000"),
    (2, "Lunch", "10T1200", "10T1300"),
    (0, "A very long event title to check the ellipsis at the edge of the calendar", "10T1345", "10T1445"),
    (1, "Walk", "10T1500", "10T1530"),
    (0, "Read", "10T1600", "10T1700"),
    (2, "Night shift", "10T2300", "11T0130"),
    (1, "Daily check", "08T1100", "08T1130", "DAILY"),
    (0, "Weekly review", "03T1800", "03T1900", "WEEKLY"),
]


@functools.cache
def device():
    status = sp.check_output(["waydroid", "status"], text=True)
    return re.search(r"IP address:\s+([\d.]+)", status)[1] + ":5555"


def adb(*args):
    return sp.check_output(["adb", "-s", device(), *args], timeout=20)


def shell(*args):
    result = adb("shell", shlex.join(map(str, args))).decode().strip()
    if "Exception" in result or "Error" in result:
        raise RuntimeError(result)
    return result


def epoch(value):
    return int(dt.datetime.strptime("202702" + value + "+0000",
                                    "%Y%m%d" + ("T%H%M" if "T" in value else "") + "%z").timestamp()) * 1000


def insert(table, **fields):
    args = []
    for key, val in fields.items():
        kind = "s" if isinstance(val, str) else "l" if abs(val) > 2147483647 else "i"
        args.extend(["--bind", f"{key}:{kind}:{val}"])
    shell("content", "insert", "--uri", PROVIDER + table, *args)


def ids(table, **fields):
    where = " AND ".join(f"{k}='{v}'" for k, v in fields.items())
    rows = shell("content", "query", "--uri", PROVIDER + table, "--projection", "_id", "--where", where)
    return list(map(int, re.findall(r"\b_id=(\d+)", rows)))


def android(delete=False):
    record = json.loads(RECORD.read_text()) if RECORD.exists() else {"calendars": {}, "events": {}}
    for name, color in CALENDARS.items():
        fields = dict(account_name="Calendula", account_type="LOCAL", name=name, calendar_displayName=name)
        existing = ids("calendars", **fields)
        if delete:
            cid = record["calendars"].get(name)
            if cid is not None and existing == [cid]:
                shell("content", "delete", "--uri", PROVIDER + f"calendars/{cid}" + SYNC)
                if ids("calendars", **fields):
                    raise RuntimeError("Calendar deletion failed")
            elif cid is not None and existing:
                raise RuntimeError("Calendar ID mismatch")
            continue
        if existing or name in record["calendars"]:
            raise RuntimeError("Existing fixture or name collision; check the fixture ledger")
        insert("calendars" + SYNC, **fields, ownerAccount="Calendula", calendar_access_level=700,
               visible=1, sync_events=1, calendar_color=int(color, 16) - 0x1000000)
        record["calendars"][name], = ids("calendars", **fields)
        RECORD.write_text(json.dumps(record))
    if delete:
        RECORD.unlink(missing_ok=True)
        return
    for index, title, start, end, *rule in EVENTS:
        cid = record["calendars"][list(CALENDARS)[index]]
        fields = dict(calendar_id=cid, title=title, dtstart=epoch(start))
        extra = {}
        if rule:
            extra.update(rrule=f"FREQ={rule[0]};COUNT=5", duration=f"PT{(epoch(end)-epoch(start))//1000}S")
            if rule[0] == "DAILY":
                extra["exdate"] = "20270209T110000Z"
        else:
            extra["dtend"] = epoch(end)
        if title == "Design review":
            extra.update(eventLocation="Studio 4", description="Review the paper prototypes", hasAlarm=1,
                         hasAttendeeData=1)
        insert("events", **fields, eventTimezone="UTC", allDay=int("T" not in start), **extra)
        eid, = ids("events", **fields)
        record["events"][title] = eid
        RECORD.write_text(json.dumps(record))
        if title == "Design review":
            insert("attendees", event_id=eid, attendeeName="Alex", attendeeEmail="alex@example.invalid",
                   attendeeRelationship=1, attendeeType=1, attendeeStatus=1)
            insert("reminders", event_id=eid, minutes=15, method=1)


def seed():
    # No redirects, proxies or external origins.
    class Local(http.HTTPRedirectHandler):
        def redirect_request(self, *args):
            return None
    opener = http.build_opener(http.ProxyHandler({}), Local())

    def send(path, method, data, content_type):
        req = http.Request(URL + "fixture/" + path, data.encode(), method=method,
                           headers={"Authorization": "Basic Zml4dHVyZTp4", "Content-Type": content_type,
                                    "If-None-Match": "*"})
        with opener.open(req, timeout=5):
            pass

    for name, color in CALENDARS.items():
        send(name + "/", "MKCALENDAR", f"""<c:mkcalendar xmlns:c="urn:ietf:params:xml:ns:caldav"
        xmlns:d="DAV:" xmlns:a="http://apple.com/ns/ical/"><d:set><d:prop>
        <d:displayname>{name}</d:displayname><a:calendar-color>#{color}FF</a:calendar-color>
        </d:prop></d:set></c:mkcalendar>""", "application/xml")
    for i, (index, title, start, end, *rule) in enumerate(EVENTS):
        uid = f"parity-{i}"
        lines = ["BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Calendula//Parity//EN", "BEGIN:VEVENT",
                 "UID:" + uid, "DTSTAMP:20261201T000000Z", "SUMMARY:" + title]
        for key, value in [("DTSTART", start), ("DTEND", end)]:
            lines.append(key + (":202702" + value + "00Z" if "T" in value else ";VALUE=DATE:202702" + value))
        if rule:
            lines.append(f"RRULE:FREQ={rule[0]};COUNT=5")
            if rule[0] == "DAILY":
                lines.append("EXDATE:20270209T110000Z")
        if title == "Design review":
            lines += ["LOCATION:Studio 4", "DESCRIPTION:Review the paper prototypes",
                      "ATTENDEE;CN=Alex;PARTSTAT=ACCEPTED:mailto:alex@example.invalid", "BEGIN:VALARM", "TRIGGER:-PT15M",
                      "ACTION:DISPLAY", "DESCRIPTION:Design review", "END:VALARM"]
        lines += ["END:VEVENT", "END:VCALENDAR", ""]
        send(f"{list(CALENDARS)[index]}/{uid}.ics", "PUT", "\r\n".join(lines), "text/calendar")


if __name__ == "__main__":
    {"android": android, "clean": lambda: android(True)}[sys.argv[1]]()
