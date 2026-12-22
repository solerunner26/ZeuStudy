package org.zeustudy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.zeustudy.app.data.Activity
import org.zeustudy.app.domain.Place

/**
 * "Place it on the board": one clue at a time, the student taps where it belongs. The board (a map, a time line or a
 * number line) and the places all come from the pack, so a new topic needs no app change.
 * Two misses, or "Show me", reveal the spot, so nobody gets stuck and TalkBack users can still go through every clue.
 */
@Composable
fun PlaceBoard(activity: Activity, onTouch: () -> Unit, onDone: (firstTry: Int) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val haptics = rememberHaptics()
    val board = activity.board
    val flat = board.flat
    val spots = remember(activity) { activity.targets.map { Place.project(board.bounds, it.x, it.y) } }
    val order = remember(activity) { activity.targets.indices.shuffled() }
    var step by remember(activity) { mutableIntStateOf(0) }
    var misses by remember(activity) { mutableIntStateOf(0) }
    var firstTry by remember(activity) { mutableIntStateOf(0) }
    var lastTap by remember(activity) { mutableStateOf<Place.Spot?>(null) }
    val placed = remember(activity) { mutableStateListOf<Int>() }
    val asked = order.getOrNull(step)
    val reveal = misses >= 2

    fun tap(spot: Place.Spot) {
        val t = asked ?: return
        onTouch()
        if (Place.hit(spot, t, spots, flat)) {
            if (misses == 0) firstTry++
            placed.add(t); misses = 0; lastTap = null; step++; haptics.success()
        } else { lastTap = spot; misses++; haptics.tap() }
    }

    Text(activity.title.pick(hi), style = Type.heading, color = z.ink)
    if (asked == null) {
        LaunchedEffect(Unit) { onDone(firstTry) }
        ClayCard(fill = z.okSoft) {
            H2(tr("सब अपनी जगह पर!", "Everything in its place!"))
            Body(tr("${spots.size} में से $firstTry पहली बार में सही।", "$firstTry of ${spots.size} right on the first tap."))
        }
    } else ClayCard(fill = z.accentSoft) {
        val t = activity.targets[asked]
        Muted("${step + 1} / ${spots.size}")
        Text(t.label.pick(hi), style = Type.title, color = z.ink)
        Body(t.clue.pick(hi))
        val tapped = lastTap
        Text(when {
            reveal -> tr("घेरे वाली जगह पर टैप करें।", "Tap the circled spot.")
            tapped != null -> {
                val (dx, dy) = Place.direction(tapped, spots[asked], flat)
                if (flat) (if (dx > 0) tr("थोड़ा दाईं ओर।", "Further right.") else tr("थोड़ा बाईं ओर।", "Further left."))
                else {
                    val ns = when (dy) { -1 -> tr("उत्तर", "north"); 1 -> tr("दक्षिण", "south"); else -> "" }
                    val ew = when (dx) { -1 -> tr("पश्चिम", "west"); 1 -> tr("पूर्व", "east"); else -> "" }
                    val way = listOf(ns, ew).filter { it.isNotEmpty() }.joinToString("-")
                    tr("थोड़ा $way की ओर।", "Try further $way.")
                }
            }
            else -> tr("सही जगह पर टैप करें।", "Tap where it belongs.")
        }, style = Type.bodyStrong, color = if (lastTap == null) z.accentInk else z.warn,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }

    val shape = RoundedCornerShape(20.dp)
    val about = tr("बोर्ड: ${activity.title.hi}", "Board: ${activity.title.en}")
    val shown = placed.toList()
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(Place.aspect(board.bounds)).clip(shape).border(2.dp, z.line, shape)
        .semantics { contentDescription = about }
        .pointerInput(activity, step) {
            detectTapGestures { p -> tap(Place.Spot(p.x.toDouble() / size.width, p.y.toDouble() / size.height)) }
        }) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.matchParentSize()) {
            fun at(s: Place.Spot) = Offset(s.x.toFloat() * size.width, s.y.toFloat() * size.height)
            drawRect(if (flat) z.card else z.accentSoft)
            if (flat) drawLine(z.muted, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 4.dp.toPx(), StrokeCap.Round)
            else {
                val land = Path()
                board.outline.forEachIndexed { i, (x, y) ->
                    val o = at(Place.project(board.bounds, x, y)); if (i == 0) land.moveTo(o.x, o.y) else land.lineTo(o.x, o.y)
                }
                land.close()
                drawPath(land, z.card); drawPath(land, z.muted, style = Stroke(1.5.dp.toPx()))
            }
            board.ticks.forEach { v ->
                val o = at(Place.project(board.bounds, v, 0.0)); drawLine(z.muted, o.copy(y = o.y - 8.dp.toPx()), o.copy(y = o.y + 8.dp.toPx()), 2.dp.toPx())
            }
            shown.forEach { i -> drawCircle(z.ok, 7.dp.toPx(), at(spots[i])); drawCircle(z.card, 2.5.dp.toPx(), at(spots[i])) }
            if (asked != null) {
                lastTap?.let { drawCircle(z.bad, 5.dp.toPx(), at(it)) }
                if (reveal) drawCircle(z.warn, 18.dp.toPx(), at(spots[asked]), style = Stroke(3.dp.toPx()))
            }
        }
        board.ticks.forEach { v ->
            val s = Place.project(board.bounds, v, 0.0)
            Text(if (v == Math.floor(v)) v.toLong().toString() else v.toString(), style = Type.small, color = z.muted, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 44.dp).offset(x = (w * s.x.toFloat() - 14.dp).coerceIn(2.dp, w - 40.dp), y = h / 2 + 12.dp))
        }
        // Labels of placed pins. On the line they alternate above, so neighbours stay readable.
        shown.forEachIndexed { k, i ->
            val s = spots[i]
            val right = s.x > 0.6
            Text(activity.targets[i].label.pick(hi), style = Type.small, color = z.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = if (right) TextAlign.End else TextAlign.Start,
                modifier = Modifier.offset(
                    x = if (right) (w * s.x.toFloat() - 160.dp).coerceAtLeast(2.dp) else w * s.x.toFloat() + 10.dp,
                    y = if (flat) h / 2 - (32 + 20 * (k % 3)).dp else h * s.y.toFloat() - 10.dp)
                    .then(if (right) Modifier.fixedLabel() else Modifier.widthIn(max = 150.dp)))
        }
    }
    Muted(board.note.pick(hi))
    if (asked != null && !reveal) Btn(tr("जगह दिखाएँ", "Show me"), Modifier.fillMaxWidth(), BtnKind.TEXT) { misses = 2; onTouch() }
    if (asked != null && reveal) Btn(tr("समझ गया, आगे", "Got it, next"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) {
        placed.add(asked); misses = 0; lastTap = null; step++; onTouch()
    }
}

private fun Modifier.fixedLabel() = this.widthIn(min = 150.dp, max = 150.dp)
