# FamilyTreeViewer

Windows desktop application for managing family tree data (.ged/GEDCOM).

Tech stack: Java 17, JavaFX 21, Gradle.

## Run (development)

```
gradlew.bat run
```

## Build the Windows application

```
gradlew.bat jpackage
```

Output: `build\jpackage\FamilyTreeViewer\FamilyTreeViewer.exe`

The entire `build\jpackage\FamilyTreeViewer` folder contains its own Java runtime
and can be distributed without a Java installation.
