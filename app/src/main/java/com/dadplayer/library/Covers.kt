package com.dadplayer.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import com.dadplayer.podcasts.Http
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun coverBitmap(context: Context, track: Track, px: Int): Bitmap? =
    if (track.hasOnlineCover) onlineCover(context, track, px) else embeddedCover(context, track, px) ?: folderCover(context, track, px)

private val Track.hasOnlineCover get() = cover.startsWith("http")

private fun onlineCover(context: Context, track: Track, px: Int) =
    Http.image(track.cover, File(context.cacheDir, "podcasts"))?.let { decode(ImageDecoder.createSource(it), px) }

private fun embeddedCover(context: Context, track: Track, px: Int) =
    runCatching { open(context, track.uri.toUri()) { TagReader.picture(it) } }.getOrNull()
        ?.let { decode(ImageDecoder.createSource(ByteBuffer.wrap(it)), px) }

private fun folderCover(context: Context, track: Track, px: Int) =
    track.cover.ifEmpty { null }?.let { decode(ImageDecoder.createSource(context.contentResolver, it.toUri()), px) }

/** Sampled down to about [px]. In software memory, because Palette needs to read its pixels. */
private fun decode(source: ImageDecoder.Source, px: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / px))
    }
}.getOrNull()

/** What Coil loads: the cover of [track], from its file, its folder or the web. */
data class Cover(val track: Track) {
    /** Shared by every size of the same image. */
    val key get() = track.run { if (hasOnlineCover) cover else "cover:$id:$modified:$cover" }
}

class CoverFetcher(private val context: Context, private val cover: Cover, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val px = options.size.width.pxOrElse { DEFAULT_PX }.coerceIn(MIN_PX, MAX_PX)
        val bitmap = coverBitmap(context, cover.track, px) ?: throw IOException("no cover")
        ImageFetchResult(bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory(private val context: Context) : Fetcher.Factory<Cover> {
        override fun create(data: Cover, options: Options, imageLoader: ImageLoader) = CoverFetcher(context, data, options)
    }

    private companion object {
        const val DEFAULT_PX = 512
        const val MIN_PX = 96
        const val MAX_PX = 1024
    }
}

class CoverKeyer : Keyer<Cover> {
    override fun key(data: Cover, options: Options) = data.key
}
