// SPDX-License-Identifier: MPL-2.0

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
        for (prefix in manifest.prefixes) assertNotNull(webPathToPage(prefix + "1"), prefix)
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

    /** The paths in the first column of the Links table, where `{id}` marks an address with an ID. */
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
        val (withId, fixed) = paths.partition { it.endsWith(ID_PLACEHOLDER) }
        return Links(paths = fixed.toSet(), prefixes = withId.map { it.removeSuffix(ID_PLACEHOLDER) }.toSet())
    }

    private fun file(property: String) = File(assertNotNull(System.getProperty(property), "$property is not set"))

    private companion object {
        const val ID_PLACEHOLDER = "{id}"
    }
}
