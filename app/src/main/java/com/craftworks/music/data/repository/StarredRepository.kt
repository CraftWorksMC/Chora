package com.craftworks.music.data.repository

import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.managers.MediaProviderManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

data class FavoriteChange(val id: String, val isFavorite: Boolean)

@Singleton
class StarredRepository @Inject constructor() {
    private val _favoriteChanges = MutableSharedFlow<FavoriteChange>(extraBufferCapacity = 64)
    val favoriteChanges = _favoriteChanges.asSharedFlow()

    suspend fun starItem(ids: List<String>, type: LibraryType) {
        MediaProviderManager.currentProvider.value?.createFavorite(ids, type)
        ids.forEach { _favoriteChanges.emit(FavoriteChange(it, true)) }
    }

     suspend fun unStarItem(ids: List<String>, type: LibraryType) {
         MediaProviderManager.currentProvider.value?.deleteFavorite(ids, type)
         ids.forEach { _favoriteChanges.emit(FavoriteChange(it, false)) }
     }
}