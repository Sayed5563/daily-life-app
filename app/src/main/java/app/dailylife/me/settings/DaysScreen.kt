package app.dailylife.me.settings

import androidx.compose.foundation.layout.statusBarsPadding
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.LocalMessages
import androidx.compose.runtime.key
import app.dailylife.ui.motion.PillChip
import app.dailylife.ui.motion.PillGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.theme.area
import app.dailylife.ui.theme.icon
import app.dailylife.ui.motion.tap
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayTemplate
import app.dailylife.me.MeViewModel
import app.dailylife.me.templateName
import app.dailylife.today.AddBlockSheet
import app.dailylife.today.blockName
import app.dailylife.today.slotName
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherTrash
import app.dailylife.ui.EmptyState
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.theme.CardShadowA
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** My days: which template each weekday uses, and the blocks inside each template. */
@Composable
fun DaysScreen(vm: MeViewModel, onBack: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val motion = LocalMotion.current
    BackHandler(enabled = editing != null) { editing = null }
    AnimatedContent(
        editing?.let { DayTemplate.valueOf(it) }, label = "days",
        transitionSpec = {
            val slide = tween<IntOffset>(motion.screen, easing = Motion.EaseOut)
            val fade = tween<Float>(motion.screen, easing = Motion.EaseOut)
            if (targetState != null) {
                slideIntoContainer(SlideDirection.Start, slide) togetherWith slideOutOfContainer(SlideDirection.Start, slide) { it / 5 } + fadeOut(fade)
            } else {
                (slideIntoContainer(SlideDirection.End, slide) { it / 5 } + fadeIn(fade) togetherWith slideOutOfContainer(SlideDirection.End, slide))
                    .apply { targetContentZIndex = -1f }
            }
        },
    ) { template ->
        if (template != null) TemplateBlocks(vm, template) { editing = null } else WeekPicker(vm, onBack) { editing = it.name }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekPicker(vm: MeViewModel, onBack: () -> Unit, onEdit: (DayTemplate) -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return ScreenSkeleton(Modifier.statusBarsPadding())
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    SettingsPage(stringResource(R.string.me_row_days), "days_settings", onBack) {
        Text(stringResource(R.string.days_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        DayOfWeek.entries.forEach { day ->
            val chosen = u.settings.week[day]
            Card {
                Text(day.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.titleMedium)
                PillGroup(selected = chosen, pillColor = Accent, cornerRadius = 22.dp) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DayTemplate.entries.forEach { t ->
                            PillChip(
                                key = t, selected = chosen == t, onSelect = { vm.setDayTemplate(day, t) }, label = templateName(t),
                                tag = "day_${day.name}_${t.name}", selectedLabel = OnAccent, unselectedLabel = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.days_edit_title), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.fillMaxWidth().floatingCard(RowShapeA, CardShadowA)) {
            DayTemplate.entries.forEach { t ->
                Row(
                    Modifier.tap({ onEdit(t) }).fillMaxWidth().padding(16.dp).testTag("template_${t.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(templateName(t), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(FeatherChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TemplateBlocks(vm: MeViewModel, t: DayTemplate, onBack: () -> Unit) {
    val all by vm.templates.collectAsState()
    val blocks = all[t].orEmpty()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editBlock = blocks.firstOrNull { it.id == editingId }

    SettingsPage(templateName(t), "template_blocks", onBack) {
        if (blocks.isEmpty()) {
            EmptyState(FeatherClock, stringResource(R.string.days_empty_blocks), stringResource(R.string.empty_today_hint), tag = "blocks_empty")
        }
        // Delete is at once; "Deleted · Undo" stays for 5 s and puts the block back in the same place.
        val messages = LocalMessages.current
        val deletedText = stringResource(R.string.msg_deleted)
        val undoText = stringResource(R.string.msg_undo)
        blocks.forEachIndexed { index, b ->
            key(b.id) {
                Box(Modifier.appearIn(index).slideInPlace()) {
                    BlockRow(
                        b, onEdit = { editingId = b.id },
                        onDelete = {
                            vm.deleteBlock(t, b.id)
                            messages.show(deletedText, undoText, mergeKey = "delete") { vm.restoreBlock(t, b, index) }
                        },
                    )
                }
            }
        }
        PillButton(stringResource(R.string.today_add_block), "add_template_block", Modifier.fillMaxWidth()) { adding = true }
    }
    if (adding) AddBlockSheet(
        initial = null, everyLabel = "", showScope = false,
        onSave = { block, _ -> vm.saveBlock(t, block) }, onDismiss = { adding = false },
    )
    if (editBlock != null) AddBlockSheet(
        initial = editBlock, everyLabel = "",
        onSave = { block, _ -> vm.saveBlock(t, block) }, onDismiss = { editingId = null },
    )
}

@Composable
private fun BlockRow(b: Block, onEdit: () -> Unit, onDelete: () -> Unit) {
    val when_ = when (val a = b.anchor) {
        is Anchor.Clock -> a.time.toString()
        is Anchor.AfterPrayer -> stringResource(R.string.days_after_prayer, a.minutes, slotName(a.slot))
    }
    Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCircle(b.kind.icon(), b.kind.area(), 40.dp)
            Column(Modifier.tap(onEdit).weight(1f).testTag("block_${b.id}")) {
                Text(blockName(b), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$when_ · " + stringResource(R.string.today_minutes, b.durationMinutes),
                    style = MaterialTheme.typography.bodySmall, color = InkSecondary,
                )
            }
            Box(
                Modifier.tap(onDelete, focusShape = CircleShape).size(40.dp).clip(CircleShape).testTag("delete_${b.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FeatherTrash, contentDescription = stringResource(R.string.days_delete), tint = InkSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}
