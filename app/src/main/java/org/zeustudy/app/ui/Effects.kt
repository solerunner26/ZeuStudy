package org.zeustudy.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Motion and depth for ZeuStudy. Rules that keep it smooth on entry-level phones (Moto g35 class):
 * no blur, no per-frame recomposition (animated values are read in draw or layer blocks only),
 * one offscreen layer per 3D icon, and everything respects the system "remove animations" setting.
 */

// ---------------------------------------------------------------- icons

/**
 * A quiet icon tile: a soft brand-tinted rounded square with a line icon in the brand colour.
 * [tone] is kept for call sites: "grey" draws a faint, not-yet-earned tile; "gold" uses the muted medal gold;
 * every other tone is the brand colour (one-colour rule). [shine] gives a small, gentle pop when it changes.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun Icon3D(icon: ImageVector, tone: String, size: Dp = 48.dp, modifier: Modifier = Modifier, shine: Any? = null, glare: Boolean = true) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    val pop = remember { Animatable(1f) }
    val first = remember { shine }
    LaunchedEffect(shine) {
        if (shine == null || reduce || shine == first) return@LaunchedEffect
        pop.snapTo(0.9f); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    val (bg, fg) = when (tone) {
        "grey" -> z.greySoft to z.muted.copy(alpha = 0.6f)
        "gold" -> z.gold.copy(alpha = if (z.dark) 0.18f else 0.14f) to z.gold
        else -> z.accentSoft to z.accentInk
    }
    Box(modifier.size(size).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        .clip(RoundedCornerShape(size * 0.32f)).background(bg), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.54f))
    }
}

/** Subject glyphs from the catalog mapped to Phosphor icons; null keeps the text glyph for unknown subjects. */
fun subjectIcon(glyph: String): ImageVector? = when (glyph) {
    "Aa" -> Ph.TextAa; "%" -> Ph.Percent; "▥" -> Ph.ChartBar; "⇄" -> Ph.PuzzlePiece; "◎" -> Ph.Globe; "✦" -> Ph.Lightbulb
    "❀" -> Ph.Plant; "✚" -> Ph.ShieldCheck; "◒" -> Ph.Shovel; "✿" -> Ph.Flower; "₹" -> Ph.UsersThree; "⚗" -> Ph.Flask
    else -> null
}

// ---------------------------------------------------------------- touch

/** Spring "squish" on press: scale to [to] and bounce back. Read in the layer phase, so no recomposition. */
fun Modifier.squish(source: InteractionSource, enabled: Boolean = true, to: Float = 0.95f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && enabled) to else 1f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow), label = "squish")
    graphicsLayer { scaleX = s; scaleY = s }
}

/** Haptics named by meaning, so screens do not pick raw types. */
class Haptics(private val f: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    fun tap() = f.performHapticFeedback(HapticFeedbackType.SegmentTick)
    fun tick() = f.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    fun success() = f.performHapticFeedback(HapticFeedbackType.Confirm)
    fun miss() = f.performHapticFeedback(HapticFeedbackType.Reject)
}

@Composable
fun rememberHaptics(): Haptics { val f = LocalHapticFeedback.current; return remember(f) { Haptics(f) } }

// ---------------------------------------------------------------- entrance

/** Counts cards on one screen so they can cascade in. Provided by ScreenColumn. */
class Stagger { private var n = 0; fun next() = n++ }
val LocalStagger = staticCompositionLocalOf<Stagger?> { null }

/** Fade in and rise 12dp, 40ms after the previous item (first 8 items only; later ones appear at once). */
fun Modifier.enter(index: Int): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce || index > 8) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) { delay(40L * index); a.animateTo(1f, tween(320, easing = LinearOutSlowInEasing)) } }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 12.dp.toPx() }
}

// ---------------------------------------------------------------- numbers

/** Odometer digits: each digit rolls up when the value grows and down when it falls. Tabular figures avoid jitter. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val text = value.toString()
    val reduce = LocalReduceMotion.current
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(ch, transitionSpec = {
                    if (reduce) EnterTransition.None togetherWith ExitTransition.None
                    else {
                        val up = targetState > initialState
                        (slideInVertically(tween(260)) { if (up) it else -it } + fadeIn(tween(260))) togetherWith
                            (slideOutVertically(tween(260)) { if (up) -it else it } + fadeOut(tween(200))) using SizeTransform(clip = true)
                    }
                }, label = "digit") { c -> Text(c.toString(), style = style.copy(fontFeatureSettings = "tnum"), color = color) }
            }
        }
    }
}

// ---------------------------------------------------------------- goal

/**
 * Daily goal as liquid in a round glass: the level rises with minutes studied, a slow wave moves on top,
 * and while the goal is open a soft glow breathes behind it on a 4-second rhythm.
 */
