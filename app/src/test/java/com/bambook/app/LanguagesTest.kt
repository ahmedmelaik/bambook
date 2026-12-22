package com.bambook.app

import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.Phrases
import com.bambook.app.ui.reader.Lookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguagesTest {
    private val p = Phrases.read("Books\tLivres\nPage {0} of {1}\tPage {0} sur {1}\n{0} of {1} min\t{1} dakikadan {0}\nTwo\\nlines\tDeux\\nlignes\nDelete “{0}”?\tSupprimer « {0} » ?\n")

    @Test fun sentencesWithNumbersInThem() {
        assertEquals("Livres", p.say("Books"))
        assertEquals("Page 3 sur 120", p.say("Page 3 of 120"))
        assertEquals("30 dakikadan 12", p.say("12 of 30 min"))
        assertEquals("Deux\nlignes", p.say("Two\nlines"))
        assertEquals("Supprimer « Prix: $5 \\ 10 » ?", p.say("Delete “Prix: $5 \\ 10”?"))
    }

    @Test fun anUnknownSentenceStaysEnglish() {
        assertEquals("Something new", p.say("Something new"))
        assertEquals("", p.say(""))
    }

    private fun file(l: AppLang) = File("src/main/assets/i18n/${l.code}.txt")

    @Test fun everyLanguageHasItsFile() {
        for (l in AppLang.entries) if (l != AppLang.AR && l != AppLang.EN) {
            val words = Phrases.read(file(l).readText())
            assertNotEquals(l.name, "Settings", words.say("Settings"))
            assertTrue(l.name, words.say("Page 7 of 90").let { "7" in it && "90" in it })
            assertTrue(l.name, "Dune" in words.say("Delete the shelf “Dune”?"))
        }
    }

    @Test fun whereATranslationGoes() {
        assertEquals("ar", Lookup.target("en", AppLang.AR))
        assertEquals("en", Lookup.target("ar", AppLang.AR))
        assertEquals("ar", Lookup.target("en", AppLang.EN))
        assertEquals("tr", Lookup.target("ar", AppLang.TR))
        assertEquals("en", Lookup.target("fr", AppLang.FR))
    }
}
