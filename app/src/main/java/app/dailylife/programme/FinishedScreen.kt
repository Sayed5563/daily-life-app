package app.dailylife.programme

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.ui.components.GlassPill
import app.dailylife.ui.components.LightPill
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroFaint
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.iconOf
import app.dailylife.ui.theme.softShadow
import app.dailylife.ui.theme.CardShadowA
import kotlinx.coroutines.launch

/**
 * The end of a run, in the programme's colour: a medal and the badge name when earned, a kind note when not.
 * Shown once for a newly finished run (it marks itself seen), and again from history.
 */
@Composable
fun FinishedScreen(vm: ProgrammeViewModel, onBack: () -> Unit, onOpenRun: (String) -> Unit) {
    val ui by vm.ui.collectAsState()
    val run = ui.run
    LaunchedEffect(run?.id, run?.state) { if (run != null && run.state == RunState.FINISHED) vm.markFinishSeen() }
    if (run == null) {
        Box(Modifier.fillMaxSize().testTag("finished_screen"))
        return
    }
    val p = run.programme
    val area = p.areaOf()
    val arabic = isArabic()
    val next = ProgrammeRules.nextLevel(run.level)
    val scope = rememberCoroutineScope()
    var blocked by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    val needed = ProgrammeRules.badgeNeeded(p.days)

    Column(
        Modifier.fillMaxSize().background(area.strong).statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp).testTag("finished_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Medal(p.iconOf(), ui.earned)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.finished_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OnHeroMuted)
        if (ui.earned) {
            Text(
                p.badgeName.of(arabic), fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = OnHero,
                textAlign = TextAlign.Center, modifier = Modifier.testTag("finished_badge"),
            )
            Text(
                stringResource(R.string.finished_you_finished, p.title.of(arabic), stringResource(levelLabel(run.level))),
                fontSize = 15.sp, color = OnHeroMuted, textAlign = TextAlign.Center,
            )
        } else {
            Text(p.title.of(arabic), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = OnHero, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.finished_no_badge, ui.doneCount, p.days, needed),
                fontSize = 15.sp, color = OnHeroMuted, textAlign = TextAlign.Center, modifier = Modifier.testTag("finished_no_badge"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatBox("${ui.doneCount} / ${p.days}", stringResource(R.string.finished_days_done), Modifier.weight(1f).testTag("finished_days"))
            StatBox("${ui.noteCount}", stringResource(R.string.finished_notes), Modifier.weight(1f).testTag("finished_notes"))
        }
        Spacer(Modifier.height(8.dp))
        if (blocked) {
            Text(stringResource(R.string.start_blocked), fontSize = 14.sp, color = OnHero, textAlign = TextAlign.Center, modifier = Modifier.testTag("finished_blocked"))
        }
        if (failed) {
            Text(stringResource(R.string.start_failed), fontSize = 14.sp, color = OnHero, textAlign = TextAlign.Center, modifier = Modifier.testTag("finished_failed"))
        }
        LightPill(
            stringResource(if (next != null) R.string.finished_try_level else R.string.finished_again, stringResource(levelLabel(next ?: run.level))),
            area,
            onClick = {
                if (!starting) {
                    starting = true
                    scope.launch {
                        failed = false
                        val (outcome, id) = vm.startNext()
                        starting = false
                        when {
                            // Already running (also the answer when it was started a moment ago): go to that run.
                            (outcome == StartOutcome.OK || outcome == StartOutcome.ALREADY_ACTIVE) && id != null -> onOpenRun(id)
                            outcome == StartOutcome.FAILED -> failed = true
                            else -> blocked = true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("finished_next_level"),
            haptic = true,
        )
        GlassPill(stringResource(R.string.finished_back), onBack, Modifier.fillMaxWidth().testTag("finished_back"))
    }
}

/** Gold medal with the programme's icon; without a badge just the icon in a soft circle. */
@Composable
private fun Medal(icon: androidx.compose.ui.graphics.vector.ImageVector, earned: Boolean) {
    if (earned) {
        Box(
            Modifier.size(160.dp).softShadow(CardShadowA, CircleShape).clip(CircleShape).background(Area.AMBER.strong),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(128.dp).clip(CircleShape).background(Area.AMBER.tint), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Area.AMBER.strong, modifier = Modifier.size(64.dp))
            }
        }
    } else {
        Box(Modifier.size(120.dp).clip(CircleShape).background(OnHeroSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = OnHero, modifier = Modifier.size(56.dp))
        }
    }
}

@Composable
private fun StatBox(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(OnHeroFaint).padding(vertical = 18.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = OnHero)
        Text(label, fontSize = 13.sp, color = OnHeroMuted)
    }
}
