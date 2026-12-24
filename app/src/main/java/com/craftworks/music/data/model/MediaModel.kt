package com.craftworks.music.data.model

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import androidx.core.net.toUri
import androidx.media.utils.MediaConstants.METADATA_KEY_IS_EXPLICIT
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.StarRating
import com.craftworks.music.R
import com.craftworks.music.data.providers.media.MediaProvider
import com.craftworks.music.managers.MediaProviderManager
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

abstract class MediaModel
{
    abstract val providerId: String
    abstract val providerType: ProviderType
    abstract val id: String

    fun getProvider(): MediaProvider? {
        return MediaProviderManager.getProvider(providerId)
    }

    @Serializable
    data class Album(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,
        val albumArtistName: String? = "Unknown Artist",
        val artists: List<Artist> = listOf(),
        val comment: String? = null,
        val createdAt: String? = null,
        val durationMs: Int = 0,
        val explicit: Boolean? = null,
        val genres: List<Genre> = listOf(),
        val imageId: String? = null,
        val imageUrl: String? = null,
        val isCompilation: Boolean? = null,
        val lastPlayedAt: String? = null,
        val mbzId: String? = null,
        val mbzReleaseGroupId: String? = null,
        val name: String,
        val originalDate: String? = null,
        val originalYear: Int? = null,
        val participants: Map<String, List<Artist>> = mapOf(),
        val playCount: Double? = null,
        val recordLabels: List<String> = listOf(),
        val releaseDate: String? = null,
        val releaseType: String? = null,
        val releaseTypes: List<String> = listOf(),
        val releaseYear: Int? = null,
        val size: Int? = null,
        val songCount: Int? = null,
        val songs: List<Song> = listOf(),
        val sortName: String? = null,
        val tags: Map<String, List<String>> = mapOf(),
        val updatedAt: String? = null,
        val userFavorite: Boolean? = null,
        val userRating: Int? = null,
        val version: String? = null
    ) : MediaModel() {
        fun toMediaItem(): MediaItem {
            return toMediaItem(getProvider())
        }
        fun toMediaItem(provider: MediaProvider?): MediaItem {
            val mediaMetadata =
                MediaMetadata.Builder()
                    .setTitle(this.name)
                    .setArtist(this.albumArtistName)
                    .setAlbumTitle(this.name)
                    .setDisplayTitle(this.name)
                    .setAlbumArtist(this.albumArtistName)
                    .setArtworkUri(this.imageId?.let { provider?.getImageUrl(it, LibraryType.ALBUM, 300)?.toUri() })
                    .setRecordingYear(this.releaseYear)
                    .setDurationMs(this.durationMs.toLong())
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setGenre(this.genres.joinToString { it.name })
                    .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
                    .setExtras(
                        Bundle().apply {
                            putString("id", this@Album.id)
                            putString("providerId", this@Album.providerId)
                            putInt("providerType", this@Album.providerType.id)
                            putBoolean("userFavorite", this@Album.userFavorite == true)
                            putParcelableArrayList("artists", ArrayList(this@Album.artists))
                            putString("imageId", this@Album.imageId)
                        }
                    )
                    .build()

            return MediaItem.Builder()
                .setMediaId(this.id)
                .setMediaMetadata(mediaMetadata)
                .build()
        }
    }

    @Serializable
    @Parcelize
    data class Artist(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,
        val albumCount: Int? = null,
        val biography: String? = null,
        val durationMs: Int? = null,
        val genres: List<Genre> = emptyList(),
        val imageId: String? = null,
        val imageUrl: String? = null,
        val lastPlayedAt: String? = null,
        val mbz: String? = null,
        val name: String,
        val playCount: Double? = null,
        val similarArtists: List<Artist> = emptyList(),
        val songCount: Int? = null,
        val uploadedImage: String? = null,
        val userFavorite: Boolean? = null,
        val userRating: Int? = null
    ) : MediaModel(), Parcelable {
        fun toMediaItem(): MediaItem {
            val mediaMetadata =
                MediaMetadata.Builder()
                    .setTitle(this.name)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
                    .setArtworkUri(this.imageUrl?.toUri())
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()

            return MediaItem.Builder()
                .setMediaMetadata(mediaMetadata)
                .setMediaId(this.id)
                .setUri(this.id)
                .build()
        }
    }

