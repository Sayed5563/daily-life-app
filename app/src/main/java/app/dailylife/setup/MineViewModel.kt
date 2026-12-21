package app.dailylife.setup

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** "Make it mine" from Me: the three questions and the plan, without the rest of setup. */
class MineViewModel(val maker: PlanMaker, private val reschedule: suspend () -> Unit) : ViewModel() {
    /** 0 goals, 1 week, 2 how hard, 3 the plan. */
    var step by mutableIntStateOf(0); private set
    private var saving by mutableStateOf(false)

    init {
        viewModelScope.launch { maker.load() }
    }

    fun next() {
        if (step < MINE_STEPS - 1) step++
    }

    fun back() {
        if (step > 0) step--
    }

    fun start(onDone: () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            if (maker.save(start = true)) {
                try {
                    reschedule()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The app re-plans alarms at every start.
                    Log.e("MineViewModel", "Scheduling alarms failed", e)
                }
                onDone()
            }
            saving = false
        }
    }
}

const val MINE_STEPS = 4
