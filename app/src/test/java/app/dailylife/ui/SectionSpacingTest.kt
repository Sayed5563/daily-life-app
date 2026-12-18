package app.dailylife.ui

import androidx.compose.ui.unit.dp
import app.dailylife.ui.theme.Spacing
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Polish spec rule 3: sections are 32 dp apart, and the top-level screen columns use that token. */
class SectionSpacingTest {
    private val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
    private fun src(rel: String) = File(root, "app/dailylife/$rel").readText()

    @Test fun tokenIs32() { assertEquals(32.dp, Spacing.Section) }

    @Test fun meGrowAndSettingsSpaceTheirSectionsByTheToken() {
        for (f in listOf("me/MeScreen.kt", "grow/GrowScreen.kt", "me/settings/SettingsPage.kt")) {
            assertTrue("$f should space sections with Spacing.Section", src(f).contains("spacedBy(Spacing.Section)"))
        }
        assertTrue(src("today/TodayScreen.kt").contains("padding(top = Spacing.Section)"))
    }
}
