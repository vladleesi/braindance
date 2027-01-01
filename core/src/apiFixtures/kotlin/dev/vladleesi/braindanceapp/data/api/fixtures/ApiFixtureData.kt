// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.api.fixtures

import dev.vladleesi.braindanceapp.data.api.backendJson
import dev.vladleesi.braindanceapp.data.games.Cover
import dev.vladleesi.braindanceapp.data.games.FamilyGame
import dev.vladleesi.braindanceapp.data.games.GameFamily
import dev.vladleesi.braindanceapp.data.games.GameItem
import dev.vladleesi.braindanceapp.data.games.GameKind
import dev.vladleesi.braindanceapp.data.games.GameRating
import dev.vladleesi.braindanceapp.data.games.GamingEvent
import dev.vladleesi.braindanceapp.data.games.Genre
import dev.vladleesi.braindanceapp.data.games.HomeRepo
import dev.vladleesi.braindanceapp.data.games.NamedItem
import dev.vladleesi.braindanceapp.data.games.Platform
import dev.vladleesi.braindanceapp.data.games.ReleaseDate
import dev.vladleesi.braindanceapp.data.games.Screenshot
import dev.vladleesi.braindanceapp.data.games.SimilarGame
import dev.vladleesi.braindanceapp.data.games.TimeToBeat
import dev.vladleesi.braindanceapp.data.games.TopGamesResponse
import dev.vladleesi.braindanceapp.data.games.TrendingGameItem
import dev.vladleesi.braindanceapp.data.games.Video
import dev.vladleesi.braindanceapp.data.games.WebsiteType
import dev.vladleesi.braindanceapp.data.games.Websites
import dev.vladleesi.braindanceapp.data.giveaways.GiveawayResponse
import dev.vladleesi.braindanceapp.data.videos.ChannelVideo
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * Synthetic sample responses, encoded once. Every name and text is invented, images come from [FixtureImages], and
 * external links point to the reserved example.com domain, so fixtures hold no third-party data.
 */
internal object ApiFixtureData {
    private val games: List<GameItem> by lazy { gameNames.mapIndexed(::sampleGame) }

    // Only search finds these, so a broad search has several pages while the feeds stay as they are.
    private val searchOnlyGames: List<GameItem> by lazy {
        List(SEARCH_ONLY_COUNT) { index ->
            sampleGame(gameNames.size + index, "Sample Series Game ${index + 1}")
        }
    }
    private val gamesById: Map<Int, GameItem> by lazy {
        (games + searchOnlyGames).associateBy { game -> game.id ?: 0 }
    }
    private val giveaways: List<GiveawayResponse> by lazy { giveawayTitles.mapIndexed(::sampleGiveaway) }

    private val trending: List<TrendingGameItem> by lazy {
        games.take(TRENDING_COUNT).mapIndexed { index, game ->
            val reason = trendingReasons[index % trendingReasons.size]
            TrendingGameItem(
                id = game.id ?: 0,
                name = game.name,
                cover = game.cover,
                reason = reason,
                platform = if (reason == "new_platform") "Switch 2" else null,
                hasBackdrop = game.sampleBackdrop() != null,
                status = game.cardStatus(),
            )
        }
    }

    /** Page [page] (1-based) of the trending feed at the API's default page size; past the end it is empty. */
    fun trendingJson(page: Int): String =
        backendJson.encodeToString(
            trending.drop((page - 1) * HomeRepo.POPULAR_PAGE_SIZE).take(HomeRepo.POPULAR_PAGE_SIZE),
        )

    // The anticipated feed sends compact cards: ID, name, cover, and what the game's page opens with.
    private val anticipated: List<GameItem> by lazy {
        games.drop(ANTICIPATED_OFFSET).map { game -> game.card() }
    }

