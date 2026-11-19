#!/usr/bin/env bash
# Build a single-file AppImage from the Compose Desktop app image.
#
# Usage: scripts/build-appimage.sh [version]
#
# The version defaults to 0.1.0-dev. appimagetool is downloaded once into
# .cache/ and run with APPIMAGE_EXTRACT_AND_RUN so the build does not need
# FUSE. The resulting AppImage can be copied into the dotfiles repository.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

version="${1:-${VERSION:-0.1.0-dev}}"
app_name="calendula-desktop"
app_image="desktop/build/compose/binaries/main/app/$app_name"
work="desktop/build/appimage"
appdir="$work/Calendula.AppDir"
out_dir="dist"
out_file="$out_dir/$app_name-$version-x86_64.AppImage"
tool="${APPIMAGETOOL:-$root/.cache/appimagetool-x86_64.AppImage}"

./gradlew :desktop:createDistributable -PappVersion="$version"

if [[ ! -d "$app_image" ]]; then
  echo "app image not found: $app_image" >&2
  exit 1
fi

rm -rf "$appdir"
mkdir -p "$appdir"
cp -a "$app_image"/. "$appdir"/

install -m755 scripts/AppRun "$appdir/AppRun"
install -m644 desktop/calendula-desktop.desktop "$appdir/$app_name.desktop"
install -m644 desktop/icons/calendula.png "$appdir/$app_name.png"

# The build runs under a restrictive umask; appimagetool refuses to package
# files that other users cannot read.
chmod -R a+rX "$appdir"

mkdir -p "$out_dir"

if [[ ! -x "$tool" ]]; then
  echo "Downloading appimagetool into .cache/ ..."
  mkdir -p "$(dirname "$tool")"
  curl -fL --retry 3 -o "$tool" \
    https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage
  chmod +x "$tool"
fi

APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 \
  "$tool" --no-appstream "$appdir" "$out_file"

echo "AppImage written to $root/$out_file"
