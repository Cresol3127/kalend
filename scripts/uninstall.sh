#!/usr/bin/env sh
# Uninstall Kalend for the current Linux user.
#
# Usage:
#   curl -fsSL https://raw.githubusercontent.com/Cresol3127/kalend/main/scripts/uninstall.sh | sh
#   ./scripts/uninstall.sh [--purge]
set -eu

INSTALL_DIR="${KALEND_INSTALL_DIR:-$HOME/.local/opt/kalend}"
BIN_DIR="${KALEND_BIN_DIR:-$HOME/.local/bin}"
LAUNCHER="$BIN_DIR/kalend"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
CONFIG_HOME="${XDG_CONFIG_HOME:-$HOME/.config}"
CACHE_HOME="${XDG_CACHE_HOME:-$HOME/.cache}"
JAVA_PREFS_DIR="$HOME/.java/.userPrefs/de/cresol/calendula"
DESKTOP_FILE="$DATA_HOME/applications/kalend.desktop"
ICON_FILE="$DATA_HOME/icons/hicolor/256x256/apps/kalend.png"
AUTOSTART_FILE="$CONFIG_HOME/autostart/calendula-desktop-reminders.desktop"

PURGE=0
for arg in "$@"; do
    case "$arg" in
        --purge) PURGE=1 ;;
        -h|--help)
            echo "Usage: uninstall.sh [--purge]"
            echo "  --purge   Also delete local SQLite calendar cache, settings, onboarding state, and crash reports"
            exit 0
            ;;
        *)
            echo "Unknown option: $arg" >&2
            exit 2
            ;;
    esac
done

if [ -x "$LAUNCHER" ]; then
    "$LAUNCHER" --quit >/dev/null 2>&1 || true
    sleep 1
fi

rm -rf "$INSTALL_DIR" "$LAUNCHER" "$DESKTOP_FILE" "$ICON_FILE" "$AUTOSTART_FILE"

if [ "$PURGE" -eq 1 ]; then
    rm -rf \
        "$DATA_HOME/calendula-desktop" \
        "$DATA_HOME/kalend" \
        "$CONFIG_HOME/calendula-desktop" \
        "$CONFIG_HOME/kalend" \
        "$CACHE_HOME/calendula-desktop" \
        "$CACHE_HOME/kalend" \
        "$JAVA_PREFS_DIR"
    echo "Removed Kalend and purged all local app data, settings, and onboarding state."
else
    echo "Removed Kalend (local calendars and settings were kept; pass --purge to remove them)."
fi

if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$DATA_HOME/applications" >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -t "$DATA_HOME/icons/hicolor" >/dev/null 2>&1 || true
fi