    // Popular of all time, Top games of the year, and Releasing this week send compact cards like Most Anticipated.
    // All time pages through more games than the other feeds, which includes the games only search finds.
    private val allTime: List<GameItem> by lazy {
        (games + searchOnlyGames).map { game -> game.card() }
    }

    /** Page [page] (1-based) of [pageSize] games of Popular of all time; past the end it is empty. */
    fun allTimeJson(
        page: Int,
        pageSize: Int = HomeRepo.ALL_TIME_PAGE_SIZE,
    ): String = backendJson.encodeToString(allTime.drop((page - 1) * pageSize).take(pageSize))

    /** The ten best rated games of the current UTC year, best first. */
    val topOfYearJson: String get() {
        val year =
            Clock.System
                .now()
                .toLocalDateTime(TimeZone.UTC)
                .year
        val topGames = games.drop(TOP_OF_YEAR_OFFSET).take(TOP_OF_YEAR_COUNT)
        return backendJson.encodeToString(
            TopGamesResponse(year, topGames.map { game -> game.card() }),
        )
    }

    /**
     * Games with a first release day around the device's date, most followed first, like the API's UTC span from
     * yesterday to a week from today: two days fall outside the next seven, so clients must choose. A release day is
     * midnight UTC of that date.
     */
    val thisWeekJson: String get() {
        val today =
            Clock.System
                .now()
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .date
        val cards =
            WEEK_RELEASE_OFFSETS.mapIndexed { index, offset ->
                val game = games[index]
                val releaseDay = today.plus(offset, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC).epochSeconds
                game.card().copy(firstReleaseDate = releaseDay)
            }
        return backendJson.encodeToString(cards)
    }

    private val hour = 1.hours.inWholeSeconds
    private val day = 1.days.inWholeSeconds
    private const val LIVE_EVENT_ID = 1
    private const val PAST_EVENT_ID = 3

    val eventsJson: String get() {
        val now = Clock.System.now().epochSeconds
        return backendJson.encodeToString(
            listOf(
                GamingEvent(
                    LIVE_EVENT_ID,
                    "Sample Live Showcase",
                    now - hour,
                    now + hour,
                    games.first().cover,
                    "https://example.com/show",
                    2,
                ),
                GamingEvent(2, "Sample Upcoming Show", now + day, gameCount = 0),
                GamingEvent(
                    PAST_EVENT_ID,
                    "Sample Past Showcase",
                    now - day,
                    now - 2 * hour,
                    games.last().cover,
                    gameCount = 2,
                ),
            ),
        )
    }

    fun eventGamesJson(id: Int): String =
        backendJson.encodeToString(if (id == LIVE_EVENT_ID || id == PAST_EVENT_ID) anticipated.take(2) else emptyList())

    val giveawaysJson: String by lazy { backendJson.encodeToString(giveaways) }

    /** The channel's newest video. Its ID is made up, so YouTube has no still for it: the web build draws one. */
    val latestVideoJson: String by lazy {
        backendJson.encodeToString(listOf(ChannelVideo(id = "fxchannel01", title = "Sample channel video: a roundup")))
    }

    /** Page [page] (1-based) of [pageSize] anticipated games; past the end it is empty. */
    fun anticipatedJson(
        pageSize: Int,
        page: Int = 1,
    ): String = backendJson.encodeToString(anticipated.drop((page - 1) * pageSize).take(pageSize))

    /**
     * Like the API, an unknown ID is an empty list. Every game names its family; Sample Game One has an edition, an
     * update, an expansion, a remaster, and a bundle with Sample Game Two, and each member answers as the API does.
     */
    fun gameDetailsJson(id: Int): String {
        val member = familyMembers[id]
        val details =
            when {
                id == ADULT_GAME_ID -> adultGame()
                gamesById[id] != null -> asCanonical(checkNotNull(gamesById[id]))
                member == null -> null
                member.kind == GameKind.EDITION || member.kind == GameKind.UPDATE -> {
                    val base = asCanonical(checkNotNull(gamesById[FIRST_GAME_ID]))
                    member.copy(
                        canonicalId = FIRST_GAME_ID,
                        canonical = base.copy(family = null, backdrop = null),
                        family = base.family,
                        backdrop = member.sampleBackdrop() ?: base.backdrop,
                    )
                }
                else -> member.copy(canonicalId = id, family = memberFamily(member), backdrop = member.sampleBackdrop())
            }
        return backendJson.encodeToString(listOfNotNull(details))
    }

