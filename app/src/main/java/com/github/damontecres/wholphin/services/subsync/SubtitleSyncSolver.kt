package com.github.damontecres.wholphin.services.subsync

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** A line of dialogue in a subtitle file */
data class CueTime(
    val startMs: Long,
    val endMs: Long,
)

/** How speech-like the sound is, [HZ] values per second, starting [startMs] into the video */
class SpeechSample(
    val startMs: Long,
    val values: FloatArray,
) {
    companion object {
        const val HZ = 50
    }
}

sealed interface SyncResult {
    data class Found(
        val timing: SubtitleTiming,
    ) : SyncResult

    data object AlreadyInSync : SyncResult

    /** The dialogue does not line up with the sound anywhere: usually a subtitle made for another video */
    data object NoMatch : SyncResult
}

/** Turns 8 kHz mono sound into a [SpeechSample]. Speech makes the voice band rise and fall quickly; music and noise much less. */
object SpeechDetector {
    const val SAMPLE_RATE = 8000
    private const val HOP = SAMPLE_RATE / SpeechSample.HZ
    private const val FRAME = 256
    private const val SMOOTH = 25
    private val window = FloatArray(FRAME) { (0.5 - 0.5 * cos(2 * PI * it / (FRAME - 1))).toFloat() }

    fun analyse(
        startMs: Long,
        pcm: ShortArray,
        length: Int = pcm.size,
    ): SpeechSample {
        val frames = max(0, (length - FRAME) / HOP)
        val change = FloatArray(frames)
        val re = FloatArray(FRAME)
        val im = FloatArray(FRAME)
        val fft = Fft(FRAME)
        var previous = 0f
        for (f in 0 until frames) {
            for (i in 0 until FRAME) {
                re[i] = pcm[f * HOP + i] / 32768f * window[i]
                im[i] = 0f
            }
            fft.transform(re, im)
            var energy = 0f
            // 312 to 3500 Hz
            for (k in 10 until 112) energy += re[k] * re[k] + im[k] * im[k]
            val db = 10 * log10(energy + 1e-7f)
            if (f > 0) change[f] = abs(db - previous).coerceAtMost(12f)
            previous = db
        }
        val sums = DoubleArray(frames + 1)
        for (i in 0 until frames) sums[i + 1] = sums[i] + change[i]
        val out =
            FloatArray(frames) {
                val from = max(0, it - SMOOTH / 2)
                val to = min(frames, it + SMOOTH / 2 + 1)
                sqrt(max(0.0, (sums[to] - sums[from]) / (to - from))).toFloat()
            }
        return SpeechSample(startMs, out)
    }
}

/**
 * Finds the timing correction that makes subtitle lines fall on the speech heard in samples taken across the video.
 *
 * First one stretch + shift for all samples together (frame rate differences), then each sample on its own
 * near that, then the simplest correction that explains them: a shift, a drift, or a curve.
 */
object SubtitleSyncSolver {
    private const val HZ = SpeechSample.HZ

    /** How far off a subtitle may be */
    private const val MAX_SHIFT = 150 * HZ
    private const val LOCAL_SHIFT = 6 * HZ
    private const val LOCAL_STEP = 5

    /** Subtitles known to be right measure this much early, so it is taken off */
    private const val BIAS_S = 0.10
    internal const val IN_SYNC_S = 0.2
    private const val TOLERANCE_S = 0.3

    private const val MIN_PEAK = 4.0
    private const val MIN_PEAK_LEAD = 1.4

    /** Frame rate mix-ups, each with a little slow drift around it. The plain ones come first and win ties. */
    private val ratios: List<Double> =
        listOf(1.0, 1.001, 0.999, 1.0005, 0.9995) +
            listOf(25 / 23.976, 23.976 / 25, 25 / 24.0, 24 / 25.0).flatMap { listOf(it, it * 1.001, it * 0.999) }

