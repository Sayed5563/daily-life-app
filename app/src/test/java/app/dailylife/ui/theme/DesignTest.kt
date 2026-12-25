package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.dailylife.save.designOf
import app.dailylife.save.names
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whatever the user picks, everything can be read. */
class DesignTest {
    @After fun back() { design = Design(); darkColours = false }

    private fun ratio(a: Color, b: Color): Float { val (x, y) = listOf(a.luminance(), b.luminance()).sorted(); return (y + 0.05f) / (x + 0.05f) }

    @Test fun wordsCanBeReadInEveryColourOnEveryBackground() {
        val bad = mutableListOf<String>()
        fun check(what: String, a: Color, b: Color, least: Float) { val r = ratio(a, b); if (r < least) bad += "${design.paint} ${design.backdrop} dark=$darkColours $what $r" }
        for (p in Paint.entries) for (b in Backdrop.entries) for (dark in listOf(false, true)) {
            design = Design(p, b); darkColours = dark
            check("button", OnAccent, Accent, 4.5f)
            check("words on card", AccentText, Surface, 4.5f)
            check("words on page", AccentText, Canvas, 4.5f)
            check("words on soft", AccentText, AccentSoft, 4.5f)
            check("ink on page", Ink, Canvas, 7f)
            check("second on page", InkSecondary, Canvas, 4.5f)
            check("second on card", InkSecondary, Surface, 4.5f)
            check("white on big card", OnHero, Area.PRAYER.fill, 4.5f)
            check("white on its other end", OnHero, p.next.fill, 4.5f)
            check("pale on big card", PrayerPale, Area.PRAYER.fill, 4.5f)
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun theRunScreenStaysStrongInEveryColour() = Paint.entries.forEach { p ->
        for (light in listOf(true, false)) Track.of(light, p).run {
            listOf("ink" to ratio(ink, ground), "quiet" to ratio(quiet, ground), "words" to ratio(words, tile), "good" to ratio(good, tile)).forEach { (n, r) -> assertTrue("$p $light $n $r", r >= 7f) }
            assertTrue("$p $light button", ratio(onAccent, accent) >= 6f)
        }
    }

    @Test fun aChoiceIsKeptByNameAndAnUnknownOneIsTheFirst() {
        val d = Design(Paint.TEAL, Backdrop.PURE, BigCard.TWO, Edges.STRAIGHT)
        assertEquals(d, designOf(d.names()))
        assertEquals(Design(big = BigCard.SHADE), designOf(mapOf("paint" to "PLAID", "big" to "SHADE")))
    }
}
