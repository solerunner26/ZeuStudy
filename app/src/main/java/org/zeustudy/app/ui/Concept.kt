package org.zeustudy.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Note
import org.zeustudy.app.data.Part
import org.zeustudy.app.data.PicColumn
import org.zeustudy.app.data.WorkedSide
import org.zeustudy.app.data.paragraphs
import kotlin.math.abs

/*
 * Lesson format v2 screens: the concept is taught over a few short screens (why, understand, see it, examples,
 * be careful, check-in), then worked examples are revealed step by step. One brand colour, muted greys, no loud colours.
 * Every animation is skipped when the system "remove animations" setting is on (LocalReduceMotion).
 */

/** "2 of 6" with a row of small dots; the current dot is a wider teal pill. Dots are tappable when [onDot] is given. */
@Composable
fun ProgressDots(index: Int, total: Int, label: String, onDot: ((Int) -> Unit)? = null) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.label, color = z.muted, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(total) { i ->
                val on = i == index
                val dot = Modifier.height(8.dp).width(if (on) 20.dp else 8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (on) z.accent else if (i < index) z.accent.copy(alpha = 0.45f) else z.line)
                if (onDot != null) Box(Modifier.size(width = if (on) 28.dp else 18.dp, height = 28.dp)
                    .clickable(role = Role.Button, onClickLabel = "${i + 1}") { onDot(i) }, contentAlignment = Alignment.Center) { Box(dot) }
                else Box(dot)
            }
        }
    }
}

/** Slides the new content in from the side it comes from (forward = from the right). */
@Composable
private fun <T : Comparable<T>> Slide(target: T, content: @Composable (T) -> Unit) {
    val reduce = LocalReduceMotion.current
    AnimatedContent(target, transitionSpec = {
        if (reduce) EnterTransition.None togetherWith ExitTransition.None
        else {
            val fwd = targetState > initialState
            (slideInHorizontally(tween(300)) { w -> if (fwd) w / 3 else -w / 3 } + fadeIn(tween(300))) togetherWith
                (slideOutHorizontally(tween(220)) { w -> if (fwd) -w / 3 else w / 3 } + fadeOut(tween(180))) using SizeTransform(clip = false)
        }
    }, label = "slide") { content(it) }
}

@Composable
private fun SectionHead(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, title: String?) {
    val z = LocalZeu.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon3D(icon, "teal", 44.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label.uppercase(), style = Type.label.copy(letterSpacing = 1.sp), color = z.muted)
            title?.let { Text(it, style = Type.heading, color = z.ink) }
        }
    }
}

/** One concept screen. [step] indexes [screens]; [para] is how many explanation paragraphs are shown so far. */
@Composable
fun ConceptStage(unit: LessonUnit, hindi: Boolean, screens: List<String>, step: Int, para: Int, chapter: String) {
    val concept = unit.concept ?: return
    val side = unit.side(hindi)
    val c = concept.side(hindi)
    val i = step.coerceIn(0, screens.lastIndex)
    ProgressDots(i, screens.size, tr("${i + 1} / ${screens.size}", "${i + 1} of ${screens.size}"))
    Slide(i) { at ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (screens[at]) {
                "why" -> ClayCard {
                    SectionHead(Ph.Target, tr("यह क्यों ज़रूरी है", "Why it matters"), side.title)
                    Body(c.why)
                    if (chapter.isNotEmpty()) Muted(chapter)
                }
                "understand" -> Understand(side.title, paragraphs(side.idea), para)
                "picture" -> concept.picture?.let { p ->
                    val ps = p.pick(hindi)
                    ClayCard {
                        SectionHead(Ph.PuzzlePiece, tr("चित्र से समझें", "See it"), null)
                        if (ps.caption.isNotEmpty()) Body(ps.caption)
                        when (p.type) {
                            "parts" -> PartsPicture(ps.parts)
                            "flow" -> FlowPicture(ps.steps)
                            else -> if (ps.left != null && ps.right != null) ComparePicture(ps.left, ps.right)
                        }
                    }
                }
                "examples" -> {
                    SectionHead(Ph.ListChecks, tr("उदाहरण", "Examples"), tr("हर उदाहरण पर “क्यों?” दबाएँ", "Tap “Why?” on each one"))
                    c.examples.forEachIndexed { n, e -> ExampleCard(n, e) }
                }
                "careful" -> {
                    SectionHead(Ph.ShieldCheck, tr("ध्यान दें", "Be careful"), tr("यहाँ नियम बदलता है या गलती होती है", "Where the rule changes or students slip"))
                    c.exceptions.forEach { CautionCard(it) }
                }
                else -> ClayCard {
                    SectionHead(Ph.Brain, tr("खुद से पूछें", "Check in"), null)
                    H2(tr("क्या यह अवधारणा समझ आ गई?", "Do you understand this concept?"))
                    Body(tr("एक पल रुकें। क्या आप इसे अपने शब्दों में समझा सकते हैं और बता सकते हैं कि हर उदाहरण क्यों सही है? अगर कुछ साफ़ नहीं है, तो एक बार फिर से देखें। कोई जल्दी नहीं है।",
                        "Take a moment. Can you explain it in your own words and say why each example works? If anything is unclear, go through it once more. There is no hurry."))
                }
            }
        }
    }
}

