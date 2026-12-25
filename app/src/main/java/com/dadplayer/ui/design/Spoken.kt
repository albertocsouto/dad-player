package com.dadplayer.ui.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * What a screen reader says about a control.
 *
 * The text must be read outside: in Material 3 1.5.0, reading a state that changes inside `semantics` crashes the app if the
 * button is off screen.
 */
fun Modifier.described(what: String, state: String? = null) = semantics {
    contentDescription = what
    if (state != null) stateDescription = state
}
