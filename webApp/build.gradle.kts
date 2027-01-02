// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin.Companion.kotlinNodeJsEnvSpec
import java.io.StringReader
import java.net.URI
import java.security.MessageDigest
import java.time.Month
import java.time.format.TextStyle
import java.util.Base64
import java.util.Locale
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val frontendVersionProperties =
    Properties().apply {
        rootProject.file("version.xcconfig").inputStream().use(::load)
    }
version = frontendVersionProperties.getProperty("MARKETING_VERSION")

val webPageFile = "index.html"
val notFoundPageFile = "404.html"
val robotsFile = "robots.txt"
val headersFile = "_headers"
val edgeWorkerFile = "_worker.js"
val basePathPlaceholder = "webBasePath"
val productionLibraryTask = "jsBrowserProductionLibraryDistribution"

// Where vite.config.ts and .storybook/main.ts find the Kotlin library they bundle.
val libraryVariable = "BRAINDANCE_LIBRARY"

fun webProperty(name: String): String =
    providers
        .gradleProperty(name)
        .orElse(
            providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map {
                Properties().apply { load(StringReader(it)) }.getProperty(name).orEmpty()
            },
        ).orNull
        .orEmpty()
        .trim()

// The web app is built once per environment, and only `WEB_ENVIRONMENT=production` (set by CI for master) makes the
// production web app. Every other build, including local development, is the staging web app: it talks to the staging
// API, is served at the staging host, and asks every crawler not to index it. A misspelled value fails the build
// instead of making a staging app by accident.
val webEnvironment = webProperty("WEB_ENVIRONMENT")
require(webEnvironment in setOf("", "staging", "production")) {
    "WEB_ENVIRONMENT must be production or staging, not '$webEnvironment'."
}
val webStaging = webEnvironment != "production"

// The page's content security policy may connect only to this environment's backend; staging never falls back to
// production. Deployment settings, never code: CI secrets and variables, or the maintainer's local.properties.
val backendBaseUrl: String = webProperty(if (webStaging) "STAGING_BACKEND_BASE_URL" else "BACKEND_BASE_URL")
// Where the site is served: `/` at the root of a domain (the default), or a sub-path such as `/braindance/`.
val webBasePath: String =
    providers
        .gradleProperty("WEB_BASE_PATH")
        .orNull
        ?.takeIf(String::isNotBlank)
        ?.let { path -> "/" + path.trim('/') + "/" }
        ?.replace("//", "/")
        ?: "/"
// The public address of the site, for canonical links, link previews, and the sitemap: this environment's web app
// (WEB_APP_URL or STAGING_WEB_APP_URL), or WEB_PUBLIC_URL for an independent host. Builds without one, such as a
// contributor's, use a local placeholder.
val webPublicOrigin: String =
    (
        webProperty("WEB_PUBLIC_URL")
            .ifEmpty { webProperty(if (webStaging) "STAGING_WEB_APP_URL" else "WEB_APP_URL") }
            .ifEmpty { "https://localhost" }
    ).let { url ->
        val uri = URI(url)
        require(uri.scheme == "https" && !uri.host.isNullOrEmpty()) { "The web app URL must be an HTTPS URL" }
        "https://${uri.host}${if (uri.port == -1) "" else ":${uri.port}"}"
    }
val webSiteUrl: String = webPublicOrigin + webBasePath.removeSuffix("/")

// HTTPS, or plain HTTP to this computer for an API run locally, as BackendClient accepts: such traffic never leaves it.
val backendOrigin: String =
    backendBaseUrl.takeIf(String::isNotBlank)?.let { url ->
        val uri = URI(url.trim())
        val localHttp = uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1")
        require((uri.scheme == "https" || localHttp) && !uri.host.isNullOrEmpty()) {
            "BACKEND_BASE_URL must be an HTTPS URL, or HTTP on localhost for an API run locally"
        }
        "${uri.scheme}://${uri.host}${if (uri.port == -1) "" else ":${uri.port}"}"
    } ?: ""

// The edge worker's JavaScript uses ${...} itself, so its two placeholders are plain tokens.
// The worker reads only an HTTPS API.
val edgeWorkerBackend: String =
    backendBaseUrl
        .trim()
        .removeSuffix("/")
        .takeIf { it.startsWith("https://") }
        .orEmpty()
val edgeWorkerValues: Map<String, String> =
    mapOf("__BACKEND_BASE_URL__" to edgeWorkerBackend, "__PUBLIC_ORIGIN__" to webPublicOrigin)

/**
 * A fixed page of the Web app: its address, file, the module of the page code it opens (its key in Vite's manifest),
 * and what search engines and link previews show for it.
 */
data class WebPage(
    val path: String,
    val file: String,
    val pageModule: String,
    val title: String,
    val description: String,
    val indexed: Boolean,
)

// Popular, Most anticipated, Popular of all time, and Giveaways are one page module with four lists.
val webListPageModule = "src/app/pages/ListPage.tsx"

// The library and its parts, and a list by its ID, are one page module with several addresses.
val webLibraryPageModule = "src/app/pages/LibraryPage.tsx"

// Settings and each of its parts are one page module, which also opens the earlier Profile and Account addresses.
val webSettingsPageModule = "src/app/pages/SettingsPage.tsx"

// The changelog and each release's page are one page module.
val webChangelogPageModule = "src/app/pages/ChangelogPage.tsx"

// The releases in CHANGELOG.md, newest first, for the changelog's page of each one: its version, its date, and the
// title and lead a big release opens with ("**Title.** Lead"). Unreleased notes have no page.
data class ChangelogRelease(
    val version: String,
    val date: String,
    val title: String?,
    val lead: String?,
)

// A dated heading, then a big release's bold title and the lead after it, up to the blank line.
val changelogReleaseHeading =
    Regex(
        """^## (\d+\.\d+\.\d+) — (\d{4})-(\d{2})-(\d{2})\n\n(?:\*\*(.+?)\.\*\* ((?:.+\n)+))?""",
        RegexOption.MULTILINE,
    )

