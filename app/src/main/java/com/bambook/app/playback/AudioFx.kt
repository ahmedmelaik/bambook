package com.bambook.app.playback

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Sound options shared by the screens and [PlaybackService] (same process). */
object AudioFx {
    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence

    /** Extra loudness of the loaded book, in dB. */
    val boostDb = MutableStateFlow(0)

    private fun prefs(context: Context) = context.getSharedPreferences("audio", Context.MODE_PRIVATE)
    fun load(context: Context) { _skipSilence.value = prefs(context).getBoolean("skipSilence", false) }
    fun setSkipSilence(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("skipSilence", on).apply()
        _skipSilence.value = on
    }
}
