package org.zeustudy.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.zeustudy.app.AppModel

private fun milestoneIcon(id: String): ImageVector = when (id.substringBefore('_')) {
    "streak" -> Ph.Fire; "mock" -> Ph.Exam; "cleared", "three" -> Ph.Star; "learned" -> Ph.Lightbulb; "extra" -> Ph.Rocket
    else -> Ph.Medal
}

/**
 * One medal: a muted-gold disc on a brand-coloured ribbon with the milestone's line icon. Not earned yet:
 * a faint dashed outline in its slot, so the empty places invite filling.
 */
@Composable
private fun Medal(id: String, earned: Boolean, size: Dp) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    val settle = remember { Animatable(if (earned && !reduce) 0.7f else 1f) }
    LaunchedEffect(Unit) { if (settle.value < 1f) settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
    Box(Modifier.size(size).graphicsLayer { scaleX = settle.value; scaleY = settle.value }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width; val h = this.size.height
            val r = w * 0.32f
            val c = Offset(w / 2, h * 0.6f)
            val ribbon = w * 0.09f
            if (earned) {
                drawLine(z.accent, Offset(w * 0.34f, 0f), Offset(c.x - r * 0.25f, c.y - r * 0.8f), ribbon, StrokeCap.Round)
                drawLine(z.accentInk, Offset(w * 0.66f, 0f), Offset(c.x + r * 0.25f, c.y - r * 0.8f), ribbon, StrokeCap.Round)
                drawCircle(z.gold, r, c)
                drawCircle(z.card.copy(alpha = 0.45f), r * 0.78f, c, style = Stroke(w * 0.025f))
            } else {
                val dash = PathEffect.dashPathEffect(floatArrayOf(w * 0.05f, w * 0.05f))
                drawLine(z.line, Offset(w * 0.34f, 0f), Offset(c.x - r * 0.25f, c.y - r * 0.8f), w * 0.03f, StrokeCap.Round, dash)
                drawLine(z.line, Offset(w * 0.66f, 0f), Offset(c.x + r * 0.25f, c.y - r * 0.8f), w * 0.03f, StrokeCap.Round, dash)
                drawCircle(z.line, r, c, style = Stroke(w * 0.03f, pathEffect = dash))
            }
        }
        Icon(milestoneIcon(id), null, tint = if (earned) z.card else z.line,
            modifier = Modifier.padding(top = size * 0.2f).size(size * 0.3f))
    }
}

/** One wooden-looking plank under a row of slots. */
@Composable
private fun Plank() {
    val z = LocalZeu.current
    Column {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(3.dp)).background(z.wood))
        Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(4.dp).background(z.wood.copy(alpha = 0.45f)))
    }
}

/** The cupboard: every milestone has a fixed slot; earned ones hold a medal, the rest are faint outlines. */
@Composable
fun TrophyShelf(badges: Map<String, String>, perShelf: Int = 3, showLabels: Boolean = true, items: List<Milestone> = MILESTONES) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(z.wood.copy(alpha = if (z.dark) 0.55f else 0.5f))
        .padding(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(z.greySoft).padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items.chunked(perShelf).forEach { row ->
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        row.forEach { m ->
                            val day = badges[m.id]
                            val name = if (hi) m.hi else m.en
                            val spoken = name + if (day != null) tr(", मिला $day", ", earned $day") else tr(", अभी बाकी", ", not yet")
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
                                if (showLabels) {
                                    Text(name, style = Type.label, color = if (day != null) z.ink else z.muted, textAlign = TextAlign.Center,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 36.dp))
                                    Spacer(Modifier.height(4.dp))
                                }
                                Medal(m.id, day != null, 56.dp)
                            }
                        }
                        repeat(perShelf - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Plank()
                }
            }
        }
    }
}

@Composable
fun MilestonesScreen(model: AppModel, back: () -> Unit) {
    val z = LocalZeu.current
    val badges = remember(model.version) { model.store.badges() }
    val earned = MILESTONES.count { it.id in badges }
    ScreenColumn {
        TopBar(back, tr("माइलस्टोन", "Milestones"))
        Text(tr("आपकी ट्रॉफ़ी अलमारी", "Your trophy shelf"), style = Type.title, color = z.ink)
        Muted(tr("${MILESTONES.size} में से $earned मिले। हर खाली जगह एक अगला लक्ष्य है।",
            "$earned of ${MILESTONES.size} earned. Every empty place is a next goal."))
        LinearProgressIndicator(progress = { earned / MILESTONES.size.toFloat() }, Modifier.fillMaxWidth(),
            color = z.accent, trackColor = z.greySoft, drawStopIndicator = {})
        TrophyShelf(badges)
        Muted(tr("एक दिन छूटने पर भी आपके मेडल सुरक्षित रहते हैं।", "Miss a day and your medals stay yours."))
    }
}

/** Compact shelf for the Me tab: the latest medals plus empty slots, opening the full cupboard. */
@Composable
fun TrophyShelfCard(model: AppModel, go: (String) -> Unit) {
    val z = LocalZeu.current
    val badges = remember(model.version) { model.store.badges() }
    val earned = MILESTONES.filter { it.id in badges }.sortedByDescending { badges[it.id] }
    val shown = (earned + MILESTONES.filter { it.id !in badges }).take(4)
    ClayCard(onClick = { go("milestones") }, label = tr("माइलस्टोन खोलें", "Open milestones")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ph.Trophy, null, tint = z.accentInk, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("ट्रॉफ़ी अलमारी", "Trophy shelf"), style = Type.bodyStrong, color = z.ink)
                Muted(tr("${MILESTONES.size} में से ${earned.size} मिले", "${earned.size} of ${MILESTONES.size} earned"))
            }
            Icon(Icons.chevron, null, tint = z.muted)
        }
        TrophyShelf(badges, perShelf = 4, showLabels = false, items = shown)
    }
}

/** A single button that opens the milestones, used on the Progress tab. */
@Composable
fun MilestonesButton(model: AppModel, go: (String) -> Unit) {
    val z = LocalZeu.current
    val badges = remember(model.version) { model.store.badges() }
    val earned = MILESTONES.count { it.id in badges }
    ClayCard(onClick = { go("milestones") }, label = tr("माइलस्टोन खोलें", "Open milestones")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(Ph.Trophy, "gold", 44.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("माइलस्टोन", "Milestones"), style = Type.bodyStrong, color = z.ink)
                Muted(tr("${MILESTONES.size} में से $earned मिले", "$earned of ${MILESTONES.size} earned"))
            }
            Icon(Icons.chevron, null, tint = z.muted)
        }
    }
}
