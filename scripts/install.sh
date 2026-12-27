#!/usr/bin/env sh
# Install Kalend for the current Linux user (no root, no FUSE required).
#
# Usage:
#   curl -fsSL https://raw.githubusercontent.com/Cresol3127/kalend/main/scripts/install.sh | sh
#   ./scripts/install.sh [--from-source]
set -eu

REPO="Cresol3127/kalend"
INSTALL_DIR="${KALEND_INSTALL_DIR:-$HOME/.local/opt/kalend}"
BIN_DIR="${KALEND_BIN_DIR:-$HOME/.local/bin}"
LAUNCHER="$BIN_DIR/kalend"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
DESKTOP_FILE="$DATA_HOME/applications/kalend.desktop"
ICON_FILE="$DATA_HOME/icons/hicolor/256x256/apps/kalend.png"

FROM_SOURCE=0
for arg in "$@"; do
    case "$arg" in
        --from-source) FROM_SOURCE=1 ;;
        -h|--help)
            echo "Usage: install.sh [--from-source]"
            exit 0
            ;;
        *)
            echo "Unknown option: $arg" >&2
            exit 2
            ;;
    esac
done

arch="$(uname -m)"
if [ "$(uname -s)" != "Linux" ] || [ "$arch" != "x86_64" ]; then
    echo "Kalend prebuilt bundles currently support Linux x86_64 (detected: $(uname -s) $arch)." >&2
    echo "Run from source with JDK 21: ./scripts/run.sh" >&2
    exit 1
fi

stop_running() {
    if [ -x "$LAUNCHER" ]; then
        "$LAUNCHER" --quit >/dev/null 2>&1 || true
    fi
}

write_wrapper() {
    mkdir -p "$BIN_DIR"
    cat > "$LAUNCHER" <<EOF
#!/usr/bin/env sh
set -eu
INSTALL_DIR="$INSTALL_DIR"
# Ensure libGL.so.1 is discoverable on NixOS without requiring FUSE.
if [ -n "\${NIX_LD_LIBRARY_PATH:-}" ] && [ -d "\$NIX_LD_LIBRARY_PATH" ]; then
    export LD_LIBRARY_PATH="\$NIX_LD_LIBRARY_PATH\${LD_LIBRARY_PATH:+:\$LD_LIBRARY_PATH}"
fi
if [ -d "/run/opengl-driver/lib" ]; then
    export LD_LIBRARY_PATH="/run/opengl-driver/lib\${LD_LIBRARY_PATH:+:\$LD_LIBRARY_PATH}"
fi
if [ -e "/etc/NIXOS" ] && ! printf '%s' "\${LD_LIBRARY_PATH:-}" | grep -q 'libglvnd'; then
    for d in /nix/store/*-libglvnd-*/lib; do
        if [ -e "\$d/libGL.so.1" ]; then
            export LD_LIBRARY_PATH="\$d\${LD_LIBRARY_PATH:+:\$LD_LIBRARY_PATH}"
            break
        fi
    done
fi
exec "\$INSTALL_DIR/bin/kalend" "\$@"
EOF
    chmod +x "$LAUNCHER"
}

install_desktop_entry() {
    icon_src="$1"
    mkdir -p "$(dirname "$ICON_FILE")" "$(dirname "$DESKTOP_FILE")"
    if [ -f "$icon_src" ]; then
        cp "$icon_src" "$ICON_FILE"
    fi
    cat > "$DESKTOP_FILE" <<EOF
[Desktop Entry]
Type=Application
Version=1.0
Name=Kalend
GenericName=Calendar
Comment=An unofficial Material 3 Expressive calendar for the Linux desktop, based on Calendula
Exec="$LAUNCHER" %U
Icon=kalend
Terminal=false
Categories=Office;Calendar;
MimeType=text/calendar;text/x-vcalendar;application/ics;
Keywords=calendar;caldav;events;agenda;schedule;kalend;
StartupNotify=true
StartupWMClass=de-cresol-calendula-MainKt
X-Calendula-Managed=true
EOF
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database "$DATA_HOME/applications" >/dev/null 2>&1 || true
    fi
    if command -v gtk-update-icon-cache >/dev/null 2>&1; then
        gtk-update-icon-cache -q -t "$DATA_HOME/icons/hicolor" >/dev/null 2>&1 || true
    fi
}

