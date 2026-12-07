# Welcome to GeoGebra!


This repository contains source code of [GeoGebra](https://www.geogebra.org)'s math apps.
It is available on a private GitLab instance and mirrored to GitHub.

See [Licensing and copyright](LICENSE.md) for the terms and notices that apply
to this repository and its distributions.

## Running the web version
To start the web version from command line, run

```
./gradlew -p source/web :web:run
```

This will start a development server on your machine where you can test the app. 
If you need to access the server from other devices, you can specify a binding address

```
./gradlew -p source/web :web:run -Pgbind=A.B.C.D
```

where `A.B.C.D` is your IP address. 
Then you can access the dev server through `http://A.B.C.D:8888`.
You can also run `./gradlew :web:tasks` to list other options.

## Running the desktop version (Classic 5)
To start the desktop version from command line, run

```
./gradlew -p source/desktop :desktop:run
```
You can also run `./gradlew -p source/desktop :desktop:tasks` to list other options.

## Publishing the desktop ZIP

Push to `mod` to build the Linux and Windows x86-64 Classic 5 portable ZIPs.
Each Actions artifact contains a platform ZIP and its SHA-256 checksum. Pushing
a new `mod-v*` tag publishes both ZIPs and checksums after the Windows launcher
passes its startup check on a Windows runner.

```sh
git tag mod-v5.4.938.0-1
git push origin mod-v5.4.938.0-1
```

The build compiles the tagged source and shrinks the application JARs with
ProGuard. It strips debug attributes and preserves class and member names.
Ant assembles the release-style JAR layout. The checksum-pinned official
5.4.938.0 reference packages supply the bundled Zulu Java 25 runtimes and
the Linux Bash launcher. The Windows ZIP uses a native launcher with the GeoGebra icon and the
Windows native dependencies from Gradle.

To build either ZIP on Linux, use a Java 17 JDK and Python 3.12 or newer:

```sh
scripts/portable/build.sh /tmp/geogebra-linux.zip linux
scripts/portable/build.sh /tmp/geogebra-windows.zip windows
```

Extract the entire archive. On Linux, run `bash ./geogebra-portable` from its
top-level directory. On Windows, double-click `GeoGebra.exe` in the extracted
folder.

## Setup the development environment

* Open IntelliJ. If you don't have IntelliJ on your computer yet,
you can download and install it from [here](https://www.jetbrains.com/idea/download)
* In the menu select File / New / Project from Version Control / Git
* In the new window add the following path: `https://git.geogebra.org/ggb/geogebra.git`
* Click on ‘Checkout’, select your preferred destination folder, select Java 1.8 as the SDK, 
click on OK and wait…
* After the project is checked out, select the root folder of the project, 
open the Run Anything tool (Double ^ on Mac) and run the following command: 
`./gradlew -p source/web :web:run`
* After a minute or two the GWT UI will appear
* After the Startup URLs are loaded on the UI, select the app that you wish start. For example, 
if you select `graphing.html` and click on Launch Default Browser 
then the Graphing Calculator app with the newest features 
will load and start in your default browser 
