package com.bambook.app.speech

import com.bambook.app.formats.ChapterText
import com.bambook.app.formats.Sentence
import com.bambook.app.formats.Wording

/** Who says a piece of text. [SOMEONE] is speech whose speaker is not known. */
enum class Who { NARRATOR, MAN, WOMAN, SOMEONE }

/** [name] is the speaker's name as a key (see [Dialogue.key]), when the text tells it. */
data class Part(val text: String, val who: Who, val name: String? = null)

/** Somebody who speaks in a book. */
data class Person(val key: String, val label: String, val who: Who, val count: Int)

/**
 * Finds the speech in a chapter, by quotation marks or a dash at the start of a paragraph, and guesses from words like
 * "قالت" or "he said" whether a man or a woman speaks. When in doubt it does not guess. Pure Kotlin, so it can be tested without Android.
 */
object Dialogue {
    internal data class Speaker(val who: Who, val name: String? = null, val label: String = "", val maybe: String? = null)
    private class Span(val from: Int, val to: Int, var by: Speaker = Speaker(Who.SOMEONE))

    /** Names are compared without vowel marks and letter shapes. */
    fun key(name: String) = ChapterText.fold(name.trim()).first

    private val PAIRS = mapOf('«' to '»', '“' to '”', '„' to '“', '"' to '"')
    private const val LONGEST = 900
    private const val ENDS = ".!?؟…\n"

    /** Speech and its speakers. Names next to a verb are learned first, then they are found in other places too. */
    private fun speech(text: String, known: Map<String, Who>): List<Span> {
        val spans = (quotes(text) + dashes(text)).sortedBy { it.from }.fold(ArrayList<Span>()) { all, s -> if (all.isEmpty() || s.from >= all.last().to) all += s; all }
        name(text, spans, known)
        val heard = spans.mapNotNull { s -> s.by.name?.let { it to s.by.who } }.toMap()
        // "قال لسالم" is not a person called "لسالم".
        val learned = heard.filterKeys { !(it[0] == 'ل' && (it.drop(1) in heard || it.drop(1) in known)) } +
            // "دخلت ليلى وقالت": one such place proves nothing, several do.
            spans.filter { it.by.maybe != null }.groupBy { it.by.maybe!! }.filter { it.value.size > 1 }.mapValues { it.value[0].by.who } + known
        if (learned.size > known.size) name(text, spans, learned)
        return spans
    }

    /** Everybody with a name who speaks in these sentences. */
    fun people(lines: List<Sentence>, known: Map<String, Who> = emptyMap()): List<Person> =
        speech(join(lines, IntArray(lines.size)), known).filter { it.by.name != null }.groupBy { it.by.name!! }.map { (k, all) ->
            Person(k, all.firstOrNull { it.by.label.isNotEmpty() }?.by?.label ?: k, all.groupingBy { it.by.who }.eachCount().maxBy { it.value }.key, all.size)
        }

    /** For every sentence its parts, in order. A sentence without speech is one part. [known] are names the reader gave. */
    fun parts(lines: List<Sentence>, known: Map<String, Who> = emptyMap()): List<List<Part>> {
        val at = IntArray(lines.size)
        val text = join(lines, at)
        val spans = speech(text, known)
        var next = 0
        return lines.indices.map { i ->
            val from = at[i]
            val to = from + lines[i].text.length
            while (next < spans.size && spans[next].to <= from) next++
            val out = ArrayList<Part>()
            fun add(a: Int, b: Int, by: Speaker?) {
                val t = text.substring(a, b).trim()
                if (t.none { it.isLetterOrDigit() }) return
                // Two neighbours of the same speaker sound better in one breath.
                val part = Part(t, by?.who ?: Who.NARRATOR, by?.name)
                if (out.isNotEmpty() && out.last().who == part.who && out.last().name == part.name) out[out.size - 1] = part.copy(text = out.last().text + " " + t) else out += part
            }
            var p = from
            var k = next
            while (k < spans.size && spans[k].from < to) {
                val s = spans[k++]
                if (s.from > p) add(p, s.from, null)
                add(maxOf(s.from, from), minOf(s.to, to), s.by)
                p = minOf(s.to, to)
            }
            if (p < to) add(p, to, null)
            out.ifEmpty { listOf(Part(lines[i].text, Who.NARRATOR)) }
        }
    }

