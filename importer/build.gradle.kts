plugins { id("org.jetbrains.kotlin.jvm") }

kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies { api(project(":core")) }

// Compares the new core with what the original code produced: see tools/core-check.sh
tasks.register<JavaExec>("coreCheck") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "port.sims3.importer.CoreCheckKt"
    args(rootProject.file("work/oracle/res").path, rootProject.file("work/oracle/core").path)
}
tasks.register<JavaExec>("scenePreview") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "port.sims3.importer.ScenePreviewKt"
    args(rootProject.file("work/oracle/res").path, rootProject.file("work/preview").path)
}
tasks.register<JavaExec>("uiPreview") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "port.sims3.importer.UiPreviewKt"
    args(rootProject.file("work/oracle/res").path, rootProject.file("work/preview").path)
}
// Plays the whole game over the core without a phone: pictures of a short script, then random keys and touches. -Pseeds=8 -Psteps=100000
tasks.register<JavaExec>("play") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "port.sims3.importer.PlayCheckKt"
    args(rootProject.file("work/oracle/res").path, rootProject.file("work/preview").path, findProperty("seeds") ?: 8, findProperty("steps") ?: 60000)
    jvmArgs("-Dstdout.encoding=UTF-8")
}
// All tables of the game with names, for those who write add-ons: work/tables.txt
tasks.register<JavaExec>("tables") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "port.sims3.importer.TablesKt"
    args(rootProject.file("work/oracle/res").path, rootProject.file("work/tables.txt").path)
}
