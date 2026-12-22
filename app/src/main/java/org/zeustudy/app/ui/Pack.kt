package org.zeustudy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.domain.Clearance
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.Origin
import java.util.UUID

private data class Tile(val id: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tone: String)

/** Marking choices for a concept mock: none, or the cuts real exams use per wrong answer (per 1 mark). */
private val MARKING = listOf(0.0, 0.25, 1.0 / 3, 0.5)
private fun markLabel(m: Double) = when (m) { 0.0 -> "0"; 0.25 -> "−¼"; 0.5 -> "−½"; else -> "−⅓" }

/**
 * Everything for one concept in one place: key points, tricks, reels, games, practice and a concept-only mock
 * that awards stars. Opened from a lesson, a subject list or a student's own YouTube video.
 */
@Composable
fun PackScreen(model: AppModel, unitId: String, back: () -> Unit, go: (String) -> Unit) {
    val l = model.learning ?: return
    val unit = l.byId[unitId] ?: run { LaunchedEffect(Unit) { back() }; return }
    var section by rememberSaveable(unitId) { mutableStateOf("home") }
    var hindi by rememberSaveable { mutableStateOf(model.hindi) }
    val z = LocalZeu.current
    DisposableEffect(unitId) { val sid = model.beginStudy(Origin.OWN, unit.chapter, kind = "pack", unit = unit.id); onDispose { model.endStudy(sid) } }
    BackHandler { if (section == "home") back() else section = "home" }

    CompositionLocalProvider(LocalHindi provides hindi) {
        Column(Modifier.fillMaxSize().background(z.bg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.back, tr("वापस", "Back")) { if (section == "home") back() else section = "home" }
                Text(unit.title.pick(hindi), style = Type.heading, color = z.ink, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp))
                LangToggle { hindi = !hindi; model.touch() }
            }
            Box(Modifier.weight(1f)) {
                when (section) {
                    "reels" -> Reels(unit) { model.touch() }
                    "mock" -> ConceptMock(model, l, unit) { section = "home" }
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        when (section) {
                            "notes" -> Notes(unit, hindi)
                            "tricks" -> Tricks(unit, hindi) { model.touch() }
                            "games" -> PackGames(unit) { model.touch() }
                            "practice" -> Practice(model, l, unit)
                            "place" -> unit.activity?.let { a -> PlaceBoard(a, { model.touch() }) {} }
                            else -> PackHome(model, l, unit, hindi, go) { section = it; model.touch() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stars(n: Int, size: Int = 28) {
    Row(Modifier.semantics { contentDescription = "$n of 3 stars" }, horizontalArrangement = Arrangement.spacedBy((size / 6).dp)) {
        repeat(3) { i -> Icon3D(Ph.Star, if (i < n) "gold" else "grey", size.dp, glare = i < n) }
    }
}

@Composable
private fun PackHome(model: AppModel, l: Learning, unit: LessonUnit, hindi: Boolean, go: (String) -> Unit, open: (String) -> Unit) {
    val z = LocalZeu.current
    val stars = remember(model.version) { model.store.stars()[unit.id] ?: 0 }
    ClayCard(fill = if (stars > 0) z.okSoft else z.card) {
        Text(l.catalog.chapter(unit.chapter)?.name?.pick(hindi).orEmpty(), style = Type.eyebrow, color = z.accentInk)
        H2(unit.title.pick(hindi))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stars(stars); Spacer(Modifier.width(10.dp))
            Muted(when {
                stars > 0 -> tr("कॉन्सेप्ट क्लियर", "Concept cleared")
                unit.questions.size >= 4 -> tr("मॉक में 60% पर क्लियर", "Clear it with 60% in the mock")
                else -> tr("अभ्यास और रिवीज़न से पक्का करें", "Practise and review to make it stick")
            })
        }
    }
    if (unit.video.isNotEmpty() || unit.questions.isNotEmpty()) Btn(if (unit.video.isNotEmpty()) tr("पूरा पाठ: वीडियो से क्विज़ तक", "Full lesson: video to quiz")
        else tr("पूरा पाठ: विचार से क्विज़ तक", "Full lesson: idea to quiz"),
        Modifier.fillMaxWidth(), BtnKind.SECONDARY, leading = Icons.learn) { go("lesson/${unit.id}/own") }
    val tiles = buildList {
        add(Tile("notes", tr("मुख्य बातें", "Key points"), Ph.ListChecks, "blue"))
        if (unit.tricks.isNotEmpty()) add(Tile("tricks", tr("ट्रिक और शॉर्टकट", "Tricks & shortcuts"), Ph.Lightning, "amber"))
        if (unit.cards.isNotEmpty()) add(Tile("reels", tr("रील कार्ड", "Reel cards"), Ph.Cards, "pink"))
        if (unit.pairs.size >= 3 || unit.truths.size >= 3) add(Tile("games", tr("खेल", "Games"), Ph.GameController, "green"))
        unit.activity?.let { a -> add(Tile("place", a.title.pick(hindi), Ph.Target, "blue")) }
        if (unit.questions.isNotEmpty()) add(Tile("practice", tr("अभ्यास क्विज़", "Practice quiz"), Ph.Brain, "teal"))
        if (unit.questions.size >= 4) add(Tile("mock", tr("कॉन्सेप्ट मॉक", "Concept mock"), Ph.Timer, "violet"))
    }
    tiles.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { t ->
                ClayCard(Modifier.weight(1f), fill = if (t.id == "mock") z.accentSoft else null, onClick = { open(t.id) }, label = t.label) {
                    Icon3D(t.icon, t.tone, 52.dp)
                    Text(t.label, style = Type.bodyStrong, color = z.ink)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Notes(unit: LessonUnit, hindi: Boolean) {
    val z = LocalZeu.current
    val side = unit.side(hindi)
    ClayCard { Text(tr("एक विचार", "The idea"), style = Type.eyebrow, color = z.accentInk); Text(side.idea, style = if (unit.concept != null) Type.body else Type.sentence, color = z.ink) }
    unit.summary?.pick(hindi)?.let { points ->
        ClayCard {
            Text(tr("याद रखें", "Remember"), style = Type.eyebrow, color = z.accentInk)
            points.forEach { p -> Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Body(p) } }
        }
    }
    ClayCard {
        Text(tr("हल किया उदाहरण", "Worked example"), style = Type.eyebrow, color = z.accentInk)
        side.example.forEachIndexed { i, line -> Text(line, style = if (i == 0) Type.bodyStrong else Type.body, color = z.ink) }
    }
}

@Composable
private fun Tricks(unit: LessonUnit, hindi: Boolean, touch: () -> Unit) {
    val z = LocalZeu.current
    unit.tricks.forEach { both ->
        val t = both.pick(hindi)
        ClayCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.bolt, null, tint = z.warn); Spacer(Modifier.width(8.dp)); Text(t.name, style = Type.heading, color = z.ink)
            }
            Body(t.steps)
            Text(tr("क्यों काम करता है", "Why it works"), style = Type.label, color = z.ok); Body(t.why)
            Text(tr("कब काम नहीं करता", "When it fails"), style = Type.label, color = z.bad); Body(t.fails)
        }
    }
    LaunchedEffect(Unit) { touch() }
}

/** Short-video style cards: one per screen, swipe up for the next, tap to reveal. Light enough for entry-level phones. */
@Composable
private fun Reels(unit: LessonUnit, touch: () -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val pager = rememberPagerState { unit.cards.size }
    val open = remember { mutableStateMapOf<Int, Boolean>() }
    LaunchedEffect(pager.currentPage) { touch() }
    VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0) { page ->
        val card = unit.cards[page].pick(hi)
        val shown = open[page] == true
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(if (shown) z.accentSoft else z.card).border(2.dp, z.line, RoundedCornerShape(28.dp))
                .clickable(role = Role.Button, onClickLabel = tr("उत्तर देखें", "Reveal")) { open[page] = !shown; touch() }
                .padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(card.front, style = Type.display, color = z.ink, textAlign = TextAlign.Center)
                    if (shown) Text(card.back, style = Type.sentence, color = z.accentInk, textAlign = TextAlign.Center)
                    else Muted(tr("टैप करके देखें", "Tap to reveal"))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Muted("${page + 1} / ${unit.cards.size}")
                Muted(if (page + 1 < unit.cards.size) tr("ऊपर स्वाइप करें ↑", "Swipe up ↑") else tr("आख़िरी कार्ड", "Last card"))
            }
        }
    }
}

