import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins { id("com.android.application") }

/** Splits the user's own copy of the game into patched classes and resources. Needs Gradle to run on JDK 24+. */
abstract class PatchGame @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val gameJar: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val patcher: RegularFileProperty
    @get:OutputFile abstract val classesJar: RegularFileProperty
    @get:OutputDirectory abstract val assetsDir: DirectoryProperty

    @TaskAction fun run() {
        val jar = gameJar.get().asFile
        if (!jar.isFile) throw GradleException("Put the original game at $jar (see README.md)")
        val assets = assetsDir.get().asFile
        assets.deleteRecursively()
        exec.exec {
            commandLine(File(System.getProperty("java.home"), "bin/java").path, patcher.get().asFile.path,
                jar.path, classesJar.get().asFile.path, File(assets, "game").path)
        }
    }
}

val patchGame = tasks.register<PatchGame>("patchGame") {
    gameJar = rootProject.layout.projectDirectory.file("original/game.jar")
    patcher = rootProject.layout.projectDirectory.file("tools/patcher/Patcher.java")
    classesJar = layout.buildDirectory.file("game/classes.jar")
}

android {
    namespace = "port.sims3"
    compileSdk = 36
    buildToolsVersion = "36.1.0"
    defaultConfig {
        applicationId = "port.sims3"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.11"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Personal builds only: the package contains EA material and must not be published.
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    // "original": the original bytecode on our J2ME. "own": the new core. Different applications, so both can stay on one phone.
    flavorDimensions += "engine"
    productFlavors {
        create("original") { dimension = "engine" }
        create("own") { dimension = "engine"; applicationIdSuffix = ".core"; versionNameSuffix = "-core" }
    }
    // floors, wallpapers and roofs of tools/finish.py; the game goes without them too
    sourceSets.maybeCreate("own").assets.directories.add("../art")
    // Frame-by-frame comparison with the PC, debug builds only.
    sourceSets.maybeCreate("originalDebug").java.directories.add("../j2me/src/scripted/java")
}

androidComponents { onVariants { it.sources.assets?.addGeneratedSourceDirectory(patchGame, PatchGame::assetsDir) } }

dependencies {
    "ownImplementation"(project(":importer"))
    "originalImplementation"(project(":j2me"))
    "originalImplementation"(files(patchGame.flatMap { it.classesJar }))
}
