package org.zeustudy.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private val lineCache = HashMap<String, ImageVector>()

/** A simple line icon on a 24 grid with a calm 1.8 stroke. Always tinted by the caller (one colour, no fills). */
fun lineIcon(vararg paths: String): ImageVector = lineCache.getOrPut(paths.joinToString("|")) {
    val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    for (d in paths) b.addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    b.build()
}

private const val RING = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z"

/**
 * The app's icon set: one family of simple line icons, drawn in a single tint. (The names follow the
 * Phosphor icons they replaced, so call sites did not change.)
 */
object Ph {
    val ArrowsClockwise: ImageVector by lazy { lineIcon("M4.5 11a7.5 7.5 0 0 1 13.4-4.1L19.5 9", "M19.5 4v5h-5", "M19.5 13a7.5 7.5 0 0 1-13.4 4.1L4.5 15", "M4.5 20v-5h5") }
    val Bell: ImageVector by lazy { lineIcon("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z", "M10 20.5a2 2 0 0 0 4 0") }
    val BookOpen: ImageVector by lazy { lineIcon("M3 5.5C5.5 4 9 4 12 6c3-2 6.5-2 9-.5V19c-2.5-1.5-6-1.5-9 .5-3-2-6.5-2-9-.5z", "M12 6v13.5") }
    val Brain: ImageVector by lazy { lineIcon("M11.5 5a3 3 0 0 0-5.5 1.5A3 3 0 0 0 4 12a3 3 0 0 0 2 5.2A3 3 0 0 0 11.5 18z",
        "M12.5 5a3 3 0 0 1 5.5 1.5A3 3 0 0 1 20 12a3 3 0 0 1-2 5.2A3 3 0 0 1 12.5 18z") }
    val Calendar: ImageVector by lazy { lineIcon("M4.5 6h15v14h-15z", "M4.5 10h15M8.5 3.5v4M15.5 3.5v4") }
    val Cards: ImageVector by lazy { lineIcon("M4 8.5h12.5V20H4z", "M8 5h12v11.5") }
    val ChartBar: ImageVector by lazy { lineIcon("M4 20h16", "M6.5 20v-6M12 20V9M17.5 20V5") }
    val ChartLineUp: ImageVector by lazy { lineIcon("M4 4v16h16", "M7.5 15l3.5-3.5 3 3 5-6", "M15 8.5h4v4") }
    val Crown: ImageVector by lazy { lineIcon("M3.5 8l4.5 4 4-6.5 4 6.5 4.5-4-2 10.5h-13z") }
    val DownloadSimple: ImageVector by lazy { lineIcon("M12 4v11", "M7.5 10.5L12 15l4.5-4.5", "M5 19.5h14") }
    val Envelope: ImageVector by lazy { lineIcon("M4 6h16v12H4z", "M4 7l8 6 8-6") }
    val Exam: ImageVector by lazy { lineIcon("M6 3.5h12v17l-3-2-3 2-3-2-3 2z", "M9 8h6M9 12h6M9 16h3") }
    val Fire: ImageVector by lazy { lineIcon("M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-3 2-5 3-6 0 2 1 3 2 3 0-3-1-5 1-8z") }
    val Flask: ImageVector by lazy { lineIcon("M9 3.5h6M10 3.5v6l-5 8.7A1.9 1.9 0 0 0 6.7 21h10.6a1.9 1.9 0 0 0 1.7-2.8l-5-8.7v-6", "M7.3 15h9.4") }
    val Flower: ImageVector by lazy { lineIcon("M12 3.5a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "M12 14.5a3 3 0 1 0 0 6 3 3 0 0 0 0-6z",
        "M6.5 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "M17.5 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z") }
    val GameController: ImageVector by lazy { lineIcon("M7.5 7.5h9a4 4 0 0 1 4 3.7l.4 4.8a2.5 2.5 0 0 1-4.4 1.8L14.5 15h-5l-2 2.8a2.5 2.5 0 0 1-4.4-1.8l.4-4.8a4 4 0 0 1 4-3.7z",
        "M8.5 10v3M7 11.5h3", "M15.5 11h.01M17 12.5h.01") }
    val Globe: ImageVector by lazy { lineIcon(RING, "M3 12h18", "M12 3c2.4 2.5 3.5 5.5 3.5 9s-1.1 6.5-3.5 9c-2.4-2.5-3.5-5.5-3.5-9S9.6 5.5 12 3z") }
    val IdCard: ImageVector by lazy { lineIcon("M3.5 5.5h17v13h-17z", "M9 9.5a2 2 0 1 0 0 4 2 2 0 0 0 0-4z", "M6 16.5c.5-1.3 1.6-2 3-2s2.5.7 3 2", "M14.5 10h3.5M14.5 13.5h3.5") }
    val Lightbulb: ImageVector by lazy { lineIcon("M9 18h6M10 21h4", "M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z") }
    val Lightning: ImageVector by lazy { lineIcon("M13 3L5 14h6l-1 7 8-11h-6z") }
    val ListChecks: ImageVector by lazy { lineIcon("M4 6.5l1.5 1.5L8 5.5", "M4 12.5l1.5 1.5L8 11.5", "M4 18.5l1.5 1.5L8 17.5", "M11 7h9M11 13h9M11 19h9") }
    val MapPin: ImageVector by lazy { lineIcon("M12 21s-6.5-5.8-6.5-11a6.5 6.5 0 0 1 13 0c0 5.2-6.5 11-6.5 11z", "M12 7.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z") }
    val Medal: ImageVector by lazy { lineIcon("M8.5 3l3 6.5M15.5 3l-3 6.5", "M12 10a5 5 0 1 0 0 10 5 5 0 0 0 0-10z", "M12 13v4") }
    val Moon: ImageVector by lazy { lineIcon("M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10z") }
    val Percent: ImageVector by lazy { lineIcon("M18.5 5.5l-13 13", "M7 4.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z", "M17 14.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z") }
    val Phone: ImageVector by lazy { lineIcon("M7.5 3h9a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1h-9a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M11 18h2") }
    val Plant: ImageVector by lazy { lineIcon("M12 21v-9", "M12 12C12 7.5 8.5 5 4 5c0 4.5 3.5 7 8 7z", "M12 14.5c0-4 3-7 8-7 0 4.5-3 7-8 7z") }
    val PlayCircle: ImageVector by lazy { lineIcon(RING, "M10 8.5v7l6-3.5z") }
    val PuzzlePiece: ImageVector by lazy { lineIcon("M5 8h4a2 2 0 1 1 4 0h4v4a2 2 0 1 1 0 4v4H5v-4a2 2 0 1 0 0-4z") }
    val Question: ImageVector by lazy { lineIcon(RING, "M9.5 9.5a2.5 2.5 0 1 1 3.4 2.3c-.6.3-.9.8-.9 1.5v.4", "M12 16.8h.01") }
    val Rocket: ImageVector by lazy { lineIcon("M9.5 14.5l-2-2C9 8 13 4.5 19.5 4.5 19.5 11 16 15 11.5 16.5z", "M14.5 9.5h.01", "M7.5 15.5c-1.8.5-3 2.3-3 4 1.7 0 3.5-1.2 4-3") }
    val ShieldCheck: ImageVector by lazy { lineIcon("M12 3l7.5 3v5.5c0 4.8-3.2 8.2-7.5 9.5-4.3-1.3-7.5-4.7-7.5-9.5V6z", "M8.8 12l2.2 2.2 4.2-4.2") }
    val Shovel: ImageVector by lazy { lineIcon("M14 10l5.5-5.5M17 3l4 4", "M14 10l-4-4-5.5 5.5V19.5H12.5L18 14z") }
    val Sparkle: ImageVector by lazy { lineIcon("M11 4l1.7 4.8L17.5 10.5l-4.8 1.7L11 17l-1.7-4.8L4.5 10.5l4.8-1.7z", "M18.5 15v5M16 17.5h5") }
    val Star: ImageVector by lazy { lineIcon("M12 3.5l2.6 5.4 5.9.8-4.3 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8-4.3-4.1 5.9-.8z") }
    val Sun: ImageVector by lazy { lineIcon("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z", "M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4") }
    val Target: ImageVector by lazy { lineIcon(RING, "M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10z", "M12 11a1 1 0 1 0 0 2 1 1 0 0 0 0-2z") }
    val TextAa: ImageVector by lazy { lineIcon("M3 18.5l5-12 5 12M4.8 14.2h6.4", "M17.5 11a2.8 2.8 0 1 0 0 5.6 2.8 2.8 0 0 0 0-5.6z", "M20.3 10.5v8") }
    val Timer: ImageVector by lazy { lineIcon("M12 9v4.5l2.5 1.5", "M12 4.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM9.5 2.5h5") }
    val Trophy: ImageVector by lazy { lineIcon("M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0z", "M17 5h3v2a3 3 0 0 1-3 3M7 5H4v2a3 3 0 0 0 3 3") }
    val UserCircle: ImageVector by lazy { lineIcon(RING, "M12 7.5a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "M6.3 18.3c1.3-1.9 3.3-2.9 5.7-2.9s4.4 1 5.7 2.9") }
    val UsersThree: ImageVector by lazy { lineIcon("M12 8a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "M7 20c.6-2.7 2.6-4.3 5-4.3s4.4 1.6 5 4.3",
        "M5.5 6.5a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM18.5 6.5a2 2 0 1 0 0 4 2 2 0 0 0 0-4z", "M2.5 16c.4-1.8 1.6-3 3-3M21.5 16c-.4-1.8-1.6-3-3-3") }
    val YoutubeLogo: ImageVector by lazy { lineIcon("M6.5 5h11A3.5 3.5 0 0 1 21 8.5v7a3.5 3.5 0 0 1-3.5 3.5h-11A3.5 3.5 0 0 1 3 15.5v-7A3.5 3.5 0 0 1 6.5 5z", "M10 9.5v5l4.5-2.5z") }
}
