package com.dadplayer.library

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

enum class Sort { TITLE, ARTIST, YEAR }

/** The alphabetical order of a [language], ignoring case and accents. In Spanish, "ñ" is a letter of its own after "n". */
fun alphabetOf(language: Locale): Collator = Collator.getInstance(language).apply { strength = Collator.PRIMARY }

/** Sorting for music: in the order of the phone's language, and comparing the numbers in names as numbers. */
object Ordering {
    val alphabet: Collator = alphabetOf(Locale.getDefault())

    /** By disc and track number. Tracks without a number go last, by file name. */
    val byDiscAndTrack: Comparator<Track> = compareBy<Track> { it.disc.coerceAtLeast(1) }
        .thenBy { if (it.track > 0) it.track else Int.MAX_VALUE }
        .thenComparator { a, b -> compareNaturally(a.fileName, b.fileName) }

    val byArtistAndAlbum: Comparator<Track> = compareBy(alphabet) { track: Track -> track.mainArtist }
        .thenBy(alphabet) { it.album }
        .then(byDiscAndTrack)

    private val byAlbum: Comparator<Track> = compareBy(alphabet) { track: Track -> track.album }.then(byDiscAndTrack)

    private val byYearAndTitle: Comparator<Album> = compareBy<Album> { it.year }.thenBy(alphabet) { it.title }

    private val byArtistAndTitle: Comparator<Album> = compareBy(alphabet) { album: Album -> album.artist }.thenBy(alphabet) { it.title }

    private val Track.mainArtist get() = albumArtist.ifBlank { artist }

    /**
     * Sorts by title or artist from A to Z, or by year from the newest. [reversed] affects only that criterion, not the ones
     * that break ties. Albums without a year always go last.
     */
    fun sortAlbums(albums: List<Album>, sort: Sort, reversed: Boolean): List<Album> = when (sort) {
        Sort.TITLE -> ordered(albums, compareBy(alphabet) { it.title }, compareBy(alphabet) { it.artist }, reversed)
        Sort.ARTIST -> ordered(albums, compareBy(alphabet) { it.artist }, byYearAndTitle, reversed)
        Sort.YEAR -> byYear(albums, { it.year }, byArtistAndTitle, reversed)
    }

    /** Like [sortAlbums]. The songs of an album stay in disc and track order. */
    fun sortSongs(songs: List<Track>, sort: Sort, reversed: Boolean): List<Track> = when (sort) {
        Sort.TITLE -> ordered(songs, compareBy(alphabet) { it.title }, compareBy(alphabet) { it.artist }, reversed)
        Sort.ARTIST -> ordered(songs, compareBy(alphabet) { it.mainArtist }, byAlbum, reversed)
        Sort.YEAR -> byYear(songs, { it.year }, byArtistAndAlbum, reversed)
    }

    private fun <T> ordered(items: List<T>, main: Comparator<T>, rest: Comparator<T>, reversed: Boolean) =
        items.sortedWith((if (reversed) main.reversed() else main).then(rest))

    private fun <T> byYear(items: List<T>, year: (T) -> Int, rest: Comparator<T>, oldestFirst: Boolean): List<T> {
        val (known, unknown) = items.partition { year(it) > 0 }
        return ordered(known, compareByDescending(year), rest, oldestFirst) + unknown.sortedWith(rest)
    }

    /** Compares numbers by value: "2 b" goes before "10 a". */
    fun compareNaturally(a: String, b: String): Int {
        val aParts = numbersAndWords(a)
        val bParts = numbersAndWords(b)
        val firstDifference = aParts.zip(bParts, ::compareParts).firstOrNull { it != 0 }
        return firstDifference ?: (aParts.size - bParts.size)
    }

    private fun numbersAndWords(text: String) = Regex("""\d+|\D+""").findAll(text).map { it.value }.toList()

    private fun compareParts(a: String, b: String): Int {
        if (!a[0].isDigit() || !b[0].isDigit()) return alphabet.compare(a, b)
        return compareBy<String> { it.length }.then(naturalOrder()).compare(a.trimStart('0'), b.trimStart('0'))
    }
}

/** Lower case, without accents and with single spaces, to compare names. */
fun String.simplified(): String = Normalizer.normalize(this, Normalizer.Form.NFD)
    .replace(Regex("""\p{Mn}+"""), "")
    .lowercase(Locale.ROOT)
    .replace(Regex("""\s+"""), " ")
    .trim()