@Composable
private fun PackGames(unit: LessonUnit, touch: () -> Unit) {
    val games = buildList {
        if (unit.pairs.size >= 3) add("match" to tr("जोड़ी मिलाएँ", "Match"))
        if (unit.truths.size >= 3) add("truths" to tr("सही या गलत", "True or false"))
    }
    var game by rememberSaveable { mutableStateOf(games.first().first) }
    var result by remember(game) { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        games.forEach { (id, label) -> Chip(label, game == id, Modifier.weight(1f)) { game = id; touch() } }
    }
    val matchDone = tr("सब जोड़ियाँ मिल गईं!", "All pairs matched!")
    when (game) {
        "match" -> MatchGame(unit.pairs, touch) { mistakes -> result = matchDone + if (mistakes == 0) " ⭐" else "" }
        else -> TrueFalse(unit.truths, touch) { right -> result = "$right / ${unit.truths.size}" }
    }
    result?.let { ClayCard(fill = LocalZeu.current.okSoft) { H2(it) } }
}

/** Untimed, hints allowed, one question at a time; every answer feeds the review schedule. */
@Composable
private fun Practice(model: AppModel, l: Learning, unit: LessonUnit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val runId = remember { UUID.randomUUID().toString() }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var pick by remember(index) { mutableStateOf<Int?>(null) }
    var hinted by remember(index) { mutableStateOf(false) }
    var checked by remember(index) { mutableStateOf(false) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    if (index >= unit.questions.size) {
        LaunchedEffect(Unit) { if (right == unit.questions.size) model.celebrate() }
        ClayCard(fill = z.okSoft) {
            H2(tr("$right / ${unit.questions.size} सही", "$right of ${unit.questions.size} right"))
            Body(if (unit.questions.size >= 4) tr("अब कॉन्सेप्ट मॉक देकर स्टार जीतें।", "Now take the concept mock to win stars.")
                else tr("जो छूटे, वे रिवीज़न में नए सवाल के साथ लौटेंगे।", "What you missed comes back in review with a new question."))
            Btn(tr("फिर से", "Again"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) { index = 0; right = 0 }
        }
        return
    }
    val q = unit.questions[index]
    ClayCard {
        Muted("${index + 1} / ${unit.questions.size}")
        QuestionBlock(q, pick, checked, { pick = it; model.touch() }) { model.touch() }
        if (hinted && !checked) HintBox(q.side(hi).hint)
        if (checked) {
            Verdict(q, pick, hinted)
            if (pick != q.answer) { Text(tr("दूसरा तरीका", "Another way"), style = Type.label, color = z.accentInk); Body(q.side(hi).alternate) }
            Btn(tr("अगला", "Next"), Modifier.fillMaxWidth()) { index++ }
        } else {
            Btn(tr("उत्तर जाँचें", "Check"), Modifier.fillMaxWidth(), enabled = pick != null) {
                val fb = l.answer(runId, "practice", unit, q, pick!!, hinted)
                if (fb.correct) right++
                checked = true; model.changed()
            }
            if (!hinted) Btn(tr("संकेत", "Hint"), Modifier.fillMaxWidth(), BtnKind.TEXT, leading = Icons.bulb) { hinted = true }
        }
    }
}

/** Timed, all questions of this concept, the student's choice of negative marking. Stars for 60/75/90%. */
@Composable
private fun ConceptMock(model: AppModel, l: Learning, unit: LessonUnit, done: () -> Unit) {
    val z = LocalZeu.current
    val defaultMinus = remember {
        model.profile?.primary?.let { l.catalog.exam(it) }?.mock?.let { r -> if (r.plus > 0) r.minus / r.plus else 0.0 } ?: 0.25
    }
    var minus by rememberSaveable { mutableDoubleStateOf(MARKING.minByOrNull { kotlin.math.abs(it - defaultMinus) } ?: 0.25) }
    var started by rememberSaveable { mutableLongStateOf(0L) }
    val picks = remember { mutableStateMapOf<Int, Int>() }
    var cursor by rememberSaveable { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Learning.ConceptResult?>(null) }
    var marks by remember { mutableDoubleStateOf(0.0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val total = unit.questions.size
    val limit = total * 60_000L
    val runId = remember { UUID.randomUUID().toString() }

    fun submit() {
        if (result != null) return
        var correct = 0; var wrong = 0
        unit.questions.forEachIndexed { i, q ->
            val p = picks[i] ?: return@forEachIndexed
            if (l.answer(runId, "mock", unit, q, p, false).correct) correct++ else wrong++
        }
        marks = Clearance.marks(correct, wrong, minus)
        result = l.recordConceptMock(unit, (marks / total).coerceIn(0.0, 1.0)).also { if (it.stars == 3) model.celebrate() }
        model.changed()
    }

    if (started == 0L) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ClayCard {
                H2(tr("कॉन्सेप्ट मॉक", "Concept mock"))
                Body(tr("$total सवाल · $total मिनट · सही पर +1", "$total questions · $total min · +1 per right answer"))
                Text(tr("गलत उत्तर पर कटौती", "Cut per wrong answer"), style = Type.label, color = z.muted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MARKING.forEach { m -> Chip(markLabel(m), minus == m, Modifier.weight(1f)) { minus = m } }
                }
                Muted(tr("60% पर क्लियर ★ · 75% पर ★★ · 90% पर ★★★", "Clear at 60% ★ · 75% ★★ · 90% ★★★"))
            }
            Btn(tr("शुरू करें", "Start"), Modifier.fillMaxWidth(), leading = Icons.timer) { started = System.currentTimeMillis() }
        }
        return
    }
    val left = (limit - (now - started)).coerceAtLeast(0)
    val haptics = rememberHaptics()
    LaunchedEffect(result) {
        while (result == null) {
            delay(1000); now = System.currentTimeMillis()
            if (limit - (now - started) in 1..5_000) haptics.tick()
            if (now - started >= limit) { submit(); break }
        }
    }

    val r = result
    if (r != null) {
        MockReward(r, marks, total, minus, onRetry = { picks.clear(); cursor = 0; result = null; started = 0L }, onDone = done)
        return
    }
    val q = unit.questions[cursor]
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${cursor + 1} / $total", style = Type.heading, color = z.ink, modifier = Modifier.weight(1f))
            val warn = left < 30_000
            Pill("%d:%02d".format(left / 60000, (left / 1000) % 60), if (warn) z.bad else z.accentInk, if (warn) z.badSoft else z.accentSoft, Icons.timer)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ClayCard {
                QuestionBlock(q, picks[cursor], false, { picks[cursor] = it; model.touch() }) { model.touch() }
                if (picks.containsKey(cursor)) Btn(tr("उत्तर हटाएँ", "Clear answer"), kind = BtnKind.TEXT) { picks.remove(cursor) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(tr("पिछला", "Previous"), Modifier.weight(1f), BtnKind.SECONDARY, enabled = cursor > 0) { cursor-- }
            if (cursor + 1 < total) Btn(tr("अगला", "Next"), Modifier.weight(1f)) { cursor++ }
            else Btn(tr("जमा करें", "Submit"), Modifier.weight(1f)) { submit() }
        }
    }
}

@Composable
private fun MockReward(r: Learning.ConceptResult, marks: Double, total: Int, minus: Double, onRetry: () -> Unit, onDone: () -> Unit) {
    val z = LocalZeu.current
    val reduce = LocalReduceMotion.current
    val pop = remember { Animatable(if (reduce) 1f else 0.4f) }
    LaunchedEffect(Unit) { if (!reduce) pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { Stars(r.stars, 44) }
        H1(when (r.stars) { 3 -> tr("शानदार! पूरा कॉन्सेप्ट पक्का", "Brilliant! Concept mastered"); 2 -> tr("बहुत बढ़िया!", "Great job!")
            1 -> tr("कॉन्सेप्ट क्लियर!", "Concept cleared!")
            else -> if (total > 0 && marks / total >= 0.45) tr("लगभग पहुँच गए", "Almost there") else tr("थोड़ा और अभ्यास करें", "Keep practising") })
        val m = if (marks == Math.floor(marks)) marks.toLong().toString() else "%.2f".format(marks)
        Body(tr("$m / $total अंक", "$m / $total marks") + if (minus > 0) tr(" (कटौती ${markLabel(minus)})", " (cut ${markLabel(minus)})") else "")
        if (r.improved) Pill(tr("नया सबसे अच्छा", "New best"), z.ok, z.okSoft, Icons.trophy)
        r.newBadges.forEach { id -> MILESTONES.firstOrNull { it.id == id }?.let { b ->
            ClayCard(fill = z.okSoft) { Row(verticalAlignment = Alignment.CenterVertically) {
                Icon3D(Ph.Medal, "gold", 40.dp); Spacer(Modifier.width(12.dp))
                Text(tr("नया बैज: ${b.hi}", "New badge: ${b.en}"), style = Type.bodyStrong, color = z.ink) } }
        } }
        if (r.stars < 3) Muted(tr("सवाल दोबारा कल नए क्रम में आएँगे। फिर से कोशिश करें।", "Missed questions come back in review. Try again anytime."))
        Btn(tr("फिर से दें", "Try again"), Modifier.fillMaxWidth().heightIn(min = 56.dp), BtnKind.SECONDARY) { onRetry() }
        Btn(tr("पैक पर लौटें", "Back to pack"), Modifier.fillMaxWidth()) { onDone() }
    }
}
