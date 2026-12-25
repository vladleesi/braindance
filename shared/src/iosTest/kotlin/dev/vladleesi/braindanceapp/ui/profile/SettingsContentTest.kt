// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_support_share
import dev.vladleesi.braindanceapp.system.ChangelogSeen
import dev.vladleesi.braindanceapp.system.ThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.components.CommunityLinks
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsContentTest {
    private fun links(opened: MutableList<String>) =
        ProjectLinks(
            shareLabel = Res.string.profile_support_share,
            openRepository = { opened += "github" },
            share = { opened += "share" },
            openIgdb = { opened += "igdb" },
            openGamerPower = { opened += "gamerpower" },
            emailSupport = { opened += "support" },
            openPrivacyPolicy = { opened += "privacy" },
            openTerms = { opened += "terms" },
            openLicenses = { opened += "licenses" },
            openAbout = { opened += "about" },
            openChangelog = { opened += "changelog" },
            openRoadmap = { opened += "roadmap" },
        )

    private fun community(opened: MutableList<String>) =
        CommunityLinks(
            openYoutube = { opened += "youtube" },
            openThreads = { opened += "threads" },
            openX = { opened += "x" },
            openBluesky = { opened += "bluesky" },
            openReddit = { opened += "reddit" },
            openDiscord = { opened += "discord" },
        )

    @Test
    fun everyRowOpensItsOwnDestinationAndTheThemeChoiceIsApplied() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            val theme = ThemeChoice(ThemeMode.Dark) {}
            setContent {
                BraindanceTheme {
                    SettingsContent(
                        links = links(opened),
                        community = community(opened),
                        versionLabel = "v1.0.0",
                        theme = theme,
                        onBackButtonPressed = {},
                    )
                }
            }

            onNodeWithText("Dark").assertIsSelected()
            onNodeWithText("Light").performClick().assertIsSelected()

            listOf(
                "About Braindance",
                "What’s new",
                "Roadmap",
                "Contact support",
                "Privacy policy",
                "Terms of use",
                "Open-source licenses",
                "YouTube",
                "Discord",
                "Reddit",
                "X",
                "Bluesky",
                "Threads",
                "GitHub",
            ).forEach { title -> onNodeWithText(title).performScrollTo().performClick() }

            assertEquals(
                listOf(
                    "about",
                    "changelog",
                    "roadmap",
                    "support",
                    "privacy",
                    "terms",
                    "licenses",
                    "youtube",
                    "discord",
                    "reddit",
                    "x",
                    "bluesky",
                    "threads",
                    "github",
                ),
                opened,
            )
        }

    @Test
    fun whatsNewWearsTheNewTagOnlyWhileTheNotesAreUnopenedAndOpeningItClearsTheTag() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            val seen = ChangelogSeen(null) {}
            setContent {
                BraindanceTheme {
                    SettingsContent(
                        links = links(opened),
                        community = community(opened),
                        versionLabel = "v1.0.0",
                        theme = ThemeChoice(ThemeMode.Dark) {},
                        changelogIsNew = seen.isNew("1.0.0"),
                        onChangelogOpened = {
                            opened += "marked"
                            seen.markSeen("1.0.0")
                        },
                        onBackButtonPressed = {},
                    )
                }
            }

            assertEquals(
                1,
                onAllNodesWithContentDescription("new release", useUnmergedTree = true).fetchSemanticsNodes().size,
            )
            onNodeWithText("What’s new").performScrollTo().performClick()
            assertEquals(listOf("marked", "changelog"), opened, "the notes are marked before the page opens")
            waitForIdle()
            assertEquals(
                0,
                onAllNodesWithContentDescription("new release", useUnmergedTree = true).fetchSemanticsNodes().size,
            )
        }

    @Test
    fun aGuestSeesTheInvitationAndNoPartsOrSignOut() =
        runComposeUiTest {
            val signedIn = mutableListOf<String>()
            setContent {
                BraindanceTheme {
                    SettingsContent(
                        links = links(mutableListOf()),
                        community = community(mutableListOf()),
                        versionLabel = "v1.0.0",
                        theme = ThemeChoice(ThemeMode.Dark) {},
                        onBackButtonPressed = {},
                        onSignIn = { signedIn += "sign-in" },
                    )
                }
            }

            onNodeWithText("Guest").assertIsDisplayed()
            onNodeWithText("Sign in").performClick()
            assertEquals(listOf("sign-in"), signedIn)
            assertEquals(0, countOf("Public profile"), "a guest has no parts")
            assertEquals(0, countOf("Sign out"), "and no Sign out")
        }

    @Test
    fun aSignedInPersonOpensTheirProfileTheirSecurityAndSignsOut() =
        runComposeUiTest {
            val actions = mutableListOf<String>()
            setContent {
                BraindanceTheme {
                    SettingsContent(
                        account = ProfileAccount.SignedIn(name = "Yellow Comet"),
                        links = links(mutableListOf()),
                        community = community(mutableListOf()),
                        versionLabel = "v1.0.0",
                        theme = ThemeChoice(ThemeMode.Dark) {},
                        onBackButtonPressed = {},
                        onOpenProfile = { actions += "profile" },
                        onOpenSecurity = { actions += "security" },
                        onSignOut = { actions += "sign-out" },
                    )
                }
            }

            onNodeWithText("Yellow Comet").assertIsDisplayed()
            onNodeWithText("View your profile").performClick()
            onNodeWithText("Public profile").performClick()
            onNodeWithText("Sign-in and security").performClick()
            onNodeWithText("Sign out").performScrollTo().performClick()

            assertEquals(listOf("profile", "profile", "security", "sign-out"), actions)
        }

    @Test
    fun showsTheVersionWithTheDevelopmentStage() =
        runComposeUiTest {
            setContent {
                BraindanceTheme {
                    SettingsContent(
                        links = links(mutableListOf()),
                        community = community(mutableListOf()),
                        versionLabel = "v1.0.0",
                        theme = ThemeChoice(ThemeMode.Dark) {},
                        onBackButtonPressed = {},
                    )
                }
            }

            onNodeWithText("v1.0.0 · In development").performScrollTo().assertIsDisplayed()
        }

    private fun ComposeUiTest.countOf(text: String): Int = onAllNodesWithText(text).fetchSemanticsNodes().size
}
