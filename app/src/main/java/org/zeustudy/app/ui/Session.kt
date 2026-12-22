package org.zeustudy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.objects
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.Origin
import java.util.UUID

/** Builds a recall or practice run and returns its id, or null when there is nothing to study. */
fun startSession(model: AppModel, mode: String, origin: String, chapter: String? = null, limit: Int = 8): String? {
    val l = model.learning ?: return null
    val slots = JSONArray()
    when (mode) {
        "recall" -> l.due().take(limit).forEach { u -> slots.put(JSONObject().put("u", u.id).put("q", l.pickQuestion(u, recall = true).id)) }
        else -> {
            val pool = l.units.filter { it.chapter == chapter }.ifEmpty { return null }
            val used = mutableSetOf<String>()
            var i = 0
            while (slots.length() < minOf(5, pool.sumOf { it.questions.size }) && i < 50) {
                val u = pool[i % pool.size]; i++
                val q = l.pickQuestion(u, recall = false, exclude = used)
                if (used.add(q.id)) slots.put(JSONObject().put("u", u.id).put("q", q.id))
            }
        }
    }
    if (slots.length() == 0) return null
    model.store.closeOpenRuns()
    val run = Store.Run(UUID.randomUUID().toString(), mode, chapter ?: "due", origin, JSONObject().put("slots", slots).put("cursor", 0).put("stage", "ask"), false)
    model.store.saveRun(r = run)
    return run.id
}

