// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

// On-device persistence for the Android and iOS apps: one Room database with a package per feature, and the sync that
// keeps each feature's copy in step with the server. The web app never uses this module and has no target here.
val appNamespace = "dev.vladleesi.braindanceapp"

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

kotlin {
    android {
        namespace = "$appNamespace.persistence"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 24
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        // Assets are off for this kind of library, and the device test's copy of the schemas is one.
        androidResources.enable = true
        // Room's bundled SQLite has native code for each Android ABI, which only a device or emulator can load.
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    iosArm64()
    iosSimulatorArm64()

    // Room's generated database constructors are expect and actual objects.
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        // The core module's test harness, which these tests use too.
        commonTest { kotlin.srcDir(rootProject.layout.projectDirectory.dir("core/src/testSupport/kotlin")) }
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.room3.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.kotlinx.coroutines)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.koin.core)
            // Ktor's client type, which the library's remote takes
            implementation(libs.ktor.client.core)
            implementation(libs.logging.napier)
        }
        getByName("androidDeviceTest") {
            dependencies {
                implementation(libs.androidx.tests.ext.junit)
                implementation(libs.androidx.tests.runner)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.room3.testing)
            }
        }
        commonTest.dependencies {
            implementation(libs.unit.tests.kotlin)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.client.core)
            implementation(libs.room3.testing)
            implementation(libs.kotlinx.serialization.json.okio)
            // The sign-out journeys run the account page's view model, which core keeps to itself.
            implementation(libs.androidx.lifecycle.viewmodel)
        }
    }
}

// The migration test on a device reads the exported schemas from the test app's assets.
androidComponents {
    onVariants { variant ->
        variant.deviceTests.values.forEach {
            checkNotNull(
                it.sources.assets,
            ) { "The device test has no assets folder." }.addStaticSourceDirectory("schemas")
        }
    }
}

// Room's compiler runs once per target. The plain `ksp` configuration is deprecated for multiplatform projects.
dependencies {
    add("kspAndroid", libs.room3.compiler)
    add("kspIosArm64", libs.room3.compiler)
    add("kspIosSimulatorArm64", libs.room3.compiler)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

tasks.named("detekt") {
    dependsOn("detektAndroidMain")
}

// CI passes an iPhone simulator that exists on its runner; locally the Kotlin plugin's default device is used.
providers.gradleProperty("iosTestSimulator").orNull?.let { simulator ->
    tasks.withType<KotlinNativeSimulatorTest>().configureEach { device.set(simulator) }
}

// The migration test reads the exported schemas, the recording tests the recorded answers of the library API, and the
// run limits test the API contract, which they find through these variables. `simctl spawn` hands the simulator
// process only the variables that have its prefix. The recordings and the contract are declared as inputs, because the
// task reads them without a dependency Gradle can see.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    environment(
        "SIMCTL_CHILD_PERSISTENCE_SCHEMA_DIR",
        layout.projectDirectory
            .dir("schemas")
            .asFile.absolutePath,
    )
    environment(
        "SIMCTL_CHILD_PERSISTENCE_RECORDINGS_DIR",
        layout.projectDirectory
            .dir("src/commonTest/recordings/library-sync")
            .asFile.absolutePath,
    )
    environment(
        "SIMCTL_CHILD_PERSISTENCE_CONTRACT_FILE",
        rootProject.layout.projectDirectory
            .file("docs/openapi.json")
            .asFile.absolutePath,
    )
    inputs
        .dir(layout.projectDirectory.dir("src/commonTest/recordings"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("libraryRecordings")
    inputs
        .file(rootProject.layout.projectDirectory.file("docs/openapi.json"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("apiContract")
}

tasks.named<Detekt>("detektAndroidMain") {
    setSource(files("src/commonMain/kotlin", "src/androidMain/kotlin"))
    config.setFrom(rootProject.files("config/detekt-type-resolution.yml"))
    // The core module offers several Android artifacts, so ask for the classes jars, as the Kotlin compilation does.
    val main =
        kotlin.targets
            .getByName("android")
            .compilations
            .getByName("main")
    classpath.setFrom(
        main.output.classesDirs,
        configurations
            .getByName(main.compileDependencyConfigurationName)
            .incoming
            .artifactView {
                attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") }
            }.files,
    )
}
