// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.text
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.vladleesi.braindanceapp.resources.Res
import dev.vladleesi.braindanceapp.resources.desktop_hero_action
import dev.vladleesi.braindanceapp.resources.last_scene_text
import dev.vladleesi.braindanceapp.resources.last_scene_title
import dev.vladleesi.braindanceapp.resources.last_scene_word
import dev.vladleesi.braindanceapp.ui.style.BraindanceTheme
import dev.vladleesi.braindanceapp.ui.style.CornerShapes
import dev.vladleesi.braindanceapp.ui.style.Dimens
import dev.vladleesi.braindanceapp.ui.style.background
import dev.vladleesi.braindanceapp.ui.style.control
import dev.vladleesi.braindanceapp.ui.style.line
import dev.vladleesi.braindanceapp.ui.style.productType
import dev.vladleesi.braindanceapp.ui.style.surface
import dev.vladleesi.braindanceapp.ui.style.textMuted
import dev.vladleesi.braindanceapp.utils.lineBox
import org.jetbrains.compose.resources.stringResource

// The word's ink is 2.46 times its size, so 41% of the panel's width keeps it whole on the narrowest phones.
private const val WORD_WIDTH_FRACTION = 0.41f
private const val WORD_SHIFT = -0.14f
private const val WORD_TRACKING = -0.05
private val WordMaxSize = 132.dp
private val WideWordSize = 240.dp
private val WidePanelMinWidth = 568.dp
private val WidePanelMinHeight = 300.dp
private val WordTop = 18.dp
private val CardMaxWidth = 440.dp
private val MascotSize = 76.dp

// BD stands on the card's top edge, its feet 10 dp inside the drawing's box.
private val MascotLift = 66.dp

/**
 * The part that closes Home: a panel with the word PLAY behind a card that holds two lines and one button to Discover,
 * with BD standing on the card's edge. The word and BD are decoration, so screen readers skip them.
 */
@Composable
internal fun LastScene(
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.clip(CornerShapes.large).background(surface)) {
        val wide = maxWidth >= WidePanelMinWidth
        val wordSize = if (wide) WideWordSize else minOf(WordMaxSize, maxWidth * WORD_WIDTH_FRACTION)
        BackgroundWord(
            size = wordSize,
            modifier =
                if (wide) {
                    Modifier.align(Alignment.Center)
                } else {
                    Modifier.align(Alignment.TopCenter).padding(top = WordTop)
                },
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (wide) WidePanelMinHeight else 0.dp)
                    .padding(
                        start = Dimens.space4,
                        top = if (wide) Dimens.space18 else 104.dp,
                        end = Dimens.space4,
                        bottom = if (wide) Dimens.space10 else Dimens.space4,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Box(if (wide) Modifier.widthIn(max = CardMaxWidth) else Modifier.fillMaxWidth()) {
                SceneCard(onExplore, if (wide) Modifier else Modifier.fillMaxWidth())
                Mascot(
                    pose = MascotPose.Still,
                    size = MascotSize,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = -Dimens.space5, y = -MascotLift),
                )
            }
        }
    }
}

/** The word in the control color, [size] tall whatever the text size is, since it is a picture and not text to read. */
@Composable
private fun BackgroundWord(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val textSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text = stringResource(Res.string.last_scene_word).uppercase(),
        style = productType.numeral(textSize).copy(letterSpacing = WORD_TRACKING.em),
        color = control,
        softWrap = false,
        maxLines = 1,
        // The slant and the tracking after the last letter push the ink right, so it moves back to stand centered.
        modifier =
            modifier
                .clearAndSetSemantics {}
                .lineBox(textSize, lineHeight = 1f)
                .graphicsLayer { translationX = size.toPx() * WORD_SHIFT },
    )
}

@Composable
private fun SceneCard(
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .background(background, CornerShapes.large)
                .border(Dimens.one, line, CornerShapes.large)
                .padding(horizontal = 28.dp, vertical = Dimens.space6),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        Text(text = stringResource(Res.string.last_scene_title), style = productType.h3)
        Text(
            text = stringResource(Res.string.last_scene_text),
            style = productType.bodySmall,
            color = textMuted,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        PrimaryButton(text = stringResource(Res.string.desktop_hero_action), onClick = onExplore)
    }
}

@Preview(widthDp = 358)
@Composable
internal fun LastScenePreview() {
    BraindanceTheme { LastScene(onExplore = {}) }
}
