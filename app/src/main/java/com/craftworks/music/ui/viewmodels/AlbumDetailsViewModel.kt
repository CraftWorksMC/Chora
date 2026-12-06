package com.craftworks.music.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.setFavorite
import com.craftworks.music.data.model.setRating
import com.craftworks.music.data.repository.AlbumRepository
import com.craftworks.music.data.repository.SongRepository
import com.craftworks.music.data.repository.StarredRepository
import com.craftworks.music.managers.DataRefreshManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.MiscSettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlbumDetailsViewModel @Inject constructor(
    private val albumRepository: AlbumRepository,
    private val songRepository: SongRepository,
    private val starredRepository: StarredRepository,
    private val miscSettingsManager: MiscSettingsManager,
    appearanceSettingsManager: AppearanceSettingsManager,
) : ViewModel() {
    private val _songsInAlbum = MutableStateFlow<List<MediaItem>>(listOf())
    val songsInAlbum: StateFlow<List<MediaItem>> = _songsInAlbum.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    val actionButtons = appearanceSettingsManager.albumDetailsButtons

    init {
        viewModelScope.launch {
            launch {
                DataRefreshManager.favoriteChanges.collect { (id, isFavorite) ->
                    val song = _songsInAlbum.value.firstOrNull {
                        it.mediaMetadata.id == id
                    } ?: return@collect

                    val updatedSong = song.setFavorite(isFavorite)

                    _songsInAlbum.value = _songsInAlbum.value.map { item ->
                        if (item.mediaId == song.mediaId) updatedSong else item
                    }
                }
            }
            launch {
                DataRefreshManager.ratingChanges.collect { (id, rating) ->
                    val song = _songsInAlbum.value.firstOrNull {
                        it.mediaMetadata.id == id
                    } ?: return@collect

                    val updatedSong = song.setRating(rating)

                    _songsInAlbum.value = _songsInAlbum.value.map { item ->
                        if (item.mediaId == song.mediaId) updatedSong else item
                    }
                }
            }
        }
    }

    fun loadAlbumDetails(albumId: String) {
        viewModelScope.launch {
            val loadingJob = launch {
                if (_songsInAlbum.value.isEmpty()) {
                    _isLoading.value = true
                }
            }

            _songsInAlbum.value = albumRepository.getAlbum(albumId) ?: listOf(MediaItem.EMPTY)

            loadingJob.cancel()
            _isLoading.value = false
        }
    }

    fun starAlbum(id: String) {
        viewModelScope.launch {
            starredRepository.starItem(listOf(id), LibraryType.ALBUM)
        }
    }
    fun unstarAlbum(id: String) {
        viewModelScope.launch {
            starredRepository.unStarItem(listOf(id), LibraryType.ALBUM)
        }
    }

    fun setSongRating(
        songId: String,
        rating: Int,
    ) {
        viewModelScope.launch {
            songRepository.setSongRating(songId, rating)
        }
    }

    fun setSongFavorite(
        songId: String,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            if (favorite)
                starredRepository.starItem(listOf(songId), LibraryType.SONG)
            else
                starredRepository.unStarItem(listOf(songId), LibraryType.SONG)
        }
    }

    fun downloadSong(song: MediaItem) {
        viewModelScope.launch {
            songRepository.downloadSong(song.mediaMetadata, miscSettingsManager.downloadTemplateFlow.first())
        }
    }

    fun downloadAlbum(songs: List<MediaItem>) {
        viewModelScope.launch {
            val template = miscSettingsManager.downloadTemplateFlow.first()
            songs.forEach { song ->
                songRepository.downloadSong(song.mediaMetadata, template)
            }
        }
    }
}