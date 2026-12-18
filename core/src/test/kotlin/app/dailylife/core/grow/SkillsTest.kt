package app.dailylife.core.grow

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SkillsTest {
    private val skill = Skill(
        id = "s1",
        name = "Learn to swim",
        steps = listOf(
            SkillStep("a", "Book a session", done = true),
            SkillStep("b", "Float on your back", done = true),
            SkillStep("c", "Swim one length"),
            SkillStep("d", "Swim four lengths"),
        ),
    )

    @Test
    fun nextStepIsFirstUndone() {
        assertEquals("c", skill.nextStep()?.id)
        assertEquals(2 to 4, skill.progress())
    }

    @Test
    fun completeMarksStep() {
        val next = skill.complete("c")
        assertEquals("d", next.nextStep()?.id)
        assertEquals(3 to 4, next.progress())
    }

    @Test
    fun finishedSkillHasNoNextStep() {
        val finished = skill.complete("c").complete("d")
        assertNull(finished.nextStep())
        assertEquals(4 to 4, finished.progress())
    }

    @Test
    fun unknownStepLeavesSkillUnchanged() {
        assertEquals(skill, skill.complete("nope"))
    }
}
