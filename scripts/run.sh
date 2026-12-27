#!/usr/bin/env bash
# Launch Kalend directly from the built distributable, rebuilding only when
# missing or stale, and detaching from the terminal by default.
#
# Flags (consumed by this wrapper):
#   --rebuild, -r      Force rebuilding :desktop:createDistributable first
#   --foreground, -f   Keep the app attached to this terminal instead of detaching
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

rebuild=0
foreground=0
app_args=()
for arg in "$@"; do
    case "$arg" in
        --rebuild|-r) rebuild=1 ;;
        --foreground|-f) foreground=1 ;;
        *) app_args+=("$arg") ;;
    esac
done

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

app_bin="$root/desktop/build/compose/binaries/main/app/kalend/bin/kalend"

needs_build() {
    [[ "$rebuild" -eq 1 || ! -x "$app_bin" ]] && return 0
    [[ -n "$(find "$root/core/src" "$root/desktop/src" -type f -newer "$app_bin" -print -quit 2>/dev/null)" ]]
}

if needs_build; then
    if ! has_libgl && command -v nix >/dev/null 2>&1 && [[ -f "$root/flake.nix" ]]; then
        nix develop "$root" --command ./gradlew :desktop:createDistributable
    else
        ./gradlew :desktop:createDistributable
    fi
fi

launch_cmd=("$app_bin" "${app_args[@]}")
if ! has_libgl && command -v nix >/dev/null 2>&1 && [[ -f "$root/flake.nix" ]]; then
    launch_cmd=(nix develop "$root" --command "$app_bin" "${app_args[@]}")
fi

if [[ "$foreground" -eq 1 ]]; then
    exec "${launch_cmd[@]}"
fi

nohup "${launch_cmd[@]}" >/dev/null 2>&1 &
disown 2>/dev/null || true
echo "Launched Kalend (pid $!)"
