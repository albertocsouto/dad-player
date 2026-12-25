@file:OptIn(UnstableApi::class)

package com.dadplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.dadplayer.library.Track

internal val MediaItem.trackId get() = mediaId.toLongOrNull()

internal val MediaItem.track get() = localConfiguration?.tag as? Track

/** The cache key is the track's id so that a downloaded episode can be found whatever its URL is now. */
internal fun Track.toMediaItem(artistLabel: String): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setCustomCacheKey(id.toString())
    .setTag(this)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artistLabel)
            .setAlbumTitle(album)
            .setAlbumArtist(albumArtist)
            .setTrackNumber(track.takeIf { it > 0 })
            .setDiscNumber(disc.takeIf { it > 0 })
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .build(),
    )
    .build()
