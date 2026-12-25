package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.Topic
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherBriefcase
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherCoffee
import app.dailylife.ui.nav.FeatherDroplet
import app.dailylife.ui.nav.FeatherKeyboard
import app.dailylife.ui.nav.FeatherPhoneCall
import app.dailylife.ui.nav.FeatherSmartphone
import app.dailylife.ui.nav.FeatherSprout
import app.dailylife.ui.nav.FeatherSun
import app.dailylife.ui.nav.FeatherHome
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherUsers

/**
 * The colour family of an area of life: [strong] for arcs, icons and words, [tint] for tracks and circles, [fill] for whatever
 * has white on it or sits on white. In light colours [strong] and [fill] are the same. PRAYER is the colour the user chose.
 */
enum class Area(private val base: Color, private val lightTint: Color, private val darkStrong: Color, private val darkTint: Color) {
    PRAYER(Color(0xFFA8480F), Color(0xFFFCE9DD), Color(0xFFFFAA75), Color(0xFF33231B)),
    FOCUS(Color(0xFF0D9488), Color(0xFFCCFBF1), Color(0xFF5EEAD4), Color(0xFF11403C)),
    GAMING(Color(0xFFD02F4B), Color(0xFFFDE5E8), Color(0xFFFF9BA8), Color(0xFF45181F)),
    READING(Color(0xFFDB2777), Color(0xFFFCE7F3), Color(0xFFF9A8D4), Color(0xFF4C1D38)),
    GROW(Color(0xFF16A34A), Color(0xFFDCFCE7), Color(0xFF86EFAC), Color(0xFF143E26)),
    CYAN(Color(0xFF0891B2), Color(0xFFCFFAFE), Color(0xFF67E8F9), Color(0xFF103E4B)),
    AMBER(Color(0xFFB45309), Color(0xFFFEF3C7), Color(0xFFFCD34D), Color(0xFF453312)),
    SLATE(Color(0xFF4B5563), Color(0xFFE5E7EB), Color(0xFFCBD5E1), Color(0xFF2F3542)),
    ;

    val fill: Color get() = if (this == PRAYER) design.paint.fill else base
    val strong: Color get() = if (this == PRAYER) AccentText else if (darkColours) darkStrong else base
    val tint: Color get() = if (this == PRAYER) AccentSoft else if (darkColours) darkTint else lightTint
}

/** Heat-map cell colour for [level] 0..3: a faint tint when empty, then steps from the tint up to [Area.strong]. */
fun Area.heatLevel(level: Int): Color = when (level) {
    1 -> lerp(tint, strong, 0.35f)
    2 -> lerp(tint, strong, 0.7f)
    3 -> strong
    else -> tint.copy(alpha = 0.5f)
}

/** Lighter pair, for accents on the prayer hero card. */
val PrayerLight: Color get() = lerp(design.paint.words, design.paint.soft, 0.4f)
val PrayerPale: Color get() = design.paint.soft

fun BlockKind.area(): Area = when (this) {
    BlockKind.STUDY, BlockKind.WORK -> Area.FOCUS
    BlockKind.GAMING -> Area.GAMING
    BlockKind.READING, BlockKind.NIGHT_READING -> Area.READING
    BlockKind.RUN, BlockKind.SHOWER, BlockKind.CLEANING -> Area.CYAN
    BlockKind.COOKING, BlockKind.FREE_TIME, BlockKind.FRIENDS -> Area.AMBER
    BlockKind.CENTRE, BlockKind.CUSTOM -> Area.SLATE
}

fun BlockKind.icon(): ImageVector = when (this) {
    BlockKind.RUN -> FeatherActivity
    BlockKind.SHOWER -> FeatherDroplet
    BlockKind.STUDY, BlockKind.READING, BlockKind.NIGHT_READING -> FeatherBookOpen
    BlockKind.WORK -> FeatherBriefcase
    BlockKind.CLEANING -> FeatherHome
    BlockKind.GAMING, BlockKind.FREE_TIME -> FeatherMonitor
    BlockKind.COOKING -> FeatherCoffee
    BlockKind.CENTRE -> FeatherMoon
    BlockKind.FRIENDS -> FeatherUsers
    BlockKind.CUSTOM -> FeatherClock
}

private fun Topic?.defaultArea(): Area = when (this) {
    Topic.SLEEP -> Area.PRAYER
    Topic.SCREENS -> Area.FOCUS
    Topic.BODY -> Area.CYAN
    Topic.MIND -> Area.READING
    Topic.SKILLS -> Area.GROW
    Topic.PEOPLE -> Area.AMBER
    null -> Area.SLATE
}

private fun Topic?.defaultIcon(): ImageVector = when (this) {
    Topic.SLEEP -> FeatherMoon
    Topic.SCREENS -> FeatherSmartphone
    Topic.BODY -> FeatherActivity
    Topic.MIND -> FeatherBookOpen
    Topic.SKILLS -> FeatherSprout
    Topic.PEOPLE -> FeatherUsers
    null -> FeatherClock
}

/** The area named by the content's area key; an unknown or missing key falls back to the topic's colour (no topic: slate). */
fun Programme.areaOf(): Area =
    Area.entries.firstOrNull { it.name.equals(area, ignoreCase = true) } ?: topic.defaultArea()

/** The icon named by the content's icon key; an unknown or missing key falls back to the topic's icon. */
fun Programme.iconOf(): ImageVector = when (icon?.lowercase()) {
    "sun" -> FeatherSun
    "phone", "phone-off" -> FeatherSmartphone
    "phone-call" -> FeatherPhoneCall
    "gamepad" -> FeatherMonitor
    "book" -> FeatherBookOpen
    "run" -> FeatherActivity
    "water" -> FeatherDroplet
    "keyboard" -> FeatherKeyboard
    else -> topic.defaultIcon()
}
