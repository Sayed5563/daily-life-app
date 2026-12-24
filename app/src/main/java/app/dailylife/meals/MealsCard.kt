package app.dailylife.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.meals.Words
import app.dailylife.core.settings.Lang
import app.dailylife.today.Clock24
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherCoffee
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import java.time.LocalDateTime

@Composable
internal fun Words.shown(): String = of(if (LocalConfiguration.current.locales[0].language == "ar") Lang.AR else Lang.EN)

/** On the Today page: how many meals are eaten, and the next one with its choice. */
@Composable
fun MealsCard(vm: MealsViewModel, now: LocalDateTime, onOpen: () -> Unit) {
    val book = vm.book.collectAsState().value ?: return
    val date = now.toLocalDate()
    val messages = LocalMessages.current
    AppCard(Modifier.fillMaxWidth().testTag("meals_card")) {
        val plan = book.planFor(date)?.plan
        Row(
            Modifier.tap(onOpen, role = Role.Button).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag("meals_open"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconCircle(FeatherCoffee, Area.GROW, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.meals_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    if (plan == null) stringResource(R.string.meals_add_plan) else stringResource(R.string.meals_count, book.eaten(date), plan.meals.size),
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("meals_count"),
                )
            }
            Icon(FeatherChevronRight, null, tint = InkMuted)
        }
        if (plan == null) return@AppCard
        val next = book.next(date, now.toLocalTime())
        if (next == null) {
            Text(
                stringResource(R.string.meals_all_eaten), style = MaterialTheme.typography.bodyLarge, color = Area.GROW.strong,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).testTag("meals_all_eaten"),
            )
            return@AppCard
        }
        val choice = book.day(date)?.chosen?.get(next.id)
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(next.name.shown(), next.time.format(Clock24), choice?.let { stringResource(R.string.meals_option, it + 1) }).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.testTag("meals_next"),
                )
                choice?.let(next.options::getOrNull)?.let {
                    Text(
                        it, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = InkSecondary,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().testTag("meals_next_food"),
                    )
                }
            }
            if (choice == null) {
                SecondaryPill(stringResource(R.string.meals_choose), Area.GROW, onOpen, Modifier.testTag("meals_choose"))
            } else {
                val done = stringResource(R.string.meals_eaten_message, next.name.shown())
                val undo = stringResource(R.string.msg_undo)
                SecondaryPill(
                    stringResource(R.string.meals_eaten), Area.GROW,
                    {
                        vm.toggleEaten(date, next.id)
                        // The card moves on to the next meal, so a tap by mistake is taken back from here.
                        messages.show(done, undo, "meal") { vm.notEaten(date, next.id) }
                    },
                    Modifier.testTag("meals_eat"), haptic = true,
                )
            }
        }
    }
}
