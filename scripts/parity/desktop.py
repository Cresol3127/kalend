"""Keep the app, DAV server, X server and their lifetimes together."""
import os
import signal
import socket
import sqlite3
import struct
import subprocess as sp
import sys
import tempfile
import time
from contextlib import ExitStack
from pathlib import Path

from fixture import EVENTS, OUT, URL, seed


def free_display():
    # Xvfb -displayfd can take :0 on Hyprland: a live Xwayland server may
    # have only filesystem listeners, without the Linux abstract socket.
    sockets = {line.split()[-1].lstrip("@") for line in Path("/proc/net/unix").read_text().splitlines()}
    for number in range(100, 1000):
        path = f"/tmp/.X11-unix/X{number}"
        if any(os.path.lexists(p) or p in sockets for p in (path, path + "_", f"/tmp/.X{number}-lock")):
            continue
        return f":{number}"
    raise RuntimeError("No free high-numbered X display")


def owns_display(display, pid):
    if not display.startswith(":") or not display[1:].isdigit() or not 100 <= int(display[1:]) < 1000:
        return False
    if (Path("/proc") / str(pid) / "exe").resolve().name != "Xvfb":
        return False
    # X clients can use either transport. Refuse to run any GUI command
    # unless both lead to the exact Xvfb we launched.
    path = "/tmp/.X11-unix/X" + display[1:]
    for address in (path, "\0" + path):
        with socket.socket(socket.AF_UNIX) as sock:
            sock.settimeout(1)
            if sock.connect_ex(address) != 0:
                return False
            creds = sock.getsockopt(socket.SOL_SOCKET, socket.SO_PEERCRED, struct.calcsize("iII"))
            if struct.unpack("iII", creds)[:2] != (int(pid), os.getuid()):
                return False
    return True


def wait_for(test, proc, seconds=24):
    for _ in range(seconds * 10):
        if proc.poll() is not None:
            raise RuntimeError(f"{proc.args[0]} exited early")
        if value := test():
            return value
        time.sleep(.1)
    raise TimeoutError(proc.args[0])


def synced(root):
    # The first frame may still show the built-in demo while DAV sync runs.
    # Only inspect this launch's private database, and never create a file.
    for db in (root / "data/calendula-desktop/accounts").glob("*.sqlite"):
        if not db.resolve().is_relative_to(root.resolve()):
            raise RuntimeError("Database outside fixture directory")
        try:
            with ExitStack() as files:
                con = sqlite3.connect(db.as_uri() + "?mode=ro", uri=True, timeout=.1)
                files.callback(con.close)
                if con.execute("SELECT count(*) FROM events").fetchone()[0] == len(EVENTS):
                    return True
        except sqlite3.OperationalError:
            pass  # Schema creation or transaction still in progress.
    return False


def stop(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=4)
        except sp.TimeoutExpired:
            proc.kill()
            proc.wait()


def prefs(root, **values):
    root.mkdir(parents=True, exist_ok=True)
    entries = "".join(f'<entry key="{k}" value="{v}"/>' for k, v in values.items())
    (root / "prefs.xml").write_text(
        '<?xml version="1.0" encoding="UTF-8" standalone="no"?>'
        '<!DOCTYPE map SYSTEM "http://java.sun.com/dtd/preferences.dtd">'
        f'<map MAP_XML_VERSION="1.0">{entries}</map>')


