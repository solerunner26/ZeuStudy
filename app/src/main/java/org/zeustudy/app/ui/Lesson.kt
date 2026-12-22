package org.zeustudy.app.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Question
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.epochDay
import org.zeustudy.app.data.objects
import org.zeustudy.app.data.paragraphs
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.LessonFlow
import org.zeustudy.app.domain.Origin
import java.util.UUID

/**
 * Stages present in this lesson, in teaching order. Optional parts are skipped when a lesson does not have them.
 * Format v2 (a unit with `concept`): teach the concept, then worked examples, then "Your turn"; tricks come after the
 * student has tried it. Older units keep "One idea" → tricks → worked example → solve.
 */
fun stagesFor(u: LessonUnit): List<String> = buildList {
    if (u.video.isNotEmpty()) add("video")
    if (u.concept != null) {
        add("concept")
        if (u.worked.isNotEmpty()) add("worked")
        add("solve")
        if (u.tricks.isNotEmpty()) add("tricks")
    } else {
        add("idea")
        if (u.tricks.isNotEmpty()) add("tricks")
        add("worked")
        add("solve")
    }
    if (u.cards.size >= 3 || u.pairs.size >= 3 || u.truths.size >= 3) add("play")
    if (u.activity != null) add("place")
    if (u.questions.size >= 4) add("quiz")
    if (u.summary != null) add("summary")
    add("end")
}

private fun questionSlots(l: Learning, u: LessonUnit, count: Int, exclude: Set<String>): JSONArray {
    val out = JSONArray(); val used = exclude.toMutableSet()
    repeat(count) {
        val q = l.pickQuestion(u, recall = false, exclude = used)
        if (used.add(q.id)) out.put(JSONObject().put("q", q.id))
    }
    return out
}

/** "Your turn" slots: format v2 picks 3 to 5 questions easy → hard by level; older units keep two picked questions. */
private fun solveSlots(l: Learning, u: LessonUnit): JSONArray {
    if (u.concept == null) return questionSlots(l, u, minOf(2, u.questions.size), emptySet())
    val count = LessonFlow.solveCount(u.questions.size)
    val seen = l.store.seenQuestions(u.id)
    val ladder = LessonFlow.ladder(u.questions, count, seen = { seen[it.id] ?: 0L })
        ?: return questionSlots(l, u, count, emptySet())
    return JSONArray().apply { ladder.forEach { put(JSONObject().put("q", it.id)) } }
}

