package com.github.damontecres.wholphin.services.subsync

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Times a subtitle from another subtitle that fits the video, such as the one inside the video file. Only times are
 * compared, so the two can be in different languages.
 *
 * First one stretch + shift for the whole file, then the shift of each group of a few minutes. Lines keep their
 * places inside a group: measured against the speech, moving each line to its partner made good subtitles worse.
 */
object SubtitleReferenceMatcher {
    private const val MAX_SHIFT = 150_000
    private const val BIN = 100

    /** How far a group of lines may be from the shift of the whole file, in steps of [GROUP_STEP] */
    private const val GROUP_RANGE = 120
    private const val GROUP_STEP = 50
    private const val GROUP_EVERY = 30_000L
    private const val GROUP_HALF = 75_000L
    private const val VOTE_WIDTH = 200.0
    private const val MOVE_COST = 0.02
    private const val MAX_MOVE_COST = 0.35

    /** A bigger change between neighbouring groups is a cut in the video, not a drift */
    private const val CUT = 300L

    /** Cuts in real files measured 0.8 s and more */
    private const val CLEAR_CUT = 600L
    private const val CLOSE = 200L
    private const val SAME_MOMENT = 100L

    /** More than this means the two disagree, and the reference is the safer one */
    private const val MAX_SOUND_SHIFT = 700L
    private const val MIN_DISAGREEMENT = 350L
    private const val MIN_PART = 25
    private const val MIN_LINES = 20
    private const val MIN_CLOSE_SHARE = 0.42
    private const val MIN_LEAD = 2.2

    private val ratios = listOf(1.0, 25 / 23.976, 23.976 / 25, 25 / 24.0, 24 / 25.0, 24 / 23.976, 23.976 / 24)

    /** Quality of the last match, for tests */
    data class Quality(
        val lead: Double,
        val closeShare: Double,
    )

    /** The timing that puts [lines] on [reference], or null when that belongs to something else */
    fun match(
        lines: List<CueTime>,
        reference: List<CueTime>,
        report: (Quality) -> Unit = {},
    ): SubtitleTiming? {
        // Signs and effects can repeat hundreds of times at one moment, which counts once
        val moments = moments(lines)
        val target = moments(reference)
        if (moments.size < MIN_LINES || target.size < MIN_LINES) return null
        val (ratio, shift, lead) = wholeFile(moments, target)
        val rough = moments.map { (it.startMs * ratio).roundToLong() + shift }
        val starts = LongArray(target.size) { target[it].startMs }
        val groups = withoutStrays(refine(groups(moments, rough, target), rough, starts), rough)
        val points =
            points(groups, rough, starts).map { (video, extra) -> TimingPoint(video, video - ((video - extra - shift) / ratio).roundToLong()) }
        val close = rough.count { abs(nearest(starts, it + shiftAt(groups, it))) <= CLOSE }
        val quality = Quality(lead, close / moments.size.toDouble())
        report(quality)
        if (quality.closeShare < MIN_CLOSE_SHARE || lead < MIN_LEAD) return null
        return SubtitleTiming(if (points.all { it.offsetMs == points[0].offsetMs }) points.take(1) else points, automatic = true)
    }

    /** [sound] was measured on lines already moved by [reference]; both together as one timing */
    internal fun combine(
        reference: SubtitleTiming,
        sound: SubtitleTiming,
    ): SubtitleTiming {
        val points =
            reference.points.map {
                val extra = sound.offsetAt(it.videoMs)
                TimingPoint(it.videoMs + extra, it.offsetMs + extra)
            }
        // A drift needs both ends of the video
        val ends = if (points.size == 1) sound.points.map { TimingPoint(it.videoMs, reference.offsetAt(0) + it.offsetMs) } else points
        return SubtitleTiming(ends, automatic = true)
    }

    private fun nearest(
        starts: LongArray,
        time: Long,
    ): Long {
        val i = starts.binarySearch(time).let { if (it < 0) -it - 1 else it }
        val after = if (i < starts.size) starts[i] - time else Long.MAX_VALUE
        val before = if (i > 0) starts[i - 1] - time else Long.MAX_VALUE
        return if (before != Long.MAX_VALUE && -before < after) before else after
    }

    /** Replaces the coarse steps with the middle of the lines that clearly have a partner */
    private fun refine(
        groups: List<Pair<Long, Long>>,
        rough: List<Long>,
        starts: LongArray,
    ): List<Pair<Long, Long>> =
        groups.map { (time, shift) ->
            val off =
                rough
                    .filter { abs(it - time) <= GROUP_HALF }
                    .map { nearest(starts, it + shift) }
                    .filter { abs(it) <= CLOSE }
                    .sorted()
            time to if (off.size >= 6) shift + off[off.size / 2] else shift
        }

