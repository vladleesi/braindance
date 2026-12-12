// SPDX-License-Identifier: MPL-2.0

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
import dev.vladleesi.braindanceapp.data.models.games.Cover
import dev.vladleesi.braindanceapp.data.models.games.FamilyGame
import dev.vladleesi.braindanceapp.data.models.games.GameFamily
import dev.vladleesi.braindanceapp.data.models.games.GameItem
import dev.vladleesi.braindanceapp.data.models.games.GameKind
import dev.vladleesi.braindanceapp.data.models.games.GameRating
import dev.vladleesi.braindanceapp.data.models.games.GamingEvent
import dev.vladleesi.braindanceapp.data.models.games.Genre
import dev.vladleesi.braindanceapp.data.models.games.NamedItem
import dev.vladleesi.braindanceapp.data.models.games.Platform
import dev.vladleesi.braindanceapp.data.models.games.ReleaseDate
import dev.vladleesi.braindanceapp.data.models.games.Screenshot
import dev.vladleesi.braindanceapp.data.models.games.SimilarGame
import dev.vladleesi.braindanceapp.data.models.games.TimeToBeat
import dev.vladleesi.braindanceapp.data.models.games.TopGamesResponse
import dev.vladleesi.braindanceapp.data.models.games.TrendingGameItem
import dev.vladleesi.braindanceapp.data.models.games.Video
import dev.vladleesi.braindanceapp.data.models.games.Websites
import dev.vladleesi.braindanceapp.data.models.giveaways.GiveawayResponse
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
            ).map { "/$it" }
        // GamerPowerRemote.giveaway appends the ID to the list path.
        val expected = endpoints + auth + templated + "/${ApiConfig.Endpoints.GIVEAWAYS}/{id}"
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
            )
        assertEquals(models.keys.toSortedSet(), contract.schemas.keys.toSortedSet())
        models.forEach { (name, descriptor) ->
            val fields = (0 until descriptor.elementsCount).map(descriptor::getElementName)
            assertEquals(fields.toSortedSet(), contract.propertyNames(name).toSortedSet(), name)
        }
    }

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
}
