package app.dailylife.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Polish spec rule 1: white cards float on a shadow; none of them draws the thin grey Border outline any more. */
class NoOutlineCardsTest {
    private val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }

    private fun sources() = root.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun noCardDrawsTheBorderOutline() {
        val offenders = sources().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                // Round check-mark rings (CircleShape) are not cards and may keep their grey ring.
                if (!line.contains("CircleShape") && Regex("""\.border\([^)]*\bBorder\b""").containsMatchIn(line)) "${f.name}:${i + 1}" else null
            }
        }
        assertTrue("Cards still draw the Border outline: $offenders", offenders.isEmpty())
    }

    @Test fun sharedElevationFileExists() {
        assertTrue(sources().any { it.name == "Elevation.kt" })
    }
}