    /** An adult game as the API sends one opened by ID: facts only, no images or text, and nothing related. */
    private fun adultGame() =
        GameItem(
            cover = null,
            firstReleaseDate = SAMPLE_RELEASE_DATE,
            genres = listOf(Genre(id = 13, name = "Simulator")),
            id = ADULT_GAME_ID,
            name = "Sample Adult Game",
            platforms = listOf(Platform(id = 6, name = "PC (Microsoft Windows)")),
            releaseDates = null,
            screenshots = null,
            websites = null,
            summary = null,
            storyline = null,
            videos = null,
            kind = GameKind.GAME,
            canonicalId = ADULT_GAME_ID,
            family =
                GameFamily(
                    variants = emptyList(),
                    extras = emptyList(),
                    otherVersions = emptyList(),
                    includedIn = emptyList(),
                    contents = emptyList(),
                ),
            adult = true,
        )

    private val familyMembers: Map<Int, GameItem> by lazy {
        val base = gameNames.first()
        listOf(
            familyMember(EDITION_ID, "$base: Deluxe Edition", GameKind.EDITION),
            familyMember(UPDATE_ID, "$base - Free Next-Gen Update", GameKind.UPDATE),
            familyMember(EXPANSION_ID, "$base: Sample Expansion", GameKind.EXPANSION),
            familyMember(REMASTER_ID, "$base Remastered", GameKind.REMASTER),
            familyMember(BUNDLE_ID, "$base + Two Bundle", GameKind.BUNDLE),
        ).associateBy { member -> member.id ?: 0 }
    }

    /** A game of its own, with its family as the API sends it. */
    private fun asCanonical(game: GameItem): GameItem {
        val id = game.id ?: 0
        val members = if (id == FIRST_GAME_ID) familyMembers.values.toList() else emptyList()

        fun ofKind(vararg kinds: GameKind) =
            members.filter { it.kind in kinds }.map { it.toFamilyGame(labelled = true) }
        val bundles =
            if (id == FIRST_GAME_ID || id == FIRST_GAME_ID + 1) {
                listOfNotNull(familyMembers[BUNDLE_ID]?.toFamilyGame(labelled = false))
            } else {
                emptyList()
            }
        val details = if (id == FIRST_GAME_ID) game.withSampleMetadata() else game
        return details.copy(
            kind = GameKind.GAME,
            canonicalId = id,
            backdrop = game.sampleBackdrop(),
            family =
                GameFamily(
                    variants = ofKind(GameKind.EDITION, GameKind.UPDATE),
                    extras = ofKind(GameKind.EXPANSION),
                    otherVersions = ofKind(GameKind.REMASTER),
                    includedIn = bundles,
                    contents = emptyList(),
                ),
        )
    }

    /** The family of an expansion, remaster, or bundle, each a game of its own. */
    private fun memberFamily(member: GameItem): GameFamily {
        val base = checkNotNull(gamesById[FIRST_GAME_ID])
        val contents =
            if (member.id == BUNDLE_ID) {
                listOfNotNull(gamesById[FIRST_GAME_ID], gamesById[FIRST_GAME_ID + 1]).map { game ->
                    game.copy(kind = GameKind.GAME).toFamilyGame(labelled = false)
                }
            } else {
                emptyList()
            }
        return GameFamily(
            parent = base.copy(kind = GameKind.GAME).toFamilyGame(labelled = false).takeIf { member.id != BUNDLE_ID },
            variants = emptyList(),
            extras = emptyList(),
            otherVersions = emptyList(),
            includedIn = emptyList(),
            contents = contents,
        )
    }

