<p align="center">
  <img src="packaging/icon.svg" alt="FamilyTreeViewer logo: an open book with a tree growing from it" width="128">
</p>

<h1 align="center">FamilyTreeViewer</h1>

<p align="center">Your family's chronicle: family tree, photos, audio and video in one place.</p>

Windows desktop application for viewing and editing family trees. It imports GEDCOM (`.ged`)
files and keeps the family tree together with photos, audio and video in its own `.chronik`
format. The user interface is available in English, German and Polish.

## Download and install

1. Download `FamilyTreeViewer-<version>.zip` from the
   [Releases](https://github.com/cjherm/FamilyTreeViewer/releases) page.
2. Unpack it to a folder of your choice, preferably one you can write to without administrator
   rights (e.g. `%LOCALAPPDATA%\Programs`), so updates run without a prompt.
3. Start `FamilyTreeViewer.exe`. No Java installation is needed; the folder contains its own runtime.

Windows may warn about an unknown publisher on the first start, because the program is not signed
("More info" → "Run anyway").

Some virus scanners block new, unsigned programs downloaded from the internet. If the program is
removed right after unpacking, add the folder as an exception in the virus scanner.

Requirements: Windows 10 or 11, 64 bit. Internet is only used for the map (OpenStreetMap) and
for looking for updates; both can be switched off (see [Privacy](#privacy)).

## Updates

The program looks for a new release on GitHub at start (can be switched off in the settings) or
on request via Settings → Online functions → "Check for updates …". An update is downloaded, checked
against its SHA-256 checksum and installed after the program has closed; the program then starts
again. If anything goes wrong, the previous version is kept.

## Privacy

FamilyTreeViewer has no account, no telemetry and no tracking. Chronicles, photos and settings stay
on your computer. The program only goes online for these features, each of which can be switched
off under Settings → Online functions:

| Feature | Server | What is sent | Setting |
|---|---|---|---|
| Map page: map tiles | `tile.openstreetmap.org` | the requested map area | "Show the map" |
| Map page: places without coordinates | `nominatim.openstreetmap.org` | the place name only (e.g. "Berlin, Germany") | "Look up places without coordinates" |
| Looking for updates | `api.github.com`, `github.com` | nothing except the request itself | "Check for updates automatically" |

The main switch "Allow online functions" turns all of them off at once; then the program does not
connect to the internet at all (every request goes through one place in the code that checks it).

As with every web request, the servers see your IP address and the program name and version
(user agent). See the privacy policies of
[OpenStreetMap](https://osmfoundation.org/wiki/Privacy_Policy) and
[GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement).
Opening a place "in the browser" or a media file "with the default program" only happens when you
choose it.

## Log files

Each start writes a log file to `%LOCALAPPDATA%\FamilyTreeViewer\logs` (Settings → Logs → "Open
folder"). If the program crashed or stopped responding, please send the log of that start (its name
is the start time, e.g. `2026_12_16__23_22_12.log`) and any `…_hs_err_pid….log` file. The logs stay
on your computer and contain no personal data: no names, dates, places or notes of persons (only
IDs such as `@I12@`), and the Windows user name is replaced by `%USERPROFILE%`. Only the newest 20
are kept (adjustable).

Map tiles are cached in `%LOCALAPPDATA%\FamilyTreeViewer\tiles`; the working copies of open
chronicles (for crash recovery) are kept in `%LOCALAPPDATA%\FamilyTreeViewer\autosave`.

## Uninstall

Settings → Windows: untick the file association (removes the `.chronik` registration), then
delete the program folder and `%LOCALAPPDATA%\FamilyTreeViewer`. The settings are stored in the
registry under `HKEY_CURRENT_USER\Software\JavaSoft\Prefs\cjherm\familytreeviewer`.

## Development

Tech stack: Java 17, JavaFX 21, Gradle.

```
gradlew.bat run        # start from the sources
gradlew.bat test       # unit tests
gradlew.bat jpackage   # build build\jpackage\FamilyTreeViewer\FamilyTreeViewer.exe
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the rules and [docs/architecture.md](docs/architecture.md) for
how the code is organised.

Requirements: Windows and a JDK 17 (Gradle finds it as a toolchain); the Gradle wrapper downloads
everything else. `build-and-run.bat` builds the exe and starts it.

**Troubleshooting:** if downloads fail with `PKIX path building failed`, an antivirus or company proxy
intercepts TLS. Let Java use the Windows certificate store:
`set GRADLE_OPTS=-Djavax.net.ssl.trustStoreType=Windows-ROOT` before running `gradlew.bat`.

### Releases

The version is set in `build.gradle.kts`; the changes of each version are listed in
[CHANGELOG.md](CHANGELOG.md). To release, rename the heading "Unreleased" there to the new version,
then push a tag `v<version>` (e.g. `git tag v0.1.0`, `git push origin v0.1.0`). That starts the
workflow `.github/workflows/release.yml`, which tests and builds the program on GitHub, zips the
program folder, adds its checksum and publishes the release with the version's section of the
changelog as release notes (it stops if that section is missing).

## Licence

GPL-3.0, see [LICENSE](LICENSE).

The Polish name day calendar (`src/main/resources/cjherm/familytreeviewer/namedays/pl.txt`) is
based on the Wikipedia article "Name days in Poland" and is licensed under
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Map data and tiles
© OpenStreetMap contributors.
