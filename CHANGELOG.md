# Changelog

The changes of each version, taken from the commit messages (newest version first).
Changes that are not released yet are collected under "Unreleased"; when a version is released,
that heading becomes the version number. The release workflow publishes the section of the
released version as its release notes, which the program shows when it offers the update.

## Unreleased

- Added a switch for all online functions.
  - New settings section "Online functions" at the bottom: the main switch "Allow online functions" turns the map, the place search and the automatic update check off or on at once; each of them can also be switched off on its own.
  - Every request goes through Http.send, which checks the setting first; the HTTP client is no longer handed out, so nothing can go online while it is switched off.
  - The map page shows a hint instead of the map when it is switched off, and counts the places without coordinates when only the place search is off.
  - The tests use their own settings node instead of the user's; new HttpTest checks the switch.
  - README: privacy section with all online functions, uninstall section and a note on virus scanners.
- Made the online switch a real toggle switch and greyed out the map while it is off.
  - "Allow online functions" is a sliding on/off switch instead of a button labelled On/Off.
  - While the map is switched off, the "Map" bookmarks are greyed out; clicking one, a place link or "Show on map" shows a short message in the middle of the window that says where to switch it on.
  - Added CHANGELOG.md; the release workflow takes the release notes from it.
- Added log files.
  - Each program start creates a log file in %LOCALAPPDATA%\FamilyTreeViewer\logs named after the start time (e.g. 2026_12_16__23_22_12.log); writing entries follows in the next step.
  - Only the newest log files are kept (20 by default, adjustable under Settings → Logs, which also opens the folder); older ones are deleted, other files in the folder are never touched.
- Added logging to find and fix bugs.
  - Each log starts with the program version, Windows, Java, screens and settings; entries have time, level, thread and area, errors their full stack trace.
  - Logged: every uncaught exception on any thread, every error shown to the user, errors that were silently ignored before, Java and JavaFX warnings, and the user's actions (open, save, export, media, edit, undo/redo, pages, menu, settings, updates, map).
  - A watchdog writes a snapshot of all threads when the user interface does not respond for 5 seconds, and how long it hung.
  - A normal exit ends the log with a marker; the next start warns if the previous one did not end normally.
  - Java crash reports (hs_err) are written into the program folder and moved into the log folder at the next start.
  - Detailed logging (DEBUG) is on by default and can be switched off under Settings → Logs; a file stops at 10 MB.
  - No personal data: only person IDs and counts, the Windows user name is replaced by %USERPROFILE%.
- Left out empty data in the person view.
  - Sections and rows without data are no longer shown (no "unknown" or "none recorded").
  - Only an explicit "no siblings" or "no children" is shown, and "deceased" for a death without date or place.
  - Education and occupations without details show only their name.
- Added a build check for every push.
  - New workflow build.yml runs the tests and builds the exe on every push and pull request.
  - Compiler warnings are errors now (-Xlint:all -Werror); fixed the four there were.
  - Added .editorconfig; .gitattributes in English and with CRLF for PowerShell scripts.
- Renamed classes whose names no longer fit.
  - In code the file type is called "chronicle", as in the English UI (ChronicleDocument, package chronicle, …); the .chronik file format stays unchanged.
  - ChronikImage is now MediaItem and ImageTag is now MediaTag, because they stand for images, audio and video; ImageActions is now MediaActions.
  - GermanShortcut is now Shortcuts.
  - Comments with German UI wording or Texts.get calls rewritten in plain English.
- Sorted the classes into packages by feature.
  - New packages app, net and map; ChronicleDocument, Autosave and GedcomExport moved to chronicle.
  - The ui package is split into common, format, main, person, tree, media, calendar, map, export, settings and update.
  - The settings node and the resources are found by a fixed path, so moving classes never loses the user's settings.
- Moved all texts out of the file formats and the model.
  - The GEDCOM, model and chronicle code reports problems as codes (Problem, ProblemException); the UI turns them into texts.
  - Undo steps record what changed (EditDescription); the UI builds the tooltip text.
  - The GEDCOM export gets its words (media folder, unknown submitter, medium) from the UI.
  - Error messages in the log name the problem instead of repeating the text, so no line of the family tree ends up in a log.
  - New tests check that these layers never use the UI, the settings or the texts.
- Made background work go one way.
  - New class Background: named daemon threads whose failures always end up in the log.
  - Registering the file type, the automatic update check, progress dialogs, map tiles and the place search use it.
  - A place search that fails unexpectedly now reports the error instead of never finishing.
- Moved the family tree layout and the edit decisions out of the UI, with tests.
  - FamilyTreeLayout computes where cards and lines go; FamilyTreeView only draws them.
  - PersonEditing holds the conflict resolution, the portrait check and the media edit of the edit flow.
- Moved the remaining decisions of the calendar, saving and start out of the UI, with tests.
  - CalendarFilter decides which persons and days the calendar shows.
  - DocumentSaver's first save step and suggested file name are plain methods.
  - StartPerson picks the person shown on opening; Page is its own enum and knows what replaces the map.
- Split the person page into its sections.
  - PersonRows decides which sections and rows are shown, with tests.
  - LifeSections and FamilySections build the sections; PersonViewParts holds the shared links, places and rows.
- Split the settings dialog into one class per section.
  - Each section adds its rows and saves its own values; the dialog only puts them together.
  - The log line after saving now lists all saved values (theme, language and name days were missing before).
- Split the person edit dialog into its parts.
  - EventFields, PartnershipFields and ActivityList are their own classes; EditFields holds the shared helpers.
  - NewMediaField and NotesField hold the media and notes parts.
- Split the main window into its parts.
  - BookPages holds the two pages, their bookmarks, the lazily created pages and the map availability.
  - EditFlow runs the person edit, ChronicleMenu the menu with its shortcuts, UndoButtons the undo and redo buttons.
  - MainWindow only wires them together.
