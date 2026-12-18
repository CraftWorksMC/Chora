package com.craftworks.music.data.model

import java.io.IOException

data class LoadError(
    val type: Type,
    val isMinor: Boolean = false,
    val details: String? = null,
    val time: Long = System.nanoTime()
) {
    enum class Type { NETWORK, UNKNOWN }
}

fun Throwable.toLoadError(
    isMinor: Boolean = false
) = LoadError(
    type = when (this) {
        is IOException -> LoadError.Type.NETWORK
        else -> LoadError.Type.UNKNOWN
    },
    isMinor = isMinor,
    details = message
)