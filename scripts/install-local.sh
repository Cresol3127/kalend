#!/usr/bin/env bash
# Install the packaged app image into ~/.local/opt and refresh its AppCDS archive.
#
# Usage: scripts/install-local.sh [--no-build]
#
# The Compose app image starts noticeably faster when the JVM can map a class
# data sharing archive, but the archive records the absolute class path of the
# installed jars, so it has to be dumped after the copy, from the installed
# directory, with the same JDK the launcher runs. This script does that: build,
# swap the install directory (keeping a timestamped backup), write the launcher
# argument file, train on the real UI, and dump `calendula.jsa` beside the jars.
#
# A rebuild changes the jar names, which invalidates the archive; rerun this
# script after every build. A missing archive only costs startup time: the JVM
# ignores it and boots normally.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

dest="${CALENDULA_INSTALL_DIR:-$HOME/.local/opt/kalend}"
launcher="${CALENDULA_LAUNCHER:-$HOME/.local/bin/kalend}"
app_src="desktop/build/compose/binaries/main/app/kalend"
build=1
for arg in "$@"; do
    case "$arg" in
        --no-build) build=0 ;;
        *) echo "unknown option: $arg" >&2; exit 2 ;;
    esac
done

if [[ $build -eq 1 ]]; then
    ./gradlew :desktop:createDistributable
fi
if [[ ! -d "$app_src" ]]; then
    echo "app image not found: $app_src (run ./gradlew :desktop:createDistributable)" >&2
    exit 1
fi
if [[ $build -eq 0 ]]; then
    # --no-build copies whatever the last distributable build produced; refuse
    # when sources are newer, or the install silently keeps old code.
    stale=$(find core/src desktop/src -name '*.kt' -newer "$app_src/lib/app" -print -quit 2>/dev/null || true)
    if [[ -n "$stale" ]]; then
        echo "app image is older than $stale; rerun without --no-build" >&2
        exit 1
    fi
fi

sock="${XDG_RUNTIME_DIR:-/tmp}/calendula-desktop.sock"
if [[ -x "$launcher" ]]; then
    "$launcher" --quit >/dev/null 2>&1 || true
fi
for _ in $(seq 50); do
    [[ ! -S "$sock" ]] && break
    sleep 0.1
done

if [[ -d "$dest" ]]; then
    backup="$dest-backup.$(mktemp -u XXXXXX)"
    cp -a "$dest" "$backup"
    echo "backup: $backup"
fi
rm -rf "$dest"
mkdir -p "$(dirname "$dest")"
cp -a "$app_src" "$dest"

app="$dest/lib/app"
chmod -R u+w "$app"
printf -- '--class-path=%s/*\n' "$app" > "$app/calendula.args"

if ! command -v java >/dev/null 2>&1; then
    echo "warning: no java on PATH; skipping AppCDS archive" >&2
    exit 0
fi

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

echo "training on the installed app..."
JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Xlog:class+load=info:file=$tmp/classes.log" \
    "$launcher" >/dev/null 2>&1 &
train_pid=$!
for _ in $(seq 300); do
    [[ -S "$sock" ]] && break
    sleep 0.1
done
# Let lazily loaded screens and dialogs register their classes too.
sleep 6
"$launcher" --quit >/dev/null 2>&1 || true
wait "$train_pid" 2>/dev/null || true

awk '/\[class,load\]/ && $2 !~ /\$\$|\/lambda/ { print $2 }' "$tmp/classes.log" |
    awk '!seen[$0]++' > "$tmp/classlist.txt"
classes=$(wc -l < "$tmp/classlist.txt")
if [[ "$classes" -lt 1000 ]]; then
    echo "warning: only $classes classes recorded; leaving the app without an archive" >&2
    exit 1
fi

echo "dumping AppCDS archive for $classes classes..."
rm -f "$app/calendula.jsa"
java -Xshare:dump \
    -XX:SharedClassListFile="$tmp/classlist.txt" \
    -XX:SharedArchiveFile="$app/calendula.jsa" \
    -cp "$app/*" >/dev/null 2>"$tmp/dump.log" || {
    echo "warning: AppCDS dump failed:" >&2
    tail -5 "$tmp/dump.log" >&2
    exit 1
}
chmod 444 "$app/calendula.jsa"

# A dump for a different JDK or jar set is rejected at runtime; catch that now
# instead of quietly losing the speedup.
if ! java -Xshare:auto -XX:SharedArchiveFile="$app/calendula.jsa" -cp "$app/*" -version \
    >/dev/null 2>"$tmp/verify.log"; then
    echo "warning: archive verification run failed" >&2
fi
if grep -qiE 'bad magic|mismatch|not compatible' "$tmp/verify.log"; then
    echo "warning: archive is not usable by this JVM:" >&2
    grep -iE 'bad magic|mismatch|not compatible' "$tmp/verify.log" >&2
    exit 1
fi

data_home="${XDG_DATA_HOME:-$HOME/.local/share}"
install -Dm644 desktop/icons/kalend.png "$data_home/icons/hicolor/256x256/apps/kalend.png"
install -Dm644 desktop/kalend.desktop "$data_home/applications/kalend.desktop"
sed -i "s|^Exec=.*|Exec=$launcher %U|" "$data_home/applications/kalend.desktop"
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -t "$data_home/icons/hicolor" >/dev/null 2>&1 || true
fi
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$data_home/applications" >/dev/null 2>&1 || true
fi

echo "installed $dest"
echo "archive: $(du -h "$app/calendula.jsa" | cut -f1) at $app/calendula.jsa"