@Composable
fun LessonScreen(model: AppModel, unitId: String, originName: String, exit: () -> Unit, go: (String) -> Unit) {
    val l = model.learning ?: return
    val unit = l.byId[unitId] ?: run { LaunchedEffect(Unit) { exit() }; return }
    val z = LocalZeu.current
    val ctx = LocalContext.current
    val origin = if (originName == "path") Origin.PATH else Origin.OWN
    val store = model.store
    val stages = remember(unit) { stagesFor(unit) }
    val run = remember(unitId) {
        store.openRun()?.takeIf { it.mode == "lesson" && it.ref == unitId } ?: run {
            store.closeOpenRuns()
            l.openUnit(unit)
            Store.Run(UUID.randomUUID().toString(), "lesson", unitId, originName,
                JSONObject().put("stage", stages.first()).put("revealed", 1), false).also { store.saveRun(r = it) }
        }
    }
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val t = tick
    val data = run.data
    fun save(change: JSONObject.() -> Unit) { data.change(); store.saveRun(r = run); tick++; model.touch() }
    val stage = LessonFlow.resolveStage(data.optString("stage").ifEmpty { null }, stages)
    val screens = remember(unit) { LessonFlow.conceptScreens(unit) }
    val cstep = data.optInt("cstep", 0).coerceIn(0, (screens.size - 1).coerceAtLeast(0))
    val cpara = data.optInt("cpara", 1)
    val wex = data.optInt("wex", 0).coerceIn(0, (unit.worked.size - 1).coerceAtLeast(0))
    fun wshown(i: Int) = data.optJSONObject("wsteps")?.optInt("$i", 0) ?: 0
    val revealed = data.optInt("revealed", 1)   // plain value so the worked example redraws on each step (strong skipping)
    fun next() {
        val i = stages.indexOf(stage)
        val n = stages.getOrNull(i + 1) ?: "end"
        if (stages.indexOf(n) > stages.indexOf("solve") && store.states()[unit.id]?.finished == null) l.finishLesson(unit)
        if (n == "end") { l.checkBadges(); model.changed() }
        save {
            if (n == "solve" && optJSONObject("solve") == null) put("solve", JSONObject().put("slots", solveSlots(l, unit)).put("cursor", 0))
            put("stage", n)
        }
    }
    // A run saved mid-way may sit on "solve" without slots (e.g. an older version, or a stage list that changed): add them.
    LaunchedEffect(stage) { if (stage == "solve" && data.optJSONObject("solve") == null) save { put("solve", JSONObject().put("slots", solveSlots(l, unit)).put("cursor", 0)) } }
    var hindi by rememberSaveable { mutableStateOf(model.hindi) }
    var reporting by remember { mutableStateOf(false) }

    DisposableEffect(unitId) { val sid = model.beginStudy(origin, unit.chapter, kind = "lesson", unit = unit.id, session = run.id); onDispose { model.endStudy(sid) } }
    BackHandler { exit() }

    CompositionLocalProvider(LocalHindi provides hindi) {
        val side = unit.side(hindi)
        Column(Modifier.fillMaxSize().background(z.bg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.close, tr("सेव करके बाहर जाएँ", "Save and exit"), exit)
                StepBar(stages.indexOf(stage) + 1, stages.size, Modifier.weight(1f).padding(horizontal = 8.dp))
                LangToggle { hindi = !hindi; model.touch() }
                IconAction(Icons.flag, tr("समस्या बताएँ", "Report an issue")) { reporting = true }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(stage, cstep, wex) { scroll.scrollTo(0) }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Eyebrow(stage, unit.concept != null)
                when (stage) {
                    "video" -> VideoStage(model, unit, hindi)
                    "idea" -> ClayCard {
                        H2(side.title)
                        Text(side.idea, style = Type.sentence, color = z.ink)
                        Muted(l.catalog.chapter(unit.chapter)?.name?.pick(hindi).orEmpty())
                    }
                    "tricks" -> unit.tricks.forEachIndexed { i, both ->
                        val tr0 = both.pick(hindi)
                        var open by rememberSaveable(i) { mutableStateOf(false) }
                        ClayCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.bolt, null, tint = z.warn); Spacer(Modifier.width(8.dp)); Text(tr0.name, style = Type.heading, color = z.ink)
                            }
                            Text(tr0.steps, style = Type.body, color = z.ink)
                            if (open) {
                                Labelled(tr("यह क्यों काम करता है", "Why it works"), tr0.why, z.ok)
                                Labelled(tr("कब काम नहीं करता", "When it fails"), tr0.fails, z.bad)
                            } else Btn(tr("क्यों और कब नहीं", "Why, and when not"), kind = BtnKind.TEXT) { open = true; model.touch() }
                        }
                    }
                    "concept" -> ConceptStage(unit, hindi, screens, cstep, cpara, l.catalog.chapter(unit.chapter)?.name?.pick(hindi).orEmpty())
                    "worked" -> if (unit.concept != null) WorkedStage(unit.worked.map { it.pick(hindi) }, wex, ::wshown) { i -> save { put("wex", i) } }
                    else ClayCard {
                        side.example.take(revealed.coerceAtLeast(1)).forEachIndexed { i, line ->
                            Row(verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(if (i == 0) z.greySoft else z.accentSoft), contentAlignment = Alignment.Center) {
                                    Text(if (i == 0) "?" else "$i", style = Type.label, color = z.accentInk)
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(line, style = if (i == 0) Type.bodyStrong else Type.body, color = z.ink)
                            }
                        }
                    }
                    "solve", "quiz" -> Round(model, run.id, unit, data, stage, hindi, version = t) { save {} }
                    "play" -> PlayStage(unit, data, version = t, { model.touch() }) { save {} }
                    "place" -> unit.activity?.let { a -> PlaceBoard(a, { model.touch() }) { right -> if (data.optInt("placed", -1) != right) save { put("placed", right) } } }
                    "summary" -> ClayCard {
                        unit.summary?.pick(hindi)?.forEach { p ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Body(p)
                            }
                        }
                    }
                    "end" -> EndCard(model, unit)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (stage) {
                    "video" -> {
                        Btn(if (unit.concept != null) tr("आगे: अवधारणा समझें", "Next: understand the concept") else tr("आगे: विचार समझें", "Next: the idea"),
                            Modifier.fillMaxWidth()) { next() }
                        if (!isOnline(ctx)) Muted(tr("वीडियो के लिए इंटरनेट चाहिए। बाकी पाठ बिना इंटरनेट चलेगा।", "The video needs internet. The rest of the lesson works offline."))
                    }
                    "concept" -> if (screens.getOrNull(cstep) == "check") {
                        Btn(tr("हाँ, समझ आ गया", "Yes, I understand"), Modifier.fillMaxWidth(), leading = Icons.check) { next() }
                        Btn(tr("फिर से समझाएँ", "Explain again"), Modifier.fillMaxWidth(), BtnKind.SECONDARY, leading = Icons.review) {
                            save { put("cstep", 0).put("cpara", 1).put("again", optInt("again", 0) + 1) }
                        }
                    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (cstep > 0) Btn(tr("पीछे", "Back"), Modifier.weight(1f), BtnKind.SECONDARY) { save { put("cstep", cstep - 1) } }
                        val paras = paragraphs(side.idea).size
                        Btn(tr("आगे", "Next"), Modifier.weight(2f)) {
                            if (screens.getOrNull(cstep) == "understand" && cpara < paras) save { put("cpara", cpara + 1) }
                            else save { put("cstep", cstep + 1) }
                        }
                    }
                    "worked" -> if (unit.concept != null) {
                        val w = unit.worked.getOrNull(wex)?.pick(hindi)
                        val shown = wshown(wex)
                        if (w != null && shown < w.reveals) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn(tr("अगला चरण", "Next step") + " (${shown + 1}/${w.reveals})", Modifier.weight(2f)) {
                                save { put("wsteps", (optJSONObject("wsteps") ?: JSONObject()).put("$wex", shown + 1)) }
                            }
                            Btn(tr("सब दिखाएँ", "Show all"), Modifier.weight(1f), BtnKind.TEXT) {
                                save { put("wsteps", (optJSONObject("wsteps") ?: JSONObject()).put("$wex", w.reveals)) }
                            }
                        } else if (wex < unit.worked.lastIndex) Btn(tr("अगला उदाहरण", "Next example"), Modifier.fillMaxWidth()) { save { put("wex", wex + 1) } }
                        else Btn(tr("अब खुद हल करें", "Your turn"), Modifier.fillMaxWidth()) { next() }
                    } else {
                        if (revealed < side.example.size) Btn(tr("अगला चरण", "Next step"), Modifier.fillMaxWidth()) { save { put("revealed", revealed + 1) } }
                        else Btn(tr("खुद हल करें", "Solve it yourself"), Modifier.fillMaxWidth()) { next() }
                    }
                    "solve" -> if (roundDone(data, "solve")) Btn(tr("आगे", "Continue"), Modifier.fillMaxWidth()) {
                        if ("quiz" in stages) {
                            val used = data.getJSONObject("solve").getJSONArray("slots").objects().map { it.getString("q") }.toSet()
                            save { put("quiz", JSONObject().put("slots", questionSlots(l, unit, minOf(if (unit.day != null) 14 else 3, unit.questions.size - used.size).coerceAtLeast(1), used)).put("cursor", 0)) }
                        }
                        next()
                    }
                    "quiz" -> if (roundDone(data, "quiz")) Btn(tr("आगे", "Continue"), Modifier.fillMaxWidth()) { next() }
                    "end" -> {
                        val nextUnit = l.nextInPath(unit.subject)
                        if (nextUnit != null && nextUnit.id != unit.id) Btn(tr("अगला पाठ", "Next lesson"), Modifier.fillMaxWidth()) {
                            store.saveRun(r = run.copy(done = true)); go("lesson/${nextUnit.id}/$originName")
                        }
                        Btn(packLabel(unit), Modifier.fillMaxWidth(), BtnKind.SECONDARY, leading = Icons.trophy) {
                            store.saveRun(r = run.copy(done = true)); go("pack/${unit.id}")
                        }
                        Btn(tr("आज पर लौटें", "Back to Today"), Modifier.fillMaxWidth(), if (nextUnit != null) BtnKind.SECONDARY else BtnKind.PRIMARY) {
                            store.saveRun(r = run.copy(done = true)); model.changed(); model.pendingRoute = "today"
                        }
                    }
                    else -> Btn(when (stage) { "idea" -> if ("tricks" in stages) tr("आसान ट्रिक देखें", "See the easy tricks") else tr("उदाहरण देखें", "See an example")
                        "tricks" -> if (unit.concept != null) tr("आगे", "Continue") else tr("उदाहरण देखें", "See an example"); "play", "place" -> tr("आगे", "Continue"); else -> tr("पाठ पूरा करें", "Finish lesson") },
                        Modifier.fillMaxWidth()) { next() }
                }
            }
        }
        if (reporting) ReportDialog(model, unit, null) { reporting = false }
    }
}

