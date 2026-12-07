# Welcome to GeoGebra!


This repository contains source code of [GeoGebra](https://www.geogebra.org)'s math apps.
It is available on a private GitLab instance and mirrored to GitHub.

Please read https://www.geogebra.org/license about GeoGebra's
licensing.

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

Push to `mod` to build the Linux x86-64 Classic 5 portable ZIP. The
`geogebra-classic-5-linux-portable` Actions artifact contains the ZIP and its
SHA-256 checksum. Pushing a new `mod-v*` tag publishes both files to GitHub Releases.

```sh
git tag mod-v5.4.938.0-1
git push origin mod-v5.4.938.0-1
```

The package follows the official Linux portable layout. The build compiles the
tagged source, applies the project's conservative ProGuard rules, and groups the
application classes and resources into release-style JARs. The checksum-pinned
official 5.4.938.0 reference archive supplies the Bash launchers and bundled Zulu
Java 25 runtime. The inferred JAR grouping and ProGuard rules approximate the
official build. This package is a source rebuild.

To build locally, select a Java 17 JDK and run
`scripts/portable/build.sh /tmp/geogebra-portable.zip` from the repository root
with Python 3.12 or newer. Extract the resulting ZIP and run
`bash ./geogebra-portable` from its top-level directory.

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
