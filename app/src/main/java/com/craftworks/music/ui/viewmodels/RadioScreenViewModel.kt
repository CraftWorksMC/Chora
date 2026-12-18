package com.craftworks.music.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import com.craftworks.music.data.model.LoadError
import com.craftworks.music.data.model.MediaModel
import com.craftworks.music.data.model.ProviderType
import com.craftworks.music.data.model.toLoadError
import com.craftworks.music.data.repository.RadioRepository
import com.craftworks.music.managers.DataRefreshManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class RadioScreenViewModel @Inject constructor(
    private val radioRepository: RadioRepository
) : ViewModel() {

    private val _radioStations = MutableStateFlow<List<MediaItem>>(emptyList())
    val radioStations: StateFlow<List<MediaItem>> = _radioStations.asStateFlow()

    private val _selectedRadioStation = MutableStateFlow<MediaItem?>(null)
    val selectedRadioStation: StateFlow<MediaItem?> = _selectedRadioStation.asStateFlow()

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
        getRadioStations()

        viewModelScope.launch {
            DataRefreshManager.dataSourceChangedEvent.collect {
                getRadioStations()
            }
        }
    }

    fun getRadioStations() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                _radioStations.value = radioRepository.getRadios().map { it.toMediaItem() }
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

    fun selectRadioStation(station: MediaItem) {
        _selectedRadioStation.value = station
    }

    fun addRadioStation(name: String, url: String, homepage: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                radioRepository.createRadio(name = name, streamUrl = url, homepageUrl = homepage)
                getRadioStations()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun modifyRadioStation(providerId: String, providerType: ProviderType, id: String, name: String, url: String, homepage: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val modifiedRadio = MediaModel.InternetRadioStation(
                    id = id,
                    providerId = providerId,
                    providerType = providerType,
                    name = name,
                    streamUrl = url,
                    homepageUrl = homepage
                )
                radioRepository.modifyRadio(modifiedRadio)
                getRadioStations()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteRadioStation(providerId: String, id: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                radioRepository.deleteRadio(providerId, id)
                getRadioStations()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.toLoadError(isMinor = true)
            } finally {
                _isLoading.value = false
            }
        }
    }
}