package app.dailylife.lock

import app.dailylife.ui.motion.appearIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.data.Book
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.SlateMuted

internal val NightText = Color(0xFF9AA6BD)
internal val NightLink = Color(0xFF6B7690)
private val BookCaption = Color(0xFFFBEDE4)

/** "App locked" at night (Subframe page 3a): the book is offered first, unlocking is a quiet link. */
@Composable
fun BlockScreen(
    appLabel: String,
    book: Book?,
    unlocksLeft: Int,
    wakeText: String,
    onReadInstead: () -> Unit,
    onUnlock: () -> Unit,
) {
    Column(Modifier.appearIn(0, rise = false).fillMaxSize().background(Night).systemBarsPadding().testTag("lock_block")) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(FeatherMoon, null, tint = Sand, modifier = Modifier.size(36.dp))
            Text(
                stringResource(R.string.lock_block_title, appLabel, wakeText),
                style = MaterialTheme.typography.headlineMedium, color = Color.White, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.lock_block_subtitle),
                style = MaterialTheme.typography.bodyLarge, color = NightText, textAlign = TextAlign.Center,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            if (book != null) {
                Column(
                    Modifier.width(120.dp).height(176.dp).shadow(8.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp)).background(Dusk).padding(horizontal = 12.dp, vertical = 16.dp)
                        .testTag("lock_book"),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                book.totalPages?.let {
                    Text(
                        stringResource(R.string.lock_book_progress, book.currentPage, it),
                        style = MaterialTheme.typography.labelLarge, color = SlateMuted, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ReadInsteadButton(stringResource(R.string.lock_read_instead), onReadInstead, "lock_read")
            if (unlocksLeft > 0) {
                Text(
                    stringResource(R.string.lock_still_want),
                    style = MaterialTheme.typography.labelLarge, color = NightLink,
                    modifier = Modifier.tap(onUnlock, focusShape = CircleShape).clip(CircleShape).padding(12.dp).testTag("lock_unlock"),
                )
            } else {
                Text(
                    stringResource(R.string.lock_locked_until, wakeText),
                    style = MaterialTheme.typography.labelLarge, color = NightLink,
                    modifier = Modifier.padding(12.dp).testTag("lock_locked_until"),
                )
            }
        }
    }
}

@Composable
internal fun ReadInsteadButton(text: String, onClick: () -> Unit, tag: String) {
    Row(
        Modifier.tap(onClick, focusShape = CircleShape).fillMaxWidth().clip(CircleShape).background(Sand)
            .padding(vertical = 16.dp).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FeatherBookOpen, null, tint = Night, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = Night)
    }
}

/** "n unlocks left tonight" label shared by the unlock screen. */
@Composable
internal fun unlocksLeftText(n: Int): String = pluralStringResource(R.plurals.lock_unlocks_left, n, n)
