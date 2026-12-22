package org.zeustudy.app

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.zeustudy.app.data.Catalog
import org.zeustudy.app.data.ContentRepo
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Profile
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.Sync
import org.zeustudy.app.data.SyncState
import org.zeustudy.app.domain.Learning
import org.zeustudy.app.domain.NewContent
import org.zeustudy.app.domain.Origin

/** What a student-started sync brought: subject id to number of new lessons. Empty means up to date. */
data class SyncReport(val ok: Boolean, val lines: List<Pair<String, Int>>)

class App : Application() {
    lateinit var store: Store
    lateinit var content: ContentRepo
    lateinit var model: AppModel

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        content = ContentRepo(this, store)
        model = AppModel(this)
        Sync.schedule(this)
        Sync.initPush(this)
    }
}

/** App-wide state that survives rotation. Everything durable is in Store; this only mirrors it for the UI. */
class AppModel(private val app: App) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var ready by mutableStateOf(false); private set
    var failure by mutableStateOf<String?>(null); private set
    var catalog by mutableStateOf<Catalog?>(null); private set
    var units by mutableStateOf<List<LessonUnit>>(emptyList()); private set
    var profile by mutableStateOf<Profile?>(null); private set
    var signedIn by mutableStateOf(false); private set
    var hindi by mutableStateOf(true)
    var theme by mutableStateOf("system")
    var sync by mutableStateOf(SyncState.SAVED)
    var version by mutableIntStateOf(0); private set   // bump to recompute screens after a write
    var learning by mutableStateOf<Learning?>(null); private set
    /** Typed-block lesson packages (shown only in builds with BuildConfig.LESSON_PREVIEW). */
    var packages by mutableStateOf<List<org.zeustudy.app.data.LessonPackage>>(emptyList()); private set
    /** Ids of content a sync brought that the student has not opened yet (see NewContent). */
    var newFlags by mutableStateOf<Set<String>>(emptySet()); private set
    /** Result of a sync the student started from the Me tab; the Me tab shows it once and clears it. */
    var syncReport by mutableStateOf<SyncReport?>(null)

    // ---- in-app update ----
    /** A strictly newer release the server offers, or null. */
    var updateOffer by mutableStateOf<org.zeustudy.app.domain.AppRelease?>(null); private set
    /** 0..1 while downloading, null otherwise. */
    var updateProgress by mutableStateOf<Float?>(null); private set
    /** True after the APK was handed to Android, while its confirm screen is up. */
    var updateInstalling by mutableStateOf(false); private set
    var updateError by mutableStateOf<org.zeustudy.app.data.UpdateError?>(null); private set
    var updateDetail by mutableStateOf<String?>(null); private set
    /** Bumped on every resume, so screens re-check things like the "install unknown apps" permission. */
    var resumes by mutableIntStateOf(0); private set
    /** The student tapped Update but first had to allow installs in Settings: continue when they come back. */
    var updateAfterPermission = false

    val store get() = app.store
    val appContext: android.content.Context get() = app

    fun start() {
        if (ready) return
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { app.content.installBundled() } }
            if (result.isFailure) { failure = result.exceptionOrNull()?.message; return@launch }
            load()
            ready = true
            if (signedIn) { checkForUpdate(); syncNow() }
        }
    }

    private suspend fun load() {
        val (cat, list, prof, token) = withContext(Dispatchers.IO) {
            listOf(app.content.catalog(), app.content.units(),
                store.meta("profile")?.let { runCatching { Profile.parse(JSONObject(it)) }.getOrNull() }, Sync.token(store))
        }
        catalog = cat as Catalog?
        val pkgs = withContext(Dispatchers.IO) { if (BuildConfig.LESSON_PREVIEW) app.content.lessonPackages() else emptyList() }
        packages = pkgs
        @Suppress("UNCHECKED_CAST")
        units = list as List<LessonUnit>
        val current = units.map { it.id }.toSet() + pkgs.map { NewContent.pkgId(it.id) }
        newFlags = withContext(Dispatchers.IO) { reconcileNew(current, token != null) }
        updateOffer = withContext(Dispatchers.IO) {
            org.zeustudy.app.domain.AppUpdate.offer(org.zeustudy.app.data.Updater.stored(store), BuildConfig.VERSION_CODE)
        }
        profile = prof as Profile?
        signedIn = token != null
        // Parenthesised on purpose: `?:` binds tighter than `==`, which once turned every Hindi profile into English.
        hindi = profile?.hindi ?: ((store.meta("lang") ?: "hi") == "hi")
        theme = store.meta("theme") ?: "system"
        rebuild()
    }

    private fun rebuild() {
        val c = catalog; val p = profile
        learning = if (c != null && p != null && p.complete) Learning(store, c, units, p) else null
        version++
    }

    /** Updates the stored NEW flags for the content installed now. Serialised: two loads may run close together. */
    private fun reconcileNew(current: Set<String>, signedIn: Boolean): Set<String> = synchronized(newLock) {
        val state = NewContent.State(NewContent.decode(store.meta("knownContent")), NewContent.decode(store.meta("newContent")).orEmpty())
        // After a sign-in, wait for the first successful sync so the content it brings is the baseline, not "new".
        val signedInAt = store.meta("signedInAt")?.toLongOrNull()
        val lastSync = store.meta("sync")?.toLongOrNull()
        val ready = !signedIn || signedInAt == null || (lastSync != null && lastSync >= signedInAt)
        val next = NewContent.reconcile(state, current, ready)
        store.setMeta("knownContent", next.known?.let(NewContent::encode))
        store.setMeta("newContent", NewContent.encode(next.flags).ifEmpty { null })
        next.flags
    }
    private val newLock = Any()

    /** Units and lesson packages the student can open, for NEW badges. */
    fun contentItems(): List<NewContent.Item> {
        val l = learning ?: return emptyList()
        return l.units.map { NewContent.Item(it.id, it.subject, it.chapter) } +
            packages.map { NewContent.Item(NewContent.pkgId(it.id), it.subject, it.chapter) }
    }

    /** Opening a lesson clears its NEW flag. */
    fun markSeenForRoute(route: String) {
        val id = NewContent.idForRoute(route) ?: return
        if (id !in newFlags) return
        newFlags = NewContent.clear(newFlags, id)
        scope.launch(Dispatchers.IO) { synchronized(newLock) {
            val stored = NewContent.decode(store.meta("newContent")).orEmpty()
            store.setMeta("newContent", NewContent.encode(NewContent.clear(stored, id)).ifEmpty { null })
        } }
    }

    /** Cheap GET /v1/app at start, so an update shows without waiting for a full sync. Silent when offline. */
    private fun checkForUpdate() {
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    val token = Sync.token(store) ?: return@runCatching null
                    org.zeustudy.app.data.Updater.check(token).also { org.zeustudy.app.data.Updater.save(store, it) }
                }
            }
            if (found.isSuccess) updateOffer = org.zeustudy.app.domain.AppUpdate.offer(found.getOrNull(), BuildConfig.VERSION_CODE)
        }
    }

    fun onResumed() {
        resumes++
        if (updateAfterPermission && canInstall()) { updateAfterPermission = false; startUpdate() }
    }

    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    /** Download, verify (size + SHA-256) and hand to PackageInstaller. Only ever started by the student's tap. */
    fun startUpdate() {
        val release = updateOffer ?: return
        if (updateProgress != null || updateInstalling) return
        updateError = null; updateDetail = null; updateProgress = 0f
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val token = Sync.token(store) ?: throw org.zeustudy.app.data.UpdateFailed(org.zeustudy.app.data.UpdateError.SIGNED_OUT)
                    val file = org.zeustudy.app.data.Updater.download(app, token, release) { p -> scope.launch { if (updateProgress != null) updateProgress = p } }
                    org.zeustudy.app.data.Updater.install(app, file)
                }
            }
            updateProgress = null
            result.onSuccess { updateInstalling = true }.onFailure { e ->
                org.zeustudy.app.data.Updater.clearCache(app)
                updateError = (e as? org.zeustudy.app.data.UpdateFailed)?.reason ?: org.zeustudy.app.data.UpdateError.NETWORK
                updateDetail = e.message
            }
        }
    }

    /** Called by UpdateReceiver with the install session's outcome (null error = installed). */
    fun updateFinished(error: org.zeustudy.app.data.UpdateError?, detail: String?) {
        updateInstalling = false
        updateProgress = null
        updateError = error
        updateDetail = detail
    }

    fun photoFile(): java.io.File? = org.zeustudy.app.data.ProfilePhoto.file(app, store)

    fun assetFile(sha: String) = app.content.assetFile(sha)
    fun lessonProgress() = store.lessonProgress()
    fun openedPackage(id: String, variant: String) { store.markLessonOpened(id, variant); version++ }
    fun finishedPackage(id: String) { store.markLessonFinished(id); version++ }

    fun refreshFromStore() { scope.launch { load(); updateSyncState() } }
    fun changed() { version++; scope.launch { updateSyncState() } }

    fun setLanguage(hi: Boolean) {
        hindi = hi
        store.setMeta("lang", if (hi) "hi" else "en")
        profile?.let { saveProfile(it.copy(hindi = hi), push = false) }
    }

    fun setThemeChoice(t: String) { theme = t; store.setMeta("theme", t) }

    fun onSignedIn(token: String, prof: Profile) {
        val previous = store.meta("profile")?.let { runCatching { Profile.parse(JSONObject(it)) }.getOrNull() }
        if (previous != null && previous.id != prof.id) {  // a different student on this phone
            store.wipeLearner()
            org.zeustudy.app.data.ProfilePhoto.clear(app, store)
        }
        // NEW badges start fresh: the first sync after sign-in sets the baseline without flagging anything.
        store.setMeta("knownContent", null)
        store.setMeta("newContent", null)
        store.setMeta("signedInAt", System.currentTimeMillis().toString())
        newFlags = emptySet()
        store.setMeta("token", org.zeustudy.app.data.Vault.seal(token))
        store.setMeta("signedOutReason", null)
        // The server owns name, exams and primary. Same student again: keep this phone's language, focus and given consent.
        val same = previous?.id == prof.id
        val merged = prof.copy(hindi = hindi, focus = if (same) previous.focus ?: prof.focus else prof.focus,
            consent = prof.consent || (same && previous.consent))
        store.setMeta("profile", merged.toJson().toString())
        if (merged.consent && !prof.consent) store.setMeta("profileDirty", "1")  // send the consent the server lacks
        profile = merged
        signedIn = true
        rebuild()
    }

    /** Saves locally at once; the server copy follows on the next sync if this phone is offline. */
    fun saveProfile(p: Profile, push: Boolean = true) {
        store.setMeta("profile", p.toJson().toString())
        if (push) store.setMeta("profileDirty", "1")
        profile = p
        rebuild()
        if (push) syncNow()
    }

    fun signOut(wipe: Boolean) {
        val token = Sync.token(store)
        scope.launch(Dispatchers.IO) { runCatching { org.zeustudy.app.data.Api.call("/v1/logout", JSONObject(), token) } }
        store.setMeta("token", null)
        org.zeustudy.app.data.ProfilePhoto.clear(app, store)
        if (wipe) store.wipeLearner()
        signedIn = false
        if (wipe) { profile = null }
        rebuild()
    }

    /** [report]: the student asked for this sync, so afterwards say what arrived (one line per subject). */
    fun syncNow(report: Boolean = false) {
        scope.launch {
            sync = SyncState.SYNCING
            val before = newFlags
            val r = Sync.run(app)
            if (r.signedOut) signedIn = false
            if (r.contentChanged || report) load()
            updateSyncState()
            if (report && !r.signedOut) {
                val lines = NewContent.summarize(before, newFlags, contentItems(), learning?.subjects?.map { it.id }.orEmpty())
                syncReport = SyncReport(r.ok, lines)
            }
        }
    }

    private suspend fun updateSyncState() {
        val (last, err) = withContext(Dispatchers.IO) { store.meta("sync")?.toLongOrNull() to store.meta("syncError") }
        if (sync == SyncState.SYNCING && err == null && last == null) return
        sync = when {
            err == "offline" -> SyncState.OFFLINE
            err != null -> SyncState.RETRY
            last != null && System.currentTimeMillis() - last < 20 * 60_000 -> SyncState.SYNCED
            else -> SyncState.SAVED
        }
        signedIn = withContext(Dispatchers.IO) { Sync.token(store) != null }
    }

    // ---------------- active study time ----------------
    private var tracking: Job? = null
    private var lastTouch = 0L
    private var origin = Origin.OWN
    private var chapter: String? = null
    var foreground = false
        set(v) { field = v; if (!v) flush() }

    private var sessionId: String? = null
    /** True while an in-app lesson video is actually playing. Playing time counts as study without touches. */
    var videoPlaying = false

    /**
     * Called by study screens while visible. Opens one attendance session per screen visit.
     * Counted time = foreground time with a touch in the last minute, or with the lesson video playing.
     */
    fun beginStudy(o: Origin, chapterId: String?, kind: String = "lesson", unit: String? = null, session: String? = null): String {
        origin = o; chapter = chapterId; touch()
        val id = session ?: java.util.UUID.randomUUID().toString()
        if (id != sessionId) { flush(); sessionId = id; store.openSession(id, kind, unit, chapterId, if (o == Origin.PATH) "path" else "own") }
        if (tracking?.isActive == true) return id
        tracking = scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                val video = videoPlaying && foreground
                val delta = (if (video) now - last else minOf(now, lastTouch + IDLE_LIMIT_MS) - last).coerceIn(0, 2000)
                last = now
                if (foreground && delta > 0) { pending += delta; if (video) pendingVideo += delta }
                if (pending >= 10_000) flush()
            }
        }
        return id
    }

    /**
     * Ends [id]'s session only. During an animated screen change the next screen starts its session before the
     * previous one is disposed, so ending "whatever is open" would stop the new screen's study time.
     */
    fun endStudy(id: String) {
        if (id != sessionId) return
        tracking?.cancel(); tracking = null; videoPlaying = false; flush(); sessionId = null
    }
    fun touch() { lastTouch = SystemClock.elapsedRealtime() }

    private var pending = 0L
    private var pendingVideo = 0L
    private fun flush() { if (pending > 0) { record(pending, pendingVideo); pending = 0; pendingVideo = 0 } }

    private fun record(ms: Long, videoMs: Long) {
        val o = origin; val ch = chapter; val sid = sessionId
        scope.launch(Dispatchers.IO) {
            val before = store.day().goal
            store.tx {
                store.updateDay(this) { d ->
                    val t = if (ch != null) Learning.bumpTopic(d.topics, ch, "ms", ms) else d.topics
                    val cap = (86_400_000L - d.totalMs).coerceAtLeast(0)
                    val add = minOf(ms, cap)
                    if (o == Origin.PATH) d.copy(pathMs = d.pathMs + add, topics = t) else d.copy(ownMs = d.ownMs + add, topics = t)
                }
                if (sid != null) store.addSessionTime(this, sid, ms, videoMs)
            }
            val after = store.day().goal
            withContext(Dispatchers.Main) {
                version++
                if (!before && after) { learning?.checkBadges(); justReachedGoal = true; syncNow() }
            }
        }
    }

    var justReachedGoal by mutableStateOf(false)
    /** Bumped for real milestones only (goal reached, perfect quiz, 3-star concept); Root plays a confetti burst. */
    var celebrations by mutableIntStateOf(0); private set
    fun celebrate() { celebrations++ }
    var pendingRoute by mutableStateOf<String?>(null)

    companion object { const val IDLE_LIMIT_MS = 60_000L }
}
