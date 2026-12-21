package com.craftworks.music.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.AlbumArtistListSort
import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.data.model.LoadError
import com.craftworks.music.data.model.MediaModel
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.toLoadError
import com.craftworks.music.data.repository.AlbumRepository
import com.craftworks.music.data.repository.ArtistRepository
import com.craftworks.music.data.repository.SongRepository
import com.craftworks.music.data.repository.StarredRepository
import com.craftworks.music.managers.DataRefreshManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.LocalDataSettingsManager
import com.craftworks.music.managers.settings.MiscSettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class ArtistsScreenViewModel @Inject constructor(
    private val artistRepository: ArtistRepository,
    private val albumRepository: AlbumRepository,
    private val songRepository: SongRepository,
    private val starredRepository: StarredRepository,
    private val localDataSettingsManager: LocalDataSettingsManager,
    private val miscSettingsManager: MiscSettingsManager,
    appearanceSettingsManager: AppearanceSettingsManager
) : ViewModel() {
    private val _allArtists = MutableStateFlow<List<MediaModel.Artist>>(emptyList())
    val allArtists: StateFlow<List<MediaModel.Artist>> = _allArtists.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaModel.Artist>>(emptyList())
    val searchResults: StateFlow<List<MediaModel.Artist>> = _searchResults.asStateFlow()

    private val _selectedArtist = MutableStateFlow<MediaModel.Artist?>(null)
    val selectedArtist: StateFlow<MediaModel.Artist?> = _selectedArtist

    private val _artistAlbums = MutableStateFlow<List<MediaItem>>(emptyList())
    val artistAlbums: StateFlow<List<MediaItem>> = _artistAlbums.asStateFlow()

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

    private val _sortOrder = MutableStateFlow(SortOrder.ASC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _sort = MutableStateFlow(AlbumArtistListSort.NAME)
    val sort: StateFlow<AlbumArtistListSort> = _sort.asStateFlow()

    private val _showFavoritesOnly = MutableStateFlow(false)
    val showFavoritesOnly: StateFlow<Boolean> = _showFavoritesOnly.asStateFlow()

    val actionButtons = appearanceSettingsManager.artistDetailsButtons

    init {
        viewModelScope.launch {
            combine(
                localDataSettingsManager.sortArtist,
                localDataSettingsManager.sortArtistOrder,
                localDataSettingsManager.showFavoriteArtist
            ) { sort, sortOrder, showFavorites -> Triple(sort, sortOrder, showFavorites) }
                .distinctUntilChanged()
                .collect { (sort, sortOrder, showFavorites) ->
                    _sort.value = sort
                    _sortOrder.value = sortOrder
                    _showFavoritesOnly.value = showFavorites
                    getArtists()
                }
        }

        viewModelScope.launch {
            DataRefreshManager.dataSourceChangedEvent.collect {
                getArtists()
            }
        }
    }

    private var getArtistsJob: Job? = null
    fun getArtists() {
        getArtistsJob?.cancel()

        getArtistsJob = viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                _allArtists.value = artistRepository.getArtists(
                    MediaQuery.AlbumArtistListQuery(
                        sortBy = _sort.value,
                        sortOrder = _sortOrder.value,
                        startIndex = 0,
                        limit = 50,
                        favorite = if (_showFavoritesOnly.value) true else null
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun getMoreArtists() {
        if (_isLoading.value || getArtistsJob?.isActive == true) return

        _isLoading.value = true
        _error.value = null

        getArtistsJob = viewModelScope.launch {
            try {
                _allArtists.value += artistRepository.getArtists(
                    MediaQuery.AlbumArtistListQuery(
                        sortBy = _sort.value,
                        sortOrder = _sortOrder.value,
                        startIndex = _allArtists.value.size,
                        limit = 50,
                        favorite = if (_showFavoritesOnly.value) true else null
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError()
            } finally {
                _isLoading.value = false
            }
        }
    }


    suspend fun getAlbum(id: String): List<MediaItem> {
        return albumRepository.getAlbum(id) ?: emptyList()
    }

    private var searchJob: Job? = null
    fun search(query: String) {
        if (query.isBlank())
            return

        searchJob?.cancel()
        _isLoading.value = true
        searchJob = viewModelScope.launch {
            try {
                _searchResults.value = artistRepository.getArtists(
                    MediaQuery.AlbumArtistListQuery(
                        sortBy = _sort.value,
                        sortOrder = _sortOrder.value,
                        favorite = if (_showFavoritesOnly.value) true else null,
                        startIndex = 0,
                        searchTerm = query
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

    fun loadArtistDetails(artistId: String) {
        _selectedArtist.value = _allArtists.value.firstOrNull { it.id == artistId }
        _artistAlbums.value = emptyList()

        viewModelScope.launch {
            val loadingJob = launch {
                delay(1.seconds)
                _isLoading.value = true
            }
            loadingJob.start()
            try {
                val infoDeferred = async {
                    try {
                        artistRepository.getArtistInfo(artistId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }

                val artistDetail = artistRepository.getArtistDetail(artistId)

                _selectedArtist.value = artistDetail?.artist
                if (artistDetail?.albums.isNullOrEmpty()) {
                    val artistAlbumsAsync = async { artistRepository.getArtistAlbums(artistId) }
                    _artistAlbums.value = artistAlbumsAsync.await()
                } else {
                    _artistAlbums.value = artistDetail.albums.map { it.toMediaItem() }
                }

                val artistInfo = infoDeferred.await()
                _selectedArtist.value = _selectedArtist.value?.copy(
                    biography = artistInfo?.biography,
                    similarArtists = artistInfo?.similarArtists ?: emptyList()
                )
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
    fun setSorting(newSort: AlbumArtistListSort) {
        viewModelScope.launch {
            localDataSettingsManager.saveSortArtist(newSort)
        }
    }
    fun setOrder(newSortOrder: SortOrder) {
        viewModelScope.launch {
            localDataSettingsManager.saveSortArtistOrder(newSortOrder)
        }
    }
    fun setShowFavoritesOnly(showFavorites: Boolean) {
        viewModelScope.launch {
            localDataSettingsManager.saveShowFavoriteArtist(showFavorites)
        }
    }
    fun starArtist(id: String) {
        viewModelScope.launch {
            try {
                starredRepository.starItem(listOf(id), LibraryType.ARTIST)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }
    fun unstarArtist(id: String) {
        viewModelScope.launch {
            try {
                starredRepository.unStarItem(listOf(id), LibraryType.ARTIST)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            }
        }
    }
    fun downloadArtist(songs: List<MediaItem>) {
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
}