package org.zeustudy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.SyncState
import org.zeustudy.app.data.today
import org.zeustudy.app.domain.StudyScore
import org.zeustudy.app.domain.WeekPack
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SyncPill(state: SyncState, onClick: () -> Unit) {
    val z = LocalZeu.current
    val (label, icon, colors) = when (state) {
        SyncState.SYNCED -> Triple(tr("सिंक हो गया", "Synced"), Icons.check, z.ok to z.okSoft)
        SyncState.SAVED -> Triple(tr("फ़ोन में सेव", "Saved on phone"), Icons.saved, z.accentInk to z.accentSoft)
        SyncState.SYNCING -> Triple(tr("सिंक हो रहा है", "Syncing"), Icons.sync, z.accentInk to z.accentSoft)
        SyncState.RETRY -> Triple(tr("सिंक नहीं हुआ", "Retry sync"), Icons.warn, z.warn to z.warnSoft)
        SyncState.OFFLINE -> Triple(tr("ऑफ़लाइन", "Offline"), Icons.offline, z.muted to z.greySoft)
    }
    androidx.compose.foundation.layout.Box(Modifier.heightIn(min = 48.dp)
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = tr("अभी सिंक करें", "Sync now"), onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Pill(label, colors.first, colors.second, icon)
    }
}