    /** A few lines at the very start or end, often songs or credits, do not make a cut */
    private fun withoutStrays(
        groups: List<Pair<Long, Long>>,
        rough: List<Long>,
    ): List<Pair<Long, Long>> {
        val parts = arrayListOf(arrayListOf(groups.first()))
        groups.zipWithNext { a, b -> if (abs(a.second - b.second) >= CUT) parts += arrayListOf(b) else parts.last() += b }
        val sizes = parts.map { part -> rough.count { it in part.first().first - GROUP_EVERY / 2..part.last().first + GROUP_EVERY / 2 } }
        return parts.flatMapIndexed { i, part ->
            val neighbour =
                when {
                    sizes[i] >= MIN_PART || parts.size == 1 -> null
                    i > 0 && sizes[i - 1] >= MIN_PART -> parts[i - 1].last().second
                    i < parts.lastIndex && sizes[i + 1] >= MIN_PART -> parts[i + 1].first().second
                    else -> null
                }
            if (neighbour == null) part else part.map { it.first to neighbour }
        }
    }

    /**
     * Group shifts at times in the video. At a cut the shift changes at once, at the line where that fits best and not
     * after that line has to appear.
     */
    private fun points(
        groups: List<Pair<Long, Long>>,
        rough: List<Long>,
        starts: LongArray,
    ): List<Pair<Long, Long>> {
        val out = arrayListOf(0L to groups.first().second)
        for ((a, b) in groups.zipWithNext()) {
            if (abs(a.second - b.second) >= CUT) {
                val near = rough.filter { it in a.first - GROUP_HALF..b.first + GROUP_HALF }
                val gain = near.map { fit(starts, it + a.second) - fit(starts, it + b.second) }
                var sum = 0.0
                var best = 0.0
                var split = 0
                gain.forEachIndexed { i, value ->
                    sum += value
                    if (sum > best) {
                        best = sum
                        split = i + 1
                    }
                }
                val at = if (split < near.size) near[split] else b.first
                val step = at + min(a.second, b.second)
                while (out.size > 1 && out.last().first >= step - 2) out.removeAt(out.lastIndex)
                out += (step - 2) to a.second
                out += (step - 1) to b.second
            }
            val video = b.first + b.second
            if (video > out.last().first) out += video to b.second
        }
        // The shift stays the same after the last group, also when the lines are stretched
        val end = rough.last() + groups.last().second
        if (end > out.last().first) out += end to groups.last().second
        return out
    }

    private fun fit(
        starts: LongArray,
        time: Long,
    ) = max(0.0, 1 - abs(nearest(starts, time)) / (2.0 * CLOSE))

    private fun moments(lines: List<CueTime>): List<CueTime> {
        val out = ArrayList<CueTime>()
        lines.sortedBy { it.startMs }.forEach { if (out.isEmpty() || it.startMs - out.last().startMs > SAME_MOMENT) out += it }
        return out
    }

    private fun wholeFile(
        lines: List<CueTime>,
        target: List<CueTime>,
    ): Triple<Double, Long, Double> {
        var best = Triple(1.0, 0L, 0.0)
        var bestVotes = 0
        val size = 2 * MAX_SHIFT / BIN + 1
        for (ratio in ratios) {
            val votes = IntArray(size)
            var from = 0
            for (line in lines) {
                val start = (line.startMs * ratio).roundToLong()
                while (from < target.size && target[from].startMs < start - MAX_SHIFT) from++
                var k = from
                while (k < target.size && target[k].startMs <= start + MAX_SHIFT) {
                    votes[((target[k].startMs - start + MAX_SHIFT) / BIN).toInt()]++
                    k++
                }
            }
            // A bin of 0.5 s: room for groups that differ a little
            val sums = IntArray(size) { i -> (max(0, i - 2)..min(size - 1, i + 2)).sumOf { votes[it] } }
            val peak = sums.indices.maxByOrNull { sums[it] * 1000L - abs(it - size / 2) } ?: continue
            if (sums[peak] <= bestVotes * (if (bestVotes > 0) 1.1 else 1.0)) continue
            val typical = sums.sorted()[size * 9 / 10].coerceAtLeast(1)
            bestVotes = sums[peak]
            best = Triple(ratio, peak * BIN.toLong() - MAX_SHIFT + BIN / 2, bestVotes / typical.toDouble())
        }
        return best
    }

