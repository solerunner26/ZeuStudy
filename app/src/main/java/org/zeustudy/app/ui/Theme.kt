package org.zeustudy.app.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.zeustudy.app.R

/**
 * One calm brand colour (deep teal) on white and soft greys. "ok" is the brand itself, "warn" is a quiet grey,
 * and "bad" is a muted brick used only for wrong answers and sign-out. The only bright colour in the app is [neon],
 * the red of the "NEW" badge. [gold] is a muted medal gold for earned milestones on the trophy shelf.
 */
@Immutable
data class Zeu(
    val dark: Boolean,
    val bg: Color, val card: Color, val ink: Color, val muted: Color, val line: Color,
    val accent: Color, val accentInk: Color, val accentSoft: Color, val onAccent: Color,
    val ok: Color, val okSoft: Color, val warn: Color, val warnSoft: Color, val bad: Color, val badSoft: Color, val greySoft: Color,
    val path: Color, val own: Color,
    val neon: Color = Color(0xFFFF2D55), val gold: Color = Color(0xFFB8913A), val wood: Color = Color(0xFFD9CBB4),
)

val LightZeu = Zeu(false,
    bg = Color(0xFFF4F7F7), card = Color.White, ink = Color(0xFF142321), muted = Color(0xFF5A6B69), line = Color(0xFFDCE4E3),
    accent = Color(0xFF0F6B66), accentInk = Color(0xFF0B524E), accentSoft = Color(0xFFDDEFED), onAccent = Color.White,
    ok = Color(0xFF0F6B66), okSoft = Color(0xFFDDEFED), warn = Color(0xFF4F5F5D), warnSoft = Color(0xFFEAEFEE),
    bad = Color(0xFF9A3F3A), badSoft = Color(0xFFF6E7E5), greySoft = Color(0xFFEBF0EF),
    path = Color(0xFF0F6B66), own = Color(0xFF7DB9B4),
    gold = Color(0xFFB8913A), wood = Color(0xFFDCCFB9))

val DarkZeu = Zeu(true,
    bg = Color(0xFF0D1514), card = Color(0xFF15201F), ink = Color(0xFFE6EEED), muted = Color(0xFF9BAEAB), line = Color(0xFF283735),
    accent = Color(0xFF5CC0B8), accentInk = Color(0xFF8ED6CF), accentSoft = Color(0xFF173533), onAccent = Color(0xFF062220),
    ok = Color(0xFF8ED6CF), okSoft = Color(0xFF173533), warn = Color(0xFFB3C2C0), warnSoft = Color(0xFF1E2A29),
    bad = Color(0xFFE3A49E), badSoft = Color(0xFF3A2220), greySoft = Color(0xFF1D2928),
    path = Color(0xFF5CC0B8), own = Color(0xFF2F6E69),
    neon = Color(0xFFFF3B5F), gold = Color(0xFFD2B46E), wood = Color(0xFF3B3226))

/** Subjects no longer get their own colours: every subject tile uses the brand tint (one-colour rule). */
@Suppress("UNUSED_PARAMETER")
fun toneColors(tone: String, dark: Boolean): Pair<Color, Color> = (if (dark) DarkZeu else LightZeu).let { it.accentSoft to it.accentInk }

val LocalZeu = staticCompositionLocalOf { LightZeu }
val LocalHindi = compositionLocalOf { true }
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Every call site passes Hindi first, then English: tr("नमस्ते", "Hi"). */
@Composable fun tr(hi: String, en: String) = if (LocalHindi.current) hi else en

val Baloo = FontFamily(
    Font(R.font.baloo2, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.baloo2, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.baloo2, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)

/** Big, airy type: Devanagari needs taller lines than Latin, so line heights are generous everywhere. */
object Type {
    val display = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp)
    val title = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 30.sp)
    val heading = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 26.sp)
    val bodyStrong = TextStyle(fontSize = 17.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val label = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val eyebrow = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
    val sentence = TextStyle(fontSize = 20.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun ZeuTheme(choice: String, hindi: Boolean, content: @Composable () -> Unit) {
    val dark = when (choice) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val z = if (dark) DarkZeu else LightZeu
    val ctx = LocalContext.current
    val reduce = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val scheme = if (dark) darkColorScheme(primary = z.accent, onPrimary = z.onAccent, background = z.bg, surface = z.card,
        onSurface = z.ink, onBackground = z.ink, outline = z.line, error = z.bad)
    else lightColorScheme(primary = z.accent, onPrimary = z.onAccent, background = z.bg, surface = z.card,
        onSurface = z.ink, onBackground = z.ink, outline = z.line, error = z.bad)
    CompositionLocalProvider(LocalZeu provides z, LocalHindi provides hindi, LocalReduceMotion provides reduce) {
        MaterialTheme(colorScheme = scheme, typography = Typography(bodyLarge = Type.body, bodyMedium = Type.small), content = content)
    }
}
