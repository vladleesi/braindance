// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.data.profile.OwnProfile
import dev.vladleesi.braindanceapp.ui.components.PageAbove
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ProfileSettingsContentTest {
    private val on = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On)
    private val off = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off)

    private fun ready(
        saved: OwnProfile = OwnProfile("yellowcomet", "Yellow Comet", "Long RPGs", false, false, false, false),
        isPublic: Boolean = saved.isPublic,
        messages: Map<ProfileSwitch, ProfileSwitchMessage> = emptyMap(),
        form: FormSave = FormSave.Idle,
    ) = ProfileSettingsState.Ready(saved, isPublic, saved.showsGames, saved.showsWishlist, emptySet(), messages, form)

    @Test
    fun theSwitchesShowTheStateAndAskForTheOppositeWhenPressed() =
        runComposeUiTest {
            val asked = mutableListOf<Pair<ProfileSwitch, Boolean>>()
            var listsOpened = 0
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state = ready(OwnProfile("yellowcomet", null, null, true, false, false, false)),
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = { listsOpened++ },
                        onSave = { _, _, _ -> },
                        onTyping = {},
                        onSwitch = { switch, value -> asked += switch to value },
                        onRetry = {},
                    )
                }
            }

            onNodeWithContentDescription("Public profile")
                .performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
                .assert(on)
                .performClick()
            onNodeWithContentDescription("Show my games").performScrollTo().assert(off).performClick()
            assertEquals(listOf(ProfileSwitch.Public to false, ProfileSwitch.Games to true), asked)
            onNodeWithText("Manage in Library").performScrollTo().performClick()
            assertEquals(1, listsOpened)
        }

    @Test
    fun aRefusedSwitchShowsItsMessageUnderItselfAndAFailedFieldItsOwn() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state =
                            ready(
                                messages = mapOf(ProfileSwitch.Public to ProfileSwitchMessage.UsernameRequired),
                                form = FormSave.Failed(ProfileFormProblem.UsernameTaken),
                            ),
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = {},
                        onSave = { _, _, _ -> },
                        onTyping = {},
                        onSwitch = { _, _ -> },
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("Choose a username first.").performScrollTo().assertIsDisplayed()
            onNodeWithText("That username is taken. Try another.").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun theFormStartsFromWhatIsSavedCountsAgainstTheLimitsAndSavesWhatItHolds() =
        runComposeUiTest {
            val saves = mutableListOf<Triple<String, String, String>>()
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state = ready(),
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = {},
                        onSave = { name, handle, bio -> saves += Triple(name, handle, bio) },
                        onTyping = {},
                        onSwitch = { _, _ -> },
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("12 / 40").assertIsDisplayed()
            onNodeWithText("9 / 160").performScrollTo().assertIsDisplayed()
            onNodeWithText("Your link: app.example.test/u/yellowcomet").performScrollTo().assertIsDisplayed()
            onNodeWithText("Photo upload is coming soon.").assertIsDisplayed()
            onNodeWithText("Save changes").performScrollTo().performClick()
            assertEquals(listOf(Triple("Yellow Comet", "yellowcomet", "Long RPGs")), saves)
        }

    @Test
    fun whileSavingTheButtonSaysSaving() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state = ready(form = FormSave.Saving),
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = {},
                        onSave = { _, _, _ -> },
                        onTyping = {},
                        onSwitch = { _, _ -> },
                        onRetry = {},
                    )
                }
            }

            onNodeWithText("Saving…").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun anotherAccountStartsTheFieldsOverEvenWhenNeitherHasAUsername() =
        runComposeUiTest {
            val none = OwnProfile(null, null, null, false, false, false, false)
            var state by mutableStateOf(ready(none))
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state = state,
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = {},
                        onSave = { _, _, _ -> },
                        onTyping = {},
                        onSwitch = { _, _ -> },
                        onRetry = {},
                    )
                }
            }
            onAllNodes(hasSetTextAction())[0].performTextInput("Typed for the first account")
            onNodeWithText("Typed for the first account").assertIsDisplayed()

            state = ready(none).copy(account = 1)
            waitForIdle()

            onNodeWithText("Typed for the first account").assertDoesNotExist()
        }

    @Test
    fun viewOpensTheProfileOthersSeeOnceThereIsAUsername() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            var state by mutableStateOf<ProfileSettingsState>(
                ready(OwnProfile(null, null, null, false, false, false, false)),
            )
            setContent {
                BraindanceTheme {
                    ProfileSettingsContent(
                        above = PageAbove("Settings") {},
                        state = state,
                        host = "app.example.test",
                        onBackButtonPressed = {},
                        onManageLists = {},
                        onSave = { _, _, _ -> },
                        onTyping = {},
                        onSwitch = { _, _ -> },
                        onRetry = {},
                        onViewProfile = { opened += it },
                    )
                }
            }
            onNodeWithText("View").assertDoesNotExist()

            state = ready()
            waitForIdle()
            onNodeWithText("View").assertIsDisplayed().performClick()

            assertEquals(listOf("yellowcomet"), opened)
        }
}
