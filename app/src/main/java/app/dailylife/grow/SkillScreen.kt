package app.dailylife.grow

import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.nav.FeatherTrash
import app.dailylife.ui.motion.LocalMessages
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.FeatureShape
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.HeroShadow
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.DuskText
import app.dailylife.ui.theme.DuskTint
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary

/** One skill as a path: done steps filled, the next step highlighted with Practise, later steps muted. */
@Composable
fun SkillScreen(vm: GrowViewModel, skillId: String, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    val u = ui ?: return
    val skill = u.skills.firstOrNull { it.id == skillId }
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }
    val messages = LocalMessages.current
    val deletedText = stringResource(R.string.msg_deleted)
    val undoText = stringResource(R.string.msg_undo)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.Screen, vertical = 16.dp)
            .testTag("skill_screen"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Icon(
                FeatherChevronLeft, contentDescription = stringResource(R.string.setup_back), tint = Slate,
                modifier = Modifier.tap(onBack, focusShape = CircleShape).size(32.dp).clip(CircleShape).padding(4.dp).testTag("skill_back"),
            )
            if (skill != null) Icon(
                FeatherTrash, contentDescription = stringResource(R.string.skill_delete), tint = TextSecondary,
                modifier = Modifier.tap({
                    // Delete at once; "Deleted · Undo" for 5 s puts the skill back in the same place.
                    if (!deleting) {
                        deleting = true
                        scope.launch {
                            val gone = vm.deleteSkill(skill)
                            if (gone != null) {
                                messages.show(deletedText, undoText, mergeKey = "delete") { vm.restoreSkill(gone) }
                                onBack()
                            }
                        }
                    }
                }, focusShape = CircleShape).size(32.dp).clip(CircleShape).padding(4.dp).testTag("skill_delete"),
            )
        }
        if (skill == null) {
            Text(stringResource(R.string.skill_not_found), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@Column
        }
        val (done, total) = skill.progress()
        Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(skill.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(pluralStringResource(R.plurals.skill_progress, total, done, total), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        val next = skill.nextStep()
        Column(
            Modifier.fillMaxWidth().floatingCard(FeatureShape, HeroShadow).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            skill.steps.forEach { step ->
                when {
                    step.done -> DoneNode(step)
                    step.id == next?.id -> NextNode(u, vm, skill, step)
                    else -> LaterNode(step)
                }
            }
        }
        if (next == null) {
            Text(stringResource(R.string.skill_all_done), style = MaterialTheme.typography.bodyLarge, color = Slate, modifier = Modifier.testTag("skill_all_done"))
        }
    }
}

@Composable
private fun DoneNode(step: SkillStep) {
    Row(Modifier.fillMaxWidth().testTag("step_done_${step.id}"), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Slate), contentAlignment = Alignment.Center) {
            Icon(FeatherCheck, contentDescription = null, tint = Surface, modifier = Modifier.size(14.dp))
        }
        Text(step.title, style = MaterialTheme.typography.bodyLarge, color = TextDisabled, textDecoration = TextDecoration.LineThrough)
    }
}

@Composable
private fun LaterNode(step: SkillStep) {
    Row(Modifier.fillMaxWidth().testTag("step_later_${step.id}"), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).border(BorderStroke(2.dp, Border), CircleShape))
        Text(step.title, style = MaterialTheme.typography.bodyLarge, color = TextDisabled)
    }
}

@Composable
private fun NextNode(u: GrowUi, vm: GrowViewModel, skill: Skill, step: SkillStep) {
    var practising by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val parsedMinutes = minutes.trim().toIntOrNull()?.takeIf { it > 0 }

    Column(
        Modifier.fillMaxWidth().clip(RowShape).background(DuskTint).border(1.dp, Dusk.copy(alpha = 0.15f), RowShape).padding(14.dp).testTag("step_next_${step.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(Surface).border(BorderStroke(3.dp, Dusk), CircleShape))
            Column(Modifier.weight(1f)) {
                Text(step.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(stringResource(R.string.skill_next_step), style = MaterialTheme.typography.labelMedium, color = DuskText)
            }
            GrowPill(stringResource(R.string.skill_practise), "step_practise") { practising = !practising }
        }
        Reveal(practising) {
            OutlinedTextField(
                value = minutes, onValueChange = { minutes = it }, singleLine = true,
                label = { Text(stringResource(R.string.skill_minutes_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("practise_minutes"),
            )
            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text(stringResource(R.string.skill_note_label)) },
                modifier = Modifier.fillMaxWidth().testTag("practise_note"),
            )
            GrowPill(stringResource(R.string.skill_log_practice), "practise_save", enabled = parsedMinutes != null) {
                vm.practise(skill, step, parsedMinutes!!, note)
                practising = false
                minutes = ""
                note = ""
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GrowPill(stringResource(R.string.skill_step_finished), "step_finish") { vm.completeStep(skill, step) }
        }
        if (!u.todayDone) {
            Text(
                stringResource(R.string.skill_use_as_challenge), style = MaterialTheme.typography.labelLarge, color = Slate,
                modifier = Modifier.tap({ vm.useStepAsChallenge(step) }, focusShape = CircleShape).clip(CircleShape).padding(vertical = 6.dp).testTag("step_use"),
            )
        }
    }
}