    data class Folder(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,

        val children: Children? = null,

        val imageId: String? = null,
        val imageUrl: String? = null,

        val name: String,
        val parentId: String? = null
    ) : MediaModel() {
        data class Children(
            val folders: List<Folder>,
            val songs: List<Song>
        )
    }

    @Serializable
    @Parcelize
    data class Genre(
        val albumCount: Int? = null,
        val imageId: String? = null,
        val imageUrl: String? = null,
        val name: String,
        val songCount: Int? = null
    ) : Parcelable

    data class InternetRadioStation(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,
        val homepageUrl: String?,
        val imageId: String? = null,
        val imageUrl: String? = null,
        val name: String,
        val streamUrl: String,
        val uploadedImage: String? = null
    ) : MediaModel() {
        fun toMediaItem(): MediaItem {
            val mediaMetadata =
                MediaMetadata.Builder()
                    .setStation(this.name)
                    .setArtist(this.name)
                    .setArtworkUri(
                        ("android.resource://com.craftworks.music/" + R.drawable.radioplaceholder).toUri()
                    )
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .setExtras(
                        Bundle().apply {
                            putString("id", this@InternetRadioStation.id)
                            putString("providerId", this@InternetRadioStation.providerId)
                            putInt("providerType", this@InternetRadioStation.providerType.id)
                            putString("homepage", this@InternetRadioStation.homepageUrl ?: "")
                            putString("imageId", this@InternetRadioStation.imageId)
                        }
                    )
                    .build()

            return MediaItem.Builder()
                .setMediaId(this.id)
                .setUri(streamUrl.toUri())
                .setMediaMetadata(mediaMetadata)
                .build()
        }
    }

    data class Playlist(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,
        val description: String? = null,
        val durationMs: Int? = null,
        val genres: List<Genre> = emptyList(),
        val imageId: String? = null,
        val imageUrl: String? = null,
        val name: String,
        val owner: String? = null,
        val ownerId: String? = null,
        val isPublic: Boolean? = null,
        val rules: PlaylistRules? = null,
        val size: Int? = null,
        val songCount: Int? = null,
        val sync: Boolean? = null,
        val uploadedImage: String? = null
    ) : MediaModel() {
        fun toMediaItem(): MediaItem {
            return toMediaItem(getProvider())
        }
        fun toMediaItem(provider: MediaProvider?): MediaItem {
            val mediaMetadata =
                MediaMetadata.Builder()
                    .setTitle(this.name)
                    .setDescription(this.description)
                    .setArtworkUri(this.imageId?.let { provider?.getImageUrl(it, LibraryType.PLAYLIST)?.toUri() })
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                    .setDurationMs(this.durationMs?.toLong())
                    .setExtras(
                        Bundle().apply {
                            putString("id", this@Playlist.id)
                            putString("providerId", this@Playlist.providerId)
                            putInt("providerType", this@Playlist.providerType.id)
                            putString("imageId", this@Playlist.imageId)
                        }
                    )
                    .build()

            return MediaItem.Builder()
                .setMediaId(this.id)
                .setMediaMetadata(mediaMetadata)
                .build()
        }
    }