/** The explanation, one paragraph card at a time; the newest card fades and rises in and is scrolled into view. */
@Composable
private fun Understand(title: String, paras: List<String>, shown: Int) {
    val z = LocalZeu.current
    val n = shown.coerceIn(1, paras.size.coerceAtLeast(1))
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(n) { if (n > 1) requester.bringIntoView() }
    SectionHead(Ph.Lightbulb, tr("समझें", "Understand it"), title)
    paras.take(n).forEachIndexed { k, p ->
        Row(Modifier.fillMaxWidth().then(if (k == n - 1) Modifier.bringIntoViewRequester(requester) else Modifier).enter(0)
            .clay(z).height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(if (k == n - 1) z.accent else z.accentSoft))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("भाग ${k + 1}", "Part ${k + 1}"), style = Type.label, color = z.accentInk)
                Text(p, style = Type.body, color = z.ink)
            }
        }
    }
    if (n < paras.size) Muted(tr("आगे पढ़ने के लिए “आगे” दबाएँ (${n}/${paras.size})", "Tap “Next” to read on (${n}/${paras.size})"))
}

@Composable
private fun ExampleCard(n: Int, e: Note) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    var open by rememberSaveable(n, e.text) { mutableStateOf(false) }
    ClayCard {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(z.accentSoft), contentAlignment = Alignment.Center) {
                Text("${n + 1}", style = Type.label, color = z.accentInk)
            }
            Spacer(Modifier.width(12.dp))
            Text(e.text, style = Type.sentence, color = z.ink, modifier = Modifier.weight(1f))
        }
        if (e.note.isNotEmpty()) {
            AnimatedVisibility(open, enter = if (reduce) EnterTransition.None else fadeIn(tween(240)) + expandVertically(tween(260)),
                exit = if (reduce) ExitTransition.None else fadeOut(tween(160)) + shrinkVertically(tween(200))) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(z.greySoft).padding(12.dp)) {
                    Text(tr("क्यों", "Why"), style = Type.label, color = z.accentInk); Body(e.note)
                }
            }
            Btn(if (open) tr("छिपाएँ", "Hide") else tr("क्यों?", "Why?"), kind = BtnKind.TEXT, leading = if (open) null else Icons.bulb) { open = !open }
        }
    }
}

/** A gentle caution: muted grey card with a thin slate bar and a warning line icon. No loud yellow. */
@Composable
private fun CautionCard(e: Note) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth().enter(0).clip(RoundedCornerShape(20.dp)).background(z.warnSoft).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(z.warn))
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.warn, null, tint = z.warn, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(e.text, style = Type.bodyStrong, color = z.ink)
                if (e.note.isNotEmpty()) Text(e.note, style = Type.body, color = z.muted)
            }
        }
    }
}

// ---------------------------------------------------------------- pictures