@Composable
private fun Eyebrow(stage: String, v2: Boolean) {
    val z = LocalZeu.current
    val label = when (stage) {
        "video" -> tr("वीडियो से समझें", "Watch"); "idea" -> tr("एक विचार", "One idea"); "tricks" -> tr("आसान ट्रिक", "Easy tricks")
        "concept" -> tr("अवधारणा समझें", "Understand the concept")
        "worked" -> if (v2) tr("हल किए उदाहरण", "Worked examples") else tr("हल किया उदाहरण", "Worked example"); "solve" -> tr("खुद हल करें", "Your turn"); "play" -> tr("खेलकर याद करें", "Play to remember")
        "place" -> tr("सही जगह पर रखें", "Put it in place"); "quiz" -> tr("छोटा क्विज़", "Quick quiz"); "summary" -> tr("याद रखें", "Remember"); else -> ""
    }
    if (label.isNotEmpty()) Text(label, style = Type.eyebrow, color = z.accentInk)
}

@Composable
private fun Labelled(label: String, text: String, color: androidx.compose.ui.graphics.Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LocalZeu.current.greySoft).padding(12.dp)) {
        Text(label, style = Type.label, color = color); Body(text)
    }
}

@Composable
private fun VideoStage(model: AppModel, unit: LessonUnit, hindi: Boolean) {
    val z = LocalZeu.current
    val ctx = LocalContext.current
    val video = unit.videoFor(hindi) ?: return
    var failed by remember(video.id) { mutableStateOf(false) }
    if (isOnline(ctx) && !failed) {
        YouTubePlayer(video, hindi, onPlaying = { model.videoPlaying = it; model.touch() }) { failed = true }
    } else ClayCard(fill = z.greySoft) {
        Icon(Icons.offline, null, tint = z.muted)
        Body(if (failed) tr("यह वीडियो ऐप में नहीं चल सकता।", "This video can’t play inside the app.")
            else tr("इंटरनेट मिलने पर वीडियो यहीं दिखेगा।", "The video plays here when you’re online."))
        if (failed) Btn(tr("YouTube में खोलें", "Open in YouTube"), kind = BtnKind.SECONDARY) { openInYouTube(ctx, video.id) }
    }
    Text(video.title, style = Type.bodyStrong, color = z.ink)
    Muted(video.channel + if (video.seconds > 0) " · ${video.seconds / 60} " + tr("मिनट", "min") else "")
}

