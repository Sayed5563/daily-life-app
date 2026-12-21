package app.dailylife.grow

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.remember
import app.dailylife.ui.motion.SwapText
import app.dailylife.ui.motion.SwapButton
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.RollingText
import app.dailylife.ui.motion.Reveal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.grow.ChallengeType
import app.dailylife.core.grow.Skill
import app.dailylife.programme.ProgrammesSections
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.ui.EmptyState
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.GlassPill
import app.dailylife.ui.components.LightPill
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.ProgressRing
import app.dailylife.ui.motion.LoadingGate
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherSprout
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.heroNumber
import app.dailylife.ui.theme.screenTitle
import kotlinx.coroutines.delay

/** Tests turn the clock tick off; a free-running ticker never lets Compose go idle. */
internal object GrowTicker {
    var auto = true
    const val TICK_MS = 1000L
}

private fun typeLabel(type: ChallengeType) = when (type) {
    ChallengeType.NEW -> R.string.challenge_type_new
    ChallengeType.UNCOMFORTABLE -> R.string.challenge_type_uncomfortable
    ChallengeType.UNEXPECTED -> R.string.challenge_type_unexpected
}

/** Grow tab: the Daily challenge hero, My skills and past challenges. */
@Composable
fun GrowScreen(
    vm: GrowViewModel,
    programmes: ProgrammesViewModel? = null,
    onOpenRun: (String) -> Unit = {},
    onOpenStart: (String) -> Unit = {},
    onOpenSkill: (String) -> Unit,
) {
    // Without its seconds: only the running timer reads the ticking state.
    val ui by remember(vm) { vm.state.map { it?.steady() }.distinctUntilChanged() }.collectAsState(vm.state.value?.steady())
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (GrowTicker.auto) LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.tick()
                delay(GrowTicker.TICK_MS)
            }
        }
    }
    LoadingGate(ui != null, placeholder = { ScreenSkeleton(Modifier.statusBarsPadding(), listOf(160.dp, 84.dp, 84.dp, 84.dp)) }) {
    val u = ui ?: return@LoadingGate
    var addingSkill by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("grow_screen"),
        verticalArrangement = Arrangement.spacedBy(Spacing.Section),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
        Column(Modifier.fillMaxWidth().padding(start = Spacing.Screen, end = Spacing.Screen, top = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.tab_grow), style = MaterialTheme.typography.screenTitle, color = Ink)
            Text(stringResource(R.string.grow_subtitle), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        }
        if (programmes == null) Box(Modifier.appearIn(0).padding(horizontal = Spacing.Screen)) { ChallengeCard(u, vm) }
        }
        if (programmes != null) ProgrammesSections(programmes, onOpenRun, onOpenStart)

        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.grow_skills_title), style = MaterialTheme.typography.cardTitle, color = Ink)
                PrimaryPill(stringResource(R.string.grow_add_skill), { addingSkill = true }, Modifier.testTag("add_skill"), icon = FeatherPlus)
            }
            if (u.skills.isEmpty()) {
                EmptyState(
                    FeatherSprout, stringResource(R.string.empty_skills_title), stringResource(R.string.grow_no_skills),
                    stringResource(R.string.grow_add_skill), "grow_empty", area = Area.GROW,
                ) { addingSkill = true }
            }
            u.skills.forEachIndexed { i, skill ->
                key(skill.id) { SkillCard(skill, Modifier.appearIn(i + 1).slideInPlace()) { onOpenSkill(skill.id) } }
            }
        }
        if (programmes != null) Box(Modifier.padding(horizontal = Spacing.Screen)) { QuickIdea(u, vm) }
        Box(Modifier.padding(start = Spacing.Screen, end = Spacing.Screen, bottom = Spacing.Section)) { ChallengeHistory(u.history) }
    }
    if (addingSkill) AddSkillSheet(
        onSave = { vm.addSkill(it.name, it.steps) },
        onDismiss = { addingSkill = false },
    )
    }
}

/** The state with the clock held still: at the start of the challenge while it runs, at its end once the time is up. */
private fun GrowUi.steady(): GrowUi {
    val left = remaining ?: return copy(now = Instant.EPOCH)
    return copy(now = if (left.isZero) Instant.MAX else startedAt!!)
}

/** The running timer, digits rolling; it alone reads the ticking state. */
@Composable
private fun ChallengeClock(vm: GrowViewModel) {
    val state by vm.state.collectAsState()
    val left = state?.remaining ?: return
    RollingText(formatCountdown(left), MaterialTheme.typography.heroNumber, OnHero, Modifier.testTag("challenge_countdown"))
}

/** The daily idea as a small green line; "Do it" opens the full challenge card, which stays open once the idea is under way. */
@Composable
private fun QuickIdea(u: GrowUi, vm: GrowViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open || u.entry != null || u.remaining != null) {
        ChallengeCard(u, vm)
        return
    }
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Area.GROW.tint, shape).padding(16.dp).testTag("quick_idea"),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.grow_quick_idea, u.challenge.text(u.lang)), fontSize = 14.sp, color = Ink,
            modifier = Modifier.weight(1f).testTag("quick_idea_text"),
        )
        Text(
            stringResource(R.string.grow_do_it), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Area.GROW.strong,
            modifier = Modifier.tap({ open = true }, role = Role.Button).padding(8.dp).testTag("quick_idea_do"),
        )
    }
}

