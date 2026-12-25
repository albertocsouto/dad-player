@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabIndicatorScope
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The tabs of a [pager]. The indicator follows the pages, also while the user drags them. */
@Composable
fun <T> AppTabs(tabs: List<T>, pager: PagerState, label: @Composable (T) -> String) {
    val scope = rememberCoroutineScope()
    PrimaryTabRow(selectedTabIndex = pager.targetPage, indicator = { TabIndicator(pager) }) {
        tabs.forEachIndexed { position, tab ->
            TextTab(label(tab), isChosen = position == pager.targetPage) {
                scope.launch { pager.animateScrollToPage(position, animationSpec = Motion.sliding) }
            }
        }
    }
}

@Composable
private fun TabIndicatorScope.TabIndicator(pager: PagerState) {
    val followingPager = Modifier.tabIndicatorLayout { line, constraints, tabs ->
        val placeable = line.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val middle = tabs.first().width.toPx() * (pager.currentPage + pager.currentPageOffsetFraction + 0.5f)
            placeable.placeRelative((middle - placeable.width / 2).roundToInt(), constraints.maxHeight - placeable.height)
        }
    }
    TabRowDefaults.PrimaryIndicator(followingPager, width = Measure.touch)
}

@Composable
private fun TextTab(text: String, isChosen: Boolean, onClick: () -> Unit) {
    val style = MaterialTheme.typography.titleSmall
    Tab(selected = isChosen, onClick = onClick, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
        Box(Modifier.height(Measure.touch).padding(horizontal = Space.tiny), contentAlignment = Alignment.Center) {
            ShrinkingText(text, style, fontWeight = if (isChosen) FontWeight.Bold else null)
        }
    }
}

/** The views of a tab, with their [actions]. The space for one action is always reserved, so the chips don't move. */
@Composable
fun <T> ChipBar(
    options: List<T>,
    chosen: T,
    onChoose: (T) -> Unit,
    label: @Composable (T) -> String,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.heightIn(min = Measure.bigTouch).padding(end = Space.tiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChipRow(options, chosen, onChoose, Modifier.weight(1f), label)
        Row(Modifier.widthIn(min = Measure.touch), content = actions)
    }
}
