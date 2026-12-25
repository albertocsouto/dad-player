@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

private const val FIXED_HEIGHT_RATIO = 0.75f

/** Lets the content of a sheet [close] it with its animation, and then run something. */
class SheetScope(private val lower: (then: () -> Unit) -> Unit) {
    fun close(then: () -> Unit = {}) = lower(then)
}

/**
 * A bottom sheet.
 *
 * @param skipPartiallyExpanded opens it fully, for content that wouldn't make sense cut in half.
 * @param hasFixedHeight keeps the same height whatever the content, for content that loads later. Otherwise the sheet would
 *   jump.
 * @param scrollsItself whether the content already scrolls.
 */
@Composable
fun AppSheet(
    title: String,
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = false,
    hasFixedHeight: Boolean = false,
    scrollsItself: Boolean = false,
    besideTitle: (@Composable () -> Unit)? = null,
    content: @Composable SheetScope.() -> Unit,
) {
    val states = if (skipPartiallyExpanded || hasFixedHeight) setOf(SheetValue.Hidden, SheetValue.Expanded) else SheetValue.entries.toSet()
    val isLight = !LocalDark.current
    val place = rememberBottomSheetState(SheetValue.Hidden, enabledValues = states)
    val scope = rememberCoroutineScope()
    val sheet = SheetScope { then ->
        scope.launch { place.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = place,
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = isLight, isAppearanceLightNavigationBars = isLight),
    ) {
        CompositionLocalProvider(LocalMargin provides Space.wide) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Measure.touch).padding(start = Space.wide, end = Space.medium, bottom = Space.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageTitle(title, Modifier.weight(1f))
                besideTitle?.invoke()
            }
            val scroll = if (scrollsItself) Modifier else Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.wide)
            Column(if (hasFixedHeight) Modifier.fillMaxHeight(FIXED_HEIGHT_RATIO) then scroll else scroll) { sheet.content() }
        }
    }
}