    /** Where to listen: [count] samples of [lengthMs] spread over the part of the video that has dialogue */
    fun plan(
        durationMs: Long,
        count: Int = 24,
        lengthMs: Long = 100_000,
    ): List<Long> {
        val last = durationMs - lengthMs
        if (last <= 0) return listOf(0)
        val fit = min(count.toLong(), durationMs / lengthMs).toInt()
        if (fit <= 1) return listOf(0)
        // Films end in credits without dialogue
        val end = if (durationMs > 45 * 60_000) (durationMs * 0.98).toLong() - lengthMs else last
        return List(fit) { end * it / (fit - 1) }
    }

    /** Peak height and lead over the runner-up of the last match, for tests */
    internal data class Match(
        val ratio: Double,
        val shift: Double,
        val peak: Double,
        val second: Double,
        val score: Double,
    )

    fun solve(
        cues: List<CueTime>,
        samples: List<SpeechSample>,
        /** Smaller corrections than this are not worth making */
        inSyncS: Double = IN_SYNC_S,
    ): SyncResult {
        val usable = samples.filter { it.values.size > 20 * HZ }.sortedBy { it.startMs }
        if (cues.size < 20 || usable.isEmpty()) return SyncResult.NoMatch
        val sound = usable.map { normalise(it.values) }
        val match = coarse(cues, usable, sound)
        if (match.peak < MIN_PEAK || match.peak - match.second < MIN_PEAK_LEAD) return SyncResult.NoMatch

        val points = local(cues, usable, sound, match)
        if (points.size < 2 && usable.size > 3) return SyncResult.NoMatch
        return simplify(points, usable.last().let { it.startMs / 1000.0 + it.values.size.toDouble() / HZ }, match, inSyncS)
    }

