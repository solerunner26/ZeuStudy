package org.zeustudy.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Block
import org.zeustudy.app.data.LessonPackage
import org.zeustudy.app.data.Loc
import org.zeustudy.app.data.PkgSection
import org.zeustudy.app.data.objects
import org.zeustudy.app.data.strings
import java.math.BigDecimal
import java.math.MathContext

/*
 * Typed-block lesson packages, drawn in ZeuStudy's clay-and-glass style. Every word of lesson content comes from the
 * installed package; only control labels live here. Each block type has its own visual identity so a lesson reads
 * as a sequence of small, distinct moments rather than a wall of text.
 */

private val Reading = Type.body.copy(fontSize = 17.sp, lineHeight = 27.sp)

/** Highlights amounts (₹, %, plain numbers) and quoted phrases inside lesson sentences. */
@Composable
private fun rich(s: String): AnnotatedString {
    val z = LocalZeu.current
    return remember(s, z.accentInk) {
        val rx = Regex("“[^”]{2,160}”|[−+-]?₹\\s?\\d[\\d,]*(?:\\.\\d+)?|[−+-]?\\d+(?:\\.\\d+)?\\s?%|\\b\\d+(?:\\.\\d+)?\\b")
        buildAnnotatedString {
            var i = 0
            for (m in rx.findAll(s)) {
                append(s.substring(i, m.range.first))
                val quoted = m.value.startsWith("“")
                withStyle(if (quoted) SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold)
                          else SpanStyle(fontWeight = FontWeight.Bold, color = z.accentInk)) { append(m.value) }
                i = m.range.last + 1
            }
            append(s.substring(i))
        }
    }
}

private fun fmt(d: Double): String {
    val s = if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString()
    else BigDecimal(d).round(MathContext(10)).stripTrailingZeros().toPlainString()
    return s.replace("-", "−")
}

@Composable
fun PkgLessonScreen(model: AppModel, id: String, back: () -> Unit) {
    val pkg = model.packages.firstOrNull { it.id == id }
    var hindi by rememberSaveable { mutableStateOf(model.hindi) }
    val primary = pkg?.variants?.first { it.kind == "primary" }?.id ?: ""
    var variantId by rememberSaveable { mutableStateOf(primary) }
    var staticOnly by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalHindi provides hindi) {
        val z = LocalZeu.current
        if (pkg == null) {
            ScreenColumn { TopBar(back); H2(tr("यह पाठ अभी इस फ़ोन पर नहीं है", "This lesson is not on this phone yet")) }
            return@CompositionLocalProvider
        }
        val variant = pkg.variants.firstOrNull { it.id == variantId } ?: pkg.variants.first()
        LaunchedEffect(pkg.id, variant.id) { model.openedPackage(pkg.id, variant.id) }
        val finished = remember(model.version) { model.lessonProgress()[pkg.id]?.finished != null }
        val subject = model.catalog?.subject(pkg.subject)
        val scroll = rememberScrollState()
        val progress by remember { derivedStateOf { if (scroll.maxValue <= 0) 0f else scroll.value / scroll.maxValue.toFloat() } }
        Column(Modifier.fillMaxSize().background(z.bg)) {
            TopBar(back, subject?.name?.pick(hindi)) {
                // Lesson language: switches only this lesson, the app language stays as the student set it.
                Row(Modifier.clip(RoundedCornerShape(50)).background(z.greySoft).padding(3.dp)) {
                    listOf(false to "EN", true to "हिं").forEach { (h, l) ->
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (hindi == h) z.accent else Color.Transparent)
                            .selectable(hindi == h, role = Role.RadioButton) { hindi = h }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(l, style = Type.label, color = if (hindi == h) z.onAccent else z.ink)
                        }
                    }
                }
            }
            LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().height(3.dp), color = z.accent, trackColor = z.greySoft, drawStopIndicator = {})
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Hero(pkg, subject?.glyph, subject?.tone)
                Text(tr("कैसे सीखना है, चुनिए", "Pick how you want to learn"), style = Type.label, color = z.muted)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pkg.variants.forEachIndexed { i, v ->
                        PathCard(v.label.pick(hindi), if (i == 0) Ph.BookOpen else Ph.Sparkle, if (i == 0) "blue" else "violet",
                            v.id == variant.id, Modifier.weight(1f).fillMaxHeight()) { variantId = v.id }
                    }
                }
                variant.blocks.forEach { RenderBlock(it, pkg, model, staticOnly) }
                Finish(pkg, model, finished, other = pkg.variants.firstOrNull { it.id != variant.id }, onOther = { variantId = it }, back = back)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(tr("जाँच: सिर्फ़ स्थिर रूप", "Check: static only"), staticOnly) { staticOnly = !staticOnly }
                    Spacer(Modifier.width(10.dp))
                    Muted("${pkg.id} · r${pkg.revision}")
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun Hero(pkg: LessonPackage, glyph: String?, tone: String?) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .background(Brush.linearGradient(listOf(z.accentSoft, z.card))).border(1.dp, z.line, RoundedCornerShape(28.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(glyph?.let { subjectIcon(it) } ?: Ph.Lightbulb, tone ?: "blue", 60.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pkg.demoLabel?.let { Pill(tr("डेमो · अप्रकाशित", "Demo · unpublished"), z.warn, z.warnSoft) }
                Text(pkg.title.pick(hi), style = Type.title, color = z.ink)
            }
        }
        Row(verticalAlignment = Alignment.Top) {
            Icon3D(Ph.Target, "pink", 28.dp, glare = false)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(tr("इस पाठ के बाद आप", "After this lesson you can"), style = Type.label, color = z.muted)
                Text(pkg.outcome.pick(hi), style = Type.small, color = z.ink)
            }
        }
        pkg.demoLabel?.let { Muted(it.pick(hi)) }
    }
}