/** A sentence or formula as chips. Tap a chip to see its tag; "Show all" puts each tag under its chip on a short line. */
@Composable
private fun PartsPicture(parts: List<Part>) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    var sel by rememberSaveable(parts.size) { mutableIntStateOf(-1) }
    var all by rememberSaveable(parts.size) { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEachIndexed { i, p ->
            val on = sel == i || all
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val shape = RoundedCornerShape(14.dp)
                Box(Modifier.heightIn(min = 48.dp).clip(shape).background(if (on) z.accentSoft else z.card)
                    .border(2.dp, if (sel == i) z.accent else if (all) z.accent.copy(alpha = 0.5f) else z.line, shape)
                    .clickable(role = Role.Button, onClickLabel = p.tag) { sel = if (sel == i) -1 else i }
                    .padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(p.text, style = Type.bodyStrong, color = if (on) z.accentInk else z.ink, textAlign = TextAlign.Center)
                }
                AnimatedVisibility(all && p.tag.isNotEmpty(), enter = if (reduce) EnterTransition.None else fadeIn(tween(220)) + expandVertically(tween(240)),
                    exit = if (reduce) ExitTransition.None else fadeOut(tween(150)) + shrinkVertically(tween(180))) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(2.dp).height(10.dp).background(z.accent))
                        Text(p.tag, style = Type.label, color = z.accentInk, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
    val current = parts.getOrNull(sel)
    if (!all) {
        if (current != null && current.tag.isNotEmpty()) {
            Slide(sel) { k ->
                val p = parts.getOrNull(k) ?: return@Slide
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(z.greySoft).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("“${p.text}”", style = Type.bodyStrong, color = z.ink, modifier = Modifier.weight(1f, fill = false))
                    Text("  →  ", style = Type.bodyStrong, color = z.muted)
                    Text(p.tag, style = Type.bodyStrong, color = z.accentInk)
                }
            }
        } else Muted(tr("किसी भाग को दबाकर देखें कि वह क्या है।", "Tap a part to see what it is."))
    }
    Btn(if (all) tr("नाम छिपाएँ", "Hide labels") else tr("सब दिखाएँ", "Show all"), kind = BtnKind.TEXT) { all = !all; sel = -1 }
}

/** Steps in rounded boxes joined by down arrows, revealed one at a time. */
@Composable
private fun FlowPicture(steps: List<String>) {
    val z = LocalZeu.current
    var shown by rememberSaveable(steps.size) { mutableIntStateOf(1) }
    val n = shown.coerceIn(1, steps.size)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        steps.take(n).forEachIndexed { i, s ->
            Column(Modifier.fillMaxWidth().enter(0), horizontalAlignment = Alignment.CenterHorizontally) {
                if (i > 0) Arrow(z.accent)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (i == n - 1) z.accentSoft else z.greySoft)
                    .border(1.dp, if (i == n - 1) z.accent else z.line, RoundedCornerShape(16.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(z.accent), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = Type.label, color = z.onAccent)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(s, style = Type.body, color = z.ink)
                }
            }
        }
    }
    if (n < steps.size) Btn(tr("अगला कदम", "Next step") + " (${n + 1}/${steps.size})", kind = BtnKind.SECONDARY) { shown = n + 1 }
    else if (steps.size > 1) Btn(tr("फिर से देखें", "Watch again"), kind = BtnKind.TEXT, leading = Icons.review) { shown = 1 }
}

@Composable
private fun Arrow(color: Color) {
    Canvas(Modifier.size(width = 24.dp, height = 26.dp)) {
        val w = 2.dp.toPx(); val cx = size.width / 2
        drawLine(color, Offset(cx, 2.dp.toPx()), Offset(cx, size.height - 3.dp.toPx()), w, StrokeCap.Round)
        val head = Path().apply {
            moveTo(cx - 6.dp.toPx(), size.height - 9.dp.toPx()); lineTo(cx, size.height - 3.dp.toPx()); lineTo(cx + 6.dp.toPx(), size.height - 9.dp.toPx())
        }
        drawPath(head, color, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Two columns side by side (stacked on narrow screens); items rise in one after another. */
@Composable
private fun ComparePicture(left: PicColumn, right: PicColumn) {
    val z = LocalZeu.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 300.dp) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompareColumn(left, z.accentSoft, z.accentInk, 0, Modifier.weight(1f).fillMaxHeight())
            CompareColumn(right, z.greySoft, z.ink, left.items.size, Modifier.weight(1f).fillMaxHeight())
        } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CompareColumn(left, z.accentSoft, z.accentInk, 0, Modifier.fillMaxWidth())
            CompareColumn(right, z.greySoft, z.ink, left.items.size, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CompareColumn(col: PicColumn, fill: Color, ink: Color, offset: Int, modifier: Modifier) {
    val z = LocalZeu.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(fill).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(col.title, style = Type.bodyStrong, color = ink)
        col.items.forEachIndexed { i, item ->
            Text(item, style = Type.small, color = z.ink, modifier = Modifier.fillMaxWidth().enter(offset + i + 1)
                .clip(RoundedCornerShape(12.dp)).background(z.card).padding(horizontal = 10.dp, vertical = 8.dp))
        }
    }
}

// ---------------------------------------------------------------- worked examples

/**
 * One worked example at a time: the problem, then steps on a numbered teal line revealed one by one, then the answer
 * in a chip that glows softly once. Swipe left or right (or tap a dot) to change example.
 */
@Composable
fun WorkedStage(items: List<WorkedSide>, index: Int, shownFor: (Int) -> Int, go: (Int) -> Unit) {
    if (items.isEmpty()) return
    val i = index.coerceIn(0, items.lastIndex)
    ProgressDots(i, items.size, tr("उदाहरण ${i + 1} / ${items.size}", "Example ${i + 1} of ${items.size}"),
        onDot = if (items.size > 1) go else null)
    var drag by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().pointerInput(i, items.size) {
        detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
            if (abs(drag) > 80.dp.toPx()) { val to = if (drag < 0) i + 1 else i - 1; if (to in items.indices) go(to) }
            drag = 0f
        }) { _, d -> drag += d }
    }) {
        Slide(i) { k -> WorkedCard(items[k], shownFor(k)) }
    }
}

