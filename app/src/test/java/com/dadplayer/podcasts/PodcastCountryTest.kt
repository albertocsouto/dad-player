package com.dadplayer.podcasts

import android.content.Context
import android.os.LocaleList
import com.dadplayer.testing.AppTest
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PodcastCountryTest : AppTest() {
    private val prefs = app.getSharedPreferences("podcasts", Context.MODE_PRIVATE)
    private val languagesBefore = LocaleList.getDefault()
    private val spanish = Locale.forLanguageTag("es")

    @After fun restoreLanguages() = LocaleList.setDefault(languagesBefore)

    private fun countryWith(languages: String) = LocaleList.setDefault(LocaleList.forLanguageTags(languages)).let { PodcastCountry(prefs).current }

    @Test fun isTheRegionOfThePhone() {
        assertEquals("ES", countryWith("es-ES"))
        assertEquals("GB", countryWith("en-GB,es-ES"))
    }

    @Test fun skipsLanguagesWithoutPodcastsOfTheirOwn() {
        assertEquals("no region", "MX", countryWith("es,es-MX"))
        assertEquals("a region that isn't a country", "AR", countryWith("es-419,es-AR"))
        assertEquals("Apple has no podcasts for Andorra", "FR", countryWith("ca-AD,fr-FR"))
        assertEquals("US", countryWith("fr-MC"))
    }

    @Test fun theUserCanChooseAnotherAndGoBack() {
        assertEquals("ES", countryWith("es-ES"))
        PodcastCountry(prefs).choose("JP")
        assertEquals("JP", PodcastCountry(prefs).current)
        assertEquals("ES", PodcastCountry(prefs).ofPhone)
        PodcastCountry(prefs).choose(null)
        assertNull(PodcastCountry(prefs).chosen)
        assertEquals("ES", PodcastCountry(prefs).current)
    }

    @Test fun countriesAreSortedInTheLanguageOfTheApp() {
        val names = countriesWithPodcasts(spanish).map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertEquals(listOf("Albania", "Alemania"), names.filter { it.startsWith("Al") })
        assertEquals("accents don't send a name to the end", names.indexOf("Emiratos Árabes Unidos") - 1, names.indexOf("El Salvador"))
        assertEquals("Germany", countryName("DE", Locale.ENGLISH))
    }

    @Test fun knowsWhichCountriesUseTheLatinAlphabet() {
        assertEquals(listOf("ES", "US", "BR", "VN", "XK"), listOf("ES", "US", "JP", "BR", "RU", "GR", "MA", "IL", "VN", "XK").filter(::usesLatinAlphabet))
    }

    @Test fun findsCountriesByPartOfTheirName() {
        val countries = countriesWithPodcasts(spanish)
        fun find(text: String) = countries.matching(text).map { it.code }
        assertEquals(listOf("ES"), find("espana"))
        assertEquals(setOf("AE", "US", "GB"), find(" UNIDO").toSet())
        assertEquals(countries.size, find("").size)
        assertEquals(emptyList<String>(), find("andorra"))
    }
}
