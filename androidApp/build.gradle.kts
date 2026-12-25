// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import com.android.build.api.dsl.AndroidSourceSet
import com.android.build.api.variant.ApplicationVariantBuilder
import com.android.build.api.variant.HostTestBuilder
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.StringReader
import java.net.URI
import java.util.Properties

val mobileVersionProperties =
    Properties().apply {
        rootProject.file("version.xcconfig").inputStream().use(::load)
    }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// A Gradle property (-P, ORG_GRADLE_PROJECT_*) wins over the ignored root local.properties.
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

// Signing for staging tester builds and the store release (docs/firebase.md). Without these values, as in
// validation, those APKs stay unsigned; a partial set fails instead of silently producing an unsigned APK. Only the
// master-only `android-release` environment holds the release key.
val stagingBuildType = "staging"
val releaseBuildType = "release"

fun signingProperties(prefix: String): Map<String, String> {
    val values =
        listOf("STORE_FILE", "STORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
            .associate { "${prefix}_$it" to configuredProperty("${prefix}_$it") }
    require(values.values.all(String::isNotEmpty) || values.values.all(String::isEmpty)) {
        "Set all of ${values.keys.joinToString()} or none of them."
    }
    return values.takeIf { it.values.all(String::isNotEmpty) }.orEmpty()
}

val stagingSigning = signingProperties("STAGING")
val releaseSigning = signingProperties("RELEASE")
val hasStagingSigning = stagingSigning.isNotEmpty()
val hasReleaseSigning = releaseSigning.isNotEmpty()

// Each environment's API, web app, and Google web client, from repository secrets and variables in CI or the
// maintainer's ignored local.properties. Only the store build type (`release`) gets production's; every other type
// (debug, staging, and the benchmark and non-minified types) gets staging's, so no development or tester APK contains
// a production address. Fixture builds use the offline sample API everywhere.
val apiFixtures = configuredProperty("API_FIXTURES") == "true"

// Must match API_FIXTURES_BASE_URL in core/src/apiFixtures. The reserved .invalid domain never resolves.
val fixturesApiUrl = "https://fixtures.invalid"
val productionEndpoints =
    listOf("BACKEND_BASE_URL", "WEB_APP_URL", "GOOGLE_WEB_CLIENT_ID").map(::configuredProperty)
val stagingEndpoints =
    listOf("STAGING_BACKEND_BASE_URL", "STAGING_WEB_APP_URL", "STAGING_GOOGLE_WEB_CLIENT_ID").map(::configuredProperty)

// Firebase reads androidApp/google-services.json, which stays out of Git. Builds without it, such as CI and
// contributor builds, skip its resources and the mapping upload, so the app starts with Firebase off.
val hasFirebaseConfig = file("google-services.json").isFile

googleServices {
    missingGoogleServicesStrategy = MissingGoogleServicesStrategy.IGNORE
}

android {
    namespace = "dev.vladleesi.braindanceapp"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "dev.vladleesi.braindanceapp"
        targetSdk = 37
        minSdk = 24
        versionCode = mobileVersionProperties.getProperty("CURRENT_PROJECT_VERSION").toInt()
        versionName = mobileVersionProperties.getProperty("MARKETING_VERSION")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["crashlyticsCollectionEnabled"] = "true"
        // The native libraries of Room's bundled SQLite, Compose, and DataStore for each ABI add to the app. Players'
        // phones are 64-bit or 32-bit ARM, and x86_64 covers emulators on PCs and CI. 32-bit x86 images are not kept.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    signingConfigs {
        mapOf(stagingBuildType to stagingSigning, releaseBuildType to releaseSigning)
            .filterValues(Map<String, String>::isNotEmpty)
            .forEach { (buildType, values) ->
                val prefix = buildType.uppercase()
                create(buildType) {
                    storeFile = rootProject.file(values.getValue("${prefix}_STORE_FILE"))
                    storePassword = values.getValue("${prefix}_STORE_PASSWORD")
                    keyAlias = values.getValue("${prefix}_KEY_ALIAS")
                    keyPassword = values.getValue("${prefix}_KEY_PASSWORD")
                }
            }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            versionNameSuffix = "-debug"
            // Development crashes stay out of the Crashlytics dashboard.
            manifestPlaceholders["crashlyticsCollectionEnabled"] = "false"
        }
        release {
            // R8 shrinks and optimizes the release build; the baseline profile precompiles startup and browsing code.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName(releaseBuildType) else null
        }
        // Tester builds sent through Firebase App Distribution: optimized like release, with their own application
        // ID so they install next to a store release signed with a different key.
        create(stagingBuildType) {
            initWith(getByName(releaseBuildType))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            signingConfig = if (hasStagingSigning) signingConfigs.getByName(stagingBuildType) else null
        }
        // Only builds that reach users upload R8 mappings, and only with the Firebase configuration. This also covers
        // the benchmark and non-minified types the baseline profile plugin adds, which would otherwise try to upload.
        configureEach {
            val uploadsMapping = hasFirebaseConfig && name in setOf(releaseBuildType, stagingBuildType)
            configure<CrashlyticsExtension> { mappingFileUploadEnabled = uploadsMapping }
            // Only the store release talks to production and opens production links. Debug, staging, and the
            // benchmark and non-minified types use the staging API and the staging web app's links.
            val production = name == releaseBuildType
            val (api, web, google) = if (production) productionEndpoints else stagingEndpoints
            val text = "String"
            buildConfigField(text, "API_BASE_URL", quoted(if (apiFixtures) fixturesApiUrl else api))
            buildConfigField(text, "WEB_APP_ORIGIN", quoted(web.trimEnd('/')))
            buildConfigField(text, "GOOGLE_WEB_CLIENT_ID", quoted(google))
            buildConfigField("boolean", "STAGING", (!production).toString())
            // App links open only this environment's web app; without one, the filter matches nothing.
            manifestPlaceholders["appLinkHost"] = URI(web.ifEmpty { "https://app-links.invalid" }).host
        }
    }
    sourceSets {
        useReleaseBaselineProfile(getByName(stagingBuildType))
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // kotlinx-datetime uses java.time, which Android only has from API 26. Without this, Android 7 crashes on the
        // first date the app formats.
        isCoreLibraryDesugaringEnabled = true
    }
}

