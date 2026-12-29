@file:OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)

package app.dailylife

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi

// Every page test begins with one of these, not with Compose's own: see MainTestDispatcher.

/**
 * Compose looks in here for the dispatcher to use, puts its own part around it, and adds that part to this context. Its part has
 * a key of its own, so it would not take the place of a plain dispatcher: the pages would have both, and what they send to the
 * background would stay on the main thread. So the dispatcher can be found in here, but is gone as soon as something is added.
 */
fun onMain(): CoroutineContext = object : CoroutineContext {
    private val dispatcher = MainTestDispatcher()
    override fun <E : CoroutineContext.Element> get(key: CoroutineContext.Key<E>): E? = dispatcher[key]
    override fun <R> fold(initial: R, operation: (R, CoroutineContext.Element) -> R): R = initial
    override fun minusKey(key: CoroutineContext.Key<*>): CoroutineContext = EmptyCoroutineContext
}

fun pageRule(): ComposeContentTestRule = createComposeRule(onMain())

/** For a test that opens the pages itself. */
fun emptyRule(): ComposeTestRule = createEmptyComposeRule(onMain())

inline fun <reified A : ComponentActivity> activityRule(): AndroidComposeTestRule<ActivityScenarioRule<A>, A> = createAndroidComposeRule<A>(onMain())
