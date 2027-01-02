// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.fixtures

import dev.vladleesi.braindanceapp.data.config.ApiConfig
import dev.vladleesi.braindanceapp.data.games.GameSearchRepo
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.games.SearchQuery
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The API and image host of fixture builds. The reserved `.invalid` domain never resolves. */
internal const val API_FIXTURES_HOST = "fixtures.invalid"

/** Matches the BACKEND_BASE_URL that the shared build sets when API_FIXTURES=true. */
internal const val API_FIXTURES_BASE_URL = "https://$API_FIXTURES_HOST"

/**
 * Answers the Braindance API and its image requests from [ApiFixtureData], so developer builds run without an API or
 * network access. Requests for any other host get 404 instead of reaching the network.
 */
internal fun createApiFixtureEngine(dispatcher: CoroutineDispatcher = Dispatchers.Default): HttpClientEngine =
    MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request -> respondFixture(request) }
        },
    )

private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
private val pngHeaders = headersOf(HttpHeaders.ContentType, ContentType.Image.PNG.toString())
private val giveawayPathPrefix = "${ApiConfig.Endpoints.GIVEAWAYS}/"
private const val PROFILES_PREFIX = "v1/profiles/"

private fun MockRequestHandleScope.respondFixture(request: HttpRequestData): HttpResponseData {
    if (request.url.host != API_FIXTURES_HOST) return respondError(HttpStatusCode.NotFound)
    if (request.method != HttpMethod.Get) return respondError(HttpStatusCode.MethodNotAllowed)
    val path = request.url.encodedPath.removePrefix("/")
    if (path.startsWith(PROFILES_PREFIX)) {
        return respondProfile(path.removePrefix(PROFILES_PREFIX), request.url.parameters)
    }
    val image = FixtureImages.pngOrNull(path) ?: return respondApi(path, request.url.parameters)
    return respond(image, HttpStatusCode.OK, pngHeaders)
}

/** Public profiles: one generic 404 for everything that is not available, as the API answers. */
private fun MockRequestHandleScope.respondProfile(
    path: String,
    parameters: Parameters,
): HttpResponseData =
    when (val answer = ProfileFixtureData.answer(path, parameters)) {
        is ProfileFixtureData.Answer.Json -> respond(answer.body, HttpStatusCode.OK, jsonHeaders)
        ProfileFixtureData.Answer.BadRequest -> respondProfileError(HttpStatusCode.BadRequest, "invalid_request")
        ProfileFixtureData.Answer.NotFound -> respondProfileError(HttpStatusCode.NotFound, "not_found")
        ProfileFixtureData.Answer.RateLimited ->
            respondProfileError(HttpStatusCode.TooManyRequests, "rate_limited", ProfileFixtureData.RETRY_AFTER_SECONDS)
        ProfileFixtureData.Answer.Busy ->
            respondProfileError(
                HttpStatusCode.ServiceUnavailable,
                "library_busy",
                ProfileFixtureData.RETRY_AFTER_SECONDS,
            )
    }

private fun MockRequestHandleScope.respondProfileError(
    status: HttpStatusCode,
    code: String,
    retryAfter: String? = null,
): HttpResponseData {
    val headers =
        if (retryAfter == null) {
            jsonHeaders
        } else {
            headersOf(
                HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                HttpHeaders.RetryAfter to listOf(retryAfter),
            )
        }
    val body = """{"error":{"code":"$code","message":"Not found","request_id":"fixture"}}"""
    return respond(body, status, headers)
}

/**
 * Follows docs/openapi.json: an invalid ID is 400, an unknown game's details an empty list, and an unknown game's
 * recommendations, an unknown giveaway, or a giveaway path that is not a positive ID 404.
 */
private fun MockRequestHandleScope.respondApi(
    path: String,
    parameters: Parameters,
): HttpResponseData {
    val json =
        when {
            path == ApiConfig.Endpoints.TRENDING -> trendingJsonOrNull(parameters)
            path == ApiConfig.Endpoints.ALL_TIME -> allTimeJsonOrNull(parameters)
            path == ApiConfig.Endpoints.TOP_OF_YEAR -> ApiFixtureData.topOfYearJson.takeIf { parameters.isEmpty() }
            path == ApiConfig.Endpoints.THIS_WEEK -> ApiFixtureData.thisWeekJson.takeIf { parameters.isEmpty() }
            path == ApiConfig.Endpoints.EVENTS -> ApiFixtureData.eventsJson.takeIf { parameters.names().isEmpty() }
            path == ApiConfig.Endpoints.EVENT_GAMES ->
                parameters
                    .takeIf { it.names() == setOf("id") && it.getAll("id")?.size == 1 }
                    ?.positiveIntOrNull("id")
                    ?.let(ApiFixtureData::eventGamesJson)
            path == ApiConfig.Endpoints.GIVEAWAYS -> ApiFixtureData.giveawaysJson
            path == ApiConfig.Endpoints.LATEST_VIDEO -> ApiFixtureData.latestVideoJson.takeIf { parameters.isEmpty() }
            path == ApiConfig.Endpoints.MOST_ANTICIPATED -> anticipatedJsonOrNull(parameters)
            path == ApiConfig.Endpoints.GAME_DETAILS ->
                parameters.positiveIntOrNull("id")?.let(ApiFixtureData::gameDetailsJson)
            path == ApiConfig.Endpoints.GAME_RECOMMENDATIONS -> {
                val id = parameters.positiveIntOrNull("id") ?: return respondError(HttpStatusCode.BadRequest)
                ApiFixtureData.recommendationsJsonOrNull(id) ?: return respondError(HttpStatusCode.NotFound)
            }
            path == ApiConfig.Endpoints.GAME_SEARCH -> searchJsonOrNull(parameters)
            path == ApiConfig.Endpoints.POPULAR ->
                parameters
                    .takeIf { it.names() == setOf(PLATFORM_PARAMETER) && it.getAll(PLATFORM_PARAMETER)?.size == 1 }
                    ?.get(PLATFORM_PARAMETER)
                    ?.let(ApiFixtureData::popularByPlatformJsonOrNull)
            path.startsWith(giveawayPathPrefix) -> {
                val id =
                    path.removePrefix(giveawayPathPrefix).toPositiveIntOrNull()
                        ?: return respondError(HttpStatusCode.NotFound)
                ApiFixtureData.giveawayJsonOrNull(id) ?: return respondError(HttpStatusCode.NotFound)
            }
            else -> return respondError(HttpStatusCode.NotFound)
        }
    return if (json == null) respondError(HttpStatusCode.BadRequest) else respond(json, HttpStatusCode.OK, jsonHeaders)
}

