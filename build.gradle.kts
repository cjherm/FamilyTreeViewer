plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "cjherm.familytreeviewer"
version = "0.1.0"

// Language files: only English (default.xml) goes into the jar as the fallback; the others are
// copied as XML files into the folder "texts" next to the exe (see the jpackage task).
val languageSources = layout.projectDirectory.dir("src/main/resources/cjherm/familytreeviewer/texts")

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Automatische Sicherungen der Tests nicht im echten %LOCALAPPDATA% ablegen
    systemProperty("familytreeviewer.autosave", layout.buildDirectory.dir("tmp/test-autosave").get().asFile.absolutePath)
    // The tests check the German texts and formats
    systemProperty("familytreeviewer.language", "german.xml")
    // Languages added in tests not in the real %LOCALAPPDATA%
    systemProperty("familytreeviewer.languages", layout.buildDirectory.dir("tmp/test-languages").get().asFile.absolutePath)
    systemProperty("familytreeviewer.texts", languageSources.asFile.absolutePath)
}

tasks.named<JavaExec>("run") {
    systemProperty("familytreeviewer.texts", languageSources.asFile.absolutePath)
}

tasks.jar {
    exclude { it.path.startsWith("cjherm/familytreeviewer/texts/") && it.name.endsWith(".xml") && it.name != "default.xml" }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

javafx {
    // JavaFX 21 ist die LTS-Version, die noch mit Java 17 laeuft.
    version = "21.0.5"
    modules = listOf("javafx.controls", "javafx.media")
}

application {
    // Launcher (nicht von Application abgeleitet), damit JavaFX auch vom
    // Classpath aus startet, wie im jpackage-Build.
    mainClass = "cjherm.familytreeviewer.Launcher"
}

// ---------------------------------------------------------------------------
// App-Icon: aus packaging/icon.svg die PNGs (Fenster) und die .ico (exe) erzeugen.
// Nur nach Aenderungen am Icon aufrufen: gradle generateIcons
// Die erzeugten Dateien werden eingecheckt; der normale Build braucht das nicht.
// ---------------------------------------------------------------------------
val tools by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}

val appIcon = layout.projectDirectory.file("packaging/FamilyTreeViewer.ico")
// Symbol fuer .chronik-Dateien; liegt im Programmordner (app/chronik.ico), siehe FileAssociation
val chronikIcon = layout.projectDirectory.file("packaging/chronik.ico")

val generateFileIcon by tasks.registering(JavaExec::class) {
    group = "build"
    description = "Erzeugt packaging/chronik.ico (Datei-Symbol) aus packaging/chronik-file.svg."
    classpath = tools.runtimeClasspath
    mainClass = "cjherm.familytreeviewer.tools.IconGenerator"
    args(file("packaging/chronik-file.svg").absolutePath, chronikIcon.asFile.absolutePath)
}

tasks.register<JavaExec>("generateIcons") {
    group = "build"
    description = "Erzeugt die Icon-Dateien (PNGs und .ico) aus packaging/icon.svg und das Datei-Symbol."
    dependsOn(generateFileIcon)
    classpath = tools.runtimeClasspath
    mainClass = "cjherm.familytreeviewer.tools.IconGenerator"
    args(
        file("packaging/icon.svg").absolutePath,
        file("src/main/resources/cjherm/familytreeviewer/icon").absolutePath,
        appIcon.asFile.absolutePath
    )
}

// ---------------------------------------------------------------------------
// jpackage: eigenstaendiges Windows-Programm inkl. Java-Runtime erzeugen.
// Ergebnis: build/jpackage/FamilyTreeViewer/FamilyTreeViewer.exe
// ---------------------------------------------------------------------------
val jpackageLauncher = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(17)
}

val jpackageInput = layout.buildDirectory.dir("jpackage-input")
val jpackageOutput = layout.buildDirectory.dir("jpackage")

val prepareJpackageInput by tasks.registering(Sync::class) {
    from(tasks.jar)
    from(configurations.runtimeClasspath)
    from(chronikIcon)
    into(jpackageInput)
}

tasks.register<Exec>("jpackage") {
    group = "distribution"
    description = "Baut eine ausfuehrbare Windows-.exe (App-Image) mit jpackage."
    dependsOn(prepareJpackageInput)

    val jdkHome = jpackageLauncher.get().metadata.installationPath.asFile
    val outputDir = jpackageOutput.get().asFile

    doFirst {
        delete(outputDir)
    }

    executable = File(jdkHome, "bin/jpackage.exe").absolutePath
    args(
        "--type", "app-image",
        "--name", "FamilyTreeViewer",
        "--app-version", project.version.toString(),
        "--input", jpackageInput.get().asFile.absolutePath,
        "--main-jar", tasks.jar.get().archiveFileName.get(),
        "--main-class", application.mainClass.get(),
        "--icon", appIcon.asFile.absolutePath,
        "--dest", outputDir.absolutePath
    )

    doLast {
        copy {
            from(languageSources) {
                include("*.xml")
                exclude("default.xml")
            }
            into(File(outputDir, "FamilyTreeViewer/texts"))
        }
    }
}
