// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api

import dev.vladleesi.braindanceapp.data.auth.AddressCodeRequest
import dev.vladleesi.braindanceapp.data.auth.CeremonyResponse
import dev.vladleesi.braindanceapp.data.auth.CodeRequest
import dev.vladleesi.braindanceapp.data.auth.CodeSentResponse
import dev.vladleesi.braindanceapp.data.auth.DeletionResponse
import dev.vladleesi.braindanceapp.data.auth.EmailCodeRequest
import dev.vladleesi.braindanceapp.data.auth.EmailRequest
import dev.vladleesi.braindanceapp.data.auth.ErrorEnvelope
import dev.vladleesi.braindanceapp.data.auth.IdentityResponse
import dev.vladleesi.braindanceapp.data.auth.LinkRequest
import dev.vladleesi.braindanceapp.data.auth.MeResponse
import dev.vladleesi.braindanceapp.data.auth.MfaRequiredResponse
import dev.vladleesi.braindanceapp.data.auth.MfaTokenRequest
import dev.vladleesi.braindanceapp.data.auth.NativeProvider
import dev.vladleesi.braindanceapp.data.auth.NonceResponse
import dev.vladleesi.braindanceapp.data.auth.PasskeyAnswer
import dev.vladleesi.braindanceapp.data.auth.PasskeyRegistrationRequest
import dev.vladleesi.braindanceapp.data.auth.PasskeyResponse
import dev.vladleesi.braindanceapp.data.auth.PasskeySignInRequest
import dev.vladleesi.braindanceapp.data.auth.PasswordRequest
import dev.vladleesi.braindanceapp.data.auth.PasswordSignInRequest
import dev.vladleesi.braindanceapp.data.auth.RecoveryCodesResponse
import dev.vladleesi.braindanceapp.data.auth.RefreshRequest
import dev.vladleesi.braindanceapp.data.auth.RenameRequest
import dev.vladleesi.braindanceapp.data.auth.ResetRequest
import dev.vladleesi.braindanceapp.data.auth.SecondFactorRequest
import dev.vladleesi.braindanceapp.data.auth.SecondFactorsResponse
import dev.vladleesi.braindanceapp.data.auth.SessionResponse
import dev.vladleesi.braindanceapp.data.auth.SignUpRequest
import dev.vladleesi.braindanceapp.data.auth.TokenRequest
import dev.vladleesi.braindanceapp.data.auth.TokenResponse
import dev.vladleesi.braindanceapp.data.auth.TotpSetupResponse
import dev.vladleesi.braindanceapp.data.auth.WebStartRequest
import dev.vladleesi.braindanceapp.data.auth.WebStartResponse
import dev.vladleesi.braindanceapp.data.config.ApiConfig
import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.games.FamilyGame
import dev.vladleesi.braindanceapp.data.games.GameFamily
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.GameRating
import dev.vladleesi.braindanceapp.data.games.GamingEvent
import dev.vladleesi.braindanceapp.data.games.Genre
import dev.vladleesi.braindanceapp.data.games.NamedItem
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.games.ReleaseDate
import dev.vladleesi.braindanceapp.data.games.Screenshot
import dev.vladleesi.braindanceapp.data.games.SimilarGame
import dev.vladleesi.braindanceapp.data.games.TimeToBeat
import dev.vladleesi.braindanceapp.data.games.TopGamesResponse
import dev.vladleesi.braindanceapp.data.games.TrendingGameItem
import dev.vladleesi.braindanceapp.data.games.Video
import dev.vladleesi.braindanceapp.data.games.Websites
import dev.vladleesi.braindanceapp.data.giveaways.GiveawayResponse
import dev.vladleesi.braindanceapp.data.library.AddListGame
import dev.vladleesi.braindanceapp.data.library.GameRelease
import dev.vladleesi.braindanceapp.data.library.GameState
import dev.vladleesi.braindanceapp.data.library.GameStateEntry
import dev.vladleesi.braindanceapp.data.library.ImportAnswer
import dev.vladleesi.braindanceapp.data.library.ImportLimits
import dev.vladleesi.braindanceapp.data.library.ImportMatch
import dev.vladleesi.braindanceapp.data.library.ImportMatchAnswer
import dev.vladleesi.braindanceapp.data.library.ImportMatchRequest
import dev.vladleesi.braindanceapp.data.library.ImportMatchRow
import dev.vladleesi.braindanceapp.data.library.ImportRecord
import dev.vladleesi.braindanceapp.data.library.ImportRequest
import dev.vladleesi.braindanceapp.data.library.ImportRow
import dev.vladleesi.braindanceapp.data.library.ImportRowResult
import dev.vladleesi.braindanceapp.data.library.ImportSourceState
import dev.vladleesi.braindanceapp.data.library.ImportSources
import dev.vladleesi.braindanceapp.data.library.ImportUndo
import dev.vladleesi.braindanceapp.data.library.ImportUndoRequest
import dev.vladleesi.braindanceapp.data.library.ImportsInfo
import dev.vladleesi.braindanceapp.data.library.KeptGame
import dev.vladleesi.braindanceapp.data.library.LibraryChanges
import dev.vladleesi.braindanceapp.data.library.LibraryEntry
import dev.vladleesi.braindanceapp.data.library.LibraryEntryChange
import dev.vladleesi.braindanceapp.data.library.LibraryGame
import dev.vladleesi.braindanceapp.data.library.LibraryLimits
import dev.vladleesi.braindanceapp.data.library.LibraryList
import dev.vladleesi.braindanceapp.data.library.LibraryOverview
import dev.vladleesi.braindanceapp.data.library.LibraryRules
import dev.vladleesi.braindanceapp.data.library.LibraryStanding
import dev.vladleesi.braindanceapp.data.library.ListChange
import dev.vladleesi.braindanceapp.data.library.ListGame
import dev.vladleesi.braindanceapp.data.library.ListGameAdded
import dev.vladleesi.braindanceapp.data.library.ListGamesPage
import dev.vladleesi.braindanceapp.data.library.ListItem
import dev.vladleesi.braindanceapp.data.library.NewList
import dev.vladleesi.braindanceapp.data.library.OverviewList
import dev.vladleesi.braindanceapp.data.library.OwnedCopy
import dev.vladleesi.braindanceapp.data.library.RecentImport
import dev.vladleesi.braindanceapp.data.library.ShelfItem
import dev.vladleesi.braindanceapp.data.library.ShelfPage
import dev.vladleesi.braindanceapp.data.library.StandingsAnswer
import dev.vladleesi.braindanceapp.data.library.StandingsRequest
import dev.vladleesi.braindanceapp.data.library.StatusCounts
import dev.vladleesi.braindanceapp.data.library.SyncChange
import dev.vladleesi.braindanceapp.data.library.SyncChangeResult
import dev.vladleesi.braindanceapp.data.library.SyncRequest
import dev.vladleesi.braindanceapp.data.library.SyncResponse
import dev.vladleesi.braindanceapp.data.profile.MyProfile
import dev.vladleesi.braindanceapp.data.profile.ProfileChange
import dev.vladleesi.braindanceapp.data.profile.PublicGame
import dev.vladleesi.braindanceapp.data.profile.PublicGamesPage
import dev.vladleesi.braindanceapp.data.profile.PublicList
import dev.vladleesi.braindanceapp.data.profile.PublicListCard
import dev.vladleesi.braindanceapp.data.profile.PublicListPage
import dev.vladleesi.braindanceapp.data.profile.PublicListsPage
import dev.vladleesi.braindanceapp.data.profile.PublicProfile
import dev.vladleesi.braindanceapp.data.videos.ChannelVideo
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/openapi.json lists exactly the endpoints, fields, and open lists the client uses. */
class ApiContractTest {
    private val contract = Contract.load(File(System.getProperty("apiContractFile")))

