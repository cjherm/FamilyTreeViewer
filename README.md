<p align="center">
  <img src="packaging/icon.svg" alt="FamilyTreeViewer logo: an open book with a tree growing from it" width="128">
</p>

<h1 align="center">FamilyTreeViewer</h1>

<p align="center">Your family's chronicle: family tree, photos, audio and video in one place.</p>

<p align="center">
  <a href="https://github.com/cjherm/FamilyTreeViewer/releases/latest"><img src="https://img.shields.io/github/v/release/cjherm/FamilyTreeViewer?label=download" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/platform-Windows%2010%20%7C%2011-0078D6" alt="Platform: Windows 10 and 11">
  <img src="https://img.shields.io/badge/languages-English%20%7C%20Deutsch%20%7C%20Polski-6a8f3c" alt="Languages: English, German, Polish">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/cjherm/FamilyTreeViewer" alt="Licence"></a>
</p>

<p align="center">
  <a href="#download-and-install">Download</a> ·
  <a href="#features">Features</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#log-files">Log files</a> ·
  <a href="#development">Development</a>
</p>

A Windows desktop application for viewing and editing family trees. Import a GEDCOM (`.ged`) file
from another genealogy program, or keep everything together in a FamilyTreeViewer chronicle: a `.chronik` file
with its photos, recordings and films in a folder next to it.

<p align="center">
  <img src="docs/images/family-tree.png" alt="The main window: an open book with the family tree on the left page and a person with portrait, a short text about the life and life events on the right page" width="900">
</p>

## Features

| Feature | What it does |
|---|---|
| **Chronicles** | Each chronicle has a name and its own folder under `Documents\FamilyTreeViewer`; start with an empty one or import a `.ged`. |
| **Sample chronicle** | A made-up family of 53 persons for trying everything out ("Sample chronicle" in the start window); you work on a copy. |
| **Family tree** | Ancestors up to the 3rd great-grandparents, partners, siblings and descendants down to the 2nd great-grandchildren around one person; click to move on. |
| **Person pages** | A short text about the life, made from the recorded data; life events, education, occupations, family, notes, portrait and current age. |
| **Photos** | Mark on a photo who is in it; cut a passport-style portrait from any photo; turn it by 90°. |
| **Audio and video** | Play recordings and films in the app and link the persons who appear in them. |
| **Recordings and films** | Mark who appears when; the names below the time slider jump to their moment. |
| **Media details** | Note down for every photo, recording and film when and where it was made, and a description. |
| **Media files** | Copied into the chronicle's `Media\Photos`, `Videos` and `Audio` folders, or left where they are. Moved or renamed files are found again by their content. |
| **Chronicle Preferences** | Settings that travel with the chronicle: name days, the name day calendar and how media files are kept. |
| **Calendar** | Birthdays, death days and name days per month. |
| **On this day** | What happened on today's day in earlier years (birthdays, weddings, baptisms, …) appears once a day when a chronicle opens. |
| **Map** | Birthplaces of the whole family and the places of photos, recordings and films on OpenStreetMap. |
| **Safe editing** | Undo and redo, recovery of unsaved changes after a crash, and backups of the last three sessions (Chronicle → Restore backup). |
| **GEDCOM** | Open `.ged` files (also by double-click) and export to GEDCOM 5.5.1, with media if you like. |
| **PDF** | Print a person page, or a birthday calendar on one A4 page, for a whole year or part of it (Chronicle → Export as PDF). |
| **Import** | Add another chronicle or GEDCOM file to the open chronicle, completely or only chosen persons, with its media. Persons who are already here are recognised and only completed; you decide where data contradict. Undo takes it all back. |
| **Book look** | The chronicle as an open book: leather cover, paper pages and coloured bookmarks. A ribbon marks the person the program starts with. |
| **Manual** | Built in and offline, in English: click "?" and then anything on the screen to read what it does; F1 explains the current window. |
| **Three languages** | English, German and Polish; more can be added as a language file. |

<table>
  <tr>
    <td width="50%"><img src="docs/images/photo-tagging.jpg" alt="A family photo from 1914 with seven persons marked by name, next to its date, place and description"></td>
    <td width="50%"><img src="docs/images/calendar-map.jpg" alt="Calendar page with birthdays and death days next to a map with the birthplaces of the family"></td>
  </tr>
  <tr>
    <td align="center">Mark who is on a photo</td>
    <td align="center">Calendar and map of the family</td>
  </tr>
</table>

<sub>The family in the screenshots is made up. The photos (Franz Johann Mauthe, Tailfingen, around 1900–1915) are in
the public domain, from <a href="https://commons.wikimedia.org/wiki/Category:Portrait_photographs_by_Franz_Johann_Mauthe">Wikimedia Commons</a>;
the persons on them are unknown and were given invented names.</sub>

## Download and install