    /** A family card; [labelled] cards name the entry without the base game's name, as the API does. */
    private fun GameItem.toFamilyGame(labelled: Boolean) =
        FamilyGame(
            id = id,
            name = name,
            kind = kind,
            label =
                name
                    ?.removePrefix(gameNames.first())
                    ?.trimStart(' ', ':', '-')
                    ?.takeIf { labelled && it.isNotEmpty() && it != name },
            cover = cover,
            firstReleaseDate = firstReleaseDate,
            hasBackdrop = sampleBackdrop() != null,
            status = cardStatus(),
        )

    /** Like the API, null for a game it does not know, which answers 404. A known game may have no recommendations. */
    fun recommendationsJsonOrNull(id: Int): String? {
        if (id !in gamesById && id !in familyMembers && id != ADULT_GAME_ID) return null
        val similar =
            if (id in gamesById) {
                games
                    .filter { game -> game.id != id }
                    .shuffled(Random(id))
                    .take(RECOMMENDATION_COUNT)
                    .map { game ->
                        SimilarGame(
                            cover = game.cover,
                            id = game.id,
                            name = game.name,
                            hasBackdrop = game.sampleBackdrop() != null,
                            status = game.cardStatus(),
                        )
                    }
            } else {
                emptyList()
            }
        return backendJson.encodeToString(similar)
    }

    /**
     * Like the API, a page of compact cards whose names contain every word of [query] (from SearchQuery.normalize),
     * with names that start with the query first; a page past the end is empty.
     */
    fun searchJson(
        query: String,
        page: Int,
        pageSize: Int,
    ): String {
        val words = query.split(' ')
        val matches =
            (games + searchOnlyGames)
                .filter { game ->
                    words.all { word ->
                        game.name
                            .orEmpty()
                            .lowercase()
                            .contains(word)
                    }
                }.sortedByDescending { game ->
                    game.name
                        .orEmpty()
                        .lowercase()
                        .startsWith(query)
                }
        val cards =
            matches
                .drop((page - 1) * pageSize)
                .take(pageSize)
                .map { game ->
                    game.card().copy(firstReleaseDate = game.firstReleaseDate)
                }
        return backendJson.encodeToString(cards)
    }

    /** Up to 24 cards, a different run of the sample games for each platform. Null for any other platform. */
    fun popularByPlatformJsonOrNull(platform: String): String? {
        val offset = popularPlatforms.indexOf(platform)
        if (offset < 0) return null
        val cards = games.drop(offset).take(POPULAR_BY_PLATFORM_COUNT)
        return backendJson.encodeToString(cards.map { game -> game.card() })
    }

    fun giveawayJsonOrNull(id: Int): String? =
        giveaways.firstOrNull { giveaway -> giveaway.id == id }?.let(backendJson::encodeToString)
}

private const val FIRST_GAME_ID = 101
private const val SAMPLE_STATUS = "early_access"

// Sample Game One's family, with IDs outside the sample games' range.
private const val FAMILY_FIRST_ID = 801
private const val EDITION_ID = FAMILY_FIRST_ID
private const val UPDATE_ID = FAMILY_FIRST_ID + 1
private const val EXPANSION_ID = FAMILY_FIRST_ID + 2
private const val REMASTER_ID = FAMILY_FIRST_ID + 3
private const val BUNDLE_ID = FAMILY_FIRST_ID + 4

// Opened only by ID, as an adult game is reachable only through a link.
private const val ADULT_GAME_ID = 901
private const val SAMPLE_RELEASE_DATE = 1_698_451_200L
private const val FIRST_GIVEAWAY_ID = 501
private const val TRENDING_COUNT = 8
private const val ANTICIPATED_OFFSET = 4
private const val TOP_OF_YEAR_OFFSET = 1
private const val TOP_OF_YEAR_COUNT = 10

