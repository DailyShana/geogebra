# Windows installer and updates

The setup EXE installs GeoGebra 5 for all users in
`%ProgramFiles%\GeoGebra 5` by default and requires administrator access.
`GeoGebra.exe` and the bundled runtime live directly in that directory. Setup
offers Standard and Custom installations, English and Chinese wizard languages,
Start Menu and desktop shortcuts, and registration for opening `.ggb` and
`.ggt` files. Windows manages which application opens each type by default.

The default installation directory and Windows application registration are
shared across mod releases. Setup reuses the registered installation directory
on upgrade, including the old `GeoGebra 5.4 mod` directory or a custom path.
A fresh installation uses the new default. Windows registration, file
associations and taskbar grouping use the `GeoGebra5mod` identifier.

The `.ggb` and `.ggt` file associations also register native preview handlers.
When GeoGebra 5 mod is the associated app for the file type, turn on
**Preview pane** in File Explorer or the Windows Open dialog. A construction
shows its embedded image. A `.ggt` shows its custom icon when it contains
exactly one independent tool. Multiple input signatures still count as one
tool. The pane stays blank for multiple tools or an unavailable custom icon.
The portable ZIP includes the DLL for installer packaging and leaves the
Windows registry untouched.

Open **GeoGebra 5 mod →
Update settings and rollback** from the Start menu to turn off automatic checks
or revert the last application update. The reverted release is skipped until a
newer release is available. To go back across an installer upgrade, use
**Browse installers** and run the earlier setup EXE.

If upgrading from the earlier per-user installation, run the new setup EXE and
then remove **GeoGebra Classic 5 (DailyShana)** from Windows Installed apps using
its separate uninstall entry.

The installed application uses the same preferences as the official
GeoGebra Classic 5.4 installation. Window and construction settings, object
defaults, and tools use `prefs.xml`, `defaults.xml`, and `macros.ggt` under
`%APPDATA%\GeoGebra 5.4\prefs`. Individual preferences use the standard
GeoGebra Java Preferences node. Portable ZIPs still store settings next to the
launcher. Uninstalling removes program files and Windows registrations while
retaining user settings.

**Back up custom tools before switching back to an older mod or official
GeoGebra 5.4.** Saving settings in those versions can rewrite the shared
`macros.ggt` without extra signatures, input restrictions or prompts. Save
settings in the new mod and copy `macros.ggt` outside the preferences folder.
Keep separate copies of newer `.ggt` and `.ggb` files when using older versions.

A native per-machine MSI is also available for managed installation. It installs
the same application and updater. To select its optional desktop shortcut,
install with `INSTALLLEVEL=2`, or choose features with the standard MSI
`ADDLOCAL` property (`MainProgram,StartMenu,FileAssociations,DesktopShortcut`).
Uninstall the existing mod installation before switching between EXE and MSI or
replacing an older MSI. Both installers use the same settings and update channel.

## Publish updates

Store the same Ed25519 private key in the repository's GitHub Actions secret
`WINDOWS_UPDATE_SIGNING_KEY` for each signed release. Generate it with
`openssl genpkey -algorithm ED25519 -out windows-update-key.pem` and save the
PEM contents as the secret. Keep a separate secure backup. Each setup EXE
embeds the corresponding public key. Rotating the key requires users to install
a new setup EXE manually.

Push a tag such as `mod-v5.4.938.0-4` whose four-part version matches the source.
The desktop release workflow builds the portable ZIPs, setup EXE, and MSI, smoke
tests the Windows packages, and publishes the release. When the secret is
configured, it publishes the application update ZIP and signed manifest and
marks the release as latest. Installers built without the secret have automatic
update checks disabled and their releases leave the current update feed in place.

Updates use the latest release of `DailyShana/geogebra`. A release in the same
major/minor version and installer generation can update application JARs in
the background. Increment [generation](generation) whenever an update needs a
new bundled Java runtime, launcher, updater, other installer-managed files,
or an explicit manual upgrade for compatibility reasons.
A newer generation or a higher major/minor version prompts the user to
download and run setup. Cached updates and update preferences live under
`%LOCALAPPDATA%\DailyShana\GeoGebraClassic5`.

Generation 5 requires manual installation for the custom tool changes.
For `mod-v5.4.940.0-7` the workflow publishes the signed manifest so older
installations can offer the download page, but omits the update ZIP and its
checksum from that release. Generation 6 requires manual installation of the
Windows preview handler. Later compatible application updates can keep using
generation 6.

## Build locally

Use a Java 17 JDK and install NSIS, `wixl`, `msitools`, Python 3, and OpenSSL.
The Windows launcher and installers share the multi-resolution GeoGebra 5 icon
from the official Windows 5.4.938.0 launcher.

```sh
scripts/portable/build.sh release/GeoGebra-Classic-5-Windows-x86_64-portable.zip windows
scripts/installer/build.sh release/GeoGebra-Classic-5-Windows-x86_64-portable.zip mod-v5.4.938.0-0 release
```
