package app.dailylife.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

private class Kept<T>(flow: Flow<T>) : ViewModel() {
    val state = flow.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** What the database says, null until it is read. The page only looks: the reading belongs to its view model, so closing the page never waits for it. */
@Composable
internal fun <T : Any> keptState(key: String, flow: () -> Flow<T>): State<T?> =
    viewModel<Kept<T>>(key = key, factory = viewModelFactory { initializer { Kept(flow()) } }).state.collectAsState()
