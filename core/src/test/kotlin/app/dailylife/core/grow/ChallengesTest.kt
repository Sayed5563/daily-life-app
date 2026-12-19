package app.dailylife.core.grow

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChallengesTest {
    private val date = LocalDate.of(2026, 12, 18)

    @Test
    fun atLeastFiftyIdeas() {
        val all = ChallengeIdeas.all
        assertTrue(all.size >= 50)
        ChallengeType.values().forEach { type ->
            assertTrue(all.count { it.type == type } >= 15, "$type has too few ideas")
        }
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.en.isNotBlank() && it.ar.isNotBlank() })
    }

    @Test
    fun noReligiousIdeas() {
        val ids = ChallengeIdeas.all.map { it.id }
        assertTrue("new-dua" !in ids && "new-memorise-verse" !in ids)
        assertTrue(ChallengeIdeas.all.none { it.id.endsWith("dua") || it.id.endsWith("memorise-verse") })
    }

    @Test
    fun sameIdeaAllDay() {
        assertEquals(
            ChallengePicker.forDate(date, emptySet(), 0),
            ChallengePicker.forDate(date, emptySet(), 0),
        )
    }

    @Test
    fun anotherIdeaChanges() {
        assertNotEquals(
            ChallengePicker.forDate(date, emptySet(), 0),
            ChallengePicker.forDate(date, emptySet(), 1),
        )
    }

    @Test
    fun recentlyDoneExcluded() {
        val keep = ChallengeIdeas.all[7]
        val done = ChallengeIdeas.all.map { it.id }.toSet() - keep.id
        for (skip in 0..5) {
            assertEquals(keep, ChallengePicker.forDate(date, done, skip))
        }
    }

    @Test
    fun everythingDoneFallsBackToAllIdeas() {
        val done = ChallengeIdeas.all.map { it.id }.toSet()
        assertTrue(ChallengePicker.forDate(date, done, 0) in ChallengeIdeas.all)
    }

    @Test
    fun negativeSkipStillPicksAnIdea() {
        assertTrue(ChallengePicker.forDate(date, emptySet(), -3) in ChallengeIdeas.all)
    }

    @Test
    fun idPrefixMatchesType() {
        val prefixes = mapOf(
            ChallengeType.NEW to "new-",
            ChallengeType.UNCOMFORTABLE to "unc-",
            ChallengeType.UNEXPECTED to "unx-",
        )
        ChallengeIdeas.all.forEach {
            assertTrue(it.id.startsWith(prefixes.getValue(it.type)), "${it.id} has the wrong prefix")
            assertTrue(!it.id.removePrefix(prefixes.getValue(it.type)).let { rest -> rest.startsWith("new-") || rest.startsWith("unc-") || rest.startsWith("unx-") }, "${it.id} has a doubled prefix")
        }
    }
}
