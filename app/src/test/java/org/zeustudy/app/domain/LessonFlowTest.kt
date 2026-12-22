package org.zeustudy.app.domain

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.QSide
import org.zeustudy.app.data.Question
import org.zeustudy.app.data.Worked
import org.zeustudy.app.data.paragraphs
import org.zeustudy.app.ui.stagesFor

class LessonFlowTest {
    private fun fixture(name: String) = LessonUnit.parse(JSONObject(
        javaClass.classLoader!!.getResource("units/$name")!!.readText()))

    private fun q(id: String, level: Int) = QSide("s", listOf("a", "b"), "w", "", "").let { Question(id, 0, it, it, null, level) }

    @Test fun conceptUnitParsesEveryNewField() {
        val u = fixture("concept-unit.json")
        val c = u.concept!!
        assertEquals(3, c.en.examples.size); assertEquals(3, c.hi.examples.size)
        assertEquals("The main noun is 'key' (singular), so 'is'.", c.en.examples[0].note)
        assertEquals(1, c.hi.exceptions.size)
        assertTrue(c.hasExceptions)
        val p = c.picture!!
        assertEquals("parts", p.type); assertEquals("verb", p.en.parts[2].tag); assertEquals("क्रिया", p.hi.parts[2].tag)
        // Two broken worked items (empty problem, not an object) are skipped; four remain.
        assertEquals(4, u.worked.size)
        assertEquals(listOf("Find the main noun: list", "List is singular"), u.worked[0].en.steps)
        assertEquals(3, u.worked[0].en.reveals)
        assertEquals("bark", u.worked[2].hi.answer)
        assertEquals(listOf(1, 3, 2, 2, 0, 1, 3), u.questions.map { it.level })
    }

    @Test fun malformedConceptIsTreatedAsAbsent() {
        val u = fixture("concept-malformed.json")
        assertNull(u.concept)
        assertTrue(u.worked.isEmpty())
        assertEquals(listOf("idea", "worked", "solve", "end"), stagesFor(u))
        assertTrue(LessonFlow.conceptScreens(u).isEmpty())
    }

    @Test fun brokenPictureOrExceptionsKeepTheConcept() {
        val o = JSONObject(javaClass.classLoader!!.getResource("units/concept-unit.json")!!.readText())
        val concept = o.getJSONObject("concept")
        concept.put("picture", JSONObject().put("type", "flow").put("en", JSONObject().put("steps", JSONArray())).put("hi", JSONObject()))
        concept.getJSONObject("en").put("exceptions", "oops"); concept.getJSONObject("hi").remove("exceptions")
        val u = LessonUnit.parse(o)
        assertNotNull(u.concept); assertNull(u.concept!!.picture); assertFalse(u.concept.hasExceptions)
        assertEquals(listOf("why", "understand", "examples", "check"), LessonFlow.conceptScreens(u))
    }

    @Test fun conceptWithoutWorkedFallsBackToTheOldExample() {
        val o = JSONObject(javaClass.classLoader!!.getResource("units/concept-unit.json")!!.readText())
        o.remove("worked")
        val u = LessonUnit.parse(o)
        assertEquals(1, u.worked.size)
        assertEquals("The key to the lockers ___ missing.", u.worked[0].en.problem)
        assertEquals(listOf("Main noun: key"), u.worked[0].en.steps)
        assertEquals("is", u.worked[0].en.answer)
        o.getJSONObject("en").put("example", JSONArray()); o.getJSONObject("hi").put("example", JSONArray())
        val none = LessonUnit.parse(o)
        assertTrue(none.worked.isEmpty())
        assertEquals(listOf("concept", "solve", "quiz", "end"), stagesFor(none))
    }

    @Test fun fromExampleShapes() {
        assertNull(Worked.fromExample(listOf("", " ")))
        assertEquals("", Worked.fromExample(listOf("Only"))!!.answer)
        Worked.fromExample(listOf("P", "A"))!!.let { assertEquals("A", it.answer); assertTrue(it.steps.isEmpty()); assertEquals(1, it.reveals) }
    }