@Composable
private fun PathCard(label: String, icon: ImageVector, tone: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val z = LocalZeu.current
    val border by animateColorAsState(if (selected) z.accent else z.line, tween(220), label = "path")
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(if (selected) z.accentSoft else z.card).border(2.dp, border, RoundedCornerShape(22.dp))
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon3D(icon, tone, 40.dp, shine = selected)
        Text(label, style = Type.bodyStrong, color = if (selected) z.accentInk else z.ink)
    }
}

/** A tagged card: 3D icon, small caps label, optional heading, then content. */
@Composable
private fun Moment(id: String, icon: ImageVector, tone: String, label: String, heading: String?, fill: Color, accent: Color? = null,
                   content: @Composable () -> Unit) {
    val z = LocalZeu.current
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "block $id" }.clip(RoundedCornerShape(24.dp)).background(fill)
        .border(1.dp, z.line.copy(alpha = 0.6f), RoundedCornerShape(24.dp)).height(IntrinsicSize.Min)) {
        if (accent != null) Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon3D(icon, tone, 36.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(label.uppercase(), style = Type.label.copy(letterSpacing = 1.sp), color = z.muted)
                    heading?.let { Text(it, style = Type.heading, color = z.ink) }
                }
            }
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RenderBlock(b: Block, pkg: LessonPackage, model: AppModel, staticOnly: Boolean) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    when (b) {
        is Block.Text -> when (b.style) {
            "key_idea" -> Moment(b.id, Ph.Lightbulb, "amber", tr("मुख्य बात", "Key idea"), b.heading?.pick(hi), z.accentSoft) { Text(rich(b.text.pick(hi)), style = Reading, color = z.ink) }
            "caution" -> Moment(b.id, Ph.Lightning, "fire", tr("ध्यान दें", "Watch out"), b.heading?.pick(hi), z.warnSoft, z.warn) { Text(rich(b.text.pick(hi)), style = Reading, color = z.ink) }
            "summary" -> Moment(b.id, Ph.Star, "gold", tr("याद रखिए", "Remember"), b.heading?.pick(hi), z.okSoft, z.ok) { Text(rich(b.text.pick(hi)), style = Reading, color = z.ink) }
            "model_note" -> Moment(b.id, Ph.Flask, "grey", tr("मॉडल के बारे में", "About this model"), b.heading?.pick(hi), z.greySoft) { Text(rich(b.text.pick(hi)), style = Type.body, color = z.ink) }
            else -> Column(Modifier.fillMaxWidth().semantics { contentDescription = "block ${b.id}" }.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                b.heading?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(z.accent)); Spacer(Modifier.width(10.dp))
                        Text(it.pick(hi), style = Type.heading, color = z.ink)
                    }
                }
                Text(rich(b.text.pick(hi)), style = Reading, color = z.ink)
            }
        }
        is Block.Steps -> Moment(b.id, Ph.ListChecks, "teal", tr("चरण", "Steps"), b.heading?.pick(hi), z.card) {
            Column {
                b.items.forEachIndexed { i, it ->
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(z.accent), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = Type.label, color = z.onAccent)
                            }
                            if (i < b.items.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(z.accentSoft))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(rich(it.pick(hi)), style = Type.body, color = z.ink, modifier = Modifier.padding(bottom = 14.dp, top = 2.dp))
                    }
                }
            }
        }
        is Block.Calc -> WorkedExample(b, staticOnly)
        is Block.Table -> Column(Modifier.fillMaxWidth().semantics { contentDescription = "block ${b.id}" }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.heading?.let { Text(it.pick(hi), style = Type.heading, color = z.ink) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, z.line, RoundedCornerShape(18.dp))) {
                (listOf(b.columns) + b.rows).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(if (r == 0) z.accent else if (r % 2 == 0) z.greySoft else z.card)) {
                        row.forEach { cell ->
                            Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 6.dp, vertical = 8.dp)) {
                                Text(cell.pick(hi), style = if (r == 0) Type.label else Type.small, color = if (r == 0) z.onAccent else z.ink)
                            }
                        }
                    }
                }
            }
        }
        is Block.Image -> {
            val a = pkg.asset(b.assetId)!!
            val bmp = remember(a.sha256) { runCatching { BitmapFactory.decodeFile(model.assetFile(a.sha256).path) }.getOrNull() }
            Column(Modifier.fillMaxWidth().semantics { contentDescription = "block ${b.id}" }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).border(1.dp, z.line, RoundedCornerShape(22.dp)).padding(10.dp)) {
                    if (bmp != null) Image(bmp.asImageBitmap(), b.alt.pick(hi), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    else Text(b.alt.pick(hi), style = Type.small, color = z.ink)
                }
                b.caption?.let { Text(rich(it.pick(hi)), style = Type.small.copy(fontStyle = FontStyle.Italic), color = z.muted, modifier = Modifier.padding(horizontal = 6.dp)) }
            }
        }
        is Block.Prediction -> Guess(b)
        is Block.RecapOffer -> OptionalSection(b.id, b.text, pkg.recaps.first { it.id == b.recapId }, Ph.ArrowsClockwise, "teal",
            tr("छोटा दोहराव", "Quick recap"), tr("दोहराव खोलें", "Open recap"),
            tr("दोहराव खत्म। आप वहीं लौट आए हैं जहाँ छोड़ा था।", "End of recap. You are back where you left off."), pkg, model, staticOnly)
        is Block.DeeperOffer -> OptionalSection(b.id, b.text, pkg.deeper.first { it.id == b.deeperId }, Ph.Rocket, "violet",
            tr("और गहराई में · वैकल्पिक", "Go deeper · optional"), tr("और गहराई में", "Go deeper"),
            tr("वैकल्पिक हिस्सा खत्म। आप वहीं लौट आए हैं जहाँ छोड़ा था।", "End of the optional section. You are back where you left off."), pkg, model, staticOnly)
        is Block.Interaction -> {
            if (staticOnly || b.renderer !in LessonPackage.RENDERERS || b.rendererVersion != 1) {
                Moment(b.id, Ph.PuzzlePiece, "grey", tr("इंटरैक्टिव", "Interactive"), null, z.warnSoft) {
                    Body(tr("इंटरैक्टिव हिस्सा नहीं दिखाया गया। नीचे उसका स्थिर रूप है।", "Interactive part not shown. The static version follows."))
                }
            } else Moment(b.id, Ph.GameController, "pink", tr("खुद करके देखिए", "Try it yourself"), null, z.card, z.accent) {
                Text(b.instructions.pick(hi), style = Type.body, color = z.ink)
                when (b.renderer) {
                    "successive_change_explorer" -> Explorer(b.data)
                    "cache_path_sim" -> CacheSim(b.id, b.data)
                }
            }
        }
    }
}

