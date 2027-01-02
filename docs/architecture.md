# Architecture

FamilyTreeViewer is a Windows desktop program (Java 17, JavaFX 21, Gradle) that imports GEDCOM files and
keeps family trees with their media in its own `.chronik` format. This page explains how the code is
organised and why. For building and the rules of the project see [CONTRIBUTING.md](../CONTRIBUTING.md).

Every package has a `package-info.java` with a short description; `gradlew javadoc` builds the API
documentation in `build/docs/javadoc`.

## Layers and packages

All code lives under `cjherm.familytreeviewer`. From the bottom up:

| Layer | Packages | May use |
|---|---|---|
| Core | `problem`, `gedcom`, `model`, `chronicle` | each other, the JDK – **no JavaFX, no texts, no UI, no app** |
| Services | `log`, `background`, `texts`, `config` (settings, version), `net`, `map`, `update`, `windows` (file association, title bar colour, restart, documents folder, opening files) | the core and the services listed before them; `net`, `map`, `update` **no texts, no UI** |
| UI | `ui.common`, `ui.help`, `ui.format`, `ui.person`, `ui.media`, `ui.tree`, `ui.calendar`, `ui.map`, `ui.export`, `ui.update`, `ui.settings`, `ui.main` | everything below |
| App | `app` (entry point) | everything; nothing uses it |

`LayersTest` checks the rules, including: **no package cycles** (no two packages depend on each other, also not
through others); within the UI only `ui.main` and `ui.settings` read the settings (`AppSettings`), plus the file
dialogs (`ui.common.ChronicleFileChooser`, which remember the folder used last); every other view gets values or
a `BooleanSupplier` through its constructor. The log gets its settings from the app at the start
(`Logging.Setup`), so it does not depend on `config`.

The entry point is `app.Launcher` (not an `Application` subclass, so JavaFX also starts from the class
path). `FamilyTreeViewerApp` shows the start window or opens a file, and creates one `ui.main.MainWindow` per
opened chronicle. `MainWindow` composes the parts: `BookPages` (two A4 pages with bookmarks), `ChronicleMenu`,
`UndoButtons`, `EditFlow` (edit dialog → conflict questions → change) and `DocumentSaver`.

## The model: the GEDCOM node tree is the truth

`gedcom.GedcomNode` is a tree of GEDCOM lines (level, xref, tag, value, children). `model.FamilyTree` holds
the records; `Person` and `Family` *read* from their nodes, and edits are *written* into the nodes
(`PersonWriter`), after which the objects are read again. So data the program doesn't understand – custom
tags of other programs, unusual structures – is never lost.

Things the program computes are never stored: ages (`Age`, with ranges for imprecise dates), conflicts
(`Conflict`: "no children" flag vs. existing children), anniversaries for the calendar.

