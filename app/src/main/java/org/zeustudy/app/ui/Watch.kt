package org.zeustudy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Sync
import org.zeustudy.app.data.Video
import org.zeustudy.app.domain.ConceptMatch
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.Origin
import org.zeustudy.app.domain.VideoLink
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Public title and channel through YouTube's oEmbed endpoint (no key, no account). Null when offline or private. */
private suspend fun videoInfo(id: String): Video? = withContext(Dispatchers.IO) {
    runCatching {
        val watch = URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
        val c = URL("https://www.youtube.com/oembed?format=json&url=$watch").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.inputStream.use { s -> JSONObject(s.readBytes().decodeToString()) }.let {
            Video(id, it.optString("title").take(200), it.optString("author_name").take(120), 0)
        }
    }.getOrNull()
}

/**
 * Any YouTube video the student likes, played inside the app. While they watch, ZeuStudy works out the concept
 * (from the title on the phone, or from the captions on the laptop studio), checks what they understood with a
 * few questions and offers that concept's full pack. Watching time counts as study time.
 */
@Composable
fun WatchScreen(model: AppModel, back: () -> Unit, go: (String) -> Unit) {
    val l = model.learning ?: return
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val ctx = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var videoId by rememberSaveable { mutableStateOf<String?>(null) }
    var bad by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<Video?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val v = model.version

    LaunchedEffect(videoId) {
        val id = videoId ?: return@LaunchedEffect
        loading = true; failed = false
        video = videoInfo(id) ?: Video(id, "", "", 0)
        loading = false
    }
    val candidates = remember(l) {
        l.units.map { u -> val c = l.catalog.chapter(u.chapter)
            ConceptMatch.Candidate(u.id, u.en.title, u.hi.title, c?.name?.en.orEmpty(), c?.name?.hi.orEmpty()) }
    }
    val asks = remember(model.version) { model.store.videoAsks() }
    val ask = videoId?.let { id -> asks.firstOrNull { it.video == id } }
    val hits = remember(video?.title) { video?.title?.takeIf { it.isNotBlank() }?.let { ConceptMatch.rank(it, candidates) }.orEmpty() }
    val fromStudio = ask?.unit?.let { l.byId[it] }
    val matched: List<LessonUnit> = (listOfNotNull(fromStudio) + hits.mapNotNull { l.byId[it.id] }).distinctBy { it.id }
    val chapter = matched.firstOrNull()?.chapter

    if (videoId != null) DisposableEffect(videoId, chapter) {
        val sid = model.beginStudy(Origin.OWN, chapter, kind = "video", session = "video-$videoId-${org.zeustudy.app.data.todayKey()}")
        onDispose { model.endStudy(sid) }
    }

    ScreenColumn {
        TopBar(back, tr("अपना वीडियो देखें", "Watch your video"))
        if (videoId == null) {
            ClayCard {
                H2(tr("कोई भी YouTube लिंक", "Any YouTube link"))
                OutlinedTextField(input, { input = it; bad = false }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("youtube.com/watch?v=…", color = z.muted) }, isError = bad,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { VideoLink.id(input)?.let { videoId = it } ?: run { bad = true } }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = z.accent, unfocusedBorderColor = z.line,
                        focusedTextColor = z.ink, unfocusedTextColor = z.ink, cursorColor = z.accent))
                if (bad) Text(tr("यह YouTube वीडियो लिंक नहीं है।", "That is not a YouTube video link."), style = Type.small, color = z.bad)
                Btn(tr("देखें", "Watch"), Modifier.fillMaxWidth(), enabled = input.isNotBlank()) {
                    VideoLink.id(input)?.let { videoId = it; model.touch() } ?: run { bad = true }
                }
            }
            if (asks.isNotEmpty()) {
                Text(tr("आपके वीडियो", "Your videos"), style = Type.heading, color = z.ink)
                asks.take(8).forEach { a ->
                    ClayCard(onClick = { videoId = a.video }) {
                        Text(a.title.ifBlank { a.video }, style = Type.bodyStrong, color = z.ink, maxLines = 2)
                        AskState(a.state, a.detail, a.unit?.let { l.byId[it] })
                    }
                }
            }
            return@ScreenColumn
        }
        val id = videoId!!
        when {
            !isOnline(ctx) -> ClayCard(fill = z.greySoft) {
                Icon(Icons.offline, null, tint = z.muted); Body(tr("वीडियो के लिए इंटरनेट चाहिए।", "The video needs internet."))
            }
            loading -> SkeletonCard(lines = 2, media = true)
            failed -> ClayCard(fill = z.greySoft) {
                Body(tr("यह वीडियो ऐप में नहीं चल सकता।", "This video can’t play inside the app."))
                Btn(tr("YouTube में खोलें", "Open in YouTube"), kind = BtnKind.SECONDARY) { openInYouTube(ctx, id) }
            }
            else -> video?.let { vid ->
                YouTubePlayer(vid, hi, onPlaying = { model.videoPlaying = it; model.touch() }) { failed = true }
                if (vid.title.isNotBlank()) Text(vid.title, style = Type.bodyStrong, color = z.ink)
                if (vid.channel.isNotBlank()) Muted(vid.channel)
            }
        }
        Btn(tr("दूसरा वीडियो", "Another video"), Modifier.fillMaxWidth(), BtnKind.TEXT) { videoId = null; input = ""; video = null }

        if (matched.isNotEmpty()) {
            Text(tr("यह वीडियो सिखाता है", "This video teaches"), style = Type.heading, color = z.ink)
            UnderstandingCheck(model, l, matched.first(), go)
            matched.drop(1).forEach { u ->
                ClayCard(onClick = { go("pack/${u.id}") }, label = tr("पैक खोलें", "Open pack")) {
                    Text(l.catalog.chapter(u.chapter)?.name?.pick(hi).orEmpty(), style = Type.eyebrow, color = z.accentInk)
                    Text(u.title.pick(hi), style = Type.bodyStrong, color = z.ink)
                }
            }
        }
        // Ask the laptop studio to read the captions and build (or find) the right pack.
        if (ask == null) {
            if (!loading) ClayCard(fill = if (matched.isEmpty()) z.accentSoft else z.card) {
                Body(if (matched.isEmpty()) tr("यह टॉपिक अभी हमारे पैक में नहीं मिला।", "We couldn’t find this topic in your packs yet.")
                    else tr("सही टॉपिक नहीं है?", "Not the right topic?"))
                Btn(tr("इस वीडियो का पैक बनवाएँ", "Make a pack from this video"), Modifier.fillMaxWidth(), BtnKind.SECONDARY, leading = Icons.bolt) {
                    model.store.askVideo(id, video?.title.orEmpty()); Sync.now(model.appContext); model.changed()
                }
            }
        } else if (fromStudio == null) ClayCard(fill = z.greySoft) { AskState(ask.state, ask.detail, null) }
    }
}