1. Download `FamilyTreeViewer-<version>.zip` from the
   [Releases](https://github.com/cjherm/FamilyTreeViewer/releases) page.
2. Unpack it to a folder you can write to without administrator rights, e.g.
   `%LOCALAPPDATA%\Programs`. Then updates run without a prompt.
3. Start `FamilyTreeViewer.exe`.

**Requirements:** Windows 10 or 11 (64 bit). No Java installation needed, the folder brings its own.

> [!NOTE]
> The program is not signed yet. On the first start Windows may warn about an unknown publisher:
> choose "More info" → "Run anyway".

> [!WARNING]
> Some virus scanners block new, unsigned programs from the internet. If the program disappears
> right after unpacking, add its folder as an exception in your virus scanner.

## Updates

- At start the program looks for a new release on GitHub (can be switched off).
- You can also look yourself: Settings → Online functions → "Check for updates".
- An update is downloaded, checked against its SHA-256 checksum and installed after the program
  has closed; then the program starts again.
- If anything goes wrong, the previous version is kept.

## Privacy

- ✅ No account, no telemetry, no tracking.
- ✅ Chronicles, photos and settings stay on your computer (chronicles under `Documents\FamilyTreeViewer`).
- ✅ Every online feature can be switched off under Settings → Online functions:

| Feature | Server | What is sent | Setting |
|---|---|---|---|
| Map page: map tiles | `tile.openstreetmap.org` | the requested map area | "Show the map" |
| Map page: places without coordinates | `nominatim.openstreetmap.org` | the place name only (e.g. "Berlin, Germany") | "Look up places without coordinates" |
| Looking for updates | `api.github.com`, `github.com` | nothing except the request itself | "Check for updates automatically" |

The main switch **"Allow online functions"** turns all of them off at once. Then the program does not
connect to the internet at all (every request goes through one place in the code that checks it).

<details>
<summary>More details</summary>

- As with every web request, the servers see your IP address and the program name and version
  (user agent). See the privacy policies of
  [OpenStreetMap](https://osmfoundation.org/wiki/Privacy_Policy) and
  [GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement).
- Opening a place "in the browser" or a media file "with the default program" only happens when you
  choose it.

</details>

## Log files

Each start writes a log file (Settings → Logs → "Open folder").

**Program crashed or stopped responding?** Please send:
- the log of that start (its name holds the version and the start time, e.g.
  `ftv_0_3_0_log__2026_12_16__23_22_12.log`)
- any `…_hs_err_pid….log` file

The logs stay on your computer and contain **no personal data**: no names, dates, places or notes of
persons (only IDs such as `@I12@`), no names of media files, and the Windows user name is replaced by
`%USERPROFILE%`. Only the
newest 20 are kept (adjustable).

| Folder under `%LOCALAPPDATA%\FamilyTreeViewer` | Contents |
|---|---|
| `logs` | log files |
| `tiles` | cached map tiles |
| `autosave` | working copies of open chronicles (for crash recovery) |
| `languages` | language files you added yourself |
| `update` | downloads and results of updates |

## Uninstall

1. Settings → Windows: untick the file association (removes the `.chronik` and `.ged` registration).
2. Delete the program folder.
3. Delete `%LOCALAPPDATA%\FamilyTreeViewer`.

Your chronicles under `Documents\FamilyTreeViewer` stay; delete them only if you no longer need them.

The settings are stored in the registry under
`HKEY_CURRENT_USER\Software\JavaSoft\Prefs\cjherm\familytreeviewer`.

## Development

**Tech stack:** Java 17 · JavaFX 21 · Gradle

**Requirements:** Windows and a JDK 17 (Gradle finds it as a toolchain); the Gradle wrapper downloads
everything else.

```
gradlew.bat run        # start from the sources
gradlew.bat test       # unit tests
gradlew.bat jpackage   # build build\jpackage\FamilyTreeViewer\FamilyTreeViewer.exe
build-and-run.bat      # build the exe and start it
```

- [CONTRIBUTING.md](CONTRIBUTING.md): the rules
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md): how we treat each other
- [SECURITY.md](SECURITY.md): how to report a security problem privately
- [docs/architecture.md](docs/architecture.md): how the code is organised
- [CHANGELOG.md](CHANGELOG.md): the changes of each version

<details>
<summary>Troubleshooting: <code>PKIX path building failed</code></summary>

An antivirus or company proxy intercepts TLS. Let Java use the Windows certificate store before
running `gradlew.bat`:

```
set GRADLE_OPTS=-Djavax.net.ssl.trustStoreType=Windows-ROOT
```

</details>

<details>
<summary>Making a release</summary>

1. Set the version in `build.gradle.kts`.
2. In [CHANGELOG.md](CHANGELOG.md), rename the heading "Unreleased" to the new version.
3. Push a tag `v<version>`, e.g. `git tag v0.1.0` and `git push origin v0.1.0`.

That starts the workflow `.github/workflows/release.yml`. It tests and builds the program on GitHub,
zips the program folder, adds its checksum and publishes the release with the version's section of
the changelog as release notes (it stops if that section is missing).

</details>

## Licence

GPL-3.0, see [LICENSE](LICENSE).

- The Polish name day calendar (`src/main/resources/cjherm/familytreeviewer/namedays/pl.txt`) is
  based on the Wikipedia article "Name days in Poland" and is licensed under
  [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- The photos of the sample chronicle are in the public domain; their sources are listed in
  [sample-chronicle/SOURCES.txt](sample-chronicle/SOURCES.txt).
- Map data and tiles © OpenStreetMap contributors.
