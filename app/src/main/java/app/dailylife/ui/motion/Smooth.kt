package app.dailylife.ui.motion

import android.content.Context
import java.util.Locale

/** How a page moved: while it opened, or after that. [worstMs]: the longest a picture took. */
data class PageSpeed(val page: String, val opening: Boolean, val frames: Int, val slow: Int, val worstMs: Int) {
    val slowPercent: Int get() = if (frames == 0) 0 else Math.round(slow * 100f / frames)

    /** Fewer say nothing yet. */
    val enough: Boolean get() = frames >= 60
}

/**
 * Counts the pictures of every page, and how many came late. Frames arrive on a thread of their own, so everything is under one lock.
 * It knows the names of pages, never what is on them.
 */
class SmoothLog {
    private class Count(var frames: Int = 0, var slow: Int = 0, var worst: Long = 0)

    private val counts = LinkedHashMap<Pair<String, Boolean>, Count>()
    private var page: String? = null
    private var openedAt = 0L

    @Synchronized fun page(name: String?, nanos: Long) {
        if (name == page) return
        page = name
        openedAt = nanos
    }

    @Synchronized fun frame(start: Long, duration: Long, slow: Boolean) {
        // A frame that began before the page was asked for still belongs to the one before; it is left out.
        val at = page ?: return
        if (start < openedAt) return
        val c = counts.getOrPut(at to (start - openedAt < OPENING_NANOS)) { Count() }
        c.frames++
        if (slow) c.slow++
        c.worst = maxOf(c.worst, duration)
    }

    @Synchronized fun all(): List<PageSpeed> = counts.map { (k, c) -> PageSpeed(k.first, k.second, c.frames, c.slow, (c.worst / 1_000_000).toInt()) }

    @Synchronized fun clear() = counts.clear()

    fun text(): String = all().joinToString("\n") { "${it.page}|${it.opening}|${it.frames}|${it.slow}|${it.worstMs}" }

    /** Adds what [text] kept. A line that cannot be read is left out. */
    @Synchronized fun add(text: String) = text.lines().forEach { line ->
        val p = line.split('|')
        if (p.size != 5) return@forEach
        val (frames, slow, worst) = p.drop(2).map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return@forEach }
        val c = counts.getOrPut(p[0] to (p[1] == "true")) { Count() }
        c.frames += frames
        c.slow += slow
        c.worst = maxOf(c.worst, worst * 1_000_000L)
    }

    companion object {
        /** A page that opens moves about this long. */
        const val OPENING_NANOS = 500_000_000L
    }
}

/** The one of the app, kept in a small file on the phone and nowhere else. */
object Smooth {
    val log = SmoothLog()
    private var read = false
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("smooth", Context.MODE_PRIVATE)

    fun open(context: Context) {
        if (read) return
        read = true
        runCatching { prefs(context).getString("pages", null)?.let(log::add) }
    }

    fun keep(context: Context) { if (read) prefs(context).edit().putString("pages", log.text()).apply() }

    fun clear(context: Context) {
        log.clear()
        keep(context)
    }

    /** What is sent when the user asks for it: numbers and the names of pages. */
    fun report(phone: String): String = (listOf(phone) + log.all().sortedByDescending { it.slowPercent }.map {
        "%s%s: %d%% slow of %d, longest %d ms".format(Locale.ROOT, it.page, if (it.opening) " (opening)" else "", it.slowPercent, it.frames, it.worstMs)
    }).joinToString("\n")
}