@Composable
private fun WorkedCard(w: WorkedSide, shown: Int) {
    val z = LocalZeu.current
    val n = shown.coerceIn(0, w.reveals)
    val stepsShown = n.coerceAtMost(w.steps.size)
    val answerShown = w.answer.isNotEmpty() && n > w.steps.size
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(n) { if (n > 0) requester.bringIntoView() }
    ClayCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(Ph.Question, "teal", 36.dp)
            Spacer(Modifier.width(10.dp))
            Text(tr("सवाल", "Problem").uppercase(), style = Type.label.copy(letterSpacing = 1.sp), color = z.muted)
        }
        Text(w.problem, style = Type.sentence, color = z.ink)
        if (stepsShown > 0) Spacer(Modifier.height(4.dp))
        Column {
            w.steps.take(stepsShown).forEachIndexed { k, s ->
                val last = k == stepsShown - 1
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).enter(0)
                    .then(if (last && !answerShown) Modifier.bringIntoViewRequester(requester) else Modifier)) {
                    Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(z.accent), contentAlignment = Alignment.Center) {
                            Text("${k + 1}", style = Type.label, color = z.onAccent)
                        }
                        // Connector to the next step (or to the answer); the last visible step has none until more appears.
                        if (!last || answerShown) Box(Modifier.width(2.dp).weight(1f).background(z.accent.copy(alpha = 0.35f)))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(s, style = Type.body, color = z.ink, modifier = Modifier.padding(top = 1.dp, bottom = 14.dp))
                }
            }
        }
        if (answerShown) AnswerChip(w.answer, Modifier.bringIntoViewRequester(requester))
        else if (n < w.reveals) Muted(tr("सोचिए अगला कदम क्या होगा, फिर “अगला चरण” दबाएँ।", "Think what comes next, then tap “Next step”."))
    }
}

/** The answer in a teal-bordered chip. On first appearance it pops in and a soft teal glow fades out around it, once. */
@Composable
private fun AnswerChip(answer: String, modifier: Modifier = Modifier) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    val pop = remember { Animatable(if (reduce) 1f else 0.9f) }
    val glow = remember { Animatable(if (reduce) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) { if (!reduce) glow.animateTo(0f, tween(1400)) }
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().semantics { contentDescription = answer }
        .drawBehind {
            val g = glow.value
            if (g > 0f) {
                val spread = (1f - g) * 10.dp.toPx()
                drawRoundRect(z.accent.copy(alpha = 0.35f * g), topLeft = Offset(-spread, -spread),
                    size = androidx.compose.ui.geometry.Size(size.width + spread * 2, size.height + spread * 2),
                    cornerRadius = CornerRadius(18.dp.toPx() + spread))
            }
        }
        .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        .clip(shape).background(z.accentSoft).border(2.dp, z.accent, shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(z.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.check, null, tint = z.onAccent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(tr("उत्तर", "Answer").uppercase(), style = Type.label.copy(letterSpacing = 1.sp), color = z.accentInk)
            Text(answer, style = Type.heading, color = z.ink)
        }
    }
}

/** "Easy / Medium / Hard" for a question level 1–3; nothing for questions without a level. */
@Composable
fun LevelPill(level: Int) {
    val z = LocalZeu.current
    val text = when (level) { 1 -> tr("आसान", "Easy"); 2 -> tr("मध्यम", "Medium"); 3 -> tr("कठिन", "Hard"); else -> return }
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { k -> Box(Modifier.padding(end = 3.dp).size(width = 10.dp, height = 6.dp).clip(RoundedCornerShape(3.dp))
            .background(if (k < level) z.accent else z.line)) }
        Spacer(Modifier.width(6.dp))
        Text(text, style = Type.label, color = z.accentInk)
    }
}