@Composable
fun TodayScreen(model: AppModel, go: (String) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val l = model.learning ?: return
    @Suppress("UNUSED_VARIABLE") val v = model.version
    val store = model.store
    val day = remember(model.version) { store.day() }
    val states = remember(model.version) { l.states() }
    val due = remember(model.version) { l.due(states) }
    val open = remember(model.version) { store.openRun() }
    val focus = l.focusSubject()
    val next = focus?.let { l.nextInPath(it, states) }
    val unread = remember(model.version) { store.unreadMessages() }
    val recent = remember(model.version) { store.days(today().minusDays(2).toString()) }
    val returning = recent.none { it.totalMs > 0 } && states.isNotEmpty()
    val minutes = (day.totalMs / 60_000).toInt()
    val done = day.goal
    val name = model.profile?.let { it.firstName.ifBlank { it.name.substringBefore(' ') } }.orEmpty()
    // The goal was just reached while studying: celebrate once, back on Today.
    LaunchedEffect(model.justReachedGoal) { if (model.justReachedGoal) { model.justReachedGoal = false; model.celebrate() } }
    val date = today().format(DateTimeFormatter.ofPattern("EEE, d MMM", if (hi) Locale.forLanguageTag("hi-IN") else Locale.ENGLISH))

    ScreenColumn {
        // Quiet top bar: date and greeting, then the bell (Admin's messages) and the one-tap light/dark switch.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Muted(date)
                H1(when {
                    done -> tr("बहुत बढ़िया, $name", "Nice work, $name")
                    returning -> tr("फिर से स्वागत है, $name", "Welcome back, $name")
                    else -> tr("नमस्ते $name", "Hi $name")
                }.trim().trimEnd(','))
            }
            BellButton(unread) { go("messages") }
            ThemeToggle(model)
        }

        UpdateCard(model)

        if (done) {
            ClayCard {
                Icon3D(Ph.Trophy, "gold", 56.dp)
                H2(tr("30 मिनट पूरे", "30 minutes done"))
                val unaided = remember(model.version) { store.attempts(today().toString()).count { it.correct && !it.hinted } }
                Body(tr("आज $unaided सवाल बिना मदद के सही किए।", "$unaided questions right without help today."))
                Btn(tr("और आगे पढ़ें", "Go further"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) {
                    when { due.isNotEmpty() -> go("recall/own"); next != null -> go("lesson/${next.id}/own"); else -> go("learn") }
                }
            }
        } else {
            // One obvious main task, first on the screen: today's lesson.
            val openUnit = open?.let { l.byId[it.ref] }
            val hasPackDay = remember(l, states) { WeekPack.currentAndNext(WeekPack.from(l.units)) { states[it]?.finished != null }.first != null }
            when {
                open != null && (openUnit != null || open.mode == "mock" || open.mode == "recall") -> NextCard(
                    eyebrow = tr("जारी रखें", "Continue") + (openUnit?.let { " · " + (l.catalog.subject(it.subject)?.name?.pick(hi) ?: "") } ?: ""),
                    title = openUnit?.title?.pick(hi) ?: if (open.mode == "mock") tr("मिनी मॉक", "Mini mock") else tr("रिवीज़न", "Review"),
                    sub = tr("जहाँ छोड़ा था वहीं से", "Right where you left off"), cta = tr("जारी रखें", "Continue")) {
                    go(resumeRoute(open))
                }
                hasPackDay -> WeekCard(l, states, hi, go)
                returning && due.isNotEmpty() -> NextCard(tr("वार्म-अप", "Warm-up"), tr("2 मिनट, एक कार्ड", "2 minutes, one card"),
                    tr("बिना दबाव के फिर से शुरू करें।", "An easy way back in."), tr("शुरू करें", "Start")) { go("recall/path/1") }
                next != null -> NextCard(
                    eyebrow = tr("आज का पाठ", "Today’s lesson") + " · " + (l.catalog.subject(next.subject)?.name?.pick(hi) ?: ""),
                    title = next.title.pick(hi),
                    sub = (l.catalog.chapter(next.chapter)?.name?.pick(hi) ?: "") + " · " + tr("लगभग 5 मिनट", "about 5 min"),
                    cta = tr("शुरू करें", "Start")) { go("lesson/${next.id}/path") }
                due.isNotEmpty() -> NextCard(tr("रिवीज़न", "Review"), tr("${due.size} पुराने विचार", "${due.size} ideas to recall"),
                    tr("नए उदाहरण, बिना संकेत।", "Fresh examples, no hints."), tr("शुरू करें", "Start")) { go("recall/path") }
                else -> ClayCard {
                    H2(if (l.units.isEmpty()) tr("आपके पाठ तैयार हो रहे हैं", "Your lessons are being prepared") else tr("इस विषय का रास्ता पूरा", "Path complete for this subject"))
                    Body(if (l.units.isEmpty()) tr("आपकी चुनी परीक्षा के पाठ जल्द आएँगे। तब तक कोई दूसरा विषय चुनें।", "Lessons for your exam are on their way. Meanwhile pick any subject.")
                        else tr("दूसरा विषय चुनें या मिनी मॉक दें।", "Pick another subject or take a mini mock."))
                    Btn(tr("विषय चुनें", "Pick a subject"), Modifier.fillMaxWidth(), BtnKind.SECONDARY) { go("learn") }
                }
            }
        }

        // Quiet progress: today's minutes in a slowly filling circle, and the Study Score ring.
        ClayCard(onClick = { go("progress") }, label = tr("प्रगति खोलें", "Open progress")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGoal(day.totalMs / Store.GOAL_MS.toFloat(), 80.dp, z.path, z.own.copy(alpha = 0.55f), z.greySoft, breathe = !done) {
                    RollingNumber(minutes, Type.title.copy(shadow = androidx.compose.ui.graphics.Shadow(z.card, blurRadius = 8f)), z.ink)
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("$minutes / 30 मिनट", "$minutes / 30 min"), style = Type.heading, color = z.ink)
                    Muted(when {
                        done && minutes > 30 -> tr("${minutes - 30} मिनट अतिरिक्त", "${minutes - 30} min extra")
                        done -> tr("आज का लक्ष्य पूरा", "Today’s goal done")
                        returning && minutes == 0 -> tr("एक कार्ड से शुरू करें", "Start with one card")
                        else -> tr("${30 - minutes} मिनट बाकी", "${30 - minutes} min to go")
                    })
                }
            }
        }

        ScoreCard(model, l, go)

        if (done) {
            Text(tr("कल मैं शुरू करूँगा", "Tomorrow I’ll start with"), style = Type.heading, color = z.ink)
            val withContent = l.subjects.filter { s -> l.units.any { it.subject == s.id } }
            withContent.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s -> Chip(s.name.pick(hi), focus == s.id, Modifier.weight(1f)) {
                        model.profile?.let { p -> model.saveProfile(p.copy(focus = s.id), push = false) }
                    } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClayCard(Modifier.weight(1f), onClick = { if (due.isNotEmpty()) go("recall/path") else go("learn") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(if (returning) Ph.Lightning else Ph.ArrowsClockwise, "brand", 36.dp); Spacer(Modifier.width(10.dp))
                        RollingNumber(due.size, Type.title, z.ink)
                    }
                    Text(tr("छोटा रिवीज़न", "Quick review"), style = Type.bodyStrong, color = z.ink)
                    Muted(if (due.isEmpty()) tr("अभी कुछ बाकी नहीं", "Nothing due yet") else tr("${due.size} कार्ड · ${due.size} मिनट", "${due.size} cards · ${due.size} min"))
                }
                ClayCard(Modifier.weight(1f), onClick = { go("watch") }, label = tr("वीडियो खोलें", "Open video")) {
                    Icon3D(Ph.YoutubeLogo, "brand", 36.dp)
                    Text(tr("अपना वीडियो", "Your own video"), style = Type.bodyStrong, color = z.ink)
                    Muted(tr("फिर उसका क्विज़ और मॉक", "Then its quiz and mock"))
                }
            }
            val coming = l.upcoming(states)
            if (coming.isNotEmpty()) ClayCard(fill = z.greySoft, onClick = { focus?.let { go("subject/$it") } }) {
                Text(tr("कल", "Tomorrow"), style = Type.eyebrow, color = z.muted)
                Body(coming.joinToString(" · ") { it.title.pick(hi) })
            }
        }
    }
}

