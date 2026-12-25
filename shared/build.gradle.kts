// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import com.codingfeline.buildkonfig.compiler.FieldSpec
import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import java.io.StringReader
import java.util.Properties

val appNamespace = "dev.vladleesi.braindanceapp"
val backendBaseUrlProperty = "BACKEND_BASE_URL"
val apiFixturesProperty = "API_FIXTURES"

// Must match API_FIXTURES_BASE_URL in core/src/apiFixtures. The reserved .invalid domain never resolves.
val apiFixturesBaseUrl = "https://fixtures.invalid"

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.buildkonfig)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val frontendVersionProperties =
    Properties().apply {
        rootProject.file("version.xcconfig").inputStream().use(::load)
    }

// A Gradle property (CI, -P) wins over the ignored root local.properties.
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

// Each environment's API, web app, and Google web client. All are deployment settings, never code: CI reads them from
// repository secrets and variables, the maintainer from the ignored local.properties.
// Keys of the per-environment settings below.
val apiKey = "api"
val webKey = "web"
val googleKey = "google"
val production =
    mapOf(
        apiKey to configuredProperty(backendBaseUrlProperty),
        webKey to configuredProperty("WEB_APP_URL"),
        googleKey to configuredProperty("GOOGLE_WEB_CLIENT_ID"),
    )
val staging =
    mapOf(
        apiKey to configuredProperty("STAGING_BACKEND_BASE_URL"),
        webKey to configuredProperty("STAGING_WEB_APP_URL"),
        googleKey to configuredProperty("STAGING_GOOGLE_WEB_CLIENT_ID"),
    )

// Only an Xcode Release build (the App Store app) of this module uses production. Every other build, including every
// Android build, gets staging: Android builds all their types in one invocation, so the store app's production values
// reach only its own `release` BuildConfig (see androidApp), never the shared library. The production web app is built
// by the webApp module, which does not use this one.
val xcodeConfiguration = providers.environmentVariable("CONFIGURATION").orNull.orEmpty()
val productionBuild = "Release" in xcodeConfiguration
val environment = if (productionBuild) production else staging

// Production values must be HTTPS. An API on this computer, over plain HTTP, is only for the staging slot of a
// development build.
val localApi = Regex("""^http://(localhost|127\.0\.0\.1)(:\d{1,5})?(/.*)?$""")
listOf(apiKey, webKey).forEach { key ->
    val value = production.getValue(key)
    require(value.isEmpty() || value.startsWith("https://")) { "The production ${key.uppercase()} URL must be HTTPS." }
}
require(!productionBuild || !localApi.matches(environment.getValue(apiKey))) {
    "A production build cannot use an API on this computer."
}

// The commit this build comes from, shown by staging builds next to the version. CI passes it; local builds read Git.
val sourceCommit: String =
    configuredProperty("SOURCE_COMMIT")
        .ifEmpty {
            providers
                .exec {
                    commandLine("git", "rev-parse", "HEAD")
                    isIgnoreExitValue = true
                }.standardOutput.asText
                .get()
                .trim()
        }.take(12)
        .takeIf { commit -> commit.all { it in '0'..'9' || it in 'a'..'f' } }
        .orEmpty()

// Offline sample data for developer builds. Off unless explicitly enabled, and never combined with a real API, so a
// build that talks to an API can never contain or serve fixtures. The core module compiles the fixture code only when
// it is enabled.
val apiFixtures =
    when (val value = configuredProperty(apiFixturesProperty)) {
        "", "false" -> false
        "true" -> true
        else -> error("$apiFixturesProperty must be true or false, not '$value'.")
    }
require(!apiFixtures || (production.getValue(apiKey).isEmpty() && staging.getValue(apiKey).isEmpty())) {
    "Set either $apiFixturesProperty=true or an API URL, not both."
}

