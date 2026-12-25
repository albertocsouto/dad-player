package com.dadplayer.library

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupsTest {
    private var nextId = 1L
    private fun t(
        title: String,
        artist: String = "",
        albumArtist: String = "",
        album: String = "",
        genre: String = "",
        track: Int = 0,
        disc: Int = 0,
        folder: String = "Music/",
        fileName: String = "$title.mp3",
    ) = Track(nextId++, title, artist, albumArtist, album, genre, track = track, disc = disc, folder = folder, fileName = fileName)

    @Test fun albumTracksByDiscThenTrack() {
        val index = Index(
            listOf(
                t("d2t1", "A", album = "X", track = 1, disc = 2),
                t("d1t10", "A", album = "X", track = 10, disc = 1),
                t("d1t2", "A", album = "X", track = 2, disc = 1),
                t("sin número", "A", album = "X"),
            ),
        )
        assertEquals(listOf("d1t2", "d1t10", "sin número", "d2t1"), index.albums.single().tracks.map { it.title })
        assertEquals(2, index.albums.single().discs)
    }

    @Test fun compilationWithoutAlbumArtistIsOneAlbumPerFolder() {
        val index = Index(
            listOf(
                t("1", "Uno", album = "Éxitos", folder = "Music/Exitos/"),
                t("2", "Dos", album = "Éxitos", folder = "Music/Exitos/"),
                t("3", "Tres", album = "Éxitos", folder = "Music/Otros/"),
            ),
        )
        assertEquals(listOf("Tres", "Various artists"), index.albums.map { it.artist }.sorted())
        assertEquals(listOf("Various artists"), index.albums.filter { it.hasVariousArtists }.map { it.artist })
    }

    @Test fun albumArtistJoinsFoldersAndSeparatesNamesakes() {
        val index = Index(
            listOf(
                t("1", "Uno", albumArtist = "Varios", album = "Hits", folder = "Music/a/"),
                t("2", "Dos", albumArtist = "Varios", album = "hits", folder = "Music/b/"),
                t("3", "Grupo", albumArtist = "Grupo", album = "Hits"),
            ),
        )
        assertEquals(2, index.albums.size)
        assertEquals(2, index.albums.first { it.artist == "Varios" }.tracks.size)
        assertEquals(listOf("Grupo", "Varios"), index.artists.map { it.name })
    }

    @Test fun cdFoldersAreOneAlbum() {
        val index = Index(
            listOf(
                t("1", "A", album = "Doble", disc = 1, folder = "Music/Doble/CD1/"),
                t("2", "A", album = "Doble", disc = 2, folder = "Music/Doble/CD 2/"),
            ),
        )
        assertEquals(1, index.albums.size)
    }

    @Test fun emptyTagsFallBackToFileAndFolder() {
        val row = FileRow(7, "content://x", "03 Canción.flac", "Music/Grupo/Disco/", 1, 1, durationMs = 1000)
        val track = track(row, Tags())
        assertEquals("03 Canción", track.title)
        assertEquals("Disco", track.album)
        assertEquals("Unknown artist", Index(listOf(track)).albums.single().artist)
    }

    @Test fun ownTagsWinAndAndroidFillsTheGaps() {
        val row =
            FileRow(7, "content://x", "a.mp3", "Music/", 1, 1, tags = Tags(title = "MediaStore", artist = "MS", year = 1990, disc = 1))
        val track = track(row, Tags(title = "Archivo", disc = 2))
        assertEquals(listOf("Archivo", "MS", "1990", "2"), listOf(track.title, track.artist, "${track.year}", "${track.disc}"))
    }

    @Test fun genresSplitAndUnknown() {
        val index = Index(listOf(t("1", genre = "Rock; Pop"), t("2", genre = "rock"), t("3")))
        assertEquals(listOf("No genre", "Pop", "Rock"), index.genres.map { it.name })
        assertEquals(2, index.genre("rock")!!.tracks.size)
    }

    @Test fun searchIgnoresCaseAndAccents() {
        val index = Index(listOf(t("Canción del Mar", "Niña Pastori", album = "Éxitos"), t("Otra", "Otro")))
        assertEquals(listOf("Canción del Mar"), index.search("CANCION nina").songs.map { it.title })
        assertEquals(1, index.search("exitos").albums.size)
        assertTrue(index.search("  ").isEmpty)
    }

    @Test fun namesFollowTheOrderOfTheLanguage() {
        fun sorted(language: String, vararg names: String) = names.sortedWith(alphabetOf(Locale.forLanguageTag(language)))
        assertEquals(listOf("Nube", "Ñu", "Oso"), sorted("es", "Oso", "Ñu", "Nube"))
        assertEquals(listOf("Ñu", "Nube", "Oso"), sorted("en", "Oso", "Ñu", "Nube"))
        assertEquals(listOf("Zebra", "Ärlig"), sorted("sv", "Ärlig", "Zebra"))
        assertEquals(listOf("Ärger", "Zebra"), sorted("de", "Zebra", "Ärger"))
        assertEquals("accents and case don't count", 0, alphabetOf(Locale.ENGLISH).compare("Éxito", "exito"))
    }

    @Test fun naturalFileOrder() {
        val names = listOf("10 b.mp3", "2 a.mp3", "1 c.mp3", "02 d.mp3")
        assertEquals(listOf("1 c.mp3", "2 a.mp3", "02 d.mp3", "10 b.mp3"), names.sortedWith(Ordering::compareNaturally))
    }

    private fun album(title: String, artist: String, year: Int) = Album(title, title, artist, year, listOf(t(title, artist, album = title)))

    @Test fun albumsByYearNewestFirstUnknownLast() {
        val albums = listOf(album("A", "x", 2003), album("B", "y", 1999), album("C", "z", 0), album("D", "w", 2010))
        assertEquals(listOf("D", "A", "B", "C"), Ordering.sortAlbums(albums, Sort.YEAR, reversed = false).map { it.title })
        assertEquals(listOf("B", "A", "D", "C"), Ordering.sortAlbums(albums, Sort.YEAR, reversed = true).map { it.title })
    }

    @Test fun albumsByTitleAndByArtist() {
        val albums = listOf(album("B", "x", 2003), album("a", "z", 1999), album("C", "Á", 0))
        assertEquals(listOf("a", "B", "C"), Ordering.sortAlbums(albums, Sort.TITLE, reversed = false).map { it.title })
        assertEquals(listOf("C", "B", "a"), Ordering.sortAlbums(albums, Sort.TITLE, reversed = true).map { it.title })
        assertEquals(listOf("C", "B", "a"), Ordering.sortAlbums(albums, Sort.ARTIST, reversed = false).map { it.title })
    }

    @Test fun songsByTitle() {
        val songs = listOf(t("b", "A"), t("a", "B"), t("a", "A"))
        assertEquals(listOf("A", "B", "A"), Ordering.sortSongs(songs, Sort.TITLE, reversed = false).map { it.artist })
    }

    @Test fun everyPageFindsItsMusic() {
        val songs = listOf(
            t("Uno", "Ana", album = "Disco", genre = "Rock", track = 1, folder = "Music/Ana/Disco/"),
            t("Dos", "Ana", album = "Otro", genre = "Pop", folder = "Music/Ana/Otro/"),
        )
        val index = Index(songs)
        val album = index.albums.first { it.title == "Disco" }
        assertEquals(album, index.album(album.key))
        assertEquals(songs[0], album.cover)
        val artist = index.artist(index.artists.single().key)!!
        assertEquals(songs.toSet(), artist.tracks.toSet())
        assertEquals(artist.albums.first().cover, artist.cover)
        assertEquals(listOf("Uno"), index.genre(index.genres.first { it.name == "Rock" }.key)!!.tracks.map { it.title })
        val folder = index.folder("Music/Ana/Otro/")!!
        assertEquals(listOf("Otro", "Music/Ana"), listOf(folder.name, folder.parent))
        assertEquals(2, index.songsUnder("Music/"))
    }

    @Test fun albumsSameYearByArtist() {
        val albums = listOf(album("A", "Zeta", 2000), album("B", "Alfa", 2000))
        assertEquals(listOf("B", "A"), Ordering.sortAlbums(albums, Sort.YEAR, reversed = false).map { it.title })
    }

    @Test fun songsByYearKeepAlbumTrackOrder() {
        val songs = listOf(
            t("viejo", "A", album = "Viejo", track = 1).copy(year = 1990),
            t("dos", "A", album = "Nuevo", track = 2).copy(year = 2020),
            t("uno", "A", album = "Nuevo", track = 1).copy(year = 2020),
        )
        assertEquals(listOf("uno", "dos", "viejo"), Ordering.sortSongs(songs, Sort.YEAR, reversed = false).map { it.title })
        assertEquals(listOf("viejo", "uno", "dos"), Ordering.sortSongs(songs, Sort.YEAR, reversed = true).map { it.title })
    }

    @Test fun reversedArtistKeepsTrackOrder() {
        val songs = listOf(t("b2", "B", album = "X", track = 2), t("a1", "A", album = "Y", track = 1), t("b1", "B", album = "X", track = 1))
        assertEquals(listOf("b1", "b2", "a1"), Ordering.sortSongs(songs, Sort.ARTIST, reversed = true).map { it.title })
    }

    @Test fun foldersSortTracksNaturally() {
        val index = Index(listOf(t("x", fileName = "10.mp3"), t("y", fileName = "9.mp3")))
        assertEquals(listOf("9.mp3", "10.mp3"), index.folders.single().tracks.map { it.fileName })
    }

    @Test fun kidsFoldersHaveTheirOwnSection() {
        val mine = t("Mía", "Grupo", album = "Disco", folder = "Music/Rock/")
        val peppa = t("Pollitos", "Coro", album = "Cole", folder = "Music/Infantil/Cole/")
        val index = Index(listOf(mine, peppa), kidsFolders = setOf("Music/Infantil/"))
        assertEquals(listOf("Disco"), index.albums.map { it.title })
        assertEquals(listOf("Cole"), index.kidsAlbums.map { it.title })
        assertEquals(listOf("Mía"), index.songs.map { it.title })
        assertEquals(listOf("Music/Rock/"), index.folders.map { it.path })
        assertEquals("queues and playlists still find it", peppa, index.track(peppa.id))
        assertEquals(listOf("Pollitos"), index.search("pollitos").songs.map { it.title })
        assertEquals("Cole", index.albumOf(peppa)?.title)
    }
}
