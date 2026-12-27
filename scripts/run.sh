#!/usr/bin/env bash
# Run Kalend from source, automatically resolving libGL on NixOS.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

add_lib_dir() {
    local dir="$1"
    if [[ -d "$dir" && ":${LD_LIBRARY_PATH:-}:" != *":$dir:"* ]]; then
        export LD_LIBRARY_PATH="$dir${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
    fi
}

has_libgl() {
    if command -v ldconfig >/dev/null 2>&1 && ldconfig -p 2>/dev/null | grep -q 'libGL\.so\.1'; then
        return 0
    fi
    local IFS=':'
    for dir in ${LD_LIBRARY_PATH:-}; do
        [[ -e "$dir/libGL.so.1" ]] && return 0
    done
    return 1
}

if ! has_libgl; then
    [[ -n "${NIX_LD_LIBRARY_PATH:-}" ]] && add_lib_dir "$NIX_LD_LIBRARY_PATH"
    add_lib_dir "/run/opengl-driver/lib"
    if ! has_libgl; then
        for candidate in /nix/store/*-libglvnd-*/lib; do
            if [[ -e "$candidate/libGL.so.1" ]]; then
                add_lib_dir "$candidate"
                break
            fi
        done
    fi
fi

if ! has_libgl && command -v nix >/dev/null 2>&1 && [[ -f "$root/flake.nix" ]]; then
    exec nix develop "$root" --command ./gradlew :desktop:run "$@"
fi

exec ./gradlew :desktop:run "$@"