@Composable
fun SessionScreen(model: AppModel, runId: String, exit: () -> Unit) {
    val l = model.learning ?: return
    val store = model.store
    val z = LocalZeu.current
    val run = remember(runId) { store.run(runId) } ?: run { exit(); return }
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val t = tick
    val data = run.data
    val slots = data.getJSONArray("slots").objects()
    fun save(change: JSONObject.() -> Unit) { data.change(); store.saveRun(r = run); tick++; model.touch() }
    val cursor = data.optInt("cursor")
    val stage = data.optString("stage", "ask")
    var hindi by rememberSaveable { mutableStateOf(model.hindi) }
    var reporting by remember { mutableStateOf(false) }
    val recall = run.mode == "recall"
    val slot = slots.getOrNull(cursor)
    val unit = slot?.let { l.byId[it.getString("u")] }
    val q = unit?.questions?.firstOrNull { it.id == slot.getString("q") }
    // Read the run state into plain values here. The UI lambdas below capture these (not the mutable JSON),
    // so with Compose strong skipping every pick, hint or check changes their captures and forces a redraw.
    val picked = slot?.optInt("pick", -1)?.takeIf { it >= 0 }
    val hinted = slot?.optBoolean("hint") == true
    val learned = slot?.optBoolean("learned") == true
    val improved = slot?.optBoolean("improved") == true
    val correct = slot?.optBoolean("correct") == true
    val nextDays = slot?.optInt("next") ?: 0

    DisposableEffect(runId) { val sid = model.beginStudy(if (run.origin == "path") Origin.PATH else Origin.OWN, unit?.chapter, kind = run.mode, session = runId); onDispose { model.endStudy(sid) } }
    BackHandler { exit() }

    CompositionLocalProvider(LocalHindi provides hindi) {
        Column(Modifier.fillMaxSize().background(z.bg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.close, tr("सेव करके बाहर जाएँ", "Save and exit"), exit)
                StepBar(minOf(cursor + 1, slots.size), slots.size, Modifier.weight(1f).padding(horizontal = 8.dp))
                LangToggle { hindi = !hindi }
                if (unit != null) IconAction(Icons.flag, tr("समस्या बताएँ", "Report an issue")) { reporting = true }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (stage == "end" || slot == null || unit == null || q == null) {
                    SessionSummary(model, slots, recall)
                } else Appear("$cursor$stage") {
                    ClayCard {
                        Text((if (recall) tr("बिना संकेत याद करें", "Recall without a hint") else tr("अभ्यास", "Practice")) +
                            " · " + (l.catalog.chapter(unit.chapter)?.name?.pick(hindi) ?: ""), style = Type.eyebrow, color = z.accentInk)
                        QuestionBlock(q, picked, stage == "fb", { i -> slot.put("pick", i); save {} }) { model.touch() }
                        if (stage == "ask" && hinted) HintBox(q.side(hindi).hint)
                        if (stage == "fb") {
                            val extra = when {
                                learned -> tr("सीखा हुआ: देर बाद, नए उदाहरण पर, बिना मदद।", "Learned: after a gap, on a new example, without help.")
                                improved -> tr("पिछली गलती इस बार नहीं हुई।", "Last time’s mistake didn’t happen this time.")
                                correct && recall -> tr("अगला रिवीज़न $nextDays दिन में।", "Next review in $nextDays days.")
                                else -> null
                            }
                            Verdict(q, picked, hinted, extra)
                            if (!correct) Muted(q.side(hindi).alternate)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stage == "end" || slot == null || unit == null || q == null) {
                    Btn(tr("आज पर लौटें", "Back to Today"), Modifier.fillMaxWidth()) {
                        store.saveRun(r = run.copy(done = true)); l.checkBadges(); model.changed(); model.pendingRoute = "today"
                    }
                } else if (stage == "ask") {
                    Btn(tr("उत्तर जाँचें", "Check"), Modifier.fillMaxWidth(), enabled = picked != null) {
                        val fb = l.answer(run.id, run.mode, unit, q, slot.getInt("pick"), slot.optBoolean("hint"))
                        slot.put("correct", fb.correct).put("learned", fb.newlyLearned).put("improved", fb.improved).put("next", fb.nextInDays)
                        save { put("stage", "fb") }
                        model.changed()
                    }
                    if (!hinted) Btn(tr("संकेत", "Hint"), Modifier.fillMaxWidth(), BtnKind.TEXT, leading = Icons.bulb) { slot.put("hint", true); save {} }
                } else {
                    Btn(if (cursor + 1 < slots.size) tr("अगला", "Next") else tr("नतीजा देखें", "See summary"), Modifier.fillMaxWidth()) {
                        save { if (cursor + 1 < slots.size) put("cursor", cursor + 1).put("stage", "ask") else put("stage", "end") }
                    }
                }
            }
        }
        if (reporting && unit != null) ReportDialog(model, unit, q) { reporting = false }
    }
}

@Composable
private fun SessionSummary(model: AppModel, slots: List<JSONObject>, recall: Boolean) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val l = model.learning ?: return
    val right = slots.count { it.optBoolean("correct") }
    val unaided = slots.count { it.optBoolean("correct") && !it.optBoolean("hint") }
    ClayCard {
        Icon(Icons.trophy, null, tint = z.ok, modifier = Modifier.size(36.dp))
        H2(tr("$right / ${slots.size} सही", "$right of ${slots.size} right"))
        Muted(tr("$unaided बिना संकेत", "$unaided without a hint"))
    }
    val learned = slots.filter { it.optBoolean("learned") || it.optBoolean("improved") }
    if (learned.isNotEmpty()) ClayCard(fill = z.okSoft) {
        Text(tr("क्या बेहतर हुआ", "What improved"), style = Type.eyebrow, color = z.ok)
        learned.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.check, null, tint = z.ok); Spacer(Modifier.width(8.dp))
                Body((l.byId[s.getString("u")]?.title?.pick(hi) ?: "") + " · " +
                    if (s.optBoolean("learned")) tr("बिना संकेत सीखा", "learned without a hint") else tr("पिछली गलती सुधरी", "fixed last mistake"))
            }
        }
    } else if (recall) Muted(tr("जो छूटे, वे कल नए उदाहरण के साथ फिर आएँगे।", "Anything missed comes back tomorrow with a new example."))
}
