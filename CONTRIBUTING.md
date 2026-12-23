# Contributing

Thanks for your interest in FamilyTreeViewer! This page explains how to build the program and the rules the
code follows. How the code is organised is described in [docs/architecture.md](docs/architecture.md). Everyone
taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md); security problems are reported privately, see
[SECURITY.md](SECURITY.md).

## Requirements

- Windows (the program and its packaging are Windows-only)
- a JDK 17 (Gradle finds it as a toolchain); everything else is downloaded by the Gradle wrapper

## Build, run, test

```
gradlew.bat run        # start from the sources
gradlew.bat test       # unit tests (JUnit 5)
gradlew.bat jpackage   # the program: build\jpackage\FamilyTreeViewer\FamilyTreeViewer.exe
gradlew.bat javadoc    # API documentation in build\docs\javadoc
build-and-run.bat      # jpackage, then start the exe
```

- The compiler treats every warning as an error (`-Xlint:all -Werror`).
- The tests run in German (many check German dates and ages) and use their own settings, autosave, log and
  language folders, so they never touch your data. Sample data: `TestData` (`src/test/resources/familie-mueller.ged`).
- The UI has no automated tests: check UI changes in the running program.
- `gradlew run` uses your real settings and folders under `%LOCALAPPDATA%\FamilyTreeViewer`.
- If downloads fail with `PKIX path building failed`, an antivirus or proxy intercepts TLS:
  `set GRADLE_OPTS=-Djavax.net.ssl.trustStoreType=Windows-ROOT`.
- After changing `packaging/icon.svg`, `chronik-file.svg` or `ged-file.svg`: `gradlew.bat generateIcons` (the
  outputs are committed; `generateFileIcon` makes only the file icons).

## Rules

- **English source code:** identifiers, comments and Javadoc.
- **No user-visible text in code.** Texts live in `src/main/resources/cjherm/familytreeviewer/texts/`
  (`default.xml` English, `german.xml`, `polish.xml`) and are read with `Texts.get(key, args…)` or
  `Texts.count(key, n, args…)`. A new key goes into **all three** files; `TextsTest` fails on missing or
  unused keys. Brand names and symbols (`*`, `†`, `–`) may stay in code.
- **No colours in Java code:** add a CSS class to `ui/theme/app.css` using the `-ftv-*`/`-ww-*` variables of
  `colors.css`, and set it with `Styles.style(node, cls)`. Only the PDF export has its print colours in code (`PdfCanvas`).
- **No personal data in logs:** only person ids and counts – never names, dates, places, notes or media file
  names (log the extension and the size instead).
- **Layers:** the core packages (`problem`, `gedcom`, `model`, `chronicle`) use no JavaFX, texts or UI;
  only `ui.main` and `ui.settings` read the settings. `LayersTest` checks this.
- **Background work** only through `Background`; **network** only through `Http.send` with an `Http.Feature`.
- **Libraries:** only JNA and Apache PDFBox (PDF export). Please ask in an issue before adding another.
- **Compatibility:** never rename what is stored on users' machines or in their files: the preferences node
  `/cjherm/familytreeviewer` and its keys, the `.chronik` element names and `chronik.xml`, the media folders
  `Media\Photos`, `Media\Videos`, `Media\Audio` and the fingerprint, the chronicle folders under
  `Documents\FamilyTreeViewer`, the GEDCOM tags `_FTV_*`, the ProgIDs `FamilyTreeViewer.Chronik` and
  `FamilyTreeViewer.Gedcom`, the folders under `%LOCALAPPDATA%\FamilyTreeViewer` and the log file names.
- Keep each file's line endings; `.bat` and `.ps1` files use CRLF (see `.gitattributes`).

## Screenshots

The pictures in `docs/images/` show a made-up demo chronicle with public-domain photos, never real family data.
`social-preview.png` is the image GitHub shows when the repository is shared (uploaded by hand under Settings →
Social preview).

## Adding a language

Copy `default.xml` to a new file in the texts folder, set the root attributes `language`, `name` and
`locale`, and translate the texts (placeholders `{0}` … must stay). `TextsTest` checks that it has every key.
Users can also add a language file in the settings, without building.

## Commits and changelog

- Commit messages: English, past tense, subject ending with a period, then bullet points, e.g.

  ```
  Added undo/redo functionality.

  - Every edit of a person is one step.
  - The toolbar shows what will be undone.
  ```

- Add every commit to `CHANGELOG.md` under `## Unreleased`: the subject as `- ` line, the bullets indented
  as `  - ` lines (not needed for pure version bumps).

## Releases

1. In `CHANGELOG.md`, rename `## Unreleased` to `## <version> – <date>` and add a new empty `## Unreleased`.
2. Set `version` in `build.gradle.kts`, commit, push.
3. Push a tag `v<version>`. The workflow `.github/workflows/release.yml` tests, builds and zips the program
   and publishes the release with that changelog section as notes (it stops if the section is missing).
   Never mark a release as pre-release: the update check only sees the latest regular release.
