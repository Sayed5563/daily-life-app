package app.dailylife.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.settings.Lang

/** One bundled variable TTF per family; each weight is a variation of that file. */
@OptIn(ExperimentalTextApi::class)
private fun family(resId: Int) = FontFamily(
    listOf(400, 500, 600).map { w ->
        Font(
            resId = resId,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    },
)

internal val InterFamily = family(R.font.inter)
internal val InterTightFamily = family(R.font.inter_tight)
internal val CairoFamily = family(R.font.cairo)

fun dailyLifeTypography(lang: Lang): Typography {
    val heading = if (lang == Lang.AR) CairoFamily else InterTightFamily
    val body = if (lang == Lang.AR) CairoFamily else InterFamily
    fun s(f: FontFamily, size: Int, line: Int, w: Int) =
        TextStyle(fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(w), color = TextPrimary)
    val base = Typography()
    fun TextStyle.with(f: FontFamily) = copy(fontFamily = f)
    val mapped = Typography(
        displayLarge = base.displayLarge.with(heading),
        displayMedium = base.displayMedium.with(heading),
        displaySmall = base.displaySmall.with(heading),
        headlineLarge = base.headlineLarge.with(heading),
        headlineMedium = base.headlineMedium.with(heading),
        headlineSmall = base.headlineSmall.with(heading),
        titleLarge = base.titleLarge.with(heading),
        titleMedium = base.titleMedium.with(heading),
        titleSmall = base.titleSmall.with(heading),
        bodyLarge = base.bodyLarge.with(body),
        bodyMedium = base.bodyMedium.with(body),
        bodySmall = base.bodySmall.with(body),
        labelLarge = base.labelLarge.with(body),
        labelMedium = base.labelMedium.with(body),
        labelSmall = base.labelSmall.with(body),
    )
    return mapped.copy(
        displayLarge = s(heading, 64, 68, 400),
        headlineMedium = s(heading, 20, 28, 500),
        titleLarge = s(heading, 20, 28, 500),
        titleMedium = s(body, 16, 24, 500),
        bodyLarge = s(body, 16, 24, 400),
        bodyMedium = s(body, 14, 21, 400),
        bodySmall = s(body, 13, 19, 400),
        labelLarge = s(body, 14, 21, 600),
        labelMedium = s(body, 13, 19, 500),
        labelSmall = s(body, 12, 18, 600),
    )
}
