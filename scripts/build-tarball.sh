#!/usr/bin/env bash
# Build a portable x86-64 Linux .tar.gz distributable (no FUSE required).
#
# Usage: scripts/build-tarball.sh [version]
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

version="${1:-$(sed -n 's/^version = "\([^"]*\)"/\1/p' build.gradle.kts | head -n1)}"
if [[ -z "$version" ]]; then
    echo "could not determine version; pass it as the first argument" >&2
    exit 1
fi

./gradlew :desktop:createDistributable -PappVersion="$version" -Pversion="$version"

app_src="desktop/build/compose/binaries/main/app/kalend"
if [[ ! -d "$app_src" ]]; then
    echo "distributable not found at $app_src" >&2
    exit 1
fi

stage="$(mktemp -d)"
trap 'rm -rf "$stage"' EXIT

bundle_name="kalend-$version-linux-x86_64"
mkdir -p "$stage/$bundle_name" dist
cp -a "$app_src/." "$stage/$bundle_name/"
cp -a desktop/icons/kalend.png "$stage/$bundle_name/kalend.png"
cp -a desktop/kalend.desktop "$stage/$bundle_name/kalend.desktop"

archive="dist/$bundle_name.tar.gz"
tar -C "$stage" -czf "$archive" "$bundle_name"
(cd dist && sha256sum "$bundle_name.tar.gz" > "$bundle_name.tar.gz.sha256")

echo "built $archive"
echo "sha256: $(cat "$archive.sha256")"
