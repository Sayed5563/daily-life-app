package app.dailylife.ui.nav

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavHostController

/**
 * Back between the pages. The library's own way closes the page a moment later than the press. When a tap closed that page in
 * between, it looked for a page that was gone and the app crashed. So a press closes the page at once here. Only a swipe that
 * pulls the page along still goes to the library ([forPages]), and until it ends nothing else can close that page.
 */
@SuppressLint("VisibleForTests") // The only way to hand a swipe on.
internal class SafeBack(private val nav: NavHostController, activity: LifecycleOwner) : OnBackPressedCallback(false), NavController.OnDestinationChangedListener {
    private val inner = OnBackPressedDispatcher()
    private var pulled: String? = null

    val forPages: OnBackPressedDispatcherOwner = object : OnBackPressedDispatcherOwner, LifecycleOwner by activity { override val onBackPressedDispatcher = inner }

    /** The page on top is being pulled away by a finger. */
    val pulling: Boolean get() = pulled != null && pulled == nav.currentBackStackEntry?.id

    override fun onDestinationChanged(controller: NavController, destination: NavDestination, arguments: Bundle?) {
        isEnabled = nav.previousBackStackEntry != null
    }

    override fun handleOnBackStarted(backEvent: BackEventCompat) {
        val top = nav.currentBackStackEntry ?: return
        // While pages still move, the library may not know the top one yet: then the swipe only counts at its end.
        if (top.lifecycle.currentState != Lifecycle.State.RESUMED || !inner.hasEnabledCallbacks()) return
        pulled = top.id
        inner.dispatchOnBackStarted(backEvent)
    }

    override fun handleOnBackProgressed(backEvent: BackEventCompat) { if (pulling) inner.dispatchOnBackProgressed(backEvent) }

    override fun handleOnBackCancelled() {
        if (pulling) inner.dispatchOnBackCancelled()
        pulled = null
    }

    override fun handleOnBackPressed() { if (pulling) inner.onBackPressed() else nav.popBackStack() }
}

/** Call it before the pages are drawn: a page's own back then comes first. */
@Composable
internal fun rememberSafeBack(nav: NavHostController): SafeBack {
    val owner = checkNotNull(LocalOnBackPressedDispatcherOwner.current)
    val back = remember(nav, owner) { SafeBack(nav, owner) }
    DisposableEffect(back) {
        // Without a lifecycle: with one it would be added again, on top of the pages, each time the app comes back.
        owner.onBackPressedDispatcher.addCallback(back)
        nav.addOnDestinationChangedListener(back)
        onDispose { back.remove(); nav.removeOnDestinationChangedListener(back) }
    }
    return back
}
