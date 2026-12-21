// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.ui.components.details

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.hero_fact_developer
import dev.vladleesi.braindanceapp.resources.hero_fact_platforms
import dev.vladleesi.braindanceapp.resources.hero_fact_release
import dev.vladleesi.braindanceapp.resources.hero_platforms_less
import dev.vladleesi.braindanceapp.resources.hero_platforms_more
import dev.vladleesi.braindanceapp.resources.hero_platforms_more_description
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.hero
import dev.vladleesi.braindanceapp.ui.style.heroDivider
import dev.vladleesi.braindanceapp.ui.style.heroLine
import dev.vladleesi.braindanceapp.ui.style.heroText
import dev.vladleesi.braindanceapp.ui.style.heroTextMuted
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.utils.designLineHeight
import dev.vladleesi.braindanceapp.utils.placeholder
import dev.vladleesi.braindanceapp.utils.smoothResize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Platforms listed before the "+N" pill. */
private const val SHOWN_PLATFORMS = 3
private val DeveloperMaxWidth = 280.dp
private const val DEVELOPER_LINES_COMPACT = 2
private const val PILL_ID = "platforms-toggle"

/** Half an em of the 16 sp line, 8 dp, between the last name and the pill, as on the web. */
private const val PILL_GAP = "\u2002"
private const val PLATFORM_LINE_HEIGHT = 1.6f
private val PillSidePadding = Dimens.space2
private val PillHeight = 24.dp
private val PillMinWidth = 32.dp
private val FactGapDesktop = Dimens.space10

/**
 * Release, developer and platforms in the hero, each with a small label over its value. A fact with no data is left
 * out: it is never written as "Unknown" or "—". Desktop sets them in one row. A [compact] hero sets them in a grid
 * between hairlines, with platforms across the full width.
 *
 * The developer is one line cut at 280 dp on desktop (the About card has the full name) and up to two lines on
 * phones. Platforms show their first three, then a "+N" pill that expands the list in place and becomes "Show less".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroFacts(
    releaseDate: String?,
    developer: String?,
    platforms: List<String>,
    compact: Boolean,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    if (releaseDate == null && developer == null && platforms.isEmpty()) return
    val release: (@Composable () -> Unit)? =
        releaseDate?.let { date -> { Fact(Res.string.hero_fact_release) { FactValue(date) } } }
    val developerFact: (@Composable () -> Unit)? =
        developer?.let { name ->
            {
                Fact(
                    Res.string.hero_fact_developer,
                    modifier = if (compact) Modifier else Modifier.widthIn(max = DeveloperMaxWidth),
                ) {
                    FactValue(text = name, maxLines = if (compact) DEVELOPER_LINES_COMPACT else 1)
                }
            }
        }
    val platformFact: (@Composable () -> Unit)? =
        platforms.takeIf { it.isNotEmpty() }?.let { names ->
            { PlatformFact(names) }
        }
    val shape = Modifier.placeholder(visible = placeholder, shape = CornerShapes.small).smoothResize()
    if (compact) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .hairlines()
                    .padding(vertical = Dimens.space3 + Dimens.micro)
                    .then(shape),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            if (release != null || developerFact != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    release?.let { Box(Modifier.weight(1f)) { it() } }
                    developerFact?.let { Box(Modifier.weight(1f)) { it() } }
                }
            }
            platformFact?.invoke()
        }
    } else {
        FlowRow(
            modifier = modifier.then(shape),
            horizontalArrangement = Arrangement.spacedBy(FactGapDesktop),
            verticalArrangement = Arrangement.spacedBy(Dimens.space3),
        ) {
            release?.invoke()
            developerFact?.invoke()
            platformFact?.invoke()
        }
    }
}

/** A hairline above and below, in the hero's line color. */
internal fun Modifier.hairlines(): Modifier =
    drawBehind {
        val width = Dimens.one.toPx()
        drawLine(heroDivider, Offset(0f, width / 2), Offset(size.width, width / 2), width)
        drawLine(heroDivider, Offset(0f, size.height - width / 2), Offset(size.width, size.height - width / 2), width)
    }

/** A small label over its value, in the hero's colors. */
@Composable
internal fun Fact(
    label: StringResource,
    modifier: Modifier = Modifier,
    value: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.micro)) {
        Text(stringResource(label), style = productType.caption, color = heroTextMuted)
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
        color = heroText,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The platforms fact. With more than [SHOWN_PLATFORMS], the whole fact is the button that shows the rest and hides them
 * again, so a finger has its label and its line to press, and the "+N" pill only says so. The pill stays as small as it
 * reads, as on a computer.
 */
@Composable
internal fun PlatformFact(
    names: List<String>,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(names) { mutableStateOf(false) }
    val extra = names.size - SHOWN_PLATFORMS
    if (extra <= 0) {
        Fact(Res.string.hero_fact_platforms, modifier = modifier) { PlatformValue(names, expanded = true, pill = null) }
        return
    }
    val pill =
        if (expanded) {
            stringResource(Res.string.hero_platforms_less)
        } else {
            stringResource(Res.string.hero_platforms_more, extra)
        }
    val action = if (expanded) pill else stringResource(Res.string.hero_platforms_more_description, extra)
    Fact(
        Res.string.hero_fact_platforms,
        modifier =
            modifier
                .clip(CornerShapes.small)
                .clickable(role = Role.Button, onClickLabel = action) { expanded = !expanded }
                .pointerHoverIcon(PointerIcon.Hand),
    ) {
        PlatformValue(names, expanded = expanded, pill = pill)
    }
}

/** The platforms as one line of text, cut to the first [SHOWN_PLATFORMS] unless [expanded], with [pill] after them. */
@Composable
private fun PlatformValue(
    names: List<String>,
    expanded: Boolean,
    pill: String?,
) {
    val shown = if (expanded) names else names.take(SHOWN_PLATFORMS)
    val joined = shown.joinToString(", ")
    val style = productType.label.copy(lineHeight = designLineHeight(PLATFORM_LINE_HEIGHT))
    if (pill == null) {
        Text(text = joined, style = style, color = heroText)
        return
    }
    val labelStyle = productType.caption.copy(fontWeight = FontWeight.SemiBold, color = heroText)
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
                modifier = Modifier.fillMaxSize().border(Dimens.one, heroLine, CornerShapes.pill),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = pill, style = labelStyle, textAlign = TextAlign.Center)
            }
        }
    Text(text = text, style = style, color = heroText, inlineContent = mapOf(PILL_ID to inline))
}

@Preview
@Composable
internal fun HeroFactsPreview() {
    BraindanceTheme {
        Column(Modifier.drawBehind { drawRect(hero) }.padding(Dimens.space4)) {
            HeroFacts(
                releaseDate = "Oct 29, 2026",
                developer = "Northwind Interactive Entertainment Studios Co., Ltd.",
                platforms = listOf("PC", "PlayStation 5", "Xbox Series X|S", "Nintendo Switch", "macOS"),
                compact = false,
            )
        }
    }
}
