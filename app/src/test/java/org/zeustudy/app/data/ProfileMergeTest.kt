package org.zeustudy.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test

class ProfileMergeTest {
    private val server = Profile("s1", "Asha Rao", listOf("ssc-cgl", "rrb-ntpc"), "ssc-cgl", hindi = true, focus = "maths", consent = true,
        firstName = "Asha", lastName = "Rao", phone = "98765 43210", email = "asha@example.com", city = "Pune",
        dob = "2004-03-05", batch = "Morning A", photo = "v2")
    private val local = Profile("s1", "Old name", listOf("upsc"), "upsc", hindi = false, focus = "reasoning", consent = true,
        firstName = "Old", phone = "000", city = "Elsewhere", photo = "v1")

    @Test fun bodyCarriesOnlyLanguageFocusAndConsent() {
        val body = Sync.profileBody(local)
        assertEquals(setOf("lang", "focus", "consent"), body.keys().asSequence().toSet())
        assertEquals("en", body.getString("lang"))
    }

    @Test fun teacherOwnsNameAndExamsEvenWithUnsentLocalEdits() {
        for (dirty in listOf(false, true)) {
            val m = Sync.mergeProfile(local, server, dirty)
            assertEquals("Asha Rao", m.name)
            assertEquals(listOf("ssc-cgl", "rrb-ntpc"), m.exams)
            assertEquals("ssc-cgl", m.primary)
            // Phone keeps its own language and focus.
            assertFalse(m.hindi)
            assertEquals("reasoning", m.focus)
        }
    }

    @Test fun teacherRemovingExamsEmptiesThem() {
        val m = Sync.mergeProfile(local, server.copy(exams = emptyList(), primary = null), dirty = false)
        assertTrue(m.exams.isEmpty())
        assertFalse(m.complete)
    }

    @Test fun unsentConsentSurvivesOnlyWhileDirty() {
        val noConsent = server.copy(consent = false)
        assertTrue(Sync.mergeProfile(local, noConsent, dirty = true).consent)
        assertFalse(Sync.mergeProfile(local, noConsent, dirty = false).consent)
    }

    @Test fun differentStudentTakesServerProfile() {
        assertEquals(server, Sync.mergeProfile(local.copy(id = "other"), server, dirty = true))
        assertEquals(server, Sync.mergeProfile(null, server, dirty = false))
    }

    @Test fun adminOwnsContactDetailsAndPhoto() {
        for (dirty in listOf(false, true)) {
            val m = Sync.mergeProfile(local, server, dirty)
            assertEquals("Asha", m.firstName); assertEquals("Rao", m.lastName)
            assertEquals("98765 43210", m.phone); assertEquals("asha@example.com", m.email)
            assertEquals("Pune", m.city); assertEquals("2004-03-05", m.dob); assertEquals("Morning A", m.batch)
            assertEquals("v2", m.photo)
        }
        // Admin removing the photo or a field removes it on the phone too.
        val m = Sync.mergeProfile(local, server.copy(photo = null, city = ""), dirty = true)
        assertNull(m.photo); assertEquals("", m.city)
    }

    @Test fun parsesNewServerFields() {
        val o = JSONObject().put("id", "s1").put("name", "Asha Rao").put("exams", org.json.JSONArray(listOf("ssc-cgl")))
            .put("firstName", "Asha").put("lastName", "Rao").put("phone", "98765 43210").put("email", "a@b.in")
            .put("city", "Pune").put("dob", "2004-03-05").put("batch", "B1").put("photo", "abc123")
        val p = Profile.parse(o)
        assertEquals("Asha", p.firstName); assertEquals("Rao", p.lastName); assertEquals("98765 43210", p.phone)
        assertEquals("a@b.in", p.email); assertEquals("Pune", p.city); assertEquals("2004-03-05", p.dob)
        assertEquals("B1", p.batch); assertEquals("abc123", p.photo); assertEquals("Asha Rao", p.fullName)
    }

    @Test fun oldStoredProfileStillParses() {
        // Saved by app 1.0.1: none of the new keys.
        val old = JSONObject("""{"id":"s1","name":"Asha","exams":["ssc-cgl"],"primary":"ssc-cgl","lang":"hi","consent":true}""")
        val p = Profile.parse(old)
        assertEquals("", p.firstName); assertEquals("", p.phone); assertEquals("", p.dob); assertNull(p.photo)
        assertEquals("Asha", p.fullName)
        assertTrue(p.complete)
    }

    @Test fun nullAndBlankServerValuesReadAsEmpty() {
        val o = JSONObject().put("id", "s1").put("name", "Asha").put("photo", JSONObject.NULL).put("email", JSONObject.NULL)
            .put("city", "  ").put("primary", JSONObject.NULL)
        val p = Profile.parse(o)
        assertNull(p.photo); assertEquals("", p.email); assertEquals("", p.city); assertNull(p.primary)
        assertTrue(p.exams.isEmpty())
        val blankPhoto = Profile.parse(JSONObject().put("id", "s1").put("photo", ""))
        assertNull(blankPhoto.photo)
    }

    @Test fun toJsonRoundTrips() {
        assertEquals(server, Profile.parse(server.toJson()))
        val noPhoto = server.copy(photo = null, dob = "")
        assertEquals(noPhoto, Profile.parse(noPhoto.toJson()))
    }
}
