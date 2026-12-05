// SPDX-License-Identifier: MPL-2.0

@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import org.jetbrains.kotlin.gradle.targets.js.webpack.WebpackDevtool
import java.io.StringReader
import java.net.URI
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

val frontendVersionProperties =
    Properties().apply {
        rootProject.file("version.xcconfig").inputStream().use(::load)
    }
version = frontendVersionProperties.getProperty("MARKETING_VERSION")

// The page loads the bundle under this name in development. Production bundles are named by their content instead
// (webApp.<hash>.js), so browsers can cache them forever and a new build never reuses an old name.
val webBundleName = "webApp.js"
val webPageFile = "index.html"
val hashedWebBundleName = "webApp.[contenthash].js"
val hashedWebBundlePattern = Regex("""webApp\.[0-9a-f]+\.js""")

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
// API, is served at the staging host, and asks every crawler not to index it.
val webStaging = webProperty("WEB_ENVIRONMENT") != "production"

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

// Startup-critical Compose resources that the page preloads: the app's fonts and its strings. Each key is the served
// path (the resources package is the shared module's `packageOfResClass`); each value is the source file that produces
// it. The build fails when a source is missing, so a rename never leaves the page preloading a file that 404s.
val startupResourceSources =
    mapOf(
        "font/poppins_regular.ttf" to "font/poppins_regular.ttf",
        "font/poppins_medium.ttf" to "font/poppins_medium.ttf",
        "font/poppins_bold.ttf" to "font/poppins_bold.ttf",
        "font/poppins_semibold.ttf" to "font/poppins_semibold.ttf",
        "values/strings.commonMain.cvr" to "values/strings.xml",
    )
// The same `v` query the app adds to Compose resource URLs (shared's WEB_RESOURCES_FINGERPRINT).
val webResourcesFingerprint = rootProject.extra["webResourcesFingerprint"] as String
val resourcePreloads: String =
    startupResourceSources
        .map { (servedPath, sourcePath) ->
            val source = rootProject.file("shared/src/commonMain/composeResources/$sourcePath")
            require(source.isFile) { "Preloaded Compose resource source is missing: $source" }
            // Matches configureVersionedWebResources(): same path and `v` query, fetched in CORS mode.
            val href = "composeResources/dev.vladleesi.braindanceapp.resources/$servedPath?v=$webResourcesFingerprint"
            """    <link rel="preload" href="$href" as="fetch" crossorigin>"""
        }.joinToString("\n")

// The boot screen's icon, inlined into the page so it paints without waiting for another request.
val bootIconDataUri: String =
    file("src/wasmJsMain/resources/favicon.svg").let { icon ->
        require(icon.isFile) { "Boot icon source is missing: $icon" }
        "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(icon.readBytes())
    }

/** A fixed page of the Web app: its address, file, and what search engines and link previews show for it. */
data class WebPage(
    val path: String,
    val file: String,
    val title: String,
    val description: String,
    val indexed: Boolean,
)

