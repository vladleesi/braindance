// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.navigation.routes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.vladleesi.braindanceapp.ui.compilation.CompilationScreen
import kotlinx.serialization.Serializable

/** The whole list of a [compilation], page by page. */
@Serializable
data class CompilationRoute(
    val compilation: Compilation,
) : Route {
    @Composable
    override fun Content(
        modifier: Modifier,
        paddingValues: PaddingValues,
    ) {
        CompilationScreen(compilation = compilation, modifier = modifier.padding(paddingValues))
    }
}
