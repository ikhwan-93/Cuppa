import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

/**
 * Reads simple `KEY=value` lines from an env file. The file is optional: a
 * missing file returns an empty map, so CI without `.env.local` still builds.
 * No value is ever printed, and only the two names the build asks for are read.
 */
fun readLocalEnv(file: java.io.File): Map<String, String> {
    if (!file.isFile) return emptyMap()
    return file.readLines()
        .mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || !trimmed.contains('=')) return@mapNotNull null
            val key = trimmed.substringBefore('=').trim()
            val value = trimmed.substringAfter('=').trim().trim('"')
            key to value
        }
        .toMap()
}

/** Escapes a value for a Java string literal inside BuildConfig. */
fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.cuppa.coffee"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.cuppa.coffee"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The account URL and key live in the repository-root .env.local, which
        // is git-ignored. A missing file or a missing key yields empty strings,
        // so a hosted build without the secret still compiles and runs with
        // sign-in shown as unavailable.
        val localEnv = readLocalEnv(rootProject.layout.projectDirectory.file("../.env.local").asFile)
        buildConfigField("String", "SUPABASE_URL", buildConfigString(localEnv["CUPPA_SUPABASE_URL"].orEmpty()))
        buildConfigField("String", "SUPABASE_ANON_KEY", buildConfigString(localEnv["CUPPA_SUPABASE_ANON_KEY"].orEmpty()))
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    room {
        schemaDirectory("$projectDir/schemas")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.room:room-runtime:2.8.3")
    implementation("androidx.room:room-ktx:2.8.3")
    ksp("androidx.room:room-compiler:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    // Compose's transitive Espresso 3.5.0 uses an InputManager API removed on Android 16.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.room:room-testing:2.8.3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}

/**
 * Copies the single catalog file into the variant's assets. Doc 04 requires a
 * cacheable generated-assets task whose only input is `shared/recipes.json`.
 */
@CacheableTask
abstract class CopyCatalogTask : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDir.get().asFile.resolve("recipes.json")
        target.parentFile.mkdirs()
        source.get().asFile.copyTo(target, overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<CopyCatalogTask>(
            "copy${variant.name.replaceFirstChar(Char::uppercase)}Catalog",
        ) {
            source.set(rootProject.layout.projectDirectory.file("../shared/recipes.json"))
            outputDir.set(layout.buildDirectory.dir("generated/cuppaAssets/${variant.name}"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopyCatalogTask::outputDir)
    }
}

/**
 * Puts the catalog and the four shared fixtures on the unit-test classpath.
 * Doc 04 requires the fixtures to reach the tests without shipping in the app.
 */
val copyTestFixtures = tasks.register<Copy>("copyTestFixtures") {
    from(rootProject.layout.projectDirectory.dir("../shared/fixtures")) {
        include("*.json")
    }
    from(rootProject.layout.projectDirectory.file("../shared/recipes.json"))
    into(layout.buildDirectory.dir("generated/cuppaTestResources"))
}

android.sourceSets.getByName("test").resources.srcDir(copyTestFixtures.map { it.destinationDir })

tasks.matching { it.name.endsWith("UnitTestJavaRes") }.configureEach { dependsOn(copyTestFixtures) }
