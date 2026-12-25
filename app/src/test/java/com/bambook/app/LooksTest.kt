package com.bambook.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.bambook.app.data.BookRepository
import com.bambook.app.playback.skipTarget
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.reader.PageMode
import com.bambook.app.ui.reader.READER_THEMES
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Every look of the app and of the book page has a day and a night version that can be read. */
class LooksTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun readable(what: String, text: Color, back: Color, min: Float) = contrast(text, back).let { assertTrue("$what: $it", it >= min) }

    @Test fun everyStyleHasDayAndNight() {
        for (style in AppStyle.entries) for (dark in listOf(false, true)) {
            val p = paletteFor(style, dark)
            val name = "$style dark=$dark"
            assertEquals(name, dark, p.dark)
            assertEquals(name, dark, p.cream.luminance() < 0.2f)
            readable("$name ink", p.ink, p.cream, 7f)
            readable("$name ink on paper", p.ink, p.paper, 7f)
            readable("$name muted", p.muted, p.cream, 3f)
        }
    }

    @Test fun glassStylesAreReadableByDay() {
        for (style in listOf(AppStyle.AURORA, AppStyle.LOTUS)) {
            val p = paletteFor(style, false)
            readable("$style accent", p.coral, p.cream, 4.5f)
            readable("$style muted", p.muted, p.cream, 4.5f)
            for (tone in listOf(Tone.INK, Tone.DEEP, Tone.NIGHT, Tone.FLOAT, Tone.CORAL, Tone.SUN)) {
                val look = tone.look(style, false)
                readable("$style $tone", look.fg, look.bg.compositeOver(p.cream), 4.5f)
            }
        }
    }

    @Test fun everyPageThemeHasDayAndNight() {
        assertEquals(8, READER_THEMES.map { it.id }.toSet().size)
        for (t in READER_THEMES) for (dark in listOf(false, true)) {
            val look = t.look(dark)
            assertEquals(t.id, dark, look.dark)
            assertEquals(t.id, dark, look.bg.luminance() < 0.2f)
            readable("${t.id} dark=$dark", look.fg, look.bg, 7f)
        }
        assertEquals("#1C2621", READER_THEMES.first().day.fgHex)
        assertEquals("#000000", READER_THEMES.last().night.bgCss)
    }

    @Test fun pageModeFollowsTheAppUnlessChosen() {
        assertTrue(PageMode.AUTO.dark(app = true))
        assertFalse(PageMode.AUTO.dark(app = false))
        assertFalse(PageMode.DAY.dark(app = true))
        assertTrue(PageMode.NIGHT.dark(app = false))
        // Before v0.26 nothing was saved: the themes that were dark stay dark.
        assertEquals(PageMode.NIGHT, PageMode.of(null, "dusk"))
        assertEquals(PageMode.AUTO, PageMode.of(null, "paper"))
        assertEquals(PageMode.DAY, PageMode.of("day", "dusk"))
    }

    @Test fun skippingWorksBeforeTheLengthIsKnown() {
        assertEquals(90_000L, skipTarget(60_000, 30_000, Long.MIN_VALUE + 1))
        assertEquals(70_000L, skipTarget(60_000, 30_000, 70_000))
        assertEquals(0L, skipTarget(5_000, -15_000, 70_000))
    }

    @Test fun anotherBookWithTheSameNameKeepsBoth() {
        val dir = tmp.newFolder()
        val a = BookRepository.keepCopy("one".byteInputStream(), dir, "book.epub")
        val b = BookRepository.keepCopy("two".byteInputStream(), dir, "book.epub")
        assertEquals("one", a.readText())
        assertEquals("two", b.readText())
        assertEquals("book (2).epub", b.name)
        assertEquals(b, BookRepository.keepCopy("two".byteInputStream(), dir, "book.epub"))
        assertEquals(2, dir.list()!!.size)
    }
}