@Composable
private fun AskState(state: String, detail: String, unit: LessonUnit?) {
    val z = LocalZeu.current
    val (label, fg, bg) = when (state) {
        "ready" -> Triple(tr("पैक तैयार", "Pack ready"), z.ok, z.okSoft)
        "failed" -> Triple(tr("पैक नहीं बना", "No pack"), z.bad, z.badSoft)
        "working" -> Triple(tr("बन रहा है", "Being made"), z.accentInk, z.accentSoft)
        else -> Triple(tr("भेजा गया · सिंक पर जाएगा", "Sent · goes on next sync"), z.muted, z.greySoft)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pill(label, fg, bg); Spacer(Modifier.width(8.dp))
        unit?.let { Text(it.title.pick(LocalHindi.current), style = Type.small, color = z.ink, maxLines = 1) }
    }
    if (detail.isNotBlank() && state != "ready") Muted(detail)
}

/** Three quick questions on the matched concept: how much of the video landed, then the pack. */
@Composable
private fun UnderstandingCheck(model: AppModel, l: Learning, unit: LessonUnit, go: (String) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val qs = remember(unit.id) { unit.questions.shuffled().take(3) }
    val runId = remember(unit.id) { UUID.randomUUID().toString() }
    var started by rememberSaveable(unit.id) { mutableStateOf(false) }
    var index by rememberSaveable(unit.id) { mutableIntStateOf(0) }
    var pick by remember(unit.id, index) { mutableStateOf<Int?>(null) }
    var checked by remember(unit.id, index) { mutableStateOf(false) }
    val results = remember(unit.id) { mutableStateListOf<Boolean>() }
    ClayCard(fill = z.accentSoft) {
        Text(l.catalog.chapter(unit.chapter)?.name?.pick(hi).orEmpty(), style = Type.eyebrow, color = z.accentInk)
        H2(unit.title.pick(hi))
        when {
            qs.isEmpty() -> Unit
            !started -> {
                Body(tr("देखने के बाद 3 छोटे सवाल: आपने कितना समझा?", "After watching, 3 quick questions: how much did you get?"))
                Btn(tr("मेरी समझ जाँचें", "Check my understanding"), Modifier.fillMaxWidth()) { started = true; model.touch() }
            }
            index < qs.size -> {
                val q = qs[index]
                Muted("${index + 1} / ${qs.size}")
                QuestionBlock(q, pick, checked, { pick = it; model.touch() }) { model.touch() }
                if (checked) {
                    Verdict(q, pick, false)
                    Btn(if (index + 1 < qs.size) tr("अगला", "Next") else tr("नतीजा", "Result"), Modifier.fillMaxWidth()) { index++ }
                } else Btn(tr("उत्तर जाँचें", "Check"), Modifier.fillMaxWidth(), enabled = pick != null) {
                    results += l.answer(runId, "practice", unit, q, pick!!, false).correct
                    checked = true; model.changed()
                }
            }
            else -> {
                val right = results.count { it }
                LaunchedEffect(Unit) { if (right == qs.size) model.celebrate() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(Ph.Trophy, if (right == qs.size) "gold" else "violet", 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("आपने ${qs.size} में से $right समझा", "You got $right of ${qs.size}"), style = Type.heading, color = z.ink)
                }
                Body(when (right) {
                    qs.size -> tr("बढ़िया! अब मॉक देकर स्टार जीतें।", "Great! Win stars in the concept mock next.")
                    0 -> tr("कोई बात नहीं। मुख्य बातें और ट्रिक से शुरू करें।", "No worries. Start with the key points and tricks.")
                    else -> tr("अच्छी शुरुआत। ट्रिक और रील कार्ड से पक्का करें।", "Good start. Lock it in with the tricks and reel cards.")
                })
            }
        }
        Btn(tr("पूरा पैक खोलें", "Open the full pack"), Modifier.fillMaxWidth(), if (started && index >= qs.size) BtnKind.PRIMARY else BtnKind.SECONDARY,
            leading = Icons.learn) { go("pack/${unit.id}") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(tr("क्विज़", "Quiz"), tr("ट्रिक", "Tricks"), tr("रील", "Reels"), tr("खेल", "Games"), tr("मॉक", "Mock")).forEach { Pill(it, z.accentInk, z.card) }
        }
    }
}
