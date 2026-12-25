package app.dailylife.ui.components

import app.dailylife.ui.theme.bigFill
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.CardShadowA
import app.dailylife.ui.theme.CardShapeA
import app.dailylife.ui.theme.HeroShapeA
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.heroShadow
import app.dailylife.ui.theme.softShadow

/** White card with the soft ink shadow. Padding is the caller's choice. */
@Composable
fun AppCard(modifier: Modifier = Modifier, shape: Shape = CardShapeA, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.softShadow(CardShadowA, shape).clip(shape).background(Surface), content = content)
}

/** Hero card: [area] strong colour fill, white content, shadow in the area's own colour. */
@Composable
fun HeroCard(area: Area, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.softShadow(heroShadow(area), HeroShapeA).clip(HeroShapeA).background(bigFill(area))) {
        CompositionLocalProvider(LocalContentColor provides OnHero) { content() }
    }
}
