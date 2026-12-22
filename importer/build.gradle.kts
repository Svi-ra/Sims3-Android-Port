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
