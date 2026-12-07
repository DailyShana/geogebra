#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
cd "$scripts/../.."
: "${JAVA_HOME:?Set JAVA_HOME to a Java 17 JDK}"
output=${1:-release/GeoGebra-Classic-5-Linux-x86_64-portable.zip}
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

reference=GeoGebra-Linux-Portable-5-4-938-0
curl --fail --location --silent --show-error --retry 2 --max-time 180 \
    "https://download.geogebra.org/installers/5.4/$reference.tar.bz2" \
    --output "$work/reference.tar.bz2"
printf '%s  %s\n' \
    9f0a88b38d5a9cb203329627391c922228d92d689a75bcd79966fbba6ed0cb62 \
    "$work/reference.tar.bz2" | sha256sum --check --strict
python3 - "$work" <<'PY'
import sys
import tarfile
from pathlib import Path

work = Path(sys.argv[1])
with tarfile.open(work / "reference.tar.bz2") as archive:
    archive.extractall(work, filter="data")
PY

./gradlew --no-daemon --console=plain -p source/desktop :desktop:installDist
gradle_home=${GRADLE_USER_HOME:-"$HOME/.gradle"}
gradle_version=$(sed -n 's@^distributionUrl=.*gradle-\(.*\)-bin\.zip$@\1@p' gradle/wrapper/gradle-wrapper.properties)
gradle=$(find "$gradle_home/wrapper/dists/gradle-$gradle_version-bin" -path "*/gradle-$gradle_version/bin/gradle" -type f -print -quit)
test -x "$gradle"
distribution=source/desktop/desktop/build/install/desktop
version=$(sed -nE 's/^\s*String VERSION_STRING = "([0-9.]+)";$/\1/p' \
    source/shared/common/src/main/java/org/geogebra/common/GeoGebraConstants.java)
python3 "$scripts/rewrite-jars.py" --distribution "$distribution" --jdk17 "$JAVA_HOME" --output "$work/app"
python3 "$scripts/package.py" \
    --distribution "$distribution" --app-lib "$work/app" --reference "$work/$reference" \
    --ownership "$scripts/class-ownership.json" --package-ownership "$scripts/package-ownership.json" \
    --version "$version" --source-commit "$(git rev-parse HEAD)" --variant source \
    --java "$JAVA_HOME/bin/java" --gradle "$gradle" --output "$output"
