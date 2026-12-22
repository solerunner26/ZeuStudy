package org.zeustudy.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackTest {
    @Test fun videoIdFromEveryLinkShape() {
        val id = "32w60JcJuUw"
        listOf("https://www.youtube.com/watch?v=$id", "youtube.com/watch?v=$id&t=4s", "https://youtu.be/$id?si=abc",
            "https://m.youtube.com/shorts/$id", "https://www.youtube.com/live/$id", "https://www.youtube-nocookie.com/embed/$id", id,
            "  https://youtu.be/$id  ", "https://youtu. be/$id", "youtube. com/watch?v= $id").forEach { assertEquals(it, id, VideoLink.id(it)) }
    }

    @Test fun lookalikeHostsAndJunkRejected() {
        listOf("https://youtube.com.evil.io/watch?v=32w60JcJuUw", "https://evil.com/watch?v=32w60JcJuUw", "ftp://youtu.be/32w60JcJuUw",
            "https://youtu.be/short", "", "hello world", "https://www.youtube.com/watch?v=").forEach { assertNull(it, VideoLink.id(it)) }
    }

    @Test fun scoreIsZeroForANewStudentAndGrowsWithDailyStudy() {
        val fresh = StudyScore.Input(0, 0, 0, 0, 0, 100, 0, 0)
        assertEquals(0, StudyScore.of(fresh).total)
        val studiedToday = fresh.copy(todayMinutes = 30, goalDays14 = 1)
        assertTrue(StudyScore.of(studiedToday).total > 0)
        val twoWeeks = studiedToday.copy(goalDays14 = 14)
        assertTrue(StudyScore.of(twoWeeks).total > StudyScore.of(studiedToday).total)
    }

    @Test fun scoreStaysInRangeAndMaxesAtOneThousand() {
        val max = StudyScore.of(StudyScore.Input(14, 300, 100, 100, 100, 100, 500, 500))
        assertEquals(1000, max.total)
        val over = StudyScore.of(StudyScore.Input(99, 9999, 999, 999, 999, 1, 10, 99))
        assertTrue(over.total in 0..1000)
    }

    @Test fun fewAnswersDoNotGiveFullAccuracy() {
        val lucky = StudyScore.of(StudyScore.Input(0, 0, 0, 0, 0, 100, 2, 2))
        val steady = StudyScore.of(StudyScore.Input(0, 0, 0, 0, 0, 100, 40, 40))
        assertTrue(lucky.accuracy < steady.accuracy)
        assertEquals(StudyScore.ACCURACY, steady.accuracy)
    }

    @Test fun starsAndClearance() {
        assertEquals(0, Clearance.stars(0.59)); assertEquals(1, Clearance.stars(0.6))
        assertEquals(2, Clearance.stars(0.75)); assertEquals(3, Clearance.stars(0.9)); assertEquals(3, Clearance.stars(1.0))
        assertTrue(Clearance.cleared(0.6)); assertTrue(!Clearance.cleared(0.5))
    }

    @Test fun conceptMockScoreWithAndWithoutNegativeMarking() {
        assertEquals(8.0, Clearance.marks(correct = 8, wrong = 2, minus = 0.0), 1e-9)
        assertEquals(7.5, Clearance.marks(correct = 8, wrong = 2, minus = 0.25), 1e-9)
        assertEquals(7.33, Clearance.marks(correct = 8, wrong = 2, minus = 1.0 / 3), 1e-9)
    }

    private val units = listOf(
        ConceptMatch.Candidate("u-pct-basic", "Percentage basics", "प्रतिशत की मूल बातें", "Percentage", "प्रतिशत"),
        ConceptMatch.Candidate("u-pct-succ", "Successive percentage change", "क्रमागत प्रतिशत परिवर्तन", "Percentage", "प्रतिशत"),
        ConceptMatch.Candidate("u-pl", "Profit and loss basics", "लाभ और हानि", "Profit and Loss", "लाभ और हानि"),
        ConceptMatch.Candidate("u-tw", "Time and work", "समय और कार्य", "Time and Work", "समय और कार्य"),
    )

    @Test fun matchesVideoTitleToConcepts() {
        val r = ConceptMatch.rank("Successive Percentage Change Tricks | SSC CGL Maths by Rakesh Sir", units)
        assertEquals("u-pct-succ", r.first().id)
        assertTrue(r.any { it.id == "u-pct-basic" })
        assertTrue(r.none { it.id == "u-tw" })
    }

    @Test fun matchesHindiTitles() {
        assertEquals("u-pl", ConceptMatch.rank("लाभ और हानि के आसान ट्रिक्स 🔥", units).first().id)
    }

    @Test fun noMatchForUnrelatedVideo() {
        assertTrue(ConceptMatch.rank("My village vlog | cooking at home", units).isEmpty())
        assertTrue(ConceptMatch.rank("Maths tricks SSC class by sir", units).isEmpty())
    }
}