/** Follows the API's feed rules: an optional `page`, at the default page size, that starts within the ranked games. */
private fun trendingJsonOrNull(parameters: Parameters): String? {
    if (parameters.names().any { it != PAGE_PARAMETER }) return null
    val page = parameters[PAGE_PARAMETER]?.let { it.toPositiveIntOrNull() ?: return null } ?: 1
    if ((page - 1) * HomeRepo.POPULAR_PAGE_SIZE >= HomeRepo.POPULAR_MAX_GAMES) return null
    return ApiFixtureData.trendingJson(page)
}

/**
 * Follows the API's all-time rules: an optional `page` and `pageSize` (1 to 50, 20 without it), each given once, and a
 * page that starts within 100 games.
 */
private fun allTimeJsonOrNull(parameters: Parameters): String? {
    if (parameters.names().any { it != PAGE_PARAMETER && it != PAGE_SIZE_PARAMETER }) return null
    if (parameters.names().any { name -> parameters.getAll(name).orEmpty().size > 1 }) return null
    val page = parameters[PAGE_PARAMETER]?.let { it.toPositiveIntOrNull() ?: return null } ?: 1
    val pageSize =
        parameters[PAGE_SIZE_PARAMETER]
            ?.let { it.toPositiveIntOrNull()?.takeIf { size -> size <= MAX_PAGE_SIZE } ?: return null }
            ?: HomeRepo.ALL_TIME_PAGE_SIZE
    if ((page - 1) * pageSize >= HomeRepo.ALL_TIME_MAX_GAMES) return null
    return ApiFixtureData.allTimeJson(page, pageSize)
}

/**
 * Follows the API's Most Anticipated paging: pages after the first only at Home's page size, starting within the games
 * the API serves. Like earlier fixtures, the first page takes any `pageSize`, or every game without one, so tests can
 * list the whole feed.
 */
private fun anticipatedJsonOrNull(parameters: Parameters): String? {
    val pageSize =
        parameters[PAGE_SIZE_PARAMETER]?.let { it.toPositiveIntOrNull() ?: return null }
            ?: return ApiFixtureData.anticipatedJson(Int.MAX_VALUE)
    val page = parameters[PAGE_PARAMETER]?.let { it.toPositiveIntOrNull() ?: return null } ?: 1
    val laterPageValid =
        pageSize == HomeRepo.ANTICIPATED_PAGE_SIZE && (page - 1) * pageSize < HomeRepo.ANTICIPATED_MAX_GAMES
    return if (page == 1 || laterPageValid) ApiFixtureData.anticipatedJson(pageSize, page) else null
}

/** Follows the API's search rules: a valid query, `pageSize` up to 50, and pages that start within 200 results. */
private fun searchJsonOrNull(parameters: Parameters): String? {
    val query = parameters["q"]?.let(SearchQuery::normalize) ?: return null
    val page = parameters[PAGE_PARAMETER]?.toPositiveIntOrNull() ?: return null
    val pageSize = parameters[PAGE_SIZE_PARAMETER]?.toPositiveIntOrNull()?.takeIf { it <= MAX_PAGE_SIZE } ?: return null
    if ((page - 1) * pageSize >= GameSearchRepo.MAX_RESULTS) return null
    return ApiFixtureData.searchJson(query, page, pageSize)
}

private const val MAX_PAGE_SIZE = 50
private const val PAGE_PARAMETER = "page"
private const val PAGE_SIZE_PARAMETER = "pageSize"
private const val PLATFORM_PARAMETER = "platform"

private fun Parameters.positiveIntOrNull(name: String): Int? = get(name)?.toPositiveIntOrNull()

private fun String.toPositiveIntOrNull(): Int? = toIntOrNull()?.takeIf { it > 0 }
