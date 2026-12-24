package app.dailylife.core.meals

import java.time.LocalDate
import java.time.LocalTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** All meals here are made up. */
class MealBookTest {
    private val day = LocalDate.of(2027, 3, 20)
    private fun meal(id: String, hour: Int, vararg options: String) = Meal(id, Words(id, id), LocalTime.of(hour, 0), options.toList())
    private val soup = MealPlan(listOf(meal("a", 8, "red soup", "blue soup"), meal("b", 14, "green cake", "pink cake")), listOf("Sing"), emptyList())
    private val pie = MealPlan(listOf(meal("a", 9, "star pie", "moon pie")), listOf("Dance"), emptyList())
    private val first = KeptPlan("soup", 1, day.minusDays(10), soup)
    private val second = KeptPlan("pie", 2, day, pie)

    private fun MealBook.text(date: LocalDate, meal: String): String? =
        day(date)!!.chosen[meal]?.let { i -> planFor(date)!!.plan.meals.first { it.id == meal }.options[i] }

    @Test fun `an old day still shows what was chosen after a new plan`() {
        val days = listOf(MealDay(day.minusDays(1), "soup", mapOf("a" to 1), setOf("a")), MealDay(day, "pie", mapOf("a" to 1)))
        val book = MealBook(listOf(first, second), days)
        assertEquals("blue soup", book.text(day.minusDays(1), "a"))
        assertEquals("moon pie", book.text(day, "a"))
    }

    @Test fun `an empty day has the plan that counted then`() {
        val book = MealBook(listOf(second, first), listOf(MealDay(day, "soup")))
        assertEquals("soup", book.planFor(day.minusDays(1))!!.id)
        assertEquals("pie", book.planFor(day)!!.id)
        assertEquals("pie", book.day(day)!!.planId, "an emptied day moves to the plan of that day")
        assertEquals("soup", book.planFor(day.minusDays(300))!!.id, "before the first plan")
    }

    @Test fun `going back to the first plan keeps the days between`() {
        val book = MealBook(listOf(first, second, KeptPlan("soup", 3, day.plusDays(5), soup)), emptyList())
        assertEquals(listOf("soup", "pie", "soup"), listOf(-1L, 2L, 5L).map { book.planFor(day.plusDays(it))!!.id })
    }

    @Test fun `without a plan there is no day`() {
        val book = MealBook(emptyList(), emptyList())
        assertFalse(book.hasPlan)
        assertNull(book.day(day))
        assertNull(book.next(day, LocalTime.NOON))
        assertEquals(0, book.fullDaysInRow(day))
    }

    @Test fun `eaten needs a choice, and an eaten meal keeps one`() {
        val empty = MealDay(day, "soup")
        assertEquals(empty, empty.toggleEaten("a"))
        val eaten = empty.choose("a", 0).toggleEaten("a")
        assertEquals(setOf("a"), eaten.eaten)
        assertEquals(eaten, eaten.choose("a", 0))
        assertEquals(1, eaten.choose("a", 1).chosen["a"])
        assertTrue(eaten.toggleEaten("a").choose("a", 0).isEmpty)
        assertTrue(empty.toggleAdvice(3).toggleAdvice(3).isEmpty)
    }

    @Test fun `full days in a row`() {
        fun full(back: Long) = MealDay(day.minusDays(back), "soup", mapOf("a" to 0, "b" to 0), setOf("a", "b"))
        fun row(vararg days: MealDay) = MealBook(listOf(first), days.toList()).fullDaysInRow(day)
        assertEquals(2, row(full(1), full(2), full(4)))
        assertEquals(3, row(full(0), full(1), full(2)))
        assertEquals(0, row(full(2)))
        assertEquals(0, row(full(1).copy(eaten = setOf("a"))))
        assertEquals(0, row(full(1).copy(eaten = setOf("a", "gone"))), "a meal the plan does not have does not count")
    }

    @Test fun `next meal follows the time of day`() {
        fun next(hour: Int, vararg eaten: String) =
            MealBook(listOf(first), listOf(MealDay(day, "soup", mapOf("a" to 0, "b" to 0), eaten.toSet()))).next(day, LocalTime.of(hour, 0))?.id
        assertEquals("a", next(6))
        assertEquals("a", next(13))
        assertEquals("b", next(14), "a missed breakfast does not stay in the way")
        assertEquals("a", next(21, "b"))
        assertNull(next(21, "a", "b"))
    }

    @Test fun `foods are cut without changing the text`() {
        val text = "Toy dish: one (x + y أو z) + two أو three + four"
        val foods = Foods.of(text)
        assertEquals(Foods("Toy dish", listOf(listOf("one (x + y أو z)"), listOf("two", "three"), listOf("four"))), foods)
        assertEquals(text, "${foods.dish}: " + foods.items.joinToString(" + ") { it.joinToString(Foods.OR) })
        assertEquals(Foods(null, listOf(listOf("plain"))), Foods.of("plain"))
    }
}
