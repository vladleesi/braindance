// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension

// The Android Gradle Plugin and other build plugins bring library versions with published advisories into the build
// classpath. Constraints only raise versions that are present; the catalog's bundle explains each floor.
buildscript {
    dependencies {
        constraints {
            libs.bundles.tool.security.floors
                .get()
                .forEach { floor -> classpath(floor) }
        }
    }
}

plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.compose.compiler) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.buildkonfig) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room3) apply false
}

val detektTaskName = "detekt"

// The js target's own npm graph (its test tooling and Ktor's Node engine) resolves ws, Kotlin's WebSocket dependency.
// GHSA-96hv-2xvq-fx4p: it needs bounded fragment buffering.
// GHSA-37g9-w4hg-h9qr: ws 8.23.0 bounds the buffered automatic pong replies.
// Mocha, the js test runner, also pulls in serialize-javascript.
// GHSA-5c6j-r48x-rmvq: 7.0.3 stops RegExp flags and Date values from injecting code. Mocha 12 uses 7.x itself.
// Mocha 12 replaces the Kotlin plugin's 11.7.6 and brings diff 9 (GHSA-73rr-hh4g-fpgx).
// GHSA-3g3m-2fjr-6pw4 and GHSA-c6wh-w8c3-cv3g: Mocha's glob moves to 14.0.6 or later.
// GHSA-g3hv-75wg-m249 and GHSA-c859-jr93-m5j4: Mocha's and karma-webpack's minimatch move to 11.0.8 or later, which
// keeps the named export they call.
// Glob 7 stays for karma, karma-webpack and rimraf. Karma needs the glob 7 API, glob 7 has no patched release, and
// none of them passes the `ignore` option that GHSA-c6wh-w8c3-cv3g concerns.
plugins.withType<YarnPlugin> {
    extensions.configure<YarnRootExtension> {
        resolution("ws", libs.versions.ws.get())
        resolution(
            "serialize-javascript",
            libs.versions.serialize.javascript
                .get(),
        )
        resolution("mocha", libs.versions.mocha.get())
        resolution("**/mocha/glob", libs.versions.glob.get())
        listOf("mocha", "karma-webpack").forEach { tool ->
            resolution("**/$tool/minimatch", libs.versions.minimatch.get())
        }
    }
}

// Android lint, ktlint, Kotlin's Swift export, and KSP's annotation processors (Room's compiler, one `ksp...`
// configuration per compilation) resolve their own tool classpaths with the same kinds of libraries. None of these
// classpaths ships in an app.
val toolClasspaths = setOf("androidLintTool", "ktlint", "swiftExportClasspath")

fun isToolClasspath(name: String) = name in toolClasspaths || name.startsWith("ksp")

allprojects {
    configurations.matching { isToolClasspath(it.name) }.configureEach {
        libs.bundles.tool.security.floors.get().forEach { floor ->
            dependencyConstraints.add(project.dependencies.constraints.create(floor))
        }
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        extensions.configure<KotlinMultiplatformExtension> {
            targets.configureEach {
                compilations.configureEach {
                    if (name == KotlinCompilation.MAIN_COMPILATION_NAME) {
                        compileTaskProvider.configure {
                            compilerOptions.freeCompilerArgs.add("-Xwarning-level=DEPRECATION:error")
                        }
                    }
                }
            }
        }
    }
    pluginManager.withPlugin("io.gitlab.arturbosch.detekt") {
        dependencies.add("detektPlugins", libs.detekt.compose.rules)
        extensions.configure<DetektExtension> {
            config.setFrom(rootProject.files("config/detekt-config.yml"))
        }
        configureDetektTasks(tasks)
    }
}

tasks.named<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

// The core, persistence, and shared Android tasks supply the classpath needed for type resolution.
tasks.named(detektTaskName) {
    dependsOn(":core:detektAndroidMain", ":persistence:detektAndroidMain", ":shared:detektAndroidMain")
}

fun configureDetektTasks(tasks: NamedDomainObjectContainer<Task>) {
    tasks.withType<Detekt>().configureEach {
        config.setFrom(rootProject.files("config/detekt-config.yml"))
        parallel = true
        val reportFile = project.layout.buildDirectory.file("reports/detekt/$name.html")

        reports {
            xml.required.set(false)
            txt.required.set(false)
            sarif.required.set(false)

            html {
                required = true
                outputLocation = reportFile
            }
        }
    }
    tasks.withType<Detekt> {
        if (name == detektTaskName) setSource(files(project.projectDir))
        exclude("**/build/**")
        // Private, ignored notes and experiments. CI never has them.
        exclude("**/.local-docs/**")
        // Agents' Git worktrees: other checkouts of this repository, which CI never has.
        exclude("**/.claude/worktrees/**")
        val buildDir =
            project.layout.buildDirectory.asFile
                .get()
        exclude {
            val isInBuildDir = it.file.toPath().startsWith(buildDir.toPath())
            return@exclude isInBuildDir
        }
    }
}
