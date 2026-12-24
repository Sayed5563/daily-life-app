package app.dailylife.meals

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.meals.MealBook
import app.dailylife.data.SettingsStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a file stands. */
sealed interface MealsFile {
    data object Busy : MealsFile
    data object Saved : MealsFile
    data object Failed : MealsFile
    data class Added(val what: MealsAdded) : MealsFile
}

class MealsViewModel(private val repo: MealRepository, settings: SettingsStore, private val clock: Clock) : ViewModel() {
    private val instant = MutableStateFlow(clock.instant())

    /** Null until it is read. */
    val book: StateFlow<MealBook?> = repo.book.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The same day as on the Today page: it follows the prayer city. */
    val today: StateFlow<LocalDate?> = combine(instant, settings.settings) { at, s -> at.atZone(s.place?.zone ?: clock.zone).toLocalDate() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The day being looked at; null means today, also after midnight. */
    val picked = MutableStateFlow<LocalDate?>(null)

    private val _file = MutableStateFlow<MealsFile?>(null)
    val file: StateFlow<MealsFile?> = _file

    fun tick() { instant.value = clock.instant() }

    fun choose(date: LocalDate, meal: String, option: Int) = viewModelScope.launch { repo.change(date) { it.choose(meal, option) } }

    fun toggleEaten(date: LocalDate, meal: String) = viewModelScope.launch { repo.change(date) { it.toggleEaten(meal) } }

    fun toggleAdvice(date: LocalDate, index: Int) = viewModelScope.launch { repo.change(date) { it.toggleAdvice(index) } }

    /** Undo of an "eaten" tick; does nothing when it was already taken back. */
    suspend fun notEaten(date: LocalDate, meal: String) = repo.change(date) { it.copy(eaten = it.eaten - meal) }

    fun add(files: ContentResolver, uri: Uri) = work {
        val text = files.openInputStream(uri)!!.use { it.textUpTo(MAX_FILE) }
        MealsFile.Added(if (text == null) MealsAdded.Wrong else repo.add(text, today.first { it != null }!!))
    }

    /** Saved only once it can be read back the same. */
    fun save(files: ContentResolver, uri: Uri) = work {
        val text = repo.save()
        files.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        check(files.openInputStream(uri)!!.use { it.textUpTo(MAX_FILE) } == text)
        MealsFile.Saved
    }

    private fun work(job: suspend () -> MealsFile) {
        if (_file.value == MealsFile.Busy) return
        _file.value = MealsFile.Busy
        viewModelScope.launch { _file.value = withContext(Dispatchers.IO) { runCatching { job() }.getOrDefault(MealsFile.Failed) } }
    }

    private fun InputStream.textUpTo(max: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray().decodeToString()
            out.write(buffer, 0, n)
            if (out.size() > max) return null
        }
    }

    private companion object { const val MAX_FILE = 20 * 1024 * 1024 }
}