// Days from today: yesterday and a week from today are outside the device's week, and two games share a day.
private const val YESTERDAY = -1
private const val TODAY = 0
private const val TOMORROW = 1
private const val AFTER_TOMORROW = 2
private const val IN_FOUR_DAYS = 4
private const val LAST_DAY_OF_WEEK = 6
private const val IN_A_WEEK = 7
private val WEEK_RELEASE_OFFSETS =
    listOf(YESTERDAY, TODAY, TODAY, TOMORROW, AFTER_TOMORROW, IN_FOUR_DAYS, LAST_DAY_OF_WEEK, IN_A_WEEK)
private const val RECOMMENDATION_COUNT = 6
private const val SEARCH_ONLY_COUNT = 40
private const val NO_COVER_INDEX = 9
private const val FIRST_RELEASE_SECONDS = 1_773_273_600L // Mar 12, 2026
private const val RELEASE_STEP_SECONDS = 41L * 24 * 60 * 60
private const val EXAMPLE_URL = "https://example.com"
private const val SUMMARY_FILLER = "Its text only fills the summary. "
private const val MEDIA_PATTERN = 3
private const val NO_MEDIA_REMAINDER = 2
private const val LARGE_GALLERY_VIDEOS = 2
private const val LARGE_GALLERY_SCREENSHOTS = 12
private const val SMALL_GALLERY_SCREENSHOTS = 3
private const val MEDIA_ID_STRIDE = 100
private const val VIDEO_ID_GAME_DIGITS = 6

private val gameNames =
    listOf(
        "Sample Game One",
        "Sample Game Two",
        "Sample Game Three",
        "Sample Game Four",
        "Sample Game Five",
        "Sample Game Six",
        "Sample Game Seven",
        "Sample Game Eight",
        "Sample Game Nine",
        "Sample Game Ten Without a Cover",
        "Sample Game Eleven",
        "Sample Game With a Deliberately Long Title to Check How Cards Wrap and Truncate Text",
    )

private val popularPlatforms = listOf("playstation", "xbox", "switch", "pc")
private const val POPULAR_BY_PLATFORM_COUNT = 24

// Every reason the cards label, plus one unknown reason and none, which show no label.
private val trendingReasons = listOf("new_release", "full_release", "showcased", "new_platform", "anniversary", null)

private val genres =
    listOf(
        Genre(id = 31, name = "Adventure"),
        Genre(id = 12, name = "Role-playing (RPG)"),
        Genre(id = 5, name = "Shooter"),
        Genre(id = 15, name = "Strategy"),
        Genre(id = 32, name = "Indie"),
        Genre(id = 9, name = "Puzzle"),
    )

// Names chosen to reach every platform icon.
private val platforms =
    listOf(
        "PC (Microsoft Windows)",
        "PlayStation 5",
        "Xbox Series X|S",
        "Nintendo Switch",
        "Apple macOS",
        "iOS",
        "Android",
        "Linux",
    ).mapIndexed { index, name -> Platform(id = index + 1, name = name) }

private val storeTypes =
    listOf(
        WebsiteType.STEAM,
        WebsiteType.GOG,
        WebsiteType.EPIC_GAMES,
        WebsiteType.PLAYSTATION,
        WebsiteType.XBOX,
        WebsiteType.NINTENDO,
        WebsiteType.OFFICIAL,
    )

private val sampleWebsiteTypes = listOf(WebsiteType.OFFICIAL, WebsiteType.DISCORD, WebsiteType.REDDIT)

private val giveawayTitles =
    listOf(
        "Sample Giveaway: Game Key",
        "Sample Giveaway: Bonus Pack",
        "Sample Giveaway: Early Access",
        "Sample Giveaway: Mobile Bundle",
        "Sample Giveaway: Console Add-on",
        "Sample Giveaway With a Long Title to Check Wrapping",
    )