    @Serializable
    data class Song(
        override val id: String,
        override val providerId: String,
        override val providerType: ProviderType,
        val album: String? = null,
        val albumArtistName: String? = null,
        val albumArtists: List<Artist> = listOf(),
        val albumId: String,
        val artistName: String,
        val artists: List<Artist> = listOf(),
        val bitDepth: Int? = null,
        val bitRate: Int? = null,
        val format: String? = null,
        val bpm: Int? = null,
        val channels: Int? = null,
        val comment: String? = null,
        val compilation: Boolean? = null,
        val container: String? = null,
        val createdAt: String? = null,
        val discNumber: Int,
        val discSubtitle: String? = null,
        val durationMs: Int,
        val explicit: Boolean? = null,
        val gain: GainInfo? = null,
        val genres: List<Genre> = listOf(),
        val imageId: String? = null,
        val imageUrl: String? = null,
        val lastPlayedAt: String? = null,
        val lyrics: String? = null,
        val mbzRecordingId: String? = null,
        val mbzTrackId: String? = null,
        val isrc: List<String>? = null,
        val name: String,
        val participants: Map<String, List<Artist>>? = null,
        val path: String? = null,
        val peak: GainInfo? = null,
        val playCount: Int? = null,
        val playlistItemId: String? = null,
        val releaseDate: String? = null,
        val releaseYear: Int? = null,
        val sampleRate: Int? = null,
        val size: Int? = null,
        val sortName: String? = null,
        val tags: Map<String, List<String>>? = null,
        val trackNumber: Int,
        val trackSubtitle: String? = null,
        val updatedAt: String? = null,
        val userFavorite: Boolean? = null,
        val userRating: Int? = null
    ) : MediaModel() {
        fun toMediaItem(): MediaItem {
            return toMediaItem(getProvider())
        }
        fun toMediaItem(provider: MediaProvider?): MediaItem {
            val mediaUri = Uri.Builder()
                .scheme("media")
                .authority(this.providerId)
                .appendPath(this.id)
                .build()

            val mediaMetadata =
                MediaMetadata.Builder()
                    .setTitle(this.name)
                    .setArtist(this.artistName)
                    .setAlbumTitle(this.album)
                    .setAlbumArtist(this.albumArtistName)
                    .setArtworkUri(this.imageId?.let { provider?.getImageUrl(it, LibraryType.SONG,  600)?.toUri() })
                    .setRecordingYear(this.releaseYear)
                    .setDiscNumber(this.discNumber)
                    .setTrackNumber(this.trackNumber)
                    .setIsBrowsable(false).setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setDurationMs(this.durationMs.toLong())
                    .setGenre(this.genres.joinToString { it.name })
                    .apply {
                        if (this@Song.userRating != null)
                            setOverallRating(StarRating(5,
                                this@Song.userRating.toFloat().coerceIn(0f..5f)
                            ))
                        else
                            setOverallRating(StarRating(5))
                    }
                    .apply {
                        if (this@Song.userFavorite != null)
                            setUserRating(HeartRating(this@Song.userFavorite))
                        else
                            setUserRating(HeartRating(false))
                    }
                    .setExtras(
                        Bundle().apply {
                            putString("id", this@Song.id)
                            putString("providerId", this@Song.providerId)
                            putInt("providerType", this@Song.providerType.id)
                            putString("albumId", this@Song.albumId)
                            putString("imageId", this@Song.imageId)
                            putString("format", this@Song.format)
                            putLong("bitrate", this@Song.bitRate?.toLong() ?: 0)
                            putInt("bpm", this@Song.bpm ?: 0)
                            putInt("playCount", this@Song.playCount ?: 0)
                            if (this@Song.isrc != null) putString("isrc", this@Song.isrc.joinToString(","))
                            putParcelableArrayList("artists", ArrayList(this@Song.artists))
                            putBoolean("userFavorite", this@Song.userFavorite ?: false)
                            putBoolean(METADATA_KEY_IS_EXPLICIT, this@Song.explicit == true)
                            putString("lyricsArtist", if (this@Song.artists.isNotEmpty()) this@Song.artists[0].name else this@Song.artistName)
                            this@Song.gain?.track?.let{ putFloat("replayGain", it) }
                        }
                    )
                    .build()

            return MediaItem.Builder()
                .setMediaId(this@Song.id)
                .setUri(mediaUri)
                .setMediaMetadata(mediaMetadata)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setEndPositionMs(this.durationMs.toLong())
                        .build()
                )
                .build()
        }
    }
}

val MediaMetadata.id: String?
    get() = extras?.getString("id")

val MediaMetadata.providerId: String?
    get() = extras?.getString("providerId")

val MediaMetadata.providerType: ProviderType?
    get() = extras?.getInt("providerType")?.let{ ProviderType(it) }

val MediaMetadata.favorite: Boolean?
    get() = (userRating as? HeartRating)?.isHeart

fun MediaItem.setFavorite(isFavorite: Boolean): MediaItem {
    return buildUpon()
        .setMediaMetadata(
            mediaMetadata.buildUpon()
                .setUserRating(HeartRating(isFavorite))
                .build()
        )
        .build()
}

fun MediaItem.setRating(rating: Int): MediaItem {
    return buildUpon()
        .setMediaMetadata(
            mediaMetadata.buildUpon()
                .setOverallRating(
                    StarRating(5, rating.toFloat())
                )
            .build()
        )
        .build()
}

@Suppress("UNCHECKED_CAST")
val MediaMetadata.artists: List<MediaModel.Artist>?
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        extras?.getParcelableArrayList("artists", MediaModel.Artist::class.java)
    } else {
        @Suppress("DEPRECATION")
        extras?.getParcelableArrayList("artists")
    }


fun MediaMetadata.getProvider(): MediaProvider? {
    return MediaProviderManager.getProvider(extras?.getString("providerId")?:"")
}