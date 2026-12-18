package com.bambook.app.speech

/**
 * The natural voices of the store edition: only those whose recordings may be used commercially.
 * Same shape as the enum in src/full. Arabic is read by the phone's own voice.
 */
enum class Voice(
    val id: String, val arabic: Boolean, val female: Boolean, val light: Boolean, val shift: Boolean, val bytes: Long, val sha: String,
    val ar: String, val en: String, val credit: String,
) {
    KRISTIN("en_US-kristin-medium", false, true, false, true, 67_259_230, "c2206f572df2956c50b1ae3367eebce3853c663e890cba8048cd62b1e4dbe6c7", "كريستين • إنجليزي، صوت نسائي", "Kristin • English, female", "Kristin: LibriVox, public domain"),
}
