// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation

import androidx.navigation3.runtime.NavKey
import dev.vladleesi.braindanceapp.navigation.routes.AccountRoute
import dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute
import dev.vladleesi.braindanceapp.navigation.routes.GameDetailsRoute
import dev.vladleesi.braindanceapp.navigation.routes.LibraryListRoute
import dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute
import dev.vladleesi.braindanceapp.navigation.routes.SettingsSection
import dev.vladleesi.braindanceapp.navigation.routes.UserRoute
import dev.vladleesi.braindanceapp.navigation.routes.UserSection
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
    fun aStackWithTheEarlierProfileAndAccountPagesRestoresThemAsSettingsAndSecurity() {
        // Written by 0.39 and by 0.40 builds before Settings: the class names are the pages', and they still decode.
        val saved =
            """[{"type":"dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute"},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.AccountRoute"}]"""

        val restored = json.decodeFromString(stack, saved)

        assertEquals(listOf<NavKey>(ProfileRoute, AccountRoute), restored)
        assertEquals(
            listOf(AppPage.Settings(), AppPage.Settings(SettingsSection.Security)),
            restored.map { it.toAppPage() },
        )
    }

    @Test
    fun theNewSettingsScreenIsSavedUnderItsOwnNameAndRestored() {
        val routes = listOf<NavKey>(ProfileRoute, SettingsProfileRoute, AccountRoute)

        val saved = json.encodeToString(stack, routes)

        assertEquals(
            """[{"type":"dev.vladleesi.braindanceapp.navigation.routes.ProfileRoute"},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.SettingsProfileRoute"},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.AccountRoute"}]""",
            saved,
        )
        assertEquals(routes, json.decodeFromString(stack, saved))
    }

    @Test
    fun aStackWithAListPageRoundTrips() {
        val routes = listOf<NavKey>(BottomBarRoute.LibraryRoute, LibraryListRoute(listId), GameDetailsRoute(7))

        val restored = json.decodeFromString(stack, json.encodeToString(stack, routes))

        assertEquals(routes, restored)
    }

    @Test
    fun aStackWithAProfileRoundTripsAndSavesOnlyItsAddress() {
        val routes = listOf<NavKey>(BottomBarRoute.LibraryRoute, UserRoute("ann_plays", UserSection.Lists, listId))

        val saved = json.encodeToString(stack, routes)

        assertEquals(routes, json.decodeFromString(stack, saved))
        // Nothing of the profile itself is in what the device keeps: not a name, a bio, or a game.
        assertEquals(
            """[{"type":"dev.vladleesi.braindanceapp.navigation.routes.BottomBarRoute.LibraryRoute"},""" +
                """{"type":"dev.vladleesi.braindanceapp.navigation.routes.UserRoute","handle":"ann_plays",""" +
                """"section":"Lists","listId":"$listId"}]""",
            saved,
        )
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
