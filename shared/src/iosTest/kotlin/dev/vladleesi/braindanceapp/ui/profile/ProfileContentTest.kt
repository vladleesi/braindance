// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.profile

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.profile_support_share
import dev.vladleesi.braindanceapp.system.ThemeChoice
import dev.vladleesi.braindanceapp.system.ThemeMode
import dev.vladleesi.braindanceapp.ui.components.CommunityLinks
import dev.vladleesi.braindanceapp.ui.components.ProjectLinks
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ProfileContentTest {
    @Test
    fun everyRowOpensItsOwnDestination() =
        runComposeUiTest {
            val opened = mutableListOf<String>()
            val theme = ThemeChoice(ThemeMode.Dark) {}
            setContent {
                BraindanceTheme {
                    ProfileContent(
                        links =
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
                            ),
                        community =
                            CommunityLinks(
                                openThreads = { opened += "threads" },
                                openX = { opened += "x" },
                                openBluesky = { opened += "bluesky" },
                                openReddit = { opened += "reddit" },
                                openDiscord = { opened += "discord" },
                            ),
                        versionLabel = "v1.0.0",
                        onBackButtonPressed = {},
                        theme = theme,
                    )
                }
            }

            onNodeWithText("Dark").assertIsSelected()
            onNodeWithText("Light").performClick().assertIsSelected()

            listOf(
                "Discord",
                "Reddit",
                "X",
                "Bluesky",
                "Threads",
                "Star on GitHub",
                "Share",
                "About Braindance",
                "What’s new",
                "Roadmap",
                "Contact support",
                "Privacy policy",
                "Terms of use",
                "Open-source licenses",
                "Game data by IGDB",
                "Giveaways by GamerPower",
            ).forEach { title -> onNodeWithText(title).performScrollTo().performClick() }

            assertEquals(
                listOf(
                    "discord",
                    "reddit",
                    "x",
                    "bluesky",
                    "threads",
                    "github",
                    "share",
                    "about",
                    "changelog",
                    "roadmap",
                    "support",
                    "privacy",
                    "terms",
                    "licenses",
                    "igdb",
                    "gamerpower",
                ),
                opened,
            )
        }

    @Test
    fun showsTheVersionWithTheDevelopmentStage() =
        runComposeUiTest {
            val theme = ThemeChoice(ThemeMode.Dark) {}
            setContent {
                BraindanceTheme {
                    ProfileContent(
                        links =
                            ProjectLinks(
                                shareLabel = Res.string.profile_support_share,
                                openRepository = {},
                                share = {},
                                openIgdb = {},
                                openGamerPower = {},
                                emailSupport = {},
                                openPrivacyPolicy = {},
                                openTerms = {},
                                openLicenses = {},
                                openAbout = {},
                                openChangelog = {},
                                openRoadmap = {},
                            ),
                        community =
                            CommunityLinks(
                                openThreads = {},
                                openX = {},
                                openBluesky = {},
                                openReddit = {},
                                openDiscord = {},
                            ),
                        versionLabel = "v1.0.0",
                        onBackButtonPressed = {},
                        theme = theme,
                    )
                }
            }

            onNodeWithText("v1.0.0").performScrollTo().assertIsDisplayed()
            onNodeWithText("In development").performScrollTo().assertIsDisplayed()
        }
}