def run(stack, mode="DARK", size="412x915", view="MONTH", *flags):
    width, height = map(int, size.split("x"))
    if mode not in ("DARK", "LIGHT", "SYSTEM") or not view.isidentifier():
        raise ValueError("invalid mode or view")
    base = OUT / "env"
    base.mkdir(parents=True, exist_ok=True)
    root = Path(tempfile.mkdtemp(dir=base))
    for sub in ("config", "data", "cache", "state", "runtime", "bin", "tmp"):
        (root / sub).mkdir(mode=0o700)
    for command, body in {"secret-tool": 'if [ "$1" = lookup ]; then echo x; fi',
                          "qs": "exit 0"}.items():
        stub = root / "bin" / command
        stub.write_text("#!/bin/sh\n" + body + "\n")
        stub.chmod(0o700)
    env = dict(HOME=str(root), PATH=f"{root}/bin:{os.environ['PATH']}", GDK_SCALE="1",
               CALENDULA_CALDAV_URL=URL, CALENDULA_UI_SCALE="1", TZ="UTC", LANG="C.UTF-8",
               SKIKO_RENDER_API="SOFTWARE", DBUS_SESSION_BUS_ADDRESS="unix:path=" + str(root / "no-bus"),
               TMPDIR=str(root / "tmp"))
    for key in ("PYTHONPATH", "JAVA_HOME", "FONTCONFIG_FILE", "LD_LIBRARY_PATH"):
        if key in os.environ:
            env[key] = os.environ[key]
    for name in ("config", "data", "cache", "state", "runtime"):
        env["XDG_" + name.upper() + ("_DIR" if name == "runtime" else "_HOME")] = str(root / name)
    node = root / ".java/.userPrefs/de/cresol/calendula/desktop"
    prefs(node, **{"appearance-mode": mode, "default-view": view})
    prefs(node / "caldav", **{"service-url": URL, "username": "fixture", "has-password": "true"})
    if mode == "SYSTEM":
        gtk = root / "config/gtk-3.0"
        gtk.mkdir()
        (gtk / "settings.ini").write_text("[Settings]\ngtk-application-prefer-dark-theme=1\n")
        (gtk / "gtk.css").write_text("@define-color window_bg_color #292522;\n"
                                     "@define-color window_fg_color #f1e6cc;\n"
                                     "@define-color accent_bg_color #fabd2f;\n"
                                     "@define-color card_bg_color #393430;\n")

    def launch(cmd, **kwargs):
        log = stack.enter_context((root / (Path(cmd[0]).name + ".log")).open("w"))
        child = sp.Popen(cmd, cwd=root, env=env, stderr=log, stdout=log, **kwargs)
        stack.callback(stop, child)
        return child

    print(root, flush=True)
    cfg = root / "radicale.conf"
    cfg.write_text(f"[server]\nhosts = 127.0.0.1:5299\n[auth]\ntype = none\n"
                   f"[storage]\nfilesystem_folder = {root}/dav\n")
    with socket.socket() as probe:
        probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        probe.bind(("127.0.0.1", 5299))
    dav = launch(["radicale", "-C", str(cfg)])

    def ready():
        with socket.socket() as sock:
            return sock.connect_ex(("127.0.0.1", 5299)) == 0
    wait_for(ready, dav)
    seed()
    display = free_display()
    xserver = launch(["Xvfb", display, "-noreset", "-nolisten", "tcp", "-screen", "0",
                      f"{width}x{height}x24", "-dpi", "96"])
    wait_for(lambda: owns_display(display, xserver.pid), xserver)
    env["DISPLAY"] = display
    app = launch(["java", "-Dsun.java2d.uiScale=1", f"-Duser.home={root}",
                  f"-Djava.util.prefs.userRoot={root}", "-Duser.language=en", "-Duser.country=US",
                  f"-Djava.io.tmpdir={root}/tmp", "-cp", (OUT / "classpath").read_text(),
                  "de.cresol.calendula.MainKt", *(flags or ["--date", "2027-02-10"])])
    window = wait_for(lambda: sp.run(["xdotool", "search", "--onlyvisible", "--name", "^Calendula Desktop$"],
                                     env=env, capture_output=True, text=True).stdout.strip(), app)
    sp.check_call(["xdotool", "windowsize", window, str(width), str(height), "windowmove", window,
                   "0", "0", "windowfocus", window, "mousemove", "0", str(height - 1)], env=env)
    wait_for(lambda: synced(root), app, seconds=60)
    time.sleep(.8)
    marker = OUT / "display"
    ipc = OUT / f"socket-{os.getpid()}"
    ipc.write_text(str(root / "runtime/calendula-desktop.sock"))
    stack.callback(ipc.unlink, missing_ok=True)
    marker.write_text(f"{env['DISPLAY']} {xserver.pid} {os.getpid()} {window}")
    stack.callback(marker.unlink, missing_ok=True)
    print("Isolated Xvfb ready", marker.read_text(), flush=True)
    app.wait()


def xenv():
    display, pid, _, _ = (OUT / "display").read_text().split()
    if not owns_display(display, pid):
        raise RuntimeError("No isolated Xvfb")
    return dict(DISPLAY=display, PATH=os.environ["PATH"], HOME=str(OUT / "env"))


if __name__ == "__main__":
    if sys.argv[1:2] == ["x"]:
        sp.check_call(["xdotool", *sys.argv[2:]], env=xenv())
    elif sys.argv[1:] == ["stop"]:
        xenv()
        pid = (OUT / "display").read_text().split()[2]
        if b"desktop.py" not in (Path("/proc") / pid / "cmdline").read_bytes():
            raise RuntimeError("No desktop harness")
        os.kill(int(pid), signal.SIGTERM)
    else:
        signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
        with ExitStack() as stack:
            run(stack, *sys.argv[1:])