    @Test fun stagesForConceptUnit() {
        val u = fixture("concept-unit.json")
        assertEquals(listOf("concept", "worked", "solve", "quiz", "end"), stagesFor(u))
        assertEquals(listOf("why", "understand", "picture", "examples", "careful", "check"), LessonFlow.conceptScreens(u))
    }

    @Test fun oldRunsResume() {
        val v2 = listOf("concept", "worked", "solve", "end")
        val v1 = listOf("video", "idea", "worked", "solve", "end")
        assertEquals("concept", LessonFlow.resolveStage("idea", v2))
        assertEquals("idea", LessonFlow.resolveStage("concept", v1))
        assertEquals("solve", LessonFlow.resolveStage("solve", v2))
        assertEquals("concept", LessonFlow.resolveStage("tricks", v2))
        assertEquals("video", LessonFlow.resolveStage(null, v1))
    }

    @Test fun paragraphSplit() {
        assertEquals(listOf("A", "B", "C"), paragraphs("A\n\nB\n \n\n  C  \n\n"))
        assertEquals(listOf("One line\nstill one"), paragraphs("One line\nstill one"))
        assertTrue(paragraphs("  ").isEmpty())
        assertEquals(3, paragraphs(fixture("concept-unit.json").en.idea).size)
    }

    @Test fun solveCountIsThreeToFive() {
        assertEquals(0, LessonFlow.solveCount(0)); assertEquals(2, LessonFlow.solveCount(2)); assertEquals(3, LessonFlow.solveCount(3))
        assertEquals(3, LessonFlow.solveCount(5)); assertEquals(4, LessonFlow.solveCount(6)); assertEquals(5, LessonFlow.solveCount(12))
    }

    @Test fun ladderGoesEasyToHard() {
        val qs = listOf(q("h1", 3), q("m1", 2), q("e1", 1), q("m2", 2), q("h2", 3), q("e2", 1), q("m3", 2))
        val five = LessonFlow.ladder(qs, 5)!!
        assertEquals(5, five.size)
        assertEquals(1, five.first().level); assertEquals(3, five.last().level)
        assertEquals(five.map { it.level }.sorted(), five.map { it.level })
        assertEquals(listOf("e1", "m1", "m2", "m3", "h1"), five.map { it.id })
        val three = LessonFlow.ladder(qs, 3)!!
        assertEquals(listOf(1, 2, 3), three.map { it.level })
    }

    @Test fun ladderPrefersLeastRecentlySeenAndHonoursExclude() {
        val qs = listOf(q("e1", 1), q("e2", 1), q("m1", 2), q("h1", 3))
        val seen = mapOf("e1" to 50L)
        assertEquals("e2", LessonFlow.ladder(qs, 3, seen = { seen[it.id] ?: 0L })!!.first().id)
        assertEquals(listOf("e2", "m1", "h1"), LessonFlow.ladder(qs, 5, exclude = setOf("e1"))!!.map { it.id })
    }

    @Test fun ladderWithoutLevelsFallsBack() {
        assertNull(LessonFlow.ladder(listOf(q("a", 0), q("b", 0)), 3))
        // Only hard questions: still returns them, never crashes.
        assertEquals(2, LessonFlow.ladder(listOf(q("a", 3), q("b", 3)), 5)!!.size)
        assertTrue(LessonFlow.ladder(listOf(q("a", 1)), 0)!!.isEmpty())
    }

    @Test fun fixtureLadderUsesUnknownLevelAsMedium() {
        val u = fixture("concept-unit.json")
        val picked = LessonFlow.ladder(u.questions, LessonFlow.solveCount(u.questions.size))!!
        assertEquals(5, picked.size)
        assertEquals("q1", picked.first().id); assertEquals(3, picked.last().level)
    }
}
