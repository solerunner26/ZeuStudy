package org.zeustudy.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.zeustudy.app.AppModel
import org.zeustudy.app.BuildConfig
import org.zeustudy.app.data.IST
import org.zeustudy.app.data.Profile
import org.zeustudy.app.data.Sync
import org.zeustudy.app.data.SyncState
import org.zeustudy.app.domain.ProfileInfo
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter

private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, h:mm a")

@Composable
fun MeScreen(model: AppModel, go: (String) -> Unit) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    val ctx = LocalContext.current
    val store = model.store
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val t = tick + model.version
    var signOut by remember { mutableStateOf(false) }
    val notifAllowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        store.setMeta("push", if (ok) "on" else "off"); tick++; Sync.now(ctx)
    }
    val pushOn = store.meta("push") != "off" && notifAllowed
    val (qs, qe) = Sync.quietHours(store)
    ScreenColumn {
        UpdateCard(model)
        model.profile?.let { ProfileCard(model, it) }
        TrophyShelfCard(model, go)
        ClayCard {
            Text(tr("भाषा", "Language"), style = Type.eyebrow, color = z.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("हिंदी", model.hindi, Modifier.weight(1f)) { model.setLanguage(true) }
                Chip("English", !model.hindi, Modifier.weight(1f)) { model.setLanguage(false) }
            }
            Text(tr("थीम", "Appearance"), style = Type.eyebrow, color = z.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to tr("फ़ोन जैसा", "System"), "light" to tr("हल्का", "Light"), "dark" to tr("गहरा", "Dark")).forEach { (id, label) ->
                    Chip(label, model.theme == id, Modifier.weight(1f)) { model.setThemeChoice(id) }
                }
            }
        }
        ClayCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("एडमिन के रिमाइंडर", "Reminders from Admin"), style = Type.bodyStrong, color = z.ink)
                    Muted(tr("शांत समय $qs:00–$qe:00 में कोई सूचना नहीं।", "Nothing during quiet hours, $qs:00–$qe:00."))
                }
                val reminderLabel = tr("रिमाइंडर", "Reminders")
                Switch(pushOn, modifier = Modifier.semantics { contentDescription = reminderLabel }, onCheckedChange = { on ->
                    if (on && Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (on && !notifAllowed) {
                        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                    } else { store.setMeta("push", if (on) "on" else "off"); tick++; Sync.now(ctx) }
                }, colors = SwitchDefaults.colors(checkedTrackColor = z.accent))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(22 to 8, 21 to 7, 23 to 9).forEach { (a, b) ->
                    Chip("$a–$b", qs == a && qe == b, Modifier.weight(1f)) { store.setMeta("quiet", "$a-$b"); tick++; Sync.now(ctx) }
                }
            }
        }
        ClayCard {
            Text(tr("ऑफ़लाइन और सिंक", "Offline and sync"), style = Type.eyebrow, color = z.muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                SyncPill(model.sync) { model.syncNow(report = true) }
                Spacer(Modifier.weight(1f))
                Btn(if (model.sync == SyncState.SYNCING) tr("सिंक हो रहा है…", "Syncing…") else tr("अभी सिंक करें", "Sync now"),
                    kind = BtnKind.TEXT, enabled = model.sync != SyncState.SYNCING) { model.syncNow(report = true) }
            }
            val last = store.meta("sync")?.toLongOrNull()
            Body(if (last == null) tr("अभी तक सिंक नहीं हुआ। पढ़ाई फ़ोन में सुरक्षित है।", "Not synced yet. Your study is safe on this phone.")
                else tr("आख़िरी सिंक: ", "Last sync: ") + Instant.ofEpochMilli(last).atZone(IST).format(STAMP))
            Muted(tr("बिना इंटरनेट भी सब पढ़ाई और प्रगति चलती है। इंटरनेट मिलने पर अपने आप भेजी जाती है।",
                "Everything works without internet. Progress is sent automatically when you’re online."))
        }
        Btn(tr("साइन आउट", "Sign out"), Modifier.fillMaxWidth(), BtnKind.DANGER) { signOut = true }
        // The privacy text stays one tap away (Play Store expects it to be reachable).
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(tr("गोपनीयता · जानकारी", "Privacy · About"), style = Type.label, color = z.accentInk,
                modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape)
                    .clickable(role = Role.Button) { go("privacy") }.padding(horizontal = 12.dp, vertical = 14.dp))
        }
    }
    if (signOut) AlertDialog(onDismissRequest = { signOut = false }, containerColor = z.card,
        title = { Text(tr("साइन आउट करें?", "Sign out?"), style = Type.title, color = z.ink) },
        text = { Body(tr("दोबारा साइन इन के लिए एडमिन से नया कोड लेना होगा। अगर यह फ़ोन किसी और का है, तो अपनी पढ़ाई का रिकॉर्ड हटा दें।",
            "You’ll need a new code from Admin to sign in again. If this phone isn’t yours, remove your study record too.")) },
        confirmButton = { TextButton(onClick = { signOut = false; model.signOut(wipe = true) }) { Text(tr("साइन आउट और रिकॉर्ड हटाएँ", "Sign out and remove record"), color = z.bad) } },
        dismissButton = { TextButton(onClick = { signOut = false; model.signOut(wipe = false) }) { Text(tr("साइन आउट, रिकॉर्ड रखें", "Sign out, keep record"), color = z.accentInk) } })
    model.syncReport?.let { report ->
        AlertDialog(onDismissRequest = { model.syncReport = null }, containerColor = z.card,
            title = { Text(when {
                !report.ok -> tr("सिंक नहीं हुआ", "Couldn’t sync")
                report.lines.isEmpty() -> tr("आप अप टू डेट हैं", "You’re up to date")
                else -> tr("नया आया है", "New for you")
            }, style = Type.title, color = z.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        !report.ok -> Body(tr("इंटरनेट मिलने पर फिर कोशिश होगी। आपकी पढ़ाई फ़ोन में सुरक्षित है।",
                            "It will try again when you’re online. Your study is safe on this phone."))
                        report.lines.isEmpty() -> Body(tr("कोई नया पाठ नहीं है। सब कुछ ताज़ा है।", "No new lessons. Everything is current."))
                        else -> report.lines.forEach { (subject, n) ->
                            val name = model.catalog?.subject(subject)?.name?.pick(hi) ?: subject
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NewBadge(small = true); Spacer(Modifier.width(10.dp))
                                Body("$name: " + if (hi) (if (n == 1) "1 नया पाठ" else "$n नए पाठ") else (if (n == 1) "1 new lesson" else "$n new lessons"))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { model.syncReport = null }) { Text(tr("ठीक है", "OK"), color = z.accentInk) } })
    }
}

