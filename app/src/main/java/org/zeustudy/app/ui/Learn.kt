package org.zeustudy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.epochDay
import org.zeustudy.app.domain.NewContent

@Composable
fun LearnScreen(model: AppModel, go: (String) -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val states = remember(model.version) { l.states() }
    val due = remember(model.version) { l.due(states).groupBy { it.subject } }
    val newSubjects = remember(model.newFlags, l, model.packages) { NewContent.subjectsWithNew(model.newFlags, model.contentItems()) }
    ScreenColumn {
        H1(tr("सीखें", "Learn"))
        Muted(model.profile?.exams?.mapNotNull { l.catalog.exam(it)?.name?.pick(hi) }?.joinToString(" · ").orEmpty())
        ClayCard(onClick = { go("mock") }, fill = z.accentSoft) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon3D(Ph.Timer, "brand", 40.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("मिनी मॉक", "Mini mock"), style = Type.heading, color = z.ink)
                    Muted(tr("परीक्षा जैसे मिले-जुले सवाल, अंक और समय के साथ", "Exam-style mixed questions with marks and time"))
                }
                Icon(Icons.chevron, null, tint = z.muted)
            }
        }
        // Private lesson-test builds: subjects that only hold preview lesson packages are listed after the exam subjects.
        // They come from the catalog's subject list, never from a package's proposed exam tags.
        val previewOnly = remember(model.packages, l) {
            val ids = model.packages.map { it.subject }.toSet()
            l.catalog.subjects.filter { it.id in ids && l.subjects.none { s -> s.id == it.id } }.sortedBy { it.order }
        }
        (l.subjects + previewOnly).forEach { s ->
            val path = l.path(s.id)
            val finished = path.count { states[it.id]?.finished != null }
            ClayCard(onClick = { go("subject/${s.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(s.glyph, s.tone)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name.pick(hi), style = Type.heading, color = z.ink, modifier = Modifier.weight(1f, fill = false))
                            if (s.id in newSubjects) { Spacer(Modifier.width(8.dp)); NewBadge() }
                        }
                        val previews = model.packages.count { it.subject == s.id }
                        if (previews > 0) Muted(tr("$previews प्रीव्यू पाठ (डेमो)", if (previews == 1) "1 preview lesson (demo)" else "$previews preview lessons (demo)"))
                        if (path.isEmpty()) { if (previews == 0) Muted(tr("पाठ जल्द आ रहे हैं", "Lessons coming soon")) }
                        else Muted(tr("$finished / ${path.size} पाठ", "$finished of ${path.size} lessons") +
                            (due[s.id]?.size?.let { tr(" · $it रिवीज़न", " · $it to review") } ?: ""))
                    }
                    Icon(Icons.chevron, null, tint = z.muted)
                }
                if (path.isNotEmpty()) LinearProgressIndicator(progress = { finished / path.size.toFloat() }, Modifier.fillMaxWidth(),
                    color = z.accent, trackColor = z.greySoft, drawStopIndicator = {})
            }
        }
    }
}