// Every fixed address the app opens (see fixedPaths in BrowserHistory.kt). Pages with real public content are indexed
// and listed in the sitemap; placeholders for planned features and personal pages are not. Game and giveaway pages
// are written at the edge by _worker.js.
val webPages =
    listOf(
        WebPage(
            path = "/",
            file = webPageFile,
            title = "Braindance: find what to play next",
            description =
                "Discover popular and upcoming games, explore similar titles, and find free game giveaways in one " +
                    "place. Free, with no account needed.",
            indexed = true,
        ),
        WebPage(
            path = "/popular",
            file = "popular.html",
            title = "Popular games right now | Braindance",
            description =
                "The games players are paying attention to right now, with new releases, full launches, and games " +
                    "that just arrived on a new platform.",
            indexed = true,
        ),
        WebPage(
            path = "/anticipated",
            file = "anticipated.html",
            title = "Most anticipated upcoming games | Braindance",
            description = "Upcoming games ranked by how many players are looking forward to them.",
            indexed = true,
        ),
        WebPage(
            path = "/events",
            file = "events.html",
            title = "Gaming events | Braindance",
            description = "Browse gaming showcases, find their streams, and explore the games they featured.",
            indexed = true,
        ),
        WebPage(
            path = "/giveaways",
            file = "giveaways.html",
            title = "Free game giveaways | Braindance",
            description =
                "Current free games, DLC, and early access giveaways, with when each one ends and how to claim it.",
            indexed = true,
        ),
        WebPage(
            path = "/discover",
            file = "discover.html",
            title = "Discover games | Braindance",
            description = "Search games by title and find what to play next.",
            indexed = false,
        ),
        WebPage(
            path = "/releases",
            file = "releases.html",
            title = "Release calendar | Braindance",
            description = "A calendar of upcoming game releases is coming to Braindance.",
            indexed = false,
        ),
        WebPage(
            path = "/news",
            file = "news.html",
            title = "Game news | Braindance",
            description = "A game news feed is coming to Braindance.",
            indexed = false,
        ),
        WebPage(
            path = "/library",
            file = "library.html",
            title = "Your library | Braindance",
            description = "Track the games you are playing, have finished, and plan to play.",
            indexed = false,
        ),
        WebPage(
            path = "/profile",
            file = "profile.html",
            title = "Profile | Braindance",
            description = "Your Braindance profile, community links, and app information.",
            indexed = false,
        ),
        WebPage(
            path = "/sign-in",
            file = "sign-in.html",
            title = "Sign in | Braindance",
            description = "Sign in to keep your Braindance library and ratings on every device.",
            indexed = false,
        ),
        WebPage(
            path = "/account",
            file = "account.html",
            title = "Account | Braindance",
            description = "Your Braindance sign-in methods, security settings, and devices.",
            indexed = false,
        ),
    )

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
            add("""<meta property="og:image:alt" content="Braindance logo">""")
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
val webSitemap: String =
    webPages
        .filter(WebPage::indexed)
        .joinToString(
            separator = "\n",
            prefix =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                    "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n",
            postfix = "\n</urlset>\n",
        ) { page -> "  <url><loc>${escapeHtml(canonicalUrl(page, webSiteUrl))}</loc></url>" }

kotlin {
    val bundleName = webBundleName
    val hashedBundleName = hashedWebBundleName
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = if (mode == KotlinWebpackConfig.Mode.PRODUCTION) hashedBundleName else bundleName
                // The default development source maps wrap each module in eval(), which the page's content security
                // policy blocks, so the dev server's app would never start. Separate .map files need no eval.
                // Production already uses them.
                if (mode == KotlinWebpackConfig.Mode.DEVELOPMENT) {
                    devtool = WebpackDevtool.SOURCE_MAP
                }
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui.multiplatform)
        }
    }
}