private fun roundDone(data: JSONObject, key: String): Boolean {
    val r = data.optJSONObject(key) ?: return false
    val slots = r.getJSONArray("slots").objects()
    return slots.isNotEmpty() && slots.all { it.has("correct") }
}

/** Solve (hints allowed, a wrong answer shows another way) or quiz (no hints). Each answer is recorded once. */
@Composable
private fun Round(model: AppModel, runId: String, unit: LessonUnit, data: JSONObject, key: String, hindi: Boolean,
                  version: Int, saved: () -> Unit) {
    // `version` changes on every save. It must be READ here: Compose ignores unused parameters when deciding whether to
    // skip, so an unused `version` would never trigger a redraw. Values are then read into locals before each card lambda.
    val l = model.learning ?: return
    val z = LocalZeu.current
    val r = data.optJSONObject(key) ?: return
    val slots = remember(version, key) { r.getJSONArray("slots").objects() }
    val quiz = key == "quiz"
    if (quiz && slots.all { it.has("correct") }) {
        val right = slots.count { it.optBoolean("correct") }
        LaunchedEffect(Unit) { if (right == slots.size) model.celebrate() }
        ClayCard(fill = if (right == slots.size) z.okSoft else z.card) {
            H2(tr("$right / ${slots.size} सही", "$right of ${slots.size} right"))
            Body(if (right == slots.size) tr("बढ़िया! यह विचार कुछ दिन बाद नए सवाल के साथ लौटेगा।", "Great! This idea comes back in a few days with a fresh question.")
                else tr("जो छूटे वे कल नए उदाहरण के साथ फिर आएँगे।", "What you missed comes back tomorrow with a new example."))
        }
        return
    }
    // One question at a time. After Check the verdict stays until the student taps "Next question", so the next
    // question never appears silently below the fold. "seen" marks a verdict the student has moved past.
    val cursor = slots.indexOfFirst { !(it.has("correct") && it.optBoolean("seen")) }.let { if (it < 0) slots.lastIndex else it }
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(cursor) { if (cursor > 0) requester.bringIntoView() }
    slots.subList(cursor, cursor + 1).forEach { slot ->
        val i = cursor
        val q: Question = unit.questions.firstOrNull { it.id == slot.getString("q") } ?: return@forEach
        val answered = slot.has("correct")
        val picked = slot.optInt("pick", -1).takeIf { it >= 0 }
        val hinted = slot.optBoolean("hint")
        val improved = slot.optBoolean("improved")
        val correct = slot.optBoolean("correct")
        ClayCard(Modifier.bringIntoViewRequester(requester)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Muted("${i + 1} / ${slots.size}", Modifier.weight(1f))
                if (!quiz) LevelPill(q.level)
            }
            QuestionBlock(q, picked, answered, { p -> slot.put("pick", p); saved() }) { model.touch() }
            if (!answered && hinted) HintBox(q.side(hindi).hint)
            if (answered) {
                Verdict(q, picked, hinted,
                    if (improved) tr("पिछली बार की गलती इस बार नहीं हुई।", "Last time this tripped you up. Not today.") else null)
                if (!correct) Labelled(tr("दूसरा तरीका", "Another way"), q.side(hindi).alternate, z.accentInk)
                if (i < slots.lastIndex) Btn(tr("अगला सवाल", "Next question"), Modifier.fillMaxWidth()) { slot.put("seen", true); saved() }
            } else {
                Btn(tr("उत्तर जाँचें", "Check"), Modifier.fillMaxWidth(), enabled = picked != null) {
                    val fb = l.answer(runId, "lesson", unit, q, slot.getInt("pick"), slot.optBoolean("hint"))
                    slot.put("correct", fb.correct).put("improved", fb.improved)
                    saved(); model.changed()
                }
                if (!quiz && !hinted) Btn(tr("संकेत", "Hint"), Modifier.fillMaxWidth(), BtnKind.TEXT, leading = Icons.bulb) { slot.put("hint", true); saved() }
            }
        }
    }
}

