package org.zeustudy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Question
import org.zeustudy.app.data.Sync
import org.zeustudy.app.data.Visual
import java.util.UUID

private fun fmt(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')

/** DI chart drawn from the verified numbers, so labels and values always match the question in both languages. */
@Composable
fun VisualChart(v: Visual, onTouch: () -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val labels = v.labels.pick(hi)
    var valuesOnly by rememberSaveable { mutableStateOf(false) }
    val reduce = LocalReduceMotion.current
    val grow by animateFloatAsState(1f, if (reduce) tween(0) else tween(600), label = "bars")
    val peak = (v.values.maxOrNull() ?: 1.0).coerceAtLeast(1e-9)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(z.greySoft).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(tr("आँकड़े", "Data"), style = Type.eyebrow, color = z.muted)
            TextButton(onClick = { valuesOnly = !valuesOnly; onTouch() }) {
                Text(if (valuesOnly) tr("चार्ट देखें", "Show chart") else tr("केवल संख्याएँ", "Values only"), color = z.accentInk)
            }
        }
        v.values.forEachIndexed { i, value ->
            val label = labels.getOrElse(i) { "" }
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$label ${fmt(value)}" }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, style = Type.small, color = z.ink, modifier = Modifier.weight(1f))
                    Text(fmt(value), style = Type.bodyStrong, color = z.ink)
                }
                if (!valuesOnly) Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    drawRoundRect(z.line, cornerRadius = CornerRadius(7.dp.toPx()))
                    drawRoundRect(z.accent, size = Size(size.width * (value / peak).toFloat().coerceIn(0f, 1f) * grow, size.height),
                        cornerRadius = CornerRadius(7.dp.toPx()), topLeft = Offset.Zero)
                }
            }
        }
    }
}

@Composable
fun QuestionBlock(q: Question, picked: Int?, locked: Boolean, onPick: (Int) -> Unit, onTouch: () -> Unit) {
    val hi = LocalHindi.current
    val side = q.side(hi)
    val z = LocalZeu.current
    Text(side.stem, style = Type.sentence, color = z.ink)
    q.visual?.let { VisualChart(it, onTouch) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        side.options.forEachIndexed { i, o ->
            val state = when {
                locked && i == q.answer -> OptState.CORRECT
                locked && i == picked -> OptState.WRONG
                locked -> OptState.DIM
                i == picked -> OptState.SELECTED
                else -> OptState.IDLE
            }
            OptionRow(o, state, !locked) { onPick(i); onTouch() }
        }
    }
}

/** Specific feedback: what was chosen, what was right, and why, announced once. */
@Composable
fun Verdict(q: Question, picked: Int?, hinted: Boolean, extra: String? = null) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val side = q.side(hi)
    val right = picked == q.answer
    val haptics = rememberHaptics()
    androidx.compose.runtime.LaunchedEffect(q.id) { if (picked != null) { if (right) haptics.success() else haptics.miss() } }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.clip(RoundedCornerShape(14.dp)).background(if (right) z.okSoft else z.badSoft).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (right) Icons.check else Icons.cross, null, tint = if (right) z.ok else z.bad, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(when { picked == null -> tr("छोड़ा", "Skipped"); right -> tr("सही", "Correct"); else -> tr("पूरी तरह नहीं", "Not quite") },
                style = Type.bodyStrong, color = if (right) z.ok else z.bad)
            if (right && hinted) { Spacer(Modifier.width(8.dp)); Pill(tr("संकेत के साथ", "With a hint"), z.warn, z.warnSoft) }
        }
        if (!right && picked != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Answer(tr("आपने चुना", "You chose"), side.options[picked], z.bad, z.badSoft, Modifier.weight(1f))
                Answer(tr("सही उत्तर", "Correct"), side.options[q.answer], z.ok, z.okSoft, Modifier.weight(1f))
            }
        }
        Body(side.why)
        extra?.let { Text(it, style = Type.bodyStrong, color = z.ok) }
    }
}

@Composable
private fun Answer(label: String, value: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(10.dp)) {
        Text(label, style = Type.label, color = fg)
        Text(value, style = Type.bodyStrong, color = LocalZeu.current.ink)
    }
}

@Composable
fun HintBox(text: String) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(z.warnSoft).padding(12.dp)) {
        Icon(Icons.bulb, null, tint = z.warn); Spacer(Modifier.width(8.dp)); Body(text)
    }
}

@Composable
fun Appear(key: Any, content: @Composable () -> Unit) {
    val reduce = LocalReduceMotion.current
    var shown by remember(key) { mutableStateOf(reduce) }
    LaunchedEffect(key) { shown = true }
    AnimatedVisibility(shown, enter = if (reduce) fadeIn(tween(0)) else fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 8 }) { content() }
}

/** Report a specific question. Saved on the phone first, sent on the next sync, never lost offline. */
@Composable
fun ReportDialog(model: AppModel, unit: LessonUnit, question: Question?, onDone: (Boolean) -> Unit) {
    val z = LocalZeu.current
    val reasons = listOf(
        "Answer looks wrong" to tr("उत्तर गलत लगता है", "Answer looks wrong"),
        "Translation unclear" to tr("अनुवाद साफ़ नहीं", "Translation unclear"),
        "Question confusing" to tr("सवाल उलझा हुआ है", "Question is confusing"),
        "Typo or formatting" to tr("टाइपो या फ़ॉर्मेट", "Typo or formatting"),
        "Something else" to tr("कुछ और", "Something else"),
    )
    var reason by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { onDone(false) }, containerColor = z.card,
        title = { Text(tr("समस्या बताएँ", "Report an issue"), style = Type.title, color = z.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muted(unit.title.pick(LocalHindi.current))
                reasons.forEach { (k, label) -> Chip(label, reason == k, Modifier.fillMaxWidth()) { reason = k } }
                OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text(tr("क्या गलत लगा? (वैकल्पिक)", "What seems wrong? (optional)")) })
            }
        },
        confirmButton = {
            TextButton(enabled = reason != null, onClick = {
                val id = UUID.randomUUID().toString()
                model.store.saveReport(id, JSONObject().put("id", id).put("unit", unit.id).put("question", question?.id)
                    .put("version", unit.version).put("reason", reason).put("note", note.trim()))
                Sync.now(model.appContext)
                onDone(true)
            }) { Text(tr("भेजें", "Send"), color = z.accentInk) }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text(tr("रद्द करें", "Cancel"), color = z.muted) } })
}
