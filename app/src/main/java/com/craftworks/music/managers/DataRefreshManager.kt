package com.craftworks.music.managers

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class FavoriteChange(val id: String, val isFavorite: Boolean)
data class RatingChange(val id: String, val rating: Int)

object DataRefreshManager {
    private val _dataSourceChangedEvent = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)
    val dataSourceChangedEvent = _dataSourceChangedEvent.asSharedFlow()

    private val _favoriteChanges = MutableSharedFlow<FavoriteChange>(extraBufferCapacity = 64)
    val favoriteChanges = _favoriteChanges.asSharedFlow()

    private val _ratingChanges = MutableSharedFlow<RatingChange>(extraBufferCapacity = 64)
    val ratingChanges = _ratingChanges.asSharedFlow()

    fun notifyDataSourcesChanged() {
        _dataSourceChangedEvent.tryEmit(Unit)
    }

    suspend fun notifyFavoriteChanged(id: String, isFavorite: Boolean) =
        _favoriteChanges.emit(FavoriteChange(id, isFavorite))

    suspend fun notifyRatingChanged(id: String, rating: Int) =
        _ratingChanges.emit(RatingChange(id, rating))
}