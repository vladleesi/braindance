// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.vladleesi.braindanceapp.ui.components.AppDialogLightPreview
import dev.vladleesi.braindanceapp.ui.components.AppDialogPreview
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerContentLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerContentPreview
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerFailedPreview
import dev.vladleesi.braindanceapp.ui.components.library.CollectionPickerLoadingPreview
import dev.vladleesi.braindanceapp.ui.components.library.DeleteListDialogLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryCardSkeletonDarkPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryCardSkeletonLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGameRowDarkPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGameRowLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGridDarkPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGridLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGridRowsPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryGridSkeletonPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryNoticePlainLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryNoticeWithActionPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryViewToggleDarkPreview
import dev.vladleesi.braindanceapp.ui.components.library.LibraryViewToggleLightPreview
import dev.vladleesi.braindanceapp.ui.components.library.ListFormDialogDarkPreview
import dev.vladleesi.braindanceapp.ui.screens.AccountContentPreview
import dev.vladleesi.braindanceapp.ui.screens.AccountDeletePreview
import dev.vladleesi.braindanceapp.ui.screens.AccountNewRecoveryCodesPreview
import dev.vladleesi.braindanceapp.ui.screens.AccountPasswordPreview
import dev.vladleesi.braindanceapp.ui.screens.AccountSkeletonPreview
import dev.vladleesi.braindanceapp.ui.screens.AccountStepUpPreview
import dev.vladleesi.braindanceapp.ui.screens.LostChangesDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.LostChangesDialogPreview
import dev.vladleesi.braindanceapp.ui.screens.LostChangesUncountedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.LostChangesUncountedDialogPreview
import dev.vladleesi.braindanceapp.ui.screens.NotSavedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.NotSavedDialogPreview
import dev.vladleesi.braindanceapp.ui.screens.NotSavedRetryingDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.NotSavedRetryingDialogPreview
import dev.vladleesi.braindanceapp.ui.screens.SavingDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.SavingDialogPreview
import dev.vladleesi.braindanceapp.ui.screens.UncheckedDialogLightPreview
import dev.vladleesi.braindanceapp.ui.screens.UncheckedDialogPreview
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
