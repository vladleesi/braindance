// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The route table against the other places that list the app's addresses: the shared route vectors, which the edge
 * worker's tests and the browser test also read, the Android app links, and the Links table in docs/development.md.
 * The build passes the three files' paths as system properties.
 */
class RouteSourcesTest {
    private val vectors = Json.parseToJsonElement(file("routeVectorsFile").readText()).jsonObject

    @Test
    fun theRouteTableReadsTheSharedVectorsLikeTheWebApp() {
        for (path in vectors.getValue("fixed").jsonArray.map { it.jsonPrimitive.content }) {
            assertEquals(path, assertNotNull(webPathToPage(path), path).toWebPath())
        }
        for ((path, canonical) in vectors.getValue("ids").jsonObject) {
            assertEquals(canonical.jsonPrimitive.content, webPathToPage(path)?.toWebPath(), path)
        }
        // The addresses of pages that Settings replaced still open it, and are written as the new address.
        for ((path, canonical) in vectors.getValue("legacy").jsonObject) {
            assertEquals(canonical.jsonPrimitive.content, webPathToPage(path)?.toWebPath(), path)
        }
        for (path in vectors.getValue("rejected").jsonArray.map { it.jsonPrimitive.content }) {
            assertNull(webPathToPage(path), path)
        }
        // Pages redirects these before the app runs, so the app itself never routes them.
        for ((path, target) in vectors.getValue("redirected").jsonObject) {
            assertNull(webPathToPage(path), path)
            assertEquals(
                target.jsonPrimitive.content,
                assertNotNull(webPathToPage(target.jsonPrimitive.content), path).toWebPath(),
            )
        }
    }

    @Test
    fun androidAppLinksAreExactlyTheDocumentedAddresses() {
        val manifest = manifestLinks()
        assertEquals(documentedLinks(), manifest)
        assertFalse("/sign-in" in manifest.paths || "/account" in manifest.paths, "sign-in returns stay in the browser")
        for (path in manifest.paths) assertNotNull(webPathToPage(path), path)
        for (prefix in manifest.prefixes) assertNotNull(webPathToPage(prefix + sampleAfter(prefix)), prefix)
    }

    private data class Links(
        val paths: Set<String>,
        val prefixes: Set<String>,
    )

    private fun manifestLinks(): Links {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file("androidManifestFile"))
        val data = document.getElementsByTagName("data")
        val elements = (0 until data.length).map { data.item(it) as Element }

        fun values(attribute: String) =
            elements.map { it.getAttribute("android:$attribute") }.filter(String::isNotEmpty).toSet()
        return Links(paths = values("path"), prefixes = values("pathPrefix"))
    }

    /**
     * The paths in the first column of the Links table, where `{id}` or `{part}` marks an address with something after
     * it.
     */
    private fun documentedLinks(): Links {
        val table =
            file("developmentDocFile")
                .readText()
                .substringAfter("\n## Links\n")
                .substringAfter("| Path | Screen |")
                .substringBefore("\n\n")
        val paths =
            table
                .lines()
                .map { row -> row.split('|').getOrElse(1) { "" } }
                .flatMap { cell -> Regex("`(/[^`]*)`").findAll(cell).map { it.groupValues[1] } }
        val (withPlaceholder, fixed) = paths.partition { PLACEHOLDER.containsMatchIn(it) }
        return Links(paths = fixed.toSet(), prefixes = withPlaceholder.map { it.replace(PLACEHOLDER, "") }.toSet())
    }

    /** What follows a prefix in an address the app reads: an ID, or for Settings the name of one of its parts. */
    private fun sampleAfter(prefix: String) =
        when (prefix) {
            SETTINGS_PREFIX -> "security"
            USER_PREFIX -> "ann_plays"
            else -> "1"
        }

    private fun file(property: String) = File(assertNotNull(System.getProperty(property), "$property is not set"))

    private companion object {
        // `{id}` or `{part}` ends an address that has a prefix.
        val PLACEHOLDER = Regex("""\{[a-z]+}$""")
        const val SETTINGS_PREFIX = "/settings/"
        const val USER_PREFIX = "/u/"
    }
}
