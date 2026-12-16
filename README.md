# FamilyTreeViewer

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

Requirements: Windows 10 or 11, 64 bit. Internet is only used for the map (OpenStreetMap) and
for looking for updates.

## Updates

The program looks for a new release on GitHub at start (can be switched off in the settings) or
on request via Settings → General → "Check for updates …". An update is downloaded, checked
against its SHA-256 checksum and installed after the program has closed; the program then starts
again. If anything goes wrong, the previous version is kept.

## Development

Tech stack: Java 17, JavaFX 21, Gradle.

```
gradlew.bat run        # start from the sources
gradlew.bat test       # unit tests
gradlew.bat jpackage   # build build\jpackage\FamilyTreeViewer\FamilyTreeViewer.exe
```

### Releases

The version is set in `build.gradle.kts`. Pushing a tag `v<version>` (e.g. `git tag v0.1.0`,
`git push origin v0.1.0`) starts the workflow `.github/workflows/release.yml`, which tests and
builds the program on GitHub, zips the program folder, adds its checksum and publishes the release.

## Licence

GPL-3.0, see [LICENSE](LICENSE).

The Polish name day calendar (`src/main/resources/cjherm/familytreeviewer/namedays/pl.txt`) is
based on the Wikipedia article "Name days in Poland" and is licensed under
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Map data and tiles
© OpenStreetMap contributors.
