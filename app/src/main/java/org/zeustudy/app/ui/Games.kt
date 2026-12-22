package org.zeustudy.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.zeustudy.app.data.Both
import org.zeustudy.app.data.Card
import org.zeustudy.app.data.Pair2
import org.zeustudy.app.data.Truth

/**
 * Flip cards with swipe physics: tap flips in 3D; drag right = "Knew it", left = "Again", with tilt and a coloured
 * edge glow that grows with the drag. "Again" sends the card to the back of the deck. Buttons do the same for
 * students who prefer tapping or use TalkBack.
 */
@Composable
fun Flashcards(cards: List<Both<Card>>, onTouch: () -> Unit, onDone: (known: Int) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val deck = remember(cards) { mutableStateListOf<Int>().apply { addAll(cards.indices) } }
    var flipped by remember { mutableStateOf(false) }
    var firstTry by remember { mutableIntStateOf(0) }
    val missed = remember { mutableStateListOf<Int>() }
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val turn by animateFloatAsState(if (flipped) 180f else 0f, if (reduce) tween(0) else spring(dampingRatio = 0.7f, stiffness = 300f), label = "flip")
    if (deck.isEmpty()) { LaunchedEffect(Unit) { onDone(firstTry) }; return }
    val card = cards[deck.first()].pick(hi)

    fun decide(knew: Boolean) {
        scope.launch {
            if (!reduce) drag.animateTo(if (knew) width * 1.4f else -width * 1.4f, tween(220))
            val c = deck.removeAt(0)
            if (knew) { if (c !in missed) firstTry++; haptics.success() } else { deck.add(c); if (c !in missed) missed.add(c); haptics.tap() }
            flipped = false; drag.snapTo(0f); onTouch()
        }
    }

    Muted(tr("कार्ड ${cards.size - deck.size + 1} / ${cards.size} · टैप करके पलटें · → याद है · ← फिर से",
        "Card ${cards.size - deck.size + 1} of ${cards.size} · tap to flip · → knew it · ← again"))
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().heightIn(min = 200.dp)
        .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
        .graphicsLayer {
            translationX = drag.value
            rotationZ = drag.value / width * 12f
            rotationY = turn; cameraDistance = 12f * density
        }
        .pointerInput(deck.firstOrNull()) {
            detectHorizontalDragGestures(
                onDragEnd = { if (kotlin.math.abs(drag.value) > width * 0.3f) decide(drag.value > 0) else scope.launch { drag.animateTo(0f, spring(0.55f, 400f)) } },
                onDragCancel = { scope.launch { drag.animateTo(0f, spring(0.55f, 400f)) } },
            ) { change, d -> change.consume(); scope.launch { drag.snapTo(drag.value + d) } }
        }
        .clip(shape).background(if (turn > 90f) z.accentSoft else z.card).border(2.dp, z.line, shape)
        .drawWithContent {
            drawContent()
            val k = (drag.value / (size.width * 0.3f)).coerceIn(-1f, 1f)
            if (k != 0f) {
                val glow = (if (k > 0) z.ok else z.bad).copy(alpha = 0.45f * kotlin.math.abs(k))
                val edge = size.width * 0.35f
                drawRect(Brush.horizontalGradient(if (k > 0) listOf(Color.Transparent, glow) else listOf(glow, Color.Transparent),
                    startX = if (k > 0) size.width - edge else 0f, endX = if (k > 0) size.width else edge))
            }
        }
        .clickable(role = Role.Button, onClickLabel = tr("पलटें", "Flip")) { flipped = !flipped; haptics.tap(); onTouch() }
        .semantics { stateDescription = if (flipped) "back" else "front"; liveRegion = LiveRegionMode.Polite }
        .padding(20.dp), contentAlignment = Alignment.Center) {
        Text(if (turn > 90f) card.back else card.front, style = if (turn > 90f) Type.body else Type.title, color = z.ink,
            textAlign = TextAlign.Center, modifier = Modifier.graphicsLayer { rotationY = if (turn > 90f) 180f else 0f })
    }
    if (flipped) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn(tr("फिर से", "Again"), Modifier.weight(1f), BtnKind.SECONDARY) { decide(false) }
        Btn(tr("याद है", "Knew it"), Modifier.weight(1f)) { decide(true) }
    } else Btn(tr("उत्तर देखें", "Show answer"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) { flipped = true; haptics.tap(); onTouch() }
}

