package org.zeustudy.app.domain

import java.net.URI
import kotlin.math.min
import kotlin.math.roundToInt

/** YouTube links a student pastes: watch, youtu.be, shorts, live, embed or a bare id. Look-alike hosts are refused. */
object VideoLink {
    private val ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be",
        "youtube-nocookie.com", "www.youtube-nocookie.com")

    fun id(raw: String): String? {
        // Links never contain spaces; keyboards add them after "youtu." when a student types the link.
        val s = raw.filterNot { it.isWhitespace() }
        if (ID.matches(s)) return s
        val uri = runCatching { URI(if ("://" in s) s else "https://$s") }.getOrNull() ?: return null
        if (uri.scheme !in setOf("http", "https")) return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in HOSTS) return null
        val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val cand = when {
            host == "youtu.be" -> parts.firstOrNull()
            parts.size > 1 && parts[0] in setOf("shorts", "live", "embed", "v") -> parts[1]
            else -> uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("v=") }?.substring(2)
        }
        return cand?.takeIf { ID.matches(it) }
    }
}

/**
 * The home-screen Study Score, 0-1000. Every part can only be earned by studying, and daily study moves it most:
 * consistency (goal days in the last 14) 300, today's effort 150, concepts learned/mastered/cleared 300,
 * accuracy without hints 250 (needs 20+ answers in 14 days to count fully, so luck does not inflate it).
 */
object StudyScore {
    const val CONSISTENCY = 300
    const val EFFORT = 150
    const val MASTERY = 300
    const val ACCURACY = 250

    data class Input(val goalDays14: Int, val todayMinutes: Int, val learned: Int, val mastered: Int, val cleared: Int,
                     val totalConcepts: Int, val answers14: Int, val unaided14: Int)

    data class Score(val consistency: Int, val effort: Int, val mastery: Int, val accuracy: Int) {
        val total get() = consistency + effort + mastery + accuracy
        val level get() = when { total >= 800 -> 4; total >= 600 -> 3; total >= 400 -> 2; total >= 200 -> 1; else -> 0 }
    }

    fun of(i: Input): Score {
        val consistency = CONSISTENCY * min(i.goalDays14, 14) / 14.0
        val effort = EFFORT * min(i.todayMinutes, 30) / 30.0
        val concepts = maxOf(10, i.totalConcepts)
        val mastery = MASTERY * min(1.0, (i.learned + i.mastered + i.cleared).toDouble() / (3.0 * concepts))
        val accuracy = if (i.answers14 <= 0) 0.0 else
            ACCURACY * min(1.0, i.unaided14.toDouble() / i.answers14) * min(1.0, i.answers14 / 20.0)
        return Score(consistency.roundToInt(), effort.roundToInt(), mastery.roundToInt(), accuracy.roundToInt())
    }
}

/** Concept mock results: stars and "cleared". Marks are rounded to 2 places like the exam mock. */
object Clearance {
    const val PASS = 0.6
    fun stars(fraction: Double) = when { fraction >= 0.9 -> 3; fraction >= 0.75 -> 2; fraction >= PASS -> 1; else -> 0 }
    fun cleared(fraction: Double) = fraction >= PASS
    fun marks(correct: Int, wrong: Int, minus: Double): Double = Math.round((correct - wrong * minus) * 100) / 100.0
}

/** Offline match from a video title to the concepts on this phone. Generic exam words never count as a match. */
object ConceptMatch {
    data class Candidate(val id: String, val titleEn: String, val titleHi: String, val chapterEn: String, val chapterHi: String)
    data class Hit(val id: String, val score: Int)

    private val WORD = Regex("[a-z]{3,}|[\\u0900-\\u097F]{2,}")
    private val STOP = setOf(
        "and", "the", "for", "with", "class", "classes", "tricks", "trick", "short", "shortcut", "shortcuts", "concept", "concepts",
        "basic", "basics", "question", "questions", "maths", "math", "mathematics", "hindi", "english", "ssc", "cgl", "chsl", "bank",
        "banking", "railway", "rrb", "ntpc", "upsc", "exam", "exams", "sir", "mam", "video", "part", "best", "easy", "all", "full",
        "complete", "live", "new", "top", "solve", "solution", "solutions", "formula", "formulas", "method", "lecture", "free",
        "और", "के", "की", "का", "में", "से", "को", "है", "हैं", "एक", "आसान", "ट्रिक", "ट्रिक्स", "सवाल", "प्रश्न", "क्लास")

    fun words(s: String): Set<String> = WORD.findAll(s.lowercase()).map { it.value }.filter { it !in STOP }
        .map { if (it.length > 4 && it.endsWith("s") && it.first() in 'a'..'z') it.dropLast(1) else it }.toSet()

    /** Best first. A shared concept-title word weighs three times a shared chapter word. */
    fun rank(videoTitle: String, units: List<Candidate>, limit: Int = 3): List<Hit> {
        val v = words(videoTitle)
        if (v.isEmpty()) return emptyList()
        return units.mapNotNull { u ->
            val title = (words(u.titleEn) + words(u.titleHi)) intersect v
            val chapter = (words(u.chapterEn) + words(u.chapterHi)) intersect v
            val s = title.size * 3 + chapter.size
            if (title.isEmpty() && chapter.isEmpty()) null else Hit(u.id, s)
        }.sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.id }).take(limit)
    }
}
