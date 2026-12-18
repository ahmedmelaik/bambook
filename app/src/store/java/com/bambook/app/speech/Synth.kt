package com.bambook.app.speech

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The store edition has no voices of its own, so nothing here is ever asked to speak. See src/full for the real one. */
object Synth {
    val thread: CoroutineDispatcher = Dispatchers.Default
    fun say(c: Context, v: Voice, text: String, speed: Float, style: Style): Pair<FloatArray, Int> = throw UnsupportedOperationException("${c.packageName} $v $text $speed $style")
    fun withTashkeel(c: Context, text: String): String = text.also { c.packageName }
    suspend fun forget(v: Voice) = Unit.also { v.id }
    suspend fun release() = Unit
}