    @Test
    fun pathsMatchClientEndpoints() {
        val endpoints =
            ApiConfig.Endpoints::class.java.declaredFields
                .filter { field -> Modifier.isStatic(field.modifiers) && field.type == String::class.java }
                .map { field -> "/${field.get(null)}" }
        val auth =
            ApiConfig.AuthEndpoints::class.java.declaredFields
                .filter { field -> Modifier.isStatic(field.modifiers) && field.type == String::class.java }
                .map { field -> "/${field.get(null)}" }
        val library =
            ApiConfig.LibraryEndpoints::class.java.declaredFields
                .filter { field -> Modifier.isStatic(field.modifiers) && field.type == String::class.java }
                .map { field -> "/${field.get(null)}" }
        val profile =
            ApiConfig.ProfileEndpoints::class.java.declaredFields
                .filter { field -> Modifier.isStatic(field.modifiers) && field.type == String::class.java }
                .map { field -> "/${field.get(null)}" }
        // Paths the client builds from a provider or an ID.
        val templated =
            listOf(
                ApiConfig.AuthEndpoints.token("{provider}"),
                ApiConfig.AuthEndpoints.webStart("{provider}"),
                ApiConfig.AuthEndpoints.link("{provider}"),
                ApiConfig.AuthEndpoints.webLinkStart("{provider}"),
                "v1/me/identities/{id}",
                "v1/me/sessions/{id}",
                "v1/me/passkeys/{id}",
                // LibraryEndpoints builds these from a game ID and a list ID, which it validates, so they are listed.
                "v1/me/library/{gameId}",
                "v1/me/games/{gameId}",
                "v1/me/lists/{listId}",
                "v1/me/lists/{listId}/games",
                "v1/me/lists/{listId}/games/{gameId}",
                // ProfileEndpoints builds these from a handle and a list ID, which it validates.
                "v1/profiles/{handle}",
                "v1/profiles/{handle}/games",
                "v1/profiles/{handle}/wishlist",
                "v1/profiles/{handle}/lists",
                "v1/profiles/{handle}/lists/{listId}",
            ).map { "/$it" }
        // GamerPowerRemote.giveaway appends the ID to the list path.
        val expected = endpoints + auth + library + profile + templated + "/${ApiConfig.Endpoints.GIVEAWAYS}/{id}"
        assertEquals(expected.toSortedSet(), contract.paths.toSortedSet())
    }

