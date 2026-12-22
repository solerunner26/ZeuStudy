package org.zeustudy.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.Sync
import org.zeustudy.app.data.objects
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.Origin
import java.util.UUID

private fun fmtScore(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else "%.2f".format(d).trimEnd('0').trimEnd('.')

@Composable
fun MockIntro(model: AppModel, back: () -> Unit, go: (String) -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val profile = model.profile ?: return
    var examId by rememberSaveable { mutableStateOf(profile.primary ?: profile.exams.first()) }
    val exam = l.catalog.exam(examId) ?: return
    val ok = l.canMock(exam)
    val past = remember(model.version) { model.store.mocks().filter { it.first == examId } }
    ScreenColumn {
        TopBar(back, tr("मिनी मॉक", "Mini mock"))
        if (profile.exams.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            profile.exams.forEach { id -> l.catalog.exam(id)?.let { e -> Chip(e.name.pick(hi), id == examId, Modifier.weight(1f)) { examId = id } } }
        }
        ClayCard {
            H2(exam.name.pick(hi))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Fact("${exam.mock.questions}", tr("सवाल", "questions")); Fact("${exam.mock.minutes}", tr("मिनट", "minutes"))
                Fact("+${fmtScore(exam.mock.plus)}", tr("सही पर", "right")); Fact("−${fmtScore(exam.mock.minus)}", tr("गलत पर", "wrong"))
            }
            Muted(tr("विषय मिले-जुले: ", "Mixed subjects: ") + exam.subjects.mapNotNull { l.catalog.subject(it)?.name?.pick(hi) }.joinToString(", "))
            Muted(tr("छोड़े गए सवाल पर अंक नहीं कटते। समय ख़त्म होने पर मॉक अपने आप जमा होगा।", "Skipped questions cost nothing. When time runs out, the mock is submitted for you."))
        }
        if (past.isNotEmpty()) ClayCard(fill = z.greySoft) {
            Text(tr("पिछला मॉक", "Last mock"), style = Type.eyebrow, color = z.muted)
            val last = past.first().third
            Body(tr("${fmtScore(last.optDouble("score"))} / ${fmtScore(last.optDouble("max"))} अंक · ${last.optInt("correct")} सही",
                "${fmtScore(last.optDouble("score"))} / ${fmtScore(last.optDouble("max"))} marks · ${last.optInt("correct")} right"))
        }
        if (ok) Btn(tr("शुरू करें", "Start"), Modifier.fillMaxWidth(), leading = Icons.timer) {
            val items = l.buildMock(exam)
            model.store.closeOpenRuns()
            val run = Store.Run(UUID.randomUUID().toString(), "mock", exam.id, "own", JSONObject().put("exam", exam.id)
                .put("items", JSONArray(items.map { JSONObject().put("u", it.unit.id).put("q", it.question.id) }))
                .put("cursor", 0).put("started", System.currentTimeMillis()), false)
            model.store.saveRun(r = run)
            go("mockrun/${run.id}")
        } else ClayCard(fill = z.warnSoft) {
            Body(tr("इस परीक्षा के अभी पर्याप्त सवाल नहीं हैं। नई सामग्री आने पर मॉक खुल जाएगा।", "There aren’t enough questions for this exam yet. The mock opens when more lessons arrive."))
        }
    }
}

@Composable
private fun Fact(big: String, small: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(big, style = Type.title, color = LocalZeu.current.ink); Muted(small)
    }
}

