package app.dailylife.ui.nav

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import app.dailylife.ui.theme.IconStroke

private fun feather(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

private fun ImageVector.Builder.stroke(block: PathBuilder.() -> Unit) = path(
    fill = null,
    stroke = SolidColor(IconStroke),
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

/** Feather "edit-2". */
val FeatherEdit: ImageVector = feather("edit-2") {
    strokeSvg("M17 3A2.83 2.83 0 1 1 21 7L7.5 20.5L2 22L3.5 16.5Z")
}

/** Feather "plus". */
val FeatherPlus: ImageVector = feather("plus") {
    stroke { moveTo(12f, 5f); verticalLineTo(19f) }
    stroke { moveTo(5f, 12f); horizontalLineTo(19f) }
}

/** Feather "star", used as the sparkle for the Daily challenge. */
val FeatherStar: ImageVector = feather("star") {
    stroke {
        moveTo(12f, 2f); lineTo(15.09f, 8.26f); lineTo(22f, 9.27f); lineTo(17f, 14.14f)
        lineTo(18.18f, 21.02f); lineTo(12f, 17.77f); lineTo(5.82f, 21.02f); lineTo(7f, 14.14f)
        lineTo(2f, 9.27f); lineTo(8.91f, 8.26f); close()
    }
}

/** Feather "hourglass" (time limit). */
val FeatherHourglass: ImageVector = feather("hourglass") {
    stroke { moveTo(5f, 22f); horizontalLineTo(19f) }
    stroke { moveTo(5f, 2f); horizontalLineTo(19f) }
    stroke { moveTo(17f, 22f); verticalLineTo(18f); lineTo(12f, 12f); lineTo(7f, 18f); verticalLineTo(22f) }
    stroke { moveTo(7f, 2f); verticalLineTo(6f); lineTo(12f, 12f); lineTo(17f, 6f); verticalLineTo(2f) }
}

/** Feather "book-open". */
val FeatherBookOpen: ImageVector = feather("book-open") {
    stroke {
        moveTo(2f, 3f); horizontalLineTo(8f); arcTo(4f, 4f, 0f, false, true, 12f, 7f); verticalLineTo(21f)
        arcTo(3f, 3f, 0f, false, false, 9f, 18f); horizontalLineTo(2f); close()
    }
    stroke {
        moveTo(22f, 3f); horizontalLineTo(16f); arcTo(4f, 4f, 0f, false, false, 12f, 7f); verticalLineTo(21f)
        arcTo(3f, 3f, 0f, false, true, 15f, 18f); horizontalLineTo(22f); close()
    }
}

/** Feather "activity". */
val FeatherActivity: ImageVector = feather("activity") {
    stroke { moveTo(22f, 12f); horizontalLineTo(18f); lineTo(15f, 21f); lineTo(9f, 3f); lineTo(6f, 12f); horizontalLineTo(2f) }
}

/** Feather "droplet". */
val FeatherDroplet: ImageVector = feather("droplet") {
    stroke {
        moveTo(12f, 2.69f); lineTo(17.66f, 8.35f)
        arcTo(8f, 8f, 0f, true, true, 6.34f, 8.35f); close()
    }
}

/** Feather "briefcase". */
val FeatherBriefcase: ImageVector = feather("briefcase") {
    stroke {
        moveTo(4f, 7f); horizontalLineTo(20f)
        arcTo(2f, 2f, 0f, false, true, 22f, 9f); verticalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 20f, 21f); horizontalLineTo(4f)
        arcTo(2f, 2f, 0f, false, true, 2f, 19f); verticalLineTo(9f)
        arcTo(2f, 2f, 0f, false, true, 4f, 7f); close()
    }
    stroke {
        moveTo(16f, 21f); verticalLineTo(5f)
        arcTo(2f, 2f, 0f, false, false, 14f, 3f); horizontalLineTo(10f)
        arcTo(2f, 2f, 0f, false, false, 8f, 5f); verticalLineTo(21f)
    }
}

/** Feather "monitor". */
val FeatherMonitor: ImageVector = feather("monitor") {
    stroke {
        moveTo(4f, 3f); horizontalLineTo(20f)
        arcTo(2f, 2f, 0f, false, true, 22f, 5f); verticalLineTo(15f)
        arcTo(2f, 2f, 0f, false, true, 20f, 17f); horizontalLineTo(4f)
        arcTo(2f, 2f, 0f, false, true, 2f, 15f); verticalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 4f, 3f); close()
    }
    stroke { moveTo(8f, 21f); horizontalLineTo(16f) }
    stroke { moveTo(12f, 17f); verticalLineTo(21f) }
}

