import java.time.Instant
import java.time.temporal.ChronoUnit

plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "cjherm.familytreeviewer"
// The program version. A release is made by pushing the tag v<version> (see .github/workflows/release.yml).
version = "0.4.0"

// Language files: only English (default.xml) goes into the jar as the fallback; the others are
// copied as XML files into the folder "texts" next to the exe (see the jpackage task).
val languageSources = layout.projectDirectory.dir("src/main/resources/cjherm/familytreeviewer/texts")

// The sample chronicle, shipped in the folder "sample" next to the exe (see SampleChronicle)
val sampleChronicle = layout.projectDirectory.dir("sample-chronicle")

repositories {
    mavenCentral()
}

dependencies {
    // Windows functions without own native code (TitleBar: colour of the title bars); Apache License 2.0
    implementation("net.java.dev.jna:jna:5.17.0")
    // PDF export (ui.export.PdfCanvas); Apache License 2.0
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// ---------------------------------------------------------------------------
// Tests: system properties keep them away from the user's data (settings in the registry, autosave, logs,
// added languages under %LOCALAPPDATA%) and make them run in German.
// ---------------------------------------------------------------------------
tasks.test {
    useJUnitPlatform()
    // Don't put the tests' automatic backups into the real %LOCALAPPDATA%
    systemProperty("familytreeviewer.autosave", layout.buildDirectory.dir("tmp/test-autosave").get().asFile.absolutePath)
    // The tests check the German texts and formats
    systemProperty("familytreeviewer.language", "german.xml")
    // Languages added in tests not in the real %LOCALAPPDATA%
    systemProperty("familytreeviewer.languages", layout.buildDirectory.dir("tmp/test-languages").get().asFile.absolutePath)
    systemProperty("familytreeviewer.texts", languageSources.asFile.absolutePath)
    // Settings of their own instead of the user's (registry HKCU\Software\JavaSoft\Prefs)
    systemProperty("familytreeviewer.prefs", "/cjherm/familytreeviewer-test")
    systemProperty("familytreeviewer.logs", layout.buildDirectory.dir("tmp/test-logs").get().asFile.absolutePath)
}

// gradlew run: the language files are read from the source folder (the exe has them in its "texts" folder).
// Unlike the tests, run uses the real settings, autosave and log folders.
tasks.named<JavaExec>("run") {
    systemProperty("familytreeviewer.texts", languageSources.asFile.absolutePath)
    systemProperty("familytreeviewer.sample", sampleChronicle.asFile.absolutePath)
}

// Version and build time for the program (AppVersion): written anew at every build.
val versionInfoDir = layout.buildDirectory.dir("generated/version")
val generateVersionInfo by tasks.registering {
    group = "build"
    description = "Writes version.properties (version and build time) for AppVersion."
    val appVersion = project.version.toString()
    val output = versionInfoDir
    outputs.dir(output)
    outputs.upToDateWhen { false }
    doLast {
        val file = output.get().file("cjherm/familytreeviewer/version.properties").asFile
        file.parentFile.mkdirs()
        val built = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        file.writeText("version=$appVersion\nbuilt=$built\n")
    }
}
sourceSets.main { resources.srcDir(versionInfoDir) }
tasks.processResources {
    dependsOn(generateVersionInfo)
    // the program's own licence, shown in the "About" dialog (kept once, in LICENSE)
    from("LICENSE") {
        into("cjherm/familytreeviewer/legal")
        rename { "gpl-3.0.txt" }
    }
}

// Only English goes into the jar (see languageSources above).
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
    // All compiler warnings are errors, so the code stays free of them (it had none on 2026-12-17)
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

// gradlew javadoc: API documentation of the sources in build/docs/javadoc (private members included).
tasks.javadoc {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        memberLevel = JavadocMemberLevel.PRIVATE
        addStringOption("Xdoclint:none", "-quiet")
    }
}

javafx {
    // JavaFX 21 is the LTS version that still runs on Java 17.
    version = "21.0.5"
    modules = listOf("javafx.controls", "javafx.media")
}