/** Like the API for a game without key art: its first still screenshot, only in game details. */
private fun GameItem.sampleBackdrop(): Cover? =
    screenshots
        ?.firstOrNull { it.animated != true && !it.url.isNullOrBlank() }
        ?.let { Cover(id = it.id, url = it.url) }

/** The status its page shows: that of Sample Game One, which its editions and updates have too. */
private fun GameItem.cardStatus(): String? =
    SAMPLE_STATUS.takeIf { id == FIRST_GAME_ID || kind == GameKind.EDITION || kind == GameKind.UPDATE }

/** A card as the API's lists send it, which says whether the game's page has a picture. */
private fun GameItem.card(): GameItem =
    compactGame(id, name, cover).copy(hasBackdrop = sampleBackdrop() != null, status = cardStatus())

private fun sampleGame(
    index: Int,
    name: String,
): GameItem {
    val id = FIRST_GAME_ID + index
    val releaseSeconds = FIRST_RELEASE_SECONDS + index * RELEASE_STEP_SECONDS
    val websites =
        buildList {
            repeat(index % storeTypes.size + 1) { offset ->
                val type = storeTypes[(index + offset) % storeTypes.size]
                add(
                    Websites(
                        id = id * 10 + offset,
                        url = "$EXAMPLE_URL/stores/${type.name.lowercase()}/$id",
                        type = type,
                    ),
                )
            }
            if (id == FIRST_GAME_ID) {
                sampleWebsiteTypes.forEachIndexed { offset, type ->
                    add(
                        Websites(
                            id = id * 10 + storeTypes.size + offset,
                            url = "$EXAMPLE_URL/websites/${type.name.lowercase()}/$id",
                            type = type,
                        ),
                    )
                }
            }
        }
    return GameItem(
        cover = if (index == NO_COVER_INDEX) null else sampleCover(id),
        firstReleaseDate = releaseSeconds,
        genres = listOf(genres[index % genres.size], genres[(index + 2) % genres.size]),
        id = id,
        name = name,
        platforms = List(index % platforms.size + 1) { offset -> platforms[(index + offset) % platforms.size] },
        // Some games have no human-readable date, so the app formats first_release_date instead.
        releaseDates = if (index % 3 == 0) null else listOf(ReleaseDate(id = id, human = "Q${index % 4 + 1} 2027")),
        screenshots = sampleScreenshots(id, index),
        websites = websites,
        summary = "Sample data for developer builds; this game does not exist. " + SUMMARY_FILLER.repeat(index + 1),
        storyline = if (index % 2 == 0) "A sample storyline that exists only to fill this section." else null,
        videos = sampleVideos(id, index),
    )
}

/*
 * Media for the details gallery. Sample Game One has a large gallery, every third game has none, so the section is
 * hidden, and the rest have a few screenshots, some with a video. Screenshots are the offline sample images, which are
 * 3:4, so the preview shows them fitted. Video IDs are well-formed but fake: their YouTube thumbnails get 404 from the
 * fixture engine, which shows the gallery's failed-image state, and play opens YouTube's "video unavailable" page.
 */
private fun sampleScreenshots(
    gameId: Int,
    index: Int,
): List<Screenshot>? {
    val count =
        when {
            index == 0 -> LARGE_GALLERY_SCREENSHOTS
            index % MEDIA_PATTERN == NO_MEDIA_REMAINDER -> return null
            else -> SMALL_GALLERY_SCREENSHOTS
        }
    return List(count) { offset ->
        val number = gameId * MEDIA_ID_STRIDE + offset
        Screenshot(
            animated = false,
            id = number,
            url = "//$API_FIXTURES_HOST/igdb/image/upload/t_thumb/screenshot-$number.jpg",
        )
    }
}

