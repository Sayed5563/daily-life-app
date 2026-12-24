package app.dailylife.core.wake

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WakeExtrasTest {
    @Test fun everyMathsAnswerIsRightAndCanBeTyped() {
        val r = Random(1)
        for (level in WakeLevel.entries) repeat(500) {
            val t = WakeTask.next(WakeTaskKind.MATHS, level, r) as WakeTask.Maths
            val p = t.question.split(' ')
            var sum = p[0].toInt()
            for (i in 1 until p.size step 2) {
                val n = p[i + 1].toInt()
                sum = when (p[i]) { "+" -> sum + n; "−" -> sum - n; else -> sum * n }
            }
            assertEquals(sum, t.answer)
            assertTrue(t.answer in 1..999)
        }
    }

    @Test fun codesAndOrdersGrowWithTheLevel() {
        for ((i, level) in WakeLevel.entries.withIndex()) {
            assertEquals(4 + i, (WakeTask.next(WakeTaskKind.CODE, level) as WakeTask.Code).code.length)
            val o = WakeTask.next(WakeTaskKind.ORDER, level) as WakeTask.Order
            assertEquals((1..4 + i).toSet(), o.target.toSet())
            assertEquals(o.target.toSet(), o.layout.toSet())
        }
        assertNull(WakeTask.next(WakeTaskKind.NONE, WakeLevel.EASY))
    }

    @Test fun numbersOutOfRangeAreMended() {
        val e = WakeExtras(volume = 0, fadeSeconds = 7, preMinutes = 500, rounds = 0).sane()
        assertEquals(WakeExtras(volume = 20, fadeSeconds = 0, preMinutes = 30, rounds = 1), e)
        assertEquals(WakeExtras(), WakeExtras().sane())
    }

    @Test fun ringingTogetherIsAsLoudAndAsSoonAsAnyOfThem() {
        val slow = WakeExtras(volume = 40, fadeSeconds = 300, vibration = WakeVibration.OFF)
        val loud = WakeExtras(sound = "a", volume = 90, vibration = WakeVibration.STRONG, preMinutes = 5)
        assertEquals(WakeExtras("a", 90, 0, WakeVibration.STRONG), WakeExtras.together(listOf(slow, loud)))
        val short = WakeExtras(task = WakeTaskKind.MATHS, level = WakeLevel.HARD)
        val long = WakeExtras(task = WakeTaskKind.CODE, rounds = 3)
        assertEquals(long, WakeExtras.hardest(listOf(slow, short, long)))
        assertNull(WakeExtras.hardest(listOf(slow, loud)))
    }
}
