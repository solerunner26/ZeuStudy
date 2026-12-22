package org.zeustudy.app.domain

import org.json.JSONObject
import org.zeustudy.app.data.Catalog
import org.zeustudy.app.data.Exam
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Profile
import org.zeustudy.app.data.Question
import org.zeustudy.app.data.Store
import org.zeustudy.app.data.Subject
import org.zeustudy.app.data.epochDay
import org.zeustudy.app.data.todayKey
import java.time.LocalDate

/** Review gaps in days after each successful delayed recall. Stage 1 = learned, stage 3 = mastered. */
val INTERVALS = intArrayOf(1, 3, 7, 14, 30)
const val LEARNED_STAGE = 1
const val MASTERED_STAGE = 3

data class Feedback(
    val correct: Boolean, val hinted: Boolean, val delayed: Boolean, val improved: Boolean, val priorErrors: Int,
    val nextInDays: Int, val newlyLearned: Boolean, val duplicate: Boolean,
)

enum class Origin { PATH, OWN }

/**
 * Pure learning rules over the store. One instance per content/profile snapshot; cheap to rebuild.
 * The learner chooses what to study; the path is a recommendation, never a lock.
 */
class Learning(val store: Store, val catalog: Catalog, units: List<LessonUnit>, val profile: Profile) {

    val chapters = catalog.chaptersFor(profile.exams)
    private val chapterIds = chapters.map { it.id }.toSet()
    private val chapterOrder = chapters.associate { it.id to it.order }
    val units: List<LessonUnit> = units.filter { it.chapter in chapterIds }
        .sortedWith(compareBy({ chapterOrder[it.chapter] ?: 0 }, { it.order }, { it.id }))
    val byId = this.units.associateBy { it.id }
    val subjects: List<Subject> = catalog.subjectsFor(profile.exams)

    fun states() = store.states()
    fun path(subject: String) = units.filter { it.subject == subject }
    fun chaptersOf(subject: String) = chapters.filter { it.subject == subject }

    fun focusSubject(): String? {
        val withContent = subjects.filter { s -> units.any { it.subject == s.id } }
        return profile.focus?.takeIf { f -> withContent.any { it.id == f } } ?: withContent.firstOrNull()?.id
    }

    fun nextInPath(subject: String, states: Map<String, Store.UnitState> = states()): LessonUnit? =
        path(subject).firstOrNull { states[it.id]?.finished == null }

    fun due(states: Map<String, Store.UnitState> = states()): List<LessonUnit> {
        val today = epochDay()
        return units.filter { u -> states[u.id]?.let { it.finished != null && (it.dueDay ?: Long.MAX_VALUE) <= today } == true }
            .sortedBy { states[it.id]?.dueDay }
    }

    fun upcoming(states: Map<String, Store.UnitState> = states(), count: Int = 2): List<LessonUnit> {
        val focus = focusSubject() ?: return emptyList()
        return path(focus).filter { states[it.id]?.finished == null }.drop(1).take(count)
    }

    /** A fresh variant: never the one shown last time, and for recall never the one last missed. */
    fun pickQuestion(unit: LessonUnit, recall: Boolean, exclude: Set<String> = emptySet()): Question {
        val s = store.states()[unit.id]
        val seen = store.seenQuestions(unit.id)
        val candidates = unit.questions.filter { it.id !in exclude }.ifEmpty { unit.questions }
        val fresh = candidates.filter { it.id != s?.lastQ && (!recall || it.id != s?.missQ) }.ifEmpty { candidates }
        return fresh.minWith(compareBy({ seen[it.id] ?: 0L }, { it.id }))
    }

    fun openUnit(unit: LessonUnit) = store.tx {
        val s = store.states()[unit.id]
        store.saveState(this, (s ?: blank(unit.id)).copy(opened = s?.opened ?: System.currentTimeMillis()))
        store.updateDay(this) { d -> d.copy(topics = bumpTopic(d.topics, unit.chapter, "opened", 1)) }
    }

    fun finishLesson(unit: LessonUnit) = store.tx {
        val s = store.states()[unit.id] ?: blank(unit.id)
        if (s.finished != null) return@tx
        store.saveState(this, s.copy(finished = System.currentTimeMillis(), dueDay = s.dueDay ?: (epochDay() + 1)))
        store.updateDay(this) { d -> d.copy(lessons = d.lessons + 1, topics = bumpTopic(d.topics, unit.chapter, "finished", 1)) }
    }

