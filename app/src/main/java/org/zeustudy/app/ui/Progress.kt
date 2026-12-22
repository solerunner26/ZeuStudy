package org.zeustudy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.today
import java.time.LocalDate

data class Milestone(val id: String, val en: String, val hi: String)

val MILESTONES = listOf(
    Milestone("goal_1", "First 30-minute day", "पहला 30 मिनट का दिन"),
    Milestone("streak_3", "3 days in a row", "लगातार 3 दिन"),
    Milestone("streak_7", "7 days in a row", "लगातार 7 दिन"),
    Milestone("goal_10", "10 goal days", "10 लक्ष्य दिन"),
    Milestone("goal_20", "20 goal days", "20 लक्ष्य दिन"),
    Milestone("streak_14", "14 days in a row", "लगातार 14 दिन"),
    Milestone("goal_30", "30 goal days", "30 लक्ष्य दिन"),
    Milestone("streak_30", "30 days in a row", "लगातार 30 दिन"),
    Milestone("learned_1", "First idea learned without a hint", "पहला विचार बिना संकेत सीखा"),
    Milestone("learned_10", "10 ideas learned", "10 विचार सीखे"),
    Milestone("learned_25", "25 ideas learned", "25 विचार सीखे"),
    Milestone("cleared_1", "First concept cleared", "पहला कॉन्सेप्ट क्लियर"),
    Milestone("three_stars", "3 stars on a concept", "किसी कॉन्सेप्ट पर 3 स्टार"),
    Milestone("cleared_5", "5 concepts cleared", "5 कॉन्सेप्ट क्लियर"),
    Milestone("cleared_10", "10 concepts cleared", "10 कॉन्सेप्ट क्लियर"),
    Milestone("cleared_25", "25 concepts cleared", "25 कॉन्सेप्ट क्लियर"),
    Milestone("mock_1", "First mini mock", "पहला मिनी मॉक"),
    Milestone("mock_up", "Beat your last mock", "पिछले मॉक से बेहतर"),
    Milestone("extra_mile", "Extra mile: 45 min and 20 questions in a day", "एक्स्ट्रा माइल: एक दिन में 45 मिनट और 20 सवाल"),
    Milestone("goal_50", "50 goal days", "50 लक्ष्य दिन"),
    Milestone("goal_100", "100 goal days", "100 लक्ष्य दिन"),
)

