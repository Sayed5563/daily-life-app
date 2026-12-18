package app.dailylife.grow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.grow.ChallengeType
import app.dailylife.core.grow.ChallengeIdeas
import app.dailylife.core.grow.Skill
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherSprout
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.Duration
import java.util.Locale

/** Tests turn the clock tick off; a free-running ticker never lets Compose go idle. */
internal object GrowTicker {
    var auto = true
    const val TICK_MS = 1000L
}

internal val DuskTint = androidx.compose.ui.graphics.Color(0xFFF6E3DA)

@Composable
internal fun GrowPill(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = if (enabled) Surface else TextDisabled,
        modifier = Modifier.clip(CircleShape).background(if (enabled) Slate else TabSelected)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp).testTag(tag),
    )
}

private fun typeLabel(type: ChallengeType) = when (type) {
    ChallengeType.NEW -> R.string.challenge_type_new
    ChallengeType.UNCOMFORTABLE -> R.string.challenge_type_uncomfortable
    ChallengeType.UNEXPECTED -> R.string.challenge_type_unexpected
}

private fun formatCountdown(d: Duration): String =
    String.format(Locale.getDefault(), "%d:%02d", d.toMinutes(), d.seconds % 60)

/** Grow tab (Subframe page 4): the Daily challenge, My skills and past challenges. */
@Composable
fun GrowScreen(vm: GrowViewModel, onOpenSkill: (String) -> Unit) {
    val ui by vm.state.collectAsState()
    if (GrowTicker.auto) LaunchedEffect(Unit) {
        while (true) {
            delay(GrowTicker.TICK_MS)
            vm.tick()
        }
    }
    val u = ui ?: return
    var addingSkill by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("grow_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.tab_grow), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(stringResource(R.string.grow_subtitle), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ChallengeCard(u, vm) }

        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.grow_skills_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    Modifier.clip(CircleShape).clickable { addingSkill = true }.padding(4.dp).testTag("add_skill"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(FeatherPlus, contentDescription = null, tint = Slate, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.grow_add_skill), style = MaterialTheme.typography.labelLarge, color = Slate)
                }
            }
            if (u.skills.isEmpty()) {
                Text(stringResource(R.string.grow_no_skills), style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(horizontal = 8.dp))
            }
            u.skills.forEach { SkillRow(it) { onOpenSkill(it.id) } }
        }
        Box(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) { ChallengeHistory(u.history) }
    }
    if (addingSkill) AddSkillSheet(
        onSave = { vm.addSkill(it.name, it.steps) },
        onDismiss = { addingSkill = false },
    )
}

@Composable
private fun ChallengeCard(u: GrowUi, vm: GrowViewModel) {
    var noting by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var writing by rememberSaveable { mutableStateOf(false) }
    var own by rememberSaveable { mutableStateOf("") }
    val entry = u.entry
    val text = entry?.text ?: u.idea?.let { if (u.lang == Lang.AR) it.ar else it.en }.orEmpty()
    val type = (entry?.ideaId?.let { id -> ChallengeIdeas.all.firstOrNull { it.id == id } } ?: u.idea)?.type

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Slate).padding(20.dp).testTag("grow_challenge_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(FeatherStar, contentDescription = null, tint = Sand, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.grow_challenge_header), style = MaterialTheme.typography.labelLarge, color = Sand)
            }
            Text(
                pluralStringResource(R.plurals.grow_done_month, u.doneThisMonth, u.doneThisMonth),
                style = MaterialTheme.typography.labelMedium, color = SlateMuted,
                modifier = Modifier.testTag("grow_done_month"),
            )
        }
        if (type != null) {
            Text(stringResource(typeLabel(type)), style = MaterialTheme.typography.labelMedium, color = SlateMuted, modifier = Modifier.testTag("challenge_type"))
        }
        Text(text, style = MaterialTheme.typography.titleLarge, color = Surface, modifier = Modifier.testTag("challenge_text"))

        when {
            u.todayDone -> {
                Text(stringResource(R.string.challenge_done_today), style = MaterialTheme.typography.labelLarge, color = Sand, modifier = Modifier.testTag("challenge_done_card"))
                if (!entry?.note.isNullOrBlank()) {
                    Text(entry!!.note, style = MaterialTheme.typography.bodyMedium, color = SlateMuted, modifier = Modifier.testTag("challenge_done_note"))
                }
                Text(stringResource(R.string.challenge_next_tomorrow), style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
            }
            noting -> {
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text(stringResource(R.string.challenge_note_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("challenge_note"),
                )
                SandPill(stringResource(R.string.challenge_note_save), "challenge_save") {
                    vm.finishChallenge(note)
                    noting = false
                    note = ""
                }
            }
            writing -> {
                OutlinedTextField(
                    value = own, onValueChange = { own = it },
                    label = { Text(stringResource(R.string.challenge_own_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("challenge_own_field"),
                )
                SandPill(stringResource(R.string.challenge_own_save), "challenge_own_save", enabled = own.isNotBlank()) {
                    vm.saveOwnChallenge(own)
                    writing = false
                    own = ""
                }
            }
            else -> {
                val remaining = u.remaining
                if (remaining != null) {
                    Text(
                        if (remaining.isZero) stringResource(R.string.challenge_time_up) else formatCountdown(remaining),
                        style = MaterialTheme.typography.headlineMedium, color = Sand, modifier = Modifier.testTag("challenge_countdown"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (remaining == null) {
                        SandPill(stringResource(R.string.challenge_start), "challenge_start") { vm.startChallenge() }
                    } else {
                        SandPill(stringResource(R.string.challenge_done), "challenge_finish") { noting = true }
                    }
                    if (entry == null && remaining == null) {
                        LinkText(stringResource(R.string.challenge_another), "challenge_another") { vm.anotherIdea() }
                    }
                }
                if (entry == null && remaining == null) {
                    LinkText(stringResource(R.string.challenge_write_own), "challenge_own") { writing = true }
                }
            }
        }
    }
}

@Composable
private fun SandPill(label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = Night,
        modifier = Modifier.clip(CircleShape).background(if (enabled) Sand else SlateMuted)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp).testTag(tag),
    )
}

@Composable
private fun LinkText(label: String, tag: String, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = SlateMuted,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp).testTag(tag),
    )
}

@Composable
private fun SkillRow(skill: Skill, onClick: () -> Unit) {
    val (done, total) = skill.progress()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface)
            .border(BorderStroke(1.dp, Border), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp).testTag("skill_row_${skill.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(TabSelected), contentAlignment = Alignment.Center) {
            Icon(FeatherSprout, contentDescription = null, tint = Slate, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(skill.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(
                    pluralStringResource(R.plurals.skill_progress, total, done, total),
                    style = MaterialTheme.typography.labelMedium, color = TextSecondary,
                )
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(0xFFEEF2F5))) {
                if (total > 0 && done > 0) {
                    Box(Modifier.fillMaxWidth(done.toFloat() / total).height(6.dp).clip(CircleShape).background(Slate))
                }
            }
        }
    }
}