/** Worked example revealed one step at a time: the student can think before each result appears. */
@Composable
private fun WorkedExample(b: Block.Calc, staticOnly: Boolean) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var shown by rememberSaveable(b.id) { mutableIntStateOf(1) }
    val visible = if (staticOnly) b.lines.size else shown
    Moment(b.id, Ph.Brain, "violet", tr("हल करके देखें", "Worked example"), b.heading?.pick(hi), z.card) {
        b.lines.forEachIndexed { i, l ->
            AnimatedVisibility(i < visible, enter = fadeIn(tween(260)) + expandVertically(tween(260))) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(rich(l.label.pick(hi)), style = Type.small, color = z.muted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.expr, style = Type.bodyStrong.copy(fontSize = 18.sp), color = z.ink,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(z.greySoft).padding(horizontal = 10.dp, vertical = 6.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("= ${fmt(l.result)}", style = Type.heading, color = z.onAccent,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(z.accent).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }
        if (visible < b.lines.size) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Btn(tr("अगला चरण", "Next step") + " (${visible + 1}/${b.lines.size})", kind = BtnKind.SECONDARY) { shown++ }
                Btn(tr("सब दिखाएँ", "Show all"), kind = BtnKind.TEXT) { shown = b.lines.size }
            }
        }
    }
}

