package org.zeustudy.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---------- icons (stroke paths from the design canvas) ----------
private val iconCache = HashMap<String, ImageVector>()
fun icon(vararg paths: String): ImageVector = iconCache.getOrPut(paths.joinToString("|")) {
    val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    for (d in paths) b.addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    b.build()
}

object Icons {
    val today = icon("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z", "M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4")
    val learn = icon("M3 5.5C5.5 4 9 4 12 6c3-2 6.5-2 9-.5V19c-2.5-1.5-6-1.5-9 .5-3-2-6.5-2-9-.5z", "M12 6v13.5")
    val progress = icon("M5 20v-6M12 20V9M19 20V4")
    val me = icon("M12 4.5a4 4 0 1 0 0 8 4 4 0 0 0 0-8z", "M4.5 20.5c1.2-3.6 4-5.5 7.5-5.5s6.3 1.9 7.5 5.5")
    val back = icon("M15 5l-7 7 7 7")
    val close = icon("M6 6l12 12M18 6L6 18")
    val check = icon("M5 12.5l4.5 4.5L19 7.5")
    val cross = icon("M7 7l10 10M17 7L7 17")
    val flag = icon("M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z", "M4 22v-7")
    val review = icon("M3 12a9 9 0 1 0 3-6.7L3 8", "M3 3v5h5")
    val bolt = icon("M13 3L5 14h6l-1 7 8-11h-6z")
    val bulb = icon("M9 18h6M10 21h4", "M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z")
    val sync = icon("M20 11a8 8 0 0 0-14-5l-2 2M4 13a8 8 0 0 0 14 5l2-2M4 4v4h4M20 20v-4h-4")
    val saved = icon("M6 4h9l3 3v13H6zM9 4v5h6")
    val warn = icon("M12 8v5M12 16.5v.01", "M10.3 3.9 2.5 18a2 2 0 0 0 1.7 3h15.6a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z")
    val offline = icon("M2 8.5a15 15 0 0 1 20 0M5.5 12a10 10 0 0 1 13 0M12 19h.01M3 3l18 18")
    val chevron = icon("M9 5l7 7-7 7")
    val timer = icon("M12 8v5l3 2", "M12 4a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM9 2h6")
    val trophy = icon("M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0z", "M17 5h3v2a3 3 0 0 1-3 3M7 5H4v2a3 3 0 0 0 3 3")
    val mail = icon("M4 6h16v12H4z", "M4 7l8 6 8-6")
    val lang = icon("M4 5h9M8.5 3v2M6 5c.5 3 2.5 5.5 5 7M11 5c-.6 3.5-3 6.5-7 8", "M13 20l3.5-9 3.5 9M14.2 17h4.6")
}

