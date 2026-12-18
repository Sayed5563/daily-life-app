package app.dailylife.ui.theme

import androidx.compose.ui.text.TextStyle
import app.dailylife.core.settings.Lang
import org.junit.Assert.assertEquals
import org.junit.Test

class TypeTest {
    private fun styles(lang: Lang): List<TextStyle> = dailyLifeTypography(lang).let {
        listOf(
            it.displayLarge, it.displayMedium, it.displaySmall,
            it.headlineLarge, it.headlineMedium, it.headlineSmall,
            it.titleLarge, it.titleMedium, it.titleSmall,
            it.bodyLarge, it.bodyMedium, it.bodySmall,
            it.labelLarge, it.labelMedium, it.labelSmall,
        )
    }

    @Test
    fun arabicUsesCairoForEveryStyle() {
        val styles = styles(Lang.AR)
        assertEquals(15, styles.size)
        styles.forEach { assertEquals(CairoFamily, it.fontFamily) }
    }

    @Test
    fun englishMapsEveryStyleToInterFamilies() {
        val t = dailyLifeTypography(Lang.EN)
        listOf(t.displayMedium, t.headlineLarge, t.titleSmall).forEach { assertEquals(InterTightFamily, it.fontFamily) }
        listOf(t.bodyLarge, t.labelSmall).forEach { assertEquals(InterFamily, it.fontFamily) }
        styles(Lang.EN).forEach { assert(it.fontFamily == InterFamily || it.fontFamily == InterTightFamily) }
    }
}
