package org.zeustudy.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

val IST: ZoneId = ZoneId.of("Asia/Kolkata")
fun today(): LocalDate = LocalDate.now(IST)
fun todayKey(): String = today().toString()
fun epochDay(): Long = today().toEpochDay()

/**
 * All learner data lives in one private SQLite database (excluded from backups). Each study write is a single
 * transaction so a crash never leaves half an answer. Forward-only migrations: add a new `if (old < n)` block.
 */
class Store(context: Context) : SQLiteOpenHelper(context, "zeustudy.db", null, 3) {

    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        listOf(
            "CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)",
            "CREATE TABLE pack (series TEXT PRIMARY KEY, version INTEGER NOT NULL, sha256 TEXT NOT NULL)",
            """CREATE TABLE unit (id TEXT PRIMARY KEY, series TEXT NOT NULL, version INTEGER NOT NULL, subject TEXT NOT NULL,
               chapter TEXT NOT NULL, ord INTEGER NOT NULL, body TEXT NOT NULL)""",
            "CREATE INDEX unit_subject ON unit(subject, ord)",
            """CREATE TABLE unit_state (unit TEXT PRIMARY KEY, opened INTEGER, finished INTEGER, stage INTEGER NOT NULL DEFAULT 0,
               due_day INTEGER, errors INTEGER NOT NULL DEFAULT 0, last_q TEXT, miss_q TEXT, learned_day INTEGER,
               mastered_day INTEGER, updated INTEGER NOT NULL)""",
            """CREATE TABLE attempt (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, day TEXT NOT NULL, unit TEXT NOT NULL,
               question TEXT NOT NULL, subject TEXT NOT NULL, chapter TEXT NOT NULL, mode TEXT NOT NULL, correct INTEGER NOT NULL,
               hinted INTEGER NOT NULL, delayed INTEGER NOT NULL, run TEXT NOT NULL, UNIQUE(run, question))""",
            "CREATE INDEX attempt_unit ON attempt(unit, at)",
            "CREATE TABLE run (id TEXT PRIMARY KEY, mode TEXT NOT NULL, ref TEXT NOT NULL, origin TEXT NOT NULL, data TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL)",
            """CREATE TABLE daily (day TEXT PRIMARY KEY, seq INTEGER NOT NULL, path_ms INTEGER NOT NULL, own_ms INTEGER NOT NULL,
               lessons INTEGER NOT NULL, practice INTEGER NOT NULL, correct INTEGER NOT NULL, topics TEXT NOT NULL)""",
            "CREATE TABLE mock (id TEXT PRIMARY KEY, exam TEXT NOT NULL, taken INTEGER NOT NULL, data TEXT NOT NULL, synced INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE report (id TEXT PRIMARY KEY, data TEXT NOT NULL, synced INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE message (id TEXT PRIMARY KEY, text TEXT NOT NULL, link TEXT NOT NULL, created INTEGER NOT NULL, seen INTEGER NOT NULL DEFAULT 0, acked INTEGER NOT NULL DEFAULT 0)",
            "CREATE TABLE badge (id TEXT PRIMARY KEY, day TEXT NOT NULL)",
        ).forEach(db::execSQL)
        onUpgrade(db, 1, 3)
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            // Attendance: one row per study session, kept until the server has it.
            db.execSQL("""CREATE TABLE session_log (id TEXT PRIMARY KEY, kind TEXT NOT NULL, unit TEXT, chapter TEXT, origin TEXT NOT NULL,
               started INTEGER NOT NULL, ended INTEGER NOT NULL, active_ms INTEGER NOT NULL DEFAULT 0, video_ms INTEGER NOT NULL DEFAULT 0,
               synced INTEGER NOT NULL DEFAULT 0)""")
        }
        if (old < 3) {
            // Typed-block lesson packages: one installed revision per concept. Progress is keyed by concept id,
            // so a newer revision replaces the content without touching the learner's progress.
            db.execSQL("""CREATE TABLE lesson_pkg (id TEXT PRIMARY KEY, revision INTEGER NOT NULL, sha256 TEXT NOT NULL,
               subject TEXT NOT NULL, chapter TEXT NOT NULL, body TEXT NOT NULL, installed INTEGER NOT NULL)""")
            db.execSQL("""CREATE TABLE lesson_progress (id TEXT PRIMARY KEY, opened INTEGER, finished INTEGER, variant TEXT,
               updated INTEGER NOT NULL)""")
        }
    }

    // ---------- typed-block lesson packages ----------
    data class PkgRow(val id: String, val revision: Int, val sha256: String, val subject: String, val chapter: String, val body: String)
    data class PkgProgress(val id: String, val opened: Long?, val finished: Long?, val variant: String?)

    fun lessonPkgs(): List<PkgRow> = readableDatabase.rawQuery("SELECT id, revision, sha256, subject, chapter, body FROM lesson_pkg ORDER BY subject, id", null)
        .use { c -> buildList { while (c.moveToNext()) add(PkgRow(c.getString(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5))) } }

    /** Replaces one package in a single transaction; the previous revision stays readable until this commits. */
    fun installLessonPkg(r: PkgRow) = tx {
        insertWithOnConflict("lesson_pkg", null, ContentValues().apply {
            put("id", r.id); put("revision", r.revision); put("sha256", r.sha256); put("subject", r.subject)
            put("chapter", r.chapter); put("body", r.body); put("installed", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun lessonProgress(): Map<String, PkgProgress> = readableDatabase.rawQuery("SELECT id, opened, finished, variant FROM lesson_progress", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), PkgProgress(c.getString(0), c.long(1), c.long(2), c.getString(3))) } }

    fun markLessonOpened(id: String, variant: String) = writableDatabase.execSQL(
        """INSERT INTO lesson_progress (id, opened, variant, updated) VALUES (?,?,?,?)
           ON CONFLICT(id) DO UPDATE SET opened=coalesce(lesson_progress.opened, excluded.opened), variant=excluded.variant, updated=excluded.updated""",
        arrayOf<Any?>(id, System.currentTimeMillis(), variant, System.currentTimeMillis()))

    fun markLessonFinished(id: String) = writableDatabase.execSQL(
        """INSERT INTO lesson_progress (id, opened, finished, updated) VALUES (?,?,?,?)
           ON CONFLICT(id) DO UPDATE SET finished=coalesce(lesson_progress.finished, excluded.finished), updated=excluded.updated""",
        arrayOf<Any?>(id, System.currentTimeMillis(), System.currentTimeMillis(), System.currentTimeMillis()))

    // ---------- attendance ----------
    fun openSession(id: String, kind: String, unit: String?, chapter: String?, origin: String) {
        val t = System.currentTimeMillis()
        writableDatabase.insertWithOnConflict("session_log", null, ContentValues().apply {
            put("id", id); put("kind", kind); put("unit", unit); put("chapter", chapter); put("origin", origin); put("started", t); put("ended", t)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun addSessionTime(db: SQLiteDatabase, id: String, activeMs: Long, videoMs: Long) {
        db.execSQL("UPDATE session_log SET active_ms=active_ms+?, video_ms=video_ms+?, ended=?, synced=0 WHERE id=?",
            arrayOf<Any>(activeMs, videoMs, System.currentTimeMillis(), id))
    }
    fun unsyncedSessions(): List<org.json.JSONObject> = readableDatabase.rawQuery(
        "SELECT id, kind, unit, chapter, origin, started, ended, active_ms, video_ms FROM session_log WHERE synced=0 AND active_ms>0 LIMIT 300", null)
        .use { c -> buildList { while (c.moveToNext()) add(org.json.JSONObject().put("id", c.getString(0)).put("kind", c.getString(1))
            .put("unit", c.getString(2)).put("chapter", c.getString(3)).put("origin", c.getString(4)).put("started", c.getLong(5) / 1000)
            .put("ended", c.getLong(6) / 1000).put("activeS", c.getLong(7) / 1000).put("videoS", c.getLong(8) / 1000)) } }
    fun markSessionsSynced(ids: List<String>) = ids.forEach { writableDatabase.execSQL("UPDATE session_log SET synced=1 WHERE id=?", arrayOf(it)) }

    // ---------- meta ----------
    fun meta(k: String): String? = readableDatabase.rawQuery("SELECT v FROM meta WHERE k=?", arrayOf(k)).use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    fun setMeta(k: String, v: String?) {
        if (v == null) writableDatabase.delete("meta", "k=?", arrayOf(k))
        else writableDatabase.insertWithOnConflict("meta", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** All meta keys that start with [prefix] (e.g. "stars:"). */
    fun metaPrefix(prefix: String): Map<String, String> = readableDatabase.rawQuery(
        "SELECT k, v FROM meta WHERE substr(k, 1, ?) = ?", arrayOf(prefix.length.toString(), prefix))
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }

    // ---------- concept stars (best concept-mock result, 0-3) ----------
    fun stars(): Map<String, Int> = metaPrefix("stars:").mapKeys { it.key.removePrefix("stars:") }.mapValues { it.value.toIntOrNull() ?: 0 }
    /** Keeps the best result; returns true when this is an improvement. */
    fun saveStars(unit: String, stars: Int): Boolean {
        val old = meta("stars:$unit")?.toIntOrNull() ?: 0
        if (stars <= old) return false
        setMeta("stars:$unit", stars.toString()); return true
    }

    // ---------- the student's own YouTube links ----------
    data class VideoAsk(val id: String, val video: String, val title: String, val at: Long, val state: String,
                        val unit: String?, val detail: String, val synced: Boolean)

    fun videoAsks(): List<VideoAsk> = runCatching { org.json.JSONArray(meta("videoAsks") ?: "[]") }.getOrDefault(org.json.JSONArray())
        .objects().map { VideoAsk(it.getString("id"), it.getString("video"), it.optString("title"), it.optLong("at"),
            it.optString("state", "new"), it.optString("unit").ifBlank { null }, it.optString("detail"), it.optBoolean("synced")) }

    private fun saveVideoAsks(list: List<VideoAsk>) = setMeta("videoAsks", org.json.JSONArray(list.take(50).map {
        org.json.JSONObject().put("id", it.id).put("video", it.video).put("title", it.title).put("at", it.at).put("state", it.state)
            .put("unit", it.unit).put("detail", it.detail).put("synced", it.synced) }).toString())

    /** One request per video; asking again keeps the first. */
    fun askVideo(video: String, title: String): VideoAsk {
        val list = videoAsks()
        list.firstOrNull { it.video == video }?.let { return it }
        val ask = VideoAsk(java.util.UUID.randomUUID().toString(), video, title.take(200), System.currentTimeMillis(), "new", null, "", false)
        saveVideoAsks(listOf(ask) + list); return ask
    }

    fun markVideoAsksSynced(ids: Collection<String>) = saveVideoAsks(videoAsks().map { if (it.id in ids) it.copy(synced = true) else it })

    /** Server answers: state, matching pack and a short reason. */
    fun applyVideoAnswers(answers: List<org.json.JSONObject>) {
        val byVideo = answers.associateBy { it.optString("video") }
        saveVideoAsks(videoAsks().map { a -> byVideo[a.video]?.let { r ->
            a.copy(state = r.optString("state", a.state), unit = r.optString("unit").ifBlank { null } ?: a.unit, detail = r.optString("detail"))
        } ?: a })
    }

    fun <T> tx(block: SQLiteDatabase.() -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try { val r = db.block(); db.setTransactionSuccessful(); return r } finally { db.endTransaction() }
    }

    // ---------- content ----------
    fun packVersions(): Map<String, Pair<Int, String>> = readableDatabase.rawQuery("SELECT series, version, sha256 FROM pack", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1) to c.getString(2)) } }

    /** Replace one series atomically: the old units stay readable until the new set commits. */
    fun installSeries(series: String, version: Int, sha: String, units: List<Pair<LessonUnit, String>>) = tx {
        delete("unit", "series=?", arrayOf(series))
        val stmt = compileStatement("INSERT OR REPLACE INTO unit VALUES (?,?,?,?,?,?,?)")
        for ((u, body) in units) {
            stmt.clearBindings()
            stmt.bindString(1, u.id); stmt.bindString(2, series); stmt.bindLong(3, u.version.toLong())
            stmt.bindString(4, u.subject); stmt.bindString(5, u.chapter); stmt.bindLong(6, u.order.toLong()); stmt.bindString(7, body)
            stmt.executeInsert()
        }
        insertWithOnConflict("pack", null, ContentValues().apply { put("series", series); put("version", version); put("sha256", sha) },
            SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun allUnitBodies(): List<String> = readableDatabase.rawQuery("SELECT body FROM unit ORDER BY subject, ord", null)
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    // ---------- learning state ----------
    data class UnitState(val unit: String, val opened: Long?, val finished: Long?, val stage: Int, val dueDay: Long?,
                         val errors: Int, val lastQ: String?, val missQ: String?, val learnedDay: Long?, val masteredDay: Long?)

    private fun Cursor.state() = UnitState(getString(0), long(1), long(2), getInt(3), long(4), getInt(5), getString(6),
        getString(7), long(8), long(9))
    private fun Cursor.long(i: Int): Long? = if (isNull(i)) null else getLong(i)

    fun states(): Map<String, UnitState> = readableDatabase.rawQuery(
        "SELECT unit, opened, finished, stage, due_day, errors, last_q, miss_q, learned_day, mastered_day FROM unit_state", null)
        .use { c -> buildMap { while (c.moveToNext()) { val s = c.state(); put(s.unit, s) } } }

    fun saveState(db: SQLiteDatabase, s: UnitState) {
        db.insertWithOnConflict("unit_state", null, ContentValues().apply {
            put("unit", s.unit); put("opened", s.opened); put("finished", s.finished); put("stage", s.stage); put("due_day", s.dueDay)
            put("errors", s.errors); put("last_q", s.lastQ); put("miss_q", s.missQ); put("learned_day", s.learnedDay)
            put("mastered_day", s.masteredDay); put("updated", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    data class Attempt(val at: Long, val day: String, val unit: String, val question: String, val subject: String,
                       val chapter: String, val mode: String, val correct: Boolean, val hinted: Boolean, val delayed: Boolean)

    /** Returns false when this run already recorded the question (double tap or replay after a crash). */
    fun insertAttempt(db: SQLiteDatabase, a: Attempt, run: String): Boolean = db.insertWithOnConflict("attempt", null, ContentValues().apply {
        put("at", a.at); put("day", a.day); put("unit", a.unit); put("question", a.question); put("subject", a.subject)
        put("chapter", a.chapter); put("mode", a.mode); put("correct", a.correct); put("hinted", a.hinted); put("delayed", a.delayed)
        put("run", run)
    }, SQLiteDatabase.CONFLICT_IGNORE) != -1L

    fun attempts(sinceDay: String): List<Attempt> = readableDatabase.rawQuery(
        "SELECT at, day, unit, question, subject, chapter, mode, correct, hinted, delayed FROM attempt WHERE day>=? ORDER BY at", arrayOf(sinceDay))
        .use { c -> buildList { while (c.moveToNext()) add(Attempt(c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
            c.getString(4), c.getString(5), c.getString(6), c.getInt(7) == 1, c.getInt(8) == 1, c.getInt(9) == 1)) } }

    fun seenQuestions(unit: String): Map<String, Long> = readableDatabase.rawQuery(
        "SELECT question, max(at) FROM attempt WHERE unit=? GROUP BY question", arrayOf(unit))
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) } }

    // ---------- runs (resumable sessions) ----------
    data class Run(val id: String, val mode: String, val ref: String, val origin: String, val data: JSONObject, val done: Boolean)

    fun saveRun(db: SQLiteDatabase = writableDatabase, r: Run) {
        db.insertWithOnConflict("run", null, ContentValues().apply {
            put("id", r.id); put("mode", r.mode); put("ref", r.ref); put("origin", r.origin); put("data", r.data.toString())
            put("done", r.done); put("updated", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun openRun(): Run? = readableDatabase.rawQuery(
        "SELECT id, mode, ref, origin, data, done FROM run WHERE done=0 ORDER BY updated DESC LIMIT 1", null).use {
        if (it.moveToFirst()) Run(it.getString(0), it.getString(1), it.getString(2), it.getString(3), JSONObject(it.getString(4)), false) else null
    }
    fun run(id: String): Run? = readableDatabase.rawQuery("SELECT id, mode, ref, origin, data, done FROM run WHERE id=?", arrayOf(id)).use {
        if (it.moveToFirst()) Run(it.getString(0), it.getString(1), it.getString(2), it.getString(3), JSONObject(it.getString(4)), it.getInt(5) == 1) else null
    }
    fun closeOpenRuns(except: String? = null) {
        writableDatabase.execSQL("UPDATE run SET done=1 WHERE done=0 AND id!=?", arrayOf(except ?: ""))
    }

    // ---------- daily activity ----------
    data class Day(val day: String, val seq: Long, val pathMs: Long, val ownMs: Long, val lessons: Int, val practice: Int,
                   val correct: Int, val topics: JSONObject) {
        val totalMs get() = pathMs + ownMs
        val goal get() = totalMs >= GOAL_MS
    }

    fun day(key: String = todayKey()): Day = readableDatabase.rawQuery(
        "SELECT day, seq, path_ms, own_ms, lessons, practice, correct, topics FROM daily WHERE day=?", arrayOf(key)).use {
        if (it.moveToFirst()) Day(it.getString(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getInt(4), it.getInt(5),
            it.getInt(6), JSONObject(it.getString(7))) else Day(key, 0, 0, 0, 0, 0, 0, JSONObject())
    }
    fun days(sinceKey: String): List<Day> = readableDatabase.rawQuery(
        "SELECT day, seq, path_ms, own_ms, lessons, practice, correct, topics FROM daily WHERE day>=? ORDER BY day", arrayOf(sinceKey))
        .use { c -> buildList { while (c.moveToNext()) add(Day(c.getString(0), c.getLong(1), c.getLong(2), c.getLong(3), c.getInt(4),
            c.getInt(5), c.getInt(6), JSONObject(c.getString(7)))) } }
    fun goalDays(): List<String> = readableDatabase.rawQuery("SELECT day FROM daily WHERE path_ms+own_ms>=? ORDER BY day", arrayOf(GOAL_MS.toString()))
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    fun saveDay(db: SQLiteDatabase, d: Day) {
        db.insertWithOnConflict("daily", null, ContentValues().apply {
            put("day", d.day); put("seq", d.seq); put("path_ms", d.pathMs); put("own_ms", d.ownMs); put("lessons", d.lessons)
            put("practice", d.practice); put("correct", d.correct); put("topics", d.topics.toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Read-modify-write of today's row inside one transaction. The sequence grows with every change. */
    fun updateDay(db: SQLiteDatabase, key: String = todayKey(), change: (Day) -> Day) {
        val current = db.rawQuery("SELECT day, seq, path_ms, own_ms, lessons, practice, correct, topics FROM daily WHERE day=?", arrayOf(key)).use {
            if (it.moveToFirst()) Day(it.getString(0), it.getLong(1), it.getLong(2), it.getLong(3), it.getInt(4), it.getInt(5),
                it.getInt(6), JSONObject(it.getString(7))) else Day(key, 0, 0, 0, 0, 0, 0, JSONObject())
        }
        val next = change(current)
        saveDay(db, next.copy(seq = maxOf(current.seq + 1, System.currentTimeMillis())))
    }

    // ---------- mocks, reports, messages, badges ----------
    fun saveMock(id: String, exam: String, taken: Long, data: JSONObject) {
        writableDatabase.insertWithOnConflict("mock", null, ContentValues().apply {
            put("id", id); put("exam", exam); put("taken", taken); put("data", data.toString()); put("synced", 0)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun mocks(): List<Triple<String, Long, JSONObject>> = readableDatabase.rawQuery("SELECT exam, taken, data FROM mock ORDER BY taken DESC", null)
        .use { c -> buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getLong(1), JSONObject(c.getString(2)))) } }
    fun unsyncedMocks(): List<Pair<String, JSONObject>> = readableDatabase.rawQuery("SELECT id, exam, taken, data FROM mock WHERE synced=0", null)
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to JSONObject(c.getString(3)).put("id", c.getString(0))
            .put("exam", c.getString(1)).put("taken", c.getLong(2) / 1000)) } }
    fun markMocksSynced(ids: List<String>) = ids.forEach { writableDatabase.execSQL("UPDATE mock SET synced=1 WHERE id=?", arrayOf(it)) }

    fun saveReport(id: String, data: JSONObject) {
        writableDatabase.insertWithOnConflict("report", null, ContentValues().apply { put("id", id); put("data", data.toString()) },
            SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun unsyncedReports(): List<JSONObject> = readableDatabase.rawQuery("SELECT data FROM report WHERE synced=0", null)
        .use { c -> buildList { while (c.moveToNext()) add(JSONObject(c.getString(0))) } }
    fun markReportsSynced(ids: List<String>) = ids.forEach { writableDatabase.execSQL("UPDATE report SET synced=1 WHERE id=?", arrayOf(it)) }

    data class Message(val id: String, val text: String, val link: String, val created: Long, val seen: Boolean)
    /** Returns true when the message is new to this phone. */
    fun addMessage(id: String, text: String, link: String, created: Long): Boolean = writableDatabase.insertWithOnConflict("message", null,
        ContentValues().apply { put("id", id); put("text", text); put("link", link); put("created", created) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    fun messages(): List<Message> = readableDatabase.rawQuery("SELECT id, text, link, created, seen FROM message ORDER BY created DESC LIMIT 30", null)
        .use { c -> buildList { while (c.moveToNext()) add(Message(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4) == 1)) } }
    fun markSeen(id: String) = writableDatabase.execSQL("UPDATE message SET seen=1 WHERE id=?", arrayOf(id))
    fun markAllSeen() = writableDatabase.execSQL("UPDATE message SET seen=1 WHERE seen=0")
    fun unreadMessages(): Int = readableDatabase.rawQuery("SELECT count(*) FROM message WHERE seen=0", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    fun unackedMessages(): List<String> = readableDatabase.rawQuery("SELECT id FROM message WHERE acked=0", null)
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    fun markAcked(ids: List<String>) = ids.forEach { writableDatabase.execSQL("UPDATE message SET acked=1 WHERE id=?", arrayOf(it)) }

    fun badges(): Map<String, String> = readableDatabase.rawQuery("SELECT id, day FROM badge", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }
    fun award(id: String, day: String = todayKey()): Boolean = writableDatabase.insertWithOnConflict("badge", null,
        ContentValues().apply { put("id", id); put("day", day) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L

    /** Sign-out on a shared phone: remove the learner's history but keep installed content. */
    fun wipeLearner() = tx {
        listOf("unit_state", "attempt", "run", "daily", "mock", "report", "message", "badge", "session_log", "lesson_progress").forEach { delete(it, null, null) }
        delete("meta", "k IN ('profile','token','sync','push','pushToken','focus','lastActive','videoAsks','scoreLast','scoreLastDay','scoreBase','photoVersion','newContent','knownContent','signedInAt') OR k LIKE 'stars:%'", null)
    }

    companion object { const val GOAL_MS = 30 * 60 * 1000L }
}
