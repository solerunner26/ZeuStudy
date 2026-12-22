package org.zeustudy.app.domain

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateTest {
    private val sha = "a".repeat(64)
    private val r = AppRelease(4, "1.2.0", 16_782_959, sha, "Faster sync")

    @Test fun offersOnlyStrictlyNewerVersions() {
        assertEquals(r, AppUpdate.offer(r, currentVersionCode = 3))
        assertNull(AppUpdate.offer(r, currentVersionCode = 4))   // same version
        assertNull(AppUpdate.offer(r, currentVersionCode = 5))   // never a downgrade
        assertNull(AppUpdate.offer(null, 3))
    }

    @Test fun refusesBrokenReleases() {
        assertNull(AppUpdate.offer(r.copy(size = 0), 3))
        assertNull(AppUpdate.offer(r.copy(size = AppUpdate.MAX_SIZE + 1), 3))
        assertNull(AppUpdate.offer(r.copy(sha256 = "xyz"), 3))
        assertNull(AppUpdate.offer(r.copy(sha256 = "a".repeat(63)), 3))
    }

    @Test fun verifiesSizeThenHash() {
        assertEquals(AppUpdate.Check.OK, AppUpdate.verify(r, 16_782_959, sha))
        assertEquals(AppUpdate.Check.OK, AppUpdate.verify(r, 16_782_959, sha.uppercase()))
        assertEquals(AppUpdate.Check.SIZE, AppUpdate.verify(r, 16_782_958, sha))
        assertEquals(AppUpdate.Check.HASH, AppUpdate.verify(r, 16_782_959, "b".repeat(64)))
    }

    @Test fun parsesServerJson() {
        val o = JSONObject().put("versionCode", 4).put("versionName", "1.2.0").put("size", 16782959L)
            .put("sha256", sha.uppercase()).put("notes", "")
        val p = AppRelease.parse(o)!!
        assertEquals(4, p.versionCode); assertEquals("1.2.0", p.versionName); assertEquals(16782959L, p.size)
        assertEquals(sha, p.sha256); assertEquals("", p.notes)
        assertNull(AppRelease.parse(null))
        assertNull(AppRelease.parse(JSONObject().put("versionName", "1.2.0")))   // missing versionCode
        assertEquals("", AppRelease.parse(JSONObject(o.toString()).put("notes", JSONObject.NULL))!!.notes)
        assertEquals(r, AppRelease.parse(r.toJson()))
    }

    @Test fun progressIsClamped() {
        assertEquals(0f, AppUpdate.progress(10, 0), 0f)
        assertEquals(0.5f, AppUpdate.progress(50, 100), 0.0001f)
        assertEquals(1f, AppUpdate.progress(200, 100), 0f)
    }
}