// ---------- layout ----------
@Composable
fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val z = LocalZeu.current
    CompositionLocalProvider(LocalStagger provides remember { Stagger() }) {
        Column(modifier.fillMaxSize().background(z.bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

@Composable
fun H1(text: String, modifier: Modifier = Modifier) =
    Text(text, style = Type.display, color = LocalZeu.current.ink, modifier = modifier.semantics { heading() })

@Composable
fun H2(text: String, modifier: Modifier = Modifier) =
    Text(text, style = Type.title, color = LocalZeu.current.ink, modifier = modifier.semantics { heading() })

@Composable fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, style = Type.small, color = LocalZeu.current.muted, modifier = modifier)
@Composable fun Body(text: String, modifier: Modifier = Modifier) = Text(text, style = Type.body, color = LocalZeu.current.ink, modifier = modifier)

// ---------- clay surfaces ----------
fun Modifier.clay(z: Zeu, radius: Dp = 24.dp, fill: Color = z.card, raised: Boolean = true): Modifier {
    val shape = RoundedCornerShape(radius)
    // A soft, neutral lift in light mode and a hairline border in dark mode. No coloured shadows.
    val base = if (raised && !z.dark) this.shadow(6.dp, shape, ambientColor = Color(0x14103A37), spotColor = Color(0x1A103A37)) else this
    return base.clip(shape).background(fill).then(if (z.dark) Modifier.border(1.dp, z.line, shape) else Modifier)
}

@Composable
fun ClayCard(modifier: Modifier = Modifier, fill: Color? = null, onClick: (() -> Unit)? = null, label: String? = null,
             content: @Composable ColumnScope.() -> Unit) {
    val z = LocalZeu.current
    val source = remember { MutableInteractionSource() }
    val stagger = LocalStagger.current
    val index = remember { stagger?.next() ?: -1 }
    val haptics = rememberHaptics()
    var m = modifier.then(if (index >= 0) Modifier.enter(index) else Modifier).fillMaxWidth()
        .squish(source, enabled = onClick != null, to = 0.97f).clay(z, fill = fill ?: z.card)
    if (onClick != null) m = m.clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = label) { haptics.tap(); onClick() }
    Column(m.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

enum class BtnKind { PRIMARY, SECONDARY, TEXT, DANGER }

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.PRIMARY, enabled: Boolean = true,
        leading: ImageVector? = null, onClick: () -> Unit) {
    val z = LocalZeu.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = rememberHaptics()
    val (bg, fg) = when (kind) {
        BtnKind.PRIMARY -> z.accent to z.onAccent
        BtnKind.SECONDARY -> z.accentSoft to z.accentInk
        BtnKind.TEXT -> Color.Transparent to z.accentInk
        BtnKind.DANGER -> z.badSoft to z.bad
    }
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.heightIn(min = if (kind == BtnKind.TEXT) 48.dp else 56.dp)
        .squish(source, enabled).graphicsLayer { alpha = if (enabled) 1f else 0.45f }
        .then(if (kind == BtnKind.PRIMARY && !z.dark) Modifier.shadow(if (pressed) 1.dp else 4.dp, shape, spotColor = z.accent.copy(alpha = 0.5f)) else Modifier)
        .clip(shape).background(bg)
        .clickable(enabled = enabled, interactionSource = source, indication = null, role = Role.Button) {
            if (kind == BtnKind.PRIMARY) haptics.tap(); onClick()
        }
        .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Icon(leading, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = Type.bodyStrong, color = fg, textAlign = TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, fg: Color, bg: Color, leading: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Icon(leading, null, tint = fg, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, style = Type.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val z = LocalZeu.current
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.heightIn(min = 48.dp).clip(shape).background(if (selected) z.accentSoft else z.card)
        .border(2.dp, if (selected) z.accent else z.line, shape)
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(text, style = Type.bodyStrong, color = if (selected) z.accentInk else z.ink, maxLines = 2, textAlign = TextAlign.Center)
    }
}

enum class OptState { IDLE, SELECTED, CORRECT, WRONG, DIM }

@Composable
fun OptionRow(text: String, state: OptState, enabled: Boolean, onClick: () -> Unit) {
    val z = LocalZeu.current
    val shape = RoundedCornerShape(18.dp)
    val (bg, border) = when (state) {
        OptState.SELECTED -> z.accentSoft to z.accent
        OptState.CORRECT -> z.okSoft to z.ok
        OptState.WRONG -> z.badSoft to z.bad
        OptState.DIM -> z.card to z.line
        OptState.IDLE -> z.card to z.line
    }
    val status = when (state) { OptState.CORRECT -> tr("सही उत्तर", "correct answer"); OptState.WRONG -> tr("आपका उत्तर, गलत", "your answer, wrong"); else -> "" }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(bg).border(2.dp, border, shape)
        .selectable(state == OptState.SELECTED, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .semantics { if (status.isNotEmpty()) stateDescription = status }
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, if (state == OptState.IDLE || state == OptState.DIM) z.line else border, CircleShape)
            .background(if (state == OptState.SELECTED || state == OptState.CORRECT || state == OptState.WRONG) border else Color.Transparent),
            contentAlignment = Alignment.Center) {
            when (state) {
                OptState.CORRECT -> Icon(Icons.check, null, tint = z.card, modifier = Modifier.size(16.dp))
                OptState.WRONG -> Icon(Icons.cross, null, tint = z.card, modifier = Modifier.size(16.dp))
                OptState.SELECTED -> Box(Modifier.size(8.dp).clip(CircleShape).background(z.card))
                else -> {}
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = Type.body, color = if (state == OptState.DIM) z.muted else z.ink)
    }
}

@Composable
fun Ring(fraction: Float, size: Dp, stroke: Dp, color: Color, track: Color, second: Float = 0f, secondColor: Color = color,
         content: @Composable BoxScope.() -> Unit = {}) {
    val reduce = LocalReduceMotion.current
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduce) tween(0) else tween(700), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            drawArc(color, -90f, 360f * f, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            if (second > 0f) drawArc(secondColor, -90f + 360f * f, 360f * second.coerceAtMost(1f - f), false, Offset(inset, inset), arc,
                style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun StepBar(step: Int, total: Int, modifier: Modifier = Modifier) {
    val z = LocalZeu.current
    Row(modifier.semantics { contentDescription = "$step / $total" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { i -> Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i < step) z.accent else z.line)) }
    }
}

@Composable
fun Glyph(glyph: String, tone: String, size: Dp = 48.dp) {
    val z = LocalZeu.current
    subjectIcon(glyph)?.let { Icon3D(it, tone, size); return }
    val (bg, fg) = toneColors(tone, z.dark)
    Box(Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(glyph, style = Type.title, color = fg)
    }
}

@Composable
fun TopBar(onBack: (() -> Unit)?, title: String? = null, backLabel: String = tr("वापस", "Back"), actions: @Composable RowScope.() -> Unit = {}) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = backLabel, onClick = onBack)
            .semantics { contentDescription = backLabel }, contentAlignment = Alignment.Center) { Icon(Icons.back, null, tint = z.ink) }
        if (title != null) Text(title, style = Type.heading, color = z.ink, modifier = Modifier.weight(1f).padding(start = 4.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis) else Spacer(Modifier.weight(1f))
        actions()
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val z = LocalZeu.current
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, null, tint = z.ink) }
}