    /** One transaction: the attempt, the review schedule and today's totals move together, once per run+question. */
    fun answer(runId: String, mode: String, unit: LessonUnit, q: Question, picked: Int, hinted: Boolean): Feedback = store.tx {
        val today = epochDay()
        val s = store.states()[unit.id] ?: blank(unit.id)
        val correct = picked == q.answer
        val delayed = s.finished != null && (s.dueDay ?: Long.MAX_VALUE) <= today && q.id != s.lastQ && mode != "lesson"
        val unaided = correct && !hinted
        val inserted = store.insertAttempt(this, Store.Attempt(System.currentTimeMillis(), todayKey(), unit.id, q.id, unit.subject,
            unit.chapter, mode, correct, hinted, delayed), runId)
        if (!inserted) {
            return@tx Feedback(correct, hinted, delayed, false, s.errors, ((s.dueDay ?: today) - today).toInt(), false, true)
        }
        val stage: Int
        val due: Long
        when {
            unaided && delayed -> { stage = (s.stage + 1).coerceAtMost(INTERVALS.size - 1); due = today + INTERVALS[stage] }
            unaided -> { stage = s.stage; due = maxOf(s.dueDay ?: (today + 1), today + 1) }
            else -> { stage = (s.stage - 1).coerceAtLeast(0); due = today + 1 }
        }
        val improved = unaided && s.errors > 0 && (delayed || q.id != s.missQ)
        val newlyLearned = unaided && delayed && stage >= LEARNED_STAGE && s.learnedDay == null
        store.saveState(this, s.copy(
            opened = s.opened ?: System.currentTimeMillis(),
            stage = stage, dueDay = if (s.finished != null || mode != "lesson") due else s.dueDay,
            errors = if (unaided) 0 else s.errors + 1, lastQ = q.id, missQ = if (unaided) s.missQ else q.id,
            learnedDay = s.learnedDay ?: if (newlyLearned) today else null,
            masteredDay = s.masteredDay ?: if (unaided && delayed && stage >= MASTERED_STAGE) today else null,
        ))
        store.updateDay(this) { d ->
            var t = bumpTopic(d.topics, unit.chapter, "attempted", 1)
            if (correct) t = bumpTopic(t, unit.chapter, "correct", 1)
            d.copy(practice = d.practice + 1, correct = d.correct + if (correct) 1 else 0, topics = t)
        }
        Feedback(correct, hinted, delayed, improved, s.errors, (due - today).toInt(), newlyLearned, false)
    }

    // ---------- mini mock ----------
    data class MockItem(val unit: LessonUnit, val question: Question)

    fun mockPool(exam: Exam): List<LessonUnit> {
        val ids = catalog.chaptersFor(listOf(exam.id)).map { it.id }.toSet()
        return units.filter { it.chapter in ids }
    }

    fun canMock(exam: Exam) = mockPool(exam).sumOf { it.questions.size } >= minOf(10, exam.mock.questions)

    /** Mixes subjects in turn, preferring questions not seen recently, one question per lesson before repeating. */
    fun buildMock(exam: Exam, seed: Long = System.nanoTime()): List<MockItem> {
        val rnd = java.util.Random(seed)
        val seenAt = store.attempts(LocalDate.now().minusDays(60).toString()).associate { it.question to it.at }
        val bySubject = mockPool(exam).groupBy { it.subject }.mapValues { (_, us) ->
            us.shuffled(rnd).flatMap { u -> u.questions.sortedBy { seenAt[it.id] ?: 0L }.map { MockItem(u, it) } }
                .sortedBy { seenAt[it.question.id] ?: 0L }.toMutableList()
        }.toMutableMap()
        val queues = exam.subjects.mapNotNull { bySubject[it] }.filter { it.isNotEmpty() }
        val out = mutableListOf<MockItem>()
        val usedUnits = mutableSetOf<String>()
        while (out.size < exam.mock.questions && queues.any { it.isNotEmpty() }) {
            for (q in queues) {
                if (out.size >= exam.mock.questions || q.isEmpty()) continue
                val i = q.indexOfFirst { it.unit.id !in usedUnits }.takeIf { it >= 0 } ?: 0
                val item = q.removeAt(i)
                usedUnits += item.unit.id
                out += item
            }
        }
        return out
    }

