@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.ui.design.AppColors
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.Appearance
import com.dadplayer.ui.design.ChoiceButtons
import com.dadplayer.ui.design.ChoiceRow
import com.dadplayer.ui.design.DARK_THEMES
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.LIGHT_THEMES
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.ThemeSettings
import com.dadplayer.ui.design.sideMargins

@Composable
fun ThemeSheet(settings: ThemeSettings, onDismiss: () -> Unit) {
    AppSheet(stringResource(R.string.theme), onDismiss, skipPartiallyExpanded = true) {
        ChoiceButtons(
            options = Appearance.entries,
            chosen = settings.appearance,
            onChoose = settings::choose,
            modifier = Modifier.fillMaxWidth().sideMargins(),
            label = { stringResource(it.title) },
        )
        ThemeGroup(stringResource(R.string.themes_light), LIGHT_THEMES, settings.light, settings::choose)
        ThemeGroup(stringResource(R.string.themes_dark), DARK_THEMES, settings.dark, settings::choose)
    }
}

@Composable
private fun ThemeGroup(title: String, themes: List<AppColors>, chosen: AppColors, onChoose: (AppColors) -> Unit) {
    SectionTitle(title)
    themes.forEach { theme ->
        ChoiceRow(
            theme.name,
            isChosen = theme == chosen,
            trailing = { if (theme.material) Details(stringResource(R.string.theme_wallpaper)) else Preview(theme) },
        ) { onChoose(theme) }
    }
}

@Composable
private fun Preview(theme: AppColors) {
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier.clip(shape).background(theme.background)
            .border(Space.hair / 2, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(Space.small),
        horizontalArrangement = Arrangement.spacedBy(Space.tiny),
    ) {
        listOf(theme.surface, theme.primary, theme.speaker, theme.headphones).forEach { color ->
            Box(Modifier.size(Space.large).clip(CircleShape).background(color))
        }
    }
}