/** Feather "users". */
val FeatherUsers: ImageVector = feather("users") {
    stroke {
        moveTo(17f, 21f); verticalLineTo(19f)
        arcTo(4f, 4f, 0f, false, false, 13f, 15f); horizontalLineTo(5f)
        arcTo(4f, 4f, 0f, false, false, 1f, 19f); verticalLineTo(21f)
    }
    stroke {
        moveTo(13f, 7f)
        arcTo(4f, 4f, 0f, true, true, 5f, 7f)
        arcTo(4f, 4f, 0f, true, true, 13f, 7f); close()
    }
}

/** Feather "home". */
val FeatherHome: ImageVector = feather("home") {
    stroke {
        moveTo(3f, 9f); lineTo(12f, 2f); lineTo(21f, 9f); verticalLineTo(20f)
        arcTo(2f, 2f, 0f, false, true, 19f, 22f); horizontalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 3f, 20f); close()
    }
}

/** Feather "moon". */
val FeatherMoon: ImageVector = feather("moon") {
    stroke {
        moveTo(21f, 12.79f)
        arcTo(9f, 9f, 0f, true, true, 11.21f, 3f)
        arcTo(7f, 7f, 0f, false, false, 21f, 12.79f); close()
    }
}

/** Feather "coffee". */
val FeatherCoffee: ImageVector = feather("coffee") {
    stroke { moveTo(18f, 8f); horizontalLineTo(19f); arcTo(4f, 4f, 0f, false, true, 19f, 16f); horizontalLineTo(18f) }
    stroke {
        moveTo(2f, 8f); horizontalLineTo(18f); verticalLineTo(17f)
        arcTo(4f, 4f, 0f, false, true, 14f, 21f); horizontalLineTo(6f)
        arcTo(4f, 4f, 0f, false, true, 2f, 17f); close()
    }
}

/** Feather "clock". */
val FeatherClock: ImageVector = feather("clock") {
    stroke {
        moveTo(22f, 12f)
        arcTo(10f, 10f, 0f, true, true, 2f, 12f)
        arcTo(10f, 10f, 0f, true, true, 22f, 12f); close()
    }
    stroke { moveTo(12f, 6f); verticalLineTo(12f); lineTo(16f, 14f) }
}

/** Feather "x". */
val FeatherX: ImageVector = feather("x") {
    stroke {
        moveTo(18f, 6f); lineTo(6f, 18f)
        moveTo(6f, 6f); lineTo(18f, 18f)
    }
}

/** Feather "chevron-right"; flips in right-to-left layouts so it always points forward. */
val FeatherChevronRight: ImageVector = ImageVector.Builder("chevron-right", 24.dp, 24.dp, 24f, 24f, autoMirror = true).apply {
    stroke {
        moveTo(9f, 18f)
        lineTo(15f, 12f)
        lineTo(9f, 6f)
    }
}.build()

/** Feather "minus". */
val FeatherChevronDown: ImageVector = feather("chevron-down") { strokeSvg("M6 9L12 15L18 9") }
val FeatherMinus: ImageVector = feather("minus") {
    stroke { moveTo(5f, 12f); horizontalLineTo(19f) }
}

/** Feather "map-pin". */
val FeatherMapPin: ImageVector = feather("map-pin") {
    stroke {
        moveTo(21f, 10f)
        curveTo(21f, 17f, 12f, 23f, 12f, 23f)
        curveTo(12f, 23f, 3f, 17f, 3f, 10f)
        arcTo(9f, 9f, 0f, false, true, 21f, 10f)
    }
    stroke {
        moveTo(12f, 7f)
        arcTo(3f, 3f, 0f, true, true, 12f, 13f)
        arcTo(3f, 3f, 0f, true, true, 12f, 7f); close()
    }
}

/** Feather "globe". */
val FeatherGlobe: ImageVector = feather("globe") {
    stroke {
        moveTo(12f, 2f)
        arcTo(10f, 10f, 0f, true, true, 12f, 22f)
        arcTo(10f, 10f, 0f, true, true, 12f, 2f); close()
    }
    stroke { moveTo(2f, 12f); horizontalLineTo(22f) }
    stroke {
        moveTo(12f, 2f)
        curveTo(15f, 5f, 16f, 8.5f, 16f, 12f)
        curveTo(16f, 15.5f, 15f, 19f, 12f, 22f)
        curveTo(9f, 19f, 8f, 15.5f, 8f, 12f)
        curveTo(8f, 8.5f, 9f, 5f, 12f, 2f)
    }
}

