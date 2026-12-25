package com.dadplayer.library

import com.dadplayer.library.Ordering.alphabet

/**
 * The library, grouped for browsing. Songs under [kidsFolders] have their own section and are left out of the others, but
 * search and lookups find every song.
 */
class Index(tracks: List<Track>, kidsFolders: Set<String> = emptySet(), private val names: FallbackNames = FallbackNames()) {
    private val kidsTracks: List<Track>
    private val otherTracks: List<Track>

    init {
        val (kids, others) = tracks.partition { FolderSets.contains(kidsFolders, it.folder) }
        kidsTracks = kids
        otherTracks = others
    }

    val songs: List<Track> = songsOf(otherTracks)
    val albums: List<Album> = albumsOf(otherTracks)
    val artists: List<Artist> = artistsOf(albums)
    val genres: List<Genre> = genresOf(otherTracks)
    val folders: List<Folder> = foldersOf(otherTracks)

    val kidsSongs: List<Track> = songsOf(kidsTracks)
    val kidsAlbums: List<Album> = albumsOf(kidsTracks)
    private val kidsArtists = artistsOf(kidsAlbums)

    /** Every song, including children's music. */
    val allSongs: List<Track> get() = songs + kidsSongs

    /** Number of songs directly in each folder, including children's music. */
    val folderCounts: Map<String, Int> = tracks.groupingBy { it.folder }.eachCount()

    private val albumsByKey = (albums + kidsAlbums).associateBy { it.key }
    private val artistsByKey = (artists + kidsArtists).associateBy { it.key }
    private val genresByKey = genres.associateBy { it.key }
    private val foldersByPath = folders.associateBy { it.path }
    private val tracksById = tracks.associateBy { it.id }
    private val searchTextById by lazy {
        tracks.associate { it.id to "${it.title} ${it.artist} ${it.albumArtist} ${it.album}".simplified() }
    }

    fun album(key: String) = albumsByKey[key]
    fun artist(key: String) = artistsByKey[key]
    fun genre(key: String) = genresByKey[key]
    fun folder(path: String) = foldersByPath[path]
    fun track(id: Long) = tracksById[id]
    fun albumOf(track: Track) = albumsByKey[track.albumKey]

    /** Number of songs in a folder and its subfolders, including children's music. */
    fun songsUnder(folder: String) = folderCounts.filterKeys { it.startsWith(folder) }.values.sum()

    /** Finds what contains every word, ignoring case and accents. */
    fun search(query: String): Results {
        val words = query.simplified().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return Results(emptyList(), emptyList(), emptyList())
        fun matches(text: String) = words.all { it in text }
        return Results(
            albums = (albums + kidsAlbums).filter { matches("${it.title} ${it.artist}".simplified()) },
            artists = (artists + kidsArtists).filter { matches(it.name.simplified()) },
            songs = allSongs.filter { matches(searchTextById.getValue(it.id)) },
        )
    }

    private fun songsOf(tracks: List<Track>) =
        tracks.sortedWith(compareBy(alphabet) { track: Track -> track.title }.thenBy(alphabet) { it.artist })

    private fun albumsOf(tracks: List<Track>) = tracks.groupBy { it.albumKey }
        .map { (key, tracks) -> album(key, tracks) }
        .sortedWith(compareBy(alphabet) { album: Album -> album.title }.thenBy(alphabet) { it.artist })

    private fun album(key: String, tracks: List<Track>): Album {
        val artist = sharedArtist(tracks)
        return Album(
            key = key,
            title = tracks.first().album.ifBlank { names.noAlbum },
            artist = artist ?: names.variousArtists,
            hasVariousArtists = artist == null,
            year = tracks.maxOf { it.year },
            tracks = tracks.sortedWith(Ordering.byDiscAndTrack),
        )
    }

    private fun sharedArtist(tracks: List<Track>): String? {
        tracks.firstOrNull { it.albumArtist.isNotBlank() }?.let { return it.albumArtist }
        val allTheSame = tracks.distinctBy { it.artist.simplified() }.size == 1
        return if (allTheSame) tracks.first().artist.ifBlank { names.unknownArtist } else null
    }

    private fun artistsOf(albums: List<Album>) = albums.groupBy { it.artistKey }
        .map { (key, albums) ->
            Artist(key, albums.first().artist, albums.sortedWith(compareBy<Album> { it.year }.thenBy(alphabet) { it.title }))
        }
        .sortedWith(compareBy(alphabet) { it.name })

    private fun genresOf(tracks: List<Track>) = tracks
        .flatMap { track -> track.genreNames().map { it to track } }
        .groupBy { (name, _) -> name.simplified() }
        .map { (key, found) ->
            Genre(key, name = found.first().first, tracks = found.map { it.second }.distinct().sortedWith(Ordering.byArtistAndAlbum))
        }
        .sortedWith(compareBy(alphabet) { it.name })

    private fun Track.genreNames() = genre.split(';').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(names.noGenre) }

    private fun foldersOf(tracks: List<Track>) = tracks.groupBy { it.folder }
        .map { (path, tracks) -> Folder(path, tracks.sortedWith { a, b -> Ordering.compareNaturally(a.fileName, b.fileName) }) }
        .sortedWith(compareBy(alphabet) { it.path })
}
