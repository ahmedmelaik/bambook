package com.bambook.app.speech

import com.bambook.app.formats.ChapterText
import com.bambook.app.formats.Sentence

/** Who says a piece of text. [SOMEONE] is speech whose speaker is not known. */
enum class Who { NARRATOR, MAN, WOMAN, SOMEONE }

data class Part(val text: String, val who: Who)

/**
 * Finds the speech in a chapter, by quotation marks or a dash at the start of a paragraph, and guesses from words like
 * "قالت" or "he said" whether a man or a woman speaks. When in doubt it does not guess. Pure Kotlin, so it can be tested without Android.
 */
object Dialogue {
    private class Span(val from: Int, val to: Int, var who: Who = Who.SOMEONE)

    private val PAIRS = mapOf('«' to '»', '“' to '”', '„' to '“', '"' to '"')
    private const val LONGEST = 900
    private const val ENDS = ".!?؟…\n"

    /** For every sentence its parts, in order. A sentence without speech is one part. */
    fun parts(lines: List<Sentence>): List<List<Part>> {
        val sb = StringBuilder()
        val at = IntArray(lines.size)
        lines.forEachIndexed { i, l ->
            if (i > 0) sb.append(if (l.opens) '\n' else ' ')
            at[i] = sb.length
            sb.append(l.text)
        }
        val text = sb.toString()
        val spans = (quotes(text) + dashes(text)).sortedBy { it.from }.fold(ArrayList<Span>()) { all, s -> if (all.isEmpty() || s.from >= all.last().to) all += s; all }
        name(text, spans)
        var next = 0
        return lines.indices.map { i ->
            val from = at[i]
            val to = from + lines[i].text.length
            while (next < spans.size && spans[next].to <= from) next++
            val out = ArrayList<Part>()
            fun add(a: Int, b: Int, who: Who) {
                val t = text.substring(a, b).trim()
                if (t.none { it.isLetterOrDigit() }) return
                // Two neighbours of the same speaker sound better in one breath.
                if (out.isNotEmpty() && out.last().who == who) out[out.size - 1] = Part(out.last().text + " " + t, who) else out += Part(t, who)
            }
            var p = from
            var k = next
            while (k < spans.size && spans[k].from < to) {
                val s = spans[k++]
                if (s.from > p) add(p, s.from, Who.NARRATOR)
                add(maxOf(s.from, from), minOf(s.to, to), s.who)
                p = minOf(s.to, to)
            }
            if (p < to) add(p, to, Who.NARRATOR)
            out.ifEmpty { listOf(Part(lines[i].text, Who.NARRATOR)) }
        }
    }

    private fun opens(t: String, i: Int) = (i == 0 || !t[i - 1].isLetterOrDigit() && t[i - 1] !in ".!?؟،,") && t.getOrNull(i + 1)?.isWhitespace() == false

    private fun quotes(t: String): List<Span> {
        val out = ArrayList<Span>()
        var i = 0
        while (i < t.length) {
            val close = PAIRS[t[i]]
            if (close == null || t[i] == '"' && !opens(t, i)) { i++; continue }
            var j = i + 1
            // A quote that is never closed ends at its paragraph, or at the next opening one.
            while (j < t.length && j - i < LONGEST && t[j] != close && t[j] != '\n' && (t[j] != t[i] || t[i] == '"')) j++
            if (j - i >= LONGEST) { i++; continue }
            val inside = t.substring(i + 1, j).trim()
            val words = inside.split(' ').count { w -> w.any { it.isLetter() } }
            // «كلمة» or a title is not speech.
            val said = words >= 1 && (words >= 4 || inside.last() in ".!?؟…،," || t.substring(0, i).trimEnd().endsWith(':'))
            if (said) out += Span(i, if (j < t.length && t[j] != '\n') j + 1 else j)
            i = j + 1
        }
        return out
    }

    private val DASH = Regex("(?:^|\\n)[ \\u00a0]*([-–—])[ \\u00a0]*(?=\\S)")
    private val INNER = Regex("\\s[-–—]\\s|\\s?—\\s?")

    private fun dashes(t: String): List<Span> {
        val out = ArrayList<Span>()
        for (m in DASH.findAll(t)) {
            val from = m.range.last + 1
            val to = t.indexOf('\n', from).let { if (it < 0) t.length else it }
            if (to - from > LONGEST) continue
            var a = from
            var speech = true
            for (cut in INNER.findAll(t.substring(from, to)).map { from + it.range.first to from + it.range.last + 1 } + (to to to)) {
                val piece = t.substring(a, cut.first)
                if (!speech || out.isNotEmpty() && out.last().from >= from && speaker(piece) != null) speech = speaker(piece) == null
                if (speech && piece.isNotBlank()) out += Span(a, cut.first)
                a = cut.second
            }
        }
        return out
    }