// Each staging build sent to testers needs its own build number, or devices refuse the update. CI passes its run
// number: build N of the shared build number B becomes B * 1000 + N % 1000, which only grows within a version.
val stagingBuildNumber = providers.gradleProperty("STAGING_BUILD_NUMBER").orNull?.toIntOrNull()

androidComponents {
    beforeVariants { variant -> enableComposePreviewUnitTests(variant) }
    onVariants(selector().withBuildType(stagingBuildType)) { variant ->
        val number = stagingBuildNumber ?: return@onVariants
        val base = mobileVersionProperties.getProperty("CURRENT_PROJECT_VERSION").toInt()
        val versionCode = base * stagingBuildsPerVersion + number % stagingBuildsPerVersion
        variant.outputs.forEach { output -> output.versionCode.set(versionCode) }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xwarning-level=DEPRECATION:error")
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar.jdk.libs)
    implementation(project(":shared"))
    implementation(libs.sharekit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.material)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.koin.android)
    implementation(libs.kotlinx.coroutines)
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.appcheck.playintegrity)
    // Debug builds only: the debug provider must never ship.
    debugImplementation(libs.firebase.appcheck.debug)
    baselineProfile(project(":baselineprofile"))
    debugImplementation(libs.compose.ui.tooling)
    androidTestImplementation(libs.androidx.tests.ext.junit)
    androidTestImplementation(libs.androidx.tests.runner)
    androidTestImplementation(libs.androidx.tests.uiautomator)
}

// AGP 9.5 Compose previews package resources through every variant's unit-test component.
@Suppress("UnstableApiUsage")
fun enableComposePreviewUnitTests(variant: ApplicationVariantBuilder) {
    variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
}

// Staging installs the same startup and browsing profile as release. AGP's baselineProfiles source set is incubating.
@Suppress("UnstableApiUsage")
fun useReleaseBaselineProfile(sourceSet: AndroidSourceSet) {
    sourceSet.baselineProfiles.directories.add("src/release/generated/baselineProfiles")
}

private val stagingBuildsPerVersion = 1000

/** A Java string literal for a BuildConfig field; settings are URLs and IDs, which never need escaping. */
fun quoted(value: String): String {
    require(value.none { it == '"' || it == '\\' || it.isISOControl() }) { "Unexpected character in a build setting" }
    return "\"$value\""
}