/** Feather "life-buoy". */
val FeatherLifeBuoy: ImageVector = feather("life-buoy") {
    stroke {
        moveTo(12f, 2f)
        arcTo(10f, 10f, 0f, true, true, 12f, 22f)
        arcTo(10f, 10f, 0f, true, true, 12f, 2f); close()
    }
    stroke {
        moveTo(12f, 8f)
        arcTo(4f, 4f, 0f, true, true, 12f, 16f)
        arcTo(4f, 4f, 0f, true, true, 12f, 8f); close()
    }
    stroke { moveTo(4.93f, 4.93f); lineTo(9.17f, 9.17f) }
    stroke { moveTo(14.83f, 14.83f); lineTo(19.07f, 19.07f) }
    stroke { moveTo(14.83f, 9.17f); lineTo(19.07f, 4.93f) }
    stroke { moveTo(4.93f, 19.07f); lineTo(9.17f, 14.83f) }
}

/** Feather "trash-2" (simplified). */
val FeatherTrash: ImageVector = feather("trash") {
    stroke { moveTo(3f, 6f); horizontalLineTo(21f) }
    stroke {
        moveTo(19f, 6f); lineTo(18f, 20f)
        arcTo(2f, 2f, 0f, false, true, 16f, 22f); horizontalLineTo(8f)
        arcTo(2f, 2f, 0f, false, true, 6f, 20f); lineTo(5f, 6f)
    }
    stroke { moveTo(9f, 6f); verticalLineTo(4f); arcTo(1f, 1f, 0f, false, true, 10f, 3f); horizontalLineTo(14f); arcTo(1f, 1f, 0f, false, true, 15f, 4f); verticalLineTo(6f) }
}

/** Feather "target". */
val FeatherTarget: ImageVector = feather("target") {
    stroke { moveTo(12f, 2f); arcTo(10f, 10f, 0f, true, true, 12f, 22f); arcTo(10f, 10f, 0f, true, true, 12f, 2f); close() }
    stroke { moveTo(12f, 6f); arcTo(6f, 6f, 0f, true, true, 12f, 18f); arcTo(6f, 6f, 0f, true, true, 12f, 6f); close() }
    stroke { moveTo(12f, 10f); arcTo(2f, 2f, 0f, true, true, 12f, 14f); arcTo(2f, 2f, 0f, true, true, 12f, 10f); close() }
}

/** Feather "zap". */
val FeatherZap: ImageVector = feather("zap") {
    stroke {
        moveTo(13f, 2f); lineTo(3f, 14f); horizontalLineTo(12f)
        lineTo(11f, 22f); lineTo(21f, 10f); horizontalLineTo(12f); close()
    }
}

/** Feather-style "settings": a toothed gear around a centre circle. */
val FeatherSettings: ImageVector = feather("settings") {
    stroke { moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 12f, 15f); arcTo(3f, 3f, 0f, true, true, 12f, 9f); close() }
    stroke { moveTo(10.57f, 4.94f); lineTo(10.85f, 2.47f); lineTo(13.15f, 2.47f); lineTo(13.43f, 4.94f); lineTo(15.98f, 6.00f); lineTo(17.93f, 4.45f); lineTo(19.55f, 6.07f); lineTo(18.00f, 8.02f); lineTo(19.06f, 10.57f); lineTo(21.53f, 10.85f); lineTo(21.53f, 13.15f); lineTo(19.06f, 13.43f); lineTo(18.00f, 15.98f); lineTo(19.55f, 17.93f); lineTo(17.93f, 19.55f); lineTo(15.98f, 18.00f); lineTo(13.43f, 19.06f); lineTo(13.15f, 21.53f); lineTo(10.85f, 21.53f); lineTo(10.57f, 19.06f); lineTo(8.02f, 18.00f); lineTo(6.07f, 19.55f); lineTo(4.45f, 17.93f); lineTo(6.00f, 15.98f); lineTo(4.94f, 13.43f); lineTo(2.47f, 13.15f); lineTo(2.47f, 10.85f); lineTo(4.94f, 10.57f); lineTo(6.00f, 8.02f); lineTo(4.45f, 6.07f); lineTo(6.07f, 4.45f); lineTo(8.02f, 6.00f);  close() }
}

private fun ImageVector.Builder.strokeSvg(d: String) = addPath(
    pathData = addPathNodes(d),
    stroke = SolidColor(IconStroke),
    strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
)

