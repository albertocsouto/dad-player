package com.dadplayer.ui.design

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

/** A scrollable row of options that keeps the chosen one fully visible. */
@Composable
fun <T> ChipRow(options: List<T>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    val scroll = rememberScrollState()
    var chosenRange by remember { mutableStateOf<IntRange?>(null) }
    val margin = with(LocalDensity.current) { LocalMargin.current.roundToPx() }
    KeepVisible(chosenRange, scroll)
    Row(
        modifier.fadingSides(scroll).horizontalScroll(scroll).sideMargins(),
        horizontalArrangement = Arrangement.spacedBy(Space.small),
    ) {
        options.forEach { option ->
            val isChosen = option == chosen
            FilterChip(
                selected = isChosen,
                onClick = { onChoose(option) },
                label = { Text(label(option)) },
                modifier = Modifier.onPlaced {
                    val start = margin + it.positionInParent().x.roundToInt()
                    if (isChosen) chosenRange = start..start + it.size.width
                },
            )
        }
    }
}

/** Scrolls only this row. `bringIntoView` would also scroll the pager that contains it, and leave it halfway. */
@Composable
private fun KeepVisible(place: IntRange?, scroll: ScrollState) {
    val fade = with(LocalDensity.current) { FADE_WIDTH.roundToPx() }
    var isFirstTime by remember { mutableStateOf(true) }
    LaunchedEffect(place) {
        if (place == null) return@LaunchedEffect
        val target = when {
            place.first - fade < scroll.value -> place.first - fade
            place.last + fade > scroll.value + scroll.viewportSize -> place.last + fade - scroll.viewportSize
            else -> scroll.value
        }
        if (isFirstTime) scroll.scrollTo(target) else scroll.animateScrollTo(target)
        isFirstTime = false
    }
}

@Composable
fun SwitchChip(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
    FilterChip(selected = on, onClick = { onChange(!on) }, label = { Text(label) })
