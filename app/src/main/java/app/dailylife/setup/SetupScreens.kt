package app.dailylife.setup

import androidx.compose.ui.unit.Dp
import app.dailylife.ui.motion.PillLayout
import app.dailylife.ui.motion.PillStyle
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.buttonFeel
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.setAppLanguage
import app.dailylife.ui.theme.CardShadow
import app.dailylife.ui.theme.FeatureShape
import app.dailylife.ui.theme.HeroShadow
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.softShadow
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Ground
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Dot = Color(0xFFD1D5DB)
private val Soft = Color(0xFFEEF2F5)
private val Hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** The whole wizard: one question per screen, a back button from step 2, and a progress row. */
@Composable
fun SetupFlow(vm: SetupViewModel, onFinished: () -> Unit) {
    BackHandler(enabled = vm.step > 0) { vm.back() }
    Column(Modifier.fillMaxSize().background(Ground).navigationBarsPadding().testTag("setup_root")) {
        if (vm.step == 0) {
            WelcomeHeader()
        } else {
            TopBar(vm.step + 1, vm::back)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (vm.step) {
                0 -> LanguageStep(vm)
                1 -> LocationStep(vm)
                2 -> DayStep(vm)
                3 -> NightStep(vm)
                else -> PermissionsStep(vm, onFinished)
            }
        }
        if (vm.step < SETUP_STEPS - 1) Footer(vm)
    }
}

@Composable
private fun WelcomeHeader() {
    Column(
        Modifier.fillMaxWidth().background(Slate).statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.setup_welcome), style = Heading, color = Surface)
        Text(
            stringResource(R.string.setup_welcome_sub),
            style = MaterialTheme.typography.bodyLarge,
            color = SlateMuted,
        )
    }
}

@Composable
private fun TopBar(stepNumber: Int, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.tap(onBack, focusShape = CircleShape).size(48.dp).clip(CircleShape).testTag("back"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FeatherChevronLeft, contentDescription = stringResource(R.string.setup_back), tint = TextPrimary)
        }
        Text(
            stringResource(R.string.setup_step_of, stepNumber, SETUP_STEPS),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun Footer(vm: SetupViewModel) {
    val label: String
    val enabled: Boolean
    val onClick: () -> Unit
    when (vm.step) {
        0 -> {
            label = stringResource(R.string.setup_continue); enabled = true; onClick = vm::toLocation
        }
        1 -> {
            val ready = vm.place != null
            label = stringResource(if (ready) R.string.loc_thats_right else R.string.setup_next)
            enabled = ready
            onClick = vm::confirmPlace
        }
        2 -> {
            label = if (vm.day == DayTemplate.EMPTY) stringResource(R.string.day_empty)
            else stringResource(R.string.day_use, stringResource(dayName(vm.day)))
            enabled = true
            onClick = vm::confirmDay
        }
        else -> {
            label = stringResource(R.string.setup_continue); enabled = true; onClick = vm::confirmNight
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(SETUP_STEPS) { i ->
                Box(
                    Modifier
                        .size(width = if (i == vm.step) 24.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(if (i <= vm.step) Slate else Dot),
                )
            }
        }
        val source = remember { MutableInteractionSource() }
        Button(
            onClick = onClick,
            enabled = enabled,
            interactionSource = source,
            modifier = Modifier.buttonFeel(source, enabled).fillMaxWidth().testTag("continue"),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Slate,
                contentColor = Surface,
                disabledContainerColor = Dot,
                disabledContentColor = Surface,
            ),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) { Text(label, style = MaterialTheme.typography.titleMedium, color = Surface) }
    }
}

@Composable
private fun StepTitle(@StringRes title: Int, @StringRes sub: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = Heading)
        Text(stringResource(sub), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
    }
}

private val Heading
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(
        fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary,
    )

/** A white choice row with a ring or tick on the end. */
@Composable
internal fun ChoiceCard(
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    dashed: Boolean = false,
    content: @Composable (Modifier) -> Unit,
) {
    ChoiceBody(selected, dashed, ring = true, modifier = Modifier.tap(onClick).testTag(tag), content = content)
}

