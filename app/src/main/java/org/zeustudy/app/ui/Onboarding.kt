package org.zeustudy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.Api
import org.zeustudy.app.data.ApiError
import org.zeustudy.app.data.NotConfigured
import org.zeustudy.app.data.Profile
import org.zeustudy.app.data.SyncState

@Composable
fun Onboarding(model: AppModel) {
    val signedIn = model.signedIn
    var step by rememberSaveable { mutableStateOf(if (!signedIn) "code" else "language") }
    if (!signedIn && step != "code") step = "code"
    // Exams are set by Admin on the server. Until they are, the student waits instead of choosing.
    if (signedIn && step != "code" && model.profile?.exams.isNullOrEmpty()) { WaitingScreen(model); return }
    when (step) {
        "code" -> InviteScreen(model) { step = if (model.profile?.complete == true) "done" else "language" }
        "language" -> LanguageScreen(model, onBack = null) { step = "privacy" }
        "privacy" -> PrivacyScreen(model, onBack = { step = "language" }) {
            model.saveProfile(model.profile!!.copy(consent = true, hindi = model.hindi), push = true)
        }
    }
}

/** Shown when Admin has not yet set this student's exams on the server. */
@Composable
private fun WaitingScreen(model: AppModel) {
    val z = LocalZeu.current
    val syncing = model.sync == SyncState.SYNCING
    ScreenColumn {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ZeuStudy", style = Type.title, color = z.accentInk)
            LangToggle { model.setLanguage(!model.hindi) }
        }
        Spacer(Modifier.heightIn(min = 24.dp))
        H1(tr("एडमिन अभी आपकी प्रोफ़ाइल बना रहे हैं", "Admin is still setting up your profile"))
        Body(tr("एडमिन आपकी परीक्षाएँ चुनेंगे। उसके बाद आपके पाठ यहाँ दिखेंगे।",
            "Admin will choose your exams. Your lessons will appear here after that."))
        Muted(tr("कुछ देर बाद फिर जाँचें, या एडमिन से पूछें।", "Check again in a little while, or ask Admin."))
        Btn(if (syncing) tr("जाँच रहे हैं…", "Checking…") else tr("फिर से जाँचें", "Check again"), Modifier.fillMaxWidth(),
            enabled = !syncing) { model.syncNow() }
        if (model.sync == SyncState.OFFLINE) Muted(tr("इंटरनेट नहीं मिला। कनेक्शन जाँचें।", "No internet. Check your connection."))
    }
}

/** Read-only list of the exams Admin chose. Shown during onboarding. */
@Composable
fun TeacherExams(model: AppModel) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val p = model.profile ?: return
    ClayCard {
        Text(tr("आपकी परीक्षाएँ (एडमिन द्वारा तय)", "Your exams (set by Admin)"), style = Type.eyebrow, color = z.muted)
        p.exams.forEach { id ->
            val name = model.catalog?.exam(id)?.name?.pick(hi) ?: id
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                Body(name + if (p.exams.size > 1 && p.primary == id) tr(" · मुख्य", " · main") else "")
            }
        }
        Muted(tr("केवल एडमिन इसे बदल सकते हैं।", "Only Admin can change this."))
    }
}

@Composable
private fun StepDots(step: Int) {
    val z = LocalZeu.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.semantics { stateDescription = "$step / 2" }) {
        repeat(2) { i -> Box(Modifier.width(22.dp).padding(vertical = 0.dp).heightIn(6.dp, 6.dp).clip(RoundedCornerShape(3.dp))
            .background(if (i < step) z.accent else z.line)) }
    }
}

