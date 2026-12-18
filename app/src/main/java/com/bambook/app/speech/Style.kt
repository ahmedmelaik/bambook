package com.bambook.app.speech

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * How a book is read. [noise] and [noiseW] are how much the voice varies in sound and in rhythm,
 * [gap] the silence after a sentence in seconds.
 */
enum class Style(val speed: Float, val noise: Float, val noiseW: Float, val gap: Float) {
    PLAIN(1f, 0.667f, 0.8f, 0.2f),
    STORY(0.88f, 0.6f, 0.7f, 0.55f),
    CHAT(1.1f, 0.8f, 1f, 0.14f),
    CHARACTERS(0.92f, 0.7f, 0.85f, 0.4f),
}

/** One thing to say: with which voice, how fast and how high, and the silence after it in seconds. [exact] text is said as it is written. */
class Line(val text: String, val voice: Voice, val speed: Float, val pitch: Float, val gap: Float, val exact: Boolean = false)

/** Gives every part of a sentence its voice. */
object Casting {
    private const val LOW = 0.9f
    private const val HIGH = 1.1f
    private const val DEEPER = 0.86f
    private const val HIGHER = 1.14f

    /** How high the one voice of the phone speaks for each character. */
    fun phonePitch(style: Style, who: Who) = if (style != Style.CHARACTERS) 1f else when (who) { Who.MAN -> 0.82f; Who.WOMAN -> 1.25f; else -> 1f }
    fun speed(style: Style, who: Who) = if (style == Style.CHARACTERS && who != Who.NARRATOR) 1f else style.speed

    /** What to say for a sentence, or null when the phone's voice must read it. */
    fun lines(parts: List<Part>, arabic: Boolean, style: Style, roles: Map<String, Role> = emptyMap()): List<Line>? {
        val narrator = Voices.pick(arabic) ?: return null
        return parts.mapIndexed { k, p ->
            // The voice the reader gave this character, while it is on the phone.
            val role = if (style == Style.CHARACTERS) roles[p.name] else null
            val own = role?.voice?.takeIf { it.arabic == arabic && Voices.states.value[it] == VoiceState.Ready }
            val v = when {
                style != Style.CHARACTERS -> narrator
                own != null -> own
                p.who == Who.WOMAN -> if (narrator.female) narrator else Voices.ready(arabic, true) ?: narrator
                p.who == Who.MAN -> if (!narrator.female) narrator else Voices.ready(arabic, false) ?: narrator
                else -> narrator
            }
            // A character read by the narrator's own voice sounds a little lower or higher.
            val pitch = when {
                role != null && role.tone != 0 && v.shift -> if (role.tone < 0) DEEPER else HIGHER
                own != null -> 1f
                style != Style.CHARACTERS || v != narrator || !v.shift -> 1f
                p.who == Who.MAN -> LOW
                p.who == Who.WOMAN -> HIGH
                else -> 1f
            }
            Line(p.text, v, speed(style, p.who), pitch, if (k == parts.size - 1) style.gap else style.gap * 0.7f)
        }
    }
}

/** Small changes to the sound itself. Pure Kotlin. */
object Sound {
    /** Plays [s] faster by [pitch], which makes it higher; the voice speaks slower by as much, so the length stays. */
    fun shift(s: FloatArray, pitch: Float): FloatArray {
        if (pitch == 1f || s.size < 2) return s
        return FloatArray(((s.size - 1) / pitch).toInt()) { i ->
            val x = i * pitch
            val k = x.toInt().coerceAtMost(s.size - 2)
            s[k] + (s[k + 1] - s[k]) * (x - k)
        }
    }

    /** Cuts the silence at both ends and gives all voices the same loudness. */
    fun even(s: FloatArray, rate: Int): FloatArray {
        val a = s.indexOfFirst { abs(it) > 0.01f }
        if (a < 0) return s
        val from = (a - rate / 50).coerceAtLeast(0)
        val to = (s.indexOfLast { abs(it) > 0.01f } + rate / 25).coerceAtMost(s.size)
        var sum = 0.0
        var top = 0f
        for (i in from until to) { sum += s[i] * s[i]; top = maxOf(top, abs(s[i])) }
        val gain = (0.07 / sqrt(sum / (to - from))).toFloat().coerceIn(0.5f, 2f).coerceAtMost(0.98f / top)
        return FloatArray(to - from) { s[from + it] * gain }
    }
}