/** Round photo, or initials in a circle when there is none. The file is read off the main thread. */
@Composable
fun Avatar(model: AppModel, p: Profile, size: Dp) {
    val z = LocalZeu.current
    val file = remember(model.version, p.photo) { if (p.photo == null) null else model.photoFile() }
    val photo by produceState<ImageBitmap?>(null, file?.path, file?.lastModified()) {
        value = file?.let { f -> withContext(Dispatchers.IO) { decodeSmall(f, 320) } }
    }
    Box(Modifier.size(size).clip(CircleShape).background(z.accentSoft).border(2.dp, z.accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center) {
        val img = photo
        if (img != null) Image(img, null, Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(ProfileInfo.initials(p), style = Type.title, color = z.accentInk)
    }
}

private fun decodeSmall(f: File, target: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) sample *= 2
    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()

/** Read-only profile set by Admin: photo, name, contact rows (empty ones skipped) and exams. */
@Composable
private fun ProfileCard(model: AppModel, p: Profile) {
    val z = LocalZeu.current
    val hi = LocalHindi.current
    ClayCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(model, p, 72.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                H2(p.fullName.ifBlank { tr("मैं", "Me") })
                if (p.batch.isNotBlank()) Muted(tr("बैच ", "Batch ") + p.batch)
            }
        }
        val rows = ProfileInfo.rows(p, hi).filter { it.first != "batch" }
        val exams = p.exams.map { id ->
            (model.catalog?.exam(id)?.name?.pick(hi) ?: id) + if (p.exams.size > 1 && p.primary == id) tr(" (मुख्य)", " (main)") else ""
        }
        if (rows.isNotEmpty() || exams.isNotEmpty()) HorizontalDivider(color = z.line)
        rows.forEach { (key, value) ->
            val (icon, label) = when (key) {
                "phone" -> Ph.Phone to tr("मोबाइल", "Mobile")
                "email" -> Ph.Envelope to tr("ईमेल", "Email")
                "city" -> Ph.MapPin to tr("स्थान", "Location")
                else -> Ph.Calendar to tr("जन्म तिथि", "Date of birth")
            }
            InfoRow(icon, label, value)
        }
        if (exams.isNotEmpty()) InfoRow(Ph.Exam, if (exams.size > 1) tr("परीक्षाएँ", "Exams") else tr("परीक्षा", "Exam"), exams.joinToString(" · "))
        Text(tr("केवल एडमिन आपकी प्रोफ़ाइल बदल सकते हैं।", "Only Admin can change your profile."), style = Type.small, color = z.muted)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    val z = LocalZeu.current
    Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = z.accentInk, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = Type.label, color = z.muted)
            Text(value, style = Type.body, color = z.ink)
        }
    }
}

