package com.github.damontecres.wholphin.services.subsync

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToLong

/** At [videoMs] into the video, subtitles must be shown [offsetMs] later (negative = earlier) than their file says. */
@Serializable
data class TimingPoint(
    val videoMs: Long,
    val offsetMs: Long,
)

/**
 * Correction of a subtitle's timing over the whole video.
 *
 * No points = untouched, one = the same shift everywhere, two = a shift that grows or shrinks steadily (drift),
 * more = follows the points and stays constant outside them.
 */
@Serializable
data class SubtitleTiming(
    val points: List<TimingPoint> = emptyList(),
    /** True when the points came from the automatic sync and were not edited since */
    val automatic: Boolean = false,
    /** The [VERSION] of the automatic sync that made or left this, 0 for lab-17 and for timing set by hand */
    val version: Int = 0,
) {
    /** Made by an older automatic sync and never edited, so worth doing again */
    val outdated: Boolean get() = automatic && version < VERSION

    val isZero: Boolean get() = points.all { it.offsetMs == 0L }

    fun offsetAt(videoMs: Long): Long {
        if (points.isEmpty()) return 0
        if (points.size == 1) return points[0].offsetMs
        if (points.size > 2) {
            if (videoMs <= points.first().videoMs) return points.first().offsetMs
            if (videoMs >= points.last().videoMs) return points.last().offsetMs
        }
        val next = points.indexOfFirst { it.videoMs > videoMs }.let { if (it < 0) points.lastIndex else it.coerceAtLeast(1) }
        val a = points[next - 1]
        val b = points[next]
        val slope = ((b.offsetMs - a.offsetMs).toDouble() / (b.videoMs - a.videoMs)).coerceIn(-MAX_SLOPE, MAX_SLOPE)
        return (a.offsetMs + slope * (videoMs - a.videoMs)).roundToLong()
    }

    /** The time inside the subtitle file that belongs on screen at [videoMs] */
    fun subtitleTime(videoMs: Long): Long = videoMs - offsetAt(videoMs)

    /** When lines of the file appear in the video. The shift is set by the video time, so it is looked up twice. */
    internal fun move(lines: List<CueTime>): List<CueTime> =
        lines
            .map {
                val offset = offsetAt(it.startMs + offsetAt(it.startMs))
                CueTime(it.startMs + offset, it.endMs + offset)
            }.sortedBy { it.startMs }

    /** Moves the subtitles by the same amount everywhere */
    fun shiftAll(
        videoMs: Long,
        deltaMs: Long,
    ): SubtitleTiming =
        if (points.size <= 1) {
            // Remember where it was judged by eye: a later drift fix keeps this spot in place
            SubtitleTiming(listOf(TimingPoint(videoMs, offsetAt(videoMs) + deltaMs)))
        } else {
            SubtitleTiming(points.map { it.copy(offsetMs = it.offsetMs + deltaMs) })
        }

    /** Moves the subtitles around [videoMs] only. Parts already set elsewhere stay, and the time between follows gradually. */
    fun shiftHere(
        videoMs: Long,
        deltaMs: Long,
    ): SubtitleTiming {
        val target = TimingPoint(videoMs, offsetAt(videoMs) + deltaMs)
        val kept =
            when {
                points.isEmpty() && videoMs >= MIN_GAP_MS -> listOf(TimingPoint(0, 0))
                points.size == 1 && abs(points[0].videoMs - videoMs) < MIN_GAP_MS && videoMs >= 2 * MIN_GAP_MS ->
                    listOf(points[0].copy(videoMs = 0))
                else -> points.filter { abs(it.videoMs - videoMs) >= MIN_GAP_MS }
            }
        return SubtitleTiming((kept + target).sortedBy { it.videoMs })
    }

    companion object {
        /** Raise when the automatic sync gets better, to run it again on files it did before */
        const val VERSION = 1

        /** Two points closer than this describe the same part of the video */
        const val MIN_GAP_MS = 3 * 60_000L

        /** A little over the 4.3% between 25 and 23.976 frames per second */
        const val MAX_SLOPE = 0.05
    }
}
