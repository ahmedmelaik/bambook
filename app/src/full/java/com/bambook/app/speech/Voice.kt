package com.bambook.app.speech

/**
 * The natural voices of the owner's own edition. Files come from the sherpa-onnx project and are checked by [sha].
 * Most of these may not be used commercially, so they must never move to the store edition (src/store).
 * [shift] tells whether its licence lets the app change the pitch.
 */
enum class Voice(
    val id: String, val arabic: Boolean, val female: Boolean, val light: Boolean, val shift: Boolean, val bytes: Long, val sha: String,
    val ar: String, val en: String, val credit: String,
) {
    KAREEM("ar_JO-kareem-medium", true, false, false, true, 67_177_830, "9ebbcea30e0fbd588f7b2cb45ee897d6aeb1bf5791cbc037a7b5a3f641e3dbce", "كريم • عربي", "Kareem • Arabic", "Kareem: Piper voices, Ali Mokhammad"),
    DII("ar_JO-SA_dii-high", true, true, false, false, 66_982_233, "9098ae5b3785a5f0fd3edd1ba5f8bd4d212915bd5a1bcd08cc012a4c818103ba", "دي • عربي، صوت نسائي", "Dii • Arabic, female", "Dii: OpenVoiceOS / TigreGotico, CC BY-NC-SA 4.0"),
    RYAN("en_US-ryan-high", false, false, false, true, 115_630_708, "6a71edf4d308b9cb2eaeadc8d1f3c6bf96120ecb7fe52c29a2b6e139c59760ed", "ريان • إنجليزي", "Ryan • English", "Ryan: RyanSpeech, CC BY-NC-SA 4.0"),
    RYAN_LIGHT("en_US-ryan-medium", false, false, true, true, 67_213_100, "c546af78b6395b4e7c4ce1ed899438b64426a362f5d4ec5fecd090ded9ad7505", "ريان الخفيف • إنجليزي", "Ryan Light • English", ""),
    KRISTIN("en_US-kristin-medium", false, true, false, true, 67_259_230, "c2206f572df2956c50b1ae3367eebce3853c663e890cba8048cd62b1e4dbe6c7", "كريستين • إنجليزي، صوت نسائي", "Kristin • English, female", "Kristin: LibriVox, public domain"),
}
