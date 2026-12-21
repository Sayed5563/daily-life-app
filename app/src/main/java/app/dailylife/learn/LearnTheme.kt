package app.dailylife.learn

import androidx.compose.ui.graphics.vector.ImageVector
import app.dailylife.core.learn.LearnPath
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherCoffee
import app.dailylife.ui.nav.FeatherCreditCard
import app.dailylife.ui.nav.FeatherGlobe
import app.dailylife.ui.nav.FeatherHeart
import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.nav.FeatherZap
import app.dailylife.ui.theme.Area

/** The colour for a path's area key; an unknown or missing key is the Learn colour. */
fun LearnPath.areaOf(): Area = when (area?.lowercase()) {
    "cyan" -> Area.CYAN
    "grow" -> Area.GROW
    "slate" -> Area.SLATE
    "focus" -> Area.FOCUS
    "amber" -> Area.AMBER
    "reading" -> Area.READING
    else -> Area.CYAN
}

/** The icon for a path's icon key; an unknown or missing key is a book. */
fun LearnPath.iconOf(): ImageVector = when (icon?.lowercase()) {
    "coin" -> FeatherCreditCard
    "heart" -> FeatherHeart
    "cog" -> FeatherSettings
    "brain" -> FeatherZap
    "globe" -> FeatherGlobe
    "chef" -> FeatherCoffee
    else -> FeatherBookOpen
}