    @Test
    fun schemasMatchClientModels() {
        val models: Map<String, SerialDescriptor> =
            mapOf(
                "TrendingGameItem" to TrendingGameItem.serializer().descriptor,
                "GameItem" to GameItem.serializer().descriptor,
                "TopGamesResponse" to TopGamesResponse.serializer().descriptor,
                "GameFamily" to GameFamily.serializer().descriptor,
                "FamilyGame" to FamilyGame.serializer().descriptor,
                "SimilarGame" to SimilarGame.serializer().descriptor,
                "Cover" to Cover.serializer().descriptor,
                "ReleaseDate" to ReleaseDate.serializer().descriptor,
                "NamedItem" to NamedItem.serializer().descriptor,
                "GameRating" to GameRating.serializer().descriptor,
                "TimeToBeat" to TimeToBeat.serializer().descriptor,
                "GamingEvent" to GamingEvent.serializer().descriptor,
                "Genre" to Genre.serializer().descriptor,
                "Platform" to Platform.serializer().descriptor,
                "Websites" to Websites.serializer().descriptor,
                "Screenshot" to Screenshot.serializer().descriptor,
                "Video" to Video.serializer().descriptor,
                "GiveawayResponse" to GiveawayResponse.serializer().descriptor,
                "ChannelVideo" to ChannelVideo.serializer().descriptor,
                "TokenResponse" to TokenResponse.serializer().descriptor,
                "MfaRequiredResponse" to MfaRequiredResponse.serializer().descriptor,
                "NonceResponse" to NonceResponse.serializer().descriptor,
                "WebStartResponse" to WebStartResponse.serializer().descriptor,
                "CodeSentResponse" to CodeSentResponse.serializer().descriptor,
                "MeResponse" to MeResponse.serializer().descriptor,
                "IdentityResponse" to IdentityResponse.serializer().descriptor,
                "SecondFactorsResponse" to SecondFactorsResponse.serializer().descriptor,
                "SessionResponse" to SessionResponse.serializer().descriptor,
                "PasskeyResponse" to PasskeyResponse.serializer().descriptor,
                "TotpSetupResponse" to TotpSetupResponse.serializer().descriptor,
                "RecoveryCodesResponse" to RecoveryCodesResponse.serializer().descriptor,
                "CeremonyResponse" to CeremonyResponse.serializer().descriptor,
                "DeletionResponse" to DeletionResponse.serializer().descriptor,
                // The error envelope, whose code the client reads.
                "Error" to ErrorEnvelope.serializer().descriptor,
                // Request bodies the client sends.
                "TokenRequest" to TokenRequest.serializer().descriptor,
                "LinkRequest" to LinkRequest.serializer().descriptor,
                "WebStartRequest" to WebStartRequest.serializer().descriptor,
                "RefreshRequest" to RefreshRequest.serializer().descriptor,
                "SignUpRequest" to SignUpRequest.serializer().descriptor,
                "EmailCodeRequest" to EmailCodeRequest.serializer().descriptor,
                "PasswordSignInRequest" to PasswordSignInRequest.serializer().descriptor,
                "EmailRequest" to EmailRequest.serializer().descriptor,
                "ResetRequest" to ResetRequest.serializer().descriptor,
                "AddressCodeRequest" to AddressCodeRequest.serializer().descriptor,
                "PasswordRequest" to PasswordRequest.serializer().descriptor,
                "SecondFactorRequest" to SecondFactorRequest.serializer().descriptor,
                "PasskeyAnswer" to PasskeyAnswer.serializer().descriptor,
                "MfaTokenRequest" to MfaTokenRequest.serializer().descriptor,
                "PasskeySignInRequest" to PasskeySignInRequest.serializer().descriptor,
                "PasskeyRegistrationRequest" to PasskeyRegistrationRequest.serializer().descriptor,
                "RenameRequest" to RenameRequest.serializer().descriptor,
                "CodeRequest" to CodeRequest.serializer().descriptor,
                // The library and lists.
                "LibraryEntry" to LibraryEntry.serializer().descriptor,
                "LibraryEntryChange" to LibraryEntryChange.serializer().descriptor,
                "GameRelease" to GameRelease.serializer().descriptor,
                "LibraryGame" to LibraryGame.serializer().descriptor,
                "LibraryList" to LibraryList.serializer().descriptor,
                "OverviewList" to OverviewList.serializer().descriptor,
                "ListItem" to ListItem.serializer().descriptor,
                "StatusCounts" to StatusCounts.serializer().descriptor,
                "LibraryLimits" to LibraryLimits.serializer().descriptor,
                "LibraryOverview" to LibraryOverview.serializer().descriptor,
                "ShelfItem" to ShelfItem.serializer().descriptor,
                "ShelfPage" to ShelfPage.serializer().descriptor,
                "ListGame" to ListGame.serializer().descriptor,
                "ListGamesPage" to ListGamesPage.serializer().descriptor,
                "GameStateEntry" to GameStateEntry.serializer().descriptor,
                "GameState" to GameState.serializer().descriptor,
                "ListGameAdded" to ListGameAdded.serializer().descriptor,
                "LibraryChanges" to LibraryChanges.serializer().descriptor,
                "NewList" to NewList.serializer().descriptor,
                "ListChange" to ListChange.serializer().descriptor,
                "AddListGame" to AddListGame.serializer().descriptor,
                "SyncChange" to SyncChange.serializer().descriptor,
                "SyncRequest" to SyncRequest.serializer().descriptor,
                "SyncChangeResult" to SyncChangeResult.serializer().descriptor,
                "SyncResponse" to SyncResponse.serializer().descriptor,
            ) + profileModels() + importModels()
        assertEquals(models.keys.toSortedSet(), contract.schemas.keys.toSortedSet())
        models.forEach { (name, descriptor) ->
            val fields = (0 until descriptor.elementsCount).map(descriptor::getElementName)
            assertEquals(fields.toSortedSet(), contract.propertyNames(name).toSortedSet(), name)
        }
    }

