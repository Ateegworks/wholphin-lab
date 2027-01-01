package com.github.damontecres.wholphin.services.subsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTimingTest {
    private val minute = 60_000L

    @Test
    fun `whole video moves every line`() {
        val timing = SubtitleTiming().shiftAll(2 * minute, 1_000).shiftAll(50 * minute, 250)
        assertEquals(1_250, timing.offsetAt(0))
        assertEquals(1_250, timing.offsetAt(100 * minute))
        assertEquals(10_000 - 1_250, timing.subtitleTime(10_000))
    }

    @Test
    fun `fix the start, then the end`() {
        // Early at the start: show 2 s later. Late near the end: show 3 s earlier there.
        val timing = SubtitleTiming().shiftAll(5 * minute, 2_000).shiftHere(95 * minute, -5_000)
        assertEquals(2_000, timing.offsetAt(5 * minute))
        assertEquals(-3_000, timing.offsetAt(95 * minute))
        assertEquals(-500, timing.offsetAt(50 * minute))
    }

    @Test
    fun `presses at one spot add up instead of making new points`() {
        var timing = SubtitleTiming().shiftAll(5 * minute, 2_000)
        repeat(4) { timing = timing.shiftHere(90 * minute + it * 5_000, -250) }
        assertEquals(2, timing.points.size)
        assertEquals(1_000.0, timing.offsetAt(90 * minute).toDouble(), 10.0)
        assertEquals(2_000, timing.offsetAt(5 * minute))
    }

    @Test
    fun `first change on one part keeps the start`() {
        val timing = SubtitleTiming().shiftHere(60 * minute, 1_200)
        assertEquals(0, timing.offsetAt(0))
        assertEquals(600, timing.offsetAt(30 * minute))
        assertEquals(1_200, timing.offsetAt(60 * minute))
    }

    @Test
    fun `one part near the start is a plain shift`() {
        val timing = SubtitleTiming().shiftHere(minute, 500)
        assertEquals(500, timing.offsetAt(0))
        assertEquals(500, timing.offsetAt(90 * minute))
    }

    @Test
    fun `untouched timing does nothing`() {
        assertTrue(SubtitleTiming().isZero)
        assertEquals(1234, SubtitleTiming().subtitleTime(1234))
    }

    @Test
    fun `only automatic timing from an older version is done again`() {
        val points = listOf(TimingPoint(0, 500))
        assertTrue(SubtitleTiming(points, automatic = true).outdated)
        assertTrue(!SubtitleTiming(points, automatic = true, version = SubtitleTiming.VERSION).outdated)
        assertTrue(!SubtitleTiming(points).outdated)
    }

    @Test
    fun `a cut moves the lines after it at once`() {
        val timing =
            SubtitleTiming(listOf(TimingPoint(0, 300), TimingPoint(600_000, 300), TimingPoint(600_001, 1_200), TimingPoint(1_200_000, 1_200)))
        assertEquals(300, timing.offsetAt(599_000))
        assertEquals(1_200, timing.offsetAt(601_000))
        assertEquals(listOf(CueTime(590_300, 591_300), CueTime(606_200, 607_200)), timing.move(listOf(CueTime(590_000, 591_000), CueTime(605_000, 606_000))))
    }
}