/** The look of a [ChoiceCard]. With [ring] false the selected outline is drawn by a sliding pill instead. */
@Composable
private fun ChoiceBody(
    selected: Boolean,
    dashed: Boolean = false,
    ring: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val shape = RowShape
    Row(
        modifier
            .fillMaxWidth()
            .then(if (dashed) Modifier else Modifier.softShadow(CardShadow, shape))
            .clip(shape)
            .background(if (dashed) Ground else Surface)
            .then(
                when {
                    selected && ring -> Modifier.border(BorderStroke(2.dp, Slate), shape)
                    dashed -> Modifier.border(BorderStroke(1.dp, Dot), shape)
                    else -> Modifier
                },
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        content(Modifier.weight(1f))
        if (selected) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Slate), contentAlignment = Alignment.Center) {
                Icon(FeatherCheck, contentDescription = null, tint = Surface, modifier = Modifier.size(14.dp))
            }
        } else {
            Box(Modifier.size(24.dp).border(2.dp, Dot, CircleShape))
        }
    }
}

/** English / Arabic as two choice rows; one outline slides to the chosen row. */
@Composable
internal fun LanguageChoices(selected: Lang, spacing: Dp, onChoose: (Lang) -> Unit) {
    PillSelector(
        options = Lang.entries, selected = selected, onSelect = onChoose,
        pillColor = Slate, cornerRadius = 16.dp, style = PillStyle.Ring, layout = PillLayout.Column,
        arrangement = Arrangement.spacedBy(spacing), tag = { if (it == Lang.EN) "lang_en" else "lang_ar" },
    ) { lang, isSelected ->
        ChoiceBody(isSelected, ring = false) { m ->
            Text(
                stringResource(if (lang == Lang.EN) R.string.language_english else R.string.language_arabic),
                style = MaterialTheme.typography.titleLarge, modifier = m,
            )
        }
    }
}

// ── Step 1: language ───────────────────────────────────────────────────────────────────────────

@Composable
private fun LanguageStep(vm: SetupViewModel) {
    val current = if (LocalConfiguration.current.locales[0].language == "ar") Lang.AR else Lang.EN
    val chosen = vm.lang ?: current
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.setup_choose_language),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )
        LanguageChoices(chosen, 12.dp) { vm.chooseLanguage(it); setAppLanguage(it) }
    }
}

// ── Step 2: location ───────────────────────────────────────────────────────────────────────────

@Composable
private fun LocationStep(vm: SetupViewModel) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.startLocating(granted)
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) vm.startLocating(true) else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        StepTitle(R.string.loc_title, R.string.loc_sub)
        val place = vm.place
        when {
            place != null -> PlaceCard(place.name, vm.preview)
            vm.locating -> Text(stringResource(R.string.loc_finding), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        if (vm.showSearch) {
            CitySearch(vm)
        } else {
            Text(
                stringResource(R.string.loc_change_city),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                color = Slate,
                modifier = Modifier.tap(vm::typeCity).padding(vertical = 8.dp).testTag("change_city"),
            )
        }
    }
}

@Composable
private fun PlaceCard(name: String, times: List<PreviewTime>) {
    Column(
        Modifier
            .fillMaxWidth()
            .floatingCard(FeatureShape, HeroShadow)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(TabSelected), contentAlignment = Alignment.Center) {
                Icon(FeatherCheck, contentDescription = null, tint = Slate)
            }
            Text(
                name,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f).testTag("place_name"),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Soft))
        Text(stringResource(R.string.loc_today_times), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        times.forEach { t ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(slotName(t.slot)), style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp))
                Text(
                    t.time,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    modifier = Modifier.testTag("time_${t.slot.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun CitySearch(vm: SetupViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = vm::onQuery,
            modifier = Modifier.fillMaxWidth().testTag("city_field"),
            label = { Text(stringResource(R.string.loc_city_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
        )
        if (vm.notFound) {
            Text(
                stringResource(R.string.loc_not_found),
                style = MaterialTheme.typography.bodyMedium,
                color = Dusk,
                modifier = Modifier.testTag("city_not_found"),
            )
        }
        val searchSource = remember { MutableInteractionSource() }
        Button(
            onClick = vm::search,
            enabled = vm.query.isNotBlank() && !vm.searching,
            interactionSource = searchSource,
            modifier = Modifier.buttonFeel(searchSource, vm.query.isNotBlank() && !vm.searching).fillMaxWidth().testTag("city_search"),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = TabSelected, contentColor = Slate),
            contentPadding = PaddingValues(vertical = 14.dp),
        ) {
            Text(stringResource(if (vm.searching) R.string.loc_searching else R.string.loc_search), style = MaterialTheme.typography.titleMedium, color = Slate)
        }
    }
}

// ── Step 3: pick your day ──────────────────────────────────────────────────────────────────────

private class DayOption(
    val template: DayTemplate,
    val tag: String,
    @StringRes val name: Int,
    @StringRes val desc: Int?,
    val tint: Color,
    @StringRes val mark: Int,
    val markColor: Color,
)

private val DayOptions = listOf(
    DayOption(DayTemplate.STUDENT, "day_student", R.string.day_student, R.string.day_student_desc, TabSelected, R.string.day_mark_student, Slate),
    DayOption(DayTemplate.WORKER, "day_worker", R.string.day_worker, R.string.day_worker_desc, Color(0xFFF3EDE1), R.string.day_mark_worker, Color(0xFF8A6D3B)),
    DayOption(DayTemplate.WEEKEND, "day_weekend", R.string.day_weekend, R.string.day_weekend_desc, Color(0xFFF6E3DA), R.string.day_mark_weekend, Dusk),
    DayOption(DayTemplate.EMPTY, "day_empty", R.string.day_empty, null, Soft, R.string.day_mark_empty, TextSecondary),
)

@StringRes
private fun dayName(t: DayTemplate): Int = when (t) {
    DayTemplate.STUDENT -> R.string.day_student
    DayTemplate.WORKER -> R.string.day_worker
    DayTemplate.WEEKEND -> R.string.day_weekend
    DayTemplate.EMPTY -> R.string.day_empty
}

@StringRes
private fun slotName(s: PrayerSlot): Int = when (s) {
    PrayerSlot.FAJR -> R.string.slot_fajr
    PrayerSlot.DHUHR_ASR -> R.string.slot_dhuhr_asr
    PrayerSlot.MAGHRIB_ISHA -> R.string.slot_maghrib_isha
}

@Composable
private fun DayStep(vm: SetupViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        StepTitle(R.string.day_title, R.string.day_sub)
        DayOptions.forEach { o ->
            ChoiceCard(vm.day == o.template, o.tag, { vm.chooseDay(o.template) }, dashed = o.template == DayTemplate.EMPTY) { m ->
                Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(o.tint), contentAlignment = Alignment.Center) {
                        Text(stringResource(o.mark), style = MaterialTheme.typography.titleLarge, color = o.markColor)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(o.name), style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
                        o.desc?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
                    }
                }
            }
        }
    }
}