tasks.named<ProcessResources>("wasmJsProcessResources") {
    val bundleName = webBundleName
    val origin = backendOrigin
    val basePath = webBasePath
    val preloads = resourcePreloads
    val bootIcon = bootIconDataUri
    val siteUrl = webSiteUrl
    val publicOrigin = webPublicOrigin
    val backendUrl = backendBaseUrl.trim().removeSuffix("/")
    inputs.property("webBundleName", bundleName)
    inputs.property("backendOrigin", origin)
    inputs.property("webBasePath", basePath)
    inputs.property("resourcePreloads", preloads)
    inputs.property("bootIconDataUri", bootIcon)
    inputs.property("webSiteUrl", siteUrl)
    inputs.property("backendBaseUrl", backendUrl)
    val placeholders =
        mapOf(
            "webBundleName" to bundleName,
            "backendOrigin" to origin,
            "webBasePath" to basePath,
            "resourcePreloads" to preloads,
            "bootIconDataUri" to bootIcon,
        )
    filesMatching(listOf(webPageFile, "404.html")) {
        expand(placeholders)
    }
    filesMatching("robots.txt") {
        expand("sitemapUrl" to "$siteUrl/sitemap.xml")
    }
    // The staging web app is for testers only: no crawler may index it, and its app links and passkeys belong to the
    // staging Android app. Production's association lists only the store app, once its certificate is configured.
    val staging = webStaging
    val releaseCertificate = webProperty("ANDROID_RELEASE_CERT_SHA256").ifEmpty { defaultReleaseCertificate }
    val stagingCertificate = webProperty("ANDROID_STAGING_CERT_SHA256").ifEmpty { defaultStagingCertificate }
    val assetLinksJson =
        if (staging) {
            assetLinks("dev.vladleesi.braindanceapp.staging", stagingCertificate, passkeys = true)
        } else {
            releaseCertificate
                .takeIf(String::isNotEmpty)
                ?.let { assetLinks("dev.vladleesi.braindanceapp", it, passkeys = false) } ?: "[]\n"
        }
    // iOS Debug builds use the staging passkey domain; Apple needs the team ID, so the file exists only when it is set.
    val appleTeamId = webProperty("APPLE_TEAM_ID").takeIf { Regex("^[A-Z0-9]{10}$").matches(it) }
    val appleAssociation =
        appleTeamId?.takeIf { staging }?.let {
            """{"webcredentials":{"apps":["$it.dev.vladleesi.braindanceapp"]}}""" +
                "\n"
        }
    inputs.property("webStaging", staging)
    inputs.property("assetLinks", assetLinksJson)
    inputs.property("appleAssociation", appleAssociation.orEmpty())
    doLast {
        val out = destinationDir
        if (staging) {
            out
                .resolve(
                    "robots.txt",
                ).writeText("# The staging web app is for testers only.\nUser-agent: *\nDisallow: /\n")
            out.resolve("_headers").appendText(
                "\n# Staging: never indexed, whatever the host.\n/*\n  X-Robots-Tag: noindex, nofollow\n",
            )
        }
        out.resolve(".well-known/assetlinks.json").writeText(assetLinksJson)
        appleAssociation?.let {
            out.resolve(".well-known/apple-app-site-association").writeText(it)
            out
                .resolve(
                    "_headers",
                ).appendText("\n/.well-known/apple-app-site-association\n  Content-Type: application/json\n")
        }
    }
    // The edge worker's JavaScript uses ${...} itself, so its two placeholders are plain tokens.
    filesMatching("_worker.js") {
        filter { line ->
            line
                .replace("__BACKEND_BASE_URL__", backendUrl.takeIf { it.startsWith("https://") }.orEmpty())
                .replace("__PUBLIC_ORIGIN__", publicOrigin)
        }
    }
}

// The page is written before webpack names the production bundle, so the distribution swaps in the hashed name.
// The build fails unless exactly one hashed bundle exists and the page loads the development name it replaces.
tasks.named<Sync>("wasmJsBrowserDistribution") {
    val bundleName = webBundleName
    val hashedBundlePattern = hashedWebBundlePattern
    val pageFile = webPageFile
    val metaBlocks = webPageMetaBlocks
    val sitemap = webSitemap
    inputs.property("webPageMetaBlocks", metaBlocks)
    inputs.property("webSitemap", sitemap)
    doLast {
        val bundles = destinationDir.listFiles { file -> hashedBundlePattern.matches(file.name) }.orEmpty()
        val bundle =
            bundles.singleOrNull()
                ?: error("Expected one hashed web bundle in $destinationDir, found ${bundles.map { it.name }}")
        val page = destinationDir.resolve(pageFile)
        val reference = """src="$bundleName""""
        val html = page.readText()
        check(html.contains(reference)) { "index.html does not load $bundleName" }
        val shell = html.replace(reference, """src="${bundle.name}"""")

        // A copy of the app shell for every fixed address, each with its own head tags. Cloudflare Pages serves
        // `popular.html` at `/popular`, and uses the standalone 404.html from resources for unmatched addresses.
        val start = "<!-- page-meta:start -->"
        val end = "<!-- page-meta:end -->"
        val startIndex = shell.indexOf(start)
        val endIndex = shell.indexOf(end)
        check(startIndex >= 0 && endIndex > startIndex && shell.indexOf(start, startIndex + 1) == -1) {
            "index.html needs one page-meta block"
        }
        metaBlocks.forEach { (file, tags) ->
            val head = shell.substring(0, startIndex + start.length)
            destinationDir.resolve(file).writeText(head + "\n" + tags + "\n    " + shell.substring(endIndex))
        }
        destinationDir.resolve("sitemap.xml").writeText(sitemap)
    }
}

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