/** Feather "sun". */
val FeatherSun: ImageVector = feather("sun") {
    strokeSvg("M17 12A5 5 0 1 1 7 12A5 5 0 1 1 17 12Z")
    strokeSvg("M12 1V3M12 21V23M4.22 4.22L5.64 5.64M18.36 18.36L19.78 19.78M1 12H3M21 12H23M4.22 19.78L5.64 18.36M18.36 5.64L19.78 4.22")
}

/** Feather "smartphone". */
val FeatherSmartphone: ImageVector = feather("smartphone") {
    strokeSvg("M7 2H17A2 2 0 0 1 19 4V20A2 2 0 0 1 17 22H7A2 2 0 0 1 5 20V4A2 2 0 0 1 7 2Z")
    strokeSvg("M12 18H12.01")
}

/** Feather "phone-call". */
val FeatherPhoneCall: ImageVector = feather("phone-call") {
    strokeSvg(
        "M15.05 5A5 5 0 0 1 19 8.95M15.05 1A9 9 0 0 1 23 8.94M22 16.92V19.92A2 2 0 0 1 19.82 21.92" +
            "A19.79 19.79 0 0 1 11.19 18.85A19.5 19.5 0 0 1 5.19 12.85A19.79 19.79 0 0 1 2.12 4.18" +
            "A2 2 0 0 1 4.11 2H7.11A2 2 0 0 1 9.11 3.72A12.84 12.84 0 0 0 9.81 6.53" +
            "A2 2 0 0 1 9.36 8.64L8.09 9.91A16 16 0 0 0 14.09 15.91L15.36 14.64A2 2 0 0 1 17.47 14.19" +
            "A12.84 12.84 0 0 0 20.28 14.89A2 2 0 0 1 22 16.92Z",
    )
}

/** Feather "keyboard" (the icon set has none; this is the common outline). */
val FeatherKeyboard: ImageVector = feather("keyboard") {
    strokeSvg("M4 4H20A2 2 0 0 1 22 6V18A2 2 0 0 1 20 20H4A2 2 0 0 1 2 18V6A2 2 0 0 1 4 4Z")
    strokeSvg("M6 8H6.01M10 8H10.01M14 8H14.01M18 8H18.01M6 12H6.01M10 12H10.01M14 12H14.01M18 12H18.01M7 16H17")
}

/** Feather "credit-card". */
val FeatherCreditCard: ImageVector = feather("credit-card") {
    stroke {
        moveTo(3f, 4f); horizontalLineTo(21f)
        arcTo(2f, 2f, 0f, false, true, 23f, 6f); verticalLineTo(18f)
        arcTo(2f, 2f, 0f, false, true, 21f, 20f); horizontalLineTo(3f)
        arcTo(2f, 2f, 0f, false, true, 1f, 18f); verticalLineTo(6f)
        arcTo(2f, 2f, 0f, false, true, 3f, 4f); close()
    }
    stroke { moveTo(1f, 10f); horizontalLineTo(23f) }
}

/** Feather "heart". */
val FeatherHeart: ImageVector = feather("heart") {
    stroke {
        moveTo(20.84f, 4.61f)
        arcTo(5.5f, 5.5f, 0f, false, false, 13.06f, 4.61f)
        lineTo(12f, 5.67f)
        lineTo(10.94f, 4.61f)
        arcTo(5.5f, 5.5f, 0f, false, false, 3.16f, 12.39f)
        lineTo(4.22f, 13.45f)
        lineTo(12f, 21.23f)
        lineTo(19.78f, 13.45f)
        lineTo(20.84f, 12.39f)
        arcTo(5.5f, 5.5f, 0f, false, false, 20.84f, 4.61f)
        close()
    }
}

/** "graduation-cap" (Feather has none; drawn in the same style). */
val FeatherGraduationCap: ImageVector = feather("graduation-cap") {
    strokeSvg("M22 10V16M2 10L12 5L22 10L12 15Z")
    strokeSvg("M6 12V17C9 20 15 20 18 17V12")
}

/** "lightbulb" (Feather has none; drawn in the same style). */
val FeatherLightbulb: ImageVector = feather("lightbulb") {
    strokeSvg("M15 14C15.2 13 15.7 12.3 16.5 11.5C17.5 10.6 18 9.3 18 8A6 6 0 0 0 6 8C6 9 6.2 10.2 7.5 11.5C8.2 12.2 8.8 13 9 14")
    strokeSvg("M9 18H15M10 22H14")
}

