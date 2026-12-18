package com.bambook.app.speech

/**
 * The store edition has no natural voices: all of them need espeak-ng (GPL-3), and most forbid commercial use.
 * Books are read by the phone's own voice. Same shape as the enum in src/full.
 */
enum class Voice(
    val id: String, val arabic: Boolean, val female: Boolean, val light: Boolean, val shift: Boolean, val bytes: Long, val sha: String,
    val ar: String, val en: String, val credit: String,
)
