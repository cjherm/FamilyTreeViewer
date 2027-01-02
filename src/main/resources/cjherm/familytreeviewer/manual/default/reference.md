# Main window {#main-window}
The main window is an open book. The leather strip at the top holds the menu, the search, this help and Undo. Below it lie two pages; the bookmarks at the sides choose what each page shows.

## Help and this manual {#help-pointer}
Click the **?** button, then click on whatever you want to know more about. The manual opens at the matching entry. Nothing is changed or triggered by that click, not even on a delete button.
- **Esc** or the right mouse button ends the question mark pointer.
- **F1** opens the manual for the window you are in.
- The mouse wheel still scrolls while the pointer is active.
The manual can stay open while you work. Names printed like {common.apply} are written on the screen in the same way.

## Searching for a person {#person-search}
Type part of a name and choose the person from the list. Birth names are found too. If nobody matches, the list says {search.nothingFound}.

## Undo and redo {#undo-redo}
Undo takes back the last change, Redo brings it back. Rest the mouse on the button to read which change it is.
- **Ctrl+Z** is Undo, **Ctrl+Y** is Redo.
- One step covers everything that was applied together, for example a whole import.
- How many steps are kept is set in [Settings](#settings-editing).
- After closing the chronicle, earlier steps are gone. Use a [backup](#restore-backup) then.

## Pages and bookmarks {#bookmarks}
The bookmarks on the left choose the left page, those on the right the right page: {page.person}, {page.list}, {page.media}, {page.tree}, {page.calendar} and {page.map}.
- Each page can be open only once. Choosing the one that is open on the other side swaps the two.
- The map bookmark is grey while the map is switched off in [Settings](#settings-online).

## Ribbon: start person {#ribbon}
The ribbon at the top right marks the person the chronicle opens with. Click it to set the bookmark for the person shown, click again to remove it. A bookmark with the first name then leads back to that person from anywhere.
- The chronicle must have been saved once.
- The bookmark belongs to opening the last chronicle automatically. Switching that off in [Settings](#settings-general) removes it.

# Chronicle menu {#chronicle-menu}
A chronicle is one family tree with its photos and recordings. This menu opens, saves, imports and exports chronicles, and leads to the settings.

## New, open and save {#files}
- {menu.new} (**Ctrl+N**) asks for a name and creates an empty chronicle.
- {menu.open} (**Ctrl+O**) opens a chronicle (.chronik) or a GEDCOM file (.ged).
- {save.save} (**Ctrl+S**) saves the open chronicle. The first time after opening, the program asks before it overwrites the file.
- {menu.saveAs} (**Ctrl+Shift+S**) saves under a new name. You choose whether the chronicle moves there or a copy is made.
A GEDCOM file is never overwritten. Saving turns it into a new chronicle.
The title of the window shows when there are unsaved changes.

## Import chronicle {#import}
{menu.importChronicle} adds persons from another chronicle or GEDCOM file to the open one. First [choose the persons](#import-persons), then [settle contradictions](#import-conflicts) if there are any. Undo takes the whole import back.

## Restore backup {#restore-backup}
When a chronicle is saved for the first time after opening, its previous state is kept as a backup. The last three are kept, in the folder **Backups** next to the chronicle. {menu.restoreBackup} lists them by date.
> Backups lie on the same computer. Copy the whole folder of the chronicle to another drive from time to time.

## After a crash {#recovery}
Every change is also recorded in the background. If the program or the computer stops unexpectedly, the program offers to restore the unsaved changes the next time you open the chronicle. Entries in an open {personEdit.title} window are kept as well.

## On this day {#on-this-day}
Shows what happened on today's date in earlier years: births, weddings, deaths and more. A click on a person shows them. Only entries with an exact day can appear.
The window can open by itself once a day; this is set at the bottom of the window or in [Settings](#settings-general).

# Start window {#start-window}
- {start.continue} opens the last chronicle.
- {start.open} opens a chronicle or GEDCOM file, {start.new} creates a chronicle.
- {start.sample} opens a made-up family for trying things out. It is a copy, so nothing can go wrong.
- {start.autoOpen} skips this window at the next start. To see it again, untick the option in [Settings](#settings-general).

# Person page {#person-page}
Shows everything recorded about one person. Areas without data are left out. Click the name of a relative to go to them.
If a birthday is at most 14 days away, a note appears below the name.

## Add relatives {#person-add}
The plus adds a father, mother, partner, child, brother or sister, a person without a link, or media.
- For a child the program asks which partnership it belongs to if there are several.
- Father and mother can be added only if they are not recorded yet.

## Edit {#person-edit}
The pencil opens [Edit person](#edit-person), where all details can be changed.

## Delete person {#person-delete}
The bin removes the person from the chronicle, from all families, and from the pictures they are marked on. Photos and recordings stay. The program asks first, and Undo brings the person back.

## Portrait {#person-portrait}
Click the portrait to open the photo it comes from. Right-click it for {portrait.changeCrop} and {portrait.remove}. Without a portrait, choose one in [Edit person](#edit-portrait) or right-click a photo of the person and choose {portrait.use}.

## Short text about the life {#life-text}
Up to five sentences the program writes from the recorded data. The text changes by itself when the data change. To word it differently, [edit the person](#edit-life-text). To copy it, mark a part with the mouse and press **Ctrl+C**, or right-click it. It can be switched off in [Settings](#settings-general).

## Places {#person-places}
Click a place to see it on the map. Right-click it to open it in the browser or to copy it.

## Media of the person {#person-media}
All photos, recordings and films this person is linked with. Click one to open it. Right-click a photo to use it as the portrait.

## Red notes: contradictions {#conflicts}
Red text marks data that cannot all be right, for example "Has no children" although a child is recorded. Nothing is lost or changed by it. To solve it, correct one of the two in [Edit person](#edit-family).

# Edit person {#edit-person}
Changes are kept only after {common.apply}. {common.cancel} discards everything entered in this window.

## Dates {#dates}
A date need not be complete. These all work:
- 14.03.1920 or 14 March 1920
- March 1920 or 03.1920
- 1920
- about 1980, before 1900, after 1900
- between 1900 and 1910, from 1990 to 1998
Dates in the future are not accepted. A red note below the field shows what is wrong.

## Names and sex {#edit-names}
Enter the birth name only if it differs from the surname, for example after marriage. Both names are found by the search.

## Portrait {#edit-portrait}
Click the portrait to [choose a photo](#portrait-choose) from the chronicle or from the computer.

## Life events {#edit-events}
Birth, baptism, first communion, confirmation and death, each with a [date](#dates), a place and a country. Tick {personEdit.deceased} to enter the death; the date may stay empty.
While you type a place, places already used are suggested.

## Family {#edit-family}
Type a name to add a parent, partner, child, brother or sister.
- To link a person who already exists, choose them from the suggestions.
- A name that is only typed creates a new person, marked {familyEdit.new}.
- **✕** removes only the link. The person stays in the chronicle.
- Tick "Has no children" or "Has no siblings" only if that is certain. If some are recorded, the program asks whether to delete or keep them.

## Engagement, marriage, divorce or separation {#edit-partnership}
Tick {event.divorced} also for a couple that separated without having been married. There is one block for each partnership. The details belong to both partners, so they also appear on the partner's page.

## Education and occupation {#edit-activities}
Several entries are possible. The period takes the same forms as a [date](#dates), for example "from 1990 to 1998".

## Name day {#edit-name-day}
Enter day and month, for example 29.06. Double-click the field for a small calendar, or use {nameDay.fromList} to look the name up. Shown only if name days are switched on in [Chronicle Preferences](#preferences-name-days).

## Text about the life {#edit-life-text}
The text shown at the top of the person page. Until you change it, the program makes it from the recorded data. Your own text stays as it is, even when the data change; {personEdit.lifeTextReset} or an empty field brings the automatic one back. Shown only if the text is switched on in [Settings](#settings-general).

## Media {#edit-media}
Adds photos, recordings and films and links them with this person. New photos can be marked after applying.

## Notes {#edit-notes}
Free text, as many notes as you like. Empty notes are deleted when applying.

## Undo in this window {#edit-undo}
These two arrows affect only what was entered in this window. **Ctrl+Z** and **Ctrl+Y** work too. After applying, Undo in the main window takes back the whole edit.

# Choosing a portrait {#portrait-choose}
Shows the photos of the person first, then all others of the chronicle. Click one to choose the crop. {portraitSource.fromDisk} takes a new photo, {portraitSource.none} removes the portrait.

## Crop {#portrait-crop}
Drag the frame over the face, or click into the photo. The slider or the mouse wheel changes its size. The photo itself is not changed.

# List {#list-page}
All persons of the chronicle in alphabetical order. Click a person to show them. To find someone quickly, use the [search](#person-search).

# Media page {#media-page}
All photos, recordings and films of the chronicle. {gallery.show} limits the page to one kind.

## Search media {#media-search}
Finds media by title, file name, date, place, description and the names of the persons. With several words, all of them must occur, for example "Anna 1946". **Esc** clears the search.

## Add media {#media-add}
Choose one or more files. A file that is already in the chronicle is not added twice. Whether files are copied is set in [Chronicle Preferences](#preferences-media).

## A photo, recording or film {#media-card}
Click it to open it. There you can add a title, date, place and description and say who it shows.

## Missing files {#media-missing}
An exclamation mark means the file is no longer where it was, for example because it was moved or a drive is not connected. Click the mark to look for the file, or use {missingMedia.searchFolder} for all missing files at once. Files are recognised by their content, even with a new name.

# Photo window {#image-window}
Shows one photo with its details and the persons on it. The same controls are found in the window for recordings and films.

## Marking persons {#image-tags}
Click a face and choose the person. If someone is not recorded yet, add them on the person page first.
- Drag a mark to move it.
- Click a mark to change the person or to remove the mark.

## Title, date, place, description {#media-details}
All fields are optional. The [date](#dates) may be incomplete, and known places are suggested. The name of the file does not change.

## Date from the file {#media-photo-date}
Digital cameras and phones store the day a photo was taken in the file. While the date is empty, the program offers that day below the field; click it to use it. For a scanned photo it may be the day of the scan, so it is never filled in by itself.

## Persons {#media-persons}
Everyone linked with this photo or recording. Click a name to go to that person, **✕** removes the link. {imageWindow.linkWithoutSpot} links someone without marking a place, for example the photographer.

## Turning {#media-turn}
Turns the picture by 90 degrees in the chronicle. The file itself stays as it is.

## Removing from the chronicle {#media-remove}
The bin removes the photo or recording together with its marks, and portraits taken from it. The program asks first.

## Previous and next {#media-paging}
Moves through the photos or recordings from which this one was opened.

## Applying changes {#media-apply}
- {common.apply} keeps the changes, the window stays open.
- {media.applyAndClose} keeps them and closes the window. **Esc** does the same.
- {common.cancel} takes back everything since opening the window or since the last {common.apply}.

# Recordings and films {#player-window}
Plays sound and films, and records who can be heard or seen at which moment.

## Playing {#player-controls}
Play or pause, move the slider to another moment, and set the volume. The other buttons link a person with the current moment, or without a time.

## Marking persons in a film {#player-moments}
Click a person in the picture. The film pauses and the program asks who it is. The mark belongs to this moment of the film.

## Names below the slider {#player-timeline}
Each name shows when a person appears. Click it to go there. Right-click it to move it to the current moment or to remove it.

## Open with default program {#player-external}
Opens the file in the program Windows uses for it. Needed for [formats](#formats) FamilyTreeViewer cannot play itself. Persons can still be linked here.

# Family tree page {#tree-page}
Shows one person in the centre with their ancestors above and descendants below. Drag with the mouse to move the tree, turn the wheel to zoom, and hold **Shift** while turning it to move sideways.

## Cards {#tree-card}
Click a card to put that person in the centre. Right-click it to add relatives or to delete the person.

## Dashed cards {#tree-missing-parent}
A father or mother who is not recorded. Click the card to add them.

## More brothers and sisters {#tree-more-siblings}
Only the nearest siblings have room. The number shows how many more there are; click the sibling's card to reach them.

## Zoom {#tree-zoom}
- **−** and **+** change the size (**Ctrl+Minus**, **Ctrl+Plus**).
- Double-click the percentage for 100 % (**Ctrl** and zero).
- {tree.auto} chooses a size at which parents and children are fully visible.
- {tree.fit} shows the whole tree.
A size you set yourself lasts until you choose another person.

# Calendar page {#calendar-page}
Shows one month with birthdays, death days and name days. Move with the arrows or **Page Up** and **Page Down**; {calendar.today} returns to this month. Click an entry to show the person.
Only dates with a known day and month can appear. To print the calendar, use [Export as PDF](#export-pdf).

## What is shown {#calendar-filters}
Tick {calendar.birthdays}, {calendar.deathDays} and {calendar.nameDays} as you like. {calendar.deceased} decides whether persons who have died appear at all, so death days need it too.

## Choosing persons {#calendar-persons}
Limits the calendar to some persons. Tick them one by one, or click a person and use {personSelection.relatives} to take their ancestors, descendants or the whole branch. The choice is remembered for this chronicle.

# Map page {#map-page}
Shows where the persons were born and where photos, recordings and films were made. Drag to move the map, turn the wheel or double-click to zoom. The map comes from OpenStreetMap and needs the internet.

## Portraits on the map {#map-markers}
Each place shows up to three persons; a number tells how many more there are. Click a portrait to show the person.

## Media on the map {#map-media}
Media appear at the place entered in their [window](#media-details), as a small picture with their number. Click it to open all media from there.

## Line below the map {#map-status}
Tells how many persons are shown and which places were not found. Places without coordinates are looked up by name once and then kept in the chronicle. If a place is not found, check its spelling and add the country in [Edit person](#edit-events).

# Import: choosing persons {#import-persons}
Tick the persons to import. {personSelection.relatives} takes the relatives of the person you clicked.
- {importChronicle.status.present}: nothing new, the person stays unchanged.
- {importChronicle.status.partial}: the missing details are added.
- {importChronicle.status.conflict}: some details differ. The program asks which are right.
Links to persons who are not chosen are left out.
Photos and recordings that are already here are not added twice. If their date, place or description is missing here, it is taken over; what you entered stays.

## Contradictions {#import-conflicts}
For each difference choose {importConflict.own}, {importConflict.imported}, another value, or none. The buttons for all take one side for the whole person.
If two persons only look alike, tick {importConflict.different}. Both are then kept.

# Export as GEDCOM {#export-gedcom}
GEDCOM (.ged) is the format nearly all genealogy programs can read. The program writes version 5.5.1 in UTF-8.
- Not included are marks on pictures, portrait crops, name days, the "No siblings" flag and the Chronicle Preferences.
- Photos and recordings are copied into a folder next to the file if you tick {export.withMedia}.
Your chronicle is not changed. Do not use the export as a backup, because it does not contain everything.

# Export as PDF {#export-pdf}
Creates a file for printing or sending.
- **Person**: the details of the person page with the portrait and the [text about the life](#life-text), without photos.
- **Calendar**: a whole year or a part of it on one A4 page. It shows the same persons and days as the [calendar page](#calendar-page), so set that up first.

# Settings {#settings}
These settings apply to the program on this computer, whichever chronicle is open.

## General {#settings-general}
- {start.autoOpen}: skips the start window.
- {settings.onThisDay}: at most once a day for each chronicle.
- {settings.lifeText}.

## Language {#settings-language}
A new language appears after a restart. {settings.addLanguage} adds your own language file (.xml); texts missing in it appear in English. This manual is available in English only.

## Windows {#settings-windows}
Lets chronicles and GEDCOM files open with a double-click in Explorer.

## Editing {#settings-editing}
How many changes Undo can take back, from 1 to 500.

## Logs {#settings-logs}
Log files help to find errors. They contain no names, dates, places or notes. Each start writes a new file; older ones are deleted. Switch on {settings.detailedLogging} only when looking for an error.

## Online functions {#settings-online}
With {settings.onlineAllowed} switched off, the program never connects to the internet. Otherwise it connects only for:
- the map (OpenStreetMap),
- looking up places; only the name of the place is sent,
- looking for updates.
Your family data are never uploaded.

## Updates {#updates}
The program can look for a new version at start, or when you click {settings.checkUpdates}. Nothing is installed without asking. Your chronicles are not touched.

# Chronicle Preferences {#chronicle-preferences}
These settings are saved in the open chronicle and apply only to it.

## Name days {#preferences-name-days}
Switches name days on and chooses the calendar used to look them up. At present there is a Polish one. Switching name days off deletes those already entered; the program asks first.

## Media files {#preferences-media}
- **Copy**: new files are copied into the folder of the chronicle. Recommended, because nothing goes missing when the originals are moved.
- **Leave them where they are**: saves space, but the files must stay in place.
The choice applies to files added from now on.

# Background knowledge {#background}
For those who want to know more.

## Keyboard shortcuts {#shortcuts}
- **F1**: manual for this window
- **Ctrl+N**, **Ctrl+O**: new, open
- **Ctrl+S**, **Ctrl+Shift+S**: save, save as
- **Ctrl+E**: export as GEDCOM
- **Ctrl+Z**, **Ctrl+Y**: undo, redo
- **Ctrl+Plus**, **Ctrl+Minus**, **Ctrl+0** (zero): size of the family tree
- **Page Up**, **Page Down**: month in the calendar

## File formats {#formats}
- Photos: JPG, PNG, GIF, BMP and TIFF. WebP, AVIF, JPEG XL and camera RAW work if Windows has the matching extension. HEIC is not supported; save such photos as JPG first.
- Sound played in the program: MP3, M4A, AAC, WAV, AIFF.
- Films played in the program: MP4, M4V and MOV with H.264.
- Other common formats, such as OGG, FLAC, WMA, AVI, MKV or WMV, can be added and open in their own program.

## Where everything is stored {#folders}
- Chronicles: **Documents\FamilyTreeViewer**, one folder each, with the file (.chronik).
- Photos and recordings: in the folder **Media** of the chronicle.
- Backups: in the folder **Backups** of the chronicle.
- Logs, map pictures and added languages: **%LOCALAPPDATA%\FamilyTreeViewer**.
> To move a chronicle to another computer, copy its whole folder, not just the file.

## GEDCOM details {#gedcom}
Data from other programs that FamilyTreeViewer does not show are kept in the chronicle and written again on export. GEDCOM files are read but never changed.
