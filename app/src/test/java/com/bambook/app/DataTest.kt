package com.bambook.app

import com.bambook.app.data.AudioBook
import com.bambook.app.data.Authors
import com.bambook.app.data.Book
import com.bambook.app.data.BookLink
import com.bambook.app.data.DailyTime
import com.bambook.app.data.Highlight
import com.bambook.app.data.MetaMatch
import com.bambook.app.data.Pace
import com.bambook.app.data.QuotesFile
import com.bambook.app.data.ReadingStats
import com.bambook.app.data.ShelfList
import com.bambook.app.data.StatsMath
import com.bambook.app.data.UserShelf
import com.bambook.app.data.WikiSource
import com.bambook.app.formats.TocEntry
import com.bambook.app.remind.ReminderTime
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.reader.tocGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DataTest {
    // ---- time left in a book
    @Test fun timeLeftComesFromTheReadersOwnPace() {
        assertNull(Pace.left(60_000, 0.2f, 0.2f)) // too little time to judge by
        assertNull(Pace.left(3_600_000, 0f, 0.5f))
        assertNull(Pace.left(3_600_000, 0.5f, 1f))
        // An hour for a quarter of the book: two more hours for the half that is left.
        assertEquals(7_200_000L, Pace.left(3_600_000, 0.25f, 0.5f))
        // Never "0 minutes".
        assertEquals(60_000L, Pace.left(300_000, 0.97f, 0.975f))
    }

    @Test fun timeLeftInFormalArabic() {
        val s = Strings(AppLang.AR)
        assertEquals("المتبقي ساعتان و10 دقائق", s.left(130 * 60_000L))
        assertEquals("المتبقي 48 دقيقة", s.left(48 * 60_000L))
        assertEquals("المتبقي 3 ساعات", s.left(180 * 60_000L))
        assertEquals("المتبقي دقيقة", s.left(5_000))
        assertEquals("2 h 10 min left", Strings(AppLang.EN).left(130 * 60_000L))
        assertEquals(listOf("كتاب واحد", "كتابان", "7 كتب", "12 كتابًا", "100 كتاب", "105 كتب"), listOf(1, 2, 7, 12, 100, 105).map { s.books(it) })
    }

    // ---- shelves
    @Test fun aBookStandsOnSeveralShelves() {
        var all = ShelfList.place(emptyList(), listOf("a.epub", "b.pdf"), on = listOf("للسفر"))
        all = ShelfList.place(all, listOf("a.epub"), on = listOf("  مراجع  ", ""))
        assertEquals(listOf("للسفر", "مراجع"), all.map { it.name })
        all = ShelfList.place(all, listOf("a.epub"), on = emptyList(), off = listOf("للسفر"))
        assertEquals(setOf("b.pdf"), all[0].books)
        assertEquals(setOf("a.epub"), all[1].books)
    }

    @Test fun aShelfIsNotMadeTwice() {
        val all = ShelfList.place(listOf(UserShelf("Travel"), UserShelf("قصص الأطفال")), listOf("x"), on = listOf("travel", "قصص الاطفال"))
        assertEquals(2, all.size)
        assertTrue(all.all { it.books == setOf("x") })
    }

    @Test fun shelfNames() {
        val all = listOf(UserShelf("أ", setOf("1")), UserShelf("ب"))
        assertNull(ShelfList.rename(all, "أ", "ب"))
        assertNull(ShelfList.rename(all, "أ", "  "))
        assertEquals(UserShelf("ج", setOf("1")), ShelfList.rename(all, "أ", "ج")!![0])
    }

    @Test fun shelvesAreSavedAndReadBack() {
        val all = listOf(UserShelf("للسفر \"1\"", setOf("كتاب.epub", "b/c.pdf")), UserShelf("فارغ"))
        assertEquals(all, ShelfList.decode(ShelfList.encode(all)))
        assertEquals(emptyList<UserShelf>(), ShelfList.decode("not json"))
        assertEquals(emptyList<UserShelf>(), ShelfList.decode(null))
    }

    // ---- quotes
    private fun mark(ch: Int, at: Int, quote: String, note: String = "", label: String = "") = Highlight(bookId = 1, chapter = ch, start = at, end = at + 1, quote = quote, note = note, label = label)

    @Test fun quotesOfOneBook() {
        val p = QuotesFile.Part("كتاب", "مؤلف", listOf(mark(1, 5, "ثانٍ", label = "الفصل ٢"), mark(0, 9, "أول", "ملاحظتي", "الفصل ١")))
        assertEquals("# كتاب\n\n*مؤلف*\n\n## الفصل ١\n\n> أول\n\nملاحظتي\n\n## الفصل ٢\n\n> ثانٍ\n", QuotesFile.markdown("كتاب", listOf(p)))
        val text = QuotesFile.text("كتاب", listOf(p))
        assertTrue(text.indexOf("«أول»") < text.indexOf("«ثانٍ»"))
        assertTrue(text.contains("«أول»\nملاحظتي"))
    }

    @Test fun quotesOfAllBooks() {
        val md = QuotesFile.markdown("My quotes", listOf(QuotesFile.Part("A_1", "", listOf(mark(0, 0, "x\ny", label = "One"))), QuotesFile.Part("B", "", listOf(mark(0, 0, "", "only a note")))))
        assertTrue(md.contains("## A\\_1\n\n### One\n\n> x\n> y\n"))
        assertTrue(md.contains("## B\n\nonly a note\n"))
    }

    @Test fun fileNames() {
        assertEquals("اقتباسات كتاب جزء ١.md", QuotesFile.fileName("اقتباسات كتاب: جزء ١?", "md"))
        assertEquals("Pickbook.txt", QuotesFile.fileName("...", "txt"))
        assertTrue(QuotesFile.fileName("x".repeat(300), "txt").length < 100)
    }

    // ---- reminder
    private val cairo = ZoneId.of("Africa/Cairo")
    private fun at(h: Int, m: Int, day: Int = 10) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, cairo)

    @Test fun theReminderComesTodayOrTomorrow() {
        assertEquals(at(21, 0), ReminderTime.next(at(9, 30), 21 * 60))
        assertEquals(at(21, 0, 11), ReminderTime.next(at(21, 0), 21 * 60))
        assertEquals(at(0, 5, 11), ReminderTime.next(at(23, 59), 5))
    }

    @Test fun theReminderKeepsItsHourWhenTheClockChanges() {
        val before = ZonedDateTime.of(2026, 4, 23, 22, 0, 0, 0, cairo)
        val next = ReminderTime.next(before, 21 * 60)
        assertEquals(21, next.hour)
        assertTrue(next.isAfter(before))
    }

    @Test fun whatTheReminderSays() {
        assertEquals(0, ReminderTime.left(20 * 60_000L, 20))
        assertEquals("3 دقائق", ReminderTime.minutes(3, Strings(AppLang.AR)))
        assertEquals("12 دقيقة", ReminderTime.minutes(12, Strings(AppLang.AR)))
        assertEquals("تابع «س»" to "المتبقي لإتمام هدف اليوم: دقيقتان", ReminderTime.words("س", 18 * 60_000L, 20, Strings(AppLang.AR)))
        assertEquals("Time to read", ReminderTime.words(null, 0, 20, Strings(AppLang.EN)).first)
    }

    // ---- numbers
    @Test fun streaks() {
        val days = mapOf(10L to 60L, 9L to 60L, 8L to 60L, 6L to 60L)
        assertEquals(3, StatsMath.streak(days, 60, 10))
        assertEquals("today is not over yet", 3, StatsMath.streak(days, 60, 11))
        assertEquals(0, StatsMath.streak(days, 60, 12))
        assertEquals(3, StatsMath.longestStreak(days, 60))
    }

    @Test fun monthsOfAYear() {
        val d = LocalDate.of(2026, 3, 5).toEpochDay()
        val m = StatsMath.months(listOf(DailyTime(d, ReadingStats.READ, 5), DailyTime(d, ReadingStats.LISTEN, 7), DailyTime(d - 365, ReadingStats.READ, 9)), 2026)
        assertEquals(5L to 7L, m[2])
        assertEquals(5L, m.sumOf { it.first })
    }

    // ---- books and audiobooks
    private fun book(id: Long, title: String, author: String = "", audio: Long = 0) = Book(id = id, uri = "u$id", fileName = "$title.epub", title = title, author = author, format = "EPUB", audioId = audio)
    private fun sound(id: Long, title: String, author: String = "") = AudioBook(id = id, folderUri = "f$id", title = title, author = author)

    @Test fun eachAudiobookIsLinkedOnce() {
        val got = BookLink.pairs(
            listOf(book(1, "الأيام", "طه حسين"), book(2, "الأيام", "كاتب آخر"), book(3, "كتاب بلا صوت"), book(4, "مربوط", audio = 12)),
            listOf(sound(10, "الايام", "طه حسين"), sound(12, "مربوط")),
        )
        assertEquals(mapOf(1L to 10L), got)
    }

    @Test fun chapterNumbers() {
        assertEquals(13, BookLink.number("الفصل الثالث عشر"))
        assertEquals(3, BookLink.number("03 - Storm"))
        assertEquals(3, BookLink.number("Chapter Three"))
        assertNull(BookLink.number("مقدمة"))
    }

    @Test fun textAndSoundPointAtEachOther() {
        val link = BookLink(listOf("Chapter 1" to 0, "Chapter 2" to 1), listOf(100L, 300L), listOf("1" to 1000L, "2" to 1000L))
        assertEquals(1 to 500L, link.toAudio(1, 0.5f))
        assertEquals(1 to 0.5f, link.toText(1, 500))
    }

    @Test fun sameAuthorHoweverWritten() {
        assertTrue(MetaMatch.sameAuthor("نجيب محفوظ", "محفوظ، نجيب"))
        assertEquals(1, Authors.group(listOf("أحمد أمين", "احمد امين")) { it }.size)
    }

    // ---- contents and catalogs
    @Test fun contentsAreGroupedUnderTheirParts() {
        val toc = listOf(1, 2, 2, 1, 3).mapIndexed { i, d -> TocEntry("$i", i, null, d) }
        assertEquals(listOf(0 to listOf(1, 2), 3 to listOf(4)), tocGroups(toc).map { it.head to it.children })
        assertTrue(tocGroups(emptyList()).isEmpty())
    }

    @Test fun wikisourceNamesEachWorkOnce() {
        val json = """{"continue":{"sroffset":50},"query":{"search":[{"title":"كليلة ودمنة"},{"title":"كليلة ودمنة/باب الأسد"},{"title":"مجلة الرسالة/1"}]}}"""
        val f = WikiSource.page("wikisource:search?q=x&o=0") { json.toByteArray() }
        assertEquals(listOf("كليلة ودمنة"), f.entries.map { it.title })
        assertTrue(f.next!!.endsWith("o=50"))
        assertFalse(f.entries[0].downloads.isEmpty())
    }
}
