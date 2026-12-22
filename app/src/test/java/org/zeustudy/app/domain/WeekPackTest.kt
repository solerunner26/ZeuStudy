package org.zeustudy.app.domain

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.zeustudy.app.data.LessonUnit
import org.zeustudy.app.data.objects
import org.zeustudy.app.ui.stagesFor
import java.io.File

class WeekPackTest {
    private val dir = listOf(File("../studio/weekpacks"), File("studio/weekpacks")).firstOrNull { it.isDirectory }

    private fun packs(): Map<String, List<LessonUnit>> = dir?.listFiles().orEmpty().map { File(it, "pack.json") }.filter { it.exists() }
        .associate { f -> f.parentFile!!.name to JSONObject(f.readText()).getJSONArray("units").objects().map(LessonUnit::parse) }

    private fun side(t: String) = JSONObject().put("title", t).put("idea", "i").put("example", JSONArray(listOf("a")))
    private fun unit(pack: String, n: Int, of: Int = 7) = LessonUnit.parse(JSONObject().put("id", "$pack-$n").put("subject", "gk").put("chapter", "c")
        .put("en", side("t")).put("hi", side("t")).put("questions", JSONArray())
        .put("day", JSONObject().put("pack", pack).put("n", n).put("of", of).put("minutes", 33).put("en", pack).put("hi", pack)))

    @Test fun savedPacksOpenInTheAppWithEveryStage() {
        val all = packs(); assumeTrue(all.isNotEmpty())
        all.forEach { (id, units) ->
            assertEquals(id, 7, units.size)
            units.forEach { u ->
                assertNotNull(u.id, u.activity); assertNotNull(u.id, u.day)
                assertTrue(u.id, stagesFor(u).containsAll(listOf("idea", "worked", "solve", "play", "place", "quiz", "summary")))
                assertTrue(u.id, u.day!!.minutes in 30..60)
            }
            assertEquals(1, WeekPack.from(units).size)
        }
    }

    /** Tapping exactly on each place must count for that place and for no other. */
    @Test fun everyPlaceInEveryPackCanBeTapped() {
        packs().values.flatten().forEach { u ->
            val a = u.activity!!; val spots = a.targets.map { Place.project(a.board.bounds, it.x, it.y) }
            spots.indices.forEach { i -> spots.indices.forEach { j ->
                assertEquals("${u.id} ${a.targets[i].id}/${a.targets[j].id}", i == j, Place.hit(spots[i], j, spots, a.board.flat)) } }
        }
    }

    @Test fun mapProjectionAndDirections() {
        val b = listOf(68.0, 6.0, 98.0, 38.0)
        assertEquals(Place.Spot(0.0, 0.0), Place.project(b, 68.0, 38.0))
        assertEquals(Place.Spot(1.0, 1.0), Place.project(b, 98.0, 6.0))
        assertEquals(1 to -1, Place.direction(Place.Spot(0.2, 0.8), Place.Spot(0.6, 0.3), false))
        assertEquals(-1 to 0, Place.direction(Place.Spot(0.8, 0.5), Place.Spot(0.3, 0.5), true))
        assertTrue(Place.direction(Place.Spot(0.5, 0.5), Place.Spot(0.52, 0.5), false) != (0 to 0))
    }

    @Test fun farOrCloserToAnotherPlaceIsAMiss() {
        val spots = listOf(Place.Spot(0.2, 0.2), Place.Spot(0.3, 0.2))
        assertTrue(Place.hit(Place.Spot(0.22, 0.2), 0, spots, false))
        assertFalse(Place.hit(Place.Spot(0.28, 0.2), 0, spots, false))
        assertFalse(Place.hit(Place.Spot(0.2, 0.5), 0, spots, false))
    }

    @Test fun unknownOrBrokenActivityNeverBreaksTheLesson() {
        val o = JSONObject().put("id", "x").put("subject", "gk").put("chapter", "c").put("en", side("t")).put("hi", side("t")).put("questions", JSONArray())
        listOf(JSONObject().put("type", "something-new").put("v", 1), JSONObject().put("type", "place").put("v", 1),
            JSONObject().put("type", "place").put("v", 2)).forEach { a -> assertNull(LessonUnit.parse(JSONObject(o.toString()).put("activity", a)).activity) }
    }

    @Test fun nextPackWaitsBehindTheCurrentOne() {
        val one = (1..7).map { unit("wk01", it) }; val two = (1..7).map { unit("wk02", it) }
        val packs = WeekPack.from(two + one)
        assertEquals(listOf("wk01", "wk02"), packs.map { it.id })
        val (current, next) = WeekPack.currentAndNext(packs) { it.startsWith("wk01") && !it.endsWith("7") }
        assertEquals("wk01", current?.id); assertEquals("wk02", next?.id)
        val (later, none) = WeekPack.currentAndNext(packs) { it.startsWith("wk01") }
        assertEquals("wk02", later?.id); assertNull(none)
        assertEquals("a half-received pack is not offered", 1, WeekPack.from(one + two.drop(1)).size)
    }
}
