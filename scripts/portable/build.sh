#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
cd "$scripts/../.."
: "${JAVA_HOME:?Set JAVA_HOME to a Java 17 JDK}"
platform=${2:-linux}
case "$platform" in
    linux)
        archive=GeoGebra-Linux-Portable-5-4-938-0.tar.bz2
        digest=9f0a88b38d5a9cb203329627391c922228d92d689a75bcd79966fbba6ed0cb62
        reference=GeoGebra-Linux-Portable-5-4-938-0
        platform_label=Linux
        ;;
    windows)
        archive=GeoGebra-Windows-Portable-5-4-938-0.zip
        digest=34e9c89388ed03e26be8d15701160486a3cc9d138f412e97509e11820e8e12a4
        reference='GeoGebra 5.4.938.0'
        platform_label=Windows
        ;;
    *)
        printf 'Unsupported platform %s (use linux or windows)\n' "$platform" >&2
        exit 2
        ;;
esac
output=${1:-release/GeoGebra-Classic-5-$platform_label-x86_64-portable.zip}
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

curl --fail --location --silent --show-error --retry 2 --max-time 180 \
    "https://download.geogebra.org/installers/5.4/$archive" \
    --output "$work/$archive"
printf '%s  %s\n' "$digest" "$work/$archive" | sha256sum --check --strict
python3 - "$work/$archive" <<'PYCODE'
import sys
import tarfile
from pathlib import Path
from zipfile import ZipFile

source = Path(sys.argv[1])
if source.suffix == ".zip":
    with ZipFile(source) as archive:
        archive.extractall(source.parent)
else:
    with tarfile.open(source) as archive:
        archive.extractall(source.parent, filter="data")
PYCODE

./gradlew --no-daemon --console=plain -I "$scripts/release.init.gradle" -p source/desktop :desktop:installDist
gradle_home=${GRADLE_USER_HOME:-"$HOME/.gradle"}
gradle_version=$(sed -n 's@^distributionUrl=.*gradle-\(.*\)-bin\.zip$@\1@p' gradle/wrapper/gradle-wrapper.properties)
gradle=$(find "$gradle_home/wrapper/dists/gradle-$gradle_version-bin" -path "*/gradle-$gradle_version/bin/gradle" -type f -print -quit)
test -x "$gradle"
distribution=source/desktop/desktop/build/install/desktop
version=$(sed -nE 's/^\s*String VERSION_STRING = "([0-9.]+)";$/\1/p' \
    source/shared/common/src/main/java/org/geogebra/common/GeoGebraConstants.java)
source_commit=$(git rev-parse HEAD)
mod_version=${3:-}
if [[ -z "$mod_version" ]]; then
    mod_version=$(git describe --tags --exact-match --match 'mod-v*' HEAD 2>/dev/null \
        || printf 'dev-%s' "${source_commit:0:12}")
fi
python3 "$scripts/rewrite-jars.py" --distribution "$distribution" --jdk17 "$JAVA_HOME" --output "$work/app"
launcher=()
if [[ "$platform" == windows ]]; then
    "$scripts/build-launcher.sh" "$work"
    launcher=(--windows-launcher "$work/GeoGebra.exe" --windows-preview "$work")
fi
python3 "$scripts/package.py" "${launcher[@]}" \
    --distribution "$distribution" --app-lib "$work/app" --reference "$work/$reference" --platform "$platform" \
    --ownership "$scripts/class-ownership.json" --package-ownership "$scripts/package-ownership.json" \
    --version "$version" --mod-version "$mod_version" --source-commit "$source_commit" --variant source \
    --java "$JAVA_HOME/bin/java" --gradle "$gradle" --output "$output"
