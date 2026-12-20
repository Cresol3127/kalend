"""Drive the installed app by its UIAutomator labels, without installing a helper APK."""
import io
import json
import re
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
    from PIL import Image
    if not re.fullmatch(r"[\w.-]+", name):
        raise ValueError(name)
    image = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p")))
    w, h = image.size
    if not re.search(r"mCurrentFocus=.*" + re.escape(PKG), adb("shell", "dumpsys window | grep mCurrentFocus").decode()):
        raise RuntimeError("Focus changed")
    # Waydroid's three-button navigation bar is 48dp at 160 dpi.
    image = image.crop((0, 0, w, h-48))
    image.save(OUT / f"{name}.android.png")
    ET.ElementTree(root).write(OUT / f"{name}.xml", encoding="utf-8")


def drive(actions):
    root = None
    for action in actions:
        if action == "ls":
            root = tree()
            print(" | ".join(f"{label} {(l+r)//2},{(t+b)//2}" for label, (l,t,r,b) in nodes(root)))
            continue
        if action.startswith("save:"):
            root = tree() if root is None else root
            capture(action[5:], root)
            continue
        if action.startswith("date:"):
            shell("am", "start", "-a", "android.intent.action.VIEW", "-d",
                  PROVIDER + "time/" + str(epoch(action[5:]+"T1200")), "-n", PKG+"/.MainActivity")
        elif action.startswith("event:"):
            eid = json.loads(RECORD.read_text())["events"][action[6:]]
            shell("am", "start", "-a", "android.intent.action.VIEW", "-d", PROVIDER + f"events/{eid}",
                  "-n", PKG+"/.MainActivity")
        elif action == "back":
            shell("input", "keyevent", "BACK")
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
