package com.craftworks.music.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.AlbumListSort
import com.craftworks.music.data.model.LoadError
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.toLoadError
import com.craftworks.music.data.repository.AlbumRepository
import com.craftworks.music.managers.DataRefreshManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class HomeScreenViewModel @Inject constructor(
    private val albumRepository: AlbumRepository
) : ViewModel() {
    private val _recentlyPlayedAlbums = MutableStateFlow<List<MediaItem>>(emptyList())
    val recentlyPlayedAlbums: StateFlow<List<MediaItem>> = _recentlyPlayedAlbums.asStateFlow()

    private val _recentAlbums = MutableStateFlow<List<MediaItem>>(emptyList())
    val recentAlbums: StateFlow<List<MediaItem>> = _recentAlbums.asStateFlow()

    private val _mostPlayedAlbums = MutableStateFlow<List<MediaItem>>(emptyList())
    val mostPlayedAlbums: StateFlow<List<MediaItem>> = _mostPlayedAlbums.asStateFlow()

    private val _shuffledAlbums = MutableStateFlow<List<MediaItem>>(emptyList())
    val shuffledAlbums: StateFlow<List<MediaItem>> = _shuffledAlbums.asStateFlow()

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

    init {
        loadHomeScreenData()

        viewModelScope.launch {
            DataRefreshManager.dataSourceChangedEvent.collect {
                loadHomeScreenData()
            }
        }
    }

    fun loadHomeScreenData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                coroutineScope {
                    val recentlyPlayedDeferred = async {
                        albumRepository.getAlbums(
                            MediaQuery.AlbumListQuery(
                                AlbumListSort.RECENTLY_PLAYED,
                                SortOrder.DESC,
                                limit = 20,
                                startIndex = 0
                            )
                        )
                    }
                    val recentDeferred = async {
                        albumRepository.getAlbums(
                            MediaQuery.AlbumListQuery(
                                AlbumListSort.RECENTLY_ADDED,
                                SortOrder.DESC,
                                limit = 20,
                                startIndex = 0
                            )
                        )
                    }
                    val mostPlayedDeferred = async {
                        albumRepository.getAlbums(
                            MediaQuery.AlbumListQuery(
                                AlbumListSort.PLAY_COUNT,
                                SortOrder.DESC,
                                limit = 20,
                                startIndex = 0
                            )
                        )
                    }
                    val shuffledDeferred = async {
                        albumRepository.getAlbums(
                            MediaQuery.AlbumListQuery(
                                AlbumListSort.RANDOM,
                                SortOrder.ASC,
                                limit = 20,
                                startIndex = 0
                            )
                        )
                    }

                    _recentlyPlayedAlbums.value = recentlyPlayedDeferred.await()
                    _recentAlbums.value = recentDeferred.await()
                    _mostPlayedAlbums.value = mostPlayedDeferred.await()
                    _shuffledAlbums.value = shuffledDeferred.await()

                    _error.value = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(true)
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun getAlbumSongs(albumId: String): List<MediaItem> {
        return albumRepository.getAlbum(albumId) ?: emptyList()
    }
}