@Composable
fun MockRun(model: AppModel, runId: String, exit: () -> Unit) {
    val l = model.learning ?: return
    val store = model.store
    val z = LocalZeu.current
    val run = remember(runId) { store.run(runId) } ?: run { exit(); return }
    val data = run.data
    val exam = l.catalog.exam(data.getString("exam")) ?: run { exit(); return }
    val items = data.getJSONArray("items").objects()
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val t = tick
    fun save(change: JSONObject.() -> Unit) { data.change(); store.saveRun(r = run); tick++; model.touch() }
    val cursor = data.optInt("cursor")
    var hindi by rememberSaveable { mutableStateOf(model.hindi) }
    var navigator by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val limit = exam.mock.minutes * 60_000L
    val left = (limit - (now - data.getLong("started"))).coerceAtLeast(0)
    val done = data.optBoolean("done")

    fun submit() {
        if (data.optBoolean("done")) return
        val bySubject = JSONObject()
        var correct = 0; var wrong = 0; var attempted = 0
        for (it in items) {
            val u = l.byId[it.getString("u")] ?: continue
            val q = u.questions.firstOrNull { q -> q.id == it.getString("q") } ?: continue
            val s = bySubject.optJSONObject(u.subject) ?: JSONObject().put("total", 0).put("attempted", 0).put("correct", 0)
            s.put("total", s.getInt("total") + 1)
            if (it.has("pick")) {
                attempted++; s.put("attempted", s.getInt("attempted") + 1)
                val fb = l.answer(run.id, "mock", u, q, it.getInt("pick"), false)
                if (fb.correct) { correct++; s.put("correct", s.getInt("correct") + 1) } else wrong++
            }
            bySubject.put(u.subject, s)
        }
        val used = (System.currentTimeMillis() - data.getLong("started")).coerceAtMost(limit)
        val result = JSONObject().put("total", items.size).put("attempted", attempted).put("correct", correct)
            .put("score", Learning.score(exam.mock, correct, wrong)).put("max", items.size * exam.mock.plus)
            .put("seconds", used / 1000).put("subjects", bySubject)
        store.saveMock(run.id, exam.id, System.currentTimeMillis(), result)
        save { put("done", true).put("result", result) }
        store.saveRun(r = run.copy(done = true))
        l.checkBadges()
        Sync.now(model.appContext)
        model.changed()
    }

    LaunchedEffect(done) { while (!done) { delay(1000); now = System.currentTimeMillis(); if (now - data.getLong("started") >= limit) { submit(); break } } }
    DisposableEffect(runId) { val sid = model.beginStudy(Origin.OWN, null, kind = "mock", session = runId); onDispose { model.endStudy(sid) } }
    BackHandler { if (navigator) navigator = false else exit() }

    CompositionLocalProvider(LocalHindi provides hindi) {
        if (done) { MockResults(model, exam, items, data.getJSONObject("result"), run.id, exit); return@CompositionLocalProvider }
        val slot = items[cursor]
        val unit = l.byId[slot.getString("u")]
        val q = unit?.questions?.firstOrNull { it.id == slot.getString("q") }
        // Plain values, not the mutable JSON, so the cards below redraw after every pick/clear/flag (strong skipping).
        val picked = slot.optInt("pick", -1).takeIf { it >= 0 }
        val flagged = slot.optBoolean("flag")
        Column(Modifier.fillMaxSize().background(z.bg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.close, tr("सेव करके बाहर जाएँ", "Save and exit"), exit)
                Text("${cursor + 1} / ${items.size}", style = Type.heading, color = z.ink, modifier = Modifier.weight(1f).padding(start = 4.dp))
                val warn = left < 60_000
                Pill("%d:%02d".format(left / 60000, (left / 1000) % 60), if (warn) z.bad else z.accentInk, if (warn) z.badSoft else z.accentSoft, Icons.timer,
                    Modifier.semantics { contentDescription = "${left / 60000} min left" })
                Spacer(Modifier.width(4.dp))
                LangToggle { hindi = !hindi }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (navigator) {
                    H2(tr("सभी सवाल", "All questions"))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Legend(z.accent, tr("उत्तर दिया", "Answered")); Legend(z.warn, tr("बाद में देखें", "Flagged")); Legend(z.line, tr("बाकी", "Not answered"))
                    }
                    items.chunked(5).forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { c, it ->
                                val i = r * 5 + c
                                val answered = it.has("pick"); val flag = it.optBoolean("flag")
                                Box(Modifier.weight(1f).size(52.dp).clip(RoundedCornerShape(14.dp))
                                    .background(if (answered) z.accentSoft else z.card)
                                    .border(2.dp, when { i == cursor -> z.accent; flag -> z.warn; else -> z.line }, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { save { put("cursor", i) }; navigator = false }
                                    .semantics { contentDescription = "${i + 1}" + (if (answered) ", answered" else "") + (if (flag) ", flagged" else "") },
                                    contentAlignment = Alignment.Center) {
                                    Text("${i + 1}", style = Type.bodyStrong, color = z.ink)
                                }
                            }
                            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else if (unit != null && q != null) ClayCard {
                    Text(l.catalog.subject(unit.subject)?.name?.pick(hindi).orEmpty(), style = Type.eyebrow, color = z.accentInk)
                    QuestionBlock(q, picked, false, { i -> slot.put("pick", i); save {} }) { model.touch() }
                    if (picked != null) Btn(tr("उत्तर हटाएँ", "Clear answer"), kind = BtnKind.TEXT) { slot.remove("pick"); save {} }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(tr("पिछला", "Previous"), Modifier.weight(1f), BtnKind.SECONDARY, enabled = cursor > 0) { save { put("cursor", cursor - 1) } }
                    Btn(if (flagged) tr("चिह्न हटाएँ", "Unflag") else tr("बाद में", "Flag"), Modifier.weight(1f), BtnKind.SECONDARY, leading = Icons.flag) {
                        slot.put("flag", !flagged); save {}
                    }
                    Btn(if (cursor + 1 < items.size) tr("अगला", "Next") else tr("सभी", "All"), Modifier.weight(1f)) {
                        if (cursor + 1 < items.size) save { put("cursor", cursor + 1) } else navigator = true
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(if (navigator) tr("सवाल पर लौटें", "Back to question") else tr("सभी सवाल", "All questions"), Modifier.weight(1f), BtnKind.TEXT) { navigator = !navigator }
                    Btn(tr("जमा करें", "Submit"), Modifier.weight(1f), BtnKind.TEXT) { confirm = true }
                }
            }
        }
        if (confirm) {
            val answered = items.count { it.has("pick") }
            val flagged = items.count { it.optBoolean("flag") }
            AlertDialog(onDismissRequest = { confirm = false }, containerColor = z.card,
                title = { Text(tr("मॉक जमा करें?", "Submit the mock?"), style = Type.title, color = z.ink) },
                text = { Body(tr("उत्तर: $answered · बाकी: ${items.size - answered} · चिह्नित: $flagged\nजमा करने के बाद उत्तर नहीं बदलेंगे।",
                    "Answered: $answered · Not answered: ${items.size - answered} · Flagged: $flagged\nAnswers lock once you submit.")) },
                confirmButton = { TextButton(onClick = { confirm = false; submit() }) { Text(tr("जमा करें", "Submit"), color = z.accentInk) } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("जाँचते रहें", "Keep checking"), color = z.muted) } })
        }
    }
}