    private fun normalise(values: FloatArray): FloatArray {
        val mean = values.average()
        val sd = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size) + 1e-6
        return FloatArray(values.size) { ((values[it] - mean) / sd).coerceIn(-2.5, 2.5).toFloat() }
    }

    /** 1 where a line is on screen, for [size] frames from [fromFrame] of the video, with cues at time * [ratio] + [shift] */
    private fun cueSignal(
        cues: List<CueTime>,
        ratio: Double,
        shift: Double,
        fromFrame: Int,
        size: Int,
    ): FloatArray {
        val out = FloatArray(size)
        for (cue in cues) {
            val from = ((cue.startMs / 1000.0 * ratio + shift) * HZ).roundToInt() - fromFrame
            val to = ((cue.endMs / 1000.0 * ratio + shift) * HZ).roundToInt() - fromFrame
            if (to <= 0 || from >= size) continue
            out.fill(1f, max(0, from), min(size, to).coerceAtLeast(max(0, from)))
        }
        return out
    }

    internal fun coarse(
        cues: List<CueTime>,
        samples: List<SpeechSample>,
        sound: List<FloatArray>,
    ): Match {
        val longest = sound.maxOf { it.size }
        var n = 1
        while (n < longest + 2 * MAX_SHIFT) n *= 2
        val fft = Fft(n)
        val spectra =
            sound.map { s ->
                val re = s.copyOf(n)
                val im = FloatArray(n)
                fft.transform(re, im)
                re to im
            }
        var best: Match? = null
        for (ratio in ratios) {
            val sumRe = FloatArray(n)
            val sumIm = FloatArray(n)
            samples.forEachIndexed { index, sample ->
                val start = (sample.startMs * HZ / 1000).toInt()
                val size = sound[index].size + 2 * MAX_SHIFT
                val re = cueSignal(cues, ratio, 0.0, start - MAX_SHIFT, size).copyOf(n)
                val mean = re.sum() / size
                for (i in 0 until size) re[i] -= mean
                val im = FloatArray(n)
                fft.transform(re, im)
                val (fr, fi) = spectra[index]
                // cue * conj(sound)
                for (i in 0 until n) {
                    sumRe[i] += re[i] * fr[i] + im[i] * fi[i]
                    sumIm[i] += im[i] * fr[i] - re[i] * fi[i]
                }
            }
            fft.inverse(sumRe, sumIm)
            // Lag k reads the cues MAX_SHIFT - k frames early, so they need that much delay
            val scores = 2 * MAX_SHIFT + 1
            var mean = 0.0
            for (k in 0 until scores) mean += sumRe[k]
            mean /= scores
            var variance = 0.0
            var top = 0
            for (k in 0 until scores) {
                variance += (sumRe[k] - mean) * (sumRe[k] - mean)
                if (sumRe[k] > sumRe[top]) top = k
            }
            val sd = sqrt(variance / scores) + 1e-9
            var second = Double.NEGATIVE_INFINITY
            for (k in 0 until scores) if (abs(k - top) > 4 * HZ) second = max(second, (sumRe[k] - mean) / sd)
            val score = sumRe[top].toDouble()
            // A stretch must beat a plain shift clearly: over a short episode they are nearly the same
            if (best == null || score > best.score * 1.03) {
                best = Match(ratio, (MAX_SHIFT - top).toDouble() / HZ, (sumRe[top] - mean) / sd, second, score)
            }
        }
        return best!!
    }

    /** One measured spot: at video second [time] the subtitles need [offset] seconds; [weight] says how clear it was */
    private class Spot(
        val time: Double,
        val offset: Double,
        val weight: Double,
    )

    private fun local(
        cues: List<CueTime>,
        samples: List<SpeechSample>,
        sound: List<FloatArray>,
        match: Match,
    ): List<Spot> {
        val width = 2 * LOCAL_SHIFT + 1
        val curves =
            samples.mapIndexed { index, sample ->
                val s = sound[index]
                val start = (sample.startMs * HZ / 1000).toInt()
                val cue = cueSignal(cues, match.ratio, match.shift, start - LOCAL_SHIFT, s.size + 2 * LOCAL_SHIFT)
                val sums = FloatArray(cue.size + 1)
                for (i in cue.indices) sums[i + 1] = sums[i] + cue[i]
                if (sums.last() / cue.size < 0.05f) return@mapIndexed FloatArray(width)
                FloatArray(width) { k ->
                    val from = width - 1 - k
                    var dot = 0f
                    for (t in s.indices) dot += s[t] * cue[from + t]
                    val on = (sums[from + s.size] - sums[from]) / s.size
                    dot / s.size / max(sqrt(on * (1 - on)), .25f)
                }
            }
        // Best path through the samples: a clear jump is allowed, but one odd sample is not worth it
        val steps = (width - 1) / LOCAL_STEP + 1
        var total = FloatArray(steps) { curves[0][it * LOCAL_STEP] * sound[0].size / HZ }
        val back = ArrayList<IntArray>()
        for (c in 1 until curves.size) {
            val from = IntArray(steps)
            val next = FloatArray(steps)
            for (i in 0 until steps) {
                var bestValue = Float.NEGATIVE_INFINITY
                for (j in 0 until steps) {
                    val jump = abs(i - j) * LOCAL_STEP.toFloat() / HZ
                    val value = total[j] - min(max(jump - .15f, 0f) * 6, 14f)
                    if (value > bestValue) {
                        bestValue = value
                        from[i] = j
                    }
                }
                next[i] = bestValue + curves[c][i * LOCAL_STEP] * sound[c].size / HZ
            }
            back += from
            total = next
        }
        val path = IntArray(curves.size)
        path[path.lastIndex] = total.indices.maxBy { total[it] }
        for (c in curves.lastIndex downTo 1) path[c - 1] = back[c - 1][path[c]]

        return samples.indices.mapNotNull { c ->
            val curve = curves[c]
            val around = max(0, path[c] * LOCAL_STEP - 12)..min(width - 1, path[c] * LOCAL_STEP + 12)
            val top = around.maxBy { curve[it] }
            val weight = curve[top] - 0.12
            if (weight <= 0) return@mapNotNull null
            val time = samples[c].startMs / 1000.0 + sound[c].size / 2.0 / HZ
            val shift = match.shift + (top - LOCAL_SHIFT).toDouble() / HZ
            Spot(time, time - (time - shift) / match.ratio + BIAS_S, weight)
        }
    }

    private fun simplify(
        spots: List<Spot>,
        end: Double,
        match: Match,
        inSyncS: Double,
    ): SyncResult {
        if (spots.isEmpty()) return SyncResult.NoMatch

        fun score(
            base: Double,
            slope: Double,
        ) = spots.sumOf { it.weight * max(0.0, 1 - abs(it.offset - base - slope * it.time) / TOLERANCE_S) }

        var base = spots.maxBy { score(it.offset, 0.0) }.offset
        var slope = 0.0
        var best = score(base, 0.0) * 1.08
        val span = spots.last().time - spots.first().time
        for (i in spots.indices) {
            for (j in i + 1 until spots.size) {
                val gap = spots[j].time - spots[i].time
                if (gap < span * .3) continue
                val b = (spots[j].offset - spots[i].offset) / gap
                val a = spots[i].offset - b * spots[i].time
                val value = score(a, b)
                if (abs(b) < SubtitleTiming.MAX_SLOPE && value > best) {
                    best = value
                    base = a
                    slope = b
                }
            }
        }
        // Neighbouring spots that agree with each other but not with the line are a real change (another cut of the film)
        val away = spots.map { it.offset - base - slope * it.time }
        val bends =
            (1 until spots.size).any { i ->
                val x = away[i - 1]
                val y = away[i]
                min(abs(x), abs(y)) > TOLERANCE_S && abs(x - y) < .4 && spots[i - 1].weight + spots[i].weight > .4
            }
        // What the frame rate alone does to the offset, per second of video
        val drift = 1 - 1 / match.ratio
        if (!bends) {
            // Average the agreeing spots for a finer value
            val near = spots.filterIndexed { i, _ -> abs(away[i]) < TOLERANCE_S }
            val w = near.sumOf { it.weight }
            val meanTime = near.sumOf { it.time * it.weight } / w
            val meanOffset = near.sumOf { it.offset * it.weight } / w
            val spread = near.sumOf { it.weight * (it.time - meanTime) * (it.time - meanTime) }
            slope =
                if (slope == 0.0 || spread == 0.0) {
                    0.0
                } else {
                    near.sumOf { it.weight * (it.time - meanTime) * (it.offset - meanOffset) } / spread
                }
            val start = meanOffset - slope * meanTime
            val finish = start + slope * end
            if (abs(start) < inSyncS && abs(finish) < inSyncS) return SyncResult.AlreadyInSync
            return found(
                if (abs(finish - start) < .15) {
                    listOf(0.0 to meanOffset)
                } else {
                    listOf(0.0 to start, end to finish)
                },
            )
        }
        // Follow the spots, each checked against its neighbours
        val curve =
            spots.mapIndexed { i, spot ->
                val group =
                    spots
                        .subList(max(0, i - 1), min(spots.size, i + 2))
                        .map { (it.offset - drift * (it.time - spot.time)) to it.weight }
                        .sortedBy { it.first }
                val half = group.sumOf { it.second } / 2
                var sum = 0.0
                spot.time to
                    group
                        .first {
                            sum += it.second
                            sum >= half
                        }.first
            }
        val first = curve.first()
        val last = curve.last()
        return found(
            buildList {
                if (first.first > 1) add(0.0 to first.second - drift * first.first)
                addAll(curve)
                if (end - last.first > 1) add(end to last.second + drift * (end - last.first))
            },
        )
    }

    private fun found(points: List<Pair<Double, Double>>) =
        SyncResult.Found(
            SubtitleTiming(
                points.map { (time, offset) -> TimingPoint((time * 1000).roundToLong(), (offset * 1000).roundToLong()) },
                automatic = true,
            ),
        )
}

/** In-place radix-2 FFT of a fixed power-of-two size */
internal class Fft(
    private val n: Int,
) {
    private val cos = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sin = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }

    fun transform(
        re: FloatArray,
        im: FloatArray,
    ) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                for (k in 0 until half) {
                    val wr = cos[k * step]
                    val wi = -sin[k * step]
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
                start += size
            }
            size *= 2
        }
    }

    fun inverse(
        re: FloatArray,
        im: FloatArray,
    ) {
        transform(im, re)
        for (i in 0 until n) {
            re[i] /= n.toFloat()
            im[i] /= n.toFloat()
        }
    }
}
