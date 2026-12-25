package com.dadplayer.library

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagReaderTest {
    private fun file(name: String) = ArrayBytes(javaClass.getResourceAsStream("/tags/$name")!!.readBytes())
    private val cover = javaClass.getResourceAsStream("/tags/cover.png")!!.readBytes()

    /** The tags that `make.sh` writes in every complete file. */
    private val full = Tags(
        title = "Canción ñ", artist = "Artista Uno", albumArtist = "Varios Artistas", album = "Álbum Prueba",
        genre = "Rock", year = 2003, track = 3, disc = 2, compilation = true,
    )

    @Test fun id3v23() = assertEquals(full, TagReader.read(file("v23.mp3")))

    @Test fun id3v24() = assertEquals(full, TagReader.read(file("v24.mp3")))

    @Test fun flac() = assertEquals(full, TagReader.read(file("t.flac")))

    @Test fun oggVorbis() = assertEquals(full, TagReader.read(file("t.ogg")))

    @Test fun opus() = assertEquals(full, TagReader.read(file("t.opus")))

    @Test fun mp4() = assertEquals(full, TagReader.read(file("t.m4a")))

    @Test fun wavInfo() = assertEquals(
        Tags(title = "Canción ñ", artist = "Artista Uno", album = "Álbum Prueba", genre = "Rock", year = 2003, track = 3),
        TagReader.read(file("t.wav")),
    )

    @Test fun id3v1() = assertEquals(
        Tags(title = "Solo v1", artist = "Viejo", album = "Antiguo", genre = "Rock", year = 1999, track = 7),
        TagReader.read(file("v1.mp3")),
    )

    @Test fun noTags() = assertEquals(Tags(), TagReader.read(file("notags.mp3")))

    @Test fun garbageIsNotAnError() = assertEquals(Tags(), TagReader.read(ArrayBytes(ByteArray(300) { it.toByte() })))

    @Test fun pictures() {
        for (name in listOf("v23.mp3", "v24.mp3", "t.flac", "t.m4a", "pic.opus")) {
            assertArrayEquals(name, cover, TagReader.picture(file(name)))
        }
        assertNull(TagReader.picture(file("t.opus")))
        assertNull(TagReader.picture(file("notags.mp3")))
    }

    @Test fun id3v24MultipleValuesAndNumericGenre() {
        val tag = id3(4, frame("TPE1", 3, "Uno\u0000Dos"), frame("TCON", 3, "17\u0000(RX)"), frame("TRCK", 3, "04/10"))
        assertEquals(Tags(artist = "Uno; Dos", genre = "Rock; Remix", track = 4), TagReader.read(ArrayBytes(tag)))
    }

    @Test fun id3v23Utf16AndAlbumArtistInTxxx() {
        val utf16 = byteArrayOf(1) + "\uFEFFNiño".toByteArray(Charsets.UTF_16LE)
        val txxx = byteArrayOf(0) + "ALBUM ARTIST\u0000Grupo".toByteArray(Charsets.ISO_8859_1)
        val tag = id3(3, rawFrame("TIT2", utf16), rawFrame("TXXX", txxx), frame("TCON", 0, "(17)"))
        assertEquals(Tags(title = "Niño", albumArtist = "Grupo", genre = "Rock"), TagReader.read(ArrayBytes(tag)))
    }

    @Test fun id3v23WholeTagUnsynchronised() {
        val titleWithFF = byteArrayOf(0, 'A'.code.toByte(), 0xFF.toByte(), 'B'.code.toByte())
        val stored = unsynchronised(rawFrame("TIT2", titleWithFF))
        val tag = header(3, flags = 0x80, size = stored.size) + stored
        assertEquals("AÿB", TagReader.read(ArrayBytes(tag)).title)
    }

    private fun id3v22(id: String, text: String) = id.toByteArray() + byteArrayOf(0, 0, (text.length + 1).toByte(), 0) + text.toByteArray(Charsets.ISO_8859_1)

    @Test fun id3v22HasShortFrames() {
        val tag = id3(2, id3v22("TT2", "Vieja"), id3v22("TP1", "Ana"))
        assertEquals(Tags(title = "Vieja", artist = "Ana"), TagReader.read(ArrayBytes(tag)))
    }

    private fun withExtendedHeader(version: Int, vararg extended: Byte): ByteArray {
        val body = extended + frame("TIT2", 0, "Uno") + ByteArray(16)
        return header(version, flags = 0x40, body.size) + body
    }

    @Test fun id3MayHaveAnExtendedHeader() {
        assertEquals("Uno", TagReader.read(ArrayBytes(withExtendedHeader(3, 0, 0, 0, 6, 0, 0, 0, 0, 0, 0))).title)
        assertEquals("Uno", TagReader.read(ArrayBytes(withExtendedHeader(4, 0, 0, 0, 6, 1, 0))).title)
        assertEquals("a tag cut short", Tags(), TagReader.read(ArrayBytes(header(3, flags = 0x40, size = 20) + ByteArray(2))))
    }

    private fun flagged(flags: Int, vararg before: Byte) = rawFrame("TIT2", before + byteArrayOf(0) + "Uno".toByteArray(), flags)

    @Test fun id3FramesMayCarryExtraBytes() {
        val grouped = listOf(3 to flagged(0x20, 9), 4 to flagged(0x40, 9), 4 to flagged(0x41, 9, 0, 0, 0, 4))
        grouped.forEach { (version, frame) -> assertEquals("Uno", TagReader.read(ArrayBytes(id3(version, frame))).title) }
        val encrypted = listOf(3 to flagged(0x40), 4 to flagged(0x04))
        encrypted.forEach { (version, frame) -> assertNull(TagReader.read(ArrayBytes(id3(version, frame))).title) }
    }

    @Test fun aPictureMayHaveATitleInUtf16() {
        val picture = byteArrayOf(7, 7, 7)
        val title = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "ab".toByteArray(Charsets.UTF_16LE) + ByteArray(2)
        val body = byteArrayOf(1) + "image/png\u0000".toByteArray() + byteArrayOf(3) + title + picture
        assertArrayEquals(picture, TagReader.picture(ArrayBytes(id3(3, rawFrame("APIC", body)))))
    }

    @Test fun aWavMayCarryAnId3Tag() {
        val tag = id3(3, frame("TIT2", 0, "Uno"))
        val chunk = "id3 ".toByteArray() + byteArrayOf(tag.size.toByte(), 0, 0, 0) + tag
        assertEquals("Uno", TagReader.read(ArrayBytes("RIFF".toByteArray() + ByteArray(4) + "WAVE".toByteArray() + chunk)).title)
    }

    private fun atom(type: String, vararg content: ByteArray): ByteArray {
        val body = content.fold(ByteArray(0)) { a, b -> a + b }
        return byteArrayOf(0, 0, 0, (body.size + 8).toByte()) + type.toByteArray(Charsets.ISO_8859_1) + body
    }

    @Test fun anMp4MayHaveANumericGenre() {
        val genre = atom("gnre", atom("data", ByteArray(8), byteArrayOf(0, 18)))
        val tags = atom("moov", atom("udta", atom("meta", ByteArray(4), atom("ilst", genre))))
        assertEquals("Rock", TagReader.read(ArrayBytes(atom("ftyp", "M4A ".toByteArray()) + tags)).genre)
    }

    @Test fun anOggCutShortHasNoTags() {
        assertEquals(Tags(), TagReader.read(file("t.ogg").let { ArrayBytes(it.read(0, 58)) }))
    }

    private fun unsynchronised(frames: ByteArray) = ByteArrayOutputStream().apply {
        frames.forEach {
            write(it.toInt())
            if (it == 0xFF.toByte()) write(0)
        }
    }.toByteArray()

    @Test fun values() {
        assertEquals(2003, TagReader.year("2003-05-01"))
        assertNull(TagReader.year("sin año"))
        assertEquals(3, TagReader.number("3/12"))
        assertNull(TagReader.number("0"))
        assertNull(TagReader.clean("  <unknown> "))
        assertEquals(listOf("Rock", "Pop"), TagReader.genres("(17)Rock; Pop"))
    }

    private fun header(version: Int, flags: Int, size: Int) = byteArrayOf(
        'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), version.toByte(), 0, flags.toByte(),
        (size shr 21 and 0x7F).toByte(), (size shr 14 and 0x7F).toByte(), (size shr 7 and 0x7F).toByte(), (size and 0x7F).toByte(),
    )

    private fun id3(version: Int, vararg frames: ByteArray): ByteArray {
        require(frames.all { it.size < 128 }) { "plain and synchsafe sizes only agree under 128 bytes" }
        val padding = ByteArray(16)
        val body = frames.fold(ByteArray(0)) { a, f -> a + f } + padding
        return header(version, 0, body.size) + body
    }

    private fun frame(id: String, encoding: Int, text: String) = rawFrame(id, byteArrayOf(encoding.toByte()) + text.toByteArray(if (encoding == 3) Charsets.UTF_8 else Charsets.ISO_8859_1))

    private fun rawFrame(id: String, body: ByteArray, flags: Int = 0) = id.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(
        (body.size shr 24).toByte(),
        (body.size shr 16).toByte(),
        (body.size shr 8).toByte(),
        body.size.toByte(),
        0,
        flags.toByte(),
    ) + body

    @Test fun oldFilesMayUseLatin1() {
        assertEquals("Canción ñ", "Canción ñ".toByteArray(Charsets.UTF_8).utf8OrLatin1())
        assertEquals("Canción ñ", "Canción ñ".toByteArray(Charsets.ISO_8859_1).utf8OrLatin1())
    }
}
