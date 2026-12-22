package org.zeustudy.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Bilingual text pair. The UI picks one side; English-testing items keep their English sentence in both. */
data class Bi(val en: String, val hi: String) {
    fun pick(hindi: Boolean) = if (hindi && hi.isNotBlank()) hi else en
}

data class MockRule(val questions: Int, val minutes: Int, val plus: Double, val minus: Double)
data class Exam(val id: String, val name: Bi, val detail: Bi, val mock: MockRule, val subjects: List<String>, val order: Int)
data class Subject(val id: String, val name: Bi, val glyph: String, val tone: String, val order: Int)
data class Chapter(val id: String, val subject: String, val name: Bi, val exams: List<String>, val order: Int)

data class Catalog(val version: Int, val exams: List<Exam>, val subjects: List<Subject>, val chapters: List<Chapter>) {
    private val chapterById = chapters.associateBy { it.id }
    private val subjectById = subjects.associateBy { it.id }
    fun chapter(id: String) = chapterById[id]
    fun subject(id: String) = subjectById[id]
    fun exam(id: String) = exams.firstOrNull { it.id == id }

    /** Chapters that belong to at least one of the learner's exams, in syllabus order. */
    fun chaptersFor(exams: Collection<String>) = chapters.filter { c -> c.exams.any { it in exams } }.sortedBy { it.order }
    fun subjectsFor(exams: Collection<String>): List<Subject> {
        val ids = chaptersFor(exams).map { it.subject }.toSet()
        return subjects.filter { it.id in ids }.sortedBy { it.order }
    }

    companion object {
        fun parse(o: JSONObject): Catalog {
            fun bi(x: JSONObject, en: String = "en", hi: String = "hi") = Bi(x.optString(en), x.optString(hi))
            val exams = o.getJSONArray("exams").objects().map { e ->
                val m = e.getJSONObject("mock")
                Exam(e.getString("id"), bi(e), bi(e, "detail_en", "detail_hi"),
                    MockRule(m.getInt("questions"), m.getInt("minutes"), m.getDouble("plus"), m.getDouble("minus")),
                    e.optJSONArray("subjects").strings(), e.optInt("order"))
            }
            val subjects = o.getJSONArray("subjects").objects().map {
                Subject(it.getString("id"), bi(it), it.optString("glyph", "•"), it.optString("tone", "blue"), it.optInt("order"))
            }
            val chapters = o.getJSONArray("chapters").objects().map {
                Chapter(it.getString("id"), it.getString("subject"), bi(it), it.optJSONArray("exams").strings(), it.optInt("order"))
            }
            return Catalog(o.optInt("version"), exams.sortedBy { it.order }, subjects, chapters)
        }
    }
}

data class Side(val title: String, val idea: String, val example: List<String>)
data class QSide(val stem: String, val options: List<String>, val why: String, val alternate: String, val hint: String)
data class Visual(val type: String, val values: List<Double>, val labels: Bi2)
data class Bi2(val en: List<String>, val hi: List<String>) { fun pick(hindi: Boolean) = if (hindi) hi else en }

/** [level] is 1 easy, 2 medium, 3 hard; 0 when the content does not say. */
data class Question(val id: String, val answer: Int, val en: QSide, val hi: QSide, val visual: Visual?, val level: Int = 0) {
    fun side(hindi: Boolean) = if (hindi) hi else en
}

/** An example (or an exception) with the reason it works, shown on the concept screens. */
data class Note(val text: String, val note: String)
data class ConceptSide(val why: String, val examples: List<Note>, val exceptions: List<Note>)
data class Part(val text: String, val tag: String)
data class PicColumn(val title: String, val items: List<String>)
/** One language of a concept picture. Only the fields of its type are filled; the rest stay empty. */
data class PicSide(val caption: String, val parts: List<Part> = emptyList(), val steps: List<String> = emptyList(),
                   val left: PicColumn? = null, val right: PicColumn? = null)
/** A diagram the student taps through: "parts" (labelled pieces), "flow" (steps with arrows) or "compare" (two columns). */
data class Picture(val type: String, val en: PicSide, val hi: PicSide) {
    fun pick(hindi: Boolean) = if (hindi) hi else en

