@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.services.subsync

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.text.subrip.SubripParser
import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource
import org.jellyfin.sdk.api.client.ApiClient
import timber.log.Timber
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** A text subtitle file, read whole so it can be shown at any corrected time */
class SubtitleText(
    val lines: List<Line>,
) {
    class Line(
        val startMs: Long,
        val endMs: Long,
        val cues: List<Cue>,
    )

    private val longest = lines.maxOfOrNull { it.endMs - it.startMs } ?: 0

    /** Changes when the file is replaced, e.g. by a better one from Bazarr, so an old correction is not used on it */
    val fingerprint: String =
        lines.fold(lines.size.toLong()) { hash, line -> hash * 31 + line.startMs }.toString(36)

    fun at(timeMs: Long): List<Line> {
        // First line starting after timeMs
        var low = 0
        var high = lines.size
        while (low < high) {
            val mid = (low + high) / 2
            if (lines[mid].startMs <= timeMs) low = mid + 1 else high = mid
        }
        val found = ArrayDeque<Line>()
        var i = low - 1
        while (i >= 0 && lines[i].startMs >= timeMs - longest) {
            if (lines[i].endMs > timeMs) found.addFirst(lines[i])
            i--
        }
        return found
    }

    /** When someone speaks: sound descriptions and song lines are left out */
    fun dialogue(): List<CueTime> =
        lines
            .filter { line -> line.cues.any { it.text?.let(::isSpoken) == true } }
            .map { CueTime(it.startMs, it.endMs) }

    companion object {
        private val notSpoken = Regex("\\[[^]]*]|\\([^)]*\\)|♪.*")

        private fun isSpoken(text: CharSequence) = notSpoken.replace(text, "").any { it.isLetterOrDigit() }

        fun parse(srt: ByteArray): SubtitleText {
            val lines = ArrayList<Line>()
            SubripParser().parse(srt, SubtitleParser.OutputOptions.allCues()) {
                if (it.cues.isNotEmpty()) lines += Line(it.startTimeUs / 1000, it.endTimeUs / 1000, it.cues)
            }
            return SubtitleText(lines.sortedBy { it.startMs })
        }
    }
}

/**
 * Reads subtitles and short sound samples from the Jellyfin server and works out the timing correction on the TV.
 * The server only converts the samples; nothing in the library is changed.
 */
@Singleton
class SubtitleSyncService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:AuthOkHttpClient okHttpClient: OkHttpClient,
        private val api: ApiClient,
    ) {
        private val client = okHttpClient.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

        private val store by lazy { context.getSharedPreferences("lab_subtitle_timing", Context.MODE_PRIVATE) }

        fun load(key: String): SubtitleTiming? =
            store.getString(key, null)?.let {
                try {
                    Json.decodeFromString<SubtitleTiming>(it)
                } catch (ex: IllegalArgumentException) {
                    Timber.w(ex, "Unreadable subtitle timing")
                    null
                }
            }

        fun save(
            key: String,
            timing: SubtitleTiming?,
        ) {
            store.edit().apply { if (timing == null) remove(key) else putString(key, Json.encodeToString(timing)) }.apply()
        }

        suspend fun subtitle(
            itemId: UUID,
            sourceId: String,
            index: Int,
        ): SubtitleText {
            val url = url("Videos/$itemId/$sourceId/Subtitles/$index/0/Stream.srt").build()
            val bytes =
                runInterruptible(WholphinDispatchers.IO) {
                    client.newCall(Request.Builder().url(url).build()).execute().use {
                        if (!it.isSuccessful) throw IOException("Subtitle request failed: ${it.code}")
                        it.body.bytes()
                    }
                }
            return withContext(WholphinDispatchers.Default) { SubtitleText.parse(bytes) }
        }

        /** Listens to samples across the video. [onProgress] gets 0..1. */
        suspend fun analyse(
            itemId: UUID,
            sourceId: String,
            durationMs: Long,
            subtitle: SubtitleText,
            onProgress: (Float) -> Unit,
        ): SyncResult =
            coroutineScope {
                val starts = SubtitleSyncSolver.plan(durationMs)
                val done = AtomicInteger()
                // Two at a time keeps the server and the Wi-Fi free for the video itself
                val slots = Semaphore(2)
                val samples =
                    starts
                        .map { start ->
                            async(WholphinDispatchers.IO) {
                                slots.withPermit {
                                    try {
                                        sample(itemId, sourceId, start)
                                    } catch (ex: IOException) {
                                        Timber.w(ex, "Sound sample at %s failed", start)
                                        null
                                    }
                                }.also { onProgress(done.incrementAndGet() / starts.size.toFloat()) }
                            }
                        }.awaitAll()
                        .filterNotNull()
                if (samples.size < starts.size / 2) throw IOException("Only ${samples.size} of ${starts.size} sound samples arrived")
                withContext(WholphinDispatchers.Default) { SubtitleSyncSolver.solve(subtitle.dialogue(), samples) }
            }

        private suspend fun sample(
            itemId: UUID,
            sourceId: String,
            startMs: Long,
        ): SpeechSample {
            val session = UUID.randomUUID().toString().replace("-", "")
            val url =
                url("Audio/$itemId/stream.wav")
                    .addQueryParameter("mediaSourceId", sourceId)
                    .addQueryParameter("static", "false")
                    .addQueryParameter("audioCodec", "pcm_s16le")
                    .addQueryParameter("audioSampleRate", SpeechDetector.SAMPLE_RATE.toString())
                    .addQueryParameter("audioChannels", "1")
                    .addQueryParameter("startTimeTicks", (startMs * 10_000).toString())
                    .addQueryParameter("deviceId", DEVICE)
                    .addQueryParameter("playSessionId", session)
                    .build()
            try {
                return runInterruptible {
                    client.newCall(Request.Builder().url(url).build()).execute().use {
                        if (!it.isSuccessful) throw IOException("Sound request failed: ${it.code}")
                        val pcm = readWav(it.body.source(), SAMPLE_MS / 1000 * SpeechDetector.SAMPLE_RATE)
                        SpeechDetector.analyse(startMs, pcm)
                    }
                }
            } finally {
                // Without this the server keeps converting to the end of the film
                withContext(NonCancellable + WholphinDispatchers.IO) { stop(session) }
            }
        }

        private fun stop(session: String) {
            try {
                val url =
                    url("Videos/ActiveEncodings")
                        .addQueryParameter("deviceId", DEVICE)
                        .addQueryParameter("playSessionId", session)
                        .build()
                client.newCall(Request.Builder().url(url).delete().build()).execute().close()
            } catch (ex: IOException) {
                Timber.w(ex, "Could not stop the sound sample")
            }
        }

        private fun url(path: String): HttpUrl.Builder =
            (api.baseUrl ?: throw IOException("No server")).toHttpUrl().newBuilder().addPathSegments(path)

        companion object {
            private const val DEVICE = "sahra-subtitle-sync"
            private const val SAMPLE_MS = 100_000

            /** Reads up to [samples] 16-bit mono samples, fewer at the end of the video */
            internal fun readWav(
                source: BufferedSource,
                samples: Int,
            ): ShortArray {
                source.skip(12)
                while (source.readUtf8(4) != "data") source.skip(source.readIntLe().toLong() and 0xffffffffL)
                source.skip(4)
                val out = ShortArray(samples)
                var count = 0
                while (count < samples && source.request(2)) out[count++] = source.readShortLe()
                return out.copyOf(count)
            }
        }
    }
