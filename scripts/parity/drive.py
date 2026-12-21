"""Desktop recipe runner: 28,32 = click, +5 = scroll down, @state = capture."""
import subprocess as sp
import sys
import time
import socket
from pathlib import Path
from desktop import xenv
from fixture import OUT


def drive(actions):
    env = xenv()
    for action in actions:
        if action.startswith(("event:", "date:")) or action == "new":
            # Use only the sandbox socket advertised by this Xvfb owner.
            session = (OUT / "display").read_text().split()[2]
            path = (OUT / ("socket-" + session)).read_text()
            if not Path(path).resolve().is_relative_to((OUT / "env").resolve()):
                raise RuntimeError("unsafe IPC destination")
            with socket.socket(socket.AF_UNIX) as ipc:
                ipc.connect(path)
                command = "date=2027-02-10\nnew=true" if action == "new" else action.replace(":", "=", 1)
                ipc.sendall((command + "\nEND\n").encode())
            time.sleep(.8)
            continue
        if action == "scroll-timeline":
            # Align 9am to the persisted reference scroll at 412x915, 2 all-day rows.
            sp.run(["xdotool", "mousemove", "399", "370", "mousedown", "1",
                    "mousemove", "399", "375", "mousemove", "399", "465",
                    "mouseup", "1", "mousemove", "0", "4"], check=True, env=env)
            time.sleep(.5)
            continue
        if action.startswith("@"):
            sp.run([str(Path(__file__).with_name("capture_desktop.sh")), action[1:]], check=True)
            continue
        if action.startswith("wait:"):
            time.sleep(float(action[5:]))
            continue
        if action.startswith("text:"):
            args = ["type", action[5:]]
        elif action.startswith(("+", "-")):
            args = ["click", "--repeat", action[1:], "--delay", "60", "5" if action[0] == "+" else "4"]
        elif "," in action:
            args = ["mousemove", *action.removeprefix("move:").split(",")]
            if not action.startswith("move:"):
                args.extend(["click", "1", "mousemove", "0", "5"])
        else:
            args = ["key", "--clearmodifiers", action]
        sp.run(["xdotool", *args], check=True, env=env)
        time.sleep(.46)


if __name__ == "__main__":
    drive(sys.argv[1:])
