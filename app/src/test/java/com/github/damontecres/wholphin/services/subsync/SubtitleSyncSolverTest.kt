package com.github.damontecres.wholphin.services.subsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class SubtitleSyncSolverTest {
    private val duration = 100 * 60_000L

    /** Lines of 1 to 4 seconds with irregular pauses, as spoken in the video */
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

    /** Steady background noise, with syllables on top of it while someone speaks */
    private fun sound(
        spoken: List<CueTime>,
        startMs: Long,
    ): ShortArray {
        val random = Random(startMs)
        val rate = SpeechDetector.SAMPLE_RATE
        val pcm = ShortArray(100 * rate) { (random.nextInt(-600, 600)).toShort() }
        for (cue in spoken) {
            for (i in ((cue.startMs - startMs) * rate / 1000)..((cue.endMs - startMs) * rate / 1000)) {
                if (i !in pcm.indices) continue
                val t = i.toDouble() / rate
                val syllable = sin(2 * PI * 4 * t).coerceAtLeast(0.0)
                pcm[i.toInt()] = (pcm[i.toInt()] + 6000 * syllable * sin(2 * PI * 700 * t)).toInt().toShort()
            }
        }
        return pcm
    }

    private val spoken = dialogue(1)
    private val samples by lazy {
        SubtitleSyncSolver.plan(duration).map { SpeechDetector.analyse(it, sound(spoken, it)) }
    }

    /** Corrects [file] and returns the largest remaining error in ms against what is spoken */
    private fun worstError(file: List<CueTime>): Long {
        val result = SubtitleSyncSolver.solve(file, samples)
        assertTrue("$result", result is SyncResult.Found)
        val timing = (result as SyncResult.Found).timing
        // At the moment a line is spoken, the corrected clock must point at that line in the file
        return spoken.indices.maxOf { abs(timing.subtitleTime(spoken[it].startMs) - file[it].startMs) }
    }

    private fun distort(change: (Long) -> Long) = spoken.map { CueTime(change(it.startMs), change(it.endMs)) }

    @Test
    fun `early at the start and late at the end`() {
        assertTrue(worstError(distort { it - 2_000 + it * 6 / 6_000 }) < 250)
    }

    @Test
    fun `constant shift`() {
        assertTrue(worstError(distort { it + 43_000 }) < 250)
    }

    @Test
    fun `made for another frame rate`() {
        assertTrue(worstError(distort { (it * 23.976 / 25).toLong() + 5_000 }) < 250)
    }

    @Test
    fun `scene missing in the middle`() {
        val timing =
            (SubtitleSyncSolver.solve(distort { if (it < duration / 2) it else it - 3_000 }, samples) as SyncResult.Found).timing
        assertEquals(0.0, timing.offsetAt(duration / 4).toDouble(), 250.0)
        assertEquals(3_000.0, timing.offsetAt(duration * 3 / 4).toDouble(), 250.0)
    }

    @Test
    fun `right subtitles are left alone`() {
        assertEquals(SyncResult.AlreadyInSync, SubtitleSyncSolver.solve(spoken, samples))
    }

    @Test
    fun `subtitles of another video are refused`() {
        for (seed in 2..6) assertEquals(SyncResult.NoMatch, SubtitleSyncSolver.solve(dialogue(seed), samples))
    }

    @Test
    fun `samples cover the video`() {
        assertEquals(listOf(0L), SubtitleSyncSolver.plan(60_000))
        val plan = SubtitleSyncSolver.plan(duration)
        assertEquals(24, plan.size)
        assertEquals(0L, plan.first())
        assertTrue(plan.last() + 100_000 <= duration)
        SubtitleSyncSolver.plan(23 * 60_000).zipWithNext { a, b -> assertTrue(b - a >= 100_000) }
    }
}
