@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.dadplayer.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign

class Action(val label: String, val onClick: () -> Unit)

/**
 * A message for when there is nothing to show. It scrolls, because large text may not fit. Set [isTopAligned] on pages with a
 * keyboard: centered content would move with it.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    action: Action? = null,
    otherAction: Action? = null,
    isTopAligned: Boolean = false,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.huge),
        verticalArrangement = Arrangement.spacedBy(Space.medium, if (isTopAligned) Alignment.Top else Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hero(icon)
        PageTitle(title, Modifier.padding(top = Space.small), align = TextAlign.Center)
        Paragraph(text, align = TextAlign.Center)
        action?.let { MainAction(it.label, Modifier.padding(top = Space.small), onClick = it.onClick) }
        otherAction?.let { SecondaryAction(it.label, onClick = it.onClick) }
    }
}

@Composable
fun Hero(icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(Measure.hero).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(Measure.heroIcon)) }
}
