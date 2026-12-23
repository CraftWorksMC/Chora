package com.craftworks.music.player

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_CAR
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOffPolicyTest {
    @Test
    fun aTvPausesWhenItsScreenTurnsOff() {
        assertTrue(ScreenOffPolicy.pausesOnScreenOff(UI_MODE_TYPE_TELEVISION))
    }

    @Test
    fun aTvInNightModeIsStillATv() {
        assertTrue(ScreenOffPolicy.pausesOnScreenOff(UI_MODE_TYPE_TELEVISION or UI_MODE_NIGHT_YES))
    }

    @Test
    fun aPhoneKeepsPlayingWithItsScreenOff() {
        assertFalse(ScreenOffPolicy.pausesOnScreenOff(UI_MODE_TYPE_NORMAL or UI_MODE_NIGHT_YES))
    }

    @Test
    fun aCarKeepsPlayingWithItsScreenOff() {
        assertFalse(ScreenOffPolicy.pausesOnScreenOff(UI_MODE_TYPE_CAR))
    }
}
