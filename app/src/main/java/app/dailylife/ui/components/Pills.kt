package app.dailylife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroSoft

private val PillShape = RoundedCornerShape(percent = 50)

/** A disabled pill keeps its shape but fades, ignores taps and gives no haptic. */
private const val DisabledAlpha = 0.4f

@Composable
private fun Pill(
    text: String, fill: Color, content: Color, onClick: () -> Unit, modifier: Modifier, icon: ImageVector?, haptic: Boolean, enabled: Boolean,
) {
    Row(
        modifier.alpha(if (enabled) 1f else DisabledAlpha)
            .tap(onClick, enabled = enabled, haptic = haptic, role = Role.Button, focusShape = PillShape).clip(PillShape).background(fill, PillShape)
            .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, color = content, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}

/** Primary action: black pill, white text and icon. */
@Composable
fun PrimaryPill(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, haptic: Boolean = false, enabled: Boolean = true,
) = Pill(text, Accent, OnAccent, onClick, modifier, icon, haptic, enabled)

/** Secondary action: pill tinted with the [area] colours. */
@Composable
fun SecondaryPill(
    text: String, area: Area, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, haptic: Boolean = false, enabled: Boolean = true,
) = Pill(text, area.tint, area.strong, onClick, modifier, icon, haptic, enabled)

/** Main action on a hero card: white pill, text in the card's [area] colour. */
@Composable
fun LightPill(
    text: String, area: Area, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, haptic: Boolean = false, enabled: Boolean = true,
) = Pill(text, OnHero, area.fill, onClick, modifier, icon, haptic, enabled)

/** Quiet action on a hero card: translucent white pill, white text. */
@Composable
fun GlassPill(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, haptic: Boolean = false, enabled: Boolean = true,
) = Pill(text, OnHeroSoft, OnHero, onClick, modifier, icon, haptic, enabled)
