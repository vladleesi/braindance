// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Generates androidApp's baseline profile on a connected device or emulator:
// ./gradlew :androidApp:generateReleaseBaselineProfile
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

android {
    namespace = "dev.vladleesi.braindanceapp.baselineprofile"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    targetProjectPath = ":androidApp"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.tests.ext.junit)
    implementation(libs.androidx.tests.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
    constraints {
        implementation(libs.wire.runtime) {
            because("benchmark 1.5.0 brings wire-runtime 6.4.0, affected by GHSA-9rm7-3qhh-h2mc (fixed in 6.4.5)")
        }
    }
}
