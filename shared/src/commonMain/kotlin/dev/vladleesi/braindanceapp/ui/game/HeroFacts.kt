// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.game

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.hero_fact_platforms
import dev.vladleesi.braindanceapp.resources.hero_less
import dev.vladleesi.braindanceapp.resources.hero_more
import dev.vladleesi.braindanceapp.resources.hero_platforms_more_description
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.divider
import dev.vladleesi.braindanceapp.ui.style.foreground
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.designLineHeight
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Platforms listed before the "+N" pill. */
private const val SHOWN_PLATFORMS = 3
private const val PILL_ID = "platforms-toggle"

/** Half an em of the 16 sp line, 8 dp, between the last name and the pill, as on the web. */
private const val PILL_GAP = "\u2002"
private const val PLATFORM_LINE_HEIGHT = 1.6f
private val PillSidePadding = Dimens.space2
private val PillHeight = 24.dp
private val PillMinWidth = 32.dp

/** A hairline above and below in [color]. */
internal fun Modifier.hairlines(color: Color): Modifier =
    drawBehind {
        val width = Dimens.one.toPx()
        drawLine(color, Offset(0f, width / 2), Offset(size.width, width / 2), width)
        drawLine(color, Offset(0f, size.height - width / 2), Offset(size.width, size.height - width / 2), width)
    }

/** A 1 dp line of [color] across the element's bottom edge, which ends a detail page's hero. */
internal fun Modifier.bottomLine(color: Color): Modifier =
    drawBehind {
        val width = Dimens.one.toPx()
        drawLine(color, Offset(0f, size.height - width / 2), Offset(size.width, size.height - width / 2), width)
    }

/** A small label over its value. */
@Composable
internal fun Fact(
    label: StringResource,
    modifier: Modifier = Modifier,
    value: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
        Text(stringResource(label), style = productType.caption, color = textMuted)
        value()
    }
}

@Composable
internal fun FactValue(
    text: String,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        style = productType.label,
        color = foreground,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The platforms line under your row: the names as text, with "Platforms:" for screen readers only. With more than
 * [SHOWN_PLATFORMS], the whole line is the button that shows the rest and hides them again, so a finger has its label
 * and its line to press, and the "+N more" pill only says so. The pill stays as small as it reads, as on a computer.
 * It starts closed again for another edition ([resetKey]).
 */
@Composable
internal fun PlatformFact(
    names: List<String>,
    modifier: Modifier = Modifier,
    resetKey: Any = names,
) {
    // Another edition shows the platforms closed again, whatever its names.
    var expanded by rememberSaveable(resetKey, names) { mutableStateOf(false) }
    val extra = names.size - SHOWN_PLATFORMS
    val spoken = stringResource(Res.string.hero_fact_platforms) + ": " + names.joinToString(", ")
    if (extra <= 0) {
        Box(modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
            PlatformValue(names, expanded = true, pill = null)
        }
        return
    }
    val pill =
        if (expanded) {
            stringResource(Res.string.hero_less)
        } else {
            stringResource(Res.string.hero_more, extra)
        }
    val action = if (expanded) pill else stringResource(Res.string.hero_platforms_more_description, extra)
    Box(
        modifier =
            modifier
                .clip(CornerShapes.small)
                .clickable(role = Role.Button, onClickLabel = action) { expanded = !expanded }
                .semantics { contentDescription = spoken }
                .pointerHoverIcon(PointerIcon.Hand)
                .heightIn(min = Dimens.touchMin),
        contentAlignment = Alignment.CenterStart,
    ) {
        PlatformValue(names, expanded = expanded, pill = pill)
    }
}

/** The text of the platforms, which the place of the line has too while the details load. */
@Composable
internal fun platformStyle(): TextStyle = productType.label.copy(lineHeight = designLineHeight(PLATFORM_LINE_HEIGHT))

/** The platforms as one line of text, cut to the first [SHOWN_PLATFORMS] unless [expanded], with [pill] after them. */
@Composable
private fun PlatformValue(
    names: List<String>,
    expanded: Boolean,
    pill: String?,
) {
    val shown = if (expanded) names else names.take(SHOWN_PLATFORMS)
    val joined = shown.joinToString(", ")
    val style = platformStyle()
    if (pill == null) {
        Text(text = joined, style = style, color = foreground)
        return
    }
    val labelStyle = productType.caption.copy(fontWeight = FontWeight.SemiBold, color = foreground)
    // The pill is part of the text, so it follows the last name on the same line and wraps with it, as inline content.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val pillWidth =
        with(density) {
            measurer
                .measure(pill, labelStyle)
                .size.width
                .toDp() + PillSidePadding * 2 + Dimens.one * 2
        }.coerceAtLeast(PillMinWidth)
    val text =
        buildAnnotatedString {
            append(joined)
            append(PILL_GAP)
            appendInlineContent(PILL_ID)
        }
    val inline =
        InlineTextContent(
            Placeholder(
                width = with(density) { pillWidth.toSp() },
                height = with(density) { PillHeight.toSp() },
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
            ),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().border(Dimens.one, divider, CornerShapes.pill),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = pill, style = labelStyle, textAlign = TextAlign.Center)
            }
        }
    Text(text = text, style = style, color = foreground, inlineContent = mapOf(PILL_ID to inline))
}
