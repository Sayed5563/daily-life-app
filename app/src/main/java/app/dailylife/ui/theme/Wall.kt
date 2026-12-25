package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color

/** What stands behind a ringing alarm. The same by day and by night: it is always a dark room with one light in it. */
object Wall {
    val Room = Color(0xFF07080F)
    /** The sun coming up, from its middle to the edge of its light. */
    val Sun = listOf(Color(0xFFFFC36B), Color(0xFFFF8A4A), Color(0xFFD9455A), Color(0xFF5A2560), Color(0xFF1A1433))
    val Ink = listOf(Color(0xFF07080F), Color(0xFF10141F))
    val Dawn = listOf(Color(0xFF1C0B3A), Color(0xFF2B1055), Color(0xFF7597DE))
    val Ember = listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))
    val Bloom = listOf(Color(0xFF241536), Color(0xFF42275A), Color(0xFF734B6D))
    val Forest = listOf(Color(0xFF061F1A), Color(0xFF0B3D2E), Color(0xFF1D7A5C))
    val Tide = listOf(Color(0xFF061526), Color(0xFF0A2540), Color(0xFF1C7FB8))
    val AuroraGreen = Color(0xFF2CE5A7)
    val AuroraBlue = Color(0xFF3C6DF0)
    val AuroraPink = Color(0xFFB04BE0)
    val NebulaRose = Color(0xFFE0457B)
    val NebulaViolet = Color(0xFF6A3DE8)

    val Amber = Color(0xFFFF9A5E)
    val Blue = Color(0xFF7DB0FF)
    val Purple = Color(0xFFBBA2FF)
    val Green = Color(0xFF55D69A)

    /** Over a photo, so the time can be read on any picture. */
    val Shade = Color(0x99000000)
    val OnStop = Color(0xFF14100D)
}
