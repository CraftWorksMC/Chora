package com.craftworks.music.player

import android.content.res.Configuration

/**
 * What playback does when the screen turns off. A TV going to standby only turns its screen
 * off: the media service keeps running, so without a pause the music goes on through the
 * speakers with the projector or TV dark. A phone locked keeps playing, as expected.
 *
 * Sleep after inactivity pauses too: Android reports it as the same screen-off event, and an
 * app cannot tell it from the remote's power button.
 */
object ScreenOffPolicy {
    fun pausesOnScreenOff(uiMode: Int): Boolean =
        uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
}