/** Tap an item on the left, then its match on the right. Wrong taps only flash; nothing is lost. */
@Composable
fun MatchGame(pairs: List<Both<Pair2>>, onTouch: () -> Unit, onDone: (mistakes: Int) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val items = pairs.map { it.pick(hi) }
    val order = remember(pairs) { items.indices.shuffled() }
    var left by remember { mutableStateOf<Int?>(null) }
    val matched = remember { mutableStateListOf<Int>() }
    var wrong by remember { mutableStateOf<Int?>(null) }
    var mistakes by remember { mutableIntStateOf(0) }
    Muted(tr("बाईं ओर एक चुनें, फिर उसका जोड़ा दाईं ओर।", "Pick one on the left, then its match on the right."))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, p ->
                Tile(p.left, when { i in matched -> TileState.DONE; left == i -> TileState.PICKED; else -> TileState.IDLE }) {
                    if (i !in matched) { left = i; onTouch() }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.forEach { j ->
                Tile(items[j].right, when { j in matched -> TileState.DONE; wrong == j -> TileState.WRONG; else -> TileState.IDLE }) {
                    val l = left ?: return@Tile
                    if (j in matched) return@Tile
                    if (l == j) { matched.add(j); left = null; wrong = null; if (matched.size == items.size) onDone(mistakes) }
                    else { wrong = j; mistakes++ }
                    onTouch()
                }
            }
        }
    }
    if (matched.size == items.size) Text(tr("सब जोड़े मिल गए!", "All matched!"), style = Type.bodyStrong, color = z.ok,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

private enum class TileState { IDLE, PICKED, DONE, WRONG }

@Composable
private fun Tile(text: String, state: TileState, onClick: () -> Unit) {
    val z = LocalZeu.current
    val (bg, border) = when (state) {
        TileState.PICKED -> z.accentSoft to z.accent
        TileState.DONE -> z.okSoft to z.ok
        TileState.WRONG -> z.badSoft to z.bad
        TileState.IDLE -> z.card to z.line
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(bg).border(2.dp, border, RoundedCornerShape(16.dp))
        .clickable(enabled = state != TileState.DONE, role = Role.Button, onClick = onClick)
        .semantics { stateDescription = state.name.lowercase() }.padding(10.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Type.small, color = z.ink, textAlign = TextAlign.Center)
    }
}

/** Quick true/false round with the reason shown after every answer. */
@Composable
fun TrueFalse(items: List<Pair<Boolean, Both<Truth>>>, onTouch: () -> Unit, onDone: (right: Int) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var i by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Boolean?>(null) }
    var right by remember { mutableIntStateOf(0) }
    if (i >= items.size) { LaunchedEffect(Unit) { onDone(right) }; return }
    val (answer, both) = items[i]
    val t = both.pick(hi)
    Muted(tr("${i + 1} / ${items.size} · सही $right", "${i + 1} of ${items.size} · $right right"))
    ClayCard { Text(t.statement, style = Type.sentence, color = z.ink) }
    if (picked == null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn(tr("गलत", "False"), Modifier.weight(1f), BtnKind.SECONDARY) { picked = false; if (!answer) right++; onTouch() }
        Btn(tr("सही", "True"), Modifier.weight(1f), BtnKind.SECONDARY) { picked = true; if (answer) right++; onTouch() }
    } else {
        val ok = picked == answer
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (ok) z.okSoft else z.badSoft).padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(if (ok) tr("बिल्कुल!", "Spot on!") else tr("यह ${if (answer) "सही" else "गलत"} है", "It’s ${if (answer) "true" else "false"}"),
                style = Type.bodyStrong, color = if (ok) z.ok else z.bad)
            Body(t.why)
        }
        Btn(tr("अगला", "Next"), Modifier.fillMaxWidth()) { i++; picked = null; onTouch() }
    }
}
