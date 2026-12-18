package com.craftworks.music.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.data.model.LoadError
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.setFavorite
import com.craftworks.music.data.model.setRating
import com.craftworks.music.data.model.toLoadError
import com.craftworks.music.data.repository.AlbumRepository
import com.craftworks.music.data.repository.SongRepository
import com.craftworks.music.data.repository.StarredRepository
import com.craftworks.music.managers.DataRefreshManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.MiscSettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds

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
    @OptIn(ExperimentalCoroutinesApi::class)
    val isLoading: StateFlow<Boolean> = _isLoading
        .transformLatest { loading ->
            if (!loading) {
                emit(false)
            } else {
                delay(200.milliseconds)
                emit(true)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    private val _error = MutableStateFlow<LoadError?>(null)
    val error: StateFlow<LoadError?> = _error.asStateFlow()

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
            _isLoading.value = true

            try {
                _songsInAlbum.value = albumRepository.getAlbum(albumId) ?: listOf(MediaItem.EMPTY)

                _error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun starAlbum(id: String) {
        viewModelScope.launch {
            try {
                starredRepository.starItem(listOf(id), LibraryType.ALBUM)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }
    fun unstarAlbum(id: String) {
        viewModelScope.launch {
            try {
                starredRepository.unStarItem(listOf(id), LibraryType.ALBUM)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    fun setSongRating(
        songId: String,
        rating: Int,
    ) {
        viewModelScope.launch {
            try {
                songRepository.setSongRating(songId, rating)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    fun setSongFavorite(
        songId: String,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            try {
                if (favorite)
                    starredRepository.starItem(listOf(songId), LibraryType.SONG)
                else
                    starredRepository.unStarItem(listOf(songId), LibraryType.SONG)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    fun downloadSong(song: MediaItem) {
        viewModelScope.launch {
            try {
                songRepository.downloadSong(song.mediaMetadata, miscSettingsManager.downloadTemplateFlow.first())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    fun downloadAlbum(songs: List<MediaItem>) {
        viewModelScope.launch {
            try {
                val template = miscSettingsManager.downloadTemplateFlow.first()
                songs.forEach { song ->
                    songRepository.downloadSong(song.mediaMetadata, template)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    private fun setIsLoading() {

    }
}