@Composable
fun SubjectScreen(model: AppModel, subjectId: String, back: () -> Unit, go: (String) -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val subject = l.catalog.subject(subjectId) ?: return
    val states = remember(model.version) { l.states() }
    val next = l.nextInPath(subjectId, states)
    val path = l.path(subjectId)
    val flags = model.newFlags
    val newChapters = remember(flags, l, model.packages) { NewContent.chaptersWithNew(flags, model.contentItems()) }
    ScreenColumn {
        TopBar(back, subject.name.pick(hi))
        if (path.isNotEmpty()) {
            val finished = path.count { states[it.id]?.finished != null }
            ClayCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(subject.glyph, subject.tone); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("दिन ${minOf(finished + 1, path.size)} / ${path.size}", "Day ${minOf(finished + 1, path.size)} of ${path.size}"), style = Type.heading, color = z.ink)
                        Muted(tr("हर दिन एक नया विचार और पुराने का रिवीज़न", "One new idea a day, plus review"))
                    }
                }
                next?.let { n ->
                    Btn(tr("आगे: ", "Next: ") + n.title.pick(hi), Modifier.fillMaxWidth()) {
                        if (model.profile?.focus != subjectId) model.saveProfile(model.profile!!.copy(focus = subjectId), push = false)
                        go("lesson/${n.id}/own")
                    }
                }
            }
        }
        // Preview lesson packages (demo, unpublished). Kept apart from the exam path, practice and mocks.
        val previews = model.packages.filter { it.subject == subjectId }
        if (previews.isNotEmpty()) {
            val progress = remember(model.version) { model.lessonProgress() }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("प्रीव्यू पाठ (डेमो)", "Preview lessons (demo)"), style = Type.heading, color = z.ink)
                if (previews.any { NewContent.pkgId(it.id) in flags }) { Spacer(Modifier.width(8.dp)); NewBadge() }
            }
            previews.forEach { p ->
                val done = progress[p.id]?.finished != null
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(z.card)
                    .clickable(role = Role.Button) { go("pkg/${p.id}") }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(if (done) z.ok else z.greySoft), contentAlignment = Alignment.Center) {
                        if (done) Icon(Icons.check, null, tint = z.card, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title.pick(hi), style = Type.body, color = z.ink)
                        Muted(listOfNotNull(l.catalog.chapter(p.chapter)?.name?.pick(hi), "r${p.revision}").joinToString(" · "))
                    }
                    if (NewContent.pkgId(p.id) in flags) { NewBadge(); Spacer(Modifier.width(6.dp)) }
                    Pill(tr("डेमो", "Demo"), z.warn, z.warnSoft)
                }
            }
        }
        l.chaptersOf(subjectId).forEach { ch ->
            val units = path.filter { it.chapter == ch.id }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ch.name.pick(hi), style = Type.heading, color = z.ink, modifier = Modifier.weight(1f, fill = false))
                if (ch.id in newChapters) { Spacer(Modifier.width(8.dp)); NewBadge() }
            }
            if (units.isEmpty()) Muted(tr("इस अध्याय के पाठ जल्द आएँगे।", "Lessons for this chapter are on their way."))
            else {
                units.forEach { u ->
                    val s = states[u.id]
                    val state = when {
                        s?.masteredDay != null -> tr("पक्का", "Mastered")
                        s?.learnedDay != null -> tr("सीखा हुआ", "Learned")
                        s?.finished != null && (s.dueDay ?: Long.MAX_VALUE) <= epochDay() -> tr("रिवीज़न बाकी", "Review due")
                        s?.finished != null -> tr("अभ्यास में", "Practising")
                        u.id == next?.id -> tr("अगला", "Next")
                        else -> ""
                    }
                    val done = s?.finished != null
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(z.card)
                        .clickable(role = Role.Button) { go("lesson/${u.id}/own") }.padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { stateDescription = state }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(if (done) z.ok else if (u.id == next?.id) z.accent else z.greySoft),
                            contentAlignment = Alignment.Center) {
                            if (done) Icon(Icons.check, null, tint = z.card, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(u.title.pick(hi), style = Type.body, color = z.ink, modifier = Modifier.weight(1f))
                        if (u.id in flags) { Spacer(Modifier.width(6.dp)); NewBadge(); Spacer(Modifier.width(6.dp)) }
                        if (state.isNotEmpty()) Pill(state, if (s?.learnedDay != null) z.ok else z.accentInk, if (s?.learnedDay != null) z.okSoft else z.accentSoft)
                    }
                }
                Btn(tr("इस अध्याय का अभ्यास", "Practise this chapter"), Modifier.fillMaxWidth(), BtnKind.TEXT) {
                    startSession(model, "practice", "own", ch.id)?.let { go("session/$it") }
                }
            }
        }
    }
}
