"""Drive the installed app by its UIAutomator labels, without installing a helper APK."""
import io
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from fixture import OUT, PKG, PROVIDER, RECORD, adb, epoch, shell


def tree():
    for _ in range(3):
        data = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if b"</hierarchy>" in data:
            root = ET.fromstring(data.split(b"</hierarchy>")[0] + b"</hierarchy>")
            if root[0].get("package") != PKG:
                raise RuntimeError("Calendula must be foreground")
            return root
    raise RuntimeError("No UIAutomator hierarchy")


def nodes(root):
    for node in root.iter("node"):
        if re.search(r'\btest2?\b', node.get("content-desc", "")):
            node.set("content-desc", "redacted")
        label = node.get("text") or node.get("content-desc")
        if label and label.strip():
            yield label, tuple(map(int, re.findall(r"\d+", node.get("bounds"))))


def tap(label, root=None):
    for text, (x, y, r, b) in nodes(tree() if root is None else root):
        if text == label:
            shell("input", "tap", (x+r)//2, (y+b)//2)
            return
    raise ValueError(f"Missing control: {label}")


def capture(name, root):
    from PIL import Image, ImageDraw
    from fixture import EVENTS
    if not re.fullmatch(r"[\w.-]+", name):
        raise ValueError(name)
    image = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p")))
    w, h = image.size
    focus = adb("shell", "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'").decode()
    if PKG not in focus or not re.search(r"mCurrentFocus=.*(?:" + re.escape(PKG) + "|Pop-Up Window)", focus):
        raise RuntimeError("Focus changed")
    # Waydroid's three-button navigation bar is 48dp at 160 dpi.
    image = image.crop((0, 0, w, h-48))
    # Agenda can include earlier, non-fixture days even after a date intent.
    # Never write those event rows (including their accessibility text).
    if any(label == "Showing all upcoming events for" for label, _ in nodes(root)):
        allowed = {e[1] for e in EVENTS}
        draw = ImageDraw.Draw(image)
        for row in root.iter("node"):
            if row.get("clickable") != "true":
                continue
            l, t, r, b = map(int, re.findall(r"\d+", row.get("bounds")))
            texts = [s for s, _ in nodes(row)]
            if t >= 120 and r-l >= min(300, w-32) and len(texts) >= 2 and texts[0] not in allowed:
                draw.rectangle((l, t, r-1, b-1), "#606060")
                row.clear()
                row.set("redacted", "true")
    # Suppress calendar names outside the fixture in drawer and picker lists.
    for node in root.iter("node"):
        if re.search(r'\btest2?\b', node.get("content-desc", "")):
            node.set("content-desc", "redacted")
        if node.get("text") in {"test", "test2"}:
            bounds = tuple(map(int, re.findall(r"\d+", node.get("bounds"))))
            ImageDraw.Draw(image).rectangle(bounds, "#606060")
            node.set("text", "redacted")
    # Accessibility can expose just the popup while the underlying account
    # list is still painted. Carry forward the list's redaction rectangles.
    for suffix, source in (("-account", "-calendars"), ("-jump", "-drawer")):
        if name.endswith(suffix):
            mask_backdrop(image, name.removesuffix(suffix) + source)
    image.save(OUT / f"{name}.android.png")
    ET.ElementTree(root).write(OUT / f"{name}.xml", encoding="utf-8")


def mask_backdrop(image, source):
    from PIL import ImageDraw
    previous = ET.parse(OUT / f"{source}.xml")
    for node in previous.iter("node"):
        if node.get("text") == "redacted":
            ImageDraw.Draw(image).rectangle(tuple(map(int, re.findall(r"\d+", node.get("bounds")))), "#606060")


def drive(actions):
    root = None
    for action in actions:
        if os.getenv("PARITY_HEADLESS"):
            status = subprocess.check_output(["waydroid", "status"], text=True)
            if not re.search(r"Wayland display:\s+parity-private\b", status):
                raise RuntimeError("Private Waydroid display required")
        if action == "ls":
            root = tree()
            print(" | ".join(f"{label} {(l+r)//2},{(t+b)//2}" for label, (l,t,r,b) in nodes(root)))
            continue
        if action.startswith("save:"):
            root = tree() if root is None else root
            capture(action[5:], root)
            continue
        if action == "today":
            import datetime as dt
            now = int(dt.datetime.now().timestamp() * 1000)
            shell("am", "start", "-a", "android.intent.action.VIEW", "-d",
                  PROVIDER + "time/" + str(now), "-n", PKG+"/.MainActivity")
        elif action.startswith("date:"):
            shell("am", "start", "-a", "android.intent.action.VIEW", "-d",
                  PROVIDER + "time/" + str(epoch(action[5:]+"T1200")), "-n", PKG+"/.MainActivity")
        elif action.startswith("event:"):
            eid = json.loads(RECORD.read_text())["events"][action[6:]]
            shell("am", "start", "-a", "android.intent.action.VIEW", "-d", PROVIDER + f"events/{eid}",
                  "-n", PKG+"/.MainActivity")
        elif action == "back":
            shell("input", "keyevent", "BACK")
        elif action == "more":
            shell("input", "swipe", 220, 530, 220, 305, 580)
        elif action in ("down", "up"):
            y = [670, 180] if action == "down" else [180, 670]
            shell("input", "swipe", 220, y[0], 220, y[1], 310)
        elif action.startswith("text:"):
            shell("input", "text", action[5:])
        elif action.startswith("xy:"):
            shell("input", "tap", *action[3:].split(","))
        else:
            tap(action, root)
        root = None
        time.sleep(.48)


if __name__ == "__main__":
    drive(sys.argv[1:])
