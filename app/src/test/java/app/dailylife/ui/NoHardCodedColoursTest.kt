package app.dailylife.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** New look A: every colour in a screen comes from the theme; literals live in ui/theme and the four night screens only. */
class NoHardCodedColoursTest {
    private val root = listOf("src/main/java/app/dailylife", "app/src/main/java/app/dailylife").map(::File).first { it.isDirectory }

    private val nightScreens = setOf("lock/BlockScreen.kt", "lock/UnlockScreen.kt", "reading/NightReadingScreen.kt", "limit/TimeUpScreen.kt")

    private fun screens() = root.walkTopDown().filter { it.extension == "kt" }.filter { f ->
        val rel = f.relativeTo(root).invariantSeparatorsPath
        !rel.startsWith("ui/theme/") && rel !in nightScreens
    }.toList()

    @Test fun screensUseThemeColoursOnly() {
        val banned = listOf("Color(0x", "Color.White", "Color.Black")
        val offenders = screens().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                if (banned.any { line.contains(it) }) "${f.relativeTo(root).path}:${i + 1}" else null
            }
        }
        assertTrue("Colour literals outside the theme: $offenders", offenders.isEmpty())
    }

    @Test fun theScanSeesTheScreens() {
        assertTrue(screens().size > 30)
        assertTrue(screens().none { it.name == "Color.kt" })
    }
}