    // Adding many games at once.
    private fun importModels(): Map<String, SerialDescriptor> =
        mapOf(
            "ImportAnswer" to ImportAnswer.serializer().descriptor,
            "ImportLimits" to ImportLimits.serializer().descriptor,
            "ImportMatch" to ImportMatch.serializer().descriptor,
            "ImportMatchAnswer" to ImportMatchAnswer.serializer().descriptor,
            "ImportMatchRequest" to ImportMatchRequest.serializer().descriptor,
            "ImportMatchRow" to ImportMatchRow.serializer().descriptor,
            "ImportRecord" to ImportRecord.serializer().descriptor,
            "ImportRequest" to ImportRequest.serializer().descriptor,
            "ImportRow" to ImportRow.serializer().descriptor,
            "ImportRowResult" to ImportRowResult.serializer().descriptor,
            "ImportSourceState" to ImportSourceState.serializer().descriptor,
            "ImportSources" to ImportSources.serializer().descriptor,
            "ImportUndo" to ImportUndo.serializer().descriptor,
            "ImportUndoRequest" to ImportUndoRequest.serializer().descriptor,
            "KeptGame" to KeptGame.serializer().descriptor,
            "RecentImport" to RecentImport.serializer().descriptor,
            "ImportsInfo" to ImportsInfo.serializer().descriptor,
            "LibraryStanding" to LibraryStanding.serializer().descriptor,
            "OwnedCopy" to OwnedCopy.serializer().descriptor,
            "StandingsAnswer" to StandingsAnswer.serializer().descriptor,
            "StandingsRequest" to StandingsRequest.serializer().descriptor,
        )

