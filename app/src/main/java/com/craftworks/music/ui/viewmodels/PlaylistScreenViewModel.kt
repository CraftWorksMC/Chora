package com.craftworks.music.ui.viewmodels

import android.content.Context
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.data.model.LoadError
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.PlaylistListSort
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.getProvider
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.setFavorite
import com.craftworks.music.data.model.setRating
import com.craftworks.music.data.model.toLoadError
import com.craftworks.music.data.repository.PlaylistRepository
import com.craftworks.music.data.repository.SongRepository
import com.craftworks.music.data.repository.StarredRepository
import com.craftworks.music.managers.DataRefreshManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.MiscSettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
class PlaylistScreenViewModel @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val songRepository: SongRepository,
    private val starredRepository: StarredRepository,
    private val miscSettingsManager: MiscSettingsManager,
    appearanceSettingsManager: AppearanceSettingsManager
) : ViewModel() {
    private val _allPlaylists = MutableStateFlow<List<MediaItem>>(emptyList())
    val allPlaylists: StateFlow<List<MediaItem>> = _allPlaylists.asStateFlow()

    private var _selectedPlaylist = MutableStateFlow<MediaItem?>(null)
    val selectedPlaylist: StateFlow<MediaItem?> = _selectedPlaylist

    private var _selectedPlaylistSongs = MutableStateFlow<List<MediaItem>>(emptyList())
    val selectedPlaylistSongs: StateFlow<List<MediaItem>> = _selectedPlaylistSongs.asStateFlow()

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

    val actionButtons = appearanceSettingsManager.playlistDetailsButtons

    init {
        loadPlaylists()

        viewModelScope.launch {
            launch {
                DataRefreshManager.dataSourceChangedEvent.collect {
                    loadPlaylists()
                }
            }

            launch {
                DataRefreshManager.favoriteChanges.collect { (id, isFavorite) ->
                    val song = _selectedPlaylistSongs.value.firstOrNull {
                        it.mediaMetadata.id == id
                    } ?: return@collect

                    val updatedSong = song.setFavorite(isFavorite)

                    _selectedPlaylistSongs.value = _selectedPlaylistSongs.value.map { item ->
                        if (item.mediaId == song.mediaId) updatedSong else item
                    }
                }
            }

            launch {
                DataRefreshManager.ratingChanges.collect { (id, rating) ->
                    val song = _selectedPlaylistSongs.value.firstOrNull {
                        it.mediaMetadata.id == id
                    } ?: return@collect

                    val updatedSong = song.setRating(rating)

                    _selectedPlaylistSongs.value = _selectedPlaylistSongs.value.map { item ->
                        if (item.mediaId == song.mediaId) updatedSong else item
                    }
                }
            }
        }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _allPlaylists.value = playlistRepository.getPlaylists(
                    MediaQuery.PlaylistListQuery(
                        PlaylistListSort.NAME,
                        SortOrder.ASC,
                        startIndex = 0
                    )
                )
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

    fun loadPlaylistDetails(playlistId: String) {
        _selectedPlaylistSongs.value = emptyList()
        _selectedPlaylist.value = _allPlaylists.value.first { it.mediaMetadata.id == playlistId}
        fetchPlaylistDetails()
    }

    suspend fun updatePlaylistsImages(context: Context) {
        _allPlaylists.value = _allPlaylists.value.map {
            it.buildUpon()
                .setMediaMetadata(
                    it.mediaMetadata.buildUpon()
                        .setArtworkUri(it.mediaMetadata.getProvider()?.getImageUrl(it.mediaMetadata.id?:"", LibraryType.PLAYLIST)?.toUri())
                        .build()
                )
                .build()
        }
    }

    fun fetchPlaylistDetails() {
        if (_selectedPlaylist.value == null) return

        val playlistId = _selectedPlaylist.value?.mediaMetadata?.extras?.getString("id") ?: return

        println("Fetching playlist details for playlist ID: $playlistId")

        viewModelScope.launch {
            val loadingJob = launch {
                delay(200.milliseconds)
                _isLoading.value = true
            }
            loadingJob.start()
            try {
                coroutineScope {
                    _selectedPlaylistSongs.value =
                        async { playlistRepository.getPlaylistSongs(playlistId) }.await()
                }
                _error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError()
            } finally {
                loadingJob.cancel()
                _isLoading.value = false
            }
        }
    }

    fun createPlaylist(name: String, songstoAdd: List<String>, context: Context) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                playlistRepository.createPlaylist(name, "", songstoAdd, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            } finally {
                _isLoading.value = false
                DataRefreshManager.notifyDataSourcesChanged()
                loadPlaylists()
            }
        }
    }

    fun addSongsToPlaylist(playlistId: String, songIds: List<String>) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                playlistRepository.addSongsToPlaylist(playlistId, songIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            } finally {
                _isLoading.value = false
                loadPlaylists()
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            if (_selectedPlaylistSongs.value.size == 1 && _selectedPlaylistSongs.value.any { it.mediaMetadata.id == songId }) {
                deletePlaylist(playlistId)
                return@launch
            }

            try {
                playlistRepository.removeSongsFromPlaylist(playlistId, listOf(songId))
                _selectedPlaylistSongs.value = _selectedPlaylistSongs.value.filter { it.mediaMetadata.id != songId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                playlistRepository.deletePlaylist(playlistId)
                DataRefreshManager.notifyDataSourcesChanged()
                loadPlaylists()
            }
            catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
            finally {
                _isLoading.value = false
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
            }
            catch (e: CancellationException) {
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

    fun downloadPlaylist(songs: List<MediaItem>, playlistName: String) {
        viewModelScope.launch {
            try {
                songs.forEachIndexed { index, song ->
                    songRepository.downloadSong(
                        song.mediaMetadata,
                        miscSettingsManager.playlistDownloadTemplateFlow.first(),
                        playlistName,
                        (index + 1).toString()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }
}
