// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.vladleesi.braindanceapp.data.library.CopyKind
import dev.vladleesi.braindanceapp.data.library.CopyPlace
import dev.vladleesi.braindanceapp.data.library.LogProblem
import dev.vladleesi.braindanceapp.data.library.LogVerdict
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.game_log_copy_borrowed
import dev.vladleesi.braindanceapp.resources.game_log_copy_digital
import dev.vladleesi.braindanceapp.resources.game_log_copy_physical
import dev.vladleesi.braindanceapp.resources.game_log_copy_subscription
import dev.vladleesi.braindanceapp.resources.game_log_place_ea_play
import dev.vladleesi.braindanceapp.resources.game_log_place_epic
import dev.vladleesi.braindanceapp.resources.game_log_place_eshop
import dev.vladleesi.braindanceapp.resources.game_log_place_game_pass
import dev.vladleesi.braindanceapp.resources.game_log_place_gog
import dev.vladleesi.braindanceapp.resources.game_log_place_microsoft_store
import dev.vladleesi.braindanceapp.resources.game_log_place_other_service
import dev.vladleesi.braindanceapp.resources.game_log_place_other_store
import dev.vladleesi.braindanceapp.resources.game_log_place_playstation_plus
import dev.vladleesi.braindanceapp.resources.game_log_place_playstation_store
import dev.vladleesi.braindanceapp.resources.game_log_place_steam
import dev.vladleesi.braindanceapp.resources.game_log_place_ubisoft_plus
import dev.vladleesi.braindanceapp.resources.game_log_problem_changed_elsewhere
import dev.vladleesi.braindanceapp.resources.game_log_problem_finish_before_start
import dev.vladleesi.braindanceapp.resources.game_log_problem_finish_range
import dev.vladleesi.braindanceapp.resources.game_log_problem_gone
import dev.vladleesi.braindanceapp.resources.game_log_problem_hours
import dev.vladleesi.braindanceapp.resources.game_log_problem_start_range
import dev.vladleesi.braindanceapp.resources.game_log_problem_unavailable
import dev.vladleesi.braindanceapp.resources.game_log_verdict_liked
import dev.vladleesi.braindanceapp.resources.game_log_verdict_loved
import dev.vladleesi.braindanceapp.resources.game_log_verdict_mixed
import dev.vladleesi.braindanceapp.resources.game_log_verdict_not_for_me
import dev.vladleesi.braindanceapp.resources.library_notice_failed_network
import dev.vladleesi.braindanceapp.resources.library_notice_failed_other
import dev.vladleesi.braindanceapp.resources.library_notice_failed_too_many
import dev.vladleesi.braindanceapp.ui.style.icons.FaceLiked
import dev.vladleesi.braindanceapp.ui.style.icons.FaceLoved
import dev.vladleesi.braindanceapp.ui.style.icons.FaceMixed
import dev.vladleesi.braindanceapp.ui.style.icons.FaceNotForMe
import org.jetbrains.compose.resources.stringResource

/** The verdict as the player reads it. */
@Composable
internal fun LogVerdict.label(): String =
    stringResource(
        when (this) {
            LogVerdict.NotForMe -> Res.string.game_log_verdict_not_for_me
            LogVerdict.Mixed -> Res.string.game_log_verdict_mixed
            LogVerdict.Liked -> Res.string.game_log_verdict_liked
            LogVerdict.Loved -> Res.string.game_log_verdict_loved
        },
    )

internal val LogVerdict.icon: ImageVector
    get() =
        when (this) {
            LogVerdict.NotForMe -> FaceNotForMe
            LogVerdict.Mixed -> FaceMixed
            LogVerdict.Liked -> FaceLiked
            LogVerdict.Loved -> FaceLoved
        }

@Composable
internal fun CopyKind.label(): String =
    stringResource(
        when (this) {
            CopyKind.Digital -> Res.string.game_log_copy_digital
            CopyKind.Physical -> Res.string.game_log_copy_physical
            CopyKind.Subscription -> Res.string.game_log_copy_subscription
            CopyKind.Borrowed -> Res.string.game_log_copy_borrowed
        },
    )

@Composable
internal fun CopyPlace.label(): String =
    stringResource(
        when (this) {
            CopyPlace.Steam -> Res.string.game_log_place_steam
            CopyPlace.Gog -> Res.string.game_log_place_gog
            CopyPlace.EpicGames -> Res.string.game_log_place_epic
            CopyPlace.PlayStationStore -> Res.string.game_log_place_playstation_store
            CopyPlace.MicrosoftStore -> Res.string.game_log_place_microsoft_store
            CopyPlace.NintendoEShop -> Res.string.game_log_place_eshop
            CopyPlace.OtherStore -> Res.string.game_log_place_other_store
            CopyPlace.PlayStationPlus -> Res.string.game_log_place_playstation_plus
            CopyPlace.GamePass -> Res.string.game_log_place_game_pass
            CopyPlace.EaPlay -> Res.string.game_log_place_ea_play
            CopyPlace.UbisoftPlus -> Res.string.game_log_place_ubisoft_plus
            CopyPlace.OtherService -> Res.string.game_log_place_other_service
        },
    )

/**
 * What the editor says about a problem. A phone saves on the device, so it meets the ones about the fields, a game that
 * left the collection, and a device that cannot store the change. The others are a server's answers to the web app.
 */
@Composable
internal fun LogProblem.text(): String =
    stringResource(
        when (this) {
            LogProblem.Hours -> Res.string.game_log_problem_hours
            LogProblem.StartOutOfRange -> Res.string.game_log_problem_start_range
            LogProblem.FinishOutOfRange -> Res.string.game_log_problem_finish_range
            LogProblem.FinishBeforeStart -> Res.string.game_log_problem_finish_before_start
            LogProblem.NotInCollection -> Res.string.game_log_problem_gone
            LogProblem.Network -> Res.string.library_notice_failed_network
            LogProblem.TooManyRequests -> Res.string.library_notice_failed_too_many
            LogProblem.OlderServer -> Res.string.game_log_problem_unavailable
            LogProblem.ChangedElsewhere -> Res.string.game_log_problem_changed_elsewhere
            LogProblem.Unavailable, LogProblem.Refused -> Res.string.library_notice_failed_other
        },
    )
