package app.dailylife.learn

import androidx.lifecycle.SavedStateHandle
import app.dailylife.core.learn.LearnRules
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuizViewModelTest {
    private lateinit var fx: LearnFixture
    private val lesson = QuizMode.Lesson("path-a", "lesson-1")

    @Before
    fun setUp() {
        fx = LearnFixture()
    }

    @After
    fun tearDown() = fx.close()

    private fun vm(mode: QuizMode = lesson, saved: SavedStateHandle = SavedStateHandle()) =
        fx.using(QuizViewModel(mode, fx.learn, fx.library, fx.clock, saved))

    /** Display index of the right option / of a wrong one for the current question. */
    private fun QuizUi.right() = order.indexOf(question.correct)
    private fun QuizUi.wrong() = order.indexOf(order.first { it != question.correct })

    private fun QuizViewModel.state(): QuizUi = ui.value!!

    @Test
    fun pickLocks() {
        val vm = vm()
        val first = vm.state()
        vm.pick(first.wrong())
        vm.pick(first.right())
        val after = vm.state()
        assertEquals(first.wrong(), after.picked)
        assertEquals(listOf(false), after.results)
    }

    @Test
    fun scoreCountsRightAnswers() {
        val vm = vm()
        // Right, wrong, right — the right one is found through the shuffled order, never by display position.
        vm.pick(vm.state().right()); vm.next()
        vm.pick(vm.state().wrong()); vm.next()
        vm.pick(vm.state().right()); vm.next()
        fx.await("finished") { vm.ui.value?.finished == true }
        val end = vm.state()
        assertEquals(2, end.score)
        assertEquals(listOf(true, false, true), end.results)
        fx.await("saved") { runBlocking { fx.repo.progress.first() }.isNotEmpty() }
        assertEquals(2, runBlocking { fx.repo.progress.first() }.getValue("path-a").getValue("lesson-1").bestScore)
        assertEquals(listOf("q1-2"), runBlocking { fx.repo.reviews.first() }.map { it.questionId })
    }

    @Test
    fun optionOrderComesFromTheRules() {
        val vm = vm()
        val s = vm.state()
        val date = LocalDate.of(2026, 12, 22)
        assertEquals(LearnRules.optionOrder("lesson-1", s.question.id, date, s.question.options.size), s.order)
    }

    @Test
    fun seeResultDoubleTapSavesOnce() {
        val vm = vm()
        repeat(3) { vm.pick(vm.state().right()); if (it < 2) vm.next() }
        vm.next()
        fx.await("saved") { runBlocking { fx.repo.progress.first() }.isNotEmpty() }
        val firstDay = runBlocking { fx.repo.progress.first() }.getValue("path-a").getValue("lesson-1").lastDone
        // A second tap that reached finishLesson would stamp the later day.
        fx.clock.now = Instant.parse("2026-12-23T10:00:00Z")
        vm.next()
        fx.await("idle") { true }
        Thread.sleep(100)
        fx.await("idle") { true }
        val p = runBlocking { fx.repo.progress.first() }.getValue("path-a").getValue("lesson-1")
        assertEquals(firstDay, p.lastDone)
        assertEquals(3, p.bestScore)
    }

    @Test
    fun closingBeforeResultSavesNothing() {
        val vm = vm()
        repeat(3) { vm.pick(vm.state().right()); if (it < 2) vm.next() }
        // Answered the last question but never pressed "See result".
        Thread.sleep(100)
        fx.await("idle") { true }
        assertTrue(runBlocking { fx.repo.progress.first() }.isEmpty())
        assertTrue(runBlocking { fx.repo.reviews.first() }.isEmpty())
        assertFalse(vm.state().finished)
    }

    @Test
    fun rotationKeepsQuizState() {
        val saved = SavedStateHandle()
        val a = vm(saved = saved)
        a.pick(a.state().right()); a.next()
        a.pick(a.state().wrong())
        val before = a.state()
        // The clock moves past the programme day: the order must still come from the day the quiz started.
        fx.clock.now = Instant.parse("2026-12-24T10:00:00Z")
        val b = vm(saved = saved)
        val after = b.state()
        assertEquals(before.index, after.index)
        assertEquals(before.order, after.order)
        assertEquals(before.picked, after.picked)
        assertEquals(before.results, after.results)
        assertEquals(1, after.index)
        assertNotNull(after.picked)
        // Still locked after the rotation.
        b.pick(after.right())
        assertEquals(before.picked, b.state().picked)
        fx.await("idle") { true }
        assertTrue(runBlocking { fx.repo.progress.first() }.isEmpty())
    }

    @Test
    fun finishedStateSurvivesRotationWithoutSavingAgain() {
        val saved = SavedStateHandle()
        val a = vm(saved = saved)
        repeat(3) { a.pick(a.state().right()); a.next() }
        fx.await("saved") { runBlocking { fx.repo.progress.first() }.isNotEmpty() }
        val b = vm(saved = saved)
        assertTrue(b.state().finished)
        assertEquals(3, b.state().score)
        fx.clock.now = Instant.parse("2026-12-23T10:00:00Z")
        b.next()
        Thread.sleep(100)
        fx.await("idle") { true }
        assertEquals(LocalDate.of(2026, 12, 22), runBlocking { fx.repo.progress.first() }.getValue("path-a").getValue("lesson-1").lastDone)
    }

    @Test
    fun unknownLessonGivesNoState() {
        assertNull(vm(QuizMode.Lesson("path-a", "nope")).ui.value)
        assertNull(vm(QuizMode.Lesson("gone", "lesson-1")).ui.value)
    }

    @Test
    fun reviewSavesEachAnswer() {
        val d21 = LocalDate.of(2026, 12, 21)
        runBlocking { fx.repo.finishLesson(fx.path, "lesson-1", 1, listOf("q1-1", "q1-2"), d21) }
        fx.await("reviews due") { fx.learn.ui.value?.dueReviews?.size == 2 }
        val vm = vm(QuizMode.Review)
        val s = vm.state()
        assertEquals(2, s.total)
        // First (q1-1): right → moves to step 2. Second (q1-2): wrong → starts over at step 1.
        assertEquals("q1-1", s.question.id)
        vm.pick(s.right())
        fx.await("first saved") { runBlocking { fx.repo.reviews.first() }.first { it.questionId == "q1-1" }.step == 2 }
        vm.next()
        assertEquals("q1-2", vm.state().question.id)
        vm.pick(vm.state().wrong())
        fx.await("second saved") { runBlocking { fx.repo.reviews.first() }.first { it.questionId == "q1-2" }.due == LocalDate.of(2026, 12, 23) }
        assertEquals(1, runBlocking { fx.repo.reviews.first() }.first { it.questionId == "q1-2" }.step)
        vm.next()
        val end = vm.state()
        assertTrue(end.finished)
        assertEquals(1, end.score)
        assertEquals(2, end.total)
        // A review never writes lesson progress.
        assertEquals(1, runBlocking { fx.repo.progress.first() }.getValue("path-a").size)
    }

    @Test
    fun reviewKeepsItsQuestionsWhenAnsweredOnesLeaveTheDueList() {
        val d21 = LocalDate.of(2026, 12, 21)
        runBlocking { fx.repo.finishLesson(fx.path, "lesson-1", 1, listOf("q1-1", "q1-2"), d21) }
        fx.await("reviews due") { fx.learn.ui.value?.dueReviews?.size == 2 }
        val saved = SavedStateHandle()
        val a = vm(QuizMode.Review, saved)
        a.pick(a.state().right())
        fx.await("saved") { runBlocking { fx.repo.reviews.first() }.first { it.questionId == "q1-1" }.step == 2 }
        a.next()
        fx.await("due list shrank") { fx.learn.ui.value?.dueReviews?.size == 1 }
        val b = vm(QuizMode.Review, saved)
        assertEquals(2, b.state().total)
        assertEquals(1, b.state().index)
        assertEquals("q1-2", b.state().question.id)
    }

    @Test
    fun doneAfterCountsThisLessonBeforeTheSaveLands() {
        fx.await("home") { fx.learn.ui.value != null }
        val saved = SavedStateHandle()
        val a = vm(saved = saved)
        assertEquals(1, a.doneAfter)
        repeat(3) { a.pick(a.state().right()); a.next() }
        fx.await("saved") { runBlocking { fx.repo.progress.first() }.isNotEmpty() }
        fx.await("home updated") { fx.learn.ui.value?.started?.singleOrNull()?.done == 1 }
        // A rotation after the save keeps the same answer instead of adding this lesson twice.
        assertEquals(1, vm(saved = saved).doneAfter)
    }

    @Test
    fun doneAfterOfALessonAlreadyDoneDoesNotGrow() {
        runBlocking { fx.repo.finishLesson(fx.path, "lesson-1", 3, emptyList(), LocalDate.of(2026, 12, 21)) }
        fx.await("one done") { fx.learn.ui.value?.started?.singleOrNull()?.done == 1 }
        assertEquals(1, vm().doneAfter)
    }
}
