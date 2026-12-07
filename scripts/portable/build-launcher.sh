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

icon="$scripts/../../source/desktop/desktop/src/main/resources/org/geogebra/desktop/gui/images/geogebra64.png"
cd "$work"
python3 - "$icon" <<'PY'
from pathlib import Path
import struct
import sys

image = Path(sys.argv[1]).read_bytes()
assert image[:8] == b"\x89PNG\r\n\x1a\n" and image[12:16] == b"IHDR"
width, height = struct.unpack_from(">II", image, 16)
assert (width, height) == (64, 64)
header = struct.pack("<HHHBBBBHHII", 0, 1, 1, width, height, 0, 0, 1, 32, len(image), 22)
Path("geogebra.ico").write_bytes(header + image)
PY
printf '%s\n' '101 ICON "geogebra.ico"' > launcher.rc
"$work/$toolchain/bin/x86_64-w64-mingw32-windres" launcher.rc launcher-icon.o
"$work/$toolchain/bin/x86_64-w64-mingw32-clang" \
    -Wall -Wextra -Werror -Os -mwindows -municode -Wl,--no-insert-timestamp \
    "$scripts/launcher.c" launcher-icon.o -o GeoGebra.exe