@Composable
private fun MockResults(model: AppModel, exam: org.zeustudy.app.data.Exam, items: List<JSONObject>, result: JSONObject, runId: String, exit: () -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var open by remember { mutableIntStateOf(-1) }
    val previous = remember { model.store.mocks().filter { it.first == exam.id }.drop(1).firstOrNull()?.third }
    val correct = result.optInt("correct"); val attempted = result.optInt("attempted"); val total = result.optInt("total")
    Column(Modifier.fillMaxSize().background(z.bg)) {
        TopBar(exit, tr("नतीजे", "Results"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ClayCard {
                Text(exam.name.pick(hi), style = Type.eyebrow, color = z.accentInk)
                H1("${fmtScore(result.optDouble("score"))} / ${fmtScore(result.optDouble("max"))}")
                Muted(tr("$correct सही · ${attempted - correct} गलत · ${total - attempted} छोड़े · ${result.optLong("seconds") / 60} मिनट",
                    "$correct right · ${attempted - correct} wrong · ${total - attempted} skipped · ${result.optLong("seconds") / 60} min"))
                if (attempted > 0) Muted(tr("सटीकता ${correct * 100 / attempted}%", "Accuracy ${correct * 100 / attempted}%"))
            }
            // What improved: compare with the previous mock of the same exam, never with other people.
            previous?.let { p ->
                val delta = result.optDouble("score") - p.optDouble("score")
                val accNow = if (attempted > 0) correct * 100 / attempted else 0
                val accThen = if (p.optInt("attempted") > 0) p.optInt("correct") * 100 / p.optInt("attempted") else 0
                ClayCard(fill = if (delta >= 0) z.okSoft else z.greySoft) {
                    Text(tr("पिछली बार से", "Since last time"), style = Type.eyebrow, color = if (delta >= 0) z.ok else z.muted)
                    Body(when {
                        delta > 0 -> tr("${fmtScore(delta)} अंक ज़्यादा।", "${fmtScore(delta)} marks more.")
                        delta == 0.0 -> tr("अंक उतने ही।", "Same marks.")
                        else -> tr("इस बार ${fmtScore(-delta)} अंक कम। एक मॉक से नतीजा तय नहीं होता।", "${fmtScore(-delta)} marks fewer. One mock is not the whole story.")
                    })
                    if (accNow > accThen) Body(tr("सटीकता $accThen% से $accNow% हुई।", "Accuracy went from $accThen% to $accNow%."))
                }
            }
            ClayCard {
                Text(tr("विषय के हिसाब से", "By subject"), style = Type.eyebrow, color = z.muted)
                val subjects = result.optJSONObject("subjects") ?: JSONObject()
                subjects.keys().forEach { s ->
                    val o = subjects.getJSONObject(s)
                    val a = o.optInt("attempted"); val c = o.optInt("correct")
                    val note = when {
                        a == 0 -> tr("सभी छोड़े", "All skipped")
                        a < 4 -> tr("कम सवाल, पक्का कहना मुश्किल", "Too few to judge")
                        c * 5 >= a * 4 -> tr("मज़बूत", "Strong")
                        a - c >= 3 -> tr("दोहराएँ", "Worth reviewing")
                        else -> tr("मिला-जुला", "Mixed")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Body(l.catalog.subject(s)?.name?.pick(hi) ?: s); Muted("$c/${o.optInt("total")} · $note")
                    }
                }
            }
            // Weak chapters only with enough evidence: at least 3 answered with half or more wrong.
            val byChapter = items.filter { it.has("pick") }.groupBy { l.byId[it.getString("u")]?.chapter }
            val weak = byChapter.filter { (_, rows) -> rows.size >= 3 && rows.count { r -> l.byId[r.getString("u")]?.questions?.firstOrNull { it.id == r.getString("q") }?.answer != r.getInt("pick") } * 2 >= rows.size }
            ClayCard {
                Text(tr("आगे क्या करें", "What to try next"), style = Type.eyebrow, color = z.muted)
                if (weak.isEmpty()) Body(tr("किसी एक अध्याय को कमज़ोर कहने के लिए अभी पर्याप्त सवाल नहीं हैं। ग़लत सवालों के हल नीचे देखें।",
                    "Not enough evidence to call any one chapter weak. Review the solutions below."))
                weak.keys.filterNotNull().forEach { ch ->
                    val name = l.catalog.chapter(ch)?.name?.pick(hi) ?: ch
                    Btn(tr("$name का अभ्यास", "Practise $name"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) {
                        startSession(model, "practice", "own", ch)?.let { id -> exit(); model.pendingRoute = "session/$id" }
                    }
                }
            }
            Text(tr("उत्तर और कारण", "Answers and reasons"), style = Type.heading, color = z.ink)
            items.forEachIndexed { i, it ->
                val u = l.byId[it.getString("u")] ?: return@forEachIndexed
                val q = u.questions.firstOrNull { x -> x.id == it.getString("q") } ?: return@forEachIndexed
                val pick = it.optInt("pick", -1).takeIf { p -> p >= 0 }
                val label = when (pick) { null -> tr("छोड़ा", "Skipped"); q.answer -> tr("सही", "Right"); else -> tr("गलत", "Wrong") }
                ClayCard(onClick = { open = if (open == i) -1 else i }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${i + 1}. ${u.title.pick(hi)}", style = Type.bodyStrong, color = z.ink, modifier = Modifier.weight(1f))
                        Pill(label, when (pick) { null -> z.muted; q.answer -> z.ok; else -> z.bad }, when (pick) { null -> z.greySoft; q.answer -> z.okSoft; else -> z.badSoft })
                    }
                    if (open == i) { QuestionBlock(q, pick, true, {}) {}; Verdict(q, pick, false) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding()) {
            Btn(tr("आज पर लौटें", "Back to Today"), Modifier.fillMaxWidth()) { model.pendingRoute = "today" }
        }
    }
}
