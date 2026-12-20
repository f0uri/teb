package com.youssef.teb.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Settings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("teb", Context.MODE_PRIVATE)

    var dark by mutableStateOf(prefs.getBoolean("dark", true))
        private set
    var sound by mutableStateOf(prefs.getBoolean("sound", true))
        private set
    var haptics by mutableStateOf(prefs.getBoolean("haptics", true))
        private set
    /** Watch screen hosts the real youtube.com player instead of the native one. */
    var webPlayer by mutableStateOf(prefs.getBoolean("web_player", true))
        private set

    init {
        Feedback.sound = sound
        Feedback.haptics = haptics
        com.youssef.teb.player.WebPlayerMode.enabled = webPlayer
    }

    fun updateWebPlayer(value: Boolean) {
        webPlayer = value
        com.youssef.teb.player.WebPlayerMode.enabled = value
        prefs.edit().putBoolean("web_player", value).apply()
    }

    fun updateDark(value: Boolean) {
        dark = value
        prefs.edit().putBoolean("dark", value).apply()
    }

    fun updateSound(value: Boolean) {
        sound = value
        Feedback.sound = value
        prefs.edit().putBoolean("sound", value).apply()
    }

    fun updateHaptics(value: Boolean) {
        haptics = value
        Feedback.haptics = value
        prefs.edit().putBoolean("haptics", value).apply()
    }
}