    companion object {
        val TYPES = setOf("parts", "flow", "compare")

        /** Null for an unknown type or a broken picture; the concept still shows without it. */
        fun parse(o: JSONObject?): Picture? = runCatching {
            if (o == null) return null
            val type = o.getString("type")
            if (type !in TYPES) return null
            fun col(x: JSONObject) = PicColumn(x.getString("title"), x.getJSONArray("items").strings().filter { it.isNotBlank() })
            fun side(x: JSONObject): PicSide? {
                val caption = x.str("caption")
                return when (type) {
                    "parts" -> x.getJSONArray("parts").objects().map { Part(it.getString("text"), it.str("tag")) }
                        .filter { it.text.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { PicSide(caption, parts = it) }
                    "flow" -> x.getJSONArray("steps").strings().filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { PicSide(caption, steps = it) }
                    else -> {
                        val l = col(x.getJSONObject("left")); val r = col(x.getJSONObject("right"))
                        if (l.items.isEmpty() || r.items.isEmpty()) null else PicSide(caption, left = l, right = r)
                    }
                }
            }
            val en = side(o.getJSONObject("en")) ?: return null
            val hi = side(o.getJSONObject("hi")) ?: return null
            Picture(type, en, hi)
        }.getOrNull()
    }
}

/** The "teach it first" part of a lesson (format v2): why it matters, examples, exceptions and an optional picture. */
data class Concept(val en: ConceptSide, val hi: ConceptSide, val picture: Picture?) {
    fun side(hindi: Boolean) = if (hindi) hi else en
    val hasExceptions get() = en.exceptions.isNotEmpty() || hi.exceptions.isNotEmpty()

    companion object {
        /** Null when missing or malformed (no "why" or no examples in either language): the lesson falls back to "One idea". */
        fun parse(o: JSONObject?): Concept? = runCatching {
            if (o == null) return null
            fun notes(a: JSONArray?) = a.objects().mapNotNull { n ->
                runCatching { Note(n.getString("text"), n.str("note")) }.getOrNull()?.takeIf { it.text.isNotBlank() }
            }
            fun side(x: JSONObject): ConceptSide? {
                val why = x.str("why")
                val examples = notes(x.optJSONArray("examples"))
                if (why.isEmpty() || examples.isEmpty()) return null
                return ConceptSide(why, examples, runCatching { notes(x.optJSONArray("exceptions")) }.getOrDefault(emptyList()))
            }
            val en = side(o.getJSONObject("en")) ?: return null
            val hi = side(o.getJSONObject("hi")) ?: return null
            Concept(en, hi, Picture.parse(o.optJSONObject("picture")))
        }.getOrNull()
    }
}

data class WorkedSide(val problem: String, val steps: List<String>, val answer: String) {
    /** Taps needed to reveal everything after the problem: each step, then the answer (when there is one). */
    val reveals get() = steps.size + if (answer.isNotEmpty()) 1 else 0
}

object Worked {
    /** Each item that parses is kept; a broken one is skipped. */
    fun parse(a: JSONArray?): List<Both<WorkedSide>> = a.objectsOrSkip().mapNotNull { w ->
        runCatching {
            fun side(x: JSONObject) = WorkedSide(x.getString("problem").trim(), x.optJSONArray("steps").strings().filter { it.isNotBlank() },
                x.str("answer"))
            Both(side(w.getJSONObject("en")), side(w.getJSONObject("hi")))
        }.getOrNull()?.takeIf { it.en.problem.isNotEmpty() && it.hi.problem.isNotEmpty() }
    }

    /** Old content has only "example" lines: the first line is the problem, the last the answer, the rest the steps. */
    fun fromExample(lines: List<String>): WorkedSide? {
        val l = lines.filter { it.isNotBlank() }
        if (l.isEmpty()) return null
        return WorkedSide(l.first(), if (l.size > 2) l.subList(1, l.size - 1) else emptyList(), if (l.size > 1) l.last() else "")
    }
}

/** The idea text split into paragraphs on blank lines, so the concept builds up one card at a time. */
fun paragraphs(text: String): List<String> = text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }

data class Video(val id: String, val title: String, val channel: String, val seconds: Int)
/** A pair of the same item in English and Hindi, e.g. a trick, flashcard or game item. */
data class Both<T>(val en: T, val hi: T) { fun pick(hindi: Boolean) = if (hindi) hi else en }
data class Trick(val name: String, val steps: String, val why: String, val fails: String)
data class Card(val front: String, val back: String)
data class Pair2(val left: String, val right: String)
data class Truth(val statement: String, val why: String)

