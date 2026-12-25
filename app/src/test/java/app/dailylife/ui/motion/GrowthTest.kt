package app.dailylife.ui.motion

import androidx.compose.animation.EnterExitState.PostExit
import androidx.compose.animation.EnterExitState.PreEnter
import androidx.compose.animation.EnterExitState.Visible
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthTest {
    private val row = Rect(10f, 200f, 300f, 260f)
    private val g = Growth().apply { put(Growth.key("me", "settings/look"), row) }

    @Test fun onlyAPageWithACardGrows() {
        assertTrue(g.opens("1", "me", "settings/look"))
        assertEquals(row, g.place("1"))
        assertEquals(listOf(0f, 1f), listOf(g.start("1", PreEnter), g.start("1", Visible)))
        assertFalse(g.opens("2", "today", "settings/look"))
        assertNull(g.place("2"))
        assertEquals(1f, g.start("2", PreEnter))
        assertFalse("switched off", g.opens("3", "me", "settings/look", allowed = false))
        assertFalse(g.closes("3", "me"))
    }

    @Test fun coveredByAnotherPageItStaysWhole() {
        g.opens("1", "me", "settings/look")
        g.opens("2", "settings/look", "settings/deeper")
        assertEquals(1f, g.start("1", PostExit))
        // Uncovered again.
        assertFalse(g.closes("2", "settings/look"))
        assertEquals(1f, g.start("1", PreEnter))
        assertTrue(g.closes("1", "me"))
        assertEquals(0f, g.start("1", PostExit))
        assertFalse("somewhere else", g.closes("1", "today"))
    }
}
