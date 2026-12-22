package org.zeustudy.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.zeustudy.app.domain.NewContent.Item
import org.zeustudy.app.domain.NewContent.State

class NewContentTest {
    private val items = listOf(
        Item("r1", "reasoning", "series"), Item("r2", "reasoning", "series"), Item("r3", "reasoning", "coding"),
        Item("m1", "maths", "percent"), Item("pkg:p1", "maths", "ratio"),
    )

    @Test fun firstLoadSetsBaselineWithoutFlags() {
        val s = NewContent.reconcile(State(null, emptySet()), setOf("r1", "r2", "m1"), baselineReady = true)
        assertEquals(setOf("r1", "r2", "m1"), s.known)
        assertTrue(s.flags.isEmpty())
    }

    @Test fun afterSignInNothingIsRecordedUntilTheFirstSync() {
        val waiting = NewContent.reconcile(State(null, emptySet()), setOf("r1"), baselineReady = false)
        assertNull(waiting.known); assertTrue(waiting.flags.isEmpty())
        // The first sync brings a whole library: still no flags.
        val first = NewContent.reconcile(waiting, setOf("r1", "r2", "r3", "m1"), baselineReady = true)
        assertTrue(first.flags.isEmpty())
        // The next sync's additions are new.
        val next = NewContent.reconcile(first, setOf("r1", "r2", "r3", "m1", "pkg:p1"), baselineReady = true)
        assertEquals(setOf("pkg:p1"), next.flags)
    }

    @Test fun newIdsAreFlaggedAndKeptUntilOpened() {
        val a = NewContent.reconcile(State(setOf("r1"), emptySet()), setOf("r1", "r2", "r3"), true)
        assertEquals(setOf("r2", "r3"), a.flags)
        // A later sync with nothing new keeps the old flags.
        val b = NewContent.reconcile(a, setOf("r1", "r2", "r3"), true)
        assertEquals(setOf("r2", "r3"), b.flags)
        // Opening r2 clears only r2, and it does not come back.
        val c = NewContent.reconcile(b.copy(flags = NewContent.clear(b.flags, "r2")), setOf("r1", "r2", "r3"), true)
        assertEquals(setOf("r3"), c.flags)
    }

    @Test fun withdrawnContentLosesItsFlag() {
        val s = NewContent.reconcile(State(setOf("r1", "r2"), setOf("r2")), setOf("r1"), true)
        assertTrue(s.flags.isEmpty())
        assertEquals(setOf("r1"), s.known)
    }

    @Test fun subjectAndChapterClearWhenNothingUnderThemIsNew() {
        var flags = setOf("r2", "r3", "pkg:p1")
        assertEquals(setOf("reasoning", "maths"), NewContent.subjectsWithNew(flags, items))
        assertEquals(setOf("series", "coding", "ratio"), NewContent.chaptersWithNew(flags, items))
        flags = NewContent.clear(flags, "r2")
        assertEquals(setOf("coding", "ratio"), NewContent.chaptersWithNew(flags, items))
        assertEquals(setOf("reasoning", "maths"), NewContent.subjectsWithNew(flags, items))
        flags = NewContent.clear(flags, "r3")
        assertEquals(setOf("maths"), NewContent.subjectsWithNew(flags, items))
        flags = NewContent.clear(flags, "pkg:p1")
        assertTrue(NewContent.subjectsWithNew(flags, items).isEmpty())
        assertTrue(NewContent.visible(flags, items).isEmpty())
    }

    @Test fun flagsOutsideTheStudentsExamsAreNotVisible() {
        assertEquals(setOf("r2"), NewContent.visible(setOf("r2", "other-exam-unit"), items))
    }

    @Test fun routesMapToFlagIds() {
        assertEquals("r1", NewContent.idForRoute("lesson/r1/own"))
        assertEquals("r1", NewContent.idForRoute("lesson/r1"))
        assertEquals("pkg:maths/ratio-1", NewContent.idForRoute("pkg/maths/ratio-1"))
        assertNull(NewContent.idForRoute("subject/maths"))
        assertNull(NewContent.idForRoute("lesson/"))
        assertNull(NewContent.idForRoute("today"))
    }

    @Test fun summaryHasOneLinePerSubjectInSyllabusOrder() {
        val lines = NewContent.summarize(before = setOf("r1"), after = setOf("r1", "r2", "r3", "m1", "pkg:p1"), items = items,
            subjectOrder = listOf("maths", "reasoning"))
        assertEquals(listOf("maths" to 2, "reasoning" to 2), lines)
    }

    @Test fun summaryIsEmptyWhenNothingArrived() {
        assertTrue(NewContent.summarize(setOf("r2"), setOf("r2"), items).isEmpty())
        // Opening something during the sync is not "arrived".
        assertTrue(NewContent.summarize(setOf("r2", "r3"), setOf("r3"), items).isEmpty())
    }

    @Test fun summaryIgnoresIdsTheStudentCannotOpen() {
        assertEquals(listOf("reasoning" to 1), NewContent.summarize(emptySet(), setOf("r1", "hidden"), items))
    }

    @Test fun storageRoundTrips() {
        val ids = setOf("r1", "pkg:a/b", "x y")
        assertEquals(ids, NewContent.decode(NewContent.encode(ids)))
        assertNull(NewContent.decode(null))
        assertEquals(emptySet<String>(), NewContent.decode(""))
    }
}