@Composable
private fun Guess(b: Block.Prediction) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val haptics = rememberHaptics()
    var picked by rememberSaveable(b.id) { mutableStateOf<String?>(null) }
    Moment(b.id, Ph.Question, "violet", tr("छोटा अंदाज़ा · कोई अंक नहीं", "Quick guess · not marked"), null, z.card) {
        Text(rich(b.prompt.pick(hi)), style = Reading, color = z.ink)
        b.choices.forEach { c ->
            val sel = picked == c.id
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(if (sel) z.accentSoft else z.bg)
                .border(2.dp, if (sel) z.accent else z.line, RoundedCornerShape(16.dp))
                .selectable(sel, role = Role.RadioButton) { picked = c.id; haptics.tap() }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (sel) z.accent else z.muted, CircleShape).padding(4.dp)) {
                    if (sel) Box(Modifier.fillMaxSize().clip(CircleShape).background(z.accent))
                }
                Spacer(Modifier.width(12.dp))
                Text(c.text.pick(hi), style = Type.bodyStrong, color = z.ink)
            }
        }
        AnimatedVisibility(picked != null, enter = fadeIn() + expandVertically()) {
            val p = b.choices.firstOrNull { it.id == picked }
            Text(tr("आपका अंदाज़ा: ", "Your guess: ") + (p?.text?.pick(hi) ?: "") + ". " + b.reveal.pick(hi), style = Type.bodyStrong, color = z.accentInk,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(z.accentSoft).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OptionalSection(offerId: String, text: Loc, section: PkgSection, icon: ImageVector, tone: String, label: String, openLabel: String,
                            endText: String, pkg: LessonPackage, model: AppModel, staticOnly: Boolean) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var open by rememberSaveable(offerId) { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Column(Modifier.bringIntoViewRequester(requester), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Moment(offerId, icon, tone, label, section.label.pick(hi), z.card, z.accentSoft) {
            Text(rich(text.pick(hi)), style = Type.body, color = z.ink)
            if (!open) Btn("$openLabel: ${section.label.pick(hi)}", Modifier.fillMaxWidth(), BtnKind.SECONDARY) { open = true }
        }
        AnimatedVisibility(open, enter = fadeIn(tween(240)) + expandVertically(tween(280))) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(z.accent))
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    section.blocks.forEach { RenderBlock(it, pkg, model, staticOnly) }
                    Muted(endText)
                    Btn(tr("पाठ पर वापस जाएँ", "Back to the lesson"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) {
                        open = false
                        scope.launch { requester.bringIntoView() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Finish(pkg: LessonPackage, model: AppModel, finished: Boolean, other: PkgSection?, onOther: (String) -> Unit, back: () -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    if (!finished) {
        Btn(tr("पाठ पूरा हुआ", "Mark lesson as done"), Modifier.fillMaxWidth(), leading = Ph.Trophy) { model.finishedPackage(pkg.id); model.celebrate() }
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(z.okSoft, z.card)))
        .border(1.dp, z.line, RoundedCornerShape(28.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon3D(Ph.Trophy, "gold", 64.dp)
        Text(tr("पाठ पूरा", "Lesson done"), style = Type.title, color = z.ink)
        Text(pkg.title.pick(hi), style = Type.small, color = z.muted)
        other?.let { o -> Btn(tr("दूसरे तरीके से भी देखें: ", "See it another way: ") + o.label.pick(hi), Modifier.fillMaxWidth(), BtnKind.SECONDARY) { onOther(o.id) } }
        Btn(tr("विषय पर वापस", "Back to the subject"), Modifier.fillMaxWidth(), BtnKind.TEXT) { back() }
    }
}

// ---------- interactions (data from the package; this code only draws and follows the rules) ----------

@Composable
private fun Explorer(d: JSONObject) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val reduce = LocalReduceMotion.current
    val orders = d.getJSONArray("orders").objects()
    val starts = d.getJSONArray("starts").let { a -> List(a.length()) { a.getInt(it) } }
    val rows = d.getJSONArray("rows").objects()
    var start by rememberSaveable { mutableIntStateOf(starts.first()) }
    var order by rememberSaveable { mutableStateOf(orders.first().getString("id")) }
    val row = rows.first { it.getInt("start") == start && it.getString("order") == order }
    val o = orders.first { it.getString("id") == order }
    val steps = o.getJSONArray("steps_pct").let { a -> List(a.length()) { a.getInt(it) } }
    val after = row.getJSONArray("after").let { a -> List(a.length()) { a.getDouble(it) } }
    val amounts = row.getJSONArray("step_amounts").let { a -> List(a.length()) { a.getDouble(it) } }
    fun loc(x: JSONObject) = Loc(x.getString("en"), x.getString("hi")).pick(hi)
    Text(tr("शुरुआती कीमत", "Starting price"), style = Type.label, color = z.muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        starts.forEach { s -> Chip("₹$s", s == start) { start = s } }
    }
    Text(tr("क्रम", "Order"), style = Type.label, color = z.muted)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        orders.forEach { x -> Chip(loc(x.getJSONObject("label")), x.getString("id") == order) { order = x.getString("id") } }
    }
    val values = listOf(start.toDouble()) + after
    val max = values.max() * 1.12
    val startLine = (start / max).toFloat()
    Box(Modifier.fillMaxWidth().height(180.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                val f by animateFloatAsState((v / max).toFloat(), if (reduce) tween(0) else tween(520, easing = FastOutSlowInEasing), label = "bar$i")
                val colour = when { i == 0 -> z.accent; steps[i - 1] > 0 -> z.ok; else -> z.bad }
                Box(Modifier.weight(1f).fillMaxHeight(f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(Brush.verticalGradient(listOf(colour.copy(alpha = 0.75f), colour))), contentAlignment = Alignment.TopCenter) {
                    Text("₹${fmt(v)}", style = Type.label, color = Color.White, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        // Dashed line at the starting amount: the eye sees at once whether the end bar is above or below it.
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * (1 - startLine)
            drawLine(z.ink.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(tr("शुरुआत", "Start"), "${if (steps[0] > 0) "+" else "−"}${Math.abs(steps[0])}%", "${if (steps[1] > 0) "+" else "−"}${Math.abs(steps[1])}%").forEach {
            Text(it, style = Type.label, color = z.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    val bases = listOf(start.toDouble(), after[0])
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, p ->
            val line = if (hi) "चरण ${i + 1}: ₹${fmt(bases[i])} का ${Math.abs(p)}% = ₹${fmt(Math.abs(amounts[i]))} → ₹${fmt(after[i])}"
            else "Step ${i + 1}: ${Math.abs(p)}% of ₹${fmt(bases[i])} = ₹${fmt(Math.abs(amounts[i]))} → ₹${fmt(after[i])}"
            Text(rich(line), style = Type.body, color = z.ink)
        }
        val diff = start - after.last()
        Text(rich(if (hi) "आख़िर में ₹${fmt(after.last())}, यानी शुरुआत से ₹${fmt(diff)} कम।" else "Ends at ₹${fmt(after.last())}, which is ₹${fmt(diff)} less than the start."),
            style = Type.bodyStrong, color = z.ink)
    }
    Text(loc(d.getJSONObject("insight")), style = Type.bodyStrong, color = z.accentInk,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(z.accentSoft).padding(12.dp))
}

@Composable
private fun CacheSim(blockId: String, d: JSONObject) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val text = d.getJSONObject("text")
    fun t(k: String) = text.optJSONObject(k)?.let { Loc(it.getString("en"), it.getString("hi")).pick(hi) } ?: ""
    val items = d.getJSONArray("items").objects()
    fun label(id: String) = items.first { it.getString("id") == id }.getJSONObject("label").let { Loc(it.getString("en"), it.getString("hi")).pick(hi) }
    fun key(id: String) = items.first { it.getString("id") == id }.getString("key")
    val slotCount = d.getInt("cache_slots")
    val initial = d.getJSONArray("initial_cache").strings()
    val slots = remember { mutableStateListOf<String?>().apply { repeat(slotCount) { add(initial.getOrNull(it)) } } }
    val lastUsed = remember { mutableStateMapOf<String, Int>() }
    var clock by remember { mutableIntStateOf(0) }
    data class Entry(val id: String, val hit: Boolean, val evicted: String?)
    val log = remember { mutableStateListOf<Entry>() }
    var status by remember { mutableStateOf(t("check")) }
    // The data token travels along the request path: CPU(0) → Cache(1) → RAM(2) and back.
    val travel = remember { Animatable(0f) }
    var path by remember { mutableStateOf(listOf(0f)) }
    var token by remember { mutableStateOf<String?>(null) }
    fun reset() { for (i in 0 until slotCount) slots[i] = initial.getOrNull(i); lastUsed.clear(); clock = 0; log.clear(); status = t("check"); token = null }
    fun request(id: String) {
        clock += 1
        val hit = id in slots
        var evicted: String? = null
        if (!hit) {
            var free = slots.indexOf(null)
            if (free < 0) { free = slots.indices.minBy { lastUsed[slots[it]] ?: 0 }; evicted = slots[free] }
            slots[free] = id
        }
        lastUsed[id] = clock
        log += Entry(id, hit, evicted)
        if (hit) haptics.tick() else haptics.tap()
        status = "${t("check")} ${if (hit) t("hit") else t("miss")}" + (if (evicted != null && text.has("evicted")) " ${t("evicted")} ${label(evicted)}." else "")
        token = key(id)
        path = if (hit) listOf(0f, 1f, 0f) else listOf(0f, 1f, 2f, 1f, 0f)
        scope.launch { travel.snapTo(0f); if (!reduce) travel.animateTo((path.size - 1).toFloat(), tween(380 * (path.size - 1), easing = LinearEasing)) else travel.snapTo((path.size - 1).toFloat()) }
    }
    val keys = items.associate { it.getString("key").uppercase() to it.getString("id") }
    val resetKey = d.optString("reset_key", "R").uppercase()
    val last = log.lastOrNull()
    Column(Modifier.onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
        val letter = when (e.key) { Key.X -> "X"; Key.Y -> "Y"; Key.Z -> "Z"; Key.R -> "R"; else -> null } ?: return@onPreviewKeyEvent false
        keys[letter]?.let { request(it); true } ?: if (letter == resetKey) { reset(); true } else false
    }.semantics { contentDescription = "sim $blockId" }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { i -> Btn("${t("request")} ${label(i.getString("id"))} (${i.getString("key")})", kind = BtnKind.SECONDARY) { request(i.getString("id")) } }
            Btn("${t("reset")} (${resetKey})", kind = BtnKind.TEXT) { reset() }
        }
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cacheState = last?.let { if (it.hit) "hit" else "miss" }
                SimNode(t("cpu"), if (last != null) "active" else null, Modifier.weight(1f)) { Text(last?.let { "${key(it.id)} ?" } ?: "·", style = Type.label, color = z.muted) }
                SimNode(t("cache"), cacheState, Modifier.weight(1.25f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        slots.forEach { s ->
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(if (s != null) z.accent else z.card)
                                .border(2.dp, if (s != null) z.accent else z.line, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                Text(s?.let { key(it) } ?: "–", style = Type.label, color = if (s != null) z.onAccent else z.muted)
                            }
                        }
                    }
                }
                SimNode(t("ram"), last?.let { if (it.hit) "idle" else "active" }, Modifier.weight(1f)) { Text(items.joinToString(" ") { it.getString("key") }, style = Type.label, color = z.muted) }
            }
            if (token != null) Canvas(Modifier.matchParentSize()) {
                val centers = listOf(0.155f, 0.5f, 0.845f).map { it * size.width }
                val p = travel.value.coerceIn(0f, (path.size - 1).toFloat())
                val i = p.toInt().coerceAtMost(path.size - 2)
                val f = p - i
                val a = centers[path[i].toInt()]; val b = centers[path[(i + 1).coerceAtMost(path.size - 1)].toInt()]
                val x = a + (b - a) * f
                val y = size.height - 10.dp.toPx()
                drawCircle(z.accent.copy(alpha = 0.25f), 16.dp.toPx(), Offset(x, y))
                drawCircle(z.accent, 9.dp.toPx(), Offset(x, y))
                drawCircle(Color.White, 3.5.dp.toPx(), Offset(x, y))
            }
        }
        Text(status, style = Type.bodyStrong, color = z.ink, modifier = Modifier.clip(RoundedCornerShape(14.dp))
            .background(when { last == null -> z.greySoft; last.hit -> z.okSoft; else -> z.badSoft }).padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        if (log.isNotEmpty()) {
            Text(t("log_heading"), style = Type.label, color = z.muted)
            log.forEachIndexed { n, e ->
                val path2 = if (e.hit) "${t("cpu")} → ${t("cache")} → ${t("cpu")}" else "${t("cpu")} → ${t("cache")} → ${t("ram")} → ${t("cache")} → ${t("cpu")}"
                Row(verticalAlignment = Alignment.Top) {
                    Pill(if (e.hit) t("hit_short") else t("miss_short"), if (e.hit) z.ok else z.bad, if (e.hit) z.okSoft else z.badSoft)
                    Spacer(Modifier.width(8.dp))
                    Text("${n + 1}. ${label(e.id)}: ${if (e.hit) t("hit_short") else t("miss_short")} · ${if (e.hit) t("fast") else t("slow")} · $path2" +
                        (e.evicted?.let { " · −${label(it)}" } ?: ""), style = Type.small, color = z.ink)
                }
            }
        }
    }
}

@Composable
private fun SimNode(title: String, state: String?, modifier: Modifier, content: @Composable () -> Unit) {
    val z = LocalZeu.current
    val (bg, line) = when (state) { "hit" -> z.okSoft to z.ok; "miss" -> z.badSoft to z.bad; "active" -> z.accentSoft to z.accent; "idle" -> z.greySoft to z.line; else -> z.card to z.line }
    val bgA by animateColorAsState(bg, tween(250), label = "nodebg")
    val lineA by animateColorAsState(line, tween(250), label = "nodeline")
    Column(modifier.heightIn(min = 104.dp).clip(RoundedCornerShape(16.dp)).background(bgA).border(2.dp, lineA, RoundedCornerShape(16.dp))
        .padding(horizontal = 6.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = Type.label, color = z.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        content()
    }
}