/** "Full pack" lists only what this concept actually has, so the button never promises missing content. */
@Composable
private fun packLabel(unit: LessonUnit): String {
    val parts = buildList {
        if (unit.questions.size >= 4) add(tr("मॉक", "mock"))
        if (unit.cards.isNotEmpty()) add(tr("रील", "reels"))
        if (unit.pairs.size >= 3 || unit.truths.size >= 3) add(tr("खेल", "games"))
    }
    return if (parts.isEmpty()) tr("पूरा पैक: मुख्य बातें और अभ्यास", "Full pack: key points and practice")
    else tr("पूरा पैक: ", "Full pack: ") + parts.joinToString(", ")
}

@Composable
private fun PlayStage(unit: LessonUnit, data: JSONObject, version: Int, touch: () -> Unit, saved: () -> Unit) {
    // Read `version` (see Round): recomputed on every save so the ✓ marks redraw.
    val played = remember(version) { data.optJSONObject("played")?.keys()?.asSequence()?.toSet().orEmpty() }
    val z = LocalZeu.current
    val games = buildList {
        if (unit.cards.size >= 3) add("cards" to tr("फ़्लैशकार्ड", "Flashcards"))
        if (unit.pairs.size >= 3) add("match" to tr("जोड़ी मिलाएँ", "Match"))
        if (unit.truths.size >= 3) add("truths" to tr("सही या गलत", "True or false"))
    }
    var game by rememberSaveable { mutableStateOf(games.first().first) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        games.forEach { (id, label) -> Chip(label + if (id in played) " ✓" else "", game == id, Modifier.weight(1f)) { game = id; touch() } }
    }
    fun done(score: Int) { data.put("played", (data.optJSONObject("played") ?: JSONObject()).put(game, score)); saved() }
    when (game) {
        "cards" -> Flashcards(unit.cards, touch) { known -> done(known) }
        "match" -> MatchGame(unit.pairs, touch) { mistakes -> done(mistakes) }
        else -> TrueFalse(unit.truths, touch) { right -> done(right) }
    }
    if (game in played) Muted(tr("चाहें तो दूसरा खेल भी खेलें, या आगे बढ़ें।", "Try another game, or continue."))
}

@Composable
private fun EndCard(model: AppModel, unit: LessonUnit) {
    val z = LocalZeu.current
    val s = model.store.states()[unit.id]
    val days = ((s?.dueDay ?: (epochDay() + 1)) - epochDay()).coerceAtLeast(1)
    ClayCard {
        Icon3D(Ph.Trophy, "gold", 60.dp)
        H2(tr("पाठ पूरा", "Lesson done"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(tr("रिवीज़न", "Revision")); Text(tr("$days दिन में, नए सवालों के साथ", "in $days day${if (days > 1) "s" else ""}, with new questions"), style = Type.bodyStrong, color = z.ink)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(tr("आज", "Today")); Text(tr("${model.store.day().totalMs / 60000} मिनट", "${model.store.day().totalMs / 60000} min"), style = Type.bodyStrong, color = z.ink)
        }
    }
}
