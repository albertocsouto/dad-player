@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay

/** Shorter waits don't show a progress indicator, which would only flicker. */
private const val SHOW_AFTER_MS = 300L

@Composable
fun LoadingSpinner(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) = LoadingIndicator(modifier, color)

/** Whether [isWaiting] has lasted long enough to show a progress indicator. */
@Composable
fun isTakingLong(isWaiting: Boolean = true): Boolean {
    val isTakingLong by produceState(false, isWaiting) {
        value = false
        if (isWaiting) delay(SHOW_AFTER_MS)
        value = isWaiting
    }
    return isTakingLong
}

@Composable
fun LoadingPage(text: String? = null, modifier: Modifier = Modifier.fillMaxSize()) {
    if (!isTakingLong()) return Box(modifier)
    Column(
        modifier.padding(Space.huge),
        verticalArrangement = Arrangement.spacedBy(Space.large, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingSpinner()
        text?.let { Paragraph(it, align = TextAlign.Center) }
    }
}

/** For part of a page. */
@Composable
fun InlineLoading() = LoadingPage(modifier = Modifier.fillMaxWidth())

/** Shown over the current content while newer content loads. It takes no space. */
@Composable
fun RefreshLine() {
    if (isTakingLong()) LinearProgressIndicator(Modifier.fillMaxWidth().height(Measure.line), gapSize = Space.none)
}

/** Keeps its space when it isn't [isWorking], so the layout doesn't change. */
@Composable
fun BusyLine(isWorking: Boolean = true) {
    Box(Modifier.fillMaxWidth().height(WavyProgressIndicatorDefaults.LinearContainerHeight)) {
        if (isWorking) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    }
}

/** [progress] goes from 0 to 1. */
@Composable
fun ProgressLine(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = Measure.progress,
) = LinearProgressIndicator(
    progress = { progress().coerceIn(0f, 1f) },
    color = color,
    trackColor = color.asTrackColor(),
    drawStopIndicator = {},
    gapSize = Space.none,
    modifier = modifier.fillMaxWidth().height(height),
)

@Composable
fun ProgressRing(progress: () -> Float) = CircularWavyProgressIndicator(progress, Modifier.size(Measure.bigIcon + Space.small))

/** The progress of playback: a wave while it [sounds], and a straight line when paused. */
@Composable
fun PlaybackWave(progress: () -> Float, color: Color, sounds: Boolean) = LinearWavyProgressIndicator(
    progress = progress,
    color = color,
    trackColor = color.asTrackColor(),
    stopSize = Space.none,
    amplitude = { if (sounds) 1f else 0f },
    modifier = Modifier.fillMaxWidth(),
)

@Composable
fun sliderColors(color: Color): SliderColors =
    SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = color.asTrackColor())
