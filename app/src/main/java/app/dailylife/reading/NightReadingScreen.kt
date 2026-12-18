package app.dailylife.reading

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.data.Book
import app.dailylife.lock.NightLink
import app.dailylife.lock.NightText
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.SlateRail
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tests turn the clock tick off; a free-running timer never lets Compose go idle. */
internal object ReadingTicker {
    var auto = true
    const val TICK_MS = 1000L
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Night reading (Subframe page 3d). [onClose] leaves without saving; saving ends the whole task. */
@Composable
fun NightReadingScreen(vm: ReadingViewModel, clock: Clock, onClose: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    var showSheet by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(0L) }

    // The timer counts only while this screen is on show.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.resume()
                Lifecycle.Event.ON_STOP -> vm.pause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            vm.pause()
        }
    }
    if (ReadingTicker.auto) LaunchedEffect(Unit) {
        while (true) {
            delay(ReadingTicker.TICK_MS)
            tick++
        }
    }
    // Reading `tick` makes these follow the clock.
    @Suppress("UNUSED_EXPRESSION") tick
    val elapsed = vm.elapsed()
    val clockText = ZonedDateTime.now(clock).format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))

    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding().testTag("reading_screen")) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                FeatherX, stringResource(R.string.reading_close), tint = SlateMuted,
                modifier = Modifier.tap(onClose, focusShape = CircleShape).size(28.dp).clip(CircleShape).padding(2.dp).testTag("reading_close"),
            )
            Text(
                stringResource(R.string.reading_header, clockText),
                style = MaterialTheme.typography.labelLarge, color = NightText,
            )
        }
        if (!ui.loaded) {
            Box(Modifier.weight(1f))
        } else if (ui.book == null) {
            EmptyState(Modifier.weight(1f)) { showSheet = true }
        } else {
            ReadingBody(
                book = ui.book!!, page = ui.page, elapsed = elapsed,
                onStep = vm::step, onPage = vm::setPage,
                onChangeBook = { showSheet = true },
                onSave = {
                    scope.launch {
                        vm.save()
                        activity?.finishAffinity()
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (showSheet) {
        BookSheet(
            onSave = { vm.addBook(it.title, it.totalPages, it.currentPage) },
            onDismiss = { showSheet = false },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onAdd: () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.tap(onAdd, focusShape = CircleShape).fillMaxWidth().clip(CircleShape).background(Sand)
                .padding(vertical = 16.dp).testTag("reading_add_book"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.reading_add_book), style = MaterialTheme.typography.titleMedium, color = Night)
        }
    }
}

@Composable
private fun ReadingBody(
    book: Book,
    page: Int,
    elapsed: Duration,
    onStep: (Int) -> Unit,
    onPage: (Int) -> Unit,
    onChangeBook: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier,
) {
    val total = book.totalPages
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.width(134.dp).height(196.dp).shadow(8.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp)).background(Dusk).padding(horizontal = 12.dp, vertical = 16.dp)
                    .testTag("reading_book"),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (total != null) stringResource(R.string.reading_progress, page, total)
                    else stringResource(R.string.reading_progress_open, page),
                    style = MaterialTheme.typography.titleLarge, color = Color.White,
                    modifier = Modifier.testTag("reading_progress"),
                )
                if (total != null && total > 0) {
                    Box(Modifier.width(224.dp).height(6.dp).clip(CircleShape).background(Slate)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(page.toFloat() / total).background(Sand))
                    }
                }
            }
            Text(
                stringResource(R.string.reading_change_book),
                style = MaterialTheme.typography.labelLarge, color = NightLink,
                modifier = Modifier.tap(onChangeBook, focusShape = CircleShape).clip(CircleShape).padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("reading_change_book"),
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Text(
                formatElapsed(elapsed),
                style = MaterialTheme.typography.displayMedium, color = Color.White,
                modifier = Modifier.testTag("reading_timer"),
            )
            Text(stringResource(R.string.reading_timer_caption), style = MaterialTheme.typography.bodyMedium, color = NightText)
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.reading_where), style = MaterialTheme.typography.labelLarge, color = SlateMuted)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Slate).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepButton(stringResource(R.string.reading_prev), "reading_minus", { onStep(-1) }) {
                    Text("−", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                PageField(page, total ?: Int.MAX_VALUE, onPage)
                StepButton(stringResource(R.string.reading_next), "reading_plus", { onStep(1) }) {
                    Icon(FeatherPlus, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Box(
                Modifier.tap(onSave, haptic = true, focusShape = CircleShape).fillMaxWidth().clip(CircleShape).background(Sand)
                    .padding(vertical = 16.dp).testTag("reading_save"),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.reading_save), style = MaterialTheme.typography.titleMedium, color = Night)
            }
        }
    }
}

@Composable
private fun StepButton(description: String, tag: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.tap(onClick, focusShape = CircleShape).size(44.dp).clip(CircleShape).background(SlateRail)
            .semantics { contentDescription = description }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** "Page 124" where the number can be typed over: a non-number is ignored, a number past either end is clamped. */
@Composable
private fun PageField(page: Int, maxPage: Int, onPage: (Int) -> Unit) {
    var text by remember(page) { mutableStateOf(page.toString()) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.reading_page_label), style = MaterialTheme.typography.titleLarge, color = Color.White)
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                when {
                    typed.isEmpty() -> text = typed
                    typed.all { it.isDigit() } -> {
                        // Too long to be a number: treat as past the end.
                        val clamped = (typed.toIntOrNull() ?: Int.MAX_VALUE).coerceIn(0, maxPage)
                        onPage(clamped)
                        text = clamped.toString()
                    }
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.White, textAlign = TextAlign.Start),
            cursorBrush = SolidColor(Sand),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(64.dp).testTag("reading_page_input"),
        )
    }
}

internal fun formatElapsed(d: Duration): String {
    val total = d.seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}