    // The player's own settings and anyone's public profile.
    private fun profileModels(): Map<String, SerialDescriptor> =
        mapOf(
            "MyProfile" to MyProfile.serializer().descriptor,
            "ProfileChange" to ProfileChange.serializer().descriptor,
            "PublicProfile" to PublicProfile.serializer().descriptor,
            "PublicGame" to PublicGame.serializer().descriptor,
            "PublicGamesPage" to PublicGamesPage.serializer().descriptor,
            "PublicList" to PublicList.serializer().descriptor,
            "PublicListCard" to PublicListCard.serializer().descriptor,
            "PublicListsPage" to PublicListsPage.serializer().descriptor,
            "PublicListPage" to PublicListPage.serializer().descriptor,
        )

    @Test
    fun gameKindsMatchTheContract() {
        val clientKinds = GameKind.entries.map { it.apiName }.toSortedSet()
        for (schema in listOf("GameItem", "FamilyGame")) {
            val kind =
                contract.schemas
                    .getValue(schema)
                    .getValue("properties")
                    .jsonObject
                    .getValue("kind")
                    .jsonObject
            val contractKinds = kind.getValue(EXTENSIBLE_ENUM).jsonArray.map { it.jsonPrimitive.content }
            assertEquals(clientKinds, contractKinds.toSortedSet(), "$schema.kind")
        }
    }

    @Test
    fun providersMatchTheContract() {
        val clientProviders = NativeProvider.entries.map { it.path }.toSortedSet()
        val templated = contract.operations.filter { "{provider}" in it.path }
        assertEquals(4, templated.size)
        templated.forEach { operation ->
            val provider = operation.parameters.single { it.name == "provider" }
            val contractProviders =
                provider.schema
                    .getValue("enum")
                    .jsonArray
                    .map { it.jsonPrimitive.content }
            assertEquals(clientProviders, contractProviders.toSortedSet(), operation.id)
        }
    }

    @Test
    fun minimumBackendVersionIsMajorMinorPatch() {
        val minimum =
            contract.document
                .getValue("info")
                .jsonObject[MIN_BACKEND_VERSION]
                ?.jsonPrimitive
        assertTrue(
            minimum != null && minimum.isString && Regex("""\d+\.\d+\.\d+""").matches(minimum.content),
            "info.$MIN_BACKEND_VERSION must be a MAJOR.MINOR.PATCH string, not $minimum",
        )
    }

    @Test
    fun listTextLimitsAreTheContractsMaxLength() {
        fun maxLength(
            schema: String,
            vararg property: String,
        ): Int? {
            val leaf =
                property.fold(contract.schemas.getValue(schema)) { parent, name ->
                    parent
                        .getValue("properties")
                        .jsonObject
                        .getValue(name)
                        .jsonObject
                }
            return leaf["maxLength"]?.jsonPrimitive?.content?.toInt()
        }
        assertEquals(
            List(3) { LibraryRules.MAX_NAME_LENGTH },
            listOf(
                maxLength("NewList", "name"),
                maxLength("ListChange", "name"),
                maxLength("SyncChange", "fields", "name"),
            ),
        )
        assertEquals(
            List(3) { LibraryRules.MAX_DESCRIPTION_LENGTH },
            listOf(
                maxLength("NewList", "description"),
                maxLength("ListChange", "description"),
                maxLength("SyncChange", "fields", "description"),
            ),
        )
    }
}
