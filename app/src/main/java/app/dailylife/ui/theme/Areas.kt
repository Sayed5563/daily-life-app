package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import app.dailylife.core.plan.BlockKind
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherBriefcase
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherCoffee
import app.dailylife.ui.nav.FeatherDroplet
import app.dailylife.ui.nav.FeatherHome
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherUsers

/** The colour family of an area of life: [strong] for arcs, fills and icons, [tint] for tracks and circles. */
enum class Area(val strong: Color, val tint: Color) {
    PRAYER(Color(0xFF4F46E5), Color(0xFFEDE9FE)),
    FOCUS(Color(0xFF0D9488), Color(0xFFCCFBF1)),
    GAMING(Color(0xFFEA580C), Color(0xFFFFEDD5)),
    READING(Color(0xFFDB2777), Color(0xFFFCE7F3)),
    GROW(Color(0xFF16A34A), Color(0xFFDCFCE7)),
    CYAN(Color(0xFF0891B2), Color(0xFFCFFAFE)),
    AMBER(Color(0xFFB45309), Color(0xFFFEF3C7)),
    SLATE(Color(0xFF4B5563), Color(0xFFE5E7EB)),
}

/** Heat-map cell colour for [level] 0..3: a faint tint when empty, then steps from the tint up to [Area.strong]. */
fun Area.heatLevel(level: Int): Color = when (level) {
    1 -> lerp(tint, strong, 0.35f)
    2 -> lerp(tint, strong, 0.7f)
    3 -> strong
    else -> tint.copy(alpha = 0.5f)
}

/** Lighter prayer indigo pair, for accents on the indigo hero card. */
val PrayerLight = Color(0xFFA5B4FC)
val PrayerPale = Color(0xFFE0E7FF)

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