@Composable
private fun InviteScreen(model: AppModel, done: () -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(model.store.meta("signedOutReason")?.let { if (hi) "फिर से साइन इन करें। $it" else "Please sign in again. $it" }) }
    val scope = rememberCoroutineScope()
    fun submit() {
        if (busy || code.isBlank()) return
        busy = true; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Api.call("/v1/login", JSONObject().put("code", code.trim())) } }
            busy = false
            r.onSuccess { model.onSignedIn(it.getString("token"), Profile.parse(it.getJSONObject("profile"))); code = ""; done() }
                .onFailure { e ->
                    error = when {
                        e is ApiError && e.status == 401 -> if (hi) "यह कोड काम नहीं किया। एडमिन से कोड दोबारा जाँचें।" else "That code didn’t work. Check it with Admin."
                        e is ApiError && e.status == 429 -> if (hi) "बहुत बार कोशिश हुई। 10 मिनट बाद फिर करें।" else "Too many tries. Wait 10 minutes."
                        e is NotConfigured -> if (hi) "इस ऐप में सर्वर सेट नहीं है।" else "This build has no server address."
                        else -> if (hi) "पहली बार साइन इन के लिए इंटरनेट चाहिए। कनेक्शन जाँचें।" else "First sign-in needs internet. Check your connection."
                    }
                }
        }
    }
    ScreenColumn {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ZeuStudy", style = Type.title, color = z.accentInk)
            LangToggle { model.setLanguage(!model.hindi) }
        }
        Spacer(Modifier.heightIn(min = 24.dp))
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(z.accent), contentAlignment = Alignment.Center) {
            Text("Z", style = Type.display, color = z.onAccent)
        }
        H1(tr("अपनी गति से तैयारी", "Prepare at your own pace"))
        Body(tr("एडमिन से मिला आमंत्रण कोड डालें।", "Enter the invite code Admin gave you."))
        OutlinedTextField(code, { code = it.take(24) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(tr("आमंत्रण कोड", "Invite code")) }, placeholder = { Text("ZS-XXXX-XXXX") },
            isError = error != null, supportingText = { error?.let { Text(it) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit() }), shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = z.accent, unfocusedBorderColor = z.line, focusedTextColor = z.ink,
                unfocusedTextColor = z.ink, focusedContainerColor = z.card, unfocusedContainerColor = z.card))
        Btn(if (busy) tr("जाँच रहे हैं…", "Checking…") else tr("शुरू करें", "Join"), Modifier.fillMaxWidth(), enabled = !busy && code.isNotBlank()) { submit() }
        Muted(tr("पहली बार इंटरनेट चाहिए। उसके बाद 7 दिन तक बिना इंटरनेट पढ़ सकते हैं।",
            "You need internet once. After that you can study offline for 7 days and more."))
    }
}

@Composable
private fun LanguageScreen(model: AppModel, onBack: (() -> Unit)?, next: () -> Unit) {
    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically) { TopBar(onBack); }
        StepDots(1)
        H1("भाषा चुनें · Choose language")
        Body("सवाल, विकल्प और उत्तर दोनों भाषाओं में एक जैसे हैं। पढ़ते समय कभी भी बदलें।\nQuestions, options and answers match in both. Switch any time while studying.")
        Chip("हिंदी", model.hindi, Modifier.fillMaxWidth()) { model.setLanguage(true) }
        Chip("English", !model.hindi, Modifier.fillMaxWidth()) { model.setLanguage(false) }
        Spacer(Modifier.heightIn(min = 24.dp))
        Btn(tr("आगे", "Continue"), Modifier.fillMaxWidth(), onClick = next)
    }
}

@Composable
private fun PrivacyScreen(model: AppModel, onBack: () -> Unit, accept: () -> Unit) {
    val z = LocalZeu.current
    ScreenColumn {
        TopBar(onBack)
        StepDots(2)
        TeacherExams(model)
        H1(tr("एडमिन क्या देख सकते हैं", "What Admin can see"))
        ClayCard {
            listOf(
                tr("रोज़ के पढ़ाई के मिनट: सुझाया रास्ता और आपकी अपनी पसंद अलग-अलग", "Daily study minutes, path and your own choice shown separately"),
                tr("कौन से अध्याय खोले और पूरे किए", "Which chapters you opened and finished"),
                tr("अभ्यास और मिनी मॉक के नतीजे", "Practice and mini mock results"),
                tr("फ़ोन आख़िरी बार कब सिंक हुआ", "When your phone last synced"),
            ).forEach { line ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.check, null, tint = z.ok, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Body(line)
                }
            }
        }
        ClayCard(fill = z.greySoft) {
            Text(tr("कभी नहीं", "Never"), style = Type.bodyStrong, color = z.ink)
            Body(tr("फ़ोन की दूसरी ऐप, संदेश, लोकेशन या ZeuStudy के बाहर कुछ भी नहीं। कोई रैंकिंग या सार्वजनिक प्रोफ़ाइल नहीं।",
                "Other apps, messages, location or anything outside ZeuStudy. No rankings and no public profile."))
        }
        Muted(tr("पढ़ाई पहले फ़ोन में सेव होती है और इंटरनेट मिलने पर भेजी जाती है। 7 दिन की सामग्री पहले से फ़ोन में है।",
            "Study is saved on your phone first and sent when you’re online. Seven days of lessons are already on the phone."))
        Btn(tr("ठीक है, शुरू करें", "Agree and start"), Modifier.fillMaxWidth(), onClick = accept)
    }
}