application {
    // Launcher (not a subclass of Application), so JavaFX also starts from the
    // classpath, as in the jpackage build.
    mainClass = "cjherm.familytreeviewer.app.Launcher"
}

// ---------------------------------------------------------------------------
// App icon: generates the PNGs (windows) and the .ico (exe) from packaging/icon.svg.
// Only run after changing the icon: gradle generateIcons
// The generated files are committed; the normal build doesn't need this.
// ---------------------------------------------------------------------------
val tools by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}

val appIcon = layout.projectDirectory.file("packaging/FamilyTreeViewer.ico")
// Icons for .chronik and .ged files; they lie in the program folder (app/chronik.ico, app/ged.ico), see
// FileAssociation
val chronikIcon = layout.projectDirectory.file("packaging/chronik.ico")
val gedIcon = layout.projectDirectory.file("packaging/ged.ico")

val generateChronikFileIcon by tasks.registering(JavaExec::class) {
    classpath = tools.runtimeClasspath
    mainClass = "cjherm.familytreeviewer.tools.IconGenerator"
    args(file("packaging/chronik-file.svg").absolutePath, chronikIcon.asFile.absolutePath)
}

val generateGedFileIcon by tasks.registering(JavaExec::class) {
    classpath = tools.runtimeClasspath
    mainClass = "cjherm.familytreeviewer.tools.IconGenerator"
    args(file("packaging/ged-file.svg").absolutePath, gedIcon.asFile.absolutePath)
}

val generateFileIcon by tasks.registering {
    group = "build"
    description = "Generates the file icons packaging/chronik.ico and packaging/ged.ico from their SVGs."
    dependsOn(generateChronikFileIcon, generateGedFileIcon)
}

tasks.register<JavaExec>("generateIcons") {
    group = "build"
    description = "Generates the icon files (PNGs and .ico) from packaging/icon.svg, and the file icon."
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
// jpackage: builds a standalone Windows program including the Java runtime.
// Result: build/jpackage/FamilyTreeViewer/FamilyTreeViewer.exe (plus app/, runtime/ and texts/)
// ---------------------------------------------------------------------------
val jpackageLauncher = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(17)
}

val jpackageInput = layout.buildDirectory.dir("jpackage-input")
val jpackageOutput = layout.buildDirectory.dir("jpackage")

// The jar, its libraries and the file icon: everything jpackage puts into the app folder.
// JNA's native part (jnidispatch.dll) is put there as a file too, so JNA loads it from the program folder instead of
// unpacking it into the temp folder at every start (an antivirus may block DLLs that appear there).
val prepareJpackageInput by tasks.registering(Sync::class) {
    group = "distribution"
    description = "Collects the jar, its libraries, JNA's DLL and the file icons for jpackage."
    from(tasks.jar)
    from(configurations.runtimeClasspath)
    from(chronikIcon)
    from(gedIcon)
    from({ configurations.runtimeClasspath.get().filter { it.name.startsWith("jna-") }.map { zipTree(it) } }) {
        include("com/sun/jna/win32-x86-64/jnidispatch.dll")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(jpackageInput)
}

tasks.register<Exec>("jpackage") {
    group = "distribution"
    description = "Builds an executable Windows .exe (app image) with jpackage."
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
        // Java crash reports into the program's app folder; the next start moves them into the
        // log folder (CrashReports). The path can only be set when Java starts.
        "--java-options", "-XX:ErrorFile=\$APPDIR/hs_err_pid%p.log",
        // JNA loads its DLL from the app folder and never unpacks one (see prepareJpackageInput)
        "--java-options", "-Djna.boot.library.path=\$APPDIR",
        "--java-options", "-Djna.nounpack=true",
        "--dest", outputDir.absolutePath
    )

    // the sample chronicle, and the other languages as editable files, next to the exe (Texts.textsDirectory)
    doLast {
        copy {
            from(sampleChronicle)
            into(File(outputDir, "FamilyTreeViewer/sample"))
        }
        copy {
            from(languageSources) {
                include("*.xml")
                exclude("default.xml")
            }
            into(File(outputDir, "FamilyTreeViewer/texts"))
        }
    }
}