val changelogReleases: List<ChangelogRelease> =
    changelogReleaseHeading
        .findAll(providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG.md")).asText.get())
        .map { match ->
            val (version, year, month, day, title, lead) = match.destructured
            val monthName = Month.of(month.toInt()).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            ChangelogRelease(
                version = version,
                date = "$monthName ${day.toInt()}, $year",
                title = title.ifEmpty { null },
                lead = lead.trim().replace('\n', ' ').ifEmpty { null },
            )
        }.toList()
        .also { releases -> require(releases.isNotEmpty()) { "CHANGELOG.md names no dated release" } }

// Every fixed address the app opens (see fixedPaths in AppPage.kt). Pages with real public content are indexed
// and listed in the sitemap; placeholders for planned features and personal pages are not. Game and giveaway pages
// are written at the edge by _worker.js.
val webPages =
    listOf(
        WebPage(
            path = "/",
            file = webPageFile,
            pageModule = "src/app/pages/HomePage.tsx",
            title = "Braindance: find what to play next",
            description =
                "Discover popular and upcoming games, explore similar titles, and find free game giveaways in one " +
                    "place. Free, with no account needed.",
            indexed = true,
        ),
        WebPage(
            path = "/popular",
            file = "popular.html",
            pageModule = webListPageModule,
            title = "Popular games right now | Braindance",
            description =
                "The games players are paying attention to right now, with new releases, full launches, and games " +
                    "that just arrived on a new platform.",
            indexed = true,
        ),
        WebPage(
            path = "/anticipated",
            file = "anticipated.html",
            pageModule = webListPageModule,
            title = "Most anticipated upcoming games | Braindance",
            description = "Upcoming games ranked by how many players are looking forward to them.",
            indexed = true,
        ),
        WebPage(
            path = "/all-time",
            file = "all-time.html",
            pageModule = webListPageModule,
            title = "Popular games of all time | Braindance",
            description =
                "The games with the most player and critic scores, up to 100.",
            indexed = true,
        ),
        WebPage(
            path = "/events",
            file = "events.html",
            pageModule = "src/app/pages/EventsPage.tsx",
            title = "Gaming events | Braindance",
            description = "Browse gaming showcases, find their streams, and explore the games they featured.",
            indexed = true,
        ),
        WebPage(
            path = "/giveaways",
            file = "giveaways.html",
            pageModule = webListPageModule,
            title = "Free game giveaways | Braindance",
            description =
                "Current free games, DLC, and early access giveaways, with when each one ends and how to claim it.",
            indexed = true,
        ),
        WebPage(
            path = "/discover",
            file = "discover.html",
            pageModule = "src/app/pages/DiscoverPage.tsx",
            title = "Discover games | Braindance",
            description = "Search games by title and find what to play next.",
            indexed = false,
        ),
        WebPage(
            path = "/releases",
            file = "releases.html",
            pageModule = "src/app/pages/ReleasesPage.tsx",
            title = "Release calendar | Braindance",
            description = "A calendar of upcoming game releases is coming to Braindance.",
            indexed = false,
        ),
        WebPage(
            path = "/news",
            file = "news.html",
            pageModule = "src/app/pages/NewsPage.tsx",
            title = "Game news | Braindance",
            description = "A game news feed is coming to Braindance.",
            indexed = false,
        ),
        WebPage(
            path = "/library",
            file = "library.html",
            pageModule = webLibraryPageModule,
            title = "Your library | Braindance",
            description = "Track the games you are playing, have finished, and plan to play.",
            indexed = false,
        ),
        WebPage(
            path = "/library/import",
            file = "library/import.html",
            pageModule = "src/app/pages/ImportPage.tsx",
            title = "Import games | Braindance",
            description = "Add the games you already have to your library.",
            indexed = false,
        ),
        WebPage(
            path = "/library/playing",
            file = "library/playing.html",
            pageModule = webLibraryPageModule,
            title = "Playing | Your library | Braindance",
            description = "The games you are playing now.",
            indexed = false,
        ),
        WebPage(
            path = "/library/completed",
            file = "library/completed.html",
            pageModule = webLibraryPageModule,
            title = "Completed | Your library | Braindance",
            description = "The games you have finished.",
            indexed = false,
        ),
        WebPage(
            path = "/library/backlog",
            file = "library/backlog.html",
            pageModule = webLibraryPageModule,
            title = "Backlog | Your library | Braindance",
            description = "The games you own and have not started.",
            indexed = false,
        ),
        WebPage(
            path = "/library/paused",
            file = "library/paused.html",
            pageModule = webLibraryPageModule,
            title = "Paused | Your library | Braindance",
            description = "The games you put on hold for now.",
            indexed = false,
        ),
        WebPage(
            path = "/library/dropped",
            file = "library/dropped.html",
            pageModule = webLibraryPageModule,
            title = "Dropped | Your library | Braindance",
            description = "The games you are not going back to.",
            indexed = false,
        ),
        WebPage(
            path = "/library/wishlist",
            file = "library/wishlist.html",
            pageModule = webLibraryPageModule,
            title = "Wishlist | Your library | Braindance",
            description = "The games you want to play later.",
            indexed = false,
        ),
        WebPage(
            path = "/library/lists",
            file = "library/lists.html",
            pageModule = webLibraryPageModule,
            title = "Your lists | Your library | Braindance",
            description = "Your own lists of games.",
            indexed = false,
        ),
        WebPage(
            path = "/settings",
            file = "settings.html",
            pageModule = webSettingsPageModule,
            title = "Settings | Braindance",
            description = "Your Braindance profile, sign-in and security, and appearance.",
            indexed = false,
        ),
        WebPage(
            path = "/settings/profile",
            file = "settings/profile.html",
            pageModule = webSettingsPageModule,
            title = "Public profile | Settings | Braindance",
            description = "What other people see when they open your Braindance profile.",
            indexed = false,
        ),
        WebPage(
            path = "/settings/security",
            file = "settings/security.html",
            pageModule = webSettingsPageModule,
            title = "Sign-in and security | Settings | Braindance",
            description = "Your Braindance sign-in methods, two-step verification, and devices.",
            indexed = false,
        ),
        WebPage(
            path = "/settings/appearance",
            file = "settings/appearance.html",
            pageModule = webSettingsPageModule,
            title = "Appearance | Settings | Braindance",
            description = "Choose the Braindance theme.",
            indexed = false,
        ),
        // The earlier Profile and Account addresses. The app opens the page that replaced each and rewrites the
        // address, so links, bookmarks, installed apps, and a connect started before the change keep working.
        // Deprecated since 0.40.0, and removed with the other places the comment on legacyPaths in AppPage.kt lists.
        WebPage(
            path = "/profile",
            file = "profile.html",
            pageModule = webSettingsPageModule,
            title = "Profile | Braindance",
            description = "Your Braindance profile, community links, and app information.",
            indexed = false,
        ),
        WebPage(
            path = "/sign-in",
            file = "sign-in.html",
            pageModule = "src/app/pages/SignInPage.tsx",
            title = "Sign in | Braindance",
            description = "Sign in to keep your Braindance library and ratings on every device.",
            indexed = false,
        ),
        WebPage(
            path = "/account",
            file = "account.html",
            pageModule = webSettingsPageModule,
            title = "Account | Braindance",
            description = "Your Braindance sign-in methods, security settings, and devices.",
            indexed = false,
        ),
        WebPage(
            path = "/about",
            file = "about.html",
            pageModule = "src/app/pages/AboutPage.tsx",
            title = "About Braindance",
            description =
                "What Braindance is, who makes it, where its community meets, and answers to common questions.",
            indexed = true,
        ),
        WebPage(
            path = "/roadmap",
            file = "roadmap.html",
            pageModule = "src/app/pages/RoadmapPage.tsx",
            title = "Roadmap | Braindance",
            description = "What Braindance does today, what comes next, and the road to version 1.0.",
            indexed = true,
        ),
        WebPage(
            path = "/links",
            file = "links.html",
            pageModule = "src/app/pages/LinksPage.tsx",
            title = "Links | Braindance",
            description =
                "Every place Braindance posts: YouTube, Discord, Reddit, X, Bluesky, Threads, GitHub, and email.",
            indexed = true,
        ),
        WebPage(
            path = "/changelog",
            file = "changelog.html",
            pageModule = webChangelogPageModule,
            title = "Changelog | Braindance",
            description = "Every release of Braindance on Android, iOS, and the web, newest first.",
            indexed = true,
        ),
    ) +
        // One page for each release. They are left out of search results, where the changelog itself stands for them.
        changelogReleases.map { release ->
            WebPage(
                path = "/changelog/${release.version}",
                file = "changelog/${release.version}.html",
                pageModule = webChangelogPageModule,
                title =
                    listOfNotNull("Braindance ${release.version}", release.title).joinToString(": ") +
                        " | Changelog | Braindance",
                description =
                    release.lead ?: "What changed in Braindance ${release.version}, released ${release.date}.",
                indexed = false,
            )
        }

fun canonicalUrl(
    page: WebPage,
    siteUrl: String,
): String = if (page.path == "/") "$siteUrl/" else siteUrl + page.path

/** The head tags for [page]; the same set _worker.js writes for game and giveaway pages. */
fun pageMeta(
    page: WebPage,
    siteUrl: String,
): String {
    val image = "$siteUrl/og-image.png"
    val socialTitle = page.title.removeSuffix(" | Braindance")
    val tags =
        buildList {
            add("<title>${escapeHtml(page.title)}</title>")
            add("""<meta name="description" content="${escapeHtml(page.description)}">""")
            if (!page.indexed) add("""<meta name="robots" content="noindex">""")
            if (page.path.isNotEmpty()) {
                add("""<link rel="canonical" href="${escapeHtml(canonicalUrl(page, siteUrl))}">""")
            }
            add("""<meta property="og:site_name" content="Braindance">""")
            add("""<meta property="og:type" content="website">""")
            add("""<meta property="og:title" content="${escapeHtml(socialTitle)}">""")
            add("""<meta property="og:description" content="${escapeHtml(page.description)}">""")
            if (page.path.isNotEmpty()) {
                add("""<meta property="og:url" content="${escapeHtml(canonicalUrl(page, siteUrl))}">""")
            }
            add("""<meta property="og:image" content="${escapeHtml(image)}">""")
            add("""<meta property="og:image:alt" content="Braindance: Find what to play next">""")
            add("""<meta name="twitter:card" content="summary_large_image">""")
        }
    return tags.joinToString("\n") { tag -> "    $tag" }
}

fun escapeHtml(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

// Rendered while configuring, so the distribution task only splices strings into the page.
val webPageMetaBlocks: Map<String, String> = webPages.associate { page -> page.file to pageMeta(page, webSiteUrl) }
val webPageModules: Map<String, String> = webPages.associate { page -> page.file to page.pageModule }

// The privacy policy and the terms are static files in src/jsMain/resources, not app pages. Their canonical links name
// the production domain in every build, so the sitemap lists them only for a site served there. The services list is
// never listed: it asks not to be indexed.
val legalOrigin = "https://braindancegg.com"
val legalSitemapAddresses: List<String> =
    if (webPublicOrigin == legalOrigin && webBasePath == "/") {
        listOf("$legalOrigin/privacy/", "$legalOrigin/terms/")
    } else {
        emptyList()
    }
val webSitemap: String =
    (webPages.filter(WebPage::indexed).map { page -> canonicalUrl(page, webSiteUrl) } + legalSitemapAddresses)
        .joinToString(
            separator = "\n",
            prefix =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                    "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n",
            postfix = "\n</urlset>\n",
        ) { address -> "  <url><loc>${escapeHtml(address)}</loc></url>" }

kotlin {
    // The library the TypeScript web app imports: the exported facade over the core module, with its typings.
    js {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
                // As in the core module: one zone for every machine, so the tests of the browser's own day are sharp
                // on a CI runner in UTC too.
                environment("TZ", "Asia/Kolkata")
            }
        }
        binaries.library()
        useEsModules()
        generateTypeScriptDefinitions()
        outputModuleName.set("braindance")
        compilerOptions {
            target.set("es2015")
        }
        // A declaration the facade cannot export with typings is a warning, and the facade allows none.
        compilations.named(KotlinCompilation.MAIN_COMPILATION_NAME) {
            compileTaskProvider.configure { compilerOptions.allWarningsAsErrors.set(true) }
        }
    }

    sourceSets {
        // The facade's whole purpose is the JavaScript export, which Kotlin still marks experimental.
        jsMain { languageSettings.optIn("kotlin.js.ExperimentalJsExport") }
        jsTest { languageSettings.optIn("kotlin.js.ExperimentalJsExport") }
        // src/jsMain/resources holds the site's static files, which webStatic prepares for Vite. They are not part
        // of the Kotlin library.
        jsMain { resources.setSrcDirs(emptyList<String>()) }
        jsMain.dependencies {
            implementation(project(":core"))
            implementation(libs.kotlinx.coroutines)
            implementation(libs.koin.core)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.browser)
            implementation(libs.sharekit)
        }
        jsTest.dependencies {
            implementation(libs.unit.tests.kotlin)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

// The typings the web app is written against name no session secret and no Kotlin-internal type, so no such value
// can be part of the facade. The standard library always declares its own KtList interface in them, which is checked
// to be exactly that and set aside; any other mention of it fails like the rest.
val checkWebTypings =
    tasks.register("checkWebTypings") {
        val typings = layout.buildDirectory.file("dist/js/productionLibrary/braindance.d.mts")
        dependsOn(productionLibraryTask)
        inputs.file(typings)
        doLast {
            val text = typings.get().asFile.readText()
            val stdlibList =
                Regex(
                    """export declare interface KtList<out E> /\* extends Collection<E> \*/ \{\n.*?\n}\n""" +
                        """export declare namespace KtList \{\n.*?\n}\n""",
                    RegexOption.DOT_MATCHES_ALL,
                )
            val blocks = stdlibList.findAll(text).toList()
            check(blocks.size <= 1 && blocks.all { "\"kotlin.collections.KtList\"" in it.value }) {
                "Unexpected KtList declaration in the web typings"
            }
            val forbidden = Regex("token|password|secret|nonce|mfa[A-Z]|Flow|Job|Deferred|KtList|KtMap|ktor|kotlinx")
            val found =
                stdlibList
                    .replace(text, "")
                    .lines()
                    .filter(forbidden::containsMatchIn)
            check(found.isEmpty()) { "The web typings expose names they must not:\n" + found.joinToString("\n") }
        }
    }

// The command that runs the facade's tests also checks its typings.
tasks.named("jsBrowserTest") { dependsOn(checkWebTypings) }
tasks.named("check") { dependsOn(checkWebTypings) }

/**
 * The store app's release signing certificate. It is public; the key itself stays with the maintainer and the
 * master-only `android-release` environment.
 */
val defaultReleaseCertificate =
    "17:B2:F8:DC:C7:63:7E:27:EE:E2:AC:66:BD:29:A4:81:AE:13:00:1B:01:55:D2:EE:54:48:F0:BF:20:45:54:E3"

/** The staging app's signing certificate, as published in the staging web app's association before. */
val defaultStagingCertificate =
    "F7:D8:99:24:9F:39:E9:BC:D2:FF:BD:5B:80:4B:D7:BB:60:DA:A1:C7:B0:FC:48:A6:87:D8:41:87:3A:4F:73:A6"

/** Digital Asset Links for one app: verified app links and, on the passkey domain, shared sign-in credentials. */
fun assetLinks(
    packageName: String,
    certificate: String,
    passkeys: Boolean,
): String {
    require(Regex("^([0-9A-F]{2}:){31}[0-9A-F]{2}$").matches(certificate)) { "Invalid SHA-256 certificate fingerprint" }
    val relations =
        listOfNotNull(
            "\"delegate_permission/common.handle_all_urls\"",
            "\"delegate_permission/common.get_login_creds\""
                .takeIf {
                    passkeys
                },
        )
    return """
        |[
        |  {
        |    "relation": [${relations.joinToString(", ")}],
        |    "target": {
        |      "namespace": "android_app",
        |      "package_name": "$packageName",
        |      "sha256_cert_fingerprints": ["$certificate"]
        |    }
        |  }
        |]
        |
        """.trimMargin()
}

// ---------------------------------------------------------------------------------------------------------------------
// The React web app (index.html, src/app). Gradle stays the one entry point: it installs the npm packages with the Node
// the Kotlin plugin downloads, builds the Kotlin facade library, and runs TypeScript, Biome, Vitest, and Vite with this
// environment's settings. The distribution is build/dist/web.

// The site's static files: response headers, edge worker and its routes, the standalone 404 page, and icons.
val webStaticDir = "src/jsMain/resources"
val webOutput = layout.buildDirectory.dir("dist/web")

// Offline sample data, as in the core module and the shared module's check: never together with an API URL.
val webApiFixtures =
    when (val value = webProperty("API_FIXTURES")) {
        "", "false" -> false
        "true" -> true
        else -> error("API_FIXTURES must be true or false, not '$value'.")
    }
val webApiUrls = listOf("BACKEND_BASE_URL", "STAGING_BACKEND_BASE_URL").map(::webProperty)
require(!webApiFixtures || webApiUrls.all(String::isEmpty)) { "Set either API_FIXTURES=true or an API URL, not both." }
require(webStaging || backendBaseUrl.isEmpty() || backendBaseUrl.startsWith("https://")) {
    "The production web app's API must be an HTTPS URL."
}

// Must match API_FIXTURES_BASE_URL in core/src/apiFixtures: the reserved .invalid domain never resolves.
val webFixturesBaseUrl = "https://fixtures.invalid"
val webAppApiBaseUrl: String = if (webApiFixtures) webFixturesBaseUrl else backendBaseUrl.trim().removeSuffix("/")
val webAppOriginProperty = if (webStaging) "STAGING_WEB_APP_URL" else "WEB_APP_URL"
val webAppOrigin: String = webProperty(webAppOriginProperty).removeSuffix("/")
// The page checks the origin again when it starts (validate in Braindance.kt). An origin it would refuse fails the web
// tasks that pass it to the page (viteBuild and webDev) instead, so no deployed page stops at start. Android and iOS
// builds, which configure this project too, are not stopped by it.
val webAppOriginProblem: String? =
    "$webAppOriginProperty must be empty or an HTTPS origin without a path, such as https://app.example.com."
        .takeUnless {
            webAppOrigin.isEmpty() || Regex("""^https://[A-Za-z0-9.-]+(:\d{1,5})?$""").matches(webAppOrigin)
        }
// Visit counting and error reports are off in every build that has no value for them, so a contributor's build, a
// pull request's and the one without the repository variables behave as before. Both values are public by design:
// they sit in the page's source. The production build reads the production measurement ID and every other build the
// staging one, so a staging page never counts into the production property.
val webMeasurementIdProperty = if (webStaging) "STAGING_GA_MEASUREMENT_ID" else "GA_MEASUREMENT_ID"
val webMeasurementIdPattern = Regex("""^G-[A-Z0-9]{4,20}$""")
val webSentryDsnPattern = Regex("""^https://[0-9a-f]{32}@(o\d+\.ingest\.de\.sentry\.io)/\d+$""")
val webMeasurementIdValue: String = webProperty(webMeasurementIdProperty)
val webSentryDsnValue: String = webProperty("SENTRY_WEB_DSN")
// The page-facing values, empty for a malformed one so that it reaches neither the page nor the policy. Android and
// iOS builds also configure this project, so the problem fails only viteBuild and webDev, as webAppOriginProblem does.
// The message names the property and never its value.
val webMeasurementId: String = webMeasurementIdValue.takeIf { webMeasurementIdPattern.matches(it) }.orEmpty()
val webSentryDsn: String = webSentryDsnValue.takeIf { webSentryDsnPattern.matches(it) }.orEmpty()
val webSentryOrigin: String =
    webSentryDsnPattern
        .matchEntire(webSentryDsn)
        ?.groupValues
        ?.get(1)
        ?.let { host -> "https://$host" }
        .orEmpty()
val webMeasurementIdProblem: String? =
    "$webMeasurementIdProperty must be empty or a Google Analytics measurement ID such as G-ABC1234567."
        .takeUnless { webMeasurementIdValue.isEmpty() || webMeasurementId.isNotEmpty() }
val webSentryDsnProblem: String? =
    (
        "SENTRY_WEB_DSN must be empty or a Sentry DSN of the EU region, such as " +
            "https://<key>@o<number>.ingest.de.sentry.io/<number>."
    ).takeUnless { webSentryDsnValue.isEmpty() || webSentryDsn.isNotEmpty() }
val webReportingProblem: String? =
    listOfNotNull(webMeasurementIdProblem, webSentryDsnProblem).joinToString(" ").ifEmpty { null }
// The commit this build comes from, shown by staging builds next to the version, as the shared module takes it: CI
// passes it, local builds read Git, and anything but 12 hexadecimal characters is left out.
val webSourceCommit: String =
    webProperty("SOURCE_COMMIT")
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

/** The hash a browser checks an inline script against: SHA-256 of its text with every line break read as LF. */
fun inlineScriptHash(text: String): String {
    val normalized = text.replace(Regex("\r\n?"), "\n")
    return Base64.getEncoder().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8)),
    )
}