Program-specific GEDCOM tags: `_NAMEDAY` (name day, e.g. `1 _NAMEDAY 29 JUN`), `_NOSIBLINGS Y` and
`_FTV_LIFETEXT` (the user's own text about the life; missing while `LifeText` makes it from the data). In the header:
`_FTV_ID` (the chronicle's fixed ID, `ChronicleId`; the key for the view state this PC remembers) and the Chronicle
Preferences `_FTV_NAMEDAYS Y|N`, `_FTV_NAMEDAY_CALENDAR` and `_FTV_MEDIA COPY|LINK` (`ChroniclePreferences`). The
GEDCOM export removes all of them.
Media, person tags on media and portraits are not GEDCOM: they live in `ChronicleData`
(`MediaItem`, `MediaTag`, `Portrait`).

## Undo

`EditHistory` is snapshot-based: each change stores copies of the affected nodes (and, for media edits, the
`ChronicleData`) before and after. Undo/redo restore the copies. A change records an `EditDescription` (a
sealed type: no texts in the model); `ui.format.EditText` turns it into the tooltip text. State ids
track whether the document is modified. The number of steps is a setting (default 20).

Inside `FamilyTree`, every edit goes through the small helper `Edit`: it *touches* each node (and, if needed, the
`ChronicleData`) before changing it, which keeps a copy, and afterwards *records* the step. A new kind of edit (e.g.
adding a person) only has to touch what it changes.

## The `.chronik` file and the working copy

A `.chronik` is a ZIP archive (detected by its `PK` bytes, not by the extension) containing `chronik.xml`
(up to version 4 also `media/`). Format versions:

| Version | Adds |
|---|---|
| 1 | images with person tags |
| 2 | portraits |
| 3 | audio and video |
| 4 | the GEDCOM tree itself, mirrored as nested `<node>` elements (earlier versions had `stammbaum.ged`) |
| 5 | media outside the file: `file` is relative to the chronicle's folder (`Media/Photos`, `Media/Videos`, `Media/Audio`) or an absolute path; each medium with `size` and `fingerprint` |

Reading accepts all versions; saving always writes version 5. The element names (`<chronik>`, `<image>`,
`<media>`, `<tag>`, `<portrait>`, `<stammbaum>`, `<node>`) are stored in users' files and never change.

A medium can have the attributes `date` (as in GEDCOM) and `place` and a description in the element `<note>`;
the `<tag>` of audio and video can have `times` (seconds separated by spaces, in films with the spot:
`12.5@0.4213,0.3102`) at which the person appears.
A medium with a place can have the optional attributes `latitude` and `longitude` (found by the map's place search,
`MediaDetails.point`); older program versions ignore them.

An image or video shown turned has the optional attribute `turns="1"` to `"3"` (times 90° clockwise); its file is never changed.
In `ChronicleData` the spots of tags and portraits belong to the image as shown (turned), in the XML to the image as
it is in its file, so program versions without `turns` still find them. `ChronicleXml` converts.

`chronicle.ChronicleDocument` is an open chronicle (or an imported `.ged`, which is saved as a new
`.chronik`). New chronicles get a name and their own folder, `Documents\FamilyTreeViewer\<Name>\<Name>.chronik`
(`ChronicleName`, the documents folder from `windows.KnownFolders`); the media folder lies next to the file. It works in a **working copy** (`Autosave`) in
`%LOCALAPPDATA%\FamilyTreeViewer\autosave\<uuid>\`: after every change `chronik.xml` is written there
atomically. A lock file keeps the same chronicle from being opened twice. Closing deletes the directory; after
a crash it stays, and the next opening offers to restore it (`ui.main.RecoveryPrompt`). Saving writes a temp
file and moves it atomically over the target. Before the first overwrite of an existing file after opening,
`Backups` copies it into `Backups\<Name>_yyyy-MM-dd_HH-mm-ss.chronik.bak` next to it (the newest 3 are kept, so
they are the chronicle at the start of the last sessions); the menu and a failed opening offer to restore one
(`ui.main.BackupFlow`). GEDCOM is only exported (`GedcomExport`, GEDCOM 5.5.1,
optionally with the media in a folder).

**Manual.** The text lies in `manual/<language>/*.md` (a small subset of Markdown, read by `ui.help.Manual`;
English is used where a language has none). Buttons are named by their text key, e.g. `{common.apply}`. Every
entry has an ID; `Help.on(node, "entry-id")` ties a control to its entry, and `Help.button("entry-id")` adds the "?"
button with the question mark pointer and F1 to a window. `ManualTest` checks that all entries, links and keys exist.
A new control of its own kind needs an entry.

**PDF export.** `ui.export.PdfExportDialog` makes a PDF of a person or a calendar with Apache PDFBox. `PersonSheet`
holds the text of a person (same sections and rows as the person page, both from `ui.person.PersonRows`),
`PersonPdf` and `CalendarPdf` lay it out, and `PdfCanvas` is the only class that draws with PDFBox: positions from the
top left, the book's fonts embedded, Segoe UI for letters they lack, and the print colours.

**Media (version 5).** The Chronicle Preferences (`_FTV_MEDIA` in the GEDCOM header, `MediaStorage`) decide
whether an added file is copied into the chronicle's media folder (`COPY`, the default) or only linked by its
absolute path (`LINK`). A copied medium waits in the working copy under its final relative path and goes into the
media folder when saving; a medium removed and saved moves from the media folder into the working copy, so undo
can bring it back (`ChronicleDocument.resolveMedia` looks in the working copy first). Only media the chronicle
references are ever moved; other files in the folder are never touched. Opening a chronicle up to version 4 moves
its embedded media to their place (`Media/Photos/<title>.jpg`) and marks it unsaved; the next save writes the
folder and a small file. `MediaFiles` holds the folder names (English, never translated) and the fingerprint
(SHA-256 of the size and the first and last 64 KB) that finds a file again even renamed.

**Missing media files.** The media page checks in the background which files cannot be found
(`ChronicleDocument.isMissing`) and shows a warning bar ("Search in folder") and a warning symbol on each card. A
click lets the user pick the file (another fingerprint asks first) and then offers to search that folder and its
subfolders for the others (`chronicle.MediaSearch`: size first, then fingerprint; by name for media of unknown
size). `ChronicleDocument.restoreMedia` puts a copied medium's file back in its place in the media folder (no undo
step needed) or gives a linked medium its new path (one undo step, `EditDescription.Media.relinked`).

**Sample chronicle.** `sample-chronicle/` holds a made-up family with public-domain photos (`SOURCES.txt` lists their
sources). jpackage puts it into the folder `sample` next to the .exe; "Sample chronicle" in the start window copies it
to the other chronicles and opens the copy (`chronicle.SampleChronicle`). An existing copy is opened as it is.

**Importing a chronicle.** "Import chronicle" adds the content of another chronicle (any version) or GEDCOM file
to the open one, completely or only chosen persons. `ChronicleDocument.readImport` reads it, and
`model.ImportComparison` compares it with the open chronicle: `ImportMatcher` finds the persons who are already here
(same name, and a fitting date of birth or a common relative; in doubt a person counts as new), and each person is new,
present, partly present or in conflict. The user chooses the persons (`ui.person.PersonSelectionDialog.forImport`) and
decides about contradictions (`ui.person.ImportConflictDialog`; the own value is the default). `ImportComparison.select`
then works out an `ImportSelection`: the new records with their families, notes, sources and media, and the changes of
records already here. Pointers to records left out are removed. `ChronicleDocument.prepareImport` puts only the needed
media in place following the open chronicle's media setting (a file already here, recognised by size and fingerprint, is
reused; a missing one is linked to where it should be). `FamilyTree.importChronicle` applies everything as one undo step
with new identifiers for the new records. The other file's header is left out, so the open chronicle's preferences
apply.

## Texts and languages

No user-visible text is a literal in code. Texts live in
`src/main/resources/cjherm/familytreeviewer/texts/`: `default.xml` (English, also the fallback),
`german.xml`, `polish.xml`. `texts.Texts.get(key, args…)` fills `{0}`, `{1}`, …; `Texts.count(key, n, …)`
picks `.one`/`.few`/`.other`. Only English is inside the jar; the other files are copied into a `texts` folder
next to the exe, where users can add or change languages (`LanguageFiles` checks them, so a broken file
never crashes the program). The core layer has no texts: problems are `problem.Problem` codes that
`ui.common.ErrorText` turns into messages.

## Background work

All background work goes through `background.Background` (named daemon threads, failures logged; results go
back to the JavaFX thread with `Platform.runLater`). The only exception is `log.HangWatchdog`, which must keep running when everything
else hangs.

## Online features

`net.Http.send(feature, request, handler)` is the only way to the network; the `HttpClient` is private.
Each request names an `Http.Feature` – `MAP_TILES` (OpenStreetMap tiles, `ui.map.TileCache`), `PLACE_SEARCH`
(Nominatim, `map.Geocoder`), `UPDATES` (GitHub releases) – and the user can switch each one, or all, off.
A switched-off feature throws `Http.NotAllowedException`; nothing is sent. Only place names are sent to
Nominatim, never personal data.

## Updates

`update.Updater` reads the latest GitHub release, downloads the zip, checks its SHA-256 and starts
`update.ps1` (a resource), which waits for the program to end, replaces the program folder (keeping a backup),
starts the new version, checks it keeps running and otherwise rolls back. It writes a result file that the
next start shows (`ui.update.UpdateFlow`). Releases are built by `.github/workflows/release.yml` from a tag
`v<version>`.

## Logging

One log file per start in `%LOCALAPPDATA%\FamilyTreeViewer\logs\` (`log.LogFiles`, old ones are pruned).
`log.Log.debug/info/warn/error(area, message)`; areas: app, file, edit, ui, media, map, online, update,
settings, java. INFO for user actions, WARN for problems the user doesn't see, DEBUG for details. **No
personal data**: only person ids and counts, never names, dates, places or notes; the Windows user name is
removed from every line. Media files are logged by type, extension and size, never by name or path. The file
name holds the version and the start time (`ftv_0_3_0_log__2026_12_16__23_22_12.log`).

## UI conventions

- **Image files** are always loaded via `ui.common.Pictures`: JavaFX reads JPG, PNG, GIF and BMP itself; TIFF, WebP,
  AVIF, JPEG XL and camera RAW are read by Windows (`windows.WindowsImaging`, via JNA).
- **Look:** one look, a leather-bound book. `ui/theme/colors.css` defines the colour variables (`-ww-*`, plus a
  few `-ftv-*`), `ui/theme/app.css` holds the rules. The main window and the start window have the class
  `book-window`; `ui.common.Theme` marks every other scene root (dialogs, popups, media windows) `paper-window`,
  colours the Windows title bars from the CSS class `window-title-bar` (`windows.TitleBar` via JNA; its `jnidispatch.dll` is shipped in the program folder so nothing is unpacked into the temp folder),
  adds the stylesheets to every scene and loads the bundled fonts (`ui/theme/fonts`, SIL Open Font License).
  `ui.common.BookParts` makes page titles, the ornamental line, oval portraits and the leather head of dialogs.
  No colours in Java code: add a CSS class and set it with `Styles.style(node, cls)`.
- **Dialogs:** every alert goes through `ui.common.Dialogs` (`ask`, `error`, `button`, `cancelButton`);
  `askSafely` makes the harmless button the default for questions that can lose data; `dangerButton` makes the
  red button of an action that loses data. Own dialogs call `Dialogs.bookHeader(dialog)` after setting their
  title and header text, so they get the leather head too.
- **Forms:** `ui.common.SuggestionField` for text fields with suggestions; `ui.common.FormHistory` gives a form
  its own undo/redo from `state()`/`restore()` snapshots of its parts (used by the person edit dialog).
- **Null vs. Optional:** model getters of optional data return `null` (as GEDCOM leaves things out);
  searches, computations and user choices that may give nothing return `Optional`.
- Static state is kept to what is really program-wide (log, texts, theme, caches); each such field says why.