    /** The shift of each stretch of a few minutes, changing between neighbours only when the lines clearly ask for it */
    private fun groups(
        lines: List<CueTime>,
        rough: List<Long>,
        target: List<CueTime>,
    ): List<Pair<Long, Long>> {
        val states = 2 * GROUP_RANGE + 1
        val times = (rough.first()..rough.last() step GROUP_EVERY).toList()
        val votes =
            times.map { time ->
                val score = DoubleArray(states)
                var count = 0
                for (i in lines.indices) {
                    if (abs(rough[i] - time) > GROUP_HALF) continue
                    count++
                    val lineEnd = rough[i] + lines[i].endMs - lines[i].startMs
                    for (cue in target) {
                        vote(score, cue.startMs - rough[i], 1.0)
                        vote(score, cue.endMs - lineEnd, 0.5)
                    }
                }
                // Few lines say little, so they follow their neighbours
                score.also { for (s in it.indices) it[s] = it[s] / max(count, 12) }
            }
        var total = votes.first()
        val back = ArrayList<IntArray>()
        for (next in votes.drop(1)) {
            val from = IntArray(states)
            val sum = DoubleArray(states)
            for (s in 0 until states) {
                var bestFrom = s
                var bestSum = total[s]
                for (p in 0 until states) {
                    val value = total[p] - min(MAX_MOVE_COST, MOVE_COST * abs(p - s))
                    if (value > bestSum) {
                        bestSum = value
                        bestFrom = p
                    }
                }
                from[s] = bestFrom
                sum[s] = bestSum + next[s]
            }
            back += from
            total = sum
        }
        var state = total.indices.maxByOrNull { total[it] } ?: GROUP_RANGE
        val path = IntArray(times.size)
        for (i in times.indices.reversed()) {
            path[i] = state
            if (i > 0) state = back[i - 1][state]
        }
        return times.mapIndexed { i, time -> time to (path[i] - GROUP_RANGE) * GROUP_STEP.toLong() }
    }

    private fun vote(
        score: DoubleArray,
        differenceMs: Long,
        weight: Double,
    ) {
        if (abs(differenceMs) > GROUP_RANGE * GROUP_STEP + VOTE_WIDTH) return
        val centre = (differenceMs / GROUP_STEP.toDouble()).roundToInt() + GROUP_RANGE
        for (s in max(0, centre - 4)..min(score.lastIndex, centre + 4)) {
            val distance = abs((s - GROUP_RANGE) * GROUP_STEP - differenceMs)
            if (distance < VOTE_WIDTH) score[s] += weight * (1 - distance / VOTE_WIDTH)
        }
    }

    private fun shiftAt(
        groups: List<Pair<Long, Long>>,
        time: Long,
    ): Long = groups.minByOrNull { abs(it.first - time) }?.second ?: 0

    /**
     * The timing from the sound alone, unless the other subtitle shows that it missed something, such as a cut in the
     * middle of the video. Then [reference] sets the shape and the sound only adds a shift or a drift, because even
     * subtitles inside the video can be a little off the speech.
     */
    fun solve(
        dialogue: List<CueTime>,
        reference: SubtitleTiming,
        samples: List<SpeechSample>,
        alone: SyncResult = SubtitleSyncSolver.solve(dialogue, samples),
    ): SyncResult {
        val cut = reference.points.zipWithNext().any { (a, b) -> abs(a.offsetMs - b.offsetMs) >= CLEAR_CUT }
        // A plain result and a reference without cuts tell the same story, and the sound is closer to the speech
        if (!cut && (alone is SyncResult.AlreadyInSync || alone is SyncResult.Found && alone.timing.points.size <= 2)) return alone
        val rest = (SubtitleSyncSolver.solve(reference.move(dialogue), samples, inSyncS = 0.0) as? SyncResult.Found)?.timing
        val small = rest != null && rest.points.size <= 2 && rest.points.all { abs(it.offsetMs) <= MAX_SOUND_SHIFT }
        val both = if (rest != null && small) combine(reference, rest) else reference
        val own =
            when (alone) {
                is SyncResult.Found -> alone.timing
                SyncResult.AlreadyInSync -> SubtitleTiming()
                SyncResult.NoMatch -> null
            }
        if (own != null && dialogue.all { abs(own.offsetAt(it.startMs) - both.offsetAt(it.startMs)) < MIN_DISAGREEMENT }) return alone
        return if (both.points.all { abs(it.offsetMs) < SubtitleSyncSolver.IN_SYNC_S * 1000 }) {
            SyncResult.AlreadyInSync
        } else {
            SyncResult.Found(both)
        }
    }
}
