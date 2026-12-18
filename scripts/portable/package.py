#!/usr/bin/env python3
"""Build a GeoGebra portable archive from a Gradle installDist."""

import argparse
import json
import os
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path, PurePosixPath
from zipfile import ZipFile

APP_MODULES = (
    "desktop", "common", "common-jre", "editor-desktop", "renderer-desktop",
    "canvas-desktop", "jogl2", "giac-jni", "editor-base", "renderer-base",
    "canvas-base", "keyboard-base",
)
APP_JARS = (
    "geogebra.jar", "geogebra_3d.jar", "geogebra_main.jar", "geogebra_gui.jar",
    "geogebra_properties.jar", "geogebra_export.jar", "geogebra_cas.jar",
    "geogebra_algos.jar", "jlatexmath.jar",
)
MAIN_CLASS = "org.geogebra.desktop.GeoGebra3D"
MOD_LICENSE_URL = "https://github.com/DailyShana/geogebra/blob/mod/LICENSE.md"
MOD_BUILD_RESOURCE = "org/geogebra/desktop/mod-build.properties"
ANT_VERSION = "1.10.17"
STABLE_MTIME = "1980-02-01T00:00:00Z"

GRADLE_PACKAGING = """\
tasks.register('packagePortable', Zip) {
    def bundle = file(providers.gradleProperty('bundle').get())
    archiveFileName = 'portable.zip'
    destinationDirectory = layout.buildDirectory
    preserveFileTimestamps = false
    reproducibleFileOrder = true
    into(bundle.name) { from(bundle) }
}
"""


def manifest(jar):
    with ZipFile(jar) as archive:
        raw = archive.read("META-INF/MANIFEST.MF").decode("utf-8")
    # A JAR manifest may have per-entry sections after its main attributes.
    main = raw.replace("\r\n", "\n").split("\n\n", 1)[0].replace("\n ", "")
    return dict(line.split(": ", 1) for line in main.splitlines() if line)


def module_jar(name, jars):
    candidates = [jar for jar in jars if jar.name == f"{name}.jar"
                  or re.fullmatch(re.escape(name) + r"-[0-9].*\.jar", jar.name)]
    if len(candidates) != 1:
        raise ValueError(f"Expected one JAR for {name}, found {candidates}")
    return candidates[0]


def reference_owners(reference):
    owners = {}
    for name in APP_JARS:
        with ZipFile(reference / name) as jar:
            for member in jar.infolist():
                if not member.is_dir():
                    owners[member.filename] = name
    return owners


def app_jar(entry, module, owners, package_owners):
    if entry in owners:
        return owners[entry]
    if entry.endswith(".class"):
        outer = entry.split("$", 1)[0] + ".class"
        if "$" in entry and outer in owners:
            return owners[outer]
        package = entry.rpartition("/")[0]
        if package in package_owners:
            return package_owners[package]

    # Fall back to broad source namespaces for classes without a reference match.
    if module.startswith("renderer-"):
        return "jlatexmath.jar"
    if "geogebra3D/" in entry or module == "jogl2":
        return "geogebra_3d.jar"
    if module == "giac-jni" or entry.startswith(("org/geogebra/desktop/cas/", "javagiac/")):
        return "geogebra_cas.jar"
    if entry.startswith(("org/freehep/", "org/geogebra/desktop/export/")):
        return "geogebra_export.jar"
    if entry.startswith(("edu/uci/ics/jung/", "org/geogebra/desktop/kernel/algos/")):
        return "geogebra_algos.jar"
    if module == "desktop" and "/gui/" in entry:
        return "geogebra_gui.jar"
    return "geogebra_main.jar"


def distribute_app_files(modules, entries, alternate, owners, package_owners, stage):
    contents = {name: stage / name.removesuffix(".jar") for name in APP_JARS}
    for directory in contents.values():
        directory.mkdir()
    seen = {}
    for module, source in zip(modules, entries):
        if alternate is not None and (alternate / source.name).is_file():
            source = alternate / source.name
        with ZipFile(source) as archive:
            for member in archive.infolist():
                entry = member.filename
                if member.is_dir() or entry == "META-INF/MANIFEST.MF":
                    continue
                if re.fullmatch(r"META-INF/[^/]+\.(SF|RSA|DSA|EC)", entry, re.IGNORECASE):
                    continue
                path = PurePosixPath(entry)
                if path.is_absolute() or ".." in path.parts:
                    raise ValueError(f"Unsafe JAR entry {entry!r} in {source}")
                data = archive.read(member)
                if entry in seen:
                    if seen[entry].read_bytes() != data:
                        raise ValueError(f"Conflicting JAR entry {entry!r} in {source}")
                    continue
                name = app_jar(entry, module, owners, package_owners)
                output = contents[name] / path
                output.parent.mkdir(parents=True, exist_ok=True)
                output.write_bytes(data)
                seen[entry] = output
    main_entry = MAIN_CLASS.replace(".", "/") + ".class"
    if not (contents["geogebra.jar"] / main_entry).is_file():
        raise ValueError(f"The main class must be present in geogebra.jar: {main_entry}")
    return contents


