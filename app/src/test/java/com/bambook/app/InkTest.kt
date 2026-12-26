package com.bambook.app

import com.bambook.app.ui.InkMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The drop of ink of paper mode. */
class InkTest {
    private fun InkMap.wetPart() = wet.sumOf { it.toInt() and 0xFF } / 255.0 / wet.size

    @Test fun startsAtTheFingerAndCoversEverything() {
        for ((w, h) in listOf(1080 to 2400, 2400 to 1080, 720 to 1280)) {
            val m = InkMap(w, h, w * 0.8f, h * 0.05f)
            assertEquals(0, m.w % 8)
            m.at(0f)
            assertTrue("dry at first", m.wetPart() < 0.001)
            m.at(0.1f)
            val i = (m.h * 0.05f).toInt() * m.w + (m.w * 0.8f).toInt()
            assertTrue("the drop is under the finger", m.wet[i].toInt() and 0xFF > 200)
            assertTrue("and still small", m.wetPart() < 0.2)
            var last = 0.0
            for (k in 1..20) { m.at(k / 20f); assertTrue("never dries again", m.wetPart() >= last); last = m.wetPart() }
            assertTrue("all wet at the end", m.wet.all { it.toInt() and 0xFF == 255 })
            assertTrue("no ink left on the page", m.ink.all { it.toInt() == 0 })
        }
    }
}
