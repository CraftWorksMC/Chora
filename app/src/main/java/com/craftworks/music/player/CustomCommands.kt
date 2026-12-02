package com.craftworks.music.player

import android.os.Bundle
import androidx.media3.session.SessionCommand

object FavoriteCommands {
    const val ACTION_FAVORITE = "com.craftworks.music.ACTION_FAVORITE"
    const val ACTION_UNFAVORITE = "com.craftworks.music.ACTION_UNFAVORITE"

    val favorite = SessionCommand(ACTION_FAVORITE, Bundle.EMPTY)
    val unfavorite = SessionCommand(ACTION_UNFAVORITE, Bundle.EMPTY)
}