def dependency_names(jars, application, official_order, platform):
    existing_names = set(official_order)
    dependencies = {}
    for jar in jars:
        if jar in application or ("-natives-" in jar.stem and not jar.stem.endswith(f"-natives-{platform}-amd64")):
            continue
        # Retain repository dependency versions until an official-style name is known.
        plain = re.sub(r"-[0-9][^-]*(?=-natives-|$)", "", jar.stem) + ".jar"
        name = plain if plain in existing_names else jar.name
        if name in dependencies:
            raise ValueError(f"Multiple Gradle dependencies map to {name}")
        dependencies[name] = jar
    return dependencies


def write_application_jars(args, contents, dependencies, official_manifest, project, build):
    path_order = ["geogebra.jar"]
    available = set(contents) | set(dependencies)
    path_order.extend(name for name in official_manifest["Class-Path"].split()
                      if name in available and name not in path_order)
    path_order.extend(sorted(available - set(path_order)))
    common = {key: official_manifest[key] for key in (
        "Application-Library-Allowable-Codebase", "Application-Name", "Permissions",
        "Caller-Allowable-Codebase", "Codebase",
    )}
    ant = ET.Element("project", name="source-portable", default="jars")
    target = ET.SubElement(ant, "target", name="jars")
    for name, content in contents.items():
        task = ET.SubElement(target, "jar", destfile=str(project / name),
                             basedir=str(content), modificationtime=STABLE_MTIME,
                             defaultexcludes="false")
        meta = ET.SubElement(task, "manifest")
        attributes = dict(common)
        if name == "geogebra.jar":
            attributes = {
                "Main-Class": MAIN_CLASS,
                "Class-Path": " ".join(path_order),
                **attributes,
                "Implementation-Version": args.version,
                "Build-Commit": args.source_commit,
            }
        for key, value in attributes.items():
            ET.SubElement(meta, "attribute", name=key, value=value)
    ET.ElementTree(ant).write(build, encoding="utf-8", xml_declaration=True)
    libs = args.gradle.parent.parent / "lib"
    classpath = os.pathsep.join(str(libs / f"ant{suffix}-{ANT_VERSION}.jar")
                                for suffix in ("", "-launcher"))
    subprocess.run([args.java, "-Duser.timezone=UTC", "-cp", classpath,
                    "org.apache.tools.ant.launch.Launcher", "-nouserlib", "-noclasspath",
                    "-buildfile", build], check=True)


def load_owners(path):
    if path is None:
        return {}
    owners = json.loads(path.read_text())
    if not isinstance(owners, dict) or any(name not in APP_JARS for name in owners.values()):
        raise ValueError(f"Invalid application JAR ownership map: {path}")
    return owners


