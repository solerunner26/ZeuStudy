package org.zeustudy.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.zeustudy.app.App
import org.zeustudy.app.BuildConfig
import org.zeustudy.app.MainActivity
import org.zeustudy.app.R
import java.time.LocalTime
import java.util.concurrent.TimeUnit

enum class SyncState { SYNCED, SAVED, SYNCING, RETRY, OFFLINE }

data class SyncResult(val ok: Boolean, val contentChanged: Boolean = false, val signedOut: Boolean = false, val error: String? = null)

/** Account and sync. Study never waits for the network: everything is saved locally first, then sent. */
object Sync {
    private val lock = Mutex()
    private const val WORK = "zeustudy-sync"

    fun token(store: Store): String? = store.meta("token")?.let(Vault::open)

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun now(context: Context) {
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("$WORK-now", ExistingWorkPolicy.REPLACE, req)
    }

    suspend fun run(context: Context): SyncResult = lock.withLock {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext as App
            val store = app.store
            val token = token(store) ?: return@withContext SyncResult(false, error = "signed out")
            try {
                if (store.meta("profileDirty") == "1") {
                    store.meta("profile")?.let { p ->
                        val profile = Profile.parse(JSONObject(p))
                        Api.call("/v1/profile", profileBody(profile), token)
                        store.setMeta("profileDirty", null)
                    }
                }
                val days = JSONArray()
                for (d in store.days(java.time.LocalDate.parse(todayKey()).minusDays(34).toString())) {
                    val topics = JSONObject()
                    for (k in d.topics.keys()) {
                        val t = d.topics.getJSONObject(k)
                        topics.put(k, JSONObject().apply {
                            for (f in listOf("opened", "finished", "attempted", "correct")) put(f, t.optLong(f))
                            put("seconds", t.optLong("ms") / 1000)
                        })
                    }
                    days.put(JSONObject().put("day", d.day).put("seq", d.seq).put("pathS", d.pathMs / 1000).put("ownS", d.ownMs / 1000)
                        .put("lessons", d.lessons).put("practice", d.practice).put("correct", d.correct).put("topics", topics))
                }
                val mocks = store.unsyncedMocks()
                val reports = store.unsyncedReports()
                val acks = store.unackedMessages()
                val sessions = store.unsyncedSessions()
                val asks = store.videoAsks().filter { !it.synced }
                val quiet = quietHours(store)
                val body = JSONObject().put("appVersion", BuildConfig.VERSION_NAME).put("days", days)
                    .put("mocks", JSONArray(mocks.map { it.second })).put("reports", JSONArray(reports))
                    .put("sessions", JSONArray(sessions))
                    .put("videos", JSONArray(asks.map { JSONObject().put("id", it.id).put("video", it.video).put("title", it.title) }))
                    .put("delivered", JSONArray(acks))
                    .put("push", JSONObject().put("on", pushOn(context, store)).put("token", store.meta("pushToken"))
                        .put("quietStart", quiet.first).put("quietEnd", quiet.second))
                val r = Api.call("/v1/sync", body, token)
                store.markMocksSynced(mocks.map { it.first })
                store.markReportsSynced(reports.map { it.getString("id") })
                store.markAcked(acks)
                store.markSessionsSynced(sessions.map { it.getString("id") })
                store.markVideoAsksSynced(asks.map { it.id })
                store.applyVideoAnswers(r.optJSONArray("videos").objects())
                // Latest app release the server offers (null = none). Older servers omit the key: keep what we had.
                if (r.has("app")) Updater.save(store, org.zeustudy.app.domain.AppRelease.parse(r.optJSONObject("app")))
                r.optJSONObject("profile")?.let { server ->
                    val local = store.meta("profile")?.let { runCatching { Profile.parse(JSONObject(it)) }.getOrNull() }
                    val merged = mergeProfile(local, Profile.parse(server), store.meta("profileDirty") == "1")
                    store.setMeta("profile", merged.toJson().toString())
                    ProfilePhoto.sync(context, store, token, merged.photo)
                }
                for (m in r.optJSONArray("messages").objects()) {
                    val isNew = store.addMessage(m.getString("id"), m.getString("text"), m.optString("link", "today"), m.optLong("created"))
                    if (isNew) Notifier.reminder(context, m.getString("id"), m.getString("text"), m.optString("link", "today"))
                }
                var changed = false
                if (r.optInt("manifest") > (store.meta("manifestVersion")?.toIntOrNull() ?: 0)) changed = app.content.update(token)
                store.setMeta("sync", System.currentTimeMillis().toString())
                store.setMeta("syncError", null)
                SyncResult(true, changed)
            } catch (e: ApiError) {
                if (e.status == 401) {
                    store.setMeta("token", null)
                    store.setMeta("signedOutReason", e.message)
                    SyncResult(false, signedOut = true, error = e.message)
                } else {
                    store.setMeta("syncError", e.message)
                    SyncResult(false, error = e.message)
                }
            } catch (e: Exception) {
                store.setMeta("syncError", "offline")
                SyncResult(false, error = e.message ?: "offline")
            } finally {
                app.model.refreshFromStore()
            }
        }
    }

    /** The student may only send language, focus and consent. Everything else on the profile belongs to Admin. */
    fun profileBody(p: Profile): JSONObject = JSONObject()
        .put("lang", if (p.hindi) "hi" else "en").put("focus", p.focus).put("consent", p.consent)

    /**
     * Admin owns id, name, exams, primary and the contact details and photo, so those always come from the server,
     * even with unsent local edits.
     * Language and focus are the phone's own choices (changed without a push), so the phone's values win when it has them.
     * Consent stays true once given here, even if the server has not received it yet.
     */
    fun mergeProfile(local: Profile?, server: Profile, dirty: Boolean): Profile {
        if (local == null || local.id != server.id) return server
        return server.copy(hindi = local.hindi, focus = local.focus ?: server.focus,
            consent = server.consent || (dirty && local.consent))
    }

    fun quietHours(store: Store): Pair<Int, Int> = store.meta("quiet")?.split('-')?.mapNotNull { it.toIntOrNull() }
        ?.takeIf { it.size == 2 }?.let { it[0] to it[1] } ?: (22 to 8)

    fun pushOn(context: Context, store: Store): Boolean =
        store.meta("push") != "off" && NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun initPush(context: Context) {
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || BuildConfig.FIREBASE_PROJECT_ID.isBlank()) return
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID).build())
            }
            FirebaseMessaging.getInstance().isAutoInitEnabled = true
            FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
                val store = (context.applicationContext as App).store
                if (t != store.meta("pushToken")) { store.setMeta("pushToken", t); now(context) }
            }
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val r = Sync.run(applicationContext)
        return if (r.ok || r.signedOut || r.error == "signed out") Result.success() else Result.retry()
    }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        (applicationContext as App).store.setMeta("pushToken", token)
        Sync.now(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val d = message.data
        when (d["type"]) {
            "reminder" -> {
                val id = d["id"] ?: return
                val text = d["text"]?.take(200) ?: return
                val store = (applicationContext as App).store
                if (store.addMessage(id, text, d["link"] ?: "today", System.currentTimeMillis() / 1000)) {
                    Notifier.reminder(applicationContext, id, text, d["link"] ?: "today")
                }
                (applicationContext as App).model.refreshFromStore()
            }
            else -> Sync.now(applicationContext)
        }
    }
}

object Notifier {
    private const val CHANNEL = "reminders"

    /** Shown only with permission, outside quiet hours and before today's goal; it always waits in the app's inbox. */
    fun reminder(context: Context, id: String, text: String, link: String) {
        val store = (context.applicationContext as App).store
        if (store.meta("push") == "off") return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val (start, end) = Sync.quietHours(store)
        val hour = LocalTime.now(IST).hour
        val quiet = if (start == end) false else if (start < end) hour in start until end else hour >= start || hour < end
        if (quiet || store.day().goal) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(context, MainActivity::class.java).putExtra("link", link).putExtra("message", id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, id.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("ZeuStudy")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, 1, n) }
    }
}
