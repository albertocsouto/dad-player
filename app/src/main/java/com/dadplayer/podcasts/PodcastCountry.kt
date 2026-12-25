package com.dadplayer.podcasts

import android.content.SharedPreferences
import android.icu.util.ULocale
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.dadplayer.library.simplified
import java.text.Collator
import java.util.Locale

private const val KEY = "country"
private const val FALLBACK = "US"

/** Apple has no podcasts for the other countries: it answers with an error or an empty chart. */
private val WITH_PODCASTS = (
    "AE AF AG AI AL AM AO AR AT AU AZ BA BB BD BE BF BG BH BJ BM BN BO BR BS BT BW BY BZ CA CD CG CH CI CL CM CN CO CR CV CY CZ " +
        "DE DK DM DO DZ EC EE EG ES ET FI FJ FM FR GA GB GD GE GH GM GN GR GT GW GY HK HN HR HU ID IE IL IN IQ IS IT JM JO JP " +
        "KE KG KH KN KR KW KY KZ LA LB LC LK LR LT LU LV LY MA MD ME MG MK ML MM MN MO MR MS MT MU MV MW MX MY MZ " +
        "NA NE NG NI NL NO NP NR NZ OM PA PE PG PH PK PL PT PW PY QA RO RS RU RW SA SB SC SE SG SI SK SL SN SR ST SV SZ " +
        "TC TD TH TJ TM TN TO TR TT TW TZ UA UG US UY UZ VC VE VG VN VU XK YE ZA ZM ZW"
    ).split(" ")

/**
 * The country whose podcasts the [Directory] shows. Unless the user chooses one, it's the region of the phone's languages: it
 * needs no permission, and it's something the user has set instead of where they are.
 */
class PodcastCountry(private val prefs: SharedPreferences) {
    /** Null to follow the phone. */
    var chosen by mutableStateOf(prefs.getString(KEY, null))
        private set

    /** The first language of the phone may have no region, or one without podcasts. */
    val ofPhone: String
        get() {
            val languages = LocaleList.getDefault()
            return (0 until languages.size()).map { languages[it].country }.firstOrNull(::hasPodcasts) ?: FALLBACK
        }

    val current get() = chosen ?: ofPhone

    fun choose(country: String?) {
        chosen = country
        prefs.edit { putString(KEY, country) }
    }
}

fun hasPodcasts(country: String) = country in WITH_PODCASTS

data class Country(val code: String, val name: String)

fun countryName(code: String, language: Locale): String = Locale.Builder().setRegion(code).build().getDisplayCountry(language)

/** Judging by the main language of the [country]. */
fun usesLatinAlphabet(country: String) = ULocale.addLikelySubtags(ULocale.forLanguageTag("und-$country")).script == "Latn"

/** The countries with podcasts, sorted by their name in [language]. */
fun countriesWithPodcasts(language: Locale): List<Country> =
    WITH_PODCASTS.map { Country(it, countryName(it, language)) }.sortedWith(compareBy(Collator.getInstance(language)) { it.name })

fun List<Country>.matching(text: String) = text.simplified().let { words -> filter { words in it.name.simplified() } }
