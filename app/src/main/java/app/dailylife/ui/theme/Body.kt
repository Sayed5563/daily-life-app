package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color

/** The man who shows the exercises. The same in every design; clothes and hair are lighter on a dark page. */
object BodyColours {
    val skin = Color(0xFFE0AE8A)
    val skinFar = Color(0xFFC08F6E)
    val hair: Color get() = pick(Color(0xFF3A2C25), Color(0xFF6B5142))
    val shirt: Color get() = pick(Color(0xFF8FA6C4), Color(0xFF9DB3D0))
    val shirtFar: Color get() = pick(Color(0xFF7389A6), Color(0xFF7F95B2))
    val shorts: Color get() = pick(Color(0xFF34425A), Color(0xFF5A6A86))
    val shortsFar: Color get() = pick(Color(0xFF283449), Color(0xFF46546D))
    val shoe: Color get() = pick(Color(0xFF34425A), Color(0xFF5A6A86))
    val sole = Color(0xFFF4F6F9)
    /** What works in this exercise. */
    val muscle = Color(0xFFF4511E)
}
