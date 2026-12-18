package app.dailylife.ui.nav

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun feather(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

private fun ImageVector.Builder.stroke(block: PathBuilder.() -> Unit) = path(
    fill = null,
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = block,
)

/** Feather "calendar-check". */
val FeatherCalendarCheck: ImageVector = feather("calendar-check") {
    stroke {
        moveTo(5f, 4f); horizontalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 21f, 6f); verticalLineTo(20f)
        arcTo(2f, 2f, 0f, false, true, 19f, 22f); horizontalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 3f, 20f); verticalLineTo(6f)
        arcTo(2f, 2f, 0f, false, true, 5f, 4f); close()
    }
    stroke { moveTo(16f, 2f); verticalLineTo(6f) }
    stroke { moveTo(8f, 2f); verticalLineTo(6f) }
    stroke { moveTo(3f, 10f); horizontalLineTo(21f) }
    stroke { moveTo(9f, 16f); lineTo(11f, 18f); lineTo(15f, 14f) }
}

/** Feather-style "sprout". */
val FeatherSprout: ImageVector = feather("sprout") {
    stroke { moveTo(12f, 22f); verticalLineTo(12f) }
    stroke {
        moveTo(12f, 12f)
        curveTo(12f, 8f, 9f, 5f, 4f, 5f)
        curveTo(4f, 9f, 7f, 12f, 12f, 12f); close()
    }
    stroke {
        moveTo(12f, 15f)
        curveTo(12f, 11f, 15f, 8f, 20f, 8f)
        curveTo(20f, 12f, 17f, 15f, 12f, 15f); close()
    }
}

/** Feather "user". */
val FeatherUser: ImageVector = feather("user") {
    stroke {
        moveTo(20f, 21f); verticalLineTo(19f)
        arcTo(4f, 4f, 0f, false, false, 16f, 15f); horizontalLineTo(8f)
        arcTo(4f, 4f, 0f, false, false, 4f, 19f); verticalLineTo(21f)
    }
    stroke {
        moveTo(12f, 3f)
        arcTo(4f, 4f, 0f, true, true, 12f, 11f)
        arcTo(4f, 4f, 0f, true, true, 12f, 3f); close()
    }
}

/** Feather "check". */
val FeatherCheck: ImageVector = feather("check") {
    stroke {
        moveTo(20f, 6f)
        lineTo(9f, 17f)
        lineTo(4f, 12f)
    }
}

/** Feather "chevron-left"; flips in right-to-left layouts so it always points back. */
val FeatherChevronLeft: ImageVector = ImageVector.Builder("chevron-left", 24.dp, 24.dp, 24f, 24f, autoMirror = true).apply {
    stroke {
        moveTo(15f, 18f)
        lineTo(9f, 12f)
        lineTo(15f, 6f)
    }
}.build()