def package(args):
    args.output.parent.mkdir(parents=True, exist_ok=True)
    linux = args.platform == "linux"
    reference_lib = args.reference / "geogebra" if linux else args.reference
    available = sorted((args.distribution / "lib").glob("*.jar"))
    modules = [module_jar(module, available) for module in APP_MODULES]
    if args.app_lib is not None:
        missing = [jar.name for jar in modules if not (args.app_lib / jar.name).is_file()]
        if missing:
            raise ValueError(f"Transformed application JARs missing from {args.app_lib}: {', '.join(missing)}")
    official_manifest = manifest(reference_lib / "geogebra.jar")
    owners = reference_owners(reference_lib)
    owners.update(load_owners(args.ownership))
    package_owners = load_owners(args.package_ownership)
    dependencies = dependency_names(available, modules, official_manifest["Class-Path"].split(), args.platform)
    if linux:
        runtimes = list(args.reference.glob("zulu*-linux_x64"))
        if len(runtimes) != 1:
            raise ValueError(f"Expected one reference Zulu Linux x64 runtime, found {runtimes}")
        runtime, = runtimes
    else:
        runtime = args.reference / "jre"
        if not (runtime / "bin/java.exe").is_file():
            raise ValueError(f"Windows runtime is missing java.exe: {runtime}")
    os_name = "Linux" if linux else "Windows"

    with tempfile.TemporaryDirectory(prefix=".portable-", dir=args.output.parent) as directory:
        work = Path(directory)
        bundle = work / (f"GeoGebra-{os_name}-Portable-" + args.version.replace(".", "-") + "-" + args.variant)
        project = bundle / "geogebra" if linux else bundle
        project.mkdir(parents=True)
        app_files = work / "app-files"
        app_files.mkdir()
        contents = distribute_app_files(
            APP_MODULES, modules, args.app_lib, owners, package_owners,
            app_files)
        metadata = contents["geogebra.jar"] / MOD_BUILD_RESOURCE
        metadata.parent.mkdir(parents=True, exist_ok=True)
        metadata.write_text(f"version={args.mod_version}\nlicenseUrl={MOD_LICENSE_URL}\n",
                            encoding="ascii")
        for name, original in dependencies.items():
            if args.app_lib is not None and (args.app_lib / original.name).is_file():
                original = args.app_lib / original.name
            shutil.copyfile(original, project / name)
        write_application_jars(args, contents, dependencies, official_manifest, project, work / "application.xml")

        if linux:
            shutil.copyfile(args.reference / "geogebra-portable", bundle / "geogebra-portable")
            shutil.copyfile(reference_lib / "geogebra", project / "geogebra")
            start_command = "bash ./geogebra-portable"
        else:
            shutil.copyfile(args.windows_launcher, bundle / "GeoGebra.exe")
            for name in ("GeoGebraPreview.dll", "miniz-LICENSE.txt"):
                shutil.copyfile(args.windows_preview / name, bundle / name)
            start_command = "GeoGebra.exe"
        shutil.copytree(runtime, bundle / runtime.name, symlinks=True)
        (project / "version.txt").write_text(args.version)
        (project / "revision.txt").write_text(args.source_commit + "\n")
        shutil.copyfile(Path(__file__).resolve().parents[2] / "LICENSE.md", project / "LICENSE.md")
        transformations = (
            "The selected locally built JARs were processed by ProGuard with shrinking enabled and names preserved.\n"
            if args.app_lib is not None else ""
        )
        (bundle / "readme.txt").write_text(
            f"GeoGebra Classic {args.version} {os_name} x86-64 source build\n"
            f"Source commit: {args.source_commit}\n\n"
            f"Run: {start_command}\n"
            "The Azul Zulu runtime comes from the verified reference bundle.\n"
            "Application classes and resources come from the local Gradle build.\n"
            "Third-party dependencies come from the local Gradle distribution.\n"
            + transformations
        )
        (work / "settings.gradle").write_text("rootProject.name = 'geogebra-source-portable'\n")
        (work / "build.gradle").write_text(GRADLE_PACKAGING)
        subprocess.run([
            args.gradle, "--offline", "--console=plain", "-p", work,
            "-Pbundle=" + str(bundle), "packagePortable",
        ], env={**os.environ, "JAVA_HOME": str(args.java.parent.parent)}, check=True)
        (work / "build/portable.zip").replace(args.output)
    print(args.output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--distribution", type=Path, required=True, help="Gradle installDist directory")
    parser.add_argument("--reference", type=Path, required=True, help="Extracted official bundle")
    parser.add_argument("--windows-launcher", type=Path, help="Compiled Windows launcher EXE")
    parser.add_argument("--windows-preview", type=Path, help="Directory with the Windows preview DLL and license")
    parser.add_argument("--platform", choices=("linux", "windows"), default="linux")
    parser.add_argument("--version", required=True)
    parser.add_argument("--mod-version", help="Release tag or development version shown in About")
    parser.add_argument("--source-commit", required=True, help="Full Git commit used for installDist")
    parser.add_argument("--java", type=Path, required=True, help="Path to the Java 17 executable")
    parser.add_argument("--gradle", type=Path, required=True, help="Path to Gradle 9.9.1's bin/gradle")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--variant", help="Suffix for the archive's top-level directory")
    parser.add_argument("--app-lib", type=Path, help="Alternate JARs using installDist filenames")
    parser.add_argument("--ownership", type=Path, help="JSON map of original entries to output JARs")
    parser.add_argument("--package-ownership", type=Path, help="JSON map of source packages to output JARs")
    args = parser.parse_args()
    if args.platform == "windows" and (args.windows_launcher is None or not args.windows_launcher.is_file()):
        parser.error("Windows packaging requires a compiled --windows-launcher")
    if args.platform == "windows" and (args.windows_preview is None or not all(
            (args.windows_preview / name).is_file() for name in ("GeoGebraPreview.dll", "miniz-LICENSE.txt"))):
        parser.error("Windows packaging requires --windows-preview with the preview DLL and miniz license")
    if args.variant is None:
        args.variant = "source" if args.app_lib is None else "source-proguard"
    if not re.fullmatch(r"[a-z0-9]+(?:-[a-z0-9]+)*", args.variant):
        parser.error("Expected a lowercase variant name")
    if not re.fullmatch(r"\d+(?:\.\d+){3}", args.version):
        parser.error("Expected a four-part numeric GeoGebra version")
    if not re.fullmatch(r"[0-9a-f]{40}", args.source_commit):
        parser.error("Expected a full, lowercase Git SHA for --source-commit")
    if args.mod_version is None:
        args.mod_version = "dev-" + args.source_commit[:12]
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", args.mod_version):
        parser.error("Expected a mod version with letters, digits, dots, underscores or hyphens")
    for attr in ("distribution", "reference", "java", "gradle", "output", "app_lib", "ownership", "package_ownership"):
        if getattr(args, attr) is not None:
            setattr(args, attr, getattr(args, attr).resolve())
    package(args)


if __name__ == "__main__":
    main()
