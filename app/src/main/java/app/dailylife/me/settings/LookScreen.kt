package app.dailylife.me.settings

import app.dailylife.widget.SmallWidgets
import kotlinx.coroutines.launch
import app.dailylife.ui.theme.thin
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.Paint
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Edges
import app.dailylife.ui.theme.Design
import app.dailylife.ui.theme.BigCard
import app.dailylife.ui.theme.Backdrop
import app.dailylife.ui.theme.Area
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.motion.tap
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.Group
import app.dailylife.ui.components.Choices
import app.dailylife.save.saveDesign
import app.dailylife.save.rememberDesign
import app.dailylife.DailyLifeApp
import app.dailylife.widget.TodayWidget
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.save.Look
import app.dailylife.save.rememberCalm
import app.dailylife.save.saveCalm
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.save.rememberLook
import app.dailylife.save.saveLook

internal val Look.text: Int get() = when (this) {
    Look.PHONE -> R.string.look_phone
    Look.LIGHT -> R.string.look_light
    Look.DARK -> R.string.look_dark
}

private val Paint.text: Int get() = when (this) {
    Paint.ORANGE -> R.string.paint_orange
    Paint.GOLD -> R.string.paint_gold
    Paint.GREEN -> R.string.paint_green
    Paint.TEAL -> R.string.paint_teal
    Paint.BLUE -> R.string.paint_blue
    Paint.PURPLE -> R.string.paint_purple
    Paint.ROSE -> R.string.paint_rose
    Paint.GRAPHITE -> R.string.paint_graphite
}

private val Backdrop.text: Int get() = when (this) {
    Backdrop.TIME -> R.string.back_time
    Backdrop.GLOW -> R.string.back_glow
    Backdrop.PLAIN -> R.string.back_plain
    Backdrop.TINTED -> R.string.back_tinted
    Backdrop.PURE -> R.string.back_pure
}

private val BigCard.text: Int get() = when (this) {
    BigCard.ONE -> R.string.big_one
    BigCard.SHADE -> R.string.big_shade
    BigCard.TWO -> R.string.big_two
}

private val Edges.text: Int get() = when (this) {
    Edges.ROUND -> R.string.edges_round
    Edges.SOFT -> R.string.edges_soft
    Edges.STRAIGHT -> R.string.edges_straight
}

/** Colours and design. Every tap changes the app at once, so the page itself is the preview. */
@Composable
fun LookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val now = rememberLook()
    val d = rememberDesign()
    val scope = rememberCoroutineScope()
    fun set(new: Design) {
        context.saveDesign(new)
        // The widget has the same colour.
        if (new.paint != d.paint) (context.applicationContext as? DailyLifeApp)?.let { app -> scope.launch { TodayWidget.refresh(app, app.container); SmallWidgets.refresh(app, app.container) } }
    }
    SettingsPage(stringResource(R.string.look_title), "look_screen", onBack) {
        Sample()
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Group(stringResource(R.string.look_mode), null) {
                Choices(Look.entries, now, "look", { stringResource(it.text) }) { context.saveLook(it) }
            }
            Group(stringResource(R.string.look_colour), stringResource(d.paint.text)) {
                Paint.entries.chunked(4).forEach { four ->
                    Row(Modifier.fillMaxWidth()) { four.forEach { p -> Swatch(p, p == d.paint, Modifier.weight(1f)) { set(d.copy(paint = p)) } } }
                }
            }
            Group(stringResource(R.string.look_back), null) { Choices(Backdrop.entries, d.backdrop, "backdrop", { stringResource(it.text) }) { set(d.copy(backdrop = it)) } }
            Group(stringResource(R.string.look_big), null) { Choices(BigCard.entries, d.big, "big", { stringResource(it.text) }) { set(d.copy(big = it)) } }
            Group(stringResource(R.string.look_edges), null) { Choices(Edges.entries, d.edges, "edges", { stringResource(it.text) }) { set(d.copy(edges = it)) } }
            if (d != Design()) SecondaryPill(stringResource(R.string.look_reset), Area.PRAYER, { set(Design()) }, Modifier.fillMaxWidth().testTag("look_reset"))
            AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                SwitchRow(stringResource(R.string.look_calm), stringResource(R.string.look_calm_sub), rememberCalm(), "look_calm") { context.saveCalm(it) }
            }
        }
    }
}

/** A big card to see the choice on; it says nothing, so a screen reader passes over it. */
@Composable
private fun Sample() = HeroCard(Area.PRAYER, Modifier.fillMaxWidth().clearAndSetSemantics { }) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.look_sample), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = PrayerPale)
        Text("12:30", style = MaterialTheme.typography.thin(56, 250), color = OnHero)
    }
}

@Composable
private fun Swatch(p: Paint, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(p.text)
    Box(
        modifier.tap(onClick, haptic = true, role = Role.RadioButton, focusShape = CircleShape).semantics { selected = on; contentDescription = name }.padding(vertical = 6.dp).testTag("paint_${p.name}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(p.light), contentAlignment = Alignment.Center) {
            if (on) Icon(FeatherCheck, null, tint = p.on, modifier = Modifier.size(24.dp))
        }
    }
}
