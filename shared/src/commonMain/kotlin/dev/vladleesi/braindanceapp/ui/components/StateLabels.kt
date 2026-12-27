// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.about_complete
import dev.vladleesi.braindanceapp.resources.about_critic
import dev.vladleesi.braindanceapp.resources.about_developer
import dev.vladleesi.braindanceapp.resources.about_extra
import dev.vladleesi.braindanceapp.resources.about_main
import dev.vladleesi.braindanceapp.resources.about_modes
import dev.vladleesi.braindanceapp.resources.about_perspective
import dev.vladleesi.braindanceapp.resources.about_publisher
import dev.vladleesi.braindanceapp.resources.about_series
import dev.vladleesi.braindanceapp.resources.about_user
import dev.vladleesi.braindanceapp.resources.event_ended
import dev.vladleesi.braindanceapp.resources.event_future
import dev.vladleesi.braindanceapp.resources.event_live
import dev.vladleesi.braindanceapp.resources.game_website_bluesky
import dev.vladleesi.braindanceapp.resources.game_website_discord
import dev.vladleesi.braindanceapp.resources.game_website_facebook
import dev.vladleesi.braindanceapp.resources.game_website_fan_wiki
import dev.vladleesi.braindanceapp.resources.game_website_instagram
import dev.vladleesi.braindanceapp.resources.game_website_official
import dev.vladleesi.braindanceapp.resources.game_website_reddit
import dev.vladleesi.braindanceapp.resources.game_website_twitch
import dev.vladleesi.braindanceapp.resources.game_website_wikipedia
import dev.vladleesi.braindanceapp.resources.game_website_x
import dev.vladleesi.braindanceapp.resources.game_website_youtube
import dev.vladleesi.braindanceapp.resources.status_alpha
import dev.vladleesi.braindanceapp.resources.status_beta
import dev.vladleesi.braindanceapp.resources.status_cancelled
import dev.vladleesi.braindanceapp.resources.status_delisted
import dev.vladleesi.braindanceapp.resources.status_early_access
import dev.vladleesi.braindanceapp.resources.status_offline
import dev.vladleesi.braindanceapp.resources.status_rumored
import dev.vladleesi.braindanceapp.ui.events.EventStatus
import dev.vladleesi.braindanceapp.ui.game.FactLabel
import dev.vladleesi.braindanceapp.ui.game.GameBadge
import dev.vladleesi.braindanceapp.ui.game.GameFact
import dev.vladleesi.braindanceapp.ui.game.GameWebsiteType
import dev.vladleesi.braindanceapp.ui.game.PlayTime
import dev.vladleesi.braindanceapp.ui.game.PlayTimeLabel
import dev.vladleesi.braindanceapp.ui.game.ScoreLabel
import org.jetbrains.compose.resources.StringResource

// The strings for the label keys of the view models' state, which carry no resources of their own.

internal val EventStatus.label: StringResource
    get() =
        when (this) {
            EventStatus.LIVE -> Res.string.event_live
            EventStatus.UPCOMING -> Res.string.event_future
            EventStatus.ENDED -> Res.string.event_ended
        }

internal val GameWebsiteType.label: StringResource
    get() =
        when (this) {
            GameWebsiteType.Official -> Res.string.game_website_official
            GameWebsiteType.FanWiki -> Res.string.game_website_fan_wiki
            GameWebsiteType.Wikipedia -> Res.string.game_website_wikipedia
            GameWebsiteType.Facebook -> Res.string.game_website_facebook
            GameWebsiteType.X -> Res.string.game_website_x
            GameWebsiteType.Twitch -> Res.string.game_website_twitch
            GameWebsiteType.Instagram -> Res.string.game_website_instagram
            GameWebsiteType.YouTube -> Res.string.game_website_youtube
            GameWebsiteType.Reddit -> Res.string.game_website_reddit
            GameWebsiteType.Discord -> Res.string.game_website_discord
            GameWebsiteType.Bluesky -> Res.string.game_website_bluesky
        }

internal val GameFact.label: StringResource
    get() =
        when (labelKey) {
            FactLabel.Developer -> Res.string.about_developer
            FactLabel.Publisher -> Res.string.about_publisher
            FactLabel.Series -> Res.string.about_series
            FactLabel.Modes -> Res.string.about_modes
            FactLabel.Perspective -> Res.string.about_perspective
        }

internal val PlayTime.label: StringResource
    get() =
        when (labelKey) {
            PlayTimeLabel.Main -> Res.string.about_main
            PlayTimeLabel.Extra -> Res.string.about_extra
            PlayTimeLabel.Complete -> Res.string.about_complete
        }

internal val GameBadge.Score.label: StringResource
    get() =
        when (labelKey) {
            ScoreLabel.Critic -> Res.string.about_critic
            ScoreLabel.User -> Res.string.about_user
        }

internal val GameBadge.Status.label: StringResource
    get() =
        when (this) {
            GameBadge.Status.Alpha -> Res.string.status_alpha
            GameBadge.Status.Beta -> Res.string.status_beta
            GameBadge.Status.EarlyAccess -> Res.string.status_early_access
            GameBadge.Status.Offline -> Res.string.status_offline
            GameBadge.Status.Cancelled -> Res.string.status_cancelled
            GameBadge.Status.Rumored -> Res.string.status_rumored
            GameBadge.Status.Delisted -> Res.string.status_delisted
        }