/** Bell with a red counter of unread messages from Admin. */
@Composable
fun BellButton(unread: Int, onClick: () -> Unit) {
    val z = LocalZeu.current
    val label = tr("एडमिन के संदेश", "Messages from Admin") + if (unread > 0) tr(", $unread नए", ", $unread unread") else ""
    androidx.compose.foundation.layout.Box(Modifier.size(48.dp).clip(CircleShape)
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(Ph.Bell, null, tint = z.ink, modifier = Modifier.size(24.dp))
        CountBadge(unread, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp))
    }
}

/** One tap between light and dark. "System" stays available in Me. */
@Composable
fun ThemeToggle(model: AppModel) {
    val z = LocalZeu.current
    val label = if (z.dark) tr("हल्की थीम", "Light theme") else tr("गहरी थीम", "Dark theme")
    androidx.compose.foundation.layout.Box(Modifier.size(48.dp).clip(CircleShape)
        .clickable(role = androidx.compose.ui.semantics.Role.Button) { model.setThemeChoice(if (z.dark) "light" else "dark") }
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        androidx.compose.animation.Crossfade(z.dark, label = "theme") { dark ->
            Icon(if (dark) Ph.Sun else Ph.Moon, null, tint = z.ink, modifier = Modifier.size(24.dp))
        }
    }
}