kotlin {
    android {
        namespace = "$appNamespace.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 24
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
            // Logging reaches android.util.Log, whose host-test stubs otherwise throw "not mocked".
            isReturnDefaultValues = true
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach {
        it.binaries.framework {
            baseName = "shared"
        }
    }

    sourceSets {
        // The core module's test harness, which UI tests here use too.
        commonTest { kotlin.srcDir(rootProject.layout.projectDirectory.dir("core/src/testSupport/kotlin")) }
        commonMain.dependencies {
            // Data, sign-in, and view models without Compose
            api(project(":core"))
            // The Android and iOS apps' on-device library and its sync, which the web app never uses
            implementation(project(":persistence"))
            // Compose
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material)
            implementation(libs.compose.material3)
            implementation(libs.compose.material3.navigation.suite)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.compose.components.resources)
            // Navigation
            implementation(libs.compose.navigation3)
            implementation(libs.compose.navigation3.viewmodel)
            // View Model
            implementation(libs.compose.viewmodel)
            implementation(libs.compose.lifecycle)
            // Ktor's client types, which the image loader passes from core's image client to Coil
            implementation(libs.ktor.client.core)
            // Datetime
            implementation(libs.kotlinx.datetime)
            // Serialization
            implementation(libs.kotlinx.serialization.json)
            // Coroutines
            implementation(libs.kotlinx.coroutines)
            // Coil
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            // Sharing
            implementation(libs.sharekit)
            // Koin
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.unit.tests.kotlin)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        androidMain.dependencies {
            // Custom Tabs, which show the Web app's own pages, such as About, over the app
            implementation(libs.androidx.browser)
            // Sign-in: Google and passkeys through Credential Manager
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.play.services)
            implementation(libs.googleid)
            // SharedPreferences.edit { }, for the theme and the library view the apps keep
            implementation(libs.androidx.core.ktx)
        }
        getByName("androidHostTest") {
            dependencies {
                implementation(libs.unit.tests.junit)
            }
        }
        // Compose UI tests run natively on iOS; Android host tests would need Robolectric.
        iosTest.dependencies {
            implementation(libs.compose.ui.test)
        }
    }
}

dependencies {
    // The IDE preview renderer runs on Android; commonMain only needs the annotation dependency.
    add("androidRuntimeClasspath", libs.compose.ui.tooling)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "$appNamespace.resources"
    generateResClass = always
}

buildkonfig {
    packageName = appNamespace

    defaultConfigs {
        buildConfigField(
            FieldSpec.Type.STRING,
            "APP_VERSION",
            frontendVersionProperties.getProperty("MARKETING_VERSION"),
        )
        // This invocation's environment: production only for Xcode Release builds.
        buildConfigField(
            FieldSpec.Type.STRING,
            "API_BASE_URL",
            if (apiFixtures) apiFixturesBaseUrl else environment.getValue(apiKey),
        )
        buildConfigField(FieldSpec.Type.STRING, "WEB_APP_ORIGIN", environment.getValue(webKey).trimEnd('/'))
        buildConfigField(FieldSpec.Type.STRING, "GOOGLE_WEB_CLIENT_ID", environment.getValue(googleKey))
        buildConfigField(FieldSpec.Type.BOOLEAN, "STAGING", (!productionBuild).toString())
        buildConfigField(FieldSpec.Type.STRING, "SOURCE_COMMIT", sourceCommit)
    }
}

tasks.named("detekt") {
    dependsOn("detektAndroidMain")
}

// CI passes an iPhone simulator that exists on its runner; locally the Kotlin plugin's default device is used.
providers.gradleProperty("iosTestSimulator").orNull?.let { simulator ->
    tasks.withType<KotlinNativeSimulatorTest>().configureEach { device.set(simulator) }
}

// Stability reports for reviewing recomposition: ./gradlew :shared:compileKotlinIosSimulatorArm64
// -PcomposeCompilerReports=true writes them to shared/build/compose-compiler/.
if (providers.gradleProperty("composeCompilerReports").orNull == "true") {
    composeCompiler {
        reportsDestination.set(layout.buildDirectory.dir("compose-compiler/reports"))
        metricsDestination.set(layout.buildDirectory.dir("compose-compiler/metrics"))
    }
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