@Composable
fun LiquidGoal(fraction: Float, size: Dp, color: Color, back: Color, glass: Color, breathe: Boolean,
               content: @Composable BoxScope.() -> Unit) {
    val reduce = LocalReduceMotion.current
    val level by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduce) tween(0) else tween(900, easing = FastOutSlowInEasing), label = "level")
    val inf = rememberInfiniteTransition(label = "liquid")
    val phase = inf.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "wave")
    val breath = inf.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val path = remember { Path() }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width; val h = this.size.height
            val b = if (breathe && !reduce) breath.value else 0f
            if (breathe) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.10f + 0.18f * b), Color.Transparent),
                center = center, radius = w * (0.62f + 0.1f * b)), radius = w * (0.62f + 0.1f * b))
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, w, h)) }
            drawCircle(glass)
            clipPath(circle) {
                val ph = if (reduce) 0f else phase.value
                val amp = if (level <= 0f || level >= 1f) 0f else h * 0.035f
                for ((c, shift) in listOf(back to PI.toFloat(), color to 0f)) {
                    val y0 = h * (1f - level) + if (shift == 0f) 0f else h * 0.02f
                    path.reset(); path.moveTo(0f, h)
                    var x = 0f
                    while (x <= w) { path.lineTo(x, y0 + amp * sin(2f * PI.toFloat() * x / w * 1.3f + ph + shift)); x += 6f }
                    path.lineTo(w, h); path.close()
                    drawPath(path, c)
                }
                drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), endY = h * 0.5f),
                    topLeft = Offset(w * 0.18f, h * 0.06f), size = Size(w * 0.64f, h * 0.36f))
            }
            drawCircle(color.copy(alpha = 0.35f), style = Stroke(2.dp.toPx()))
        }
        content()
    }
}

// ---------------------------------------------------------------- rewards

private class Bit(val x: Float, val vx: Float, val vy: Float, val spin: Float, val color: Color, val w: Float, val round: Boolean)

/** A 1.2-second confetti burst whenever [burst] increases. Only for real milestones. */
@Composable
fun ConfettiBurst(burst: Int, modifier: Modifier = Modifier) {
    if (burst <= 0 || LocalReduceMotion.current) return
    val haptics = rememberHaptics()
    val p = remember(burst) { Animatable(0f) }
    val bits = remember(burst) {
        // Calm: fewer pieces, brand teal shades and a little muted gold.
        val colors = listOf(Color(0xFF0F6B66), Color(0xFF5CC0B8), Color(0xFFA9DAD5), Color(0xFFB8913A))
        List(36) {
            val a = (-PI / 2 + (Random.nextFloat() - 0.5f) * 1.9f).toFloat()
            val speed = 900f + Random.nextFloat() * 900f
            Bit(0.5f + (Random.nextFloat() - 0.5f) * 0.25f, cos(a) * speed, sin(a) * speed, Random.nextFloat() * 720f - 360f,
                colors[it % colors.size], 7f + Random.nextFloat() * 8f, Random.nextBoolean())
        }
    }
    LaunchedEffect(burst) { haptics.success(); p.animateTo(1f, tween(1200, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val t = p.value * 1.2f
        if (p.value >= 1f) return@Canvas
        val alpha = 1f - p.value * p.value * p.value
        for (b in bits) {
            val x = b.x * size.width + b.vx * t
            val y = size.height * 0.38f + b.vy * t + 0.5f * 2200f * t * t
            rotate(b.spin * t, Offset(x, y)) {
                if (b.round) drawCircle(b.color.copy(alpha = alpha), b.w / 2, Offset(x, y))
                else drawRect(b.color.copy(alpha = alpha), Offset(x - b.w / 2, y - b.w / 4), Size(b.w, b.w / 2))
            }
        }
    }
}

// ---------------------------------------------------------------- loading

/** Placeholder block with a moving sheen, shaped like the content that is loading. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, height: Dp = 16.dp) {
    val z = LocalZeu.current
    val shift = rememberInfiniteTransition(label = "sheen").animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    Box(modifier.height(height).clip(RoundedCornerShape(height / 2)).drawBehind {
        drawRect(z.greySoft)
        val x = size.width * shift.value
        drawRect(Brush.linearGradient(listOf(Color.Transparent, z.card.copy(alpha = 0.7f), Color.Transparent),
            start = Offset(x - size.width * 0.4f, 0f), end = Offset(x, size.height)))
    })
}

@Composable
fun SkeletonCard(lines: Int = 3, media: Boolean = false) {
    ClayCard {
        if (media) Skeleton(Modifier.fillMaxWidth(), 180.dp)
        Skeleton(Modifier.fillMaxWidth(0.5f), 22.dp)
        repeat(lines) { Skeleton(Modifier.fillMaxWidth(if (it == lines - 1) 0.7f else 1f)) }
    }
}
