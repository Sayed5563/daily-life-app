package app.dailylife.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.lock.NightLock
import app.dailylife.core.stats.ReadingEntry
import app.dailylife.data.Book
import app.dailylife.data.LibraryRepository
import app.dailylife.data.LogRepository
import app.dailylife.data.SettingsStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the screen shows: [loaded] is false until the library has answered; [book] is null when none is set. */
data class ReadingUi(
    val loaded: Boolean = false,
    val book: Book? = null,
    val page: Int = 0,
    val startPage: Int = 0,
)

/** Counts time from the injected clock; it only runs between [resume] and [pause]. */
internal class ReadingTimer(private val clock: Clock) {
    private var banked: Duration = Duration.ZERO
    private var runningSince: Instant? = null

    fun resume() {
        if (runningSince == null) runningSince = clock.instant()
    }

    fun pause() {
        runningSince?.let { banked += Duration.between(it, clock.instant()).coerceAtLeast(Duration.ZERO) }
        runningSince = null
    }

    fun elapsed(): Duration =
        banked + (runningSince?.let { Duration.between(it, clock.instant()).coerceAtLeast(Duration.ZERO) } ?: Duration.ZERO)

    /** Whole minutes read so far, rounded down. */
    fun minutes(): Int = elapsed().toMinutes().toInt().coerceAtLeast(0)
}

class ReadingViewModel(
    private val library: LibraryRepository,
    private val logs: LogRepository,
    private val settings: SettingsStore,
    private val clock: Clock,
) : ViewModel() {
    private val timer = ReadingTimer(clock)
    private val _ui = MutableStateFlow(ReadingUi())
    val ui: StateFlow<ReadingUi> = _ui
    private var saving = false

    init {
        viewModelScope.launch {
            library.currentBook.collect { book ->
                _ui.value = when {
                    book == null -> ReadingUi(loaded = true)
                    // The same book keeps the page being typed; a different book starts over from its own page.
                    _ui.value.book?.id == book.id -> _ui.value.copy(loaded = true, book = book)
                    else -> ReadingUi(true, book, book.currentPage, book.currentPage)
                }
            }
        }
    }

    /** The screen is visible: time counts. */
    fun resume() = timer.resume()

    /** The screen is hidden: time does not count. */
    fun pause() = timer.pause()

    fun elapsed(): Duration = timer.elapsed()

    fun setPage(page: Int) {
        _ui.value = _ui.value.let { u ->
            val top = u.book?.totalPages ?: Int.MAX_VALUE
            if (u.book == null) u else u.copy(page = page.coerceIn(0, top))
        }
    }

    fun step(delta: Int) = setPage(_ui.value.page + delta)

    /** Adds a book and makes it the one being read. */
    fun addBook(title: String, totalPages: Int, currentPage: Int) {
        viewModelScope.launch {
            val book = Book(UUID.randomUUID().toString(), title.trim(), totalPages, currentPage)
            library.saveBook(book)
            library.setCurrent(book.id)
        }
    }

    /**
     * Moves the book to the page reached and logs pages and minutes read; nothing is logged when both are 0.
     * The entry is dated by the night it belongs to, so reading after midnight counts for that night.
     */
    suspend fun save() {
        val u = _ui.value
        val book = u.book ?: return
        if (saving) return
        saving = true
        timer.pause()
        val pages = (u.page - u.startPage).coerceAtLeast(0)
        val minutes = timer.minutes()
        if (u.page != book.currentPage) library.saveBook(book.copy(currentPage = u.page))
        if (pages > 0 || minutes > 0) {
            val lock = settings.settings.first().lock
            val date = NightLock.nightKey(ZonedDateTime.now(clock).toLocalDateTime(), lock)
            logs.addReading(ReadingEntry(date, book.id, pages, minutes))
        }
    }
}
