package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** An option of a list where only one can be chosen. */
@Composable
fun ChoiceRow(text: String, isChosen: Boolean, trailing: @Composable () -> Unit = {}, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = isChosen, onClick = onChoose, role = Role.RadioButton)
            .heightIn(min = Measure.touch)
            .sideMargins(vertical = Space.small),
        horizontalArrangement = Arrangement.spacedBy(Space.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isChosen, onClick = null)
        Paragraph(text, Modifier.weight(1f))
        trailing()
    }
}