@Composable
private fun HeroTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) }, modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = OnHero, unfocusedTextColor = OnHero, cursorColor = OnHero,
            focusedBorderColor = OnHero, unfocusedBorderColor = OnHeroSoft,
            focusedLabelColor = OnHero, unfocusedLabelColor = OnHeroMuted,
        ),
    )
}

@Composable
private fun ChallengeCard(u: GrowUi, vm: GrowViewModel) {
    var noting by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var writing by rememberSaveable { mutableStateOf(false) }
    var own by rememberSaveable { mutableStateOf("") }
    val entry = u.entry
    val text = u.challenge.text(u.lang)
    val type = u.challenge.type

    HeroCard(Area.GROW, Modifier.fillMaxWidth().testTag("grow_challenge_card")) {
      Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(FeatherStar, contentDescription = null, tint = OnHero, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.grow_challenge_header), style = MaterialTheme.typography.labelLarge, color = OnHero)
            }
            Text(
                pluralStringResource(R.plurals.grow_done_month, u.doneThisMonth, u.doneThisMonth),
                style = MaterialTheme.typography.labelMedium, color = OnHero,
                modifier = Modifier.clip(CircleShape).background(OnHeroSoft).padding(horizontal = 12.dp, vertical = 6.dp).testTag("grow_done_month"),
            )
        }
        if (type != null) {
            Text(stringResource(typeLabel(type)), style = MaterialTheme.typography.labelMedium, color = OnHeroMuted, modifier = Modifier.testTag("challenge_type"))
        }
        SwapText(u.challenge.key, text) {
            Text(
                it, style = MaterialTheme.typography.cardTitle.copy(fontSize = 24.sp, lineHeight = 31.sp), color = OnHero,
                modifier = Modifier.testTag("challenge_text"),
            )
        }

        when {
            u.todayDone -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(FeatherCheck, contentDescription = null, tint = OnHero, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.challenge_done_today), style = MaterialTheme.typography.labelLarge, color = OnHero, modifier = Modifier.testTag("challenge_done_card"))
                }
                if (!entry?.note.isNullOrBlank()) {
                    Text(entry!!.note, style = MaterialTheme.typography.bodyMedium, color = OnHeroMuted, modifier = Modifier.testTag("challenge_done_note"))
                }
                Text(stringResource(R.string.challenge_next_tomorrow), style = MaterialTheme.typography.bodyMedium, color = OnHeroMuted)
            }
            noting -> {
                HeroTextField(note, { note = it }, stringResource(R.string.challenge_note_label), Modifier.fillMaxWidth().testTag("challenge_note"))
                LightPill(stringResource(R.string.challenge_note_save), Area.GROW, {
                    vm.finishChallenge(note)
                    noting = false
                    note = ""
                }, Modifier.testTag("challenge_save"), haptic = true)
            }
            writing -> {
                HeroTextField(own, { own = it }, stringResource(R.string.challenge_own_label), Modifier.fillMaxWidth().testTag("challenge_own_field"))
                LightPill(stringResource(R.string.challenge_own_save), Area.GROW, {
                    vm.saveOwnChallenge(own)
                    writing = false
                    own = ""
                }, Modifier.testTag("challenge_own_save"), haptic = true, enabled = own.isNotBlank())
            }
            else -> {
                val remaining = u.remaining
                Reveal(remaining != null) {
                    if (remaining?.isZero == true) {
                        Text(
                            stringResource(R.string.challenge_time_up), style = MaterialTheme.typography.heroNumber, color = OnHero,
                            modifier = Modifier.testTag("challenge_countdown"),
                        )
                    } else {
                        ChallengeClock(vm)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SwapButton(remaining != null) { running ->
                        if (running) {
                            LightPill(stringResource(R.string.challenge_done), Area.GROW, { noting = true }, Modifier.testTag("challenge_finish"), haptic = true)
                        } else {
                            LightPill(stringResource(R.string.challenge_start), Area.GROW, { vm.startChallenge() }, Modifier.testTag("challenge_start"), haptic = true)
                        }
                    }
                    if (entry == null && remaining == null) {
                        GlassPill(stringResource(R.string.challenge_another), { vm.anotherIdea() }, Modifier.testTag("challenge_another"))
                    }
                }
                if (entry == null && remaining == null) {
                    GlassPill(stringResource(R.string.challenge_write_own), { writing = true }, Modifier.testTag("challenge_own"))
                }
            }
        }
      }
    }
}

@Composable
private fun SkillCard(skill: Skill, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val (done, total) = skill.progress()
    val next = skill.nextStep()
    AppCard(modifier.tap(onClick).fillMaxWidth().testTag("skill_row_${skill.id}"), RowShapeA) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(if (total > 0) done.toFloat() / total else 0f, Area.GROW, 52.dp, 6.dp) {
                Icon(FeatherSprout, contentDescription = null, tint = Area.GROW.strong, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(skill.name, style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(
                    if (next != null) stringResource(R.string.skill_next_up, next.title) else stringResource(R.string.skill_all_done),
                    style = MaterialTheme.typography.bodySmall, color = InkSecondary, maxLines = 1,
                )
            }
            val progressLabel = pluralStringResource(R.plurals.skill_progress, total, done, total)
            Text(
                "$done/$total", style = MaterialTheme.typography.labelLarge, color = Area.GROW.strong,
                modifier = Modifier.semantics { contentDescription = progressLabel },
            )
        }
    }
}
