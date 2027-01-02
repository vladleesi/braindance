// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import java.io.StringReader
import java.util.Properties

// The app's data, sign-in, and view-model logic without Compose. The shared module builds the UI on top of it.
val appNamespace = "dev.vladleesi.braindanceapp"
val apiFixturesProperty = "API_FIXTURES"

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

// A Gradle property (CI, -P) wins over the ignored root local.properties, as in the shared module.
val localProperties =
    providers
        .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .map { contents -> Properties().apply { load(StringReader(contents)) } }

fun configuredProperty(name: String): String =
    providers
        .gradleProperty(name)
        .orElse(localProperties.map { properties -> properties.getProperty(name).orEmpty() })
        .orNull
        .orEmpty()
        .trim()

// Offline sample data for developer builds. The shared module checks that it is never combined with a real API.
// Disabled builds do not compile the fixture code.
val apiFixtures =
    when (val value = configuredProperty(apiFixturesProperty)) {
        "", "false" -> false
        "true" -> true
        else -> error("$apiFixturesProperty must be true or false, not '$value'.")
    }

kotlin {
    android {
        namespace = "$appNamespace.core"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 24
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        withHostTest {
            // Logging reaches android.util.Log, whose host-test stubs otherwise throw "not mocked".
            isReturnDefaultValues = true
        }
    }

    iosArm64()
    iosSimulatorArm64()

    // The web app's logic, which its TypeScript UI reaches through the web module's exported facade.
    js {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
                // Chrome takes its time zone from here, so the tests of the browser's own zone behave the same on a
                // developer's machine and on a CI runner in UTC. Kolkata has no daylight saving time and is a
                // half-hour zone (UTC+5:30), which a whole-hour mistake would miss.
                environment("TZ", "Asia/Kolkata")
            }
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(if (apiFixtures) "src/apiFixturesEnabled/kotlin" else "src/apiFixturesDisabled/kotlin")
            if (apiFixtures) {
                kotlin.srcDir("src/apiFixtures/kotlin")
                dependencies { implementation(libs.ktor.client.mock) }
            }
        }
        // Tests always cover the fixtures, so they keep working while the app build leaves them out.
        if (!apiFixtures) commonTest { kotlin.srcDir("src/apiFixtures/kotlin") }
        // The test harness, which the shared module's tests use too.
        commonTest { kotlin.srcDir("src/testSupport/kotlin") }
        commonMain.dependencies {
            // View Model
            implementation(libs.androidx.lifecycle.viewmodel)
            // Ktor
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.serialization)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            // Datetime
            implementation(libs.kotlinx.datetime)
            // Serialization
            implementation(libs.kotlinx.serialization.json)
            // Coroutines
            implementation(libs.kotlinx.coroutines)
            // Logger
            implementation(libs.logging.napier)
            // Koin
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.unit.tests.kotlin)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            // Network
            implementation(libs.ktor.client.okhttp)
            implementation(libs.ktor.client.logging)
            // Sign-in: session storage
            implementation(libs.androidx.datastore)
        }
        getByName("androidHostTest") {
            dependencies {
                implementation(libs.unit.tests.junit)
            }
        }
        iosMain.dependencies {
            // Network
            implementation(libs.ktor.client.darwin)
            implementation(libs.ktor.client.logging)
        }
        // Browser code for the js target, in the default web source set.
        webMain.dependencies {
            // Network
            implementation(libs.ktor.client.js)
            // Browser APIs (window, storage, URL), which the shared module gets through Compose
            implementation(libs.kotlinx.browser)
        }
    }
}

tasks.named("detekt") {
    dependsOn("detektAndroidMain")
}

// The API contract tests (Android host tests) check the client and its fixtures against the published contract, and
// the contract against the newest earlier release's, which CHANGELOG.md and version.xcconfig name.
val apiContractFiles =
    mapOf(
        "apiContractFile" to "docs/openapi.json",
        "apiReleasedContractFile" to "docs/openapi-released.json",
        "apiAcceptedChangesFile" to "docs/openapi-accepted-changes.json",
        "releaseNotesFile" to "CHANGELOG.md",
        "releaseVersionFile" to "version.xcconfig",
    ).mapValues { (_, path) ->
        rootProject.layout.projectDirectory
            .file(path)
            .asFile
    }
// RouteSourcesTest compares the route table with the shared route vectors, the Android app links, and the documented
// links. AnalyticsDocumentTest compares the analytics events with their document.
val documentedSourceFiles =
    mapOf(
        "routeVectorsFile" to "webApp/src/edgeTest/route-vectors.json",
        "androidManifestFile" to "androidApp/src/main/AndroidManifest.xml",
        "developmentDocFile" to "docs/development.md",
        "analyticsDocFile" to "docs/analytics.md",
    ).mapValues { (_, path) ->
        rootProject.layout.projectDirectory
            .file(path)
            .asFile
    }
tasks.withType<Test>().configureEach {
    (apiContractFiles + documentedSourceFiles).forEach { (property, file) ->
        inputs.file(file).withPropertyName(property).withPathSensitivity(PathSensitivity.RELATIVE)
        systemProperty(property, file.absolutePath)
    }
}

// CI passes an iPhone simulator that exists on its runner; locally the Kotlin plugin's default device is used.
providers.gradleProperty("iosTestSimulator").orNull?.let { simulator ->
    tasks.withType<KotlinNativeSimulatorTest>().configureEach { device.set(simulator) }
}

tasks.named<Detekt>("detektAndroidMain") {
    setSource(files("src/commonMain/kotlin", "src/androidMain/kotlin"))
    config.setFrom(rootProject.files("config/detekt-type-resolution.yml"))
}
