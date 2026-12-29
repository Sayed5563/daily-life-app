package app.dailylife

import android.os.Looper
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pages in the tests must work on the same thread as on a phone, or a change is lost now and then: see MainTestDispatcher. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageRulesTest {
    @get:Rule val rule = pageRule()

    private fun main() = Looper.myLooper() == Looper.getMainLooper()

    @Test fun aPageTakesWhatComesFromAnotherThreadOnTheMainOne() {
        val flow = MutableStateFlow(0)
        val seen = mutableListOf<Pair<Int, Boolean>>()
        lateinit var page: CoroutineScope
        rule.setContent { page = rememberCoroutineScope() }
        rule.runOnIdle { page.launch { flow.collect { synchronized(seen) { seen += it to main() } } } }
        for (i in 1..3) {
            thread { flow.value = i }.join()
            rule.eventually { synchronized(seen) { seen.last().first == i } }
        }
        assertEquals(listOf(0 to true, 1 to true, 2 to true, 3 to true), seen)
    }

    @Test fun whatAPageSendsToTheBackgroundLeavesTheMainThreadAndComesBack() {
        val where = mutableListOf<Boolean>()
        lateinit var page: CoroutineScope
        rule.setContent { page = rememberCoroutineScope() }
        rule.runOnIdle { page.launch { where += main(); where += withContext(Dispatchers.Default) { main() }; where += main() } }
        rule.eventually { where.size == 3 }
        assertEquals(listOf(true, false, true), where)
    }
}