/** An alarm clock. */
val FeatherAlarm: ImageVector = feather("alarm") {
    strokeSvg("M19 13A7 7 0 1 1 5 13A7 7 0 1 1 19 13Z")
    strokeSvg("M12 9.5V13L14.5 14.5M5 3.5L2 6.2M19 3.5L22 6.2M7 18.5L5 21M17 18.5L19 21")
}

/** A fork and a knife. */
val FeatherFood: ImageVector = feather("food") {
    strokeSvg("M7 2V22M4 2V7A3 3 0 0 0 10 7V2M17 22V2C14.5 3 13.5 6 13.5 9.5V14H17")
}

/** Someone running. */
val FeatherRun: ImageVector = feather("run") {
    strokeSvg("M16.5 4A1.7 1.7 0 1 1 13.1 4A1.7 1.7 0 1 1 16.5 4Z")
    strokeSvg("M5 10.5L8.5 7.5L13 8L10 13.5L14 16.5L13 21.5M10 13.5L8.5 17L4 18.5M13 8L15.5 11.5L19 11")
}

/** Feather "bell". */
val FeatherBell: ImageVector = feather("bell") {
    strokeSvg("M18 8A6 6 0 0 0 6 8C6 15 3 17 3 17H21S18 15 18 8M13.73 21A2 2 0 0 1 10.27 21")
}

/** Feather "bell-off". */
val FeatherBellOff: ImageVector = feather("bell-off") {
    strokeSvg("M13.73 21A2 2 0 0 1 10.27 21M18.63 13A17.89 17.89 0 0 1 18 8M6.26 6.26A5.86 5.86 0 0 0 6 8C6 15 3 17 3 17H17M18 8A6 6 0 0 0 8.67 3.05M1 1L23 23")
}

/** Feather "volume-2". */
val FeatherVolume: ImageVector = feather("volume") {
    strokeSvg("M11 5L6 9H2V15H6L11 19ZM15.54 8.46A5 5 0 0 1 15.54 15.53M19.07 4.93A10 10 0 0 1 19.07 19.07")
}

/** Feather "image". */
val FeatherImage: ImageVector = feather("image") {
    strokeSvg("M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3ZM10 8.5A1.5 1.5 0 1 1 7 8.5A1.5 1.5 0 1 1 10 8.5ZM21 15L16 10L5 21")
}

/** Feather "layers". */
val FeatherLayers: ImageVector = feather("layers") { strokeSvg("M12 2L2 7L12 12L22 7ZM2 17L12 22L22 17M2 12L12 17L22 12") }

/** Feather "copy". */
val FeatherCopy: ImageVector = feather("copy") {
    strokeSvg("M11 9H20A2 2 0 0 1 22 11V20A2 2 0 0 1 20 22H11A2 2 0 0 1 9 20V11A2 2 0 0 1 11 9ZM5 15H4A2 2 0 0 1 2 13V4A2 2 0 0 1 4 2H13A2 2 0 0 1 15 4V5")
}

/** Feather "file-text". */
val FeatherFile: ImageVector = feather("file") { strokeSvg("M14 2H6A2 2 0 0 0 4 4V20A2 2 0 0 0 6 22H18A2 2 0 0 0 20 20V8ZM14 2V8H20M16 13H8M16 17H8") }

/** Feather "eye". */
val FeatherEye: ImageVector = feather("eye") { strokeSvg("M1 12S5 4 12 4S23 12 23 12S19 20 12 20S1 12 1 12ZM15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12Z") }

/** Feather "lock". */
val FeatherLock: ImageVector = feather("lock") {
    strokeSvg("M5 11H19A2 2 0 0 1 21 13V20A2 2 0 0 1 19 22H5A2 2 0 0 1 3 20V13A2 2 0 0 1 5 11ZM7 11V7A5 5 0 0 1 17 7V11")
}

/** Feather "play" and "pause". */
val FeatherPlay: ImageVector = feather("play") { strokeSvg("M6 3L20 12L6 21Z") }
val FeatherPause: ImageVector = feather("pause") { strokeSvg("M7 4V20M17 4V20") }

/** Feather "bar-chart". */
val FeatherChart: ImageVector = feather("chart") { strokeSvg("M12 20V10M18 20V4M6 20V16") }

/** The corners of a code to scan. */
val FeatherScan: ImageVector = feather("scan") { strokeSvg("M3 8V5A2 2 0 0 1 5 3H8M16 3H19A2 2 0 0 1 21 5V8M21 16V19A2 2 0 0 1 19 21H16M8 21H5A2 2 0 0 1 3 19V16M7 12H17") }
