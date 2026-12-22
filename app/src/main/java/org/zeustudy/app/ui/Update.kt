package org.zeustudy.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.zeustudy.app.AppModel
import org.zeustudy.app.data.UpdateError

/** Calm "Update available" card, shown at the top of Today and Me while a newer version is offered. */
@Composable
fun UpdateCard(model: AppModel) {
    val release = model.updateOffer ?: return
    val z = LocalZeu.current
    val ctx = LocalContext.current
    val allowed = remember(model.resumes) { model.canInstall() }
    val progress = model.updateProgress
    ClayCard(fill = z.accentSoft) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(Ph.DownloadSimple, "brand", 40.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("अपडेट उपलब्ध", "Update available") + " · " + release.versionName.ifBlank { "${release.versionCode}" },
                    style = Type.bodyStrong, color = z.ink)
                Muted(tr("आपकी पढ़ाई और प्रगति वैसी ही रहेगी।", "Your study and progress stay as they are.") +
                    " · " + "%.1f MB".format(release.size / 1_048_576f))
            }
        }
        if (release.notes.isNotBlank()) Body(release.notes)
        when {
            progress != null -> {
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth(), color = z.accent, trackColor = z.card, drawStopIndicator = {})
                Muted(tr("डाउनलोड हो रहा है… ${(progress * 100).toInt()}%", "Downloading… ${(progress * 100).toInt()}%"))
            }
            model.updateInstalling -> Muted(tr("Android से पुष्टि करें: \"इंस्टॉल करें\" दबाएँ।", "Confirm with Android: tap \"Install\"."))
            !allowed -> {
                Muted(tr("एक बार की अनुमति: ZeuStudy को अपना अपडेट इंस्टॉल करने दें, फिर वापस आएँ।",
                    "One-time step: allow ZeuStudy to install its own update, then come back."))
                Btn(tr("अनुमति दें", "Allow"), Modifier.fillMaxWidth()) {
                    model.updateAfterPermission = true
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))) }
                }
            }
            else -> Btn(tr("अपडेट करें", "Update"), Modifier.fillMaxWidth()) { model.startUpdate() }
        }
        model.updateError?.let { e ->
            Text(when (e) {
                UpdateError.NETWORK -> tr("डाउनलोड नहीं हुआ। इंटरनेट जाँचकर फिर कोशिश करें।", "The download didn’t finish. Check your internet and try again.")
                UpdateError.SIGNED_OUT -> tr("अपडेट के लिए फिर से साइन इन करें।", "Please sign in again to update.")
                UpdateError.SIZE, UpdateError.HASH -> tr("डाउनलोड की जाँच सही नहीं निकली, इसलिए इंस्टॉल नहीं किया। फिर कोशिश करें।",
                    "The download didn’t pass its check, so it was not installed. Please try again.")
                UpdateError.INSTALL -> tr("इंस्टॉल नहीं हुआ।", "The install didn’t complete.") + (model.updateDetail?.let { " ($it)" } ?: "")
                UpdateError.CANCELLED -> tr("अपडेट रोका गया। जब चाहें फिर से करें।", "Update cancelled. You can try again any time.")
            }, style = Type.small, color = if (e == UpdateError.CANCELLED) z.muted else z.bad)
        }
    }
}
