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

## 0.1.1 – 2026-12-16

- Made updates faster and safer.
  - Downloads use HTTP/1.1 without a connect timeout: with HTTP/2 the release came in at about 250 KB/s instead of about 6 MB/s, and in Java 17 the connect timeout closed the download after GitHub's redirect.
  - The update script keeps the backup of the previous version until the new version is running; if it does not start (e.g. removed by a virus scanner), the previous version is restored and started again.
  - The script reports known problems as codes that the program shows as texts in the current language (new version did not start, program still running, no administrator rights).
  - A version whose update just failed is not offered again automatically in the same session.
  - Releases are built with the Oracle JDK like on the development machine, because Norton flagged the launcher built with Temurin (IDP.HELU.PSD11).

## 0.1.0 – 2026-12-16

- First release.