    // ---------- concept packs ----------
    data class ConceptResult(val stars: Int, val improved: Boolean, val cleared: Boolean, val newBadges: List<String>)

    /** A concept mock finished. [fraction] is marks over maximum (negative marking included), clamped at 0. */
    fun recordConceptMock(unit: LessonUnit, fraction: Double): ConceptResult {
        val stars = Clearance.stars(fraction)
        val improved = store.saveStars(unit.id, stars)
        return ConceptResult(stars, improved, Clearance.cleared(fraction), checkBadges())
    }

    fun clearedCount() = store.stars().count { it.value >= 1 }

    // ---------- study score ----------
    data class ScoreView(val score: StudyScore.Score, val change: Int)

    /** Today's score and its change since the end of the last day the app was opened. */
    fun studyScore(): ScoreView {
        val today = todayKey()
        val since = LocalDate.parse(today).minusDays(13).toString()
        val goalDays = store.goalDays().count { it >= since }
        val answers = store.attempts(since)
        val states = store.states().values
        val s = StudyScore.of(StudyScore.Input(goalDays, (store.day().totalMs / 60_000).toInt(),
            states.count { it.learnedDay != null }, states.count { it.masteredDay != null }, clearedCount(), units.size,
            answers.size, answers.count { it.correct && !it.hinted }))
        if (store.meta("scoreLastDay") != today) {
            store.setMeta("scoreBase", store.meta("scoreLast") ?: "0")
            store.setMeta("scoreLastDay", today)
        }
        store.setMeta("scoreLast", s.total.toString())
        return ScoreView(s, s.total - (store.meta("scoreBase")?.toIntOrNull() ?: 0))
    }

    // ---------- progress ----------
    data class Streak(val current: Int, val best: Int, val goalDays: Int)

    fun streak(): Streak {
        val days = store.goalDays().map(LocalDate::parse).toSortedSet()
        var cur = 0
        var d = LocalDate.parse(todayKey()).let { if (it in days) it else it.minusDays(1) }
        while (d in days) { cur++; d = d.minusDays(1) }
        var best = 0; var run = 0; var prev: LocalDate? = null
        for (day in days) { run = if (prev != null && prev.plusDays(1) == day) run + 1 else 1; best = maxOf(best, run); prev = day }
        return Streak(cur, best, days.size)
    }

    /** Award newly earned milestones. Earned badges and best streak are never taken away. */
    fun checkBadges(): List<String> {
        val st = streak()
        val states = store.states().values
        val learned = states.count { it.learnedDay != null }
        val mocks = store.mocks()
        val today = store.day()
        val earned = buildList {
            if (st.goalDays >= 1) add("goal_1")
            for (n in intArrayOf(10, 20, 30, 50, 100)) if (st.goalDays >= n) add("goal_$n")
            for (n in intArrayOf(3, 7, 14, 30)) if (st.best >= n) add("streak_$n")
            if (learned >= 1) add("learned_1")
            for (n in intArrayOf(10, 25, 50)) if (learned >= n) add("learned_$n")
            if (mocks.isNotEmpty()) add("mock_1")
            val cleared = clearedCount()
            for (n in intArrayOf(1, 5, 10, 25)) if (cleared >= n) add("cleared_$n")
            if (store.stars().values.any { it >= 3 }) add("three_stars")
            if (today.totalMs >= 45 * 60_000 && today.practice >= 20) add("extra_mile")
            val byExam = mocks.groupBy { it.first }
            if (byExam.values.any { list -> list.size >= 2 && list[0].third.optDouble("score") > list[1].third.optDouble("score") }) add("mock_up")
        }
        return earned.filter { store.award(it) }
    }

    companion object {
        fun blank(unit: String) = Store.UnitState(unit, null, null, 0, null, 0, null, null, null, null)

        fun bumpTopic(topics: JSONObject, chapter: String, key: String, by: Long): JSONObject {
            val t = JSONObject(topics.toString())
            val c = t.optJSONObject(chapter) ?: JSONObject()
            c.put(key, c.optLong(key) + by)
            t.put(chapter, c)
            return t
        }

        fun score(rule: org.zeustudy.app.data.MockRule, correct: Int, wrong: Int): Double =
            Math.round((correct * rule.plus - wrong * rule.minus) * 100) / 100.0
    }
}
