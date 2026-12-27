// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.account.AccountContentPreview
import dev.vladleesi.braindanceapp.ui.account.AccountDeletePreview
import dev.vladleesi.braindanceapp.ui.account.AccountNewRecoveryCodesPreview
import dev.vladleesi.braindanceapp.ui.account.AccountPasswordPreview
import dev.vladleesi.braindanceapp.ui.account.AccountSkeletonPreview
import dev.vladleesi.braindanceapp.ui.account.AccountStepUpPreview
import dev.vladleesi.braindanceapp.ui.account.LostChangesDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.LostChangesDialogPreview
import dev.vladleesi.braindanceapp.ui.account.LostChangesUncountedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.LostChangesUncountedDialogPreview
import dev.vladleesi.braindanceapp.ui.account.NotSavedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.NotSavedDialogPreview
import dev.vladleesi.braindanceapp.ui.account.NotSavedRetryingDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.NotSavedRetryingDialogPreview
import dev.vladleesi.braindanceapp.ui.account.SavingDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.SavingDialogPreview
import dev.vladleesi.braindanceapp.ui.account.UncheckedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.account.UncheckedDialogPreview
import dev.vladleesi.braindanceapp.ui.auth.SignInChooseUsernameLightPreview
import dev.vladleesi.braindanceapp.ui.auth.SignInChooseUsernamePreview
import dev.vladleesi.braindanceapp.ui.auth.SignInCreateAccountLightPreview
import dev.vladleesi.braindanceapp.ui.auth.SignInCreateAccountPreview
import dev.vladleesi.braindanceapp.ui.auth.SignInUsernameProblemLightPreview
import dev.vladleesi.braindanceapp.ui.auth.SignInUsernameProblemPreview
import dev.vladleesi.braindanceapp.ui.components.AppDialogLightPreview
import dev.vladleesi.braindanceapp.ui.components.AppDialogPreview
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerContentLightPreview
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerContentPreview
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerFailedPreview
import dev.vladleesi.braindanceapp.ui.library.CollectionPickerLoadingPreview
import dev.vladleesi.braindanceapp.ui.library.DeleteListDialogLightPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryCardSkeletonDarkPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryCardSkeletonLightPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGameRowDarkPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGameRowLightPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGridDarkPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGridLightPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGridRowsPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryGridSkeletonPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryNoticePlainLightPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryNoticeWithActionPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryViewToggleDarkPreview
import dev.vladleesi.braindanceapp.ui.library.LibraryViewToggleLightPreview
import dev.vladleesi.braindanceapp.ui.library.ListFormDialogDarkPreview
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders every preview this release added or repaired in inspection mode, as Android Studio's preview does, with no
 * dialog window and no view model. A preview that throws or draws nothing fails here, which the editor shows only when
 * somebody opens it.
 */
@OptIn(ExperimentalTestApi::class)
class PreviewsRenderTest {
    private val previews: Map<String, @Composable () -> Unit> =
        mapOf(
            "AppDialogPreview" to { AppDialogPreview() },
            "AppDialogLightPreview" to { AppDialogLightPreview() },
            "SavingDialogPreview" to { SavingDialogPreview() },
            "SavingDialogLightPreview" to { SavingDialogLightPreview() },
            "NotSavedDialogPreview" to { NotSavedDialogPreview() },
            "NotSavedDialogLightPreview" to { NotSavedDialogLightPreview() },
            "NotSavedRetryingDialogPreview" to { NotSavedRetryingDialogPreview() },
            "NotSavedRetryingDialogLightPreview" to { NotSavedRetryingDialogLightPreview() },
            "UncheckedDialogPreview" to { UncheckedDialogPreview() },
            "UncheckedDialogLightPreview" to { UncheckedDialogLightPreview() },
            "LostChangesDialogPreview" to { LostChangesDialogPreview() },
            "LostChangesDialogLightPreview" to { LostChangesDialogLightPreview() },
            "LostChangesUncountedDialogPreview" to { LostChangesUncountedDialogPreview() },
            "LostChangesUncountedDialogLightPreview" to { LostChangesUncountedDialogLightPreview() },
            "ListFormDialogDarkPreview" to { ListFormDialogDarkPreview() },
            "DeleteListDialogLightPreview" to { DeleteListDialogLightPreview() },
            "CollectionPickerContentPreview" to { CollectionPickerContentPreview() },
            "CollectionPickerContentLightPreview" to { CollectionPickerContentLightPreview() },
            "CollectionPickerLoadingPreview" to { CollectionPickerLoadingPreview() },
            "CollectionPickerFailedPreview" to { CollectionPickerFailedPreview() },
            "LibraryGridDarkPreview" to { LibraryGridDarkPreview() },
            "LibraryGridLightPreview" to { LibraryGridLightPreview() },
            "LibraryGridSkeletonPreview" to { LibraryGridSkeletonPreview() },
            "LibraryGridRowsPreview" to { LibraryGridRowsPreview() },
            "LibraryCardSkeletonDarkPreview" to { LibraryCardSkeletonDarkPreview() },
            "LibraryCardSkeletonLightPreview" to { LibraryCardSkeletonLightPreview() },
            "LibraryGameRowDarkPreview" to { LibraryGameRowDarkPreview() },
            "LibraryGameRowLightPreview" to { LibraryGameRowLightPreview() },
            "LibraryViewToggleDarkPreview" to { LibraryViewToggleDarkPreview() },
            "LibraryViewToggleLightPreview" to { LibraryViewToggleLightPreview() },
            "LibraryNoticeWithActionPreview" to { LibraryNoticeWithActionPreview() },
            "LibraryNoticePlainLightPreview" to { LibraryNoticePlainLightPreview() },
            "AccountContentPreview" to { AccountContentPreview() },
            "AccountSkeletonPreview" to { AccountSkeletonPreview() },
            "AccountDeletePreview" to { AccountDeletePreview() },
            "AccountPasswordPreview" to { AccountPasswordPreview() },
            "AccountStepUpPreview" to { AccountStepUpPreview() },
            "AccountNewRecoveryCodesPreview" to { AccountNewRecoveryCodesPreview() },
            "SignInCreateAccountPreview" to { SignInCreateAccountPreview() },
            "SignInCreateAccountLightPreview" to { SignInCreateAccountLightPreview() },
            "SignInUsernameProblemPreview" to { SignInUsernameProblemPreview() },
            "SignInUsernameProblemLightPreview" to { SignInUsernameProblemLightPreview() },
            "SignInChooseUsernamePreview" to { SignInChooseUsernamePreview() },
            "SignInChooseUsernameLightPreview" to { SignInChooseUsernameLightPreview() },
        )

    @Test
    fun everyPreviewRendersSomethingInInspectionMode() {
        for ((name, preview) in previews) {
            runComposeUiTest {
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) { preview() }
                }
                waitForIdle()
                // The root is the test window, whatever is drawn. Its children are what the preview put there.
                val drawn = onRoot(useUnmergedTree = true).fetchSemanticsNode().children
                assertTrue(drawn.isNotEmpty(), "$name drew nothing in the root's own tree")
                val bounds = drawn.first().boundsInRoot
                assertTrue(bounds.width > 0f && bounds.height > 0f, "$name drew an empty box: $bounds")
            }
        }
    }
}
