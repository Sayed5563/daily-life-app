package app.dailylife.core.plan

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TemplatesTest {
    @Test
    fun studentTemplateKindsInOrder() {
        val blocks = Templates.blocks(DayTemplate.STUDENT)
        assertEquals(
            listOf(
                BlockKind.RUN, BlockKind.SHOWER, BlockKind.STUDY, BlockKind.READING,
                BlockKind.GAMING, BlockKind.COOKING, BlockKind.FRIENDS, BlockKind.NIGHT_READING,
            ),
            blocks.map { it.kind },
        )
        assertEquals(120, blocks.first { it.kind == BlockKind.GAMING }.timeLimitMinutes)
        assertEquals("student-gaming", blocks.first { it.kind == BlockKind.GAMING }.id)
    }

    @Test
    fun workerAndWeekendRows() {
        assertEquals(
            listOf(BlockKind.RUN, BlockKind.SHOWER, BlockKind.WORK, BlockKind.READING, BlockKind.FREE_TIME, BlockKind.NIGHT_READING),
            Templates.blocks(DayTemplate.WORKER).map { it.kind },
        )
        assertEquals(60, Templates.blocks(DayTemplate.WORKER).first { it.kind == BlockKind.FREE_TIME }.timeLimitMinutes)
        assertEquals(
            listOf(
                BlockKind.RUN, BlockKind.SHOWER, BlockKind.CLEANING, BlockKind.READING,
                BlockKind.GAMING, BlockKind.CENTRE, BlockKind.FRIENDS, BlockKind.NIGHT_READING,
            ),
            Templates.blocks(DayTemplate.WEEKEND).map { it.kind },
        )
        assertEquals(emptyList<Block>(), Templates.blocks(DayTemplate.EMPTY))
    }

    @Test
    fun idsAreUniqueAcrossTemplates() {
        val ids = DayTemplate.values().flatMap { t -> Templates.blocks(t).map { it.id } }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun weekAssignment() {
        val weekdays = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        for (t in listOf(DayTemplate.STUDENT, DayTemplate.WORKER)) {
            val w = Templates.weekAssignment(t)
            weekdays.forEach { assertEquals(t, w[it]) }
            assertEquals(DayTemplate.WEEKEND, w[DayOfWeek.SATURDAY])
            assertEquals(DayTemplate.WEEKEND, w[DayOfWeek.SUNDAY])
        }
        for (t in listOf(DayTemplate.WEEKEND, DayTemplate.EMPTY)) {
            val w = Templates.weekAssignment(t)
            assertEquals(7, w.size)
            DayOfWeek.values().forEach { assertEquals(t, w[it]) }
        }
    }

    @Test
    fun overrideWinsOverTemplate() {
        val date = LocalDate.of(2027, 3, 20)
        val custom = listOf(
            Block("c1", BlockKind.CUSTOM, "Dentist", Anchor.Clock(java.time.LocalTime.of(10, 0)), 30),
        )
        val all = DayTemplate.values().associateWith { Templates.blocks(it) }
        val week = Templates.weekAssignment(DayTemplate.STUDENT)
        assertEquals(custom, DayPlanner.blocksFor(date, week, all, mapOf(date to custom)))
        // Saturday without override uses the weekend template
        assertEquals(all.getValue(DayTemplate.WEEKEND), DayPlanner.blocksFor(date, week, all, emptyMap()))
    }
}