@Composable
fun ProgressScreen(model: AppModel, go: (String) -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var tab by rememberSaveable { mutableStateOf("day") }
    val store = model.store
    val days = remember(model.version) { store.days(today().minusDays(41).toString()).associateBy { it.day } }
    val streak = remember(model.version) { l.streak() }
    val states = remember(model.version) { l.states() }
    ScreenColumn {
        H1(tr("प्रगति", "Progress"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("day" to tr("दिन", "Day"), "week" to tr("सप्ताह", "Week"), "month" to tr("महीना", "Month")).forEach { (id, label) ->
                Chip(label, tab == id, Modifier.weight(1f)) { tab = id }
            }
        }
        when (tab) {
            "day" -> {
                val d = days[today().toString()] ?: Store.Day(today().toString(), 0, 0, 0, 0, 0, 0, org.json.JSONObject())
                ClayCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(d.pathMs / Store.GOAL_MS.toFloat(), 96.dp, 12.dp, z.path, z.greySoft, d.ownMs / Store.GOAL_MS.toFloat(), z.own) {
                            Text("${d.totalMs / 60000}", style = Type.title, color = z.ink)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tr("आज ${d.totalMs / 60000} मिनट", "${d.totalMs / 60000} min today"), style = Type.heading, color = z.ink)
                            Legend(z.path, tr("सुझाया रास्ता ${d.pathMs / 60000}", "Path ${d.pathMs / 60000}"))
                            Legend(z.own, tr("अपनी पसंद ${d.ownMs / 60000}", "Own choice ${d.ownMs / 60000}"))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("${d.lessons}", tr("पाठ", "lessons")); Stat("${d.correct}/${d.practice}", tr("सही", "correct"))
                        Stat("${states.values.count { it.learnedDay == org.zeustudy.app.data.epochDay() }}", tr("सीखे", "learned"))
                    }
                }
            }
            "week" -> {
                val week = (6 downTo 0).map { today().minusDays(it.toLong()) }
                val prev = (13 downTo 7).map { today().minusDays(it.toLong()) }
                ClayCard {
                    Text(tr("पिछले 7 दिन", "Last 7 days"), style = Type.eyebrow, color = z.muted)
                    Bars(week.map { (days[it.toString()]?.pathMs ?: 0) / 60000f to (days[it.toString()]?.ownMs ?: 0) / 60000f },
                        week.map { it.dayOfMonth.toString() }, max = 45f)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Legend(z.path, tr("रास्ता", "Path")); Legend(z.own, tr("अपनी पसंद", "Own choice")) }
                    val goals = week.count { days[it.toString()]?.goal == true }
                    Body(tr("$goals दिन 30 मिनट पूरे", "$goals days reached 30 minutes"))
                    fun acc(range: List<LocalDate>): Int? {
                        val p = range.sumOf { days[it.toString()]?.practice ?: 0 }; val c = range.sumOf { days[it.toString()]?.correct ?: 0 }
                        return if (p >= 5) c * 100 / p else null
                    }
                    val now = acc(week); val before = acc(prev)
                    if (now != null && before != null) Muted(tr("सटीकता: पिछले हफ़्ते $before%, इस हफ़्ते $now%", "Accuracy: $before% last week, $now% this week"))
                }
            }
            else -> ClayCard {
                Text(tr("पिछले 5 हफ़्ते", "Last 5 weeks"), style = Type.eyebrow, color = z.muted)
                val start = today().minusDays(34)
                (0 until 5).forEach { w ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0 until 7).forEach { d ->
                            val date = start.plusDays((w * 7 + d).toLong())
                            val row = days[date.toString()]
                            val goal = row?.goal == true
                            val some = (row?.totalMs ?: 0) > 0
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                                .background(when { goal -> z.accent; some -> z.accentSoft; else -> z.greySoft })
                                .semantics { contentDescription = "$date ${(row?.totalMs ?: 0) / 60000} min" }, contentAlignment = Alignment.Center) {
                                Text("${date.dayOfMonth}", style = Type.label, color = if (goal) z.onAccent else z.muted)
                            }
                        }
                    }
                }
                val total = days.values.filter { it.day >= start.toString() }.sumOf { it.totalMs } / 60000
                Body(tr("कुल $total मिनट · ${states.values.count { it.learnedDay != null }} विचार सीखे", "$total minutes in total · ${states.values.count { it.learnedDay != null }} ideas learned"))
            }
        }

        ClayCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("${streak.current}", tr("दिन लगातार", "day streak")); Stat("${streak.best}", tr("सबसे लंबा", "best streak"))
                Stat("${streak.goalDays}", tr("लक्ष्य दिन", "goal days"))
            }
            Muted(tr("एक दिन छूटने पर भी आपके बैज और सबसे लंबा सिलसिला सुरक्षित रहते हैं।", "Miss a day and your badges and best streak stay yours."))
        }

        // Evidence of improvement: ideas recalled later, on a new example, without help.
        val learned = states.values.filter { it.learnedDay != null }.sortedByDescending { it.learnedDay }.take(6)
        ClayCard {
            Text(tr("क्या बेहतर हुआ", "What improved"), style = Type.eyebrow, color = z.ok)
            if (learned.isEmpty()) Body(tr("जब आप कुछ दिन बाद किसी पुराने विचार का नया सवाल बिना मदद सही करेंगे, वह यहाँ दिखेगा।",
                "When you solve a new question on an older idea a few days later without help, it shows up here."))
            learned.forEach { s ->
                l.byId[s.unit]?.let { u ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                        Column { Text(u.title.pick(hi), style = Type.bodyStrong, color = z.ink)
                            Muted(if (s.masteredDay != null) tr("कई बार बिना मदद सही · पक्का", "Right unaided several times · mastered") else tr("देर बाद, नए उदाहरण पर, बिना संकेत", "After a gap, on a new example, no hint")) }
                    }
                }
            }
        }

        // Milestones live behind one button (the trophy shelf), so this screen stays calm.
        MilestonesButton(model, go)

        val mocks = remember(model.version) { store.mocks() }
        if (mocks.isNotEmpty()) ClayCard {
            Text(tr("मिनी मॉक", "Mini mocks"), style = Type.eyebrow, color = z.muted)
            mocks.take(6).forEach { (exam, taken, data) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Body((l.catalog.exam(exam)?.name?.pick(hi) ?: exam) + " · " +
                        java.time.Instant.ofEpochMilli(taken).atZone(org.zeustudy.app.data.IST).toLocalDate().let { "${it.dayOfMonth}/${it.monthValue}" })
                    Text("${data.optDouble("score").let { if (it == Math.floor(it)) it.toLong().toString() else "%.2f".format(it) }} / ${data.optDouble("max").toLong()}",
                        style = Type.bodyStrong, color = z.ink)
                }
            }
            Btn(tr("नया मॉक", "New mock"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) { go("mock") }
        }
    }
}

@Composable
private fun Stat(big: String, small: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(big, style = Type.title, color = LocalZeu.current.ink); Muted(small)
    }
}