// ── Step 4: bedtime and apps ───────────────────────────────────────────────────────────────────

@Composable
private fun NightStep(vm: SetupViewModel) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("night_list"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item { StepTitle(R.string.night_title, R.string.night_sub) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeCard(Modifier.weight(1f), R.string.night_bedtime, vm.bedtime, dark = true, tag = "bedtime", onPick = vm::pickBedtime)
                TimeCard(Modifier.weight(1f), R.string.night_wake, vm.wake, dark = false, tag = "wake", onPick = vm::pickWake)
            }
        }
        item { Text(stringResource(R.string.night_apps), style = MaterialTheme.typography.labelLarge, color = TextSecondary) }
        if (vm.apps.isEmpty()) {
            item { Text(stringResource(R.string.night_no_apps), style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        } else {
            item {
                Column(
                    Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow),
                ) {
                    // A phone has a few dozen launcher apps at most, so a plain column inside the list is fine.
                    vm.apps.forEachIndexed { i, app ->
                        AppRow(app, app.pkg in vm.selected) { vm.toggleApp(app.pkg, it) }
                        if (i < vm.apps.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Soft))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
internal fun TimeCard(
    modifier: Modifier, @StringRes label: Int, time: LocalTime, dark: Boolean, tag: String,
    enabled: Boolean = true, onPick: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    val shape = RowShape
    val fg = if (dark) Surface else TextPrimary
    val sub = if (dark) SlateMuted else TextSecondary
    Column(
        modifier.tap({
                TimePickerDialog(context, { _, h, m -> onPick(LocalTime.of(h, m)) }, time.hour, time.minute, true).show()
            }, enabled = enabled)
            .then(if (dark) Modifier else Modifier.softShadow(CardShadow, shape))
            .clip(shape)
            .background(if (dark) Night else Surface)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = sub)
        Text(
            time.format(Hhmm),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium),
            color = fg,
        )
    }
}

@Composable
internal fun AppRow(app: AppEntry, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).testTag("app_${app.pkg}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Sand), contentAlignment = Alignment.Center) {
            Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = Slate)
        }
        Text(app.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = on,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = Slate, checkedThumbColor = Surface, uncheckedTrackColor = Dot, uncheckedThumbColor = Surface, uncheckedBorderColor = Dot),
        )
    }
}

// ── Step 5: permissions ────────────────────────────────────────────────────────────────────────

@Composable
private fun PermissionsStep(vm: SetupViewModel, onFinished: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        StepTitle(R.string.perm_title, R.string.perm_sub)
        PermissionGuide(onDone = { vm.finish(onFinished) })
        Spacer(Modifier.height(16.dp))
    }
}
