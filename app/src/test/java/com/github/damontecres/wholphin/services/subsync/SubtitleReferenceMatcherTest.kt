package com.github.damontecres.wholphin.services.subsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SubtitleReferenceMatcherTest {
    private val duration = 24 * 60_000L

    private fun dialogue(seed: Int): List<CueTime> {
        val random = Random(seed)
        val out = ArrayList<CueTime>()
        var t = 20_000L
        while (t < duration - 10_000) {
            val length = random.nextLong(1_000, 4_000)
            out += CueTime(t, t + length)
            t += length + if (random.nextInt(6) == 0) random.nextLong(5_000, 25_000) else random.nextLong(200, 3_000)
        }
        return out
    }

    private val inside = dialogue(1)

    /** Another translation: some lines missing, the others up to 0.15 s off */
    private fun translation(change: (Long) -> Long): List<Pair<CueTime, CueTime>> {
        val random = Random(7)
        return inside.filter { random.nextInt(5) > 0 }.map {
            val jitter = random.nextLong(-150, 150)
            it to CueTime(change(it.startMs) + jitter, change(it.endMs) + jitter)
        }
    }

    private fun worstError(change: (Long) -> Long): Long {
        val lines = translation(change)
        val timing = SubtitleReferenceMatcher.match(lines.map { it.second }, inside)
        assertNotNull(timing)
        val moved = timing!!.move(lines.map { it.second })
        return lines.indices.maxOf { abs(moved[it].startMs - lines[it].first.startMs) }
    }

    @Test
    fun `constant shift`() {
        assertTrue(worstError { it + 43_000 } <= 250)
    }

    @Test
    fun `one second less after the middle`() {
        val cut = duration / 2
        assertTrue(worstError { if (it < cut) it - 300 else it - 1_300 } <= 250)
    }

    @Test
    fun `made for another frame rate`() {
        assertTrue(worstError { (it * 23.976 / 25).toLong() + 5_000 } <= 300)
    }

    @Test
    fun `another episode is refused`() {
        for (seed in 2..12) assertNull(SubtitleReferenceMatcher.match(dialogue(seed), inside))
    }

    @Test
    fun `signs repeated at one moment count once`() {
        val lines = translation { it + 900 }.map { it.second }
        val signs = List(2_000) { CueTime(300_000, 302_000) }
        val timing = SubtitleReferenceMatcher.match((lines + signs).sortedBy { it.startMs }, inside)
        assertEquals(-900.0, timing!!.offsetAt(600_000).toDouble(), 100.0)
    }

    @Test
    fun `a drift from the sound is added to a plain shift`() {
        val both =
            SubtitleReferenceMatcher.combine(
                SubtitleTiming(listOf(TimingPoint(0, 1_000))),
                SubtitleTiming(listOf(TimingPoint(0, -300), TimingPoint(600_000, 100))),
            )
        assertEquals(700, both.offsetAt(0))
        assertEquals(1_100, both.offsetAt(600_000))
    }

    @Test
    fun `without sound the subtitles inside the video decide`() {
        val lines = translation { if (it < duration / 2) it else it - 1_000 }.map { it.second }
        val timing = SubtitleReferenceMatcher.match(lines, inside)!!
        val result = SubtitleReferenceMatcher.solve(lines, timing, emptyList(), SyncResult.NoMatch)
        assertEquals(SyncResult.Found(timing), result)
    }
}