/** Messages from Admin, newest first. Opening the screen marks them seen; unseen ones keep a dot this time. */
@Composable
fun MessagesScreen(model: AppModel, back: () -> Unit, go: (String) -> Unit) {
    val z = LocalZeu.current
    val messages = remember { model.store.messages() }
    LaunchedEffect(Unit) { if (messages.any { !it.seen }) { model.store.markAllSeen(); model.changed() } }
    ScreenColumn {
        TopBar(back, tr("एडमिन के संदेश", "Messages from Admin"))
        if (messages.isEmpty()) {
            Spacer(Modifier.heightIn(min = 32.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Icon3D(Ph.Bell, "brand", 64.dp) }
            Text(tr("अभी कोई संदेश नहीं", "No messages yet"), style = Type.heading, color = z.ink, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
            Muted(tr("एडमिन का संदेश आने पर यहाँ दिखेगा।", "When Admin sends a message, it shows up here."),
                Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        }
        messages.forEach { m ->
            val open = m.link.takeIf { it in setOf("review", "learn", "progress", "mock") }
            ClayCard(onClick = open?.let { o -> { go(o) } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!m.seen) { Box(Modifier.size(8.dp).clip(CircleShape).background(z.neon)); Spacer(Modifier.width(8.dp)) }
                    Muted(Instant.ofEpochSecond(m.created).atZone(IST).format(STAMP))
                }
                Body(m.text)
                if (open != null) Text(tr("खोलें", "Open") + " →", style = Type.label, color = z.accentInk)
            }
        }
    }
}

/** Privacy text and app details, reachable from the bottom of the Me tab. */
@Composable
fun PrivacyAboutScreen(model: AppModel, back: () -> Unit) {
    val z = LocalZeu.current
    val store = model.store
    ScreenColumn {
        TopBar(back, tr("गोपनीयता · जानकारी", "Privacy · About"))
        H2(tr("एडमिन क्या देख सकते हैं", "What Admin can see"))
        ClayCard {
            listOf(
                tr("रोज़ के पढ़ाई के मिनट: सुझाया रास्ता और आपकी अपनी पसंद अलग-अलग", "Daily study minutes, path and your own choice shown separately"),
                tr("कौन से अध्याय खोले और पूरे किए", "Which chapters you opened and finished"),
                tr("अभ्यास और मिनी मॉक के नतीजे", "Practice and mini mock results"),
                tr("फ़ोन आख़िरी बार कब सिंक हुआ", "When your phone last synced"),
            ).forEach { line ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.check, null, tint = z.accentInk, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Body(line)
                }
            }
        }
        ClayCard(fill = z.greySoft) {
            Text(tr("कभी नहीं", "Never"), style = Type.bodyStrong, color = z.ink)
            Body(tr("फ़ोन की दूसरी ऐप, संदेश, फ़ोन की लोकेशन या ZeuStudy के बाहर कुछ भी नहीं। कोई रैंकिंग या सार्वजनिक प्रोफ़ाइल नहीं।",
                "Other apps, messages, your phone’s location or anything outside ZeuStudy. No rankings and no public profile."))
        }
        Muted(tr("आपकी प्रोफ़ाइल (नाम, संपर्क, फ़ोटो) एडमिन भरते हैं और केवल आपको और एडमिन को दिखती है।",
            "Your profile (name, contact details, photo) is filled in by Admin and is seen only by you and Admin."))
        H2(tr("जानकारी", "About"))
        ClayCard {
            Body("ZeuStudy ${BuildConfig.VERSION_NAME}")
            val l = model.learning
            val packs = store.packVersions().filterKeys { it != "catalog" }
            if (l != null) Muted(tr("फ़ोन में ${l.units.size} पाठ · सामग्री संस्करण ${store.meta("manifestVersion") ?: "1"}",
                "${l.units.size} lessons on this phone · content version ${store.meta("manifestVersion") ?: "1"}") +
                if (packs.isEmpty()) "" else " (" + packs.entries.joinToString(", ") { "${it.key} v${it.value.first}" } + ")")
        }
    }
}