- Moved reading and checking the language files out of Texts.
  - LanguageFiles finds, reads and checks the files; Texts looks the texts up and keeps its public methods.
- Reduced the global state.
  - In the UI only the main window and the settings dialog read the settings; the views get them through their constructors (checked by a test).
  - The automatic update check remembers in the app, not in static fields, that it ran and which update failed.
  - Texts are no longer cached in static fields (month and weekday names, date words, a few labels).
  - The static state that stays (logging, texts, place search, map tiles, theme, toast) explains why.
- Fixed that removing an image or audio/video file gave its title to the next one.
  - After removing, the image and media windows showed the next file but first stored the title field, which still held the removed file's title.
- Made the code more consistent.
  - Every alert goes through Dialogs, which got a variant with own content (conflict question, update offer).
  - The image and media windows share MediaList for paging, titles and removing, with tests.
  - The map knows the birthplace from the person instead of comparing a shown text.
  - Javadoc for the remaining public classes; examples in English; two silent catch blocks now log.
- Made building easier for newcomers.
  - Checked that a fresh clone builds, tests and runs with the Gradle wrapper alone.
  - The build script explains its tasks and the test settings; all own tasks have a group and description.
  - build-and-run.bat uses Windows' find.exe, so it also detects the running program from Git Bash.
  - The README names the requirements and the fix for TLS errors behind an antivirus or proxy.
- Shared the sample data of the tests.
  - TestData loads or copies the sample family; 21 test classes used to repeat its path.
- Added developer documentation.
  - CONTRIBUTING.md: requirements, build and test, the code rules, adding a language, commits, releases.
  - docs/architecture.md: layers, the model, undo, the file format, texts, online features, updates, logging.
  - A package-info.java for every package; gradlew javadoc works and runs without warnings.
- Made methods package-private that no other package uses.
  - 30 methods were public only because of the move into packages; an unused one was removed.
- Fixed the Polish month names of name days.
  - After a day number the month is now in the genitive ("29 czerwca" instead of "29 czerwiec"); new text list date.monthsAfterDay.
- Fixed the English "Cancel" button in Polish.
  - The edit dialog, the settings and the portrait crop used JavaFX's own Cancel button, which has no Polish text; they now use the translated one, and a test checks it.
- Fixed that the media player stayed at the end after playing.
  - The button kept showing "pause" and the time stayed at the end; now the player goes back to the start and shows "play".
- Fixed that playing again after the end continued at the end.
  - At the end the player now goes back to the start and pauses (stop() ignored later seeks on Windows).
  - Play at the very end (e.g. after dragging the time slider to the right) starts from the beginning.
- Made the log English in every UI language.
  - Menu clicks and shown errors are logged with their text keys instead of the translated texts.
  - Error dialogs whose header was only a file name now say "File: …".
- Reported network, update and map problems as problem codes.
  - Http, OsmClient, Geocoder, Updater and Release throw ProblemExceptions instead of exceptions with translated texts; ErrorText turns them into the texts shown to the user.
  - A map server error names only the host, no longer the full address (a place search address contains the place name).
  - OsmClient takes the language for Accept-Language from the default locale instead of the texts.
  - LayersTest checks that net, update and map use no texts, JavaFX or UI.
- Removed the cycles between packages.
  - New package config with AppSettings and AppVersion, new package windows with FileAssociation; app is now only the start (Launcher, FamilyTreeViewerApp) and no other package uses it.
  - The log gets its settings from the app at the start (Logging.Setup) instead of reading them; AppSettings stores the colour scheme by name, so it no longer depends on the UI.
  - ChronicleFileChooser and MediaTiles moved to ui.common, PortraitView and MediaSection to ui.person, so ui.person no longer uses ui.media.
  - LayersTest checks that no packages depend on each other in a cycle; architecture docs and package descriptions updated.
- Gave the image window and the media player a shared frame.
  - New MediaWindow holds what both windows had twice: paging, title field, list of linked persons, "add person" button, bottom bar, remove with question, jumping to a person.
  - ImageTagWindow and MediaPlayerWindow only add the image with tags and the player.
  - New PlayerTime with the time display and the end-of-media rule, with tests (PlayerTimeTest).
- Simplified recording undo steps in the family tree.
  - New FamilyTree.Edit: an edit touches the nodes (and the media data) before changing them and then records the step; it is the only caller of EditHistory.record.
  - updatePerson, removeNameDays, setPlaceCoordinates and editMedia use it instead of copying nodes and building the changes each on their own, so new edits (e.g. adding persons) stay short.
  - New test for setPlaceCoordinates with undo and redo.
- Made the undo descriptions of media changes typed.
  - FamilyTree.editMedia takes an EditDescription.Media (what was done, the person, the media type) instead of a text built by the UI; EditDescription.Text is gone.
  - EditText makes the same tooltip texts as before from it, so the model gets no translated texts any more.

## 0.1.1 – 2026-12-16

- Made updates faster and safer.
  - Downloads use HTTP/1.1 without a connect timeout: with HTTP/2 the release came in at about 250 KB/s instead of about 6 MB/s, and in Java 17 the connect timeout closed the download after GitHub's redirect.
  - The update script keeps the backup of the previous version until the new version is running; if it does not start (e.g. removed by a virus scanner), the previous version is restored and started again.
  - The script reports known problems as codes that the program shows as texts in the current language (new version did not start, program still running, no administrator rights).
  - A version whose update just failed is not offered again automatically in the same session.
  - Releases are built with the Oracle JDK like on the development machine, because Norton flagged the launcher built with Temurin (IDP.HELU.PSD11).

## 0.1.0 – 2026-12-16

- First release.
