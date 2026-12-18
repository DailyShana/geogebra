#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
work=$(cd -- "${1:?Pass a build directory}" && pwd)
version=20261202
toolchain="llvm-mingw-$version-ucrt-ubuntu-22.04-x86_64"
curl --fail --location --silent --show-error --retry 2 --max-time 180 \
    "https://github.com/mstorsjo/llvm-mingw/releases/download/$version/$toolchain.tar.xz" \
    --output "$work/toolchain.tar.xz"
printf '%s  %s\n' \
    a6e2251b0e80035795726afe6b8f5be7c095826ff28434188ce18c4b82f0802b \
    "$work/toolchain.tar.xz" | sha256sum --check --strict
tar -xJf "$work/toolchain.tar.xz" -C "$work"

icon="$scripts/geogebra.ico"
cd "$work"
cp -- "$icon" geogebra.ico
"$work/$toolchain/bin/x86_64-w64-mingw32-windres" "$scripts/launcher.rc" launcher-resources.o
"$work/$toolchain/bin/x86_64-w64-mingw32-clang" \
    -Wall -Wextra -Werror -Os -mwindows -municode -Wl,--no-insert-timestamp \
    "$scripts/launcher.c" launcher-resources.o -lole32 -lshell32 -luuid -o GeoGebra.exe
bash "$scripts/preview/build.sh" "$work" "$work/$toolchain"
