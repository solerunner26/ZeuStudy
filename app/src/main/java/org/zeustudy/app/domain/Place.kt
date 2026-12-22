package org.zeustudy.app.domain

import org.zeustudy.app.data.LessonUnit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** Where things sit on an activity board. Positions are fractions of the board: (0,0) top left, (1,1) bottom right. */
object Place {
    const val REACH = 0.12

    data class Spot(val x: Double, val y: Double)

    /** bounds is [minX, minY, maxX, maxY] for a map and [min, max] for a scale. */
    fun project(bounds: List<Double>, x: Double, y: Double): Spot =
        if (bounds.size == 4) Spot((x - bounds[0]) / (bounds[2] - bounds[0]), (bounds[3] - y) / (bounds[3] - bounds[1]))
        else Spot((x - bounds[0]) / (bounds[1] - bounds[0]), 0.5)

    /** Width divided by height, so a map is not squashed. */
    fun aspect(bounds: List<Double>): Float {
        if (bounds.size != 4) return 2.6f
        val mid = Math.toRadians((bounds[1] + bounds[3]) / 2)
        return ((bounds[2] - bounds[0]) * cos(mid) / (bounds[3] - bounds[1])).toFloat().coerceIn(0.5f, 2.5f)
    }

    private fun gap(a: Spot, b: Spot, flat: Boolean) = if (flat) abs(a.x - b.x) else hypot(a.x - b.x, a.y - b.y)

    /** A tap is right when the asked place is the closest one and the tap is reasonably near it. */
    fun hit(tap: Spot, asked: Int, spots: List<Spot>, flat: Boolean): Boolean {
        val d = gap(tap, spots[asked], flat)
        return d <= REACH && spots.indices.all { it == asked || gap(tap, spots[it], flat) > d }
    }

    /** Which way to move: first is -1 west / +1 east, second is -1 north / +1 south, 0 when already level. */
    fun direction(tap: Spot, target: Spot, flat: Boolean): Pair<Int, Int> {
        fun step(d: Double) = if (d > 0.05) 1 else if (d < -0.05) -1 else 0
        val dx = target.x - tap.x; val dy = target.y - tap.y
        val sx = step(dx); val sy = if (flat) 0 else step(dy)
        if (sx != 0 || sy != 0) return sx to sy
        return if (flat || abs(dx) >= abs(dy)) (if (dx >= 0) 1 else -1) to 0 else 0 to (if (dy >= 0) 1 else -1)
    }
}

/** A shared pack of daily lessons. Every day of it is an ordinary lesson, so progress, revision and mocks work as usual. */
data class WeekPack(val id: String, val days: List<LessonUnit>, val of: Int) {
    val title get() = days.first().day!!.title
    val complete get() = days.size == of

    companion object {
        /** Packs in teaching order. A pack shows up only when all its days are on the phone. */
        fun from(units: List<LessonUnit>): List<WeekPack> = units.filter { it.day != null }.groupBy { it.day!!.pack }
            .map { (id, us) -> WeekPack(id, us.sortedBy { it.day!!.n }, us.first().day!!.of) }
            .filter { it.complete && it.days.map { u -> u.day!!.n } == (1..it.of).toList() }
            .sortedBy { it.id }

        /** The pack being studied and the one waiting behind it. */
        fun currentAndNext(packs: List<WeekPack>, finished: (String) -> Boolean): Pair<WeekPack?, WeekPack?> {
            val i = packs.indexOfFirst { p -> p.days.any { !finished(it.id) } }
            return if (i < 0) null to null else packs[i] to packs.getOrNull(i + 1)
        }
    }
}