@Composable
fun LangToggle(onClick: () -> Unit) {
    val z = LocalZeu.current
    val label = tr("English में देखें", "Explain in Hindi")
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(z.accentSoft)
        .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(tr("EN", "हिंदी"), style = Type.label, color = z.accentInk)
    }
}

data class Tab(val id: String, val icon: ImageVector, val label: String)

@Composable
fun NavBar(active: String, badges: Set<String> = emptySet(), onSelect: (String) -> Unit) {
    val z = LocalZeu.current
    val haptics = rememberHaptics()
    val tabs = listOf(Tab("today", Ph.Sun, tr("आज", "Today")), Tab("learn", Ph.BookOpen, tr("सीखें", "Learn")),
        Tab("progress", Ph.ChartLineUp, tr("प्रगति", "Progress")), Tab("me", Ph.UserCircle, tr("मैं", "Me")))
    val newLabel = tr("नया", "new")
    val shape = RoundedCornerShape(30.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .shadow(if (z.dark) 0.dp else 6.dp, shape, spotColor = Color(0x33103A37))
        .clip(shape).background(z.card.copy(alpha = 0.96f)).border(1.dp, z.line, shape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { t ->
            val on = t.id == active
            val source = remember { MutableInteractionSource() }
            Row(Modifier.heightIn(min = 52.dp).widthIn(min = 56.dp).squish(source).clip(RoundedCornerShape(26.dp))
                .background(if (on) z.accentSoft else Color.Transparent)
                .selectable(on, interactionSource = source, indication = null, role = Role.Tab) { if (!on) haptics.tap(); onSelect(t.id) }
                .semantics { contentDescription = t.label + if (t.id in badges) ", " + newLabel else "" }
                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Box {
                    Icon(t.icon, null, tint = if (on) z.accentInk else z.muted, modifier = Modifier.size(24.dp))
                    if (t.id in badges) NewBadge(Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-8).dp), small = true)
                }
                AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    Text(t.label, style = Type.label.copy(fontWeight = FontWeight.ExtraBold), color = z.accentInk, maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
fun Bars(values: List<Pair<Float, Float>>, labels: List<String>, max: Float, height: Dp = 96.dp) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth().height(height + 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, (a, b) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.height(height).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
                    val total = ((a + b) / max).coerceIn(0f, 1f)
                    if (a + b <= 0f) Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(z.line))
                    else {
                        Box(Modifier.fillMaxWidth().height(height * total * (b / (a + b))).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(z.own))
                        Box(Modifier.fillMaxWidth().height(height * total * (a / (a + b))).background(z.path))
                    }
                }
                Text(labels.getOrElse(i) { "" }, style = Type.label, color = z.muted, maxLines = 1)
            }
        }
    }
}

@Composable
fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)); Muted(text)
    }
}

// ---------- the one bright colour: NEW ----------

/**
 * Small red "NEW" pill with a soft neon glow that breathes. The glow is drawn as a few widening translucent
 * outlines (no blur) and is read in the draw phase only, so it does not recompose; it holds still when the
 * phone's "remove animations" setting is on.
 */
@Composable
fun NewBadge(modifier: Modifier = Modifier, small: Boolean = false) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    val glow = if (reduce) null else rememberInfiniteTransition(label = "neon")
        .animateFloat(0.35f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "glow")
    val label = tr("नया", "NEW")
    Box(modifier.semantics { contentDescription = label }.drawBehind {
        val g = glow?.value ?: 0.7f
        val r = size.height / 2
        for (i in 1..4) {
            val spread = i * 1.6.dp.toPx() * (0.6f + 0.4f * g)
            drawRoundRect(z.neon.copy(alpha = 0.16f * g / i), topLeft = Offset(-spread, -spread),
                size = Size(size.width + spread * 2, size.height + spread * 2), cornerRadius = CornerRadius(r + spread))
        }
    }.clip(RoundedCornerShape(50)).background(z.neon).padding(horizontal = if (small) 5.dp else 8.dp, vertical = if (small) 0.dp else 2.dp)) {
        Text(label, style = Type.label.copy(fontSize = if (small) 9.sp else 11.sp, lineHeight = if (small) 13.sp else 15.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp), color = Color.White, maxLines = 1)
    }
}

/** Red counter for the bell (unread messages). Hidden at zero. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val z = LocalZeu.current
    Box(modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(RoundedCornerShape(50)).background(z.neon).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center) {
        Text(if (count > 9) "9+" else "$count", style = Type.label.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold),
            color = Color.White)
    }
}
