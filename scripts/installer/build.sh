#!/usr/bin/env bash
set -euo pipefail

: "${JAVA_HOME:?Set JAVA_HOME to a Java 17 JDK}"
scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
portable=$(realpath "${1:?Pass the Windows portable ZIP}")
tag=${2:?Pass the mod release tag}
output=${3:?Pass an output directory}
[[ $tag =~ ^mod-v([0-9]{1,8}\.[0-9]{1,8}\.[0-9]{1,8}\.[0-9]{1,8})-[0-9]{1,8}$ ]]
version=${BASH_REMATCH[1]}
generation=$(<"$scripts/generation")
[[ $generation =~ ^[1-9][0-9]{0,8}$ ]]
mkdir -p -- "$output"
output=$(realpath "$output")

work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
umask 077
python3 - "$portable" "$work" "$version" <<'PYCODE'
from pathlib import Path
import sys
from zipfile import ZipFile

archive, work, version = sys.argv[1:]
with ZipFile(archive) as portable:
    roots = {Path(name).parts[0] for name in portable.namelist()}
    root, = roots
    if portable.read(f"{root}/version.txt").decode().strip() != version:
        raise ValueError("The release tag does not match the packaged GeoGebra version")
    portable.extractall(work)
Path(work, root).rename(Path(work, "app"))
PYCODE
mkdir -p "$work/classes" "$work/release"
app="$work/app"
test -f "$app/GeoGebra.exe" && test -f "$app/jre/bin/java.exe"
"$JAVA_HOME/bin/javac" --release 17 -d "$work/classes" "$scripts/"*.java
"$JAVA_HOME/bin/jar" --create --file "$app/updater.jar" --main-class InstalledGeoGebra -C "$work/classes" .

public_key=
if [[ -n ${WINDOWS_UPDATE_SIGNING_KEY:-} ]]; then
    printf '%s\n' "$WINDOWS_UPDATE_SIGNING_KEY" > "$work/key.pem"
    unset WINDOWS_UPDATE_SIGNING_KEY
    openssl pkey -in "$work/key.pem" -pubout -outform DER -out "$work/public.der"
    if ! openssl pkey -pubin -inform DER -in "$work/public.der" -text_pub -noout \
        | grep '^ED25519 Public-Key:' > /dev/null; then
        printf '%s\n' 'WINDOWS_UPDATE_SIGNING_KEY must contain an Ed25519 private key.' >&2
        exit 1
    fi
    public_key=$(openssl base64 -A -in "$work/public.der")
    payload=GeoGebra-Classic-5-Windows-update.zip
    feed=geogebra-windows-update.properties
    python3 - "$app" "$work/release/$payload" <<'PYCODE'
from pathlib import Path
import sys
from zipfile import ZIP_DEFLATED, ZipFile

app, payload = map(Path, sys.argv[1:])
with ZipFile(payload, "w", ZIP_DEFLATED) as update:
    for jar in sorted(app.glob("*.jar")):
        if jar.name != "updater.jar":
            update.write(jar, jar.name)
PYCODE
    hash=$(sha256sum "$work/release/$payload")
    printf 'tag=%s\ninstallerGeneration=%s\nsize=%s\nsha256=%s\n' \
        "$tag" "$generation" "$(wc -c < "$work/release/$payload")" "${hash%% *}" \
        > "$work/release/$feed"
    openssl pkeyutl -sign -rawin -inkey "$work/key.pem" \
        -in "$work/release/$feed" -out "$work/release/$feed.sig"
    rm -- "$work/key.pem"
else
    printf '%s\n' 'No Windows update key configured. This installer has automatic checks disabled.'
fi
printf 'tag=%s\ninstallerGeneration=%s\npublicKey=%s\n' \
    "$tag" "$generation" "$public_key" > "$app/installer.properties"

installer=GeoGebra-Classic-5-Windows-x86_64-Setup.exe
logo="$scripts/../../source/shared/common/src/main/resources/org/geogebra/common/icons/svg/web/matDesignIcons/burgerMenu/geogebra_color.svg"
python3 - "$logo" "$work" <<'PYCODE'
from pathlib import Path
from struct import pack
from subprocess import check_output
import sys

logo, work = map(Path, sys.argv[1:])
sizes = (16, 24, 32, 48, 64, 128, 256)
directory = bytearray(pack("<HHH", 0, 1, len(sizes)))
images = bytearray()
for size in sizes:
    png = check_output(["rsvg-convert", "--width", str(size), "--height", str(size), str(logo)])
    offset = 6 + 16 * len(sizes) + len(images)
    directory.extend(pack("<BBBBHHII", size % 256, size % 256, 0, 0, 1, 32, len(png), offset))
    images.extend(png)
(work / "geogebra.ico").write_bytes(directory + images)

# Remove only packaged files, including when a user chooses a custom install directory.
app = work / "app"
paths = sorted(app.rglob("*"), key=lambda path: (-len(path.parts), path.as_posix()))
with (work / "remove-files.nsh").open("w") as uninstall:
    for path in paths:
        relative = path.relative_to(app)
        if any(character in str(relative) for character in '$"\r\n'):
            raise ValueError(f"Unsupported installer path: {relative}")
        command = "RMDir" if path.is_dir() else "Delete"
        windows_path = "\\".join(relative.parts)
        print(f'{command} "$INSTDIR\\{windows_path}"', file=uninstall)
PYCODE
makensis -V3 "-DOUTPUT=$work/release/$installer" "-DAPP_DIR=$app" \
    "-DTAG=$tag" "-DVERSION=$version" "-DICON=$work/geogebra.ico" \
    "-DREMOVE_FILES=$work/remove-files.nsh" "$scripts/windows.nsi"
(
    cd "$work"
    python3 "$scripts/write-msi.py" "$tag" "$version"
    wixl -a x64 -o "release/${installer%.exe}.msi" geogebra.wxs
)
(
    cd "$work/release"
    shopt -s nullglob
    for file in *.exe *.msi *.zip; do
        sha256sum "$file" > "$file.sha256"
    done
)
rm -f -- "$output"/GeoGebra-Classic-5-Windows-update.zip{,.sha256} \
    "$output"/geogebra-windows-update.properties{,.sig}
cp -p -- "$work/release/"* "$output/"