private fun sampleVideos(
    gameId: Int,
    index: Int,
): List<Video>? {
    val count =
        when {
            index == 0 -> LARGE_GALLERY_VIDEOS
            index % MEDIA_PATTERN == 0 -> 1
            else -> return null
        }
    // 11 characters, as YouTube IDs have: "fx", the game ID, "v", and the video's number.
    val game = gameId.toString().padStart(VIDEO_ID_GAME_DIGITS, '0')
    return List(count) { offset ->
        Video(
            id = gameId * MEDIA_ID_STRIDE + offset,
            videoId = "fx${game}v${(offset + 1).toString().padStart(2, '0')}",
        )
    }
}

// The API sends protocol-relative IGDB URLs at t_thumb size; the app derives the size it shows.
private fun sampleCover(gameId: Int) =
    Cover(id = gameId, url = "//$API_FIXTURES_HOST/igdb/image/upload/t_thumb/cover-$gameId.jpg")

private fun compactGame(
    id: Int?,
    name: String?,
    cover: Cover?,
) = GameItem(
    cover = cover,
    firstReleaseDate = null,
    genres = null,
    id = id,
    name = name,
    platforms = null,
    releaseDates = null,
    screenshots = null,
    websites = null,
    summary = null,
    storyline = null,
    videos = null,
)

private val giveawayTypes = listOf("Game", "DLC", "Early Access")
private val giveawayPlatforms =
    listOf("PC, Steam", "PC, Epic Games Store", "PS5", "Android, iOS", "Xbox Series X|S", "PC, GOG")

private fun sampleGiveaway(
    index: Int,
    title: String,
): GiveawayResponse {
    val id = FIRST_GIVEAWAY_ID + index
    val image = "$API_FIXTURES_BASE_URL/images/giveaway-$id.png"
    val link = "$EXAMPLE_URL/giveaways/$id"
    return GiveawayResponse(
        id = id,
        title = title,
        // GamerPower sends "N/A" for an unknown worth and end date; the app hides both.
        worth = if (index % 3 == 2) "N/A" else "\$${index * 5 + 4}.99",
        thumbnail = image,
        image = image,
        description = "Sample giveaway for developer builds. Nothing here can be claimed.",
        instructions = "1. This is sample data.\n2. The claim link opens example.com.",
        openGiveawayUrl = link,
        publishedDate = "2026-11-01 10:00:00",
        type = giveawayTypes[index % giveawayTypes.size],
        platforms = giveawayPlatforms[index % giveawayPlatforms.size],
        endDate = if (index % 3 == 2) "N/A" else "2099-12-31 23:59:00",
        users = (index + 1) * 1_250,
        status = "Active",
        gamerpowerUrl = link,
        openGiveaway = link,
    )
}

private fun familyMember(
    id: Int,
    name: String,
    kind: GameKind,
) = compactGame(id, name, sampleCover(id)).copy(
    firstReleaseDate = FIRST_RELEASE_SECONDS + (id - FAMILY_FIRST_ID + 1) * RELEASE_STEP_SECONDS,
    summary = "Sample data for developer builds; this ${kind.apiName.replace('_', ' ')} does not exist.",
    kind = kind,
)

// Synthetic API examples with representative IDs, scores, vote counts, and play times.
@Suppress("MagicNumber")
private fun GameItem.withSampleMetadata() =
    copy(
        developers = listOf(NamedItem(1, "Sample Studio")),
        publishers = listOf(NamedItem(2, "Sample Publisher")),
        themes = listOf(NamedItem(3, "Fantasy")),
        gameModes = listOf(NamedItem(4, "Single player")),
        playerPerspectives = listOf(NamedItem(5, "Third person")),
        series = listOf(NamedItem(6, "Sample Series")),
        criticRating = GameRating(83, 8),
        userRating = GameRating(90, 15),
        timeToBeat = TimeToBeat(7200, null, 14400, 4),
        status = SAMPLE_STATUS,
    )
