plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "dev.migpbor.breu"
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }

    defaultConfig {
        applicationId = "dev.migpbor.breu"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        // For daily use and for battery and speed measurements. The debug key lets it replace the debug build and keep
        // its data; a public release needs its own key.
        create("optimized") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        warningsAsErrors = true
        // These fail when someone else publishes a release, not when this code changes.
        disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// One file for each version of each database. They are committed, and a released one never changes.
room {
    schemaDirectory("$projectDir/schemas")
}

roborazzi {
    outputDir = layout.projectDirectory.dir("src/test/screenshots")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.luaj)

    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.junit)
    testImplementation(libs.konsist)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}

// The architecture tests read the source files, so a source change must rerun them even when the bytecode is the same.
tasks.withType<Test>().configureEach {
    // With the 512 MB that Gradle gives, the screenshots fill the memory and it collects garbage all the time.
    maxHeapSize = "1g"
    maxParallelForks = 2
    // This JVM lives for one run, and most of its time went to optimizing code that runs only a few times.
    // This mode has a small code cache, and tests fail when it is full, so it gets the normal size.
    jvmArgs("-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=240m", "-XX:+UseParallelGC")
    inputs
        .dir("src/main/kotlin")
        .withPropertyName("architectureSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .dir(rootProject.file(".claude/skills"))
        .withPropertyName("skills")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // TasksDatabaseTest reads them, and the build may write the newest one.
    mustRunAfter("copyRoomSchemas")
    inputs
        .dir("schemas")
        .withPropertyName("databaseSchemas")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // ApkSizeTest, AutopilotTest, PrepareEmulatorTest and TestedTreeTest run or read these files.
    inputs
        .files(
            rootProject.file("scripts/check-apk-size.sh"),
            rootProject.file("scripts/autopilot.sh"),
            rootProject.file("scripts/find-tested-tree.sh"),
            rootProject.file("scripts/prepare-emulator.sh"),
            rootProject.file("scripts/read-github.sh"),
            rootProject.file("scripts/review-pr.sh"),
            rootProject.file(".claude/settings.json"),
            rootProject.file(".github/workflows/ci.yml")
        ).withPropertyName("testedScripts")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// `check` already covers lint and unit tests; add the build and screenshot gates.
tasks.named("check") {
    dependsOn("assembleDebug", "assembleOptimized", "verifyRoborazziDebug")
}
