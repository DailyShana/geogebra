# Windows installer and updates

The setup EXE installs GeoGebra Classic 5 for all users in
`%ProgramFiles%\GeoGebra 5.4 mod` by default and requires administrator access.
`GeoGebra.exe` and the bundled runtime live directly in that directory. Setup
registers it as an option for opening `.ggb` files. Open **GeoGebra 5.4 mod →
Update settings and rollback** from the Start menu to turn off automatic checks
or revert the last application update. The reverted release is skipped until a
newer release is available. To go back across an installer upgrade, use
**Browse installers** and run the earlier setup EXE.

If upgrading from the earlier per-user installation, run the new setup EXE and
then remove **GeoGebra Classic 5 (DailyShana)** from Windows Installed apps. The
per-user installation has a separate uninstall entry and both versions use the
same per-user GeoGebra preferences.

## Publish updates

Store the same Ed25519 private key in the repository's GitHub Actions secret
`WINDOWS_UPDATE_SIGNING_KEY` for each signed release. Generate it with
`openssl genpkey -algorithm ED25519 -out windows-update-key.pem` and save the
PEM contents as the secret. Keep a separate secure backup. Each setup EXE
embeds the corresponding public key. Rotating the key requires users to install
a new setup EXE manually.

Push a tag such as `mod-v5.4.938.0-4` whose four-part version matches the source.
The desktop release workflow builds the portable ZIPs and setup EXE, smoke
tests both Windows entry points, and publishes the release. When the secret is
configured, it publishes the application update ZIP and signed manifest and
marks the release as latest. Setup EXEs built without the secret have automatic
update checks disabled and their releases leave the current update feed in place.

Updates use the latest release of `DailyShana/geogebra`. A release in the same
major/minor version and installer generation can update application JARs in
the background. Increment [generation](generation) whenever an update needs a
new bundled Java runtime, launcher, updater, or other installer-managed files.
A newer generation or a higher major/minor version prompts the user to
download and run setup. Cached versions and user preferences live under
`%LOCALAPPDATA%\DailyShana\GeoGebraClassic5`.

## Build locally

Use a Java 17 JDK and install NSIS, Python 3, OpenSSL, and `rsvg-convert`
(`librsvg2-bin` on Ubuntu).

```sh
scripts/portable/build.sh release/GeoGebra-Classic-5-Windows-x86_64-portable.zip windows
scripts/installer/build.sh release/GeoGebra-Classic-5-Windows-x86_64-portable.zip mod-v5.4.938.0-0 release
```
