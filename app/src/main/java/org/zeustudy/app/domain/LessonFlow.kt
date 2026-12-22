package org.zeustudy.app.domain

import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.Question

/** Pure rules for the lesson flow (format v2: concept → worked examples → your turn). No Android here, so it is unit-tested. */
object LessonFlow {
    /**
     * The stage to show for a saved run. A run saved by an older app version may name a stage this lesson no longer has:
     * "idea" (One idea) becomes "concept" when the lesson now teaches the concept, and the other way round.
     */
    fun resolveStage(saved: String?, stages: List<String>): String = when {
        saved != null && saved in stages -> saved
        saved == "idea" && "concept" in stages -> "concept"
        saved == "concept" && "idea" in stages -> "idea"
        else -> stages.first()
    }

    /** The concept screens in order. The picture and "be careful" screens appear only when the lesson has them. */
    fun conceptScreens(u: LessonUnit): List<String> {
        val c = u.concept ?: return emptyList()
        return buildList {
            add("why"); add("understand")
            if (c.picture != null) add("picture")
            add("examples")
            if (c.hasExceptions) add("careful")
            add("check")
        }
    }

    /** How many "Your turn" questions: 3 to 5, leaving a few for the quick quiz when the lesson has enough. */
    fun solveCount(total: Int): Int = if (total <= 0) 0 else (total - 2).coerceIn(3, 5).coerceAtMost(total)

    fun level(q: Question) = if (q.level in 1..3) q.level else 2

    /**
     * "Your turn" questions ordered easy to hard. Starts with a level-1 question and ends with a level-3 one when the lesson
     * has them; the middle is filled with medium ones first. Among equals, [seen] (smaller = less recently seen) decides.
     * Returns null when no question has a level, so the caller keeps its old picking.
     */
    fun ladder(questions: List<Question>, count: Int, exclude: Set<String> = emptySet(), seen: (Question) -> Long = { 0L }): List<Question>? {
        if (questions.none { it.level in 1..3 }) return null
        val pool = questions.filter { it.id !in exclude }.ifEmpty { questions }.sortedWith(compareBy({ seen(it) }, { it.id }))
        val n = count.coerceAtMost(pool.size)
        if (n <= 0) return emptyList()
        val picked = mutableListOf<Question>()
        fun take(l: Int) = pool.firstOrNull { level(it) == l && it !in picked }?.also { picked += it }
        take(1)
        if (picked.size < n) take(3)
        while (picked.size < n) { take(2) ?: take(1) ?: take(3) ?: break }
        return picked.sortedWith(compareBy({ level(it) }, { pool.indexOf(it) }))
    }
}
