package com.youssef.teb.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import com.youssef.teb.R

/**
 * The tap click and the haptic tick, in one place, on every press.
 * The click is our own sound via SoundPool, so it is heard even when the phone's
 * touch-sounds setting is off. The haptic stays the platform call.
 */
object Feedback {

    @Volatile
    var sound: Boolean = true

    @Volatile
    var haptics: Boolean = true

    private const val VOLUME = 0.7f
    private val lock = Any()
    private var pool: SoundPool? = null
    private var clickId = 0
    private var ready = false

    fun init(context: Context) {
        if (pool != null) return
        synchronized(lock) {
            if (pool != null) return
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val created = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attributes)
                .build()
            created.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
            clickId = created.load(context.applicationContext, R.raw.click, 1)
            pool = created
        }
    }

    fun tap(view: View) {
        if (sound) {
            init(view.context)
            if (ready) pool?.play(clickId, VOLUME, VOLUME, 1, 0, 1f)
        }
        if (haptics && systemHapticsOn(view)) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun systemHapticsOn(view: View): Boolean = runCatching {
        Settings.System.getInt(view.context.contentResolver, "haptic_feedback_enabled", 1) == 1
    }.getOrDefault(true)
}
