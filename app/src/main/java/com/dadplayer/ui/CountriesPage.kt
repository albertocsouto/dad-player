package com.dadplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.podcasts.PodcastCountry
import com.dadplayer.podcasts.countriesWithPodcasts
import com.dadplayer.podcasts.countryName
import com.dadplayer.podcasts.matching
import com.dadplayer.ui.design.ChoiceRow
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.SearchField
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.sideMargins

/** Chooses the country of the podcast directory, or goes back to the phone's. */
@Composable
fun CountriesPage() {
    val country = LocalContext.current.app.podcastCountry
    val nav = LocalNav.current
    val language = appLocale()
    val countries = remember(language) { countriesWithPodcasts(language) }
    var text by rememberSaveable { mutableStateOf("") }
    val found = remember(countries, text) { countries.matching(text) }
    fun choose(code: String?) {
        country.choose(code)
        nav.back()
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.padding(start = Space.large, end = Space.tiny, top = Space.small, bottom = Space.small)) {
            SearchField(text, stringResource(R.string.find_country), focusOnOpening = false) { text = it }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (text.isBlank()) {
                item(key = "automatic") { ChoiceRow(country.automaticText(), isChosen = country.chosen == null) { choose(null) } }
            }
            items(found, key = { it.code }) { option ->
                ChoiceRow(option.name, isChosen = option.code == country.chosen) { choose(option.code) }
            }
            if (found.isEmpty()) {
                item(key = "none") { Paragraph(stringResource(R.string.no_country_found), Modifier.sideMargins(vertical = Space.medium)) }
            }
        }
    }
}

@Composable
private fun PodcastCountry.automaticText() = stringResource(R.string.country_automatic, countryName(ofPhone, appLocale()))

/** Such as "Spain", or "Automatic (Spain)" unless the user has chosen it. */
@Composable
fun PodcastCountry.description() = chosen?.let { countryName(it, appLocale()) } ?: automaticText()
