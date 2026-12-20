#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
exec python3 -B - "${1:?state required}" <<'PY'
import re, sys, subprocess
from desktop import xenv, OUT
name = sys.argv[1]
if not re.fullmatch(r"[\w.-]+", name):
    raise ValueError(name)
subprocess.run(["magick", "import", "-window", "root", str(OUT / f"{name}.desktop.png")],
               check=True, env=xenv())
PY
