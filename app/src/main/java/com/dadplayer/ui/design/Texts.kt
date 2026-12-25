package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = align)

@Composable
fun SectionTitle(text: String) =
    SectionTitleText(text, Modifier.fillMaxWidth().sideMargins().padding(top = Space.wide, bottom = Space.small))

/** A section title with an [action] beside it. */
@Composable
fun SectionTitle(text: String, action: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().marginsToButton().padding(top = Space.small),
    horizontalArrangement = Arrangement.spacedBy(Space.small),
    verticalAlignment = Alignment.CenterVertically,
) {
    SectionTitleText(text)
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { action() }
}

@Composable
private fun SectionTitleText(text: String, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.primary,
    modifier = modifier.semantics { heading() },
)

@Composable
fun ItemTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    lines: Int = 2,
    takesAllLines: Boolean = false,
) = Text(
    text,
    modifier,
    color,
    style = MaterialTheme.typography.titleMedium,
    minLines = if (takesAllLines) lines else 1,
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, style = MaterialTheme.typography.bodyLarge, textAlign = align)

/** Secondary text. */
@Composable
fun Details(
    text: String,
    modifier: Modifier = Modifier,
    lines: Int = Int.MAX_VALUE,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    align: TextAlign? = null,
) = Text(
    text,
    modifier,
    color,
    style = MaterialTheme.typography.bodyMedium,
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
    textAlign = align,
)

/** Joins the [facts] that aren't empty in a single line. */
fun joinFacts(vararg facts: String?) = facts.filterNot { it.isNullOrEmpty() }.joinToString(" · ")

private val MIN_TEXT_SIZE = 10.sp

/** A label in a control with a fixed width. With large text it shrinks instead of being cut. */
@Composable
fun ShrinkingText(text: String, style: TextStyle, fontWeight: FontWeight? = null) = Text(
    text,
    style = style,
    maxLines = 1,
    fontWeight = fontWeight,
    autoSize = TextAutoSize.StepBased(minFontSize = MIN_TEXT_SIZE, maxFontSize = style.fontSize),
)
