#!/usr/bin/env bash
set -eu
exec python3 -B "$(dirname "$0")/android.py" "save:${1:?state required}"