    private fun join(lines: List<Sentence>, at: IntArray): String {
        val sb = StringBuilder()
        lines.forEachIndexed { i, l ->
            if (i > 0) sb.append(if (l.opens) '\n' else ' ')
            at[i] = sb.length
            sb.append(l.text)
        }
        return sb.toString()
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

    private fun name(t: String, spans: List<Span>, known: Map<String, Who>) {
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
            val found = if (leads) speaker(before, known, true) ?: speaker(after, known) else speaker(after, known) ?: speaker(before, known, true)
            s.by = found
                // The same paragraph goes on: «…» قالت ليلى. «…»
                ?: if (last != null && '\n' !in t.substring(last.to, s.from) && s.from - last.to < 120) last.by else Speaker(Who.SOMEONE)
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
        "man boy father brother uncle son king prince husband mr sir lord grandfather gentleman james john robert michael william david richard joseph thomas charles " +
            "daniel matthew mark paul george edward henry peter jack tom harry sam ben adam alex andrew arthur frank fred jake joe luke max nick oliver oscar simon steve tim victor walter ahmed mohamed ali omar hassan"
        ).split(' ').toSet()
    private val FEMALE_EN = (
        "woman girl mother sister aunt daughter queen princess wife mrs miss ms madam lady grandmother mary elizabeth anna anne emma alice jane sarah laura linda susan margaret " +
            "kate katherine catherine lucy julia helen grace sophie sophia rose ruth rachel rebecca emily ellen diana clara charlotte claire amy amelia eva eve lily nancy olivia victoria layla laila fatima mona nora"
        ).split(' ').toSet()

    /** Words that follow "قال" without being a name. */
    private val NOT_NAMES = (
        "قرب بجانب امام خلف تحت فوق داخل خارج نحو وراء حول بين مع الان حتي اذا اذ كما ايضا شيء احد راس عين يد " +
            "هو هي وهو وهي ثم في من علي الي عن ان انه انها قد لقد بعد قبل عند حين عندما لما ما ماذا لا لم لن نعم بلا دون بدون كان كانت هذا هذه ذلك تلك كل بعض اخيرا فجاه مره فورا " +
            "بصوت بهدوء بغضب بسرعه بحزن بفرح بدهشه بحده بلهجه بنبره باسما مبتسما مبتسمه ضاحكا ضاحكه ساخرا ساخره متسايلا غاضبا غاضبه باكيا باكيه هامسا هامسه نفسه نفسها الاثنان الجميع احدهم احداهن"
        ).split(' ').toSet()
    private val NOT_NAMES_EN = "he she they we it you i the a an and but then when as while that this his her my our their no yes so at in on to for with suddenly finally".split(' ').toSet()
    private val TO_AR = setOf("له", "لها", "لي", "لهم", "لنا", "لك")

    /** The speaker told by a clause around speech, or null. [last] takes the verb nearest to the end. */
    internal fun speaker(clause: String, known: Map<String, Who> = emptyMap(), last: Boolean = false): Speaker? {
        val raw = NAME.findAll(clause).map { it.value }.toList().let { if (last) it.takeLast(16) else it.take(8) }
        val words = raw.map { ChapterText.fold(it).first }
        val order = if (last) words.indices.reversed() else words.indices
        for (i in order) {
            arabic(words[i])?.let { who -> return arabicName(raw, words, i, who, known) }
            if (words[i] in SAY_EN) english(raw, words, i, known)?.let { return it }
        }
        return null
    }

    private val NAME = Regex("[\\p{L}\\p{M}\\u0640']+")

    private fun arabicName(raw: List<String>, words: List<String>, v: Int, who: Who, known: Map<String, Who>): Speaker {
        if (who == Who.SOMEONE) return Speaker(who)
        fun fits(k: String) = known[k]?.let { it == who || it == Who.SOMEONE } == true
        // "قال سالم", "قالت له ليلى"
        val n = if (words.getOrNull(v + 1) in TO_AR) v + 2 else v + 1
        val w = words.getOrNull(n)
        if (w != null && (fits(w) || isName(w, known))) return Speaker(who, w, Wording.strip(raw[n]))
        // "دخلت ليلى مسرعة وقالت": a name known from elsewhere
        val k = (v - 1 downTo 0).firstOrNull { fits(words[it]) } ?: return Speaker(who, maybe = subject(words, v, who))
        return Speaker(who, words[k], Wording.strip(raw[k]))
    }

    /** The word after the first verb of a clause, when it could be a person: "دخلت ليلى مسرعة وقالت". */
    private fun subject(words: List<String>, v: Int, who: Who): String? {
        val a = words.indexOfFirst { it !in NOT_NAMES }
        val w = words.getOrNull(a + 1) ?: return null
        if (a < 0 || a + 1 >= v || (who == Who.WOMAN) != words[a].endsWith('ت') || words[a].length < 3) return null
        return w.takeIf { isName(it, emptyMap()) && !it.startsWith("ال") && it.last() != 'ه' && !it.endsWith("ها") && !it.endsWith("هم") && it[0] !in "ب" }
    }

    private fun isName(w: String, known: Map<String, Who>) = w.length >= 3 && w !in NOT_NAMES && arabic(w) == null && !(w.endsWith('ا') && w.length > 4) &&
        // "قال لسالم" names the one who listens.
        !(w[0] == 'ل' && w.drop(1) in known) && !w.startsWith("لل")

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

    private fun gender(word: String?, known: Map<String, Who>): Who? = when (word) {
        null -> null
        in MALE_EN -> Who.MAN
        in FEMALE_EN -> Who.WOMAN
        else -> known[word]
    }

    /** The nearest "he", "Laura"… to the verb at [v]; the word before it wins over the one after. */
    private fun english(raw: List<String>, words: List<String>, v: Int, known: Map<String, Who>): Speaker? {
        for (d in 1..4) {
            for (k in listOf(v - d, v + d)) {
                // "asked her brother" names the one who listens.
                if (k > v && d > 2) continue
                val w = words.getOrNull(k) ?: continue
                if (w == "i") return Speaker(Who.SOMEONE)
                val named = raw[k][0].isUpperCase() && w !in NOT_NAMES_EN && w.length > 1
                val g = gender(w, known)
                if (named && (g != null || d == 1)) return Speaker(g ?: Who.SOMEONE, w, raw[k])
                if (g != null) return Speaker(g)
                if (w == "he") return Speaker(Who.MAN)
                if (w == "she") return Speaker(Who.WOMAN)
            }
        }
        return null
    }
}