/** One "place it on the board" activity. The board is data: a map (bounds + outline) or a scale (bounds + ticks). */
data class Board(val flat: Boolean, val bounds: List<Double>, val outline: List<Pair<Double, Double>>, val ticks: List<Double>, val note: Bi)
data class Target(val id: String, val x: Double, val y: Double, val label: Bi, val clue: Bi)
data class Activity(val board: Board, val title: Bi, val targets: List<Target>) {
    companion object {
        /** Null for a kind this app version does not know, or a broken one: the rest of the lesson still works. */
        fun parse(o: JSONObject?): Activity? = runCatching {
            if (o == null || o.optString("type") != "place" || o.optInt("v") != 1) return null
            fun nums(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getDouble(it) }
            fun bi(x: JSONObject) = Bi(x.getString("en"), x.getString("hi"))
            val b = o.getJSONObject("board")
            val flat = when (b.getString("kind")) { "map" -> false; "scale" -> true; else -> return null }
            val bounds = nums(b.getJSONArray("bounds"))
            val line = b.optJSONArray("outline")
            val outline = if (line == null) emptyList() else List(line.length()) { line.getJSONArray(it).let { p -> p.getDouble(0) to p.getDouble(1) } }
            val targets = o.getJSONArray("targets").objects().map { t ->
                val en = t.getJSONObject("en"); val hi = t.getJSONObject("hi")
                Target(t.getString("id"), t.getDouble("x"), t.optDouble("y", 0.0), Bi(en.getString("label"), hi.getString("label")), Bi(en.getString("clue"), hi.getString("clue")))
            }
            val ok = targets.size >= 3 && if (flat) bounds.size == 2 && bounds[0] < bounds[1]
                else bounds.size == 4 && bounds[0] < bounds[2] && bounds[1] < bounds[3] && outline.size >= 3
            if (ok) Activity(Board(flat, bounds, outline, nums(b.optJSONArray("ticks")), bi(b)), bi(o), targets) else null
        }.getOrNull()
    }
}
/** Which day of which shared pack this lesson is. */
data class PackDay(val pack: String, val n: Int, val of: Int, val minutes: Int, val title: Bi) {
    companion object {
        fun parse(o: JSONObject?): PackDay? = runCatching {
            o?.let { PackDay(it.getString("pack"), it.getInt("n"), it.getInt("of"), it.getInt("minutes"), Bi(it.getString("en"), it.getString("hi"))) }
        }.getOrNull()
    }
}