// The page's one inline script, which applies the stored theme before the first paint, is the only inline code the
// policy allows, and only by this hash. A missing or second script fails viteBuild and webDev (the build never fails
// while configuring, since Android and iOS builds configure this project too).
val webInlineScripts: List<String> =
    Regex("<script>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
        .findAll(providers.fileContents(layout.projectDirectory.file(webPageFile)).asText.get())
        .map { it.groupValues[1] }
        .toList()
val webThemeScriptProblem: String? =
    "$webPageFile needs exactly one inline script without attributes, the theme script, not ${webInlineScripts.size}."
        .takeUnless { webInlineScripts.size == 1 }
val webThemeScriptHash: String = webInlineScripts.singleOrNull()?.let(::inlineScriptHash).orEmpty()

// Scripts and styles only from this site's files, except the inline theme script by its hash. Requests only to this
// environment's API, and images from the API's image proxy, IGDB, and YouTube's thumbnails. Fixture builds draw their
// sample images as data: URLs and are never deployed. The YouTube frame loads only after the user presses play.
val webContentSecurityPolicy: String =
    listOf(
        "default-src 'self'",
        // Google's script only by its path: the host's other file, gtm.js, runs any public Tag Manager container.
        listOfNotNull(
            "script-src 'self' 'sha256-$webThemeScriptHash'",
            "https://www.googletagmanager.com/gtag/js".takeIf { webMeasurementId.isNotEmpty() },
        ).joinToString(" "),
        "style-src 'self'",
        listOfNotNull(
            "img-src 'self'",
            "data:".takeIf { webApiFixtures },
            backendOrigin.ifEmpty { null },
            "https://images.igdb.com",
            "https://i.ytimg.com",
        ).joinToString(" "),
        // The API stays the first source after 'self': verify_web_deploy.py and the journeys name the other hosts.
        listOfNotNull(
            "connect-src 'self'",
            backendOrigin.ifEmpty { null },
            "https://www.google-analytics.com".takeIf { webMeasurementId.isNotEmpty() },
            "https://region1.google-analytics.com".takeIf { webMeasurementId.isNotEmpty() },
            webSentryOrigin.ifEmpty { null },
        ).joinToString(" "),
        "frame-src https://www.youtube-nocookie.com",
        "font-src 'self'",
        "object-src 'none'",
        "base-uri 'self'",
        "form-action 'none'",
    ).joinToString("; ")

// What the app reads as import.meta.env, and where Vite finds its inputs.
val viteEnvironment: Map<String, String> =
    mapOf(
        "BRAINDANCE_PUBLIC_DIR" to "build/web/static",
        "BRAINDANCE_BASE" to webBasePath,
        "VITE_API_BASE_URL" to webAppApiBaseUrl,
        "VITE_WEB_ORIGIN" to webAppOrigin,
        "VITE_STAGING" to webStaging.toString(),
        "VITE_APP_VERSION" to version.toString(),
        "VITE_SOURCE_COMMIT" to webSourceCommit,
        "VITE_CSP" to webContentSecurityPolicy,
        "VITE_GA_MEASUREMENT_ID" to webMeasurementId,
        "VITE_SENTRY_DSN" to webSentryDsn,
        // Whether the build bundles the sample images of API fixtures (see vite.config.ts).
        "BRAINDANCE_API_FIXTURES" to webApiFixtures.toString(),
    )

val nodeExecutable: Provider<String> = kotlinNodeJsEnvSpec.executable
// The executable sits in bin/ on macOS and Linux, beside npm's lib/node_modules, and at the top on Windows.
val nodeWindows = System.getProperty("os.name").startsWith("Windows")
val nodeBinDir: Provider<File> = nodeExecutable.map { File(it).parentFile }
val nodePath: Provider<String> =
    nodeBinDir
        .map { it.absolutePath }
        .zip(providers.environmentVariable("PATH").orElse("")) { bin, path -> bin + File.pathSeparator + path }
val npmCli: Provider<String> =
    nodeBinDir.map { bin ->
        val modules = if (nodeWindows) bin.resolve("node_modules") else bin.resolveSibling("lib/node_modules")
        modules.resolve("npm/bin/npm-cli.js").absolutePath
    }

/** A task that runs [script] with the Kotlin plugin's Node in this directory, so CI and every machine use one Node. */
fun registerNodeTask(
    name: String,
    description: String,
    script: Provider<String>,
    vararg arguments: String,
): TaskProvider<Exec> =
    tasks.register<Exec>(name) {
        group = "web"
        this.description = description
        dependsOn("kotlinNodeJsSetup")
        workingDir = projectDir
        executable(nodeExecutable.get())
        args(script.get(), *arguments)
        environment("PATH", nodePath.get())
    }

val npmCi =
    registerNodeTask(
        "npmCi",
        "Installs the npm packages exactly as package-lock.json lists them, without running install scripts.",
        npmCli,
        "ci",
        "--ignore-scripts",
        "--no-audit",
        "--no-fund",
    ).apply {
        configure {
            inputs.files("package.json", "package-lock.json", ".npmrc")
            outputs.file("node_modules/.package-lock.json")
        }
    }

val webTypecheck =
    registerNodeTask(
        "webTypecheck",
        "Type-checks the web app against the facade's generated typings.",
        provider { "node_modules/typescript/bin/tsc" },
        "--noEmit",
        "-p",
        "tsconfig.json",
    ).apply { configure { dependsOn(npmCi, productionLibraryTask) } }

// Storybook's stories and configuration, with the app's rules. Only library declaration files are skipped: those of
// Storybook 11.0.4 do not compile under exactOptionalPropertyTypes, and the app's own check keeps checking all of them.
val webTypecheckStorybook =
    registerNodeTask(
        "webTypecheckStorybook",
        "Type-checks Storybook's stories and configuration.",
        provider { "node_modules/typescript/bin/tsc" },
        "--noEmit",
        "-p",
        "tsconfig.storybook.json",
    ).apply { configure { dependsOn(npmCi, productionLibraryTask) } }

val webLint =
    registerNodeTask(
        "webLint",
        "Checks the web app's formatting and lint rules with Biome.",
        provider { "node_modules/@biomejs/biome/bin/biome" },
        "ci",
        "--error-on-warnings",
    ).apply { configure { dependsOn(npmCi) } }

val webTest =
    registerNodeTask(
        "webTest",
        "Runs the web app's tests with Vitest.",
        provider { "node_modules/vitest/vitest.mjs" },
        "run",
    ).apply { configure { dependsOn(npmCi, productionLibraryTask) } }

// The static files with this environment's settings. Vite copies them into the distribution and serves them in
// development.
val webStatic =
    tasks.register<Sync>("webStatic") {
        group = "web"
        description = "Prepares the web app's static files for this environment."
        val basePath = webBasePath
        val siteUrl = webSiteUrl
        val workerValues = edgeWorkerValues
        val robots = robotsFile
        val headers = headersFile
        val notFoundPage = notFoundPageFile
        val basePathKey = basePathPlaceholder
        val staging = webStaging
        val releaseCertificate = webProperty("ANDROID_RELEASE_CERT_SHA256").ifEmpty { defaultReleaseCertificate }
        val stagingCertificate = webProperty("ANDROID_STAGING_CERT_SHA256").ifEmpty { defaultStagingCertificate }
        val assetLinksJson =
            if (staging) {
                assetLinks("dev.vladleesi.braindanceapp.staging", stagingCertificate, passkeys = true)
            } else {
                releaseCertificate
                    .takeIf(String::isNotEmpty)
                    ?.let { assetLinks("dev.vladleesi.braindanceapp", it, passkeys = true) } ?: "[]\n"
            }
        val appleTeamId = webProperty("APPLE_TEAM_ID").takeIf { Regex("^[A-Z0-9]{10}$").matches(it) }
        val appleAssociation =
            appleTeamId?.takeIf { staging }?.let { team ->
                """{"webcredentials":{"apps":["$team.dev.vladleesi.braindanceapp"]}}""" + "\n"
            }
        inputs.property(basePathPlaceholder, basePath)
        inputs.property("webSiteUrl", siteUrl)
        inputs.property("edgeWorker", workerValues)
        inputs.property("webStaging", staging)
        inputs.property("assetLinks", assetLinksJson)
        inputs.property("appleAssociation", appleAssociation.orEmpty())
        from(webStaticDir) {
            filesMatching(robotsFile) { expand("sitemapUrl" to "$siteUrl/sitemap.xml") }
            filesMatching(edgeWorkerFile) {
                filter { line -> workerValues.entries.fold(line) { text, (key, value) -> text.replace(key, value) } }
            }
            filesMatching(notFoundPage) { expand(basePathKey to basePath) }
        }
        // The standalone 404 page loads nothing from the app, so it has its own copy of the weights it uses. Built from
        // the weights because Renovate reads a call with three strings as a Maven dependency and fails to look it up.
        from("src/app/fonts") {
            include(listOf(400, 600, 700).map { weight -> "poppins-v24-$weight.woff2" })
            into("fonts")
        }
        // The standalone 404 page shows BD with the error pose held. It is the file the app's own Mascot imports,
        // copied here so the page has no second copy, and the dark one because the page has no theme.
        from(rootProject.layout.projectDirectory.dir("docs/branding/mascot/svg")) {
            include("error-dark.svg")
            rename { "bd-error.svg" }
        }
        into(layout.buildDirectory.dir("web/static"))
        doLast {
            val out = destinationDir
            if (staging) {
                val stagingRobots = "# The staging web app is for testers only.\nUser-agent: *\nDisallow: /\n"
                out.resolve(robots).writeText(stagingRobots)
                // Staging is never indexed, whatever the host. The header joins the existing /* rule. With a second
                // /* rule, Pages served only that one, and staging lost every security header of the first.
                val headersPath = out.resolve(headers)
                val allPaths = "\n/*\n"
                val rules = headersPath.readText()
                check(rules.split(allPaths).size == 2) { "$headers needs exactly one /* rule." }
                headersPath.writeText(rules.replace(allPaths, "$allPaths  X-Robots-Tag: noindex, nofollow\n"))
            }
            out.resolve(".well-known/assetlinks.json").writeText(assetLinksJson)
            appleAssociation?.let {
                out.resolve(".well-known/apple-app-site-association").writeText(it)
                val appleType = "\n/.well-known/apple-app-site-association\n  Content-Type: application/json\n"
                out.resolve(headers).appendText(appleType)
            }
        }
    }

val viteBuild =
    registerNodeTask(
        "viteBuild",
        "Bundles the web app and the Kotlin library with Vite.",
        provider { "node_modules/vite/bin/vite.js" },
        "build",
    ).apply {
        configure {
            dependsOn(npmCi, productionLibraryTask, webStatic)
            val originProblem = webAppOriginProblem
            val scriptProblem = webThemeScriptProblem
            val reportingProblem = webReportingProblem
            doFirst {
                check(originProblem == null) { originProblem.orEmpty() }
                check(scriptProblem == null) { scriptProblem.orEmpty() }
                check(reportingProblem == null) { reportingProblem.orEmpty() }
            }
            val environmentValues = viteEnvironment
            environment(environmentValues)
            environment(libraryVariable, "build/dist/js/productionLibrary")
            environment("BRAINDANCE_OUT_DIR", "build/web/vite")
            inputs.properties(environmentValues)
            inputs.dir("src/app")
            inputs.dir(layout.buildDirectory.dir("dist/js/productionLibrary"))
            inputs.dir(layout.buildDirectory.dir("web/static"))
            inputs.dir(rootProject.layout.projectDirectory.dir("docs/branding/logo/svg"))
            inputs.dir(rootProject.layout.projectDirectory.dir("docs/branding/mascot/svg"))
            // The sign-in page's Google button uses the app's own copy of the logo.
            inputs.file(
                rootProject.layout.projectDirectory.file(
                    "shared/src/commonMain/composeResources/drawable/ic_google_g.png",
                ),
            )
            // The changelog pages bundle the release notes.
            inputs.file(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
            inputs.files("index.html", "vite.config.ts", "tsconfig.json", "package-lock.json")
            outputs.dir(layout.buildDirectory.dir("web/vite"))
        }
    }

// The deployable site: Vite's output with a copy of the page for every fixed address, each with its own head tags and
// links to its own page code, and the sitemap. The build fails unless the page has one page-meta block, the exact
// content security policy, one inline script that matches the policy's hash, and a module script with a content hash
// that exists. Vite's manifest, which names the chunks each page's code needs, is read here and not deployed.
val webDistribution =
    tasks.register<Sync>("webDistribution") {
        group = "web"
        description = "Builds the web app's deployable distribution in build/dist/web."
        dependsOn(viteBuild)
        from(layout.buildDirectory.dir("web/vite")) { exclude(".vite/**") }
        into(webOutput)
        val pageFile = webPageFile
        val metaBlocks = webPageMetaBlocks
        val pageModules = webPageModules
        // The banner Home shows while its code loads, which only Home's own page file carries.
        val homeFrame = file("home-frame.html")
        inputs.file(homeFrame)
        val sitemap = webSitemap
        val policy = webContentSecurityPolicy
        val scriptProblem = webThemeScriptProblem
        val basePath = webBasePath
        val fixturesBuild = webApiFixtures
        val manifestFile = layout.buildDirectory.file("web/vite/.vite/manifest.json")
        val hashedModule = """(assets/[A-Za-z0-9_.-]+-[A-Za-z0-9_-]{8,}\.js)">"""
        inputs.property("webPageMetaBlocks", metaBlocks)
        inputs.property("webPageModules", pageModules)
        inputs.property("webSitemap", sitemap)
        inputs.property("webContentSecurityPolicy", policy)
        inputs.file(manifestFile)
        doFirst { check(scriptProblem == null) { scriptProblem.orEmpty() } }
        doLast {
            // The page's comments are for people who read the source. Only the licence and the markers that the edge
            // worker and this task look for are sent to visitors.
            val sourceComment = Regex("""\n *<!--(?! (?:SPDX-|page-meta:)).*?-->""", RegexOption.DOT_MATCHES_ALL)
            val shell = destinationDir.resolve(pageFile).readText().replace(sourceComment, "")
            val policyTag = Regex("""<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"""")
            val policies = policyTag.findAll(shell).toList()
            check(policies.size == 1 && policies.single().groupValues[1] == policy) {
                "index.html must carry exactly this content security policy: $policy"
            }
            val entryTag = Regex("""<script type="module" crossorigin src="""" + Regex.escape(basePath) + hashedModule)
            val entry = entryTag.findAll(shell).toList()
            check(entry.size == 1 && destinationDir.resolve(entry.single().groupValues[1]).isFile) {
                "index.html must load one content-hashed module script from assets/"
            }
            val start = "<!-- page-meta:start -->"
            val end = "<!-- page-meta:end -->"
            val startIndex = shell.indexOf(start)
            val endIndex = shell.indexOf(end)
            check(startIndex >= 0 && endIndex > startIndex && shell.indexOf(start, startIndex + 1) == -1) {
                "index.html needs one page-meta block"
            }

            // The chunks each page's code needs: its own module and everything that module imports statically, minus
            // what the entry already loads. Dynamic imports, such as the media viewer, and CSS are left out.
            @Suppress("UNCHECKED_CAST")
            val manifest =
                JsonSlurper().parseText(manifestFile.get().asFile.readText()) as Map<String, Map<String, Any?>>

            fun staticFiles(
                key: String,
                seen: MutableSet<String> = mutableSetOf(),
            ): List<String> {
                if (!seen.add(key)) return emptyList()
                val item = checkNotNull(manifest[key]) { "Vite's manifest has no entry for $key" }
                val imported = (item["imports"] as List<*>?).orEmpty().map { it as String }
                return listOf(item["file"] as String) + imported.flatMap { staticFiles(it, seen) }
            }
            val entryKey = manifest.filterValues { it["isEntry"] == true }.keys.single()
            val entryFiles = staticFiles(entryKey).toSet()
            val pageCodeFile = Regex("^assets/[A-Za-z0-9_.-]+\\.js$")
            val pageCodeBlocks =
                pageModules.mapValues { (file, module) ->
                    check(manifest[module]?.get("isDynamicEntry") == true) {
                        "$file needs $module, which Vite's manifest does not list as a lazily loaded page"
                    }
                    staticFiles(module)
                        .filter { it.endsWith(".js") && it !in entryFiles }
                        .onEach { chunk ->
                            check(pageCodeFile.matches(chunk) && destinationDir.resolve(chunk).isFile) {
                                "$file's page code names $chunk, which is not a script in assets/"
                            }
                        }.joinToString(
                            separator = "\n",
                            prefix = "    <!-- page-code:start -->\n",
                            postfix = "\n    <!-- page-code:end -->\n",
                        ) { chunk -> """    <link rel="modulepreload" crossorigin href="$basePath$chunk">""" }
                }
            val emptyRoot = """<div id="root"></div>"""
            check(shell.split(emptyRoot).size == 2) { "index.html needs one empty root" }
            val frameMarkup =
                homeFrame
                    .readText()
                    .substringAfterLast("-->")
                    .trim()
                    .replace("href=\"/", "href=\"$basePath")
            val filledRoot =
                """<div id="root"><!-- home-frame:start -->$frameMarkup<!-- home-frame:end --></div>"""
            val closingHead = "</head>"
            metaBlocks.forEach { (file, tags) ->
                val head = shell.substring(0, startIndex + start.length)
                val pageWithMeta = head + "\n" + tags + "\n    " + shell.substring(endIndex)
                check(pageWithMeta.split(closingHead).size == 2 && "<!-- page-code:" !in pageWithMeta) {
                    "$file needs one closing head tag and no page-code markers of its own"
                }
                val page = pageWithMeta.replace(closingHead, pageCodeBlocks.getValue(file) + closingHead)
                destinationDir.resolve(file).also { it.parentFile.mkdirs() }.writeText(
                    if (file == pageFile) page.replace(emptyRoot, filledRoot) else page,
                )
            }
            destinationDir.resolve("sitemap.xml").writeText(sitemap)

            // The sample images of API fixtures stay out of every other build, their source maps included.
            if (!fixturesBuild) {
                val fixturesHost = "fixtures.invalid"
                destinationDir
                    .walkTopDown()
                    .filter { it.isFile && it.extension in setOf("js", "map", "html", "css", "json") }
                    .forEach { file ->
                        check(fixturesHost !in file.readText()) {
                            "${file.name} names the fixtures API, so this build ships its samples"
                        }
                    }
            }

            // Every page carries the policy's one inline script, and no other, unchanged by the steps above.
            val allowedHash = Regex("script-src 'self' 'sha256-([A-Za-z0-9+/]{43}=)'").find(policy)?.groupValues?.get(1)
            val inlineScript = Regex("<script>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
            val writtenPages = destinationDir.walkTopDown().filter { it.isFile && it.extension == "html" }.toList()
            writtenPages.forEach { writtenPage ->
                val text = writtenPage.readText()
                val pageName = writtenPage.relativeTo(destinationDir).invariantSeparatorsPath
                check(Regex("<title>").findAll(text).count() == 1) { "$pageName needs exactly one title" }
                if (pageName !in metaBlocks) return@forEach
                val inlineScripts = inlineScript.findAll(text).toList()
                val scriptCount = Regex("<script\\b").findAll(text).count()
                check(inlineScripts.size == 1 && entryTag.findAll(text).count() == 1 && scriptCount == 2) {
                    "$pageName needs exactly the inline theme script and the module entry, no other script"
                }
                val normalized = inlineScripts.single().groupValues[1].replace(Regex("\r\n?"), "\n")
                val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
                check(Base64.getEncoder().encodeToString(digest) == allowedHash) {
                    "$pageName's inline script does not match the content security policy's hash"
                }
            }
        }
    }

val webBudget =
    registerNodeTask(
        "webBudget",
        "Checks the distribution's sizes and head against the web performance budget.",
        provider { "scripts/check-budget.mjs" },
        "build/dist/web",
        // The page module each page file opens, from the data webDistribution writes the page code links from.
        *webPageModules.map { (file, module) -> "$file=$module" }.toTypedArray(),
    ).apply { configure { dependsOn(webDistribution) } }

// The words the web app shares with the apps are generated from the apps' string resources and checked in. This fails
// when the strings or the manifest changed and the modules were not generated again.
val checkWebStrings =
    tasks.register<Exec>("checkWebStrings") {
        group = "web"
        description = "Checks that the generated web strings match the apps' string resources."
        workingDir = rootProject.projectDir
        executable = "python3"
        args("-I", ".github/scripts/generate-web-strings.py", "--check")
        inputs.files(
            rootProject.file(".github/scripts/generate-web-strings.py"),
            rootProject.file("shared/src/commonMain/composeResources/values/strings.xml"),
            file("web-strings.json"),
        )
        inputs.dir("src/app/generated")
        outputs.upToDateWhen { false }
    }

tasks.register("webCheck") {
    group = "web"
    description =
        "Type-checks, lints, and tests the web app and its stories, and checks its production distribution's budget."
    dependsOn(checkWebStrings, webTypecheck, webTypecheckStorybook, webLint, webTest, webBudget)
}

// The browser smoke test in src/e2eTest, on the distribution this build makes: with the app's sample data when
// API_FIXTURES=true, otherwise offline, with this build's API out of reach. It needs Chrome (CHROME_BIN or its usual
// place) and leaves a failed journey's screenshot, DOM, and log in build/e2e.
// Node's own test runner, which the browser tests below run under.
val nodeTestFlag = provider { "--test" }

registerNodeTask(
    "webE2e",
    "Walks the built web app's main journeys in headless Chrome.",
    nodeTestFlag,
    "src/e2eTest/analyticsCheck.test.mjs",
    "src/e2eTest/smoke.test.mjs",
).apply {
    configure {
        dependsOn(webDistribution)
        environment("WEB_E2E_MODE", if (webApiFixtures) "fixtures" else "offline")
        environment("WEB_E2E_DIST", webOutput.get().asFile.absolutePath)
        environment(
            "WEB_E2E_ARTIFACTS",
            layout.buildDirectory
                .dir("e2e")
                .get()
                .asFile.absolutePath,
        )
    }
}

// Opens every story of the built Storybook in headless Chrome and fails on one that cannot render
// (src/e2eTest/stories.test.mjs).
registerNodeTask(
    "webStorybookCheck",
    "Renders every Storybook story in headless Chrome and fails on any that shows an error.",
    nodeTestFlag,
    "src/e2eTest/stories.test.mjs",
).apply {
    configure {
        dependsOn("webStorybookBuild")
        environment(
            "WEB_STORYBOOK_DIR",
            layout.buildDirectory
                .dir("storybook")
                .get()
                .asFile.absolutePath,
        )
    }
}

// The smoke test's live mode on a deployed staging site, which CI's Live Read-only Journey runs after a staging
// deployment. It builds nothing. WEB_E2E_BASE_URL names the site, and WEB_E2E_ACCESS_ID and WEB_E2E_ACCESS_SECRET its
// Access service token. The task inherits them from its environment, so they never enter Gradle's caches. It reaches
// only the site and the hosts its page's policy names, sends only GET requests, and never signs in.
registerNodeTask(
    "webE2eLive",
    "Walks a deployed staging web app's read-only journeys in headless Chrome.",
    nodeTestFlag,
    "src/e2eTest/smoke.test.mjs",
).apply {
    configure {
        environment("WEB_E2E_MODE", "live")
        environment(
            "WEB_E2E_ARTIFACTS",
            layout.buildDirectory
                .dir("e2e")
                .get()
                .asFile.absolutePath,
        )
    }
}

// Screenshots of the main pages from a fixtures build into build/e2e/shots, for a local comparison that is never a
// gate (src/e2eTest/shots.mjs). -PwebShotsCompare=<directory> lists the screens that differ from the captures there,
// such as the approved ones in .local-docs/visual/web/approved, and writes their diff images.
val webShotsCompare: String? = providers.gradleProperty("webShotsCompare").orNull?.takeIf(String::isNotBlank)
registerNodeTask(
    "webShots",
    "Captures the web app's main pages in headless Chrome for a local visual comparison.",
    provider { "src/e2eTest/shots.mjs" },
    *listOfNotNull(webShotsCompare?.let { "--compare" }, webShotsCompare?.let { rootProject.file(it).absolutePath })
        .toTypedArray(),
).apply {
    configure {
        dependsOn(webDistribution)
        environment("WEB_E2E_DIST", webOutput.get().asFile.absolutePath)
        environment(
            "WEB_SHOTS_OUT",
            layout.buildDirectory
                .dir("e2e/shots")
                .get()
                .asFile.absolutePath,
        )
    }
}

// The development server on http://localhost:8080 with the development library, this environment's settings, and
// hot reload of the React code. Rebuild the library (run this again) after a Kotlin change.
registerNodeTask(
    "webDev",
    "Serves the web app for development on port 8080.",
    provider { "node_modules/vite/bin/vite.js" },
).apply {
    configure {
        dependsOn(npmCi, "jsBrowserDevelopmentLibraryDistribution", webStatic)
        val originProblem = webAppOriginProblem
        val scriptProblem = webThemeScriptProblem
        val reportingProblem = webReportingProblem
        doFirst {
            check(originProblem == null) { originProblem.orEmpty() }
            check(scriptProblem == null) { scriptProblem.orEmpty() }
            check(reportingProblem == null) { reportingProblem.orEmpty() }
        }
        environment(viteEnvironment)
        environment(libraryVariable, "build/dist/js/developmentLibrary")
    }
}

// Storybook: the design system's tokens and components with the app's own CSS, on http://localhost:6006. A development
// tool only: the app imports none of it, so the web app's build and bundle stay as they are. It reads the production
// library, as the type check and tests do, for the components that use the facade's enums. Telemetry and update
// checks stay off.
fun registerStorybookTask(
    name: String,
    description: String,
    vararg arguments: String,
): TaskProvider<Exec> =
    registerNodeTask(
        name,
        description,
        provider { "node_modules/storybook/dist/bin/dispatcher.js" },
        *arguments,
        "--disable-telemetry",
    ).apply {
        configure {
            dependsOn(npmCi, productionLibraryTask)
            environment(libraryVariable, "build/dist/js/productionLibrary")
        }
    }

registerStorybookTask(
    "webStorybook",
    "Serves Storybook, the web app's design system, on port 6006.",
    "dev",
    "--port",
    "6006",
    "--exact-port",
    "--ci",
    "--no-version-updates",
)

// The same Storybook as static files in build/storybook, to check that every story builds or to share it.
registerStorybookTask(
    "webStorybookBuild",
    "Builds Storybook, the web app's design system, into build/storybook.",
    "build",
    "--output-dir",
    "build/storybook",
    "--quiet",
).apply {
    configure {
        inputs.dir(".storybook")
        inputs.dir("src/app")
        outputs.dir("build/storybook")
    }
}
