#!/usr/bin/env python3
"""Shrink desktop application JARs and strip their debug attributes."""

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZipFile

VERSION = "7.10.0"
PUBLISHER_SHA256 = "5aa88c434766a057a2ead3412acc01022bb444f9f1bfbae690a1d48b2006b242"
RELEASE_URL = f"https://github.com/Guardsquare/proguard/releases/download/v{VERSION}/proguard-{VERSION}.zip"
APPLICATION_JARS = (
    "canvas-base.jar",
    "canvas-desktop.jar",
    "common-jre.jar",
    "common.jar",
    "desktop.jar",
    "editor-base-1.0.jar",
    "editor-desktop.jar",
    "giac-jni.jar",
    "jogl2.jar",
    "keyboard-base.jar",
    "renderer-base-0.1.jar",
    "renderer-desktop.jar",
)
RULES = """\
-dontobfuscate
-dontoptimize
-keepdirectories
-keepattributes Exceptions,Signature,*Annotation*,InnerClasses,EnclosingMethod,MethodParameters,NestHost,NestMembers,Record,PermittedSubclasses

-keep public class org.geogebra.desktop.GeoGebra {
    public static void main(java.lang.String[]);
}
-keep public class org.geogebra.desktop.GeoGebra3D {
    public static void main(java.lang.String[]);
}
-keep class geogebra.GeoGebra3D {
    public static void main(java.lang.String[]);
}

# Desktop scripting, reflective FreeHEP service lookup, JNI and font lookup.
-keep class **.plugin.** { *; }
-keep class org.freehep.** { *; }
-keep class javagiac.** { *; }
-keep class com.himamis.retex.** { *; }
-keep class org.geogebra.common.jre.headless.** { *; }
-keepclasseswithmembers class * {
    native <methods>;
}
-keepclassmembers class * implements java.io.Serializable { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
"""


def release_jar(tools):
    tools.mkdir(exist_ok=True)
    archive = tools / f"proguard-{VERSION}.zip"
    with tempfile.TemporaryDirectory(prefix="proguard-download-", dir=tools) as temporary:
        candidate = archive
        if not archive.is_file():
            candidate = Path(temporary) / archive.name
            subprocess.run(
                ["curl", "-fLsS", "--retry", "2", "--max-time", "180",
                 "-o", str(candidate), RELEASE_URL],
                check=True,
            )
        with candidate.open("rb") as source:
            if hashlib.file_digest(source, "sha256").hexdigest() != PUBLISHER_SHA256:
                raise SystemExit(f"Hash mismatch for {candidate}")
        if candidate != archive:
            candidate.replace(archive)
        jar = Path(temporary) / f"proguard-{VERSION}.jar"
        with ZipFile(archive) as source:
            with source.open(f"proguard-{VERSION}/lib/proguard.jar") as launch_jar:
                with jar.open("wb") as output:
                    shutil.copyfileobj(launch_jar, output)
        jar_path = tools / jar.name
        jar.replace(jar_path)
        return jar_path


def proguard_path(path):
    path = str(path.resolve())
    if any(character in path for character in ("'", "\n", "\r")):
        raise SystemExit(f"Unsupported quote or newline in path {path!r}")
    return f"'{path}'"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--distribution", type=Path, required=True, help="Gradle installDist desktop directory")
    parser.add_argument("--output", type=Path, required=True, help="New directory for rewritten application JARs")
    parser.add_argument("--jdk17", type=Path, default=os.environ.get("JAVA_HOME"), help="JDK 17 installation")
    args = parser.parse_args()
    if args.jdk17 is None:
        parser.error("--jdk17 or JAVA_HOME is required")
    java = args.jdk17 / "bin/java"
    modules = sorted((args.jdk17 / "jmods").glob("*.jmod"))
    if not java.is_file() or not modules:
        parser.error("JDK must provide bin/java and jmods")
    library = (args.distribution / "lib").resolve()
    missing = [name for name in APPLICATION_JARS if not (library / name).is_file()]
    if missing:
        parser.error(f"Required application JARs missing from {library}: {', '.join(missing)}")

    tool = release_jar(args.output.parent / "tools")
    args.output.mkdir(parents=True)
    configuration = args.output / "proguard.pro"
    lines = []
    for name in APPLICATION_JARS:
        lines.append(f"-injars {proguard_path(library / name)}")
        lines.append(f"-outjars {proguard_path(args.output / name)}")
    for jar in sorted(library.glob("*.jar")):
        if jar.name not in APPLICATION_JARS:
            lines.append(f"-libraryjars {proguard_path(jar)}(!module-info.class,!META-INF/versions/**)")
    for module in modules:
        lines.append(f"-libraryjars {proguard_path(module)}(!**.jar;!module-info.class)")
    lines.append(RULES)
    configuration.write_text("\n".join(lines), encoding="utf-8")
    log_path = args.output / "proguard.log"
    with log_path.open("w", encoding="utf-8") as log:
        # The shrinker recursively follows class and method references.
        result = subprocess.run(
            [str(java.resolve()), "-Xmx3g", "-Xss4m", "-jar", str(tool),
             "@" + str(configuration.resolve())],
            stdout=log, stderr=subprocess.STDOUT, check=False,
        )
    if result.returncode:
        lines = log_path.read_text(errors="replace").splitlines()
        first_frame = next((index for index, line in enumerate(lines)
                            if line.startswith("\tat ")), None)
        start = max(0, first_frame - 1 if first_frame is not None else len(lines) - 40)
        print("\n".join(lines[start:start + 40]), file=sys.stderr)
        raise SystemExit(f"ProGuard failed ({result.returncode})")
    if any(not (args.output / name).is_file() for name in APPLICATION_JARS):
        raise SystemExit("ProGuard succeeded but application JARs are missing")
    def classes(directory):
        result = set()
        for name in APPLICATION_JARS:
            with ZipFile(directory / name) as archive:
                result.update(entry for entry in archive.namelist() if entry.endswith(".class"))
        return result

    original, retained = classes(library), classes(args.output)
    if not retained < original:
        raise SystemExit("Expected fewer class files with their original names after shrinking")
    print(f"ProGuard {VERSION}: retained {len(retained)} of {len(original)} application classes")


if __name__ == "__main__":
    main()