install_from_source() {
    src_dir="$1"
    echo "Building Kalend from source in $src_dir (requires JDK 21)..."
    (cd "$src_dir" && ./gradlew --no-daemon :desktop:createDistributable)
    app_src="$src_dir/desktop/build/compose/binaries/main/app/kalend"
    if [ ! -d "$app_src" ]; then
        echo "Build succeeded but distributable not found at $app_src" >&2
        exit 1
    fi
    stop_running
    rm -rf "$INSTALL_DIR"
    mkdir -p "$(dirname "$INSTALL_DIR")"
    cp -a "$app_src" "$INSTALL_DIR"
    write_wrapper
    install_desktop_entry "$src_dir/desktop/icons/kalend.png"
}

find_release_tarball_url() {
    if ! command -v curl >/dev/null 2>&1; then
        return 1
    fi
    curl -fsSL "https://api.github.com/repos/$REPO/releases" 2>/dev/null \
        | grep -o '"browser_download_url":[[:space:]]*"[^"]*kalend-[^"]*-linux-x86_64\.tar\.gz"' \
        | head -n 1 \
        | sed 's/.*"browser_download_url":[[:space:]]*"\([^"]*\)".*/\1/'
}

install_from_tarball() {
    url="$1"
    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT INT TERM
    echo "Downloading $url ..."
    curl -fL "$url" -o "$tmp/kalend.tar.gz"
    tar -xzf "$tmp/kalend.tar.gz" -C "$tmp"
    extracted="$(find "$tmp" -mindepth 1 -maxdepth 1 -type d | head -n 1)"
    if [ -z "$extracted" ] || [ ! -x "$extracted/bin/kalend" ]; then
        echo "Unexpected archive layout in $url" >&2
        exit 1
    fi
    stop_running
    rm -rf "$INSTALL_DIR"
    mkdir -p "$(dirname "$INSTALL_DIR")"
    cp -a "$extracted" "$INSTALL_DIR"
    write_wrapper
    install_desktop_entry "$INSTALL_DIR/kalend.png"
}

if [ "$FROM_SOURCE" -eq 0 ]; then
    tarball_url="$(find_release_tarball_url || true)"
    if [ -n "$tarball_url" ]; then
        install_from_tarball "$tarball_url"
    elif [ -f "./gradlew" ] && [ -f "./desktop/build.gradle.kts" ]; then
        echo "No prebuilt .tar.gz release found yet; building from this checkout..."
        install_from_source "$(pwd)"
    else
        echo "No prebuilt .tar.gz release found on GitHub yet; cloning and building from source..."
        tmp_clone="$(mktemp -d)"
        trap 'rm -rf "$tmp_clone"' EXIT INT TERM
        git clone --depth 1 "https://github.com/$REPO.git" "$tmp_clone/kalend"
        install_from_source "$tmp_clone/kalend"
    fi
else
    if [ -f "./gradlew" ] && [ -f "./desktop/build.gradle.kts" ]; then
        install_from_source "$(pwd)"
    else
        tmp_clone="$(mktemp -d)"
        trap 'rm -rf "$tmp_clone"' EXIT INT TERM
        git clone --depth 1 "https://github.com/$REPO.git" "$tmp_clone/kalend"
        install_from_source "$tmp_clone/kalend"
    fi
fi

echo ""
echo "Kalend installed!"
echo "  App:     $INSTALL_DIR"
echo "  Command: $LAUNCHER"
echo "  Menu:    $DESKTOP_FILE"
case ":$PATH:" in
    *":$BIN_DIR:"*) ;;
    *) echo "  Note: add $BIN_DIR to your PATH to run 'kalend' from any terminal." ;;
esac