data class LessonUnit(
    val id: String, val version: Int, val subject: String, val chapter: String, val order: Int,
    val en: Side, val hi: Side, val questions: List<Question>, val sourceLabel: String,
    val video: Map<String, Video> = emptyMap(),
    val tricks: List<Both<Trick>> = emptyList(),
    val summary: Both<List<String>>? = null,
    val cards: List<Both<Card>> = emptyList(),
    val pairs: List<Both<Pair2>> = emptyList(),
    val truths: List<Pair<Boolean, Both<Truth>>> = emptyList(),
    val activity: Activity? = null,
    val day: PackDay? = null,
    /** Lesson format v2: when present the lesson teaches the concept first, then [worked] examples, then "Your turn". */
    val concept: Concept? = null,
    val worked: List<Both<WorkedSide>> = emptyList(),
) {
    fun side(hindi: Boolean) = if (hindi) hi else en
    val title get() = Bi(en.title, hi.title)
    /** Hindi video first for Hindi readers, English otherwise; either language is better than none. */
    fun videoFor(hindi: Boolean): Video? = (if (hindi) video["hi"] ?: video["en"] else video["en"] ?: video["hi"])

    companion object {
        private fun <T> both(o: JSONObject, make: (JSONObject) -> T) = Both(make(o.getJSONObject("en")), make(o.getJSONObject("hi")))

        fun parse(o: JSONObject): LessonUnit = parseCore(o).copy(
            video = o.optJSONObject("video")?.let { v -> v.keys().asSequence().associateWith { k ->
                v.getJSONObject(k).let { Video(it.getString("id"), it.optString("title"), it.optString("channel"), it.optInt("seconds")) } } }.orEmpty(),
            tricks = o.optJSONArray("tricks").objects().map { both(it) { s -> Trick(s.getString("name"), s.getString("steps"), s.getString("why"), s.getString("fails")) } },
            summary = o.optJSONObject("summary")?.let { Both(it.getJSONArray("en").strings(), it.getJSONArray("hi").strings()) },
            cards = o.optJSONArray("cards").objects().map { both(it) { s -> Card(s.getString("front"), s.getString("back")) } },
            pairs = o.optJSONArray("pairs").objects().map { both(it) { s -> Pair2(s.getString("left"), s.getString("right")) } },
            truths = o.optJSONArray("truths").objects().map { it.getBoolean("answer") to both(it) { s -> Truth(s.getString("statement"), s.getString("why")) } },
            activity = Activity.parse(o.optJSONObject("activity")),
            day = PackDay.parse(o.optJSONObject("day")),
        ).let { u ->
            val concept = Concept.parse(o.optJSONObject("concept")) ?: return@let u
            val worked = runCatching { Worked.parse(o.optJSONArray("worked")) }.getOrDefault(emptyList()).ifEmpty {
                val en = Worked.fromExample(u.en.example); val hi = Worked.fromExample(u.hi.example)
                if (en != null && hi != null) listOf(Both(en, hi)) else emptyList()
            }
            u.copy(concept = concept, worked = worked)
        }

        private fun parseCore(o: JSONObject): LessonUnit {
            fun side(x: JSONObject) = Side(x.getString("title"), x.getString("idea"), x.getJSONArray("example").strings())
            fun qside(x: JSONObject) = QSide(x.getString("stem"), x.getJSONArray("options").strings(), x.getString("why"),
                x.optString("alternate"), x.optString("hint"))
            val qs = o.getJSONArray("questions").objects().map { q ->
                val v = q.optJSONObject("visual")?.let {
                    val values = it.getJSONArray("values")
                    Visual(it.optString("type", "bar"), List(values.length()) { i -> values.getDouble(i) },
                        Bi2(it.getJSONArray("en").strings(), it.getJSONArray("hi").strings()))
                }
                Question(q.getString("id"), q.getInt("answer"), qside(q.getJSONObject("en")), qside(q.getJSONObject("hi")), v,
                    q.optInt("level", 0).takeIf { it in 1..3 } ?: 0)
            }
            return LessonUnit(o.getString("id"), o.optInt("version", 1), o.getString("subject"), o.getString("chapter"),
                o.optInt("order"), side(o.getJSONObject("en")), side(o.getJSONObject("hi")), qs,
                o.optJSONObject("source")?.optString("label").orEmpty())
        }
    }
}

/**
 * The student's profile. Admin owns everything except language, focus and consent (see Sync.mergeProfile).
 * The contact fields are "" when Admin has not set them; [photo] is a version string, null when there is no photo.
 */
data class Profile(
    val id: String, val name: String, val exams: List<String>, val primary: String?, val hindi: Boolean,
    val focus: String?, val consent: Boolean,
    val firstName: String = "", val lastName: String = "", val phone: String = "", val email: String = "",
    val city: String = "", val dob: String = "", val batch: String = "", val photo: String? = null,
) {
    val complete get() = consent && exams.isNotEmpty()

    /** First + last name when Admin set them, otherwise the display name. */
    val fullName get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { name }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("exams", JSONArray(exams))
        .put("primary", primary).put("lang", if (hindi) "hi" else "en").put("focus", focus).put("consent", consent)
        .put("firstName", firstName).put("lastName", lastName).put("phone", phone).put("email", email)
        .put("city", city).put("dob", dob).put("batch", batch).put("photo", photo)

    companion object {
        /** A missing key, JSON null or a blank value all read as "" (Android's optString would turn null into "null"). */
        private fun JSONObject.text(k: String): String = if (isNull(k)) "" else optString(k).trim()

        fun parse(o: JSONObject) = Profile(o.getString("id"), o.text("name"), o.optJSONArray("exams").strings(),
            o.text("primary").ifBlank { null }, o.optString("lang", "hi") == "hi",
            o.text("focus").ifBlank { null }, o.optBoolean("consent"),
            firstName = o.text("firstName"), lastName = o.text("lastName"), phone = o.text("phone"), email = o.text("email"),
            city = o.text("city"), dob = o.text("dob"), batch = o.text("batch"), photo = o.text("photo").ifBlank { null })
    }
}

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
/** Trimmed text; "" for a missing key or JSON null (Android's optString would give "null"). */
private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k).trim()

/** Like [objects], but an entry that is not an object is skipped instead of throwing. */
fun JSONArray?.objectsOrSkip(): List<JSONObject> = if (this == null) emptyList() else List(length()) { optJSONObject(it) }.filterNotNull()
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }
