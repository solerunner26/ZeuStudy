package org.zeustudy.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.zeustudy.app.data.Profile
import org.zeustudy.app.domain.ProfileInfo.PhotoAction

class ProfileInfoTest {
    private val base = Profile("s1", "Asha Rao", listOf("ssc-cgl"), "ssc-cgl", hindi = false, focus = null, consent = true)

    @Test fun initials() {
        assertEquals("AR", ProfileInfo.initials(base))
        assertEquals("AK", ProfileInfo.initials(base.copy(firstName = "anil", lastName = "kumar")))
        assertEquals("A", ProfileInfo.initials(base.copy(name = "Asha")))
        assertEquals("?", ProfileInfo.initials(base.copy(name = "")))
        assertEquals("आ", ProfileInfo.initials(base.copy(name = "आशा")))
    }

    @Test fun dobIsFormattedOrShownAsIs() {
        assertEquals("5 March 2004", ProfileInfo.formatDob("2004-03-05", hindi = false))
        assertNull(ProfileInfo.formatDob("", hindi = false))
        assertNull(ProfileInfo.formatDob("  ", hindi = true))
        assertEquals("March 2004", ProfileInfo.formatDob("March 2004", hindi = false))
        assertTrue(ProfileInfo.formatDob("2004-03-05", hindi = true)!!.contains("2004"))
    }

    @Test fun emptyRowsAreSkipped() {
        assertTrue(ProfileInfo.rows(base, hindi = false).isEmpty())
        val full = base.copy(phone = "98765 43210", email = "a@b.in", city = "Pune", dob = "2004-03-05", batch = "B1")
        assertEquals(listOf("phone", "email", "city", "dob", "batch"), ProfileInfo.rows(full, false).map { it.first })
        assertEquals(listOf("city"), ProfileInfo.rows(base.copy(city = "Pune"), false).map { it.first })
    }

    @Test fun photoActions() {
        assertEquals(PhotoAction.FETCH, ProfileInfo.photoAction(null, "v1", fileExists = false))
        assertEquals(PhotoAction.KEEP, ProfileInfo.photoAction("v1", "v1", fileExists = true))
        assertEquals(PhotoAction.FETCH, ProfileInfo.photoAction("v1", "v1", fileExists = false))   // cache was cleared
        assertEquals(PhotoAction.FETCH, ProfileInfo.photoAction("v1", "v2", fileExists = true))
        assertEquals(PhotoAction.DELETE, ProfileInfo.photoAction("v1", null, fileExists = true))
        assertEquals(PhotoAction.DELETE, ProfileInfo.photoAction(null, "", fileExists = true))
        assertEquals(PhotoAction.KEEP, ProfileInfo.photoAction(null, null, fileExists = false))
    }

    @Test fun photoFileNameIsSafe() {
        val n = ProfileInfo.photoFileName("../../etc/passwd")
        assertFalse(n.contains('/')); assertFalse(n.contains('\\'))
        assertTrue(n.startsWith("profile-photo-") && n.endsWith(".jpg"))
        assertEquals("profile-photo-v2.jpg", ProfileInfo.photoFileName("v2"))
    }
}
