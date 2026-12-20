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

    init {
        Feedback.sound = sound
        Feedback.haptics = haptics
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
