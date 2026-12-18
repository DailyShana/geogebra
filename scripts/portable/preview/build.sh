#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
work=$(cd -- "${1:?Pass the build directory}" && pwd)
toolchain=$(cd -- "${2:?Pass the MinGW toolchain directory}" && pwd)
cc="$toolchain/bin/x86_64-w64-mingw32-clang"
cxx="$toolchain/bin/x86_64-w64-mingw32-clang++"

version=3.1.1
src="$work/miniz-$version"
archive="$work/miniz.tar.gz"
if [[ ! -f "$archive" ]]; then
    curl --fail --location --silent --show-error --retry 2 --max-time 120 \
        "https://codeload.github.com/richgel999/miniz/tar.gz/refs/tags/$version" --output "$archive"
fi
printf '%s  %s\n' \
    8bb29c7bd6f22356e5583e794bed4a0b3e6dfcbcadb49974fc9270ccca1e5557 "$archive" \
    | sha256sum --check --strict
tar -xzf "$archive" -C "$work"
# CMake normally generates this header. Miniz is linked into the preview DLL.
printf '%s\n' '#define MINIZ_EXPORT' > "$src/miniz_export.h"
features=(-DMINIZ_NO_STDIO -DMINIZ_NO_TIME -DMINIZ_NO_ZLIB_APIS -DMINIZ_NO_DEFLATE_APIS)
objects=()
for name in miniz miniz_tinfl miniz_zip; do
    "$cc" -Os "${features[@]}" -c "$src/$name.c" -o "$work/$name.o"
    objects+=("$work/$name.o")
done
"$cxx" -std=c++17 -Wall -Wextra -Werror -Os -static -shared -Wl,--no-insert-timestamp \
    -DUNICODE -D_UNICODE -I "$src" "${features[@]}" "$scripts/ggb-preview.cpp" "$scripts/exports.def" "${objects[@]}" \
    -lole32 -luuid -lwindowscodecs -lxmllite -lshlwapi -lcomctl32 -lmsimg32 -lgdi32 -luser32 \
    -o "$work/GeoGebraPreview.dll"
cp -- "$src/LICENSE" "$work/miniz-LICENSE.txt"
