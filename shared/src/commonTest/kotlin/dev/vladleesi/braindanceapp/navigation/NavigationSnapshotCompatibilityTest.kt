// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.navigation

import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What an app saved before the Library had list pages still restores, and a stack with a list page saves and restores
 * (C3-18): an unregistered route would crash the app when it is saved.
 */
class NavigationSnapshotCompatibilityTest {
    private val json = Json { serializersModule = navSerializersModule }
    private val stack = ListSerializer(PolymorphicSerializer(NavKey::class))
    private val listId = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b"

    @Test
    fun aStackSavedByVersion039StillRestores() {
        // Written by 0.39: no route of the Library lists existed.
        val saved =
            """[{"type":"dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute.LibraryRoute"},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute","id":42,"page":42},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute"}]"""

        val restored = json.decodeFromString(stack, saved)

        assertEquals(listOf(BottomBarRoute.LibraryRoute, GameDetailsRoute(42), ProfileRoute), restored)
    }

    @Test
    fun aStackWithAListPageRoundTrips() {
        val routes = listOf<NavKey>(BottomBarRoute.LibraryRoute, LibraryListRoute(listId), GameDetailsRoute(7))

        val restored = json.decodeFromString(stack, json.encodeToString(stack, routes))

        assertEquals(routes, restored)
    }

    @Test
    fun theListRouteIsSavedUnderItsOwnName() {
        val saved = json.encodeToString(stack, listOf<NavKey>(LibraryListRoute(listId)))

        assertEquals(
            """[{"type":"dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute","listId":"$listId"}]""",
            saved,
        )
    }
}
