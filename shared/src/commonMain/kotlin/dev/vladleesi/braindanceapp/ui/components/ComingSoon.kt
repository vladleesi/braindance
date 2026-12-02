// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components

import Bell
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.SnackbarDuration
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.coming_soon
import dev.vladleesi.braindanceapp.resources.coming_soon_short
import dev.vladleesi.braindanceapp.system.desktopLayout
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.disabledText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.icons.Clock
import dev.vladleesi.braindanceapp.ui.style.inverse
import dev.vladleesi.braindanceapp.ui.style.inverseText
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.secondary
import dev.vladleesi.braindanceapp.ui.style.secondaryText
import dev.vladleesi.braindanceapp.utils.designLineHeight
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val DESCRIPTION_LINE_HEIGHT = 1.55f

/*
 * Placeholders for planned features. They are visibly marked or disabled, never clickable without an effect, and
 * hold no state, so they can be replaced one by one as the features arrive.
 */

/** The width a [ComingSoonCard] keeps on its own, which suits its couple of lines. */
val ComingSoonCardMaxWidth = 560.dp

/** The "Coming soon" [Tag]. */
@Composable
fun ComingSoonLabel(modifier: Modifier = Modifier) {
    StatusBadge(text = stringResource(Res.string.coming_soon), modifier = modifier)
}

/**
 * A preview of a planned feature: its [title] and [description] under a [ComingSoonLabel]. [action], when given,
 * sits at the end, for example a link to the destination that will host the feature.
 *
 * On its own the card keeps a [maxWidth] that suits its couple of lines. Where it takes the place of content that
 * fills the page, such as a feed in the desktop layout, or of a cell in a grid, pass [Dp.Unspecified] so it fills its
 * space like the content it stands for. [dense] uses a single compact row for Home widgets.
 */
@Composable
fun ComingSoonCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = ComingSoonCardMaxWidth,
    action: (@Composable () -> Unit)? = null,
    icon: ImageVector? = null,
    dense: Boolean = false,
) {
    val compact = dense || desktopLayout() == null
    SurfaceCard(modifier = modifier.widthIn(max = maxWidth).fillMaxWidth()) {
        if (compact) {
            val verticalPadding = if (dense) Dimens.space2 else Dimens.space3 + Dimens.micro
            Row(
                modifier = Modifier.padding(horizontal = Dimens.space4, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.space3 + Dimens.micro),
            ) {
                icon?.let { PlaceholderIcon(it, size = if (dense) Dimens.controlSm else Dimens.touchMin) }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
                    Text(
                        text = title,
                        modifier = Modifier.semantics { heading() },
                        style = productType.h3Mobile.copy(fontSize = 15.sp),
                    )
                    Text(text = description, style = productType.caption, color = secondaryText)
                }
                action?.invoke()
                StatusBadge(text = stringResource(Res.string.coming_soon_short), small = true)
            }
        } else {
            Column(
                modifier = Modifier.padding(Dimens.space6),
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.space2),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (icon != null) PlaceholderIcon(icon) else Spacer(Modifier.size(Dimens.touchMin))
                    ComingSoonLabel()
                }
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = productType.h3,
                )
                Text(
                    text = description,
                    style =
                        productType.label.copy(
                            fontWeight = FontWeight.Normal,
                            lineHeight = designLineHeight(DESCRIPTION_LINE_HEIGHT),
                        ),
                    color = secondaryText,
                )
                action?.invoke()
            }
        }
    }
}

@Composable
private fun PlaceholderIcon(
    icon: ImageVector,
    size: Dp = Dimens.touchMin,
) {
    Box(
        modifier = Modifier.size(size).background(secondary, CornerShapes.small),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = secondaryText) }
}

/** A disabled icon button for a planned feature; [label] names it for accessibility and says it is coming soon. */
@Composable
fun ComingSoonAction(
    imageVector: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = {}, modifier = modifier, enabled = false) {
        Icon(
            imageVector = imageVector,
            contentDescription = label,
            tint = disabledText,
        )
    }
}

/** Non-interactive chips showing the filters or categories a planned feature will offer. */
@Composable
fun PlaceholderChips(
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        labels.forEach { label ->
            Tag(text = label)
        }
    }
}

/** A single explanation for an enabled action or action group. */
@Composable
internal fun ComingSoonNote(
    text: String,
    modifier: Modifier = Modifier,
    onHero: Boolean = false,
) {
    val color = if (onHero) heroTextMuted else secondaryText
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Clock, contentDescription = null, modifier = Modifier.size(Dimens.space4), tint = color)
        Text(text, style = productType.meta, color = color)
    }
}

/**
 * Where a short message shows: a pill in the inverse colors, 14 dp Medium, centered, 16 dp clear of the bottom bar and
 * of the sidebar. The message is announced politely; it goes by itself after a moment.
 */
@Composable
internal fun ComingSoonToastHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = state, modifier = modifier) { data ->
        Box(
            modifier =
                Modifier
                    .background(inverse, CornerShapes.pill)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(horizontal = Dimens.space5, vertical = Dimens.space3),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = data.message, style = productType.label, color = inverseText, maxLines = 2)
        }
    }
}

internal val LocalComingSoonSnackbar = staticCompositionLocalOf<SnackbarHostState?> { null }

@Composable
internal fun rememberComingSoonAction(message: String): () -> Unit {
    val host = LocalComingSoonSnackbar.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            host?.currentSnackbarData?.dismiss()
            host?.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
}

@Preview
@Composable
internal fun ComingSoonPreview() {
    BraindanceTheme {
        Column(
            modifier = Modifier.background(background).padding(Dimens.space4),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            ComingSoonNote(text = "Accounts are coming soon")
            ComingSoonAction(imageVector = Bell, label = "Notifications")
            PlaceholderChips(labels = listOf("Platform", "Genre", "Release date"))
            ComingSoonCard(title = "Find your next game", description = "Recommendations based on what you play.")
        }
    }
}