/** The shared pack: today's day, seven dots, and a note once the next pack is already on the phone. */
@Composable
private fun WeekCard(l: org.zeustudy.app.domain.Learning, states: Map<String, Store.UnitState>, hi: Boolean, go: (String) -> Unit) {
    val z = LocalZeu.current
    val (pack, next) = remember(l, states) { WeekPack.currentAndNext(WeekPack.from(l.units)) { states[it]?.finished != null } }
    val now = pack?.days?.firstOrNull { states[it.id]?.finished == null } ?: return
    val day = now.day ?: return
    ClayCard {
        Pill(pack.title.pick(hi) + " · " + tr("दिन ${day.n} / ${day.of}", "Day ${day.n} of ${day.of}"), z.accentInk, z.accentSoft)
        H2(now.title.pick(hi))
        Muted(tr("लगभग ${day.minutes} मिनट", "about ${day.minutes} min"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            pack.days.forEach { u ->
                val n = u.day!!.n
                val done = states[u.id]?.finished != null
                val label = tr("दिन $n", "Day $n") + if (done) tr(", पूरा", ", done") else ""
                androidx.compose.foundation.layout.Box(Modifier.size(40.dp).clip(CircleShape)
                    .background(if (done) z.okSoft else if (u.id == now.id) z.accent else z.greySoft)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { go("lesson/${u.id}/path") }
                    .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    if (done) Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp))
                    else Text("$n", style = Type.label, color = if (u.id == now.id) z.card else z.ink)
                }
            }
        }
        Btn(tr("आज का दिन शुरू करें", "Start this day"), Modifier.fillMaxWidth()) { go("lesson/${now.id}/path") }
        if (next != null) Muted(tr("अगला पैक फ़ोन में तैयार है: ${next.title.hi}", "Next pack is ready on your phone: ${next.title.en}"))
    }
}

/** Study Score, 0-1000: one number, today's change and the single biggest gain available right now. */
@Composable
private fun ScoreCard(model: AppModel, l: org.zeustudy.app.domain.Learning, go: (String) -> Unit) {
    val z = LocalZeu.current
    val view = remember(model.version) { l.studyScore() }
    val s = view.score
    val level = listOf(tr("शुरुआत", "Starter"), tr("सीख रहे हैं", "Learner"), tr("मज़बूत", "Achiever"), tr("टॉपर", "Topper"),
        tr("चैंपियन", "Champion"))[s.level]
    val tip = listOf(
        StudyScore.EFFORT - s.effort to tr("आज 30 मिनट पूरे करें", "Finish 30 minutes today"),
        (if (s.consistency < StudyScore.CONSISTENCY) StudyScore.CONSISTENCY / 14 else 0) to tr("कल भी पढ़ें: हर दिन स्कोर बढ़ाता है", "Come back tomorrow: every day adds up"),
        StudyScore.ACCURACY - s.accuracy to tr("बिना संकेत के सवाल हल करें", "Solve questions without hints"),
        StudyScore.MASTERY - s.mastery to tr("एक कॉन्सेप्ट मॉक क्लियर करें", "Clear a concept mock"),
    ).filter { it.first > 0 }.maxByOrNull { it.first }
    ClayCard(onClick = { go("progress") }, label = tr("प्रगति खोलें", "Open progress")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(s.total / 1000f, 72.dp, 9.dp, z.accent, z.greySoft) { RollingNumber(s.total, Type.heading, z.ink) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("स्टडी स्कोर", "Study Score"), style = Type.eyebrow, color = z.accentInk)
                Text(level, style = Type.heading, color = z.ink)
                when {
                    view.change > 0 -> Pill(tr("आज +${view.change}", "+${view.change} today"), z.ok, z.okSoft)
                    view.change < 0 -> Pill(tr("कल से ${view.change}", "${view.change} since yesterday"), z.warn, z.warnSoft)
                }
            }
        }
        tip?.let { (gain, text) -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.bolt, null, tint = z.warn, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text("$text · +${gain.coerceAtLeast(1)}", style = Type.small, color = z.ink)
        } }
    }
}

@Composable
private fun NextCard(eyebrow: String, title: String, sub: String, cta: String, onClick: () -> Unit) {
    val z = LocalZeu.current
    ClayCard {
        Pill(eyebrow, z.accentInk, z.accentSoft)
        H2(title)
        Muted(sub)
        Btn(cta, Modifier.fillMaxWidth(), onClick = onClick)
    }
}

fun resumeRoute(run: Store.Run): String = when (run.mode) {
    "lesson" -> "lesson/${run.ref}/${run.origin}"
    "mock" -> "mockrun/${run.id}"
    else -> "session/${run.id}"
}