    private fun name(t: String, spans: List<Span>) {
        spans.forEachIndexed { i, s ->
            val last = spans.getOrNull(i - 1)
            val floor = last?.to ?: 0
            val head = t.substring(maxOf(floor, s.from - 160), s.from).trimEnd()
            val cut = head.dropLast(1).indexOfLast { it in ENDS }
            val before = head.substring(cut + 1)
            val ceiling = spans.getOrNull(i + 1)?.from ?: t.length
            val tail = t.substring(s.to, minOf(ceiling, s.to + 120)).trimStart(' ', '\u00a0', ',', '،', '.', '—', '–', '-')
            val end = tail.indexOfFirst { it in ENDS || it == ':' }
            // «…» ثم قالت: «…» belongs to the next speech.
            val after = if (tail.startsWith('\n') || end >= 0 && tail[end] == ':') "" else if (end >= 0) tail.substring(0, end) else tail
            val leads = before.endsWith(':') || before.endsWith(',') || before.endsWith('،')
            val found = if (leads) speaker(before, true) ?: speaker(after) else speaker(after) ?: speaker(before, true)
            s.who = found
                // The same paragraph goes on: «…» قالت ليلى. «…»
                ?: if (last != null && '\n' !in t.substring(last.to, s.from) && s.from - last.to < 120) last.who else Who.SOMEONE
        }
    }

    private val MALE_AR = setOf(
        "قال", "سال", "اجاب", "رد", "صاح", "همس", "صرخ", "هتف", "اضاف", "تمتم", "علق", "تابع", "اكمل", "ردد", "استطرد", "قاطع", "عقب", "غمغم", "تساءل", "اعترض", "زعق", "نادي", "حكي",
        "واصل", "اردف", "تنهد", "يقول", "يسال", "يجيب", "يرد", "يهمس", "يصرخ", "يصيح", "يهتف", "يضيف",
    )
    private val FEMALE_AR = MALE_AR.filter { !it.startsWith("ي") && !it.endsWith("ي") }.map { it + "ت" }.toSet() + setOf("نادت", "حكت", "تقول", "تسال", "تجيب", "ترد", "تهمس", "تصرخ", "تصيح", "تهتف", "تضيف")
    private val ME_AR = setOf("قلت", "اجبت", "صحت", "اضفت")
    private val TAILS = listOf("", "ه", "ها", "هم", "هما", "ني", "نا", "ك", "له", "لها", "لي", "لهم")

    private val SAY_EN = (
        "said says asked asks replied replies answered answers whispered shouted cried yelled murmured muttered added continued exclaimed called screamed snapped laughed sighed told " +
            "repeated insisted demanded explained began agreed remarked observed returned"
        ).split(' ').toSet()
    private val MALE_EN = (
        "he man boy father brother uncle son king prince husband mr sir lord grandfather gentleman james john robert michael william david richard joseph thomas charles " +
            "daniel matthew mark paul george edward henry peter jack tom harry sam ben adam alex andrew arthur frank fred jake joe luke max nick oliver oscar simon steve tim victor walter ahmed mohamed ali omar hassan"
        ).split(' ').toSet()
    private val FEMALE_EN = (
        "she woman girl mother sister aunt daughter queen princess wife mrs miss ms madam lady grandmother mary elizabeth anna anne emma alice jane sarah laura linda susan margaret " +
            "kate katherine catherine lucy julia helen grace sophie sophia rose ruth rachel rebecca emily ellen diana clara charlotte claire amy amelia eva eve lily nancy olivia victoria layla laila fatima mona nora"
        ).split(' ').toSet()
    private val WORD = Regex("[\\p{L}']+")

    /** The speaker named in a clause around speech, or null. [last] takes the verb nearest to the end. */
    internal fun speaker(clause: String, last: Boolean = false): Who? {
        val words = WORD.findAll(ChapterText.fold(clause).first).map { it.value }.toList().let { if (last) it.takeLast(16) else it.take(8) }
        val order = if (last) words.indices.reversed() else words.indices
        for (i in order) {
            arabic(words[i])?.let { return it }
            if (words[i] in SAY_EN) english(words, i)?.let { return it }
        }
        return null
    }

    private fun arabic(word: String): Who? {
        for (w in listOfNotNull(word, word.drop(1).takeIf { word.length > 2 && word[0] in "وف" })) {
            for (tail in TAILS) {
                if (!w.endsWith(tail)) continue
                when (w.dropLast(tail.length)) {
                    in ME_AR -> return Who.SOMEONE
                    in FEMALE_AR -> return Who.WOMAN
                    in MALE_AR -> return Who.MAN
                }
            }
        }
        return null
    }

    /** The nearest "he", "Laura"… to the verb at [v]; the word before it wins over the one after. */
    private fun english(words: List<String>, v: Int): Who? {
        for (d in 1..4) {
            for (k in listOf(v - d, v + d)) {
                // "asked her brother" names the one who listens.
                if (k > v && d > 2) continue
                when (words.getOrNull(k)) {
                    "i" -> return Who.SOMEONE
                    in MALE_EN -> return Who.MAN
                    in FEMALE_EN -> return Who.WOMAN
                }
            }
        }
        return null
    }